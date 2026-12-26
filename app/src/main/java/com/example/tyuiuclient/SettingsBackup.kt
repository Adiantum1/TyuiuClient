package com.example.tyuiuclient

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.StringReader
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest

internal const val SETTINGS_BACKUP_MAX_BYTES = 2 * 1024 * 1024

internal data class BackupAppearance(
    val bgMode: Int?,
    val particlesOverlay: Boolean,
    val parallax: Boolean,
    val splashes: Boolean,
    val autoPalette: Boolean,
    val manualPrimary: Int,
    val manualSecondary: Int,
    val themeMode: AppThemeMode? = null,
    val accentPalette: AccentPaletteConfig? = null
)

internal data class BackupAccountSettings(
    val fingerprint: String?,
    val hiddenCourses: Set<String>,
    val hiddenGrades: Set<String>,
    val hiddenEvents: Set<String>,
    val subgroup: String? = null,
    val tags: Map<String, List<String>>? = null,
    val sort: Map<String, CourseActivitySort>? = null
) {
    fun matches(accountId: String): Boolean =
        accountId.isNotBlank() && (fingerprint == null || fingerprint == settingsAccountFingerprint(accountId))
}

internal data class SettingsBackup(
    val tiles: List<TileType>,
    val appearance: BackupAppearance? = null,
    val account: BackupAccountSettings? = null,
    val legacy: Boolean = false
)

