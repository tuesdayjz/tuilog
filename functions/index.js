const crypto = require("node:crypto");
const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret, defineString } = require("firebase-functions/params");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

const DATABASE_ID = "ai-studio-android-tuilog-4d07dfa2-c681-4d43-a204-2e04f4dae8aa";
const RELAY_TOKEN = defineSecret("RELAY_TOKEN");
const OWNER_UID = defineString("OWNER_UID");

initializeApp();
const db = getFirestore(DATABASE_ID);

const MAX_POST_CHARS = 140;
const MAX_LINKS = 4;
const MAX_IMAGES = 2;
const MAX_TAGS = 10;
const MAX_BATCH = 50;
const RATE_LIMIT_WINDOW_MS = 60_000;
const RATE_LIMIT_MAX_REQ = 60;

// Per-instance sliding-window rate limiter (60 req/min/IP)
const rateBuckets = new Map();

function checkRateLimit(clientKey) {
  const now = Date.now();
  const entry = rateBuckets.get(clientKey);
  if (!entry || now - entry.windowStart >= RATE_LIMIT_WINDOW_MS) {
    if (rateBuckets.size > 2000) {
      for (const [k, v] of rateBuckets) {
        if (now - v.windowStart >= RATE_LIMIT_WINDOW_MS) rateBuckets.delete(k);
      }
    }
    rateBuckets.set(clientKey, { windowStart: now, count: 1 });
    return true;
  }
  if (entry.count >= RATE_LIMIT_MAX_REQ) return false;
  entry.count += 1;
  return true;
}

function sha256(value) {
  return crypto.createHash("sha256").update(value, "utf8").digest();
}

function isAuthorized(req, expectedToken) {
  if (!expectedToken || expectedToken.length < 24) return false;
  const authHeader = req.get("authorization") || "";
  if (!authHeader.startsWith("Bearer ")) return false;
  const provided = authHeader.slice(7).trim();
  if (!provided) return false;
  return crypto.timingSafeEqual(sha256(provided), sha256(expectedToken));
}

function isValidHttpUrl(raw) {
  if (typeof raw !== "string") return false;
  const s = raw.trim();
  return (s.startsWith("https://") || s.startsWith("http://")) && s.length <= 500 && !s.includes(" ");
}

function isValidHttpsUrl(raw) {
  if (typeof raw !== "string") return false;
  const s = raw.trim();
  return s.startsWith("https://") && s.length <= 500 && !s.includes(" ");
}

function sanitizeDocId(raw) {
  if (typeof raw !== "string") return null;
  const cleaned = raw.trim();
  if (!/^[a-zA-Z0-9_-]{1,128}$/.test(cleaned)) return null;
  return cleaned;
}

function toIsoString(ts) {
  if (!ts) return new Date(0).toISOString();
  if (typeof ts.toDate === "function") return ts.toDate().toISOString();
  if (ts instanceof Date) return ts.toISOString();
  return new Date(0).toISOString();
}

function toMillis(ts) {
  if (!ts) return 0;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts.toDate === "function") return ts.toDate().getTime();
  if (ts instanceof Date) return ts.getTime();
  return 0;
}

