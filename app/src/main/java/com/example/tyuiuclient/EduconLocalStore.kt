package com.example.tyuiuclient

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal enum class CourseActivitySort(val title: String) {
    SECTIONS("По разделам"), TITLE_ASC("Название А–Я"), TITLE_DESC("Название Я–А"), TYPE("По типу")
}

/** Account-scoped, structured offline cache for Educon data and personal course metadata.
 * Authentication stays in the existing account manager and is never exported in this file. */
internal class EduconLocalStore(context: Context, accountId: String) {
    private val validAccount = accountId.isNotBlank()
    private val key = MessageDigest.getInstance("SHA-256")
        .digest(accountId.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    private val file = AtomicFile(File(context.filesDir, "educon_${key}.json"))

    private fun read(): JSONObject = if (!validAccount) JSONObject() else runCatching {
        JSONObject(file.readFully().toString(Charsets.UTF_8))
    }.getOrDefault(JSONObject())

    private fun update(change: (JSONObject) -> Unit) = synchronized(lock) {
        if (!validAccount) return@synchronized
        val root = read()
        change(root)
        root.put("version", 1)
        val out = file.startWrite()
        try {
            out.write(root.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    private fun rootObject(root: JSONObject, field: String): JSONObject = root.optJSONObject(field)
        ?: JSONObject().also { root.put(field, it) }

    fun courses(): List<CourseItem> = synchronized(lock) {
        read().optJSONArray("courses").decodeObjects { CourseItem(it.getString("id"), it.getString("title"), it.getString("url")) }
    }
    fun saveCourses(courses: List<CourseItem>) = update { r ->
        r.put("courses", JSONArray().apply { courses.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("url", cacheSafeUrl(it.url))) } })
    }

    fun sections(courseId: String): List<CourseSection> = synchronized(lock) {
        read().optJSONObject("sections")?.optJSONArray(courseId).decodeObjects { obj ->
            CourseSection(obj.getString("title"), obj.optJSONArray("activities").decodeObjects { act ->
                CourseActivity(act.getString("title"), act.getString("type"), act.getString("url"))
            })
        }
    }
    fun saveSections(courseId: String, sections: List<CourseSection>) = update { r ->
        rootObject(r, "sections").put(courseId, JSONArray().apply {
            sections.forEach { sec ->
                put(JSONObject().put("title", sec.title).put("activities", JSONArray().apply {
                    sec.activities.forEach { act -> put(JSONObject().put("title", act.title).put("type", act.type).put("url", cacheSafeUrl(act.url))) }
                }))
            }
        })
    }

    fun gradeOverview(): List<CourseGradeOverview> = synchronized(lock) {
        read().optJSONArray("grades").decodeObjects { CourseGradeOverview(it.getString("courseId"), it.getString("courseTitle"), it.getString("grade"), it.getString("reportUrl")) }
    }
    fun saveGradeOverview(items: List<CourseGradeOverview>) = update { r ->
        r.put("grades", JSONArray().apply { items.forEach {
            put(JSONObject().put("courseId", it.courseId).put("courseTitle", it.courseTitle).put("grade", it.grade).put("reportUrl", cacheSafeUrl(it.reportUrl)))
        } })
    }
    fun events(): List<UpcomingEvent> = synchronized(lock) {
        read().optJSONArray("events").decodeObjects { UpcomingEvent(it.getString("title"), it.getString("date"), it.getString("type"), it.getString("url")) }
    }
    fun saveEvents(items: List<UpcomingEvent>) = update { r ->
        r.put("events", JSONArray().apply { items.forEach {
            put(JSONObject().put("title", it.title).put("date", it.date).put("type", it.type).put("url", cacheSafeUrl(it.url)))
        } })
    }

    fun tags(): Map<String, List<String>> = synchronized(lock) {
        val tags = read().optJSONObject("tags") ?: return@synchronized emptyMap()
        tags.keys().asSequence().associateWith { key ->
            val arr = tags.optJSONArray(key) ?: JSONArray()
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
        }
    }
    fun setTags(itemKey: String, values: List<String>) = update { r ->
        val tags = rootObject(r, "tags")
        val normalized = values.map(String::trim).filter(String::isNotBlank).distinctBy { it.lowercase() }.take(EDUCON_MAX_TAGS)
        if (normalized.isEmpty()) tags.remove(itemKey) else tags.put(itemKey, JSONArray(normalized))
    }
    fun allSorts(): Map<String, CourseActivitySort> = synchronized(lock) {
        val values = read().optJSONObject("sort") ?: return@synchronized emptyMap()
        values.keys().asSequence().mapNotNull { key ->
            CourseActivitySort.entries.firstOrNull { it.name == values.optString(key) }?.let { key to it }
        }.toMap()
    }

    /** Updates only transferable metadata, never replaces cached academic data or saved files. */
    fun applyPortableMetadata(tags: Map<String, List<String>>?, sort: Map<String, CourseActivitySort>?) {
        if (tags == null && sort == null) return
        update { root ->
            tags?.let { values ->
                root.put("tags", JSONObject().apply { values.forEach { (key, value) -> put(key, JSONArray(value)) } })
            }
            sort?.let { values ->
                root.put("sort", JSONObject().apply { values.forEach { (key, value) -> put(key, value.name) } })
            }
        }
    }

    fun sort(courseId: String): CourseActivitySort = synchronized(lock) {
        val raw = read().optJSONObject("sort")?.optString(courseId)
        CourseActivitySort.entries.firstOrNull { it.name == raw } ?: CourseActivitySort.SECTIONS
    }
    fun setSort(courseId: String, sort: CourseActivitySort) = update { r ->
        rootObject(r, "sort").put(courseId, sort.name)
    }
    fun scroll(courseId: String): Pair<Int, Int> = synchronized(lock) {
        val obj = read().optJSONObject("scroll")?.optJSONObject(courseId)
        (obj?.optInt("index") ?: 0).coerceAtLeast(0) to (obj?.optInt("offset") ?: 0).coerceAtLeast(0)
    }
    fun setScroll(courseId: String, index: Int, offset: Int) = update { r ->
        rootObject(r, "scroll").put(courseId, JSONObject().put("index", index.coerceAtLeast(0)).put("offset", offset.coerceAtLeast(0)))
    }
    fun delete() = synchronized(lock) { if (validAccount) file.delete() }

    private inline fun <T> JSONArray?.decodeObjects(decode: (JSONObject) -> T): List<T> {
        val array = this ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            runCatching { decode(array.getJSONObject(i)) }.getOrNull()
        }
    }

    companion object { private val lock = Any() }
}

internal fun courseTagKey(course: CourseItem) = "course:${course.id}"
internal fun activityTagKey(activity: CourseActivity): String {
    val safe = cacheSafeUrl(activity.url)
    val digest = MessageDigest.getInstance("SHA-256").digest(safe.toByteArray(Charsets.UTF_8))
    return "activity:" + digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

private fun cacheSafeUrl(raw: String): String {
    val url = raw.toHttpUrlOrNull() ?: return raw.substringBefore('#')
    val builder = url.newBuilder().username("").password("").fragment(null)
    for (name in url.queryParameterNames) {
        val key = name.lowercase()
        if (key in setOf("sesskey", "session", "sessionid", "sid", "password", "pass", "code", "state") ||
            key.contains("token") || key.contains("secret")) builder.removeAllQueryParameters(name)
    }
    return builder.build().toString()
}
