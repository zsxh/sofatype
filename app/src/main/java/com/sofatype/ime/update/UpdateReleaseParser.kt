package com.sofatype.ime.update

data class UpdateRelease(

    val tag: String,

    val notes: String,

    val apkUrl: String,
)

object UpdateReleaseParser {

    class ParseException(
        val reason: UpdateFailureReason = UpdateFailureReason.PARSE,
        message: String,
    ) : Exception(message)

    fun parse(text: String): UpdateRelease {
        val parser = Parser(text)
        val release = parser.parseDocument()
        parser.scanner.skipWhitespace()
        if (!parser.scanner.atEnd()) throw ParseException(message = "数组结束后存在多余内容")
        return release
    }

    internal class Parser(private val text: String) {
        val scanner = ReleaseScanner(text)
        private val reader = ReleaseValueReader(text, scanner)

        @Suppress("ThrowsCount")
        fun parseDocument(): UpdateRelease {
            scanner.skipWhitespace()
            if (scanner.peek() == '{') {
                // /releases/latest 单对象形状：最新发布直接给出，不可用（draft/prerelease/空 tag）即失败
                return parseReleaseObject()
                    ?: throw ParseException(message = "latest 发布不可用（draft/prerelease/空 tag）")
            }
            scanner.expect('[')
            scanner.skipWhitespace()
            if (scanner.peek() == ']') throw ParseException(message = "发布列表为空")
            while (true) {
                scanner.skipWhitespace()
                val candidate = parseReleaseObject()
                scanner.skipWhitespace()
                when (scanner.peek()) {
                    ',' -> scanner.pos++
                    ']' -> {
                        scanner.pos++
                        return candidate
                            ?: throw ParseException(message = "发布列表无可用条目")
                    }
                    else ->
                        throw ParseException(
                            message = "位置 ${scanner.pos}：期望 ',' 或 ']'，实际 '${scanner.peek()}'",
                        )
                }

                if (candidate != null) {
                    skipRemainingArrayElements()
                    return candidate
                }
            }
        }

        private fun skipRemainingArrayElements() {
            while (true) {
                scanner.skipWhitespace()
                if (scanner.peek() == ']') {
                    scanner.pos++
                    return
                }
                reader.skipValue()
                scanner.skipWhitespace()
                when (scanner.peek()) {
                    ',' -> scanner.pos++
                    ']' -> {
                        scanner.pos++
                        return
                    }
                    else ->
                        throw ParseException(
                            message = "位置 ${scanner.pos}：期望 ',' 或 ']'，实际 '${scanner.peek()}'",
                        )
                }
            }
        }

        private fun parseReleaseObject(): UpdateRelease? {
            scanner.expect('{')
            var tag: String? = null
            var notes: String? = null
            var draft = false
            var prerelease = false
            var apkUrl: String? = null
            scanner.skipWhitespace()
            if (scanner.peek() == '}') {
                scanner.pos++
                return releaseOrNull(tag, notes, draft, prerelease, apkUrl)
            }
            while (true) {
                scanner.skipWhitespace()
                val key = reader.parseString()
                scanner.skipWhitespace()
                scanner.expect(':')
                scanner.skipWhitespace()
                when (key) {
                    "tag_name" -> tag = reader.parseStringOrNull()
                    "body" -> notes = reader.parseStringOrNull()
                    "draft" -> draft = reader.parseBoolean()
                    "prerelease" -> prerelease = reader.parseBoolean()
                    "assets" -> apkUrl = parseAssetsAndPickApk()
                    else -> reader.skipValue()
                }
                scanner.skipWhitespace()
                when (scanner.peek()) {
                    ',' -> scanner.pos++
                    '}' -> {
                        scanner.pos++
                        return releaseOrNull(tag, notes, draft, prerelease, apkUrl)
                    }
                    else ->
                        throw ParseException(
                            message = "位置 ${scanner.pos}：期望 ',' 或 '}'，实际 '${scanner.peek()}'",
                        )
                }
            }
        }

        private fun releaseOrNull(
            tag: String?,
            notes: String?,
            draft: Boolean,
            prerelease: Boolean,
            apkUrl: String?,
        ): UpdateRelease? {
            val cleanTag = tag?.trim().orEmpty()
            if (draft || prerelease || cleanTag.isEmpty()) return null
            val url = apkUrl?.trim().orEmpty()
            if (url.isEmpty()) {
                throw ParseException(
                    reason = UpdateFailureReason.NO_APK_ASSET,
                    message = "发布 $cleanTag 缺少 .apk 下载资产",
                )
            }
            return UpdateRelease(tag = cleanTag, notes = notes.orEmpty(), apkUrl = url)
        }

        private fun parseAssetsAndPickApk(): String? {
            scanner.expect('[')
            var picked: String? = null
            scanner.skipWhitespace()
            if (scanner.peek() == ']') {
                scanner.pos++
                return null
            }
            while (true) {
                scanner.skipWhitespace()
                val assetUrl = parseAssetObject()
                if (picked == null && assetUrl != null) picked = assetUrl
                scanner.skipWhitespace()
                when (scanner.peek()) {
                    ',' -> scanner.pos++
                    ']' -> {
                        scanner.pos++
                        return picked
                    }
                    else ->
                        throw ParseException(
                            message = "位置 ${scanner.pos}：期望 ',' 或 ']'，实际 '${scanner.peek()}'",
                        )
                }
            }
        }

        private fun parseAssetObject(): String? {
            scanner.expect('{')
            var name: String? = null
            var url: String? = null
            scanner.skipWhitespace()
            if (scanner.peek() == '}') {
                scanner.pos++
                return null
            }
            while (true) {
                scanner.skipWhitespace()
                val key = reader.parseString()
                scanner.skipWhitespace()
                scanner.expect(':')
                scanner.skipWhitespace()
                when (key) {
                    "name" -> name = reader.parseStringOrNull()
                    "browser_download_url" -> url = reader.parseStringOrNull()
                    else -> reader.skipValue()
                }
                scanner.skipWhitespace()
                when (scanner.peek()) {
                    ',' -> scanner.pos++
                    '}' -> {
                        scanner.pos++
                        return url
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() && name?.trim()?.lowercase()?.endsWith(".apk") == true }
                    }
                    else ->
                        throw ParseException(
                            message = "位置 ${scanner.pos}：期望 ',' 或 '}'，实际 '${scanner.peek()}'",
                        )
                }
            }
        }
    }
}
