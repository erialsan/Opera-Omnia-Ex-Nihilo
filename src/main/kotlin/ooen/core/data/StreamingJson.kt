package ooen.core.data

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import java.math.BigDecimal
import ooen.fundamentum.FundamentumConfig
import org.apache.logging.log4j.LogManager

internal object StreamingJson {
    private val logger = LogManager.getLogger("ooen_data")

    fun reportError(
        location: String,
        message: String,
        cause: Throwable? = null,
    ) {
        val full = "$location: $message"
        if (FundamentumConfig.data.strictRecipeErrors) {
            throw IllegalArgumentException(full, cause)
        }
        if (cause != null) {
            logger.warn("{} ({})", full, cause.message)
        } else {
            logger.warn("{}", full)
        }
    }

    fun <T> read(
        source: DataSource,
        block: (JsonReader) -> T,
    ): T? =
        try {
            source.open().use { stream ->
                openReader(stream).use { reader -> block(reader) }
            }
        } catch (exception: Exception) {
            if (FundamentumConfig.data.strictRecipeErrors) {
                throw IllegalArgumentException(
                    "${source.label}: ${exception.message}",
                    exception,
                )
            }
            logger.warn("Failed to parse {}: {}", source.label, exception.message)
            null
        }

    fun forEachObjectInArray(
        source: DataSource,
        strictOverride: Boolean? = null,
        onEntry: (location: String, reader: JsonReader) -> Unit,
    ) {
        val strict = strictOverride ?: FundamentumConfig.data.strictRecipeErrors
        try {
            source.open().use { stream ->
                openReader(stream).use { reader ->
                    if (reader.peek() == JsonToken.END_DOCUMENT) return
                    reader.beginArray()
                    var index = 0
                    while (reader.hasNext()) {
                        index++
                        val location = "${source.label}, entry $index"
                        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                            val token = reader.peek()
                            reader.skipValue()
                            handleEntryError(
                                location,
                                "Expected JSON object but found $token",
                                IllegalStateException("Expected object, found $token"),
                                strict,
                            )
                            continue
                        }
                        reader.beginObject()
                        try {
                            onEntry(location, reader)
                            while (reader.hasNext()) {
                                reader.nextName()
                                reader.skipValue()
                            }
                            reader.endObject()
                        } catch (exception: Exception) {
                            // Consume any remaining fields inside the failed object so following
                            // entries still parse.
                            runCatching {
                                while (reader.peek() != JsonToken.END_OBJECT) {
                                    if (reader.peek() == JsonToken.NAME) reader.nextName()
                                    reader.skipValue()
                                }
                                reader.endObject()
                            }
                            handleEntryError(
                                location,
                                exception.message ?: exception.javaClass.simpleName,
                                exception,
                                strict,
                            )
                        }
                    }
                    reader.endArray()
                }
            }
        } catch (exception: Exception) {
            if (strict) {
                if (
                    exception is IllegalArgumentException &&
                        exception.message?.startsWith(source.label) == true
                ) {
                    throw exception
                }
                throw IllegalArgumentException("${source.label}: ${exception.message}", exception)
            }
            logger.warn("Failed to parse {}: {}", source.label, exception.message)
        }
    }

    private fun handleEntryError(
        location: String,
        message: String,
        cause: Throwable,
        strict: Boolean,
    ) {
        if (strict) throw IllegalArgumentException("$location: $message", cause)
        logger.warn("{}: {}", location, message)
    }

    fun JsonReader.nextIntExact(): Int = BigDecimal(nextString()).intValueExact()

    fun JsonReader.nextDoubleFinite(): Double {
        val value = nextDouble()
        require(value.isFinite()) { "Expected finite number, got $value" }
        return value
    }

    fun JsonReader.nextFloatFinite(): Float {
        val value = nextDouble().toFloat()
        require(value.isFinite()) { "Expected finite number, got $value" }
        return value
    }

    fun JsonReader.nextStringList(): List<String> {
        val result = mutableListOf<String>()
        beginArray()
        while (hasNext()) result.add(nextString())
        endArray()
        return result
    }

    private fun openReader(stream: InputStream): JsonReader =
        JsonReader(JsoncReader(BufferedReader(InputStreamReader(stream, Charsets.UTF_8)))).apply {
            isLenient = true
        }

    fun JsonReader.nextStringOrNull(): String? =
        if (peek() == JsonToken.NULL) {
            nextNull()
            null
        } else {
            nextString()
        }
}

