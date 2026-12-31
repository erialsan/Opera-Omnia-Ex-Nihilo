package ooen.core.data

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.IOException
import java.io.InputStream
import java.io.Reader
import java.math.BigDecimal
import org.apache.logging.log4j.LogManager

// Shared envelope fields parsed identically across all OOEN JSONC registries and recipes.
internal class EntryHeader {
    var id: String? = null
    var disabled = false
    var disabledSpecified = false
    var optional = false
    var required: Boolean? = null
    var conditions: List<Condition> = emptyList()

    val isOptional: Boolean
        get() = optional || required == false

    fun tryReadField(
        name: String,
        reader: JsonReader,
    ): Boolean =
        when (name) {
            "id" -> {
                id = reader.nextString()
                true
            }

            "disabled" -> {
                disabled = reader.nextBoolean()
                disabledSpecified = true
                true
            }

            "optional" -> {
                optional = reader.nextBoolean()
                true
            }

            "required" -> {
                required = reader.nextBoolean()
                true
            }

            "conditions" -> {
                conditions = ConditionEvaluator.readConditionList(reader)
                true
            }

            else -> {
                false
            }
        }

    fun conditionsPass(): Boolean =
        conditions.isEmpty() || ConditionEvaluator.evaluateAll(conditions)

    fun shouldLoad(): Boolean = !disabled && conditionsPass()
}

internal interface StagedRow<T : Any> {
    val header: EntryHeader

    fun readField(
        name: String,
        reader: JsonReader,
    )

    fun resolve(location: String): T?
}

internal object StreamingJson {
    private val logger = LogManager.getLogger("ooen_data")

    fun reportError(
        location: String,
        message: String,
        cause: Throwable? = null,
        policy: DataPolicy = DataPolicy.fromConfig(),
    ) {
        val full = "$location: $message"
        if (policy.strictRecipeErrors) {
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
        policy: DataPolicy = DataPolicy.fromConfig(),
        block: (JsonReader) -> T,
    ): T? =
        try {
            source.open().use { stream -> openReader(stream).use(block) }
        } catch (exception: IOException) {
            handleStreamFailure(logger, source.label, policy.strictRecipeErrors, exception)
            null
        } catch (exception: IllegalArgumentException) {
            handleStreamFailure(logger, source.label, policy.strictRecipeErrors, exception)
            null
        } catch (exception: IllegalStateException) {
            handleStreamFailure(logger, source.label, policy.strictRecipeErrors, exception)
            null
        }

    fun readStringList(source: DataSource): List<String> =
        read(source, DataPolicy(strictRecipeErrors = true)) { reader -> reader.nextStringList() }
            .orEmpty()

    fun <T : Any> loadStaged(
        sources: Iterable<DataSource>,
        strictOverride: Boolean? = null,
        policy: DataPolicy = DataPolicy.fromConfig(),
        rowFactory: () -> StagedRow<T>,
    ): StagedRegistry<T> {
        val staged = StagedRegistry<T>()
        for (source in sources) {
            forEachObjectInArray(source, strictOverride, policy) { location, reader ->
                val row = rowFactory()
                while (reader.hasNext()) {
                    val name = reader.nextName()
                    if (!row.header.tryReadField(name, reader)) row.readField(name, reader)
                }
                when {
                    row.header.disabled -> {
                        staged.disable(row.header.id)
                    }

                    row.header.shouldLoad() -> {
                        row.resolve(location)?.let { staged.put(row.header.id, it) }
                    }
                }
            }
        }
        return staged
    }

    fun forEachObjectInArray(
        source: DataSource,
        strictOverride: Boolean? = null,
        policy: DataPolicy = DataPolicy.fromConfig(),
        onEntry: (location: String, reader: JsonReader) -> Unit,
    ) {
        val strict = strictOverride ?: policy.strictRecipeErrors
        try {
            source.open().use { stream -> readArrayStream(stream, source.label, strict, onEntry) }
        } catch (exception: StrictEntryException) {
            throw exception.wrapped
        } catch (exception: IOException) {
            handleStreamFailure(logger, source.label, strict, exception)
        } catch (exception: IllegalStateException) {
            handleStreamFailure(logger, source.label, strict, exception)
        } catch (exception: IllegalArgumentException) {
            handleStreamFailure(logger, source.label, strict, exception)
        }
    }

    internal fun handleEntryError(
        location: String,
        message: String,
        cause: Throwable,
        strict: Boolean,
    ) {
        if (strict) {
            throw StrictEntryException(IllegalArgumentException("$location: $message", cause))
        }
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
}

private fun handleStreamFailure(
    logger: org.apache.logging.log4j.Logger,
    label: String,
    strict: Boolean,
    exception: Exception,
) {
    if (strict) throw IllegalArgumentException("$label: ${exception.message}", exception)
    logger.warn("Failed to parse {}: {}", label, exception.message)
}

private fun openReader(stream: InputStream): DepthTrackingJsonReader =
    DepthTrackingJsonReader(JsoncReader(stream.bufferedReader(Charsets.UTF_8))).apply {
        isLenient = true
    }

private fun readArrayStream(
    stream: InputStream,
    label: String,
    strict: Boolean,
    onEntry: (location: String, reader: JsonReader) -> Unit,
) {
    openReader(stream).use { reader ->
        if (reader.peek() == JsonToken.END_DOCUMENT) return
        reader.beginArray()
        var index = 0
        while (reader.hasNext()) {
            index++
            readArrayElement(reader, "$label, entry $index", strict, onEntry)
        }
        reader.endArray()
    }
}

private fun readArrayElement(
    reader: DepthTrackingJsonReader,
    location: String,
    strict: Boolean,
    onEntry: (location: String, reader: JsonReader) -> Unit,
) {
    val token = reader.peek()
    if (token != JsonToken.BEGIN_OBJECT) {
        reader.skipValue()
        StreamingJson.handleEntryError(
            location,
            "Expected JSON object but found $token",
            IllegalStateException("Expected object, found $token"),
            strict,
        )
        return
    }
    val entryDepth = reader.depth
    reader.beginObject()
    try {
        onEntry(location, reader)
        drainObject(reader)
    } catch (exception: IllegalArgumentException) {
        recoverObject(reader, entryDepth)
        StreamingJson.handleEntryError(location, exception.message.orEmpty(), exception, strict)
    } catch (exception: IllegalStateException) {
        recoverObject(reader, entryDepth)
        StreamingJson.handleEntryError(location, exception.message.orEmpty(), exception, strict)
    } catch (exception: UnsupportedOperationException) {
        recoverObject(reader, entryDepth)
        StreamingJson.handleEntryError(location, exception.message.orEmpty(), exception, strict)
    } catch (exception: ArithmeticException) {
        recoverObject(reader, entryDepth)
        StreamingJson.handleEntryError(location, exception.message.orEmpty(), exception, strict)
    } catch (exception: IOException) {
        recoverObject(reader, entryDepth)
        StreamingJson.handleEntryError(location, exception.message.orEmpty(), exception, strict)
    }
}

private fun drainObject(reader: JsonReader) {
    while (reader.hasNext()) {
        reader.nextName()
        reader.skipValue()
    }
    reader.endObject()
}

private fun recoverObject(
    reader: DepthTrackingJsonReader,
    targetDepth: Int,
) {
    runCatching {
        while (reader.depth > targetDepth) {
            when (reader.peek()) {
                JsonToken.END_DOCUMENT -> return
                JsonToken.NAME -> reader.nextName()
                JsonToken.END_ARRAY -> reader.endArray()
                JsonToken.END_OBJECT -> reader.endObject()
                else -> reader.skipValue()
            }
        }
    }
}

private class DepthTrackingJsonReader(source: Reader) : JsonReader(source) {
    var depth = 0
        private set

    override fun beginObject() {
        super.beginObject()
        depth++
    }

    override fun endObject() {
        super.endObject()
        depth--
    }

    override fun beginArray() {
        super.beginArray()
        depth++
    }

    override fun endArray() {
        super.endArray()
        depth--
    }
}

private class StrictEntryException(val wrapped: IllegalArgumentException) :
    RuntimeException(wrapped)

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
            cbuf[off + written++] = Char(ch)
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
        val c = Char(ch)
        return if (inString) {
            advanceStringState(c)
            ch
        } else {
            filterOutsideString(c, ch)
        }
    }

