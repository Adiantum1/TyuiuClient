package com.example.tyuiuclient

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class TileType(val title: String, val subtitle: String) {
    SCHEDULE("Расписание", "Пары, аудитории и подгруппы"),
    COURSES("Курсы Educon", "Мои дисциплины и материалы"),
    PORTFOLIO("Портфолио", "Достижения и документы"),
    GRADES("Оценки и БРС", "Итоги и баллы по курсам"),
    DEADLINES("События", "Ближайшие задания и тесты"),
    ATTESTATION("Аттестация", "Баллы и рейтинг"),
    SESSIONS("Сессии", "Экзамены и зачёты"),
    TEACHERS("Поиск преподавателя", "Пары по аудиториям"),
    PRIVATE_FILES("Личные файлы", "Файлы Educon"),
    DOCUMENTS("Сохранённые документы", "Файлы без интернета"),
}

enum class CustomBgType {
    NONE, PHOTO, GIF, VIDEO;

    companion object {
        fun fromName(name: String?): CustomBgType =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

data class SavedAccount(
    val id: String,
    val login: String,
    val password: String,
    val fullName: String = "",
    val customName: String = "",
    val group: String = "",
    val scheduleTitle: String = "Расписание",
    val lastUsedAt: Long = System.currentTimeMillis()
) {
    val displayTitle: String
        get() = customName.ifBlank {
            fullName.ifBlank { login.substringBefore("@").ifBlank { "Аккаунт" } }
        }

    val initials: String
        get() {
            val parts = displayTitle.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
            return when {
                parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "Т"
            }
        }
}

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("tyuiu_prefs", Context.MODE_PRIVATE)

    var login: String
        get() = prefs.getString("login", "").orEmpty()
        set(value) = prefs.edit().putString("login", value).apply()

    var password: String
        get() = prefs.getString("password", "").orEmpty()
        set(value) = prefs.edit().putString("password", value).apply()

    var customName: String
        get() = prefs.getString("custom_name", "").orEmpty()
        set(value) = prefs.edit().putString("custom_name", value.trim()).apply()

    var group: String
        get() = prefs.getString("group", "АТПб-26-1").orEmpty()
        set(value) = prefs.edit().putString("group", value).apply()

    var fullName: String
        get() = prefs.getString("full_name", "").orEmpty()
        set(value) = prefs.edit().putString("full_name", value).apply()

    var scheduleTitle: String
        get() = prefs.getString("schedule_title", "Расписание").orEmpty()
        set(value) = prefs.edit().putString("schedule_title", value).apply()

    var isLoggedIn: Boolean
        get() = prefs.getBoolean("is_logged_in", false)
        set(value) = prefs.edit().putBoolean("is_logged_in", value).apply()

    var activeAccountId: String
        get() = prefs.getString("active_account_id", "").orEmpty()
        set(value) = prefs.edit().putString("active_account_id", value).apply()

    /**
     * Background modes:
     * 0 = Сплошной (без анимации)
     * 1 = Интерактивная волновая сетка точек
     * 2 = Фракталы (лёгкий)
     * 3 = Цифровые деревья
     * 4 = Свой фон (фото / GIF / видео)
     */
    /**
     * 0=Сплошной, 1=Точки, 2=Фракталы, 3=Деревья, 4=Свой фон, 5=Аврора, 6=Созвездия, 7=Матрица, 8=Лавалампа, 9=Лава
     */
    var bgMode: Int
        get() = prefs.getInt("bg_mode", 1)
        set(value) = prefs.edit().putInt("bg_mode", value.coerceIn(0, MOLTEN_LAVA_BG_MODE)).apply()

    var themeMode: AppThemeMode
        get() = AppThemeMode.fromStored(prefs.getString("theme_mode", null))
        set(value) = prefs.edit().putString("theme_mode", value.id).apply()

    var appIconVariant: AppIconVariant
        get() = AppIconVariant.fromName(prefs.getString("app_icon_variant", null))
        set(value) = prefs.edit().putString("app_icon_variant", value.name).apply()

    var avatarVersion: Long
        get() = prefs.getLong("avatar_version", 0L)
        set(value) = prefs.edit().putLong("avatar_version", value).apply()

    var customAppIconVersion: Long
        get() = prefs.getLong("custom_app_icon_version", 0L)
        set(value) = prefs.edit().putLong("custom_app_icon_version", value).apply()

    var customBgUri: String
        get() = prefs.getString("custom_bg_uri", "").orEmpty()
        set(value) = prefs.edit().putString("custom_bg_uri", value).apply()

    var customBgType: CustomBgType
        get() = CustomBgType.fromName(prefs.getString("custom_bg_type", null))
        set(value) = prefs.edit().putString("custom_bg_type", value.name).apply()

    var particlesOverlayOnCustomBg: Boolean
        get() = prefs.getBoolean("particles_overlay_custom_bg", true)
        set(value) = prefs.edit().putBoolean("particles_overlay_custom_bg", value).apply()

    var parallaxEnabled: Boolean
        get() = prefs.getBoolean("parallax_enabled", true)
        set(value) = prefs.edit().putBoolean("parallax_enabled", value).apply()

    var splashesEnabled: Boolean
        get() = prefs.getBoolean("splashes_enabled", true)
        set(value) = prefs.edit().putBoolean("splashes_enabled", value).apply()

    // Dynamic palette settings
    var useAutoPalette: Boolean
        get() = prefs.getBoolean("use_auto_palette", true)
        set(value) = prefs.edit().putBoolean("use_auto_palette", value).apply()

    private fun legacyAccentPair(): List<Int> = listOf(
        prefs.getInt("manual_primary_color", 0xFF38BDF8.toInt()) or 0xFF000000.toInt(),
        prefs.getInt("manual_secondary_color", 0xFFA855F7.toInt()) or 0xFF000000.toInt()
    )

    private fun android.content.SharedPreferences.Editor.putAccentPalette(config: AccentPaletteConfig): android.content.SharedPreferences.Editor =
        putString("accent_palette_config", SettingsBackupCodec.encodeAccentPalette(config))
            .putInt("manual_primary_color", config.colors[0])
            .putInt("manual_secondary_color", config.colors[1])

    var accentPaletteConfig: AccentPaletteConfig
        get() {
            prefs.getString("accent_palette_config", null)?.let { raw ->
                runCatching { SettingsBackupCodec.decodeAccentPalette(raw) }.getOrNull()?.let { return it }
            }
            val migrated = AccentPaletteConfig(legacyAccentPair(), AccentHarmony.MANUAL)
            prefs.edit().putAccentPalette(migrated).apply()
            return migrated
        }
        set(value) = prefs.edit().putAccentPalette(value).apply()

    var manualPrimaryColor: Int
        get() = accentPaletteConfig.colors[0]
        set(value) {
            accentPaletteConfig = AccentPaletteConfig(accentPaletteConfig.colors.toMutableList().apply { this[0] = value or 0xFF000000.toInt() })
        }

    var manualSecondaryColor: Int
        get() = accentPaletteConfig.colors[1]
        set(value) {
            accentPaletteConfig = AccentPaletteConfig(accentPaletteConfig.colors.toMutableList().apply { this[1] = value or 0xFF000000.toInt() })
        }

    var extractedPrimaryColor: Int
        get() = prefs.getInt("extracted_primary_color", 0xFF38BDF8.toInt())
        set(value) = prefs.edit().putInt("extracted_primary_color", value).apply()

    var extractedSecondaryColor: Int
        get() = prefs.getInt("extracted_secondary_color", 0xFFA855F7.toInt())
        set(value) = prefs.edit().putInt("extracted_secondary_color", value).apply()

    fun getTiles(): List<TileType> {
        val saved = prefs.getString("tiles_json_v2", null)
        if (saved != null) {
            return runCatching { readStrings(JSONArray(saved)).mapNotNull { name -> TileType.entries.firstOrNull { it.name == name } }.distinct() }
                .getOrElse { TileType.entries }
        }
        val legacy = prefs.getString("tiles", null) ?: return TileType.entries
        val old = legacy.split(",").mapNotNull { name -> TileType.entries.firstOrNull { it.name == name } }
        val migrated = (old + listOf(TileType.SESSIONS, TileType.TEACHERS, TileType.PRIVATE_FILES, TileType.DOCUMENTS)).distinct()
        saveTiles(migrated)
        return migrated
    }

    fun saveTiles(tiles: List<TileType>) {
        prefs.edit().putString("tiles_json_v2", JSONArray(tiles.map { it.name }).toString()).apply()
    }

    private fun readStrings(arr: JSONArray): List<String> =
        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }

