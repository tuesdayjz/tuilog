package com.example.data.export

import com.example.data.model.Post
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ExportService {
    private fun formatIso(date: Date?): String {
        if (date == null) return ""
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(date)
    }

    private fun formatLocal(date: Date?): String {
        if (date == null) return "----/--/-- --:--"
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return sdf.format(date)
    }

    fun toJson(posts: List<Post>): String {
        val root = JSONObject()
        root.put("app", "TuiLog")
        root.put("schemaVersion", 1)
        root.put("exportedAt", formatIso(Date()))
        root.put("count", posts.size)

        val arr = JSONArray()
        posts.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }.forEach { post ->
            val obj = JSONObject()
            obj.put("id", post.id)
            obj.put("text", post.text)
            obj.put("source", post.source)
            obj.put("pinned", post.pinned)
            obj.put("starred", post.starred)
            obj.put("replyCount", post.replyCount)
            if (!post.parentId.isNullOrBlank()) obj.put("parentId", post.parentId)
            if (!post.rootId.isNullOrBlank()) obj.put("rootId", post.rootId)
            if (!post.externalId.isNullOrBlank()) obj.put("externalId", post.externalId)
            obj.put("createdAt", formatIso(post.createdAt?.toDate()))
            obj.put("updatedAt", formatIso(post.updatedAt?.toDate()))

            val tagsArr = JSONArray()
            post.hashtags.forEach { tagsArr.put(it) }
            obj.put("hashtags", tagsArr)

            val linksArr = JSONArray()
            post.links.forEach { link ->
                linksArr.put(
                    JSONObject().apply {
                        put("url", link.url)
                        put("label", link.label)
                    }
                )
            }
            obj.put("links", linksArr)

            val imgsArr = JSONArray()
            post.imageRefs.forEach { imgsArr.put(it) }
            obj.put("imageRefs", imgsArr)

            arr.put(obj)
        }
        root.put("posts", arr)
        return root.toString(2)
    }

    fun toMarkdown(posts: List<Post>): String {
        val sb = StringBuilder()
        sb.appendLine("# TuiLog Export")
        sb.appendLine()
        sb.appendLine("- Exported: `${formatLocal(Date())}`")
        sb.appendLine("- Total logs: **${posts.size}**")
        sb.appendLine()
        sb.appendLine("---")
        sb.appendLine()

        val sorted = posts.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        val repliesByParent = sorted.filter { !it.parentId.isNullOrBlank() }
            .groupBy { it.parentId!! }
        val roots = sorted.filter { it.parentId.isNullOrBlank() }

        fun appendPost(post: Post, indent: String) {
            val flags = buildList {
                if (post.pinned) add("PIN")
                if (post.starred) add("STAR")
                add(post.parsedSource.badge)
            }.joinToString(" | ")
            val ts = formatLocal(post.createdAt?.toDate())
            sb.appendLine("${indent}### `[$flags]` $ts")
            if (post.text.isNotBlank()) {
                sb.appendLine()
                post.text.lines().forEach { line ->
                    sb.appendLine("$indent$line")
                }
            }
            if (post.links.isNotEmpty()) {
                sb.appendLine()
                post.links.forEach { link ->
                    val label = link.label.ifBlank { link.url }
                    sb.appendLine("${indent}- [$label](${link.url})")
                }
            }
            if (post.imageRefs.isNotEmpty()) {
                sb.appendLine()
                post.imageRefs.forEach { ref ->
                    sb.appendLine("${indent}- image: `$ref`")
                }
            }
            if (post.hashtags.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("${indent}Tags: ${post.hashtags.joinToString(" ") { "`#$it`" }}")
            }
            sb.appendLine()

            val children = repliesByParent[post.id]
                ?.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                .orEmpty()
            children.forEach { child ->
                appendPost(child, "$indent> ")
            }
        }

        roots.forEach { root ->
            appendPost(root, "")
            sb.appendLine("---")
            sb.appendLine()
        }
        return sb.toString().trimEnd() + "\n"
    }
}