function normalizeIncomingPost(raw, index) {
  if (!raw || typeof raw !== "object") {
    throw new Error(`#${index + 1}: invalid post object`);
  }

  const externalId = sanitizeDocId(raw.externalId);
  if (!externalId) {
    throw new Error(`#${index + 1}: externalId required (1-128 chars, [a-zA-Z0-9_-])`);
  }

  const text = typeof raw.text === "string" ? raw.text.trim() : "";
  if (text.length > MAX_POST_CHARS) {
    throw new Error(`#${index + 1}: text exceeds ${MAX_POST_CHARS} chars (${text.length})`);
  }

  const links = [];
  if (Array.isArray(raw.links)) {
    if (raw.links.length > MAX_LINKS) {
      throw new Error(`#${index + 1}: links exceeds ${MAX_LINKS}`);
    }
    for (const item of raw.links) {
      if (typeof item === "string") {
        if (!isValidHttpUrl(item)) throw new Error(`#${index + 1}: invalid link url`);
        links.push({ url: item.trim(), label: "" });
      } else if (item && typeof item === "object") {
        const url = typeof item.url === "string" ? item.url.trim() : "";
        const label = typeof item.label === "string" ? item.label.trim().slice(0, 80) : "";
        if (!isValidHttpUrl(url)) throw new Error(`#${index + 1}: invalid link url`);
        links.push({ url, label });
      }
    }
  }

  const imageUrls = [];
  if (Array.isArray(raw.imageUrls)) {
    if (raw.imageUrls.length > MAX_IMAGES) {
      throw new Error(`#${index + 1}: imageUrls exceeds ${MAX_IMAGES}`);
    }
    for (const u of raw.imageUrls) {
      if (!isValidHttpsUrl(u)) throw new Error(`#${index + 1}: imageUrls must be https://`);
      imageUrls.push(u.trim());
    }
  }

  const tags = [];
  if (Array.isArray(raw.tags)) {
    if (raw.tags.length > MAX_TAGS) {
      throw new Error(`#${index + 1}: tags exceeds ${MAX_TAGS}`);
    }
    for (const t of raw.tags) {
      if (typeof t !== "string") continue;
      const clean = t.trim().replace(/^#/, "").toLowerCase();
      if (clean && clean.length <= 40 && !tags.includes(clean)) {
        tags.push(clean);
      }
    }
  }

  if (text.length === 0 && links.length === 0 && imageUrls.length === 0) {
    throw new Error(`#${index + 1}: text, links, or imageUrls required`);
  }

  return { externalId, text, links, imageUrls, tags };
}

function mapMuseDoc(id, data) {
  return {
    author: "pama",
    externalId: data.externalId || id,
    text: typeof data.text === "string" ? data.text : "",
    links: Array.isArray(data.links) ? data.links : [],
    imageUrls: Array.isArray(data.imageUrls) ? data.imageUrls : [],
    tags: Array.isArray(data.tags) ? data.tags : [],
    createdAt: toIsoString(data.createdAt),
    _sortMs: toMillis(data.createdAt),
  };
}

function mapOwnerDoc(id, data) {
  const imageRefs = Array.isArray(data.imageRefs) ? data.imageRefs : [];
  const imageUrls = imageRefs.filter((ref) => typeof ref === "string" && ref.startsWith("https://"));
  return {
    author: "kayo",
    externalId: data.externalId || id,
    text: typeof data.text === "string" ? data.text : "",
    links: Array.isArray(data.links) ? data.links : [],
    imageUrls,
    tags: Array.isArray(data.hashtags) ? data.hashtags : [],
    createdAt: toIsoString(data.createdAt),
    _sortMs: toMillis(data.createdAt),
  };
}

function stripSortField(item) {
  const { _sortMs, ...rest } = item;
  return rest;
}

exports.tuilogRelay = onRequest(
  {
    region: "asia-northeast1",
    secrets: [RELAY_TOKEN],
    maxInstances: 3,
    timeoutSeconds: 30,
  },
  async (req, res) => {
    const clientIp = req.get("x-forwarded-for")?.split(",")[0]?.trim() || req.ip || "unknown";
    if (!checkRateLimit(clientIp)) {
      res.status(429).json({ ok: false, error: "rate_limited" });
      return;
    }

    if (!isAuthorized(req, RELAY_TOKEN.value())) {
      res.status(401).json({ ok: false, error: "unauthorized" });
      return;
    }

    const path = (req.path || "/").replace(/\/+$/, "") || "/";

    try {
      // 1. POST /posts — append Muse (pama) posts into muse_posts with dedupe
      if (req.method === "POST" && path === "/posts") {
        const body = req.body;
        const incoming = body && Array.isArray(body.posts) ? body.posts : null;
        if (!incoming || incoming.length === 0) {
          res.status(400).json({ ok: false, error: "posts array required" });
          return;
        }
        if (incoming.length > MAX_BATCH) {
          res.status(400).json({ ok: false, error: `max ${MAX_BATCH} posts per request` });
          return;
        }

        const validated = incoming.map((item, idx) => normalizeIncomingPost(item, idx));
        const col = db.collection("muse_posts");

        let added = 0;
        let skipped = 0;

        for (const post of validated) {
          try {
            await col.doc(post.externalId).create({
              author: "pama",
              externalId: post.externalId,
              text: post.text,
              links: post.links,
              imageUrls: post.imageUrls,
              tags: post.tags,
              createdAt: FieldValue.serverTimestamp(),
            });
            added += 1;
          } catch (err) {
            if (err && (err.code === 6 || err.code === "already-exists")) {
              skipped += 1;
            } else {
              throw err;
            }
          }
        }

        res.status(200).json({ ok: true, added, skipped });
        return;
      }

      // 2. GET /posts — TuiLog Android Relay sync (muse_posts, newest first, max 50)
      if (req.method === "GET" && path === "/posts") {
        const snap = await db
          .collection("muse_posts")
          .orderBy("createdAt", "desc")
          .limit(50)
          .get();

        const posts = snap.docs
          .map((doc) => mapMuseDoc(doc.id, doc.data()))
          .map(stripSortField);

        res.status(200).json({ posts });
        return;
      }

      // 3. GET /timeline?limit=50 — merged Kayo + Pama timeline
      if (req.method === "GET" && path === "/timeline") {
        const ownerUid = OWNER_UID.value().trim();
        if (!ownerUid) {
          res.status(500).json({ ok: false, error: "OWNER_UID not configured" });
          return;
        }

        const rawLimit = Number.parseInt(String(req.query.limit || "50"), 10);
        const limit = Number.isFinite(rawLimit) ? Math.min(Math.max(rawLimit, 1), 100) : 50;

        const [museSnap, ownerSnap] = await Promise.all([
          db.collection("muse_posts").orderBy("createdAt", "desc").limit(limit).get(),
          db.collection("users").doc(ownerUid).collection("posts").orderBy("createdAt", "desc").limit(limit).get(),
        ]);

        const merged = [
          ...museSnap.docs.map((doc) => mapMuseDoc(doc.id, doc.data())),
          ...ownerSnap.docs.map((doc) => mapOwnerDoc(doc.id, doc.data())),
        ]
          .sort((a, b) => b._sortMs - a._sortMs)
          .slice(0, limit)
          .map(stripSortField);

        res.status(200).json({ posts: merged });
        return;
      }

      res.status(404).json({ ok: false, error: "not_found" });
    } catch (err) {
      const msg = err instanceof Error ? err.message : "internal_error";
      const isValidation = msg.startsWith("#");
      res.status(isValidation ? 400 : 500).json({ ok: false, error: msg });
    }
  }
);