    // ==================== MULTI-ACCOUNT PERSISTENCE ====================

    fun getSavedAccounts(): List<SavedAccount> {
        val raw = prefs.getString("saved_accounts_json", null)
        val parsed = if (!raw.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val loginVal = obj.optString("login")
                        if (loginVal.isBlank()) continue
                        add(
                            SavedAccount(
                                id = obj.optString("id").ifBlank { normalizeAccountId(loginVal) },
                                login = loginVal,
                                password = obj.optString("password"),
                                fullName = obj.optString("fullName"),
                                customName = obj.optString("customName"),
                                group = obj.optString("group"),
                                scheduleTitle = obj.optString("scheduleTitle", "Расписание"),
                                lastUsedAt = obj.optLong("lastUsedAt", 0L)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        if (parsed.isEmpty() && isLoggedIn && login.isNotBlank() && password.isNotBlank()) {
            val migrated = SavedAccount(
                id = normalizeAccountId(login),
                login = login,
                password = password,
                fullName = fullName,
                customName = customName,
                group = group,
                scheduleTitle = scheduleTitle
            )
            saveAccounts(listOf(migrated))
            activeAccountId = migrated.id
            return listOf(migrated)
        }
        return parsed.sortedByDescending { it.lastUsedAt }
    }

    fun saveAccounts(accounts: List<SavedAccount>) {
        val arr = JSONArray()
        accounts.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("id", acc.id)
                    put("login", acc.login)
                    put("password", acc.password)
                    put("fullName", acc.fullName)
                    put("customName", acc.customName)
                    put("group", acc.group)
                    put("scheduleTitle", acc.scheduleTitle)
                    put("lastUsedAt", acc.lastUsedAt)
                }
            )
        }
        prefs.edit().putString("saved_accounts_json", arr.toString()).apply()
    }

