package com.panda.kit.update.testing

internal sealed interface JsonValue {
    data object NullValue : JsonValue
    data class BooleanValue(val value: Boolean) : JsonValue
    data class NumberValue(val rawNumber: String) : JsonValue
    data class StringValue(val value: String) : JsonValue
    data class ArrayValue(val elements: List<JsonValue>) : JsonValue
    data class ObjectValue(val entries: Map<String, JsonValue>) : JsonValue
}

internal class JsonObjectTokenizer(private val source: String) {
    private var cursorIndex: Int = 0

    internal fun parseRootObject(): Map<String, JsonValue> {
        skipWhitespace()
        val rootObject = parseObject()
        skipWhitespace()
        if (cursorIndex != source.length) {
            throw IllegalArgumentException("Unexpected trailing characters in JSON.")
        }
        return rootObject.entries
    }

    private fun parseValue(): JsonValue {
        skipWhitespace()
        val currentChar = source.getOrNull(cursorIndex)
            ?: throw IllegalArgumentException("Unexpected end of JSON input.")
        return when {
            currentChar == '{' -> parseObject()
            currentChar == '[' -> parseArray()
            currentChar == '"' -> JsonValue.StringValue(parseString())
            currentChar == 't' || currentChar == 'f' -> parseBoolean()
            currentChar == 'n' -> parseNull()
            currentChar == '-' || currentChar.isDigit() -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected JSON token '$currentChar'.")
        }
    }

    private fun parseObject(): JsonValue.ObjectValue {
        expectChar('{')
        skipWhitespace()
        val resultEntries = LinkedHashMap<String, JsonValue>()
        if (source.getOrNull(cursorIndex) == '}') {
            cursorIndex += 1
            return JsonValue.ObjectValue(resultEntries)
        }
        while (true) {
            skipWhitespace()
            val entryKey = parseString()
            skipWhitespace()
            expectChar(':')
            val entryValue = parseValue()
            resultEntries[entryKey] = entryValue
            skipWhitespace()
            when (val separator = source.getOrNull(cursorIndex)) {
                ',' -> cursorIndex += 1
                '}' -> {
                    cursorIndex += 1
                    return JsonValue.ObjectValue(resultEntries)
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' in JSON object, got '$separator'.")
            }
        }
    }

    private fun parseArray(): JsonValue.ArrayValue {
        expectChar('[')
        skipWhitespace()
        val elements = mutableListOf<JsonValue>()
        if (source.getOrNull(cursorIndex) == ']') {
            cursorIndex += 1
            return JsonValue.ArrayValue(elements)
        }
        while (true) {
            elements.add(parseValue())
            skipWhitespace()
            when (val separator = source.getOrNull(cursorIndex)) {
                ',' -> cursorIndex += 1
                ']' -> {
                    cursorIndex += 1
                    return JsonValue.ArrayValue(elements)
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' in JSON array, got '$separator'.")
            }
        }
    }

    private fun parseString(): String {
        expectChar('"')
        val builder = StringBuilder()
        while (cursorIndex < source.length) {
            val currentChar = source.getOrNull(cursorIndex)
                ?: throw IllegalArgumentException("Unterminated JSON string.")
            cursorIndex += 1
            if (currentChar == '"') {
                return builder.toString()
            }
            if (currentChar == '\\') {
                val escapedChar = source.getOrNull(cursorIndex)
                    ?: throw IllegalArgumentException("Unterminated escape sequence in JSON string.")
                cursorIndex += 1
                when (escapedChar) {
                    '"', '\\', '/' -> builder.append(escapedChar)
                    'b' -> builder.append('\b')
                    'f' -> builder.append('\u000C')
                    'n' -> builder.append('\n')
                    'r' -> builder.append('\r')
                    't' -> builder.append('\t')
                    'u' -> {
                        val hexEndIndex = cursorIndex + UNICODE_HEX_LENGTH
                        if (hexEndIndex > source.length) {
                            throw IllegalArgumentException("Invalid unicode escape in JSON string.")
                        }
                        val hexSlice = source.substring(cursorIndex, hexEndIndex)
                        val codePoint = hexSlice.toIntOrNull(HEX_RADIX)
                            ?: throw IllegalArgumentException("Invalid unicode hex '$hexSlice'.")
                        builder.append(codePoint.toChar())
                        cursorIndex = hexEndIndex
                    }
                    else -> throw IllegalArgumentException("Unsupported escape '\\$escapedChar'.")
                }
            } else {
                builder.append(currentChar)
            }
        }
        throw IllegalArgumentException("Unterminated JSON string literal.")
    }

    private fun parseBoolean(): JsonValue.BooleanValue = when {
        source.startsWith(LITERAL_TRUE, cursorIndex) -> {
            cursorIndex += LITERAL_TRUE.length
            JsonValue.BooleanValue(true)
        }
        source.startsWith(LITERAL_FALSE, cursorIndex) -> {
            cursorIndex += LITERAL_FALSE.length
            JsonValue.BooleanValue(false)
        }
        else -> throw IllegalArgumentException("Invalid boolean token in JSON.")
    }

    private fun parseNull(): JsonValue.NullValue {
        if (source.startsWith(LITERAL_NULL, cursorIndex)) {
            cursorIndex += LITERAL_NULL.length
            return JsonValue.NullValue
        }
        throw IllegalArgumentException("Invalid null token in JSON.")
    }

    private fun parseNumber(): JsonValue.NumberValue {
        val startIndex = cursorIndex
        if (source.getOrNull(cursorIndex) == '-') {
            cursorIndex += 1
        }
        val firstDigit = source.getOrNull(cursorIndex)
        if (firstDigit == null || !firstDigit.isDigit()) {
            throw IllegalArgumentException("Invalid number literal in JSON.")
        }
        while (source.getOrNull(cursorIndex)?.let { charCandidate ->
                charCandidate.isDigit() ||
                    charCandidate == '.' ||
                    charCandidate == 'e' ||
                    charCandidate == 'E' ||
                    charCandidate == '+' ||
                    charCandidate == '-'
            } == true
        ) {
            cursorIndex += 1
        }
        val rawNumber = source.substring(startIndex, cursorIndex)
        if (rawNumber.toDoubleOrNull() == null) {
            throw IllegalArgumentException("Invalid numeric value '$rawNumber'.")
        }
        return JsonValue.NumberValue(rawNumber)
    }

    private fun expectChar(expectedChar: Char) {
        val actualChar = source.getOrNull(cursorIndex)
        if (actualChar != expectedChar) {
            throw IllegalArgumentException("Expected '$expectedChar' but found '$actualChar'.")
        }
        cursorIndex += 1
    }

    private fun skipWhitespace() {
        while (source.getOrNull(cursorIndex)?.isWhitespace() == true) {
            cursorIndex += 1
        }
    }

    private companion object {
        private const val UNICODE_HEX_LENGTH: Int = 4
        private const val HEX_RADIX: Int = 16
        private const val LITERAL_TRUE: String = "true"
        private const val LITERAL_FALSE: String = "false"
        private const val LITERAL_NULL: String = "null"
    }
}
