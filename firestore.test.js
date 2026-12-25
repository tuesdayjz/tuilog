const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function validPostPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    text: "Hello TUI world #tuilog",
    links: [{ url: "https://example.com", label: "docs" }],
    imageRefs: [],
    hashtags: ["tuilog"],
    replyCount: 0,
    source: "app",
    starred: false,
    pinned: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/posts`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/posts`).doc("post_1").set(validPostPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/media`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/muse_tokens`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/settings`).get());
});

test("Cross-user access is denied across posts, media, tokens, and settings", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.doc(`users/${BOB_UID}/posts/p1`).set(validPostPayload(BOB_UID));
    await db.doc(`users/${BOB_UID}/media/m1`).set({
      userId: BOB_UID,
      mimeType: "image/jpeg",
      dataBase64: "abcd",
      width: 100,
      height: 100,
      createdAt: new Date(Date.now() - 2000),
    });
    await db.doc(`users/${BOB_UID}/muse_tokens/t1`).set({
      userId: BOB_UID,
      label: "Bob Muse",
      tokenPrefix: "muse_1234",
      tokenHash: "a".repeat(64),
      scopes: ["posts:write"],
      active: true,
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    });
    await db.doc(`users/${BOB_UID}/settings/preferences`).set({
      userId: BOB_UID,
      themeId: "tokyo_night",
      frameStyle: "single",
      fontSizePreset: "standard",
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.doc(`users/${BOB_UID}/posts/p1`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/posts`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/posts/p1`).update({ pinned: true, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(aliceDb.doc(`users/${BOB_UID}/media/m1`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/muse_tokens/t1`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/settings/preferences`).get());
});

test("Owner can list empty collections, create, update, pin, star, and reply-increment posts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const postsRef = aliceDb.collection(`users/${ALICE_UID}/posts`);

  // Empty subcollection list must succeed
  await assertSucceeds(postsRef.orderBy("createdAt", "desc").get());

  // Valid create
  await assertSucceeds(postsRef.doc("post_1").set(validPostPayload(ALICE_UID)));

  // Star toggle partial update
  await assertSucceeds(
    postsRef.doc("post_1").update({ starred: true, updatedAt: new Date(Date.now() - 1000) })
  );

  // Pin toggle partial update
  await assertSucceeds(
    postsRef.doc("post_1").update({ pinned: true, updatedAt: new Date(Date.now() - 1000) })
  );

  // Reply count update
  await assertSucceeds(
    postsRef.doc("post_1").update({ replyCount: 1, updatedAt: new Date(Date.now() - 1000) })
  );

  // Text edit update
  await assertSucceeds(
    postsRef.doc("post_1").update({
      text: "Updated 140ch memo #updated",
      links: [],
      imageRefs: [],
      hashtags: ["updated"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject >140 chars
  await assertFails(postsRef.doc("post_over").set(validPostPayload(ALICE_UID, { text: "x".repeat(141) })));

  // Reject empty text without attachments
  await assertFails(postsRef.doc("post_empty").set(validPostPayload(ALICE_UID, { text: "", links: [], imageRefs: [] })));

  // Allow empty text WITH link or image attachment
  await assertSucceeds(
    postsRef.doc("post_link_only").set(validPostPayload(ALICE_UID, { text: "", links: [{ url: "https://example.com", label: "only" }], imageRefs: [] }))
  );

  // Reject @DocumentId `id` field inside document body
  await assertFails(postsRef.doc("post_id_bad").set(validPostPayload(ALICE_UID, { id: "post_id_bad" })));

  // Reject future timestamp
  await assertFails(
    postsRef.doc("post_future").set(validPostPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Reject ghost field (Shadow Update test)
  await assertFails(
    postsRef.doc("post_1").update({ isAdmin: true, updatedAt: new Date(Date.now() - 1000) })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    postsRef.doc("post_1").update({ createdAt: new Date(Date.now() - 500), updatedAt: new Date(Date.now() - 500) })
  );
});

test("Owner can manage media, Muse tokens, and synced preferences with strict constraints", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Media create & delete
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/media/media_1`).set({
      userId: ALICE_UID,
      mimeType: "image/jpeg",
      dataBase64: "iVBORw0KGgo=",
      width: 640,
      height: 480,
      createdAt: now,
    })
  );
  // Reject invalid mime type
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/media/media_bad`).set({
      userId: ALICE_UID,
      mimeType: "application/octet-stream",
      dataBase64: "abcd",
      width: 100,
      height: 100,
      createdAt: now,
    })
  );

  // Muse token create & revoke
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/muse_tokens/tok_1`).set({
      userId: ALICE_UID,
      label: "Muse Agent",
      tokenPrefix: "muse_9a3f",
      tokenHash: "0123456789abcdef".repeat(4),
      scopes: ["posts:write", "posts:read"],
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/muse_tokens/tok_1`).update({
      active: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Reject tokenHash tampering
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/muse_tokens/tok_1`).update({
      tokenHash: "f".repeat(64),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Reject raw short token instead of SHA-256 hash
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/muse_tokens/tok_bad`).set({
      userId: ALICE_UID,
      label: "Bad Token",
      tokenPrefix: "muse_bad",
      tokenHash: "muse_plaintext_secret",
      scopes: ["posts:write"],
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Preferences create & update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/preferences`).set({
      userId: ALICE_UID,
      themeId: "tokyo_night",
      frameStyle: "single",
      fontSizePreset: "standard",
      museRelayUrl: "https://relay.example.com/posts",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/preferences`).update({
      themeId: "amber",
      frameStyle: "double",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/preferences`).update({
      themeId: "invalid_theme",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("muse_posts is read-only for verified owner email and denied to everyone else", async () => {
  const OWNER_EMAIL = "moka010302@gmail.com";
  const now = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc("muse_posts/pama_1").set({
      author: "pama",
      externalId: "pama_1",
      text: "hello from pama #test",
      links: [{ url: "https://example.com", label: "ref" }],
      imageUrls: [],
      tags: ["test"],
      createdAt: now,
    });
  });

  // Unauthenticated cannot read or write
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("muse_posts").orderBy("createdAt", "desc").limit(100).get());
  await assertFails(unauthDb.doc("muse_posts/pama_1").get());
  await assertFails(unauthDb.doc("muse_posts/pama_2").set({ author: "pama", text: "hack" }));

  // Other signed-in verified user cannot read or write
  const otherDb = testEnv.authenticatedContext(BOB_UID, {
    email: "other@example.com",
    email_verified: true,
  }).firestore();
  await assertFails(otherDb.collection("muse_posts").orderBy("createdAt", "desc").limit(100).get());
  await assertFails(otherDb.doc("muse_posts/pama_1").get());
  await assertFails(otherDb.doc("muse_posts/pama_1").delete());

  // Unverified spoofed owner email must be denied (email spoofing test)
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: OWNER_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofDb.collection("muse_posts").orderBy("createdAt", "desc").limit(100).get());
  await assertFails(spoofDb.doc("muse_posts/pama_1").get());

  // Verified owner can list and get, matching Kotlin query, but cannot write/update/delete
  const ownerDb = testEnv.authenticatedContext("owner_uid", {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(ownerDb.collection("muse_posts").orderBy("createdAt", "desc").limit(100).get());
  await assertSucceeds(ownerDb.doc("muse_posts/pama_1").get());
  await assertFails(ownerDb.doc("muse_posts/pama_2").set({
    author: "pama",
    externalId: "pama_2",
    text: "client write denied",
    links: [],
    imageUrls: [],
    tags: [],
    createdAt: now,
  }));
  await assertFails(ownerDb.doc("muse_posts/pama_1").update({ text: "tampered" }));
  await assertFails(ownerDb.doc("muse_posts/pama_1").delete());
});