    fun upsertAccount(account: SavedAccount): List<SavedAccount> {
        val normalized = account.copy(
            id = normalizeAccountId(account.login),
            lastUsedAt = System.currentTimeMillis()
        )
        val updated = getSavedAccounts()
            .filterNot { it.id == normalized.id }
            .plus(normalized)
            .sortedByDescending { it.lastUsedAt }
        saveAccounts(updated)
        return updated
    }

    fun removeAccount(accountId: String): List<SavedAccount> {
        val updated = getSavedAccounts().filterNot { it.id == accountId }
        saveAccounts(updated)
        if (activeAccountId == accountId) {
            activeAccountId = updated.firstOrNull()?.id.orEmpty()
        }
        return updated
    }

    fun applyAccountToActivePrefs(account: SavedAccount) {
        prefs.edit()
            .putString("active_account_id", account.id)
            .putString("login", account.login)
            .putString("password", account.password)
            .putString("full_name", account.fullName)
            .putString("custom_name", account.customName)
            .putString("group", account.group)
            .putString("schedule_title", account.scheduleTitle.ifBlank { "Расписание" })
            .putBoolean("is_logged_in", true)
            .apply()
        upsertAccount(account)
    }

    fun logout(removeCurrentFromSaved: Boolean = false) {
        val currentId = activeAccountId.ifBlank { normalizeAccountId(login) }
        if (removeCurrentFromSaved && currentId.isNotBlank()) {
            removeAccount(currentId)
        }
        prefs.edit()
            .remove("password")
            .putString("login", "")
            .putString("full_name", "")
            .putString("custom_name", "")
            .putString("active_account_id", "")
            .putBoolean("is_logged_in", false)
            .apply()
    }

    internal fun captureSettingsBackup(accountId: String, store: EduconLocalStore): SettingsBackup =
        SettingsBackup(
            tiles = getTiles(),
            appearance = BackupAppearance(
                bgMode = bgMode.takeUnless { it == 4 },
                particlesOverlay = particlesOverlayOnCustomBg, parallax = parallaxEnabled,
                splashes = splashesEnabled, autoPalette = useAutoPalette,
                manualPrimary = manualPrimaryColor, manualSecondary = manualSecondaryColor, themeMode = themeMode, accentPalette = accentPaletteConfig
            ),
            account = accountId.takeIf(String::isNotBlank)?.let { id ->
                BackupAccountSettings(
                    settingsAccountFingerprint(id), hiddenFor("hidden_courses", id),
                    hiddenFor("hidden_grades", id), hiddenFor("hidden_events", id),
                    getSubgroupFilter(id).takeIf { it in setOf("all", "1", "2") },
                    store.tags(), store.allSorts()
                )
            }
        )

