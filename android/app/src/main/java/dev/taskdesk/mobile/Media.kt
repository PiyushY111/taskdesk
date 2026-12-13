package dev.taskdesk.mobile

import dev.taskdesk.mobile.api.ChatEvent

/** Images and videos in the chat, like `Media` in ios/Taskdesk/TaskDetailView.swift. Pure, tested. */
object Media {
    private val EXTS = setOf("mp4", "webm", "mov", "png", "jpg", "jpeg", "gif", "webp")
    private val VIDEO = setOf("mp4", "webm", "mov")

    private fun ext(p: String) = p.substringAfterLast('/').substringAfterLast('.', "").lowercase()
    fun isMedia(p: String) = ext(p) in EXTS
    fun isVideo(p: String) = ext(p) in VIDEO

    /** The card's media plus file:// links to an image or a video (as on the computer). */
    fun of(e: ChatEvent): List<String> {
        val fromLinks = e.links.orEmpty().map { it.url }.filter { it.startsWith("file://") && isMedia(it) }
            .map { java.net.URLDecoder.decode(it.removePrefix("file://").replace("+", "%2B"), "UTF-8") }
        return (e.media.orEmpty() + fromLinks).distinct()
    }
}

/** The file list a composer appends to a message ("Attached files …"), the same text as web/Attach.tsx. Pure, tested. */
object Attachments {
    const val MARKER = "Attached files (open them with the Read tool):"

    /** An image's number after its path ("/x.png (image #2)", web/imagerefs.ts); not part of the path. */
    private val IMAGE_NUMBER = Regex("""\s+\(image #\d+\)$""")

    /** The message with the saved files' paths after it. */
    fun compose(text: String, paths: List<String>): String =
        if (paths.isEmpty()) text.trim() else "$text\n\n$MARKER\n${paths.joinToString("\n") { "- $it" }}".trim()

    /** A message cut at its file list: the text before it, its "- path" lines (right under the marker) and the text after
     *  it (a voice message's transcript). Null: no list. */
    private fun cut(text: String): Triple<String, List<String>, String>? {
        val at = text.indexOf("$MARKER\n- ")
        if (at < 0) return null
        val rest = text.substring(at + MARKER.length + 1).split("\n")
        val list = rest.takeWhile { it.startsWith("- ") }
        return Triple(text.substring(0, at).trim(), list, rest.drop(list.size).joinToString("\n").trim())
    }

    /** The person's text and the files of a message. The same rule as web/imagerefs.ts splitAttachments; both run the
     *  `files` cases of web/picker.cases.json. */
    fun split(text: String): Pair<String, List<String>> {
        val (before, list, after) = cut(text) ?: return text to emptyList()
        val files = list.map { it.removePrefix("- ").trim().replace(IMAGE_NUMBER, "") }.filter { it.isNotEmpty() }
        return listOf(before, after).filter { it.isNotEmpty() }.joinToString("\n\n") to files
    }

    /** Which file each image number names ("- /x.png (image #2)" → 2 to "/x.png"). */
    fun imageRefs(text: String): Map<Int, String> {
        val (_, list, _) = cut(text) ?: return emptyMap()
        return list.mapNotNull { line ->
            NUMBERED.find(line.removePrefix("- ").trim())?.let { m -> m.groupValues[2].toInt() to m.groupValues[1] }
        }.toMap()
    }
    private val NUMBERED = Regex("""^(.*\S)\s+\(image #(\d+)\)$""")

    /** The text split around "[image #n]" labels: each part is its text and, for a label, its number (web refParts). */
    fun refParts(body: String): List<Pair<String, Int?>> {
        val out = mutableListOf<Pair<String, Int?>>()
        var last = 0
        for (m in REF.findAll(body)) {
            if (m.range.first > last) out += body.substring(last, m.range.first) to null
            out += m.value to m.groupValues[1].toInt()
            last = m.range.last + 1
        }
        if (last < body.length) out += body.substring(last) to null
        return out
    }
    private val REF = Regex("""\[image #(\d+)\]""")
}