internal fun settingsAccountFingerprint(accountId: String): String =
    MessageDigest.getInstance("SHA-256").digest(accountId.trim().lowercase().toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

internal object SettingsBackupCodec {
    private const val FORMAT = "tyuiu-client-settings"
    private const val VERSION = 1
    private val hashPattern = Regex("[a-f0-9]{64}")
    private val idPattern = Regex("[A-Za-z0-9_:-]{1,128}")
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    fun encode(backup: SettingsBackup): String {
        require(!backup.legacy)
        val root = JsonObject().apply {
            addProperty("format", FORMAT)
            addProperty("version", VERSION)
            add("tiles", strings(backup.tiles.map { it.name }))
            backup.appearance?.let { a -> add("appearance", JsonObject().apply {
                a.bgMode?.let { addProperty("bgMode", it) }
                addProperty("particlesOverlay", a.particlesOverlay)
                addProperty("parallax", a.parallax)
                addProperty("splashes", a.splashes)
                addProperty("autoPalette", a.autoPalette)
                addProperty("manualPrimary", a.manualPrimary)
                addProperty("manualSecondary", a.manualSecondary)
                a.themeMode?.let { addProperty("themeMode", it.id) }
                a.accentPalette?.let { add("accentPalette", accentPaletteJson(it)) }
            }) }
            backup.account?.let { a -> add("account", JsonObject().apply {
                addProperty("fingerprint", requireNotNull(a.fingerprint))
                add("hiddenCourses", strings(a.hiddenCourses.sorted()))
                add("hiddenGrades", strings(a.hiddenGrades.sorted()))
                add("hiddenEvents", strings(a.hiddenEvents.sorted()))
                a.subgroup?.let { addProperty("subgroup", it) }
                a.tags?.let { tags -> add("tags", JsonObject().apply {
                    tags.toSortedMap().forEach { (key, values) -> add(key, strings(values)) }
                }) }
                a.sort?.let { sort -> add("sort", JsonObject().apply {
                    sort.toSortedMap().forEach { (key, value) -> addProperty(key, value.name) }
                }) }
            }) }
        }
        return gson.toJson(root).also { decode(it) }
    }

    /** Decode before mutating any preferences. Strict JSON, no duplicate keys or trailing text. */
    fun decode(raw: String): SettingsBackup {
        require(raw.toByteArray(Charsets.UTF_8).size <= SETTINGS_BACKUP_MAX_BYTES) { "Файл слишком большой (максимум 2 МБ)" }
        val root = try {
            JsonReader(StringReader(raw.removePrefix("\uFEFF"))).use { reader ->
                reader.strictness = Strictness.STRICT
                val result = readValue(reader, 0)
                require(reader.peek() == JsonToken.END_DOCUMENT)
                result.asJsonObject
            }
        } catch (_: Exception) {
            throw IllegalArgumentException("Некорректный JSON")
        }
        val legacy = !root.has("format") && !root.has("version")
        val tiles = readTiles(root)
        if (legacy) {
            root.onlyKeys("tiles", "hiddenCourses", "hiddenGrades", "hiddenEvents")
            return SettingsBackup(
                tiles = tiles, legacy = true,
                account = BackupAccountSettings(null,
                    optionalStrings(root, "hiddenCourses").orEmpty().toSet(),
                    optionalStrings(root, "hiddenGrades").orEmpty().toSet(),
                    optionalStrings(root, "hiddenEvents").orEmpty().toSet())
            )
        }
        root.onlyKeys("format", "version", "tiles", "appearance", "account")
        require(root.string("format") == FORMAT && root.int("version") == VERSION) { "Неподдерживаемый формат или версия файла" }
        val appearance = root.get("appearance")?.let { element ->
            val a = element.asJsonObject
            a.onlyKeys("bgMode", "particlesOverlay", "parallax", "splashes", "autoPalette", "manualPrimary", "manualSecondary", "themeMode", "accentPalette")
            val primary = a.int("manualPrimary")
            val secondary = a.int("manualSecondary")
            require(primary ushr 24 == 255 && secondary ushr 24 == 255) { "Цвета должны быть непрозрачными" }
            val palette = if (a.has("accentPalette")) parseAccentPaletteJson(a.get("accentPalette")) else null
            require(palette == null || palette.colors.take(2) == listOf(primary, secondary)) { "Несогласованные цвета палитры" }
            BackupAppearance(
                bgMode = if (a.has("bgMode")) a.int("bgMode").also { require(it in 0..MOLTEN_LAVA_BG_MODE && it != 4) } else null,
                particlesOverlay = a.bool("particlesOverlay"), parallax = a.bool("parallax"),
                splashes = a.bool("splashes"), autoPalette = a.bool("autoPalette"),
                manualPrimary = primary, manualSecondary = secondary,
                themeMode = if (a.has("themeMode")) requireNotNull(AppThemeMode.parse(a.string("themeMode"))) { "Некорректная тема" } else null,
                accentPalette = palette
            )
        }
        val account = root.get("account")?.let { element ->
            val a = element.asJsonObject
            a.onlyKeys("fingerprint", "hiddenCourses", "hiddenGrades", "hiddenEvents", "subgroup", "tags", "sort")
            val fingerprint = a.string("fingerprint").also { require(hashPattern.matches(it)) }
            val tags = a.get("tags")?.asJsonObject?.let { obj ->
                require(obj.size() <= 5000)
                obj.entrySet().associate { (key, value) ->
                    require(key.startsWith("course:") && idPattern.matches(key.substringAfter(':')) ||
                        key.startsWith("activity:") && hashPattern.matches(key.substringAfter(':')))
                    key to readStrings(value, 12, 4096)
                }
            }
            val sort = a.get("sort")?.asJsonObject?.let { obj ->
                require(obj.size() <= 5000)
                obj.entrySet().associate { (key, value) ->
                    require(idPattern.matches(key))
                    key to CourseActivitySort.valueOf(strictString(value))
                }
            }
            BackupAccountSettings(
                fingerprint, readStrings(a.get("hiddenCourses"), 5000, 2048).toSet(),
                readStrings(a.get("hiddenGrades"), 5000, 2048).toSet(),
                readStrings(a.get("hiddenEvents"), 5000, 2048).toSet(),
                a.get("subgroup")?.let { strictString(it).also { group -> require(group in setOf("all", "1", "2")) } },
                tags, sort
            )
        }
        return SettingsBackup(tiles, appearance, account)
    }

    fun read(input: InputStream): SettingsBackup {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(out.size() + count <= SETTINGS_BACKUP_MAX_BYTES) { "Файл слишком большой (максимум 2 МБ)" }
            out.write(buffer, 0, count)
        }
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = try { decoder.decode(ByteBuffer.wrap(out.toByteArray())).toString() }
            catch (_: Exception) { throw IllegalArgumentException("Файл должен быть в UTF-8") }
        return decode(text)
    }

    fun encodeAccentPalette(config: AccentPaletteConfig): String = gson.toJson(accentPaletteJson(config))

    fun decodeAccentPalette(raw: String): AccentPaletteConfig {
        require(raw.length <= 2048) { "Палитра слишком большая" }
        return JsonReader(StringReader(raw)).use { reader ->
            reader.strictness = Strictness.STRICT
            val value = readValue(reader, 0)
            require(reader.peek() == JsonToken.END_DOCUMENT)
            parseAccentPaletteJson(value)
        }
    }

    private fun validateAccentPalette(config: AccentPaletteConfig): AccentPaletteConfig {
        require(config.colors.size in 2..6)
        require(config.colors.all { it ushr 24 == 255 })
        require(config.angle.isFinite() && config.angle in 15f..90f)
        require(when (config.mode) {
            AccentHarmony.CONTRAST -> config.colors.size == 2
            AccentHarmony.TRIAD -> config.colors.size == 3
            AccentHarmony.TETRAD -> config.colors.size == 4
            AccentHarmony.MANUAL, AccentHarmony.MONO -> true
        })
        return config
    }

    private fun accentPaletteJson(config: AccentPaletteConfig): JsonObject = validateAccentPalette(config).let { valid ->
        JsonObject().apply {
            add("colors", JsonArray().apply { valid.colors.forEach { add(it) } })
            addProperty("mode", valid.mode.name)
            addProperty("angle", valid.angle)
        }
    }

    private fun parseAccentPaletteJson(element: JsonElement): AccentPaletteConfig {
        require(element.isJsonObject)
        val a = element.asJsonObject
        a.onlyKeys("colors", "mode", "angle")
        val arr = a.get("colors")
        require(arr != null && arr.isJsonArray && arr.asJsonArray.size() in 2..6)
        val colors = arr.asJsonArray.map { value ->
            require(value.isJsonPrimitive && value.asJsonPrimitive.isNumber)
            value.asBigDecimal.intValueExact().also { require(it ushr 24 == 255) }
        }
        val mode = AccentHarmony.valueOf(a.string("mode"))
        val angle = a.get("angle")
        require(angle != null && angle.isJsonPrimitive && angle.asJsonPrimitive.isNumber)
        val exactAngle = angle.asBigDecimal
        require(exactAngle >= BigDecimal("15") && exactAngle <= BigDecimal("90"))
        return validateAccentPalette(AccentPaletteConfig(colors, mode, exactAngle.toFloat()))
    }

    private fun readTiles(root: JsonObject): List<TileType> =
        readStrings(root.get("tiles"), TileType.entries.size, 64).map(TileType::valueOf).also {
            require(it.distinct().size == it.size) { "Повторяющиеся плитки" }
        }

    private fun optionalStrings(obj: JsonObject, key: String) = obj.get(key)?.let { readStrings(it, 5000, 2048) }
    private fun strings(values: Collection<String>) = JsonArray().apply { values.forEach { add(it) } }

    private fun readStrings(value: JsonElement?, maxItems: Int, maxLength: Int): List<String> {
        require(value != null && value.isJsonArray)
        val arr = value.asJsonArray
        require(arr.size() <= maxItems)
        return arr.map { strictString(it).also { s -> require(s.isNotBlank() && s.length <= maxLength) } }
            .also { require(it.distinct().size == it.size) }
    }
    private fun strictString(value: JsonElement?): String {
        require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString)
        return value.asString
    }
    private fun JsonObject.string(key: String) = strictString(get(key))
    private fun JsonObject.int(key: String): Int {
        val value = get(key)
        require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isNumber)
        return value.asBigDecimal.intValueExact()
    }
    private fun JsonObject.bool(key: String): Boolean {
        val value = get(key)
        require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isBoolean)
        return value.asBoolean
    }
    private fun JsonObject.onlyKeys(vararg allowed: String) {
        require(keySet().all { it in allowed }) { "Неизвестные поля файла" }
    }
    private fun readValue(reader: JsonReader, depth: Int): JsonElement {
        require(depth <= 12)
        return when (reader.peek()) {
            JsonToken.BEGIN_OBJECT -> JsonObject().apply {
                reader.beginObject()
                while (reader.hasNext()) {
                    val key = reader.nextName()
                    require(!has(key))
                    add(key, readValue(reader, depth + 1))
                }
                reader.endObject()
            }
            JsonToken.BEGIN_ARRAY -> JsonArray().apply {
                reader.beginArray()
                while (reader.hasNext()) add(readValue(reader, depth + 1))
                reader.endArray()
            }
            JsonToken.STRING -> JsonPrimitive(reader.nextString())
            JsonToken.NUMBER -> JsonPrimitive(BigDecimal(reader.nextString()))
            JsonToken.BOOLEAN -> JsonPrimitive(reader.nextBoolean())
            JsonToken.NULL -> { reader.nextNull(); JsonNull.INSTANCE }
            else -> error("Invalid JSON")
        }
    }
}