    /** Only receives fully validated backups. Account-local preferences remain isolated. */
    internal fun applySettingsBackup(backup: SettingsBackup, accountId: String) {
        val edit = prefs.edit().putString("tiles_json_v2", JSONArray(backup.tiles.map { it.name }).toString())
        backup.appearance?.let { a ->
            a.bgMode?.let { edit.putInt("bg_mode", it) }
            a.themeMode?.let { edit.putString("theme_mode", it.id) }
            edit.putBoolean("particles_overlay_custom_bg", a.particlesOverlay)
                .putBoolean("parallax_enabled", a.parallax)
                .putBoolean("splashes_enabled", a.splashes)
                .putBoolean("use_auto_palette", a.autoPalette)
                .putAccentPalette(a.accentPalette ?: AccentPaletteConfig(listOf(a.manualPrimary, a.manualSecondary), AccentHarmony.MANUAL))
        }
        backup.account?.takeIf { it.matches(accountId) }?.let { a ->
            edit.putStringSet(hiddenKey("hidden_courses", accountId), HashSet(a.hiddenCourses))
                .putStringSet(hiddenKey("hidden_grades", accountId), HashSet(a.hiddenGrades))
                .putStringSet(hiddenKey("hidden_events", accountId), HashSet(a.hiddenEvents))
                .remove("hidden_courses").remove("hidden_grades").remove("hidden_events")
            a.subgroup?.let { edit.putString("subgroup_filter_$accountId", it) }
        }
        check(edit.commit()) { "Не удалось записать настройки" }
    }

    private fun hiddenKey(base: String, accountId: String) = "${base}_${settingsAccountFingerprint(accountId)}"

    private fun hiddenFor(base: String, accountId: String): Set<String> {
        if (accountId.isBlank()) return emptySet()
        val key = hiddenKey(base, accountId)
        if (prefs.contains(key)) return prefs.getStringSet(key, emptySet())?.toSet().orEmpty()
        // The previous app stored hidden items globally. Move them to the first active account.
        val migrated = prefs.getStringSet(base, emptySet())?.toSet().orEmpty()
        prefs.edit().putStringSet(key, HashSet(migrated)).remove(base).apply()
        return migrated
    }

    private fun setHidden(base: String, value: Set<String>) {
        val id = activeAccountId
        if (id.isNotBlank()) prefs.edit().putStringSet(hiddenKey(base, id), HashSet(value)).remove(base).apply()
    }

    var hiddenCourses: Set<String>
        get() = hiddenFor("hidden_courses", activeAccountId)
        set(value) = setHidden("hidden_courses", value)

    var hiddenGrades: Set<String>
        get() = hiddenFor("hidden_grades", activeAccountId)
        set(value) = setHidden("hidden_grades", value)

    var hiddenEvents: Set<String>
        get() = hiddenFor("hidden_events", activeAccountId)
        set(value) = setHidden("hidden_events", value)

    companion object {
        fun normalizeAccountId(login: String): String = login.trim().lowercase()
    }
    fun getRecentCourseIds(): List<String> {
        val key = "recent_course_ids_json_${activeAccountId.ifBlank { "default" }}"
        val raw = prefs.getString(key, null)
        if (raw != null) return runCatching { readStrings(JSONArray(raw)) }.getOrDefault(emptyList())
        val old = prefs.getString("recent_course_ids", "").orEmpty().split(",").filter(String::isNotBlank)
        // The legacy list was global. Migrate once so it does not leak into other accounts.
        prefs.edit().putString(key, JSONArray(old).toString()).remove("recent_course_ids").apply()
        return old
    }

    fun recordRecentCourse(courseId: String, maxCount: Int = 3) {
        if (courseId.isBlank()) return
        val updated = buildList {
            add(courseId)
            addAll(getRecentCourseIds().filter { it != courseId })
        }.take(maxCount)
        val key = "recent_course_ids_json_${activeAccountId.ifBlank { "default" }}"
        prefs.edit().putString(key, JSONArray(updated).toString()).apply()
    }

    fun getSubgroupFilter(accountId: String): String {
        val key = "subgroup_filter_${accountId.ifBlank { "default" }}"
        return prefs.getString(key, "all").orEmpty().ifBlank { "all" }
    }

    fun setSubgroupFilter(accountId: String, value: String) {
        val key = "subgroup_filter_${accountId.ifBlank { "default" }}"
        prefs.edit().putString(key, value).apply()
    }
}
