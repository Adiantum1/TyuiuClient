package com.example.tyuiuclient

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.DayOfWeek
import java.time.LocalDate
data class FetchResult(
    val scheduleTitle: String,
    val xlsxBytes: ByteArray,
    val fullName: String
)

class TyuiuClient {
    fun fetchPortfolio(login: String, password: String): PortfolioData {
        ensureLoggedIn(login, password)
        val html = getText("https://educon2.tyuiu.ru/local/portfolio/index.php")
        return parsePortfolioHtml(html)
    }

    fun deletePortfolioItem(login: String, password: String, itemId: String): PortfolioData {
        ensureLoggedIn(login, password)
        val html = getText("https://educon2.tyuiu.ru/local/portfolio/show.php?delete=$itemId&confirm=1")
        return parsePortfolioHtml(html)
    }

    private fun parsePortfolioHtml(html: String): PortfolioData {
        val doc = Jsoup.parse(html, "https://educon2.tyuiu.ru")

        val categories = doc.select("select#id_category option").mapNotNull { opt ->
            val id = opt.attr("value").trim()
            val name = opt.text().trim()
            if (id.isBlank() || name.isBlank()) null else PortfolioCategory(id, name)
        }

        val items = mutableListOf<PortfolioItem>()
        var currentCategory = "Портфолио"

        for (row in doc.select("table.generaltable tbody tr")) {
            val head = row.selectFirst("td.cell-head")
            if (head != null) {
                currentCategory = head.text().trim()
                continue
            }

            val cells = row.select("td")
            if (cells.size < 7) continue

            val id = cells[0].text().trim()
            if (id.isBlank()) continue

            val statusEl = cells[6].selectFirst(".status")
            val statusText = statusEl?.text()?.trim() ?: cells[6].text().trim()
            val statusCode = statusEl?.className().orEmpty()

            val actionsCell = cells.getOrNull(7)
            val viewUrl = actionsCell?.selectFirst("a[href*=item=]")?.absUrl("href")
                ?.takeIf { it.isNotBlank() }
                ?: "https://educon2.tyuiu.ru/local/portfolio/show.php?item=$id"
            val canDelete = actionsCell?.selectFirst("a[href*=delete=]") != null

            items += PortfolioItem(
                id = id,
                category = currentCategory,
                activity = cells[1].text().trim(),
                documentType = cells[2].text().trim(),
                level = cells[3].text().trim(),
                title = cells[4].text().trim(),
                date = cells[5].text().trim(),
                statusText = statusText,
                statusCode = statusCode,
                viewUrl = viewUrl,
                canDelete = canDelete
            )
        }

        return PortfolioData(categories = categories, items = items)
    }

    private val cookieLock = Any()
    private val authenticatedAccounts = mutableSetOf<String>()
    private val accountCookies = mutableMapOf<String, MutableMap<String, MutableList<Cookie>>>()

    @Volatile
    private var activeAccountKey: String = ""

    private fun currentCookieStoreLocked(): MutableMap<String, MutableList<Cookie>> {
        val key = activeAccountKey
        return accountCookies.getOrPut(key) { mutableMapOf() }
    }

    @Synchronized
    fun switchAccount(login: String) {
        activeAccountKey = login.trim().lowercase()
    }

    @Synchronized
    fun clearSession(login: String? = null) {
        synchronized(cookieLock) {
            if (login == null) {
                accountCookies.clear()
                authenticatedAccounts.clear()
                activeAccountKey = ""
            } else {
                val key = login.trim().lowercase()
                accountCookies.remove(key)
                authenticatedAccounts.remove(key)
                if (activeAccountKey == key) activeAccountKey = ""
            }
        }
    }