    private fun advanceStringState(c: Char) {
        if (escaped) {
            escaped = false
        } else if (c == '\\') {
            escaped = true
        } else if (c == '"') {
            inString = false
        }
    }

    private fun filterOutsideString(
        c: Char,
        ch: Int,
    ): Int =
        when (c) {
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

    private fun handleSlash(): Int {
        val next = readRaw()
        return when (next) {
            '/'.code -> {
                skipLineComment()
            }

            '*'.code -> {
                val newlines = skipBlockComment()
                if (newlines.isNotEmpty()) {
                    pushBack(newlines)
                    nextFilteredChar()
                } else {
                    ' '.code
                }
            }

            else -> {
                if (next >= 0) pushBack(Char(next).toString())
                '/'.code
            }
        }
    }

    private fun skipLineComment(): Int {
        var cur = readRaw()
        while (cur >= 0 && cur != '\n'.code) cur = readRaw()
        return if (cur < 0) -1 else cur
    }

    private fun skipBlockComment(): StringBuilder {
        val newlines = StringBuilder()
        var prev = 0
        var cur = readRaw()
        while (cur >= 0 && !(prev == '*'.code && cur == '/'.code)) {
            if (cur == '\n'.code) newlines.append('\n')
            prev = cur
            cur = readRaw()
        }
        return newlines
    }

    private fun handleComma(): Int {
        val lookahead = StringBuilder()
        var trailing = false
        var done = false
        while (!done) {
            val next = readRaw()
            if (next < 0) {
                done = true
            } else {
                val c = Char(next)
                when {
                    c.isWhitespace() -> lookahead.append(c)
                    c == '/' -> done = !consumeCommentInto(lookahead)
                    c == '}' || c == ']' -> {
                        lookahead.append(c)
                        trailing = true
                        done = true
                    }
                    else -> {
                        lookahead.append(c)
                        done = true
                    }
                }
            }
        }
        pushBack(lookahead)
        return if (trailing) nextFilteredChar() else ','.code
    }

    private fun consumeCommentInto(target: StringBuilder): Boolean {
        val after = readRaw()
        return when (after) {
            '/'.code -> {
                if (skipLineComment() == '\n'.code) target.append('\n')
                true
            }

            '*'.code -> {
                target.append(skipBlockComment())
                true
            }

            else -> {
                target.append('/')
                if (after >= 0) target.append(Char(after))
                false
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