// Streaming filter that strips //, /* */ comments and trailing commas before } or ] without
// building a DOM.
private class JsoncReader(private val source: Reader) : Reader() {
    private val pushback = StringBuilder()
    private var pushbackIndex = 0
    private var inString = false
    private var escaped = false
    private var eof = false

    override fun read(
        cbuf: CharArray,
        off: Int,
        len: Int,
    ): Int {
        if (len == 0) return 0
        var written = 0
        while (written < len) {
            val ch = nextFilteredChar()
            if (ch < 0) break
            cbuf[off + written++] = ch.toChar()
        }
        return if (written == 0) -1 else written
    }

    override fun close() {
        source.close()
    }

    private fun pushBack(chars: CharSequence) {
        if (chars.isEmpty()) return
        if (pushbackIndex > 0) {
            pushback.delete(0, pushbackIndex)
            pushbackIndex = 0
        }
        pushback.insert(0, chars)
    }

    private fun nextFilteredChar(): Int {
        val ch = readRaw()
        if (ch < 0) return -1
        val c = ch.toChar()
        if (inString) {
            if (escaped) {
                escaped = false
            } else if (c == '\\') {
                escaped = true
            } else if (c == '"') {
                inString = false
            }
            return ch
        }
        return when (c) {
            '"' -> {
                inString = true
                ch
            }

            '/' -> {
                handleSlash()
            }

            ',' -> {
                handleComma()
            }

            else -> {
                ch
            }
        }
    }

    private fun handleSlash(): Int {
        val next = readRaw()
        return when (next.toChar()) {
            '/' -> {
                var cur = readRaw()
                while (cur >= 0 && cur != '\n'.code) cur = readRaw()
                if (cur < 0) -1 else cur
            }

            '*' -> {
                val newlines = StringBuilder()
                var prev = 0
                var cur = readRaw()
                while (cur >= 0 && !(prev == '*'.code && cur == '/'.code)) {
                    if (cur == '\n'.code) newlines.append('\n')
                    prev = cur
                    cur = readRaw()
                }
                if (newlines.isNotEmpty()) {
                    pushBack(newlines)
                    nextFilteredChar()
                } else {
                    ' '.code
                }
            }

            else -> {
                if (next >= 0) pushBack(next.toChar().toString())
                '/'.code
            }
        }
    }

    private fun handleComma(): Int {
        val lookahead = StringBuilder()
        while (true) {
            val next = readRaw()
            if (next < 0) {
                pushBack(lookahead)
                return ','.code
            }
            val c = next.toChar()
            when {
                c.isWhitespace() -> {
                    lookahead.append(c)
                }

                c == '/' -> {
                    val after = readRaw()
                    if (after == '/'.code) {
                        var cur = readRaw()
                        while (cur >= 0 && cur != '\n'.code) cur = readRaw()
                        if (cur == '\n'.code) lookahead.append('\n')
                    } else if (after == '*'.code) {
                        var prev = 0
                        var cur = readRaw()
                        while (cur >= 0 && !(prev == '*'.code && cur == '/'.code)) {
                            if (cur == '\n'.code) lookahead.append('\n')
                            prev = cur
                            cur = readRaw()
                        }
                    } else {
                        lookahead.append('/')
                        if (after >= 0) lookahead.append(after.toChar())
                        pushBack(lookahead)
                        return ','.code
                    }
                }

                c == '}' || c == ']' -> {
                    // Trailing comma before closing delimiter: drop comma, keep whitespace/newlines
                    // for line numbers.
                    lookahead.append(c)
                    pushBack(lookahead)
                    return nextFilteredChar()
                }

                else -> {
                    lookahead.append(c)
                    pushBack(lookahead)
                    return ','.code
                }
            }
        }
    }

    private fun readRaw(): Int {
        if (pushbackIndex < pushback.length) {
            val ch = pushback[pushbackIndex++].code
            if (pushbackIndex == pushback.length) {
                pushback.setLength(0)
                pushbackIndex = 0
            }
            return ch
        }
        if (eof) return -1
        val ch = source.read()
        if (ch < 0) eof = true
        return ch
    }
}