    private val timeoutMessages = listOf(
        "Технические шоколадки: сервер ТИУ прилёг отдохнуть",
        "Сайт ТИУ ушёл спать. Попробуй разбудить чуть позже",
        "Educon не отвечает — похоже, там опять технические шоколадки",
        "Сервер ТИУ уснул прямо как студент на первой паре",
        "Сайт прилёг поспать и не берёт трубку. Повтори чуть позже"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            try {
                chain.proceed(chain.request())
            } catch (e: IOException) {
                val msg = e.message.orEmpty()
                val isReadTimeout = e is SocketTimeoutException ||
                        msg.contains("Read timed out", ignoreCase = true) ||
                        msg.equals("timeout", ignoreCase = true)

                if (isReadTimeout) {
                    throw IOException(timeoutMessages.random(), e)
                }
                throw e
            }
        }
        .followRedirects(true)
        .followSslRedirects(true)
        .cookieJar(object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                synchronized(cookieLock) {
                    val store = currentCookieStoreLocked()
                    val list = store.getOrPut(url.host) { mutableListOf() }
                    for (c in cookies) {
                        list.removeAll { it.name == c.name }
                        list.add(c)
                    }
                }
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val now = System.currentTimeMillis()
                synchronized(cookieLock) {
                    val store = currentCookieStoreLocked()
                    return store[url.host]?.filter { it.expiresAt >= now && it.matches(url) } ?: emptyList()
                }
            }
        })

        .build()


    @Synchronized
    private fun ensureLoggedIn(login: String, password: String, forceRelogin: Boolean = false) {
        val key = login.trim().lowercase()
        val hasValidSession = synchronized(cookieLock) {
            activeAccountKey = key
            val store = currentCookieStoreLocked()
            val now = System.currentTimeMillis()
            val valid = !forceRelogin && key in authenticatedAccounts && store["educon2.tyuiu.ru"]?.any { it.expiresAt >= now } == true
            if (!valid) {
                store.clear()
                authenticatedAccounts.remove(key)
            }
            valid
        }
        if (hasValidSession) return

        try {
            performSsoLogin(login, password)
            synchronized(cookieLock) { authenticatedAccounts.add(key) }
        } catch (e: Exception) {
            synchronized(cookieLock) {
                accountCookies.remove(key)
                authenticatedAccounts.remove(key)
            }
            throw e
        }
    }

    private fun performSsoLogin(login: String, password: String) {
        val loginPageHtml = getText("https://educon2.tyuiu.ru/login/index.php")
        val oauthHref = Jsoup.parse(loginPageHtml)
            .selectFirst("a[href*=/auth/oauth2/login.php]")
            ?.attr("href")
            ?: error("Не найдена ссылка входа через корпоративную учётку")

        val kcHtml = getText(oauthHref)
        val formAction = Jsoup.parse(kcHtml)
            .selectFirst("form[action*=login-actions/authenticate]")
            ?.attr("action")
            ?: error("Не удалось получить форму входа sso.tyuiu.ru")

        val body = FormBody.Builder()
            .add("credentialId", "")
            .add("username", login)
            .add("email", login)
            .add("password", password)
            .build()

        val authReq = Request.Builder()
            .url(formAction)
            .post(body)
            .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) Firefox/133.0")
            .build()

        client.newCall(authReq).execute().use { resp ->
            if (!resp.isSuccessful) error(ssoHttpErrorMessage(resp.code))
            if (resp.request.url.host.contains("sso.tyuiu.ru")) {
                error("Вход не завершён: проверьте логин и пароль")
            }
        }
    }

    fun fetchPrivateFiles(login: String, password: String, path: String = "/"): PrivateFilesData {
        ensureLoggedIn(login, password)
        var html = getText(PRIVATE_FILES_URL)
        if (Jsoup.parse(html).selectFirst("input[name=files_filemanager]") == null) {
            ensureLoggedIn(login, password, forceRelogin = true)
            html = getText(PRIVATE_FILES_URL)
        }
        return PrivateFilesParser.load(html, path) { getText(it) }
    }

    fun fetchLatestScheduleXlsx(
        login: String,
        password: String,
        groupName: String = ""
    ): FetchResult {
        // Повторный вход нужен только при фактически истёкшей сессии.
        val doc = fetchTimetableCourse(login, password)
        val fullName = doc.selectFirst("img.userpic")
            ?.attr("alt")
            ?.removePrefix("Изображение пользователя ")
            ?.trim()
            .orEmpty()

        val sections = doc.select("li.section.main")
        val voSection = sections.firstOrNull {
            it.selectFirst(".sectionname")?.text()?.uppercase()
                ?.contains("ОЧНАЯ ФОРМА ОБУЧЕНИЯ ВЫСШЕГО ОБРАЗОВАНИЯ") == true
        } ?: doc.selectFirst("li#section-1")

        val spoSection = sections.firstOrNull {
            it.selectFirst(".sectionname")?.text()?.uppercase()
                ?.contains("СРЕДНЕГО ПРОФЕССИОНАЛЬНОГО") == true
        } ?: doc.selectFirst("li#section-2")

        val zfoSection = sections.firstOrNull {
            it.selectFirst(".sectionname")?.text()?.uppercase()
                ?.contains("ЗАОЧНАЯ ФОРМА") == true
        } ?: doc.selectFirst("li#section-3")

        val isZfo = Regex("""[а-яё]+з-\d{2}""", RegexOption.IGNORE_CASE).containsMatchIn(groupName)

        // 1. Заочка (ЗФО) — отдельный файл на группу
        if (isZfo && zfoSection != null) {
            val zfoLink = findZfoLink(zfoSection, groupName)
                ?: error("Файл расписания ЗФО для группы '$groupName' не найден")
            val bytes = downloadBytes(zfoLink.second)
            checkIsXlsx(bytes, zfoLink.first)
            return FetchResult(zfoLink.first, bytes, fullName)
        }

        // 2. Очка ВО
        val voLink = voSection?.let { findLatestWeeklyLink(it, "расписание во") }
        if (voLink != null) {
            val voBytes = downloadBytes(voLink.second)
            if (groupName.isBlank() || hasGroupInXlsx(voBytes, groupName)) {
                return FetchResult(voLink.first, voBytes, fullName)
            }
        }

        // 3. Очка СПО (если группы не нашлось в ВО)
        val spoLink = spoSection?.let { findLatestWeeklyLink(it, "расписание спо") }
        if (spoLink != null) {
            val spoBytes = downloadBytes(spoLink.second)
            if (groupName.isBlank() || hasGroupInXlsx(spoBytes, groupName)) {
                return FetchResult(spoLink.first, spoBytes, fullName)
            }
        }

        // Запасной возврат ВО, чтобы не падал вход при опечатке в группе
        if (voLink != null) {
            return FetchResult(voLink.first, downloadBytes(voLink.second), fullName)
        }

        error("Файлы расписания не найдены")
    }

    /** Read actual exam/session files published in the existing timetable course. */
    fun fetchSessionScheduleResources(login: String, password: String): List<SessionScheduleResource> {
        val doc = fetchTimetableCourse(login, password)
        val results = linkedMapOf<String, SessionScheduleResource>()
        for (section in doc.select("li.section.main")) {
            val category = section.selectFirst(".sectionname")?.text()?.trim().orEmpty()
            for (a in section.select("a[href*=mod/resource/view.php], a[href*=pluginfile.php]")) {
                val nameEl = a.selectFirst(".instancename")?.clone()
                nameEl?.select(".accesshide")?.remove()
                val name = nameEl?.text()?.trim() ?: a.text().trim()
                if (name.isBlank() || !isSessionScheduleTitle(name, category)) continue
                val href = a.absUrl("href").ifBlank { a.attr("href") }
                if (!href.startsWith("https://educon2.tyuiu.ru/")) continue
                results[href] = SessionScheduleResource(name, href, category)
            }
        }
        return results.values.toList()
    }

    /** Index available weekly workbooks for the timetable course, not a particular account group. */
    fun fetchGlobalTeacherSchedule(login: String, password: String): TeacherScheduleResult {
        val doc = fetchTimetableCourse(login, password)
        val sections = doc.select("li.section.main")
        val voSection = sections.firstOrNull {
            it.selectFirst(".sectionname")?.text()?.contains("ОЧНАЯ ФОРМА ОБУЧЕНИЯ ВЫСШЕГО ОБРАЗОВАНИЯ", true) == true
        } ?: doc.selectFirst("li#section-1")
        val spoSection = sections.firstOrNull {
            it.selectFirst(".sectionname")?.text()?.contains("СРЕДНЕГО ПРОФЕССИОНАЛЬНОГО", true) == true
        } ?: doc.selectFirst("li#section-2")
        val zfoSection = sections.firstOrNull {
            it.selectFirst(".sectionname")?.text()?.contains("ЗАОЧНАЯ ФОРМА", true) == true
        } ?: doc.selectFirst("li#section-3")

        val links = linkedMapOf<String, String>()
        val warnings = mutableListOf<String>()
        val coverage = mutableListOf<String>()
        fun addLink(link: Pair<String, String>?) {
            if (link != null) {
                val url = java.net.URI("https://educon2.tyuiu.ru/").resolve(link.second).toString()
                if (url.startsWith("https://educon2.tyuiu.ru/")) links[url] = link.first
            }
        }
        val vo = voSection?.let { findLatestWeeklyLink(it, "расписание во") }
        val spo = spoSection?.let { findLatestWeeklyLink(it, "расписание спо") }
        if (vo == null) warnings.add("Не найден недельный файл ВО") else addLink(vo)
        if (spo == null) warnings.add("Не найден недельный файл СПО") else addLink(spo)

        // Separate ZFO group sheets are often session-specific. Index only files whose date
        // range actually includes today, so expired files never look like live whereabouts.
        val today = LocalDate.now()
        val zfoLinks = zfoSection?.select("a[href*=mod/resource/view.php]")?.mapNotNull { a ->
            val el = a.selectFirst(".instancename")?.clone()
            el?.select(".accesshide")?.remove()
            val title = el?.text()?.trim() ?: a.text().trim()
            if (!title.contains("расписание зфо", true) ||
                !teacherSourceIncludesDate(title, today)) null
            else title to a.attr("href")
        }.orEmpty().distinctBy { it.second }
        zfoLinks.forEach { addLink(it) }
        if (zfoLinks.isEmpty()) warnings.add("Заочная форма: не найден явно датированный файл на текущую неделю")

        val rows = mutableListOf<TeacherScheduledLesson>()
        for ((url, title) in links) {
            val groups = runCatching {
                val bytes = downloadBytes(url)
                checkIsXlsx(bytes, title)
                XlsxScheduleParser.parseAllGroups(bytes)
            }.getOrNull()
            if (groups.isNullOrEmpty()) {
                warnings.add("Не удалось распознать группы в файле «$title»")
                continue
            }
            coverage.add(title)
            for ((group, days) in groups) {
                for (day in days) for (slot in day.slots) for (lesson in slot.lessons) {
                    val parsed = parseLessonText(lesson.raw)
                    val teacher = parsed.teacher ?: teacherNameFromRaw(lesson.raw) ?: continue
                    rows.add(TeacherScheduledLesson(
                        source = title, group = group, dayName = day.dayName,
                        time = slot.time, week = lesson.week, subgroup = lesson.subgroup,
                        teacher = teacher, room = parsed.room, subject = parsed.subject, raw = lesson.raw
                    ))
                }
            }
        }
        if (coverage.isEmpty()) error("Не удалось загрузить пригодные недельные файлы расписания.")
        return TeacherScheduleResult(rows.distinct(), coverage, warnings)
    }

    private fun fetchTimetableCourse(login: String, password: String): org.jsoup.nodes.Document {
        ensureLoggedIn(login, password)
        val url = "https://educon2.tyuiu.ru/course/view.php?id=13128"
        var doc = Jsoup.parse(getText(url), url)
        if (doc.selectFirst("a[href*=/auth/oauth2/login.php]") != null) {
            ensureLoggedIn(login, password, forceRelogin = true)
            doc = Jsoup.parse(getText(url), url)
        }
        if (doc.select("li.section.main").isEmpty()) error("Не удалось прочитать курс расписания Educon")
        return doc
    }

    private fun findLatestWeeklyLink(
        section: org.jsoup.nodes.Element,
        keyword: String
    ): Pair<String, String>? {
        val dateRegex = Regex("""(\d{2})\.(\d{2})\s*-\s*(\d{2})\.(\d{2})""")
        val idRegex = Regex("""id=(\d+)""")

        val today = LocalDate.now()
        // В воскресенье уже берём расписание на следующую неделю
        val refDate = if (today.dayOfWeek == DayOfWeek.SUNDAY) today.plusDays(1) else today

        val candidates = mutableListOf<ScheduleCandidate>()
        var fallback: Pair<String, String>? = null

        for (a in section.select("a[href*=mod/resource/view.php]")) {
            val span = a.selectFirst(".instancename")?.clone()
            span?.select(".accesshide")?.remove()
            val name = span?.text()?.trim() ?: a.text().trim()
            if (!name.lowercase().contains(keyword)) continue

            val href = a.attr("href")
            val m = dateRegex.find(name)
            if (m != null) {
                val d1 = m.groupValues[1].toInt()
                val m1 = m.groupValues[2].toInt()
                val d2 = m.groupValues[3].toInt()
                val m2 = m.groupValues[4].toInt()
                val resId = idRegex.find(href)?.groupValues?.get(1)?.toIntOrNull() ?: 0

                val start = resolveAcademicDate(d1, m1, refDate)
                val end = resolveAcademicDate(d2, m2, refDate)
                if (start != null && end != null) {
                    candidates.add(ScheduleCandidate(start, end, resId, name, href))
                }
            } else if (name.lowercase().contains("основное")) {
                fallback = name to href
            }
        }

        if (candidates.isEmpty()) return fallback

        val currentWeek = candidates
            .filter { !refDate.isBefore(it.startDate) && !refDate.isAfter(it.endDate) }
            .maxByOrNull { it.resId }

        val chosen = currentWeek
            ?: candidates
                .filter { it.startDate.isAfter(refDate) }
                .minWithOrNull(compareBy<ScheduleCandidate> { it.startDate }.thenByDescending { it.resId })
            ?: candidates.maxWith(compareBy<ScheduleCandidate> { it.startDate }.thenBy { it.resId })

        return chosen.title to chosen.url
    }
    private data class ScheduleCandidate(
        val startDate: LocalDate,
        val endDate: LocalDate,
        val resId: Int,
        val title: String,
        val url: String
    )

    private fun resolveAcademicDate(day: Int, month: Int, refDate: LocalDate): LocalDate? {
        val acadStartYear = if (refDate.monthValue >= 9) refDate.year else refDate.year - 1
        val year = if (month >= 9) acadStartYear else acadStartYear + 1
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }



    private fun findZfoLink(
        section: org.jsoup.nodes.Element,
        groupName: String
    ): Pair<String, String>? {
        val normFull = groupName.lowercase().replace(Regex("""[\s\-–—_]"""), "")
        val normShort = groupName.replace(Regex("""-\d{1,2}$"""), "")
            .lowercase()
            .replace(Regex("""[\s\-–—_]"""), "")

        val links = section.select("a[href*=mod/resource/view.php]").mapNotNull { a ->
            val span = a.selectFirst(".instancename")?.clone()
            span?.select(".accesshide")?.remove()
            val name = span?.text()?.trim() ?: a.text().trim()
            if (!name.lowercase().contains("расписание зфо")) return@mapNotNull null
            name to a.attr("href")
        }

        return links.lastOrNull { (name, _) ->
            val normName = name.lowercase().replace(Regex("""[\s\-–—_]"""), "")
            normName.contains(normFull) || (normShort.length >= 4 && normName.contains(normShort))
        }
    }

    private fun downloadBytes(url: String): ByteArray {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) Firefox/133.0")
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Не удалось скачать расписание: HTTP ${resp.code}")
            resp.body?.bytes() ?: error("Пустой файл расписания")
        }
    }

    private fun checkIsXlsx(bytes: ByteArray, title: String) {
        val isZip = bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        if (!isZip) {
            error("Файл «$title» не в формате .xlsx (вероятно PDF или старый .xls)")
        }
    }

    private fun hasGroupInXlsx(bytes: ByteArray, groupName: String): Boolean {
        val isZip = bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        if (!isZip) return false
        return runCatching {
            XlsxScheduleParser.parse(bytes, groupName)
            true
        }.getOrDefault(false)
    }
    @Synchronized
    fun fetchCourses(login: String, password: String): List<CourseItem> {
        ensureLoggedIn(login, password)
        var html = getText("https://educon2.tyuiu.ru/my/")
        var doc = Jsoup.parse(html)

        // Если сессия протухла — перелогиниваемся один раз
        if (doc.selectFirst("a[href*=/auth/oauth2/login.php]") != null) {
            ensureLoggedIn(login, password, forceRelogin = true)
            html = getText("https://educon2.tyuiu.ru/my/")
            doc = Jsoup.parse(html)
        }

        val idRegex = Regex("""id=(\d+)""")
        var links = doc.select(".block_course_list a[href*=course/view.php?id=]")
        if (links.isEmpty()) {
            links = doc.select("#nav-drawer a[href*=course/view.php?id=]")
        }

        val seen = mutableSetOf<String>()
        val courses = mutableListOf<CourseItem>()
        for (a in links) {
            val href = a.attr("href")
            val id = idRegex.find(href)?.groupValues?.get(1) ?: continue
            val title = a.text().trim()
            if (title.isEmpty() || !seen.add(id)) continue
            courses.add(CourseItem(id = id, title = title, url = href))
        }
        fun fetchCourseContent(login: String, password: String, courseUrl: String): List<CourseSection> {
            ensureLoggedIn(login, password)
            var html = getText(courseUrl)
            var doc = Jsoup.parse(html)

            if (doc.selectFirst("a[href*=/auth/oauth2/login.php]") != null) {
                ensureLoggedIn(login, password, forceRelogin = true)
                html = getText(courseUrl)
                doc = Jsoup.parse(html)
            }

            val sections = mutableListOf<CourseSection>()
            for (sec in doc.select("li.section.main")) {
                val secTitle = sec.selectFirst(".sectionname")?.text()?.trim() ?: "Общий раздел"
                val activities = mutableListOf<CourseActivity>()

                for (act in sec.select("li.activity")) {
                    val link = act.selectFirst("a[href]") ?: continue
                    val href = link.attr("href")
                    val span = link.selectFirst(".instancename")?.clone()
                    span?.select(".accesshide")?.remove()
                    val title = span?.text()?.trim() ?: link.text().trim()
                    if (title.isEmpty()) continue

                    val type = when {
                        href.contains("/mod/assign/") -> "Задание"
                        href.contains("/mod/quiz/") -> "Тест"
                        href.contains("/mod/resource/") -> "Файл"
                        href.contains("/mod/forum/") -> "Форум"
                        href.contains("/mod/page/") -> "Страница"
                        href.contains("/mod/url/") -> "Ссылка"
                        else -> "Элемент"
                    }
                    activities.add(CourseActivity(title = title, type = type, url = href))
                }

                if (activities.isNotEmpty()) {
                    sections.add(CourseSection(title = secTitle, activities = activities))
                }
            }
            return sections
        }
        return courses
    }

    @Synchronized
    fun fetchCourseContent(login: String, password: String, courseUrl: String): List<CourseSection> {
        ensureLoggedIn(login, password)
        var html = getText(courseUrl)
        var doc = Jsoup.parse(html)

        if (doc.selectFirst("a[href*=/auth/oauth2/login.php]") != null) {
            ensureLoggedIn(login, password, forceRelogin = true)
            html = getText(courseUrl)
            doc = Jsoup.parse(html)
        }

        val sections = mutableListOf<CourseSection>()
        for (sec in doc.select("li.section.main")) {
            val secTitle = sec.selectFirst(".sectionname")?.text()?.trim() ?: "Общий раздел"
            val activities = mutableListOf<CourseActivity>()

            for (act in sec.select("li.activity")) {
                val link = act.selectFirst("a[href]") ?: continue
                val href = link.attr("href")
                val span = link.selectFirst(".instancename")?.clone()
                span?.select(".accesshide")?.remove()
                val title = span?.text()?.trim() ?: link.text().trim()
                if (title.isEmpty()) continue

                val type = when {
                    href.contains("/mod/assign/") -> "Задание"
                    href.contains("/mod/quiz/") -> "Тест"
                    href.contains("/mod/resource/") -> "Файл"
                    href.contains("/mod/forum/") -> "Форум"
                    href.contains("/mod/page/") -> "Страница"
                    href.contains("/mod/url/") -> "Ссылка"
                    else -> "Элемент"
                }
                activities.add(CourseActivity(title = title, type = type, url = href))
            }

            if (activities.isNotEmpty()) {
                sections.add(CourseSection(title = secTitle, activities = activities))
            }
        }
        return sections
    }

    fun getCookiesForUrl(url: String): List<String> {
        val host = url.toHttpUrlOrNull()?.host ?: return emptyList()
        val now = System.currentTimeMillis()
        synchronized(cookieLock) {
            val store = currentCookieStoreLocked()
            return store[host]
                ?.filter { it.expiresAt >= now }
                ?.map { "${it.name}=${it.value}; Domain=${it.domain}; Path=${it.path}" }
                ?: emptyList()
        }
    }

    @Synchronized
    fun fetchAssignmentDetail(login: String, password: String, url: String): AssignmentDetail {
        ensureLoggedIn(login, password)
        var page = getPage(url)
        if (isEduconLoginPage(page.first, page.second)) {
            ensureLoggedIn(login, password, forceRelogin = true)
            page = getPage(url)
        }
        if (isEduconLoginPage(page.first, page.second)) error("Сессия Educon не восстановилась. Попробуйте ещё раз.")
        return AssignmentPageParser.parse(page.first, page.second)
    }
    fun downloadResourceFile(login: String, password: String, url: String): Pair<String, ByteArray> {
        ensureLoggedIn(login, password)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) Firefox/133.0")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Не удалось скачать файл: HTTP ${resp.code}")

            val finalUrl = resp.request.url.toString()
            // Если сессия протухла и нас кинуло на страницу входа — перелогиниваемся
            if (finalUrl.contains("/login/index.php") || finalUrl.contains("sso.tyuiu.ru")) {
                ensureLoggedIn(login, password, forceRelogin = true)
                return downloadResourceFile(login, password, url)
            }

            val rawName = resp.request.url.pathSegments.lastOrNull().orEmpty()
            val fileName = java.net.URLDecoder.decode(rawName, "UTF-8")
                .ifBlank { "document.pdf" }
            val bytes = resp.body?.bytes() ?: error("Пустой файл")
            return fileName to bytes
        }
    }
    fun fetchGradesOverview(login: String, password: String): List<CourseGradeOverview> {
        ensureLoggedIn(login, password)
        val url = "https://educon2.tyuiu.ru/grade/report/overview/index.php"
        var html = getText(url)
        var doc = Jsoup.parse(html)

        if (doc.selectFirst("a[href*=/auth/oauth2/login.php]") != null) {
            ensureLoggedIn(login, password, forceRelogin = true)
            html = getText(url)
            doc = Jsoup.parse(html)
        }

        val idRegex = Regex("""id=(\d+)""")
        val list = mutableListOf<CourseGradeOverview>()

        for (tr in doc.select("table#overview-grade tbody tr")) {
            val link = tr.selectFirst("td.c0 a, td a") ?: continue
            val href = link.attr("href")
            val courseId = idRegex.find(href)?.groupValues?.get(1) ?: continue
            val title = link.text().trim()
            val grade = tr.selectFirst("td.c1")?.text()?.trim()
                ?: tr.select("td").getOrNull(1)?.text()?.trim()
                ?: "-"

            if (title.isNotEmpty()) {
                val reportUrl = if (href.contains("grade/report/user")) {
                    href
                } else {
                    "https://educon2.tyuiu.ru/grade/report/user/index.php?id=$courseId"
                }
                list.add(CourseGradeOverview(courseId, title, grade, reportUrl))
            }
        }
        return list
    }

    @Synchronized
    fun fetchCourseGrades(login: String, password: String, reportUrl: String): List<GradeItem> {
        ensureLoggedIn(login, password)
        var html = getText(reportUrl)
        var doc = Jsoup.parse(html)

        if (doc.selectFirst("a[href*=/auth/oauth2/login.php]") != null) {
            ensureLoggedIn(login, password, forceRelogin = true)
            html = getText(reportUrl)
            doc = Jsoup.parse(html)
        }

        val items = mutableListOf<GradeItem>()
        for (tr in doc.select("table.user-grade tbody tr")) {
            val nameEl = tr.selectFirst("th.column-itemname") ?: continue
            val name = nameEl.text().trim()
            if (name.isEmpty()) continue

            val grade = tr.selectFirst("td.column-grade")?.text()?.trim().orEmpty()
            val range = tr.selectFirst("td.column-range")?.text()?.trim().orEmpty()
            val percentage = tr.selectFirst("td.column-percentage")?.text()?.trim().orEmpty()

            // Пропускаем пустые заголовки категорий без оценок
            if (grade.isEmpty() && range.isEmpty()) continue

            val isTotal = tr.hasClass("baggb") ||
                    nameEl.hasClass("baggb") ||
                    name.contains("Итоговая оценка", ignoreCase = true)

            items.add(
                GradeItem(
                    name = name,
                    grade = grade.ifEmpty { "-" },
                    range = range,
                    percentage = percentage,
                    isTotal = isTotal,
                    activityUrl = nameEl.selectFirst("a[href*=/mod/]")?.attr("href").orEmpty()
                )
            )
        }
        return items
    }
    fun fetchUpcomingEvents(login: String, password: String): List<UpcomingEvent> {
        ensureLoggedIn(login, password)
        val url = "https://educon2.tyuiu.ru/my/"
        var html = getText(url)
        var doc = Jsoup.parse(html)

        if (doc.selectFirst("a[href*=/auth/oauth2/login.php]") != null) {
            ensureLoggedIn(login, password, forceRelogin = true)
            html = getText(url)
            doc = Jsoup.parse(html)
        }

        val events = mutableListOf<UpcomingEvent>()
        for (ev in doc.select(".block_calendar_upcoming .event")) {
            val link = ev.selectFirst("a[data-action=view-event], a[href]") ?: continue
            val title = link.text().trim()
            val href = link.attr("href")
            val date = ev.selectFirst(".date")?.text()?.trim().orEmpty()
            val iconSrc = ev.selectFirst("img.icon")?.attr("src").orEmpty()

            val type = when {
                iconSrc.contains("/assign/") -> "Задание"
                iconSrc.contains("/quiz/") -> "Тест"
                else -> "Событие"
            }

            if (title.isNotEmpty()) {
                events.add(UpcomingEvent(title = title, date = date, type = type, url = href))
            }
        }
        return events
    }

    fun fetchUserGroup(
        login: String,
        password: String,
        forceRelogin: Boolean = false
    ): String {
        ensureLoggedIn(login, password, forceRelogin = forceRelogin)

        val profileUrl = "https://educon2.tyuiu.ru/user/profile.php"
        var profileDoc = Jsoup.parse(getText(profileUrl))
        if (profileDoc.selectFirst("a[href*=/auth/oauth2/login.php]") != null) {
            ensureLoggedIn(login, password, forceRelogin = true)
            profileDoc = Jsoup.parse(getText(profileUrl))
        }

        val citySuffixRegex = Regex("""\s*\([^)]*\)\s*$""")
        val hasYearCode = Regex("""-\d{2}\b""")

        val cohortGroups = profileDoc.select("a[href*=/cohort/]")
            .map { it.text().replace(citySuffixRegex, "").trim() }
            .filter { it.isNotBlank() && hasYearCode.containsMatchIn(it) }

        if (cohortGroups.isNotEmpty()) {
            return cohortGroups.first()
        }

        val fullGroupRegex = Regex("""(?<![А-ЯЁа-яёA-Za-z0-9-])([А-ЯЁ]{2,8}[а-яё]{0,3}-\d{2}(?:-\d{1,2}){1,2})(?![А-ЯЁа-яёA-Za-z0-9-])""")
        val shortGroupRegex = Regex("""(?<![А-ЯЁа-яёA-Za-z0-9-])([А-ЯЁ]{2,8}[а-яё]{0,3}-\d{2})(?![А-ЯЁа-яёA-Za-z0-9-])""")

        val profileMain = profileDoc.selectFirst("#region-main")?.text().orEmpty()
        fullGroupRegex.find(profileMain)?.groupValues?.get(1)?.let { return it }

        val myDoc = Jsoup.parse(getText("https://educon2.tyuiu.ru/my/"))
        val coursesText = myDoc.select(".coursename, .course-title, a[href*=/course/view.php]").text()

        val fullFromCourses = fullGroupRegex.findAll(coursesText)
            .map { it.groupValues[1] }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }?.key
        if (fullFromCourses != null) return fullFromCourses

        return shortGroupRegex.find(profileMain)?.groupValues?.get(1)
            ?: shortGroupRegex.findAll(coursesText)
                .map { it.groupValues[1] }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }?.key
                .orEmpty()
    }
    fun fetchUserFullName(login: String, password: String): String {
        ensureLoggedIn(login, password)
        val url = "https://educon2.tyuiu.ru/my/"
        var html = getText(url)
        var doc = Jsoup.parse(html)

        if (doc.selectFirst("a[href*=/auth/oauth2/login.php]") != null) {
            ensureLoggedIn(login, password, forceRelogin = true)
            html = getText(url)
            doc = Jsoup.parse(html)
        }

        val direct = listOf(
            doc.selectFirst(".usermenu .usertext")?.text(),
            doc.selectFirst("span.usertext")?.text(),
            doc.selectFirst(".logininfo a")?.text(),
            doc.selectFirst("img.userpicture")?.attr("title")
                ?.replace(Regex("""^Изображение пользователя\s+""", RegexOption.IGNORE_CASE), "")
        )
            .mapNotNull { it?.trim() }
            .firstOrNull { name ->
                name.isNotBlank() &&
                        !name.contains("Личный кабинет", ignoreCase = true) &&
                        !name.contains("Вход", ignoreCase = true) &&
                        name.split(Regex("""\s+""")).size >= 2
            }

        if (direct != null) return direct

        // Запасной вариант — заголовок на странице профиля
        val profileDoc = Jsoup.parse(getText("https://educon2.tyuiu.ru/user/profile.php"))
        return profileDoc.selectFirst(".page-header-headings h1, h1.h2, #page-header h1")
            ?.text()
            ?.trim()
            .orEmpty()
    }
    private fun getText(url: String): String = getPage(url).first

    private fun getPage(url: String): Pair<String, String> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) Firefox/133.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} при запросе $url")
            return resp.body?.string().orEmpty() to resp.request.url.toString()
        }


    }
}