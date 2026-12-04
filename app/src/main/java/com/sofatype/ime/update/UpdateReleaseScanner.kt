package com.sofatype.ime.update

internal class ReleaseScanner(private val text: String) {
    var pos: Int = 0

    fun atEnd(): Boolean = pos >= text.length

    fun skipWhitespace() {
        while (pos < text.length && text[pos] in " \t\r\n") pos++
    }

    fun expect(expected: Char) {
        if (pos >= text.length || text[pos] != expected) {
            throw UpdateReleaseParser.ParseException(message = "位置 $pos：期望 '$expected'")
        }
        pos++
    }

    fun peek(): Char {
        if (pos >= text.length) throw UpdateReleaseParser.ParseException(message = "输入提前结束")
        return text[pos]
    }

    fun skipNumber() {
        if (peek() == '-') pos++
        while (pos < text.length && (text[pos].isDigit() || text[pos] in ".eE+-")) pos++
    }

    fun requireLiteral(expected: String) {
        if (!text.startsWith(expected, pos)) {
            throw UpdateReleaseParser.ParseException(message = "位置 $pos：非法字面量（期望 $expected）")
        }
        pos += expected.length
    }

    @Suppress("CyclomaticComplexMethod")
    fun skipContainer(closer: Char, isObject: Boolean) {
        expect(if (isObject) '{' else '[')
        var depth = 1
        var inString = false
        while (pos < text.length) {
            val c = text[pos++]
            when {
                inString && c == '\\' -> if (pos < text.length) pos++
                c == '"' -> inString = !inString
                !inString && c == '{' || !inString && c == '[' -> depth++
                !inString && (c == '}' || c == ']') -> {
                    depth--
                    if (depth == 0) return
                }
            }
        }
        throw UpdateReleaseParser.ParseException(message = "嵌套结构未闭合（期望 $closer）")
    }
}

internal class ReleaseValueReader(
    private val text: String,
    private val scanner: ReleaseScanner,
) {

    fun parseBoolean(): Boolean =
        when {
            text.startsWith("true", scanner.pos) -> {
                scanner.pos += 4
                true
            }
            text.startsWith("false", scanner.pos) -> {
                scanner.pos += 5
                false
            }
            else -> throw UpdateReleaseParser.ParseException(message = "位置 ${scanner.pos}：期望 true / false")
        }

    fun parseStringOrNull(): String? {
        scanner.skipWhitespace()
        if (text.startsWith("null", scanner.pos)) {
            scanner.pos += 4
            return null
        }
        return parseString()
    }

    fun parseString(): String {
        scanner.expect('"')
        val out = StringBuilder()
        while (true) {
            if (scanner.pos >= text.length) throw UpdateReleaseParser.ParseException(message = "字符串未闭合")
            val c = text[scanner.pos++]
            when {
                c == '"' -> return out.toString()
                c == '\\' -> out.append(readEscape())
                c < ' ' -> throw UpdateReleaseParser.ParseException(message = "字符串含未转义控制字符")
                else -> out.append(c)
            }
        }
    }

    fun skipValue() {
        scanner.skipWhitespace()
        when (scanner.peek()) {
            '{' -> scanner.skipContainer('}', isObject = true)
            '[' -> scanner.skipContainer(']', isObject = false)
            '"' -> parseString()
            't' -> scanner.requireLiteral("true")
            'f' -> scanner.requireLiteral("false")
            'n' -> scanner.requireLiteral("null")
            '-', in '0'..'9' -> scanner.skipNumber()
            else -> throw UpdateReleaseParser.ParseException(message = "位置 ${scanner.pos}：非法值起始字符 '${scanner.peek()}'")
        }
    }

    private fun readEscape(): Char {
        if (scanner.pos >= text.length) throw UpdateReleaseParser.ParseException(message = "转义序列截断")
        val c = text[scanner.pos++]
        return when (c) {
            '"' -> '"'
            '\\' -> '\\'
            '/' -> '/'
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'u' -> readUnicodeEscape()
            else -> throw UpdateReleaseParser.ParseException(message = "非法转义字符：\\$c")
        }
    }

    private fun readUnicodeEscape(): Char {
        if (scanner.pos + 4 > text.length) throw UpdateReleaseParser.ParseException(message = "\\u 转义截断")
        val hex = text.substring(scanner.pos, scanner.pos + 4)
        scanner.pos += 4
        val code = hex.toIntOrNull(16)
            ?: throw UpdateReleaseParser.ParseException(message = "\\u 转义非十六进制：$hex")

        return code.toChar()
    }
}
