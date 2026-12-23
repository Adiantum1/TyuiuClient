package com.example.tyuiuclient

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.ClipData
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

private enum class Screen {
    LOGIN, DASHBOARD, SCHEDULE, COURSES, COURSE_DETAIL, PORTFOLIO, ATTESTATION,
    ASSIGNMENT_DETAIL, WEBVIEW, GRADES_OVERVIEW, COURSE_GRADES, EVENTS,
    SETTINGS,
}

private enum class StartupStage {
    INTRO_TO_LOGIN, INTRO_TO_WELCOME, WELCOME, CONTENT;

    val isIntro: Boolean
        get() = this == INTRO_TO_LOGIN || this == INTRO_TO_WELCOME
}

private data class BellSlot(val number: Int, val start: LocalTime, val end: LocalTime)

private val BELL_SCHEDULE = listOf(
    BellSlot(1, LocalTime.of(8, 0), LocalTime.of(9, 35)),
    BellSlot(2, LocalTime.of(9, 55), LocalTime.of(11, 30)),
    BellSlot(3, LocalTime.of(11, 50), LocalTime.of(13, 25)),
    BellSlot(4, LocalTime.of(13, 55), LocalTime.of(15, 30)),
    BellSlot(5, LocalTime.of(15, 40), LocalTime.of(17, 15)),
    BellSlot(6, LocalTime.of(17, 25), LocalTime.of(19, 0)),
    BellSlot(7, LocalTime.of(19, 5), LocalTime.of(20, 30)),
    BellSlot(8, LocalTime.of(20, 35), LocalTime.of(22, 0))
)

private fun formatShortName(fullName: String): String {
    val parts = fullName.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return "Студент ТИУ"
    val surname = parts[0]
    val initials = parts.drop(1).take(2).joinToString("") { "${it.first().uppercaseChar()}." }
    return if (initials.isNotEmpty()) "$surname $initials" else surname
}

fun formatShortFio(raw: String): String {
    val parts = raw.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
    return when {
        parts.size >= 3 -> "${parts[0]} ${parts[1].first()}.${parts[2].first()}."
        parts.size == 2 -> "${parts[0]} ${parts[1].first()}."
        parts.size == 1 -> parts[0]
        else -> "Студент ТИУ"
    }
}

private fun getBellStatus(now: LocalTime): Pair<String, String> {
    fun formatLeft(target: LocalTime): String {
        val totalSec = Duration.between(now, target).seconds.coerceAtLeast(0)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return when {
            h > 0 -> "$h ч $m мин"
            m > 0 -> "$m мин $s сек"
            else -> "$s сек"
        }
    }

    for (slot in BELL_SCHEDULE) {
        if (!now.isBefore(slot.start) && now.isBefore(slot.end)) {
            return "${slot.number}-я пара (${slot.start}–${slot.end})" to "До перемены: ${formatLeft(slot.end)}"
        }
        if (now.isBefore(slot.start)) {
            val label = if (slot.number == 1) "До начала занятий" else "Перемена"
            return label to "До ${slot.number}-й пары: ${formatLeft(slot.start)}"
        }
    }
    return "Пары закончились" to "Отдыхай"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        splashScreen.setOnExitAnimationListener { splashViewProvider ->
            val splashView = splashViewProvider.view
            val iconView = runCatching { splashViewProvider.iconView }.getOrNull()
            val animators = mutableListOf<Animator>(
                ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f)
            )
            if (iconView != null) {
                animators += ObjectAnimator.ofFloat(iconView, View.SCALE_X, 1f, 1.16f)
                animators += ObjectAnimator.ofFloat(iconView, View.SCALE_Y, 1f, 1.16f)
                animators += ObjectAnimator.ofFloat(iconView, View.ALPHA, 1f, 0f)
            }
            AnimatorSet().apply {
                playTogether(animators)
                duration = 320L
                interpolator = DecelerateInterpolator()
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        splashViewProvider.remove()
                    }
                    override fun onAnimationCancel(animation: Animator) {
                        splashViewProvider.remove()
                    }
                })
                start()
            }
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val prefs = AppPrefs(this)
        val cacheFile = File(filesDir, "schedule_cache.xlsx")

        setContent {
            TyuiuApp(prefs = prefs, cacheFile = cacheFile)
        }
    }
}

@Composable
fun TyuiuApp(prefs: AppPrefs, cacheFile: File) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val client = remember { TyuiuClient() }
    val accountCache = remember { AccountStateCache() }

    // Dialog & sheet state
    var showLayoutDialog by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var showAccountSwitcher by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var addAccountLoading by remember { mutableStateOf(false) }
    var addAccountError by remember { mutableStateOf<String?>(null) }

    val hasSavedSession = remember {
        prefs.isLoggedIn && prefs.login.isNotBlank() && prefs.password.isNotBlank()
    }
    var currentScreen by remember {
        mutableStateOf(if (hasSavedSession) Screen.DASHBOARD else Screen.LOGIN)
    }

    // Background, Parallax & Dynamic Palette state
    var bgMode by remember { mutableIntStateOf(prefs.bgMode) }
    var customBgUri by remember { mutableStateOf(prefs.customBgUri) }
    var customBgType by remember { mutableStateOf(prefs.customBgType) }
    var particlesOverlayOnCustomBg by remember { mutableStateOf(prefs.particlesOverlayOnCustomBg) }
    var parallaxEnabled by remember { mutableStateOf(prefs.parallaxEnabled) }
    var splashesEnabled by remember { mutableStateOf(prefs.splashesEnabled) }
    var appIconVariant by remember { mutableStateOf(prefs.appIconVariant) }
    var avatarVersion by remember { mutableLongStateOf(prefs.avatarVersion) }
    var customAppIconVersion by remember { mutableLongStateOf(prefs.customAppIconVersion) }
    // Restore the next stage instead of replaying an animation interrupted by Activity recreation.
    var startupStage by rememberSaveable(
        stateSaver = Saver<StartupStage, String>(
            save = { stage ->
                if (stage == StartupStage.INTRO_TO_WELCOME) StartupStage.WELCOME.name
                else StartupStage.CONTENT.name
            },
            restore = { saved ->
                if (saved == StartupStage.WELCOME.name && hasSavedSession) StartupStage.WELCOME
                else StartupStage.CONTENT
            }
        )
    ) {
        mutableStateOf(if (hasSavedSession) StartupStage.INTRO_TO_WELCOME else StartupStage.INTRO_TO_LOGIN)
    }

    val rootEntrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        rootEntrance.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
        )
    }

    var useAutoPalette by remember { mutableStateOf(prefs.useAutoPalette) }
    var manualPrimary by remember { mutableStateOf(Color(prefs.manualPrimaryColor)) }
    var manualSecondary by remember { mutableStateOf(Color(prefs.manualSecondaryColor)) }
    var extractedPrimary by remember { mutableStateOf(Color(prefs.extractedPrimaryColor)) }
    var extractedSecondary by remember { mutableStateOf(Color(prefs.extractedSecondaryColor)) }

    val activePalette = remember(
        useAutoPalette, bgMode, customBgUri,
        manualPrimary, manualSecondary,
        extractedPrimary, extractedSecondary
    ) {
        when {
            !useAutoPalette -> AppAccentPalette(manualPrimary, manualSecondary)
            bgMode == 4 && customBgUri.isNotBlank() -> AppAccentPalette(extractedPrimary, extractedSecondary)
            else -> DynamicPaletteEngine.defaultForBgMode(bgMode)
        }
    }

    // Extract accent colors automatically when custom background changes
    LaunchedEffect(customBgUri, customBgType) {
        if (customBgUri.isNotBlank() && customBgType != CustomBgType.NONE) {
            val extracted = DynamicPaletteEngine.extractFromMedia(context, customBgUri, customBgType)
            if (extracted != null) {
                extractedPrimary = extracted.primary
                extractedSecondary = extracted.secondary
                prefs.extractedPrimaryColor = extracted.primary.toArgb()
                prefs.extractedSecondaryColor = extracted.secondary.toArgb()
            }
        }
    }

    val parallaxTilt by rememberParallaxTilt(enabled = parallaxEnabled && bgMode != 0)

    // Multi-account state
    var savedAccounts by remember { mutableStateOf(prefs.getSavedAccounts()) }
    var activeAccountId by remember {
        mutableStateOf(
            prefs.activeAccountId.ifBlank { AppPrefs.normalizeAccountId(prefs.login) }
        )
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(prefs.isLoggedIn, activeAccountId) {
        if (prefs.isLoggedIn) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            ScheduleCheckWorker.schedule(context)
        } else {
            ScheduleCheckWorker.cancel(context)
        }
    }

    var scheduleDiff by remember { mutableStateOf<ScheduleDiffData?>(null) }

    var login by remember { mutableStateOf(prefs.login) }
    var password by remember { mutableStateOf(prefs.password) }
    var group by remember { mutableStateOf(prefs.group) }
    var fullName by remember { mutableStateOf(prefs.fullName) }
    var customName by remember { mutableStateOf(prefs.customName) }

    val currentAccKey = activeAccountId.ifBlank { AppPrefs.normalizeAccountId(login) }
    var subgroupFilter by remember(currentAccKey) {
        mutableStateOf(prefs.getSubgroupFilter(currentAccKey))
    }

    var schedule by remember { mutableStateOf<List<DaySchedule>>(emptyList()) }
    var scheduleTitle by remember { mutableStateOf(prefs.scheduleTitle) }
    var courses by remember { mutableStateOf<List<CourseItem>>(emptyList()) }
    var gradesOverview by remember { mutableStateOf<List<CourseGradeOverview>>(emptyList()) }
    var selectedGradeCourse by remember { mutableStateOf<CourseGradeOverview?>(null) }
    var courseGrades by remember { mutableStateOf<List<GradeItem>>(emptyList()) }
    var upcomingEvents by remember { mutableStateOf<List<UpcomingEvent>>(emptyList()) }

    var selectedCourse by remember { mutableStateOf<CourseItem?>(null) }
    var courseSections by remember { mutableStateOf<List<CourseSection>>(emptyList()) }
    var assignmentDetail by remember { mutableStateOf<AssignmentDetail?>(null) }

    var portfolio by remember { mutableStateOf<PortfolioData?>(null) }
    var portfolioLoading by remember { mutableStateOf(false) }
    var portfolioError by remember { mutableStateOf<String?>(null) }

    var webViewUrl by remember { mutableStateOf("") }
    var webViewTitle by remember { mutableStateOf("") }
    var webViewReturnScreen by remember { mutableStateOf(Screen.COURSE_DETAIL) }

    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var tiles by remember { mutableStateOf(prefs.getTiles()) }

    var hiddenCourses by remember { mutableStateOf(prefs.hiddenCourses) }
    var hiddenGrades by remember { mutableStateOf(prefs.hiddenGrades) }
    var hiddenEvents by remember { mutableStateOf(prefs.hiddenEvents) }
    var recentCourseIds by remember { mutableStateOf(prefs.getRecentCourseIds()) }

    fun activeCacheFile(): File {
        val accFile = scheduleCacheFileForAccount(context, activeAccountId)
        return if (accFile.exists()) accFile else cacheFile
    }

    fun snapshotCurrentAccount() {
        val id = activeAccountId.ifBlank { AppPrefs.normalizeAccountId(login) }
        if (id.isNotBlank()) {
            accountCache.put(
                id,
                AccountStateSnapshot(
                    schedule = schedule,
                    scheduleTitle = scheduleTitle,
                    scheduleDiff = scheduleDiff,
                    courses = courses,
                    gradesOverview = gradesOverview,
                    upcomingEvents = upcomingEvents,
                    portfolio = portfolio
                )
            )
        }
    }

    fun switchToAccount(target: SavedAccount) {
        if (target.id == activeAccountId && currentScreen != Screen.LOGIN) return
        // 1. Save current account state to memory cache
        snapshotCurrentAccount()

        // 2. Apply target account immediately (0 ms, no loading screen)
        activeAccountId = target.id
        login = target.login
        password = target.password
        group = target.group
        fullName = target.fullName
        customName = target.customName
        scheduleTitle = target.scheduleTitle.ifBlank { "Расписание" }
        errorText = null
        portfolioError = null

        client.switchAccount(target.login)
        prefs.applyAccountToActivePrefs(target)
        savedAccounts = prefs.getSavedAccounts()

        // 3. Restore cached state instantly
        val cached = accountCache.get(target.id)
        if (cached != null) {
            schedule = cached.schedule
            scheduleTitle = cached.scheduleTitle
            scheduleDiff = cached.scheduleDiff
            courses = cached.courses
            gradesOverview = cached.gradesOverview
            upcomingEvents = cached.upcomingEvents
            portfolio = cached.portfolio
        } else {
            schedule = emptyList()
            scheduleDiff = null
            courses = emptyList()
            gradesOverview = emptyList()
            upcomingEvents = emptyList()
            portfolio = null

            // Load per-account cached schedule from disk seamlessly in background
            val file = scheduleCacheFileForAccount(context, target.id)
            if (file.exists() && target.group.isNotBlank()) {
                scope.launch {
                    val parsed = withContext(Dispatchers.IO) {
                        runCatching { XlsxScheduleParser.parse(file.readBytes(), target.group) }
                            .getOrDefault(emptyList())
                    }
                    if (activeAccountId == target.id) {
                        schedule = parsed
                    }
                }
            }
        }

        if (currentScreen == Screen.LOGIN) {
            currentScreen = Screen.DASHBOARD
        }
        Toast.makeText(context, "Аккаунт: ${target.displayTitle}", Toast.LENGTH_SHORT).show()
    }

    fun addAndSwitchAccount(newLogin: String, newPassword: String) {
        addAccountLoading = true
        addAccountError = null
        scope.launch {
            try {
                val resolvedGroup = withContext(Dispatchers.IO) {
                    runCatching {
                        client.fetchUserGroup(newLogin, newPassword, forceRelogin = true)
                    }.getOrDefault("")
                }
                val res = withContext(Dispatchers.IO) {
                    client.fetchLatestScheduleXlsx(newLogin, newPassword, resolvedGroup)
                }
                val resolvedName = res.fullName.ifBlank {
                    withContext(Dispatchers.IO) {
                        runCatching { client.fetchUserFullName(newLogin, newPassword) }.getOrDefault("")
                    }
                }
                val newId = AppPrefs.normalizeAccountId(newLogin)
                val accFile = scheduleCacheFileForAccount(context, newId)
                withContext(Dispatchers.IO) { accFile.writeBytes(res.xlsxBytes) }

                val parsed = if (resolvedGroup.isNotBlank()) {
                    withContext(Dispatchers.IO) {
                        runCatching { XlsxScheduleParser.parse(res.xlsxBytes, resolvedGroup) }
                            .getOrDefault(emptyList())
                    }
                } else emptyList()

                val newAccount = SavedAccount(
                    id = newId,
                    login = newLogin,
                    password = newPassword,
                    fullName = resolvedName,
                    customName = "",
                    group = resolvedGroup,
                    scheduleTitle = res.scheduleTitle
                )
                accountCache.put(
                    newId,
                    AccountStateSnapshot(
                        schedule = parsed,
                        scheduleTitle = res.scheduleTitle
                    )
                )
                savedAccounts = prefs.upsertAccount(newAccount)
                showAddAccountDialog = false
                switchToAccount(newAccount)
            } catch (e: Exception) {
                addAccountError = e.message ?: "Не удалось войти в аккаунт"
            } finally {
                addAccountLoading = false
            }
        }
    }

    fun performLogout() {
        val currentId = activeAccountId
        client.clearSession()
        accountCache.remove(currentId)
        prefs.logout(removeCurrentFromSaved = false)

        login = ""
        password = ""
        group = ""
        fullName = ""
        customName = ""
        activeAccountId = ""
        schedule = emptyList()
        scheduleDiff = null
        courses = emptyList()
        gradesOverview = emptyList()
        courseGrades = emptyList()
        upcomingEvents = emptyList()
        portfolio = null
        selectedCourse = null
        selectedGradeCourse = null
        errorText = null
        portfolioError = null
        startupStage = StartupStage.CONTENT
        currentScreen = Screen.LOGIN

        scope.launch(Dispatchers.IO) { ScheduleDiffStorage.clear(context) }
    }

    LaunchedEffect(Unit) {
        scheduleDiff = withContext(Dispatchers.IO) { ScheduleDiffStorage.load(context) }
        if (prefs.isLoggedIn && (login.isBlank() || password.isBlank())) {
            prefs.isLoggedIn = false
            startupStage = if (startupStage.isIntro) StartupStage.INTRO_TO_LOGIN else StartupStage.CONTENT
            currentScreen = Screen.LOGIN
            return@LaunchedEffect
        }
        if (prefs.isLoggedIn) {
            client.switchAccount(login)
        }
        val fileToRead = activeCacheFile()
        if (fileToRead.exists() && group.isNotBlank()) {
            runCatching {
                schedule = withContext(Dispatchers.IO) {
                    XlsxScheduleParser.parse(fileToRead.readBytes(), group)
                }
            }
        }
        if (prefs.isLoggedIn && (fullName.isBlank() || fullName.startsWith("Изображение", ignoreCase = true)) && login.isNotBlank() && password.isNotBlank()) {
            runCatching {
                val loadedName = withContext(Dispatchers.IO) {
                    client.fetchUserFullName(login.trim(), password)
                }
                if (loadedName.isNotBlank()) {
                    prefs.fullName = loadedName
                    fullName = loadedName
                    savedAccounts = prefs.upsertAccount(
                        SavedAccount(
                            id = activeAccountId.ifBlank { AppPrefs.normalizeAccountId(login) },
                            login = login.trim(),
                            password = password,
                            fullName = loadedName,
                            customName = customName,
                            group = group,
                            scheduleTitle = scheduleTitle
                        )
                    )
                }
            }
        }
    }

    fun refreshSchedule(onSuccess: () -> Unit = {}) {
        isLoading = true
        errorText = null
        scope.launch {
            try {
                val cleanLogin = login.trim()
                val previousGroup = prefs.group
                var resolvedGroup = group.trim()
                if (resolvedGroup.isBlank()) {
                    resolvedGroup = withContext(Dispatchers.IO) {
                        client.fetchUserGroup(cleanLogin, password)
                    }
                    if (resolvedGroup.isNotBlank()) {
                        group = resolvedGroup
                    }
                }

                val res = withContext(Dispatchers.IO) {
                    client.fetchLatestScheduleXlsx(cleanLogin, password, resolvedGroup)
                }

                val accId = AppPrefs.normalizeAccountId(cleanLogin)
                activeAccountId = accId
                val perAccountCache = scheduleCacheFileForAccount(context, accId)
                withContext(Dispatchers.IO) {
                    cacheFile.writeBytes(res.xlsxBytes)
                    perAccountCache.writeBytes(res.xlsxBytes)
                }

                val parsed = if (resolvedGroup.isNotBlank()) {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            XlsxScheduleParser.parse(res.xlsxBytes, resolvedGroup)
                        }
                    }.getOrElse { emptyList() }
                } else {
                    emptyList()
                }

                val updatedFullName = res.fullName.ifBlank { fullName }
                fullName = updatedFullName
                scheduleTitle = res.scheduleTitle

                val savedAcc = SavedAccount(
                    id = accId,
                    login = cleanLogin,
                    password = password,
                    fullName = updatedFullName,
                    customName = customName,
                    group = resolvedGroup,
                    scheduleTitle = res.scheduleTitle
                )
                prefs.applyAccountToActivePrefs(savedAcc)
                savedAccounts = prefs.getSavedAccounts()

                if (schedule.isNotEmpty() && resolvedGroup.equals(previousGroup, ignoreCase = true)) {
                    val diff = ScheduleDiffEngine.compute(schedule, parsed)
                    if (diff.isNotEmpty()) {
                        val diffData = ScheduleDiffData(System.currentTimeMillis(), diff)
                        scheduleDiff = diffData
                        withContext(Dispatchers.IO) { ScheduleDiffStorage.save(context, diffData) }
                    }
                } else if (!resolvedGroup.equals(previousGroup, ignoreCase = true)) {
                    scheduleDiff = null
                    withContext(Dispatchers.IO) { ScheduleDiffStorage.clear(context) }
                }

                schedule = parsed
                snapshotCurrentAccount()
                onSuccess()

                if (resolvedGroup.isBlank()) {
                    showGroupDialog = true
                }
            } catch (e: Exception) {
                errorText = e.message ?: "Неизвестная ошибка"
            } finally {
                isLoading = false
            }
        }
    }

    fun loadPortfolio() {
        portfolioLoading = true
        portfolioError = null
        scope.launch {
            try {
                portfolio = withContext(Dispatchers.IO) {
                    client.fetchPortfolio(login.trim(), password)
                }
                snapshotCurrentAccount()
            } catch (e: Exception) {
                portfolioError = e.message ?: "Ошибка загрузки портфолио"
            } finally {
                portfolioLoading = false
            }
        }
    }

    fun deletePortfolio(item: PortfolioItem) {
        portfolioLoading = true
        portfolioError = null
        scope.launch {
            try {
                portfolio = withContext(Dispatchers.IO) {
                    client.deletePortfolioItem(login.trim(), password, item.id)
                }
                snapshotCurrentAccount()
            } catch (e: Exception) {
                portfolioError = e.message ?: "Ошибка удаления"
            } finally {
                portfolioLoading = false
            }
        }
    }

    fun loadCourses() {
        isLoading = true
        errorText = null
        scope.launch {
            try {
                courses = withContext(Dispatchers.IO) {
                    client.fetchCourses(login.trim(), password)
                }
                snapshotCurrentAccount()
            } catch (e: Exception) {
                errorText = e.message ?: "Не удалось загрузить курсы"
            } finally {
                isLoading = false
            }
        }
    }

    fun loadGradesOverview() {
        isLoading = true
        errorText = null
        scope.launch {
            try {
                gradesOverview = withContext(Dispatchers.IO) {
                    client.fetchGradesOverview(login.trim(), password)
                }
                snapshotCurrentAccount()
            } catch (e: Exception) {
                errorText = e.message ?: "Не удалось загрузить оценки"
            } finally {
                isLoading = false
            }
        }
    }

    fun openCourseGrades(item: CourseGradeOverview) {
        selectedGradeCourse = item
        courseGrades = emptyList()
        currentScreen = Screen.COURSE_GRADES
        isLoading = true
        errorText = null
        scope.launch {
            try {
                courseGrades = withContext(Dispatchers.IO) {
                    client.fetchCourseGrades(login.trim(), password, item.reportUrl)
                }
            } catch (e: Exception) {
                errorText = e.message ?: "Не удалось загрузить оценки по курсу"
            } finally {
                isLoading = false
            }
        }
    }

    fun loadEvents() {
        isLoading = true
        errorText = null
        scope.launch {
            try {
                upcomingEvents = withContext(Dispatchers.IO) {
                    client.fetchUpcomingEvents(login.trim(), password)
                }
                snapshotCurrentAccount()
            } catch (e: Exception) {
                errorText = e.message ?: "Не удалось загрузить события"
            } finally {
                isLoading = false
            }
        }
    }

    fun openCourse(course: CourseItem) {
        prefs.recordRecentCourse(course.id)
        recentCourseIds = prefs.getRecentCourseIds()
        selectedCourse = course
        courseSections = emptyList()
        currentScreen = Screen.COURSE_DETAIL
        isLoading = true
        errorText = null
        scope.launch {
            try {
                courseSections = withContext(Dispatchers.IO) {
                    client.fetchCourseContent(login.trim(), password, course.url)
                }
            } catch (e: Exception) {
                errorText = e.message ?: "Не удалось загрузить курс"
            } finally {
                isLoading = false
            }
        }
    }

    fun openActivity(act: CourseActivity) {
        when {
            act.url.contains("/mod/assign/") -> {
                assignmentDetail = null
                currentScreen = Screen.ASSIGNMENT_DETAIL
                isLoading = true
                errorText = null
                scope.launch {
                    try {
                        assignmentDetail = withContext(Dispatchers.IO) {
                            client.fetchAssignmentDetail(login.trim(), password, act.url)
                        }
                    } catch (e: Exception) {
                        errorText = e.message ?: "Не удалось загрузить задание"
                    } finally {
                        isLoading = false
                    }
                }
            }

            act.url.contains("/mod/resource/") -> {
                isLoading = true
                scope.launch {
                    try {
                        val (fileName, bytes) = withContext(Dispatchers.IO) {
                            client.downloadResourceFile(login.trim(), password, act.url)
                        }
                        val file = withContext(Dispatchers.IO) {
                            val dir = File(context.cacheDir, "downloads").apply { mkdirs() }
                            File(dir, fileName).apply { writeBytes(bytes) }
                        }
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val ext = file.extension.lowercase()
                        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, mime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Открыть файл"))
                    } catch (e: Exception) {
                        Toast.makeText(
                            context,
                            e.message ?: "Не удалось открыть файл",
                            Toast.LENGTH_LONG
                        ).show()
                    } finally {
                        isLoading = false
                    }
                }
            }

            else -> {
                webViewTitle = act.title
                webViewUrl = act.url
                webViewReturnScreen = Screen.COURSE_DETAIL
                currentScreen = Screen.WEBVIEW
            }
        }
    }

    BackHandler(enabled = currentScreen != Screen.LOGIN && currentScreen != Screen.DASHBOARD) {
        currentScreen = when (currentScreen) {
            Screen.COURSE_DETAIL -> Screen.COURSES
            Screen.ASSIGNMENT_DETAIL -> Screen.COURSE_DETAIL
            Screen.COURSE_GRADES -> Screen.GRADES_OVERVIEW
            Screen.WEBVIEW -> webViewReturnScreen
            else -> Screen.DASHBOARD
        }
    }

    TechTheme(palette = activePalette) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = rootEntrance.value
                    alpha = p
                    scaleX = 0.97f + 0.03f * p
                    scaleY = 0.97f + 0.03f * p
                }
        ) {
            AppBackgroundHost(
                bgMode = bgMode,
                customBgUri = customBgUri,
                customBgType = customBgType,
                particlesOverlayOnCustomBg = particlesOverlayOnCustomBg,
                parallaxTilt = parallaxTilt
            )

            if (showAccountSwitcher) {
                AccountSwitcherSheet(
                    accounts = savedAccounts,
                    activeAccountId = activeAccountId,
                    avatarVersion = avatarVersion,
                    onDismiss = { showAccountSwitcher = false },
                    onSwitchAccount = { acc -> switchToAccount(acc) },
                    onAddAccountClick = {
                        addAccountError = null
                        showAddAccountDialog = true
                    },
                    onRemoveAccount = { acc ->
                        accountCache.remove(acc.id)
                        savedAccounts = prefs.removeAccount(acc.id)
                        client.clearSession(acc.login)
                    }
                )
            }

            if (showAddAccountDialog) {
                AddAccountDialog(
                    isLoading = addAccountLoading,
                    errorText = addAccountError,
                    onDismiss = { showAddAccountDialog = false },
                    onSubmit = { newLogin, newPass -> addAndSwitchAccount(newLogin, newPass) }
                )
            }

            if (showGroupDialog) {
                var draftGroup by remember(group) { mutableStateOf(group) }
                AlertDialog(
                    onDismissRequest = { showGroupDialog = false },
                    title = { Text("Учебная группа") },
                    text = {
                        OutlinedTextField(
                            value = draftGroup,
                            onValueChange = { draftGroup = it },
                            label = { Text("Группа") },
                            placeholder = { Text("АТПб-26-1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        Button(
                            enabled = draftGroup.isNotBlank(),
                            onClick = {
                                val clean = draftGroup.trim()
                                group = clean
                                prefs.group = clean
                                if (activeAccountId.isNotBlank()) {
                                    savedAccounts = prefs.upsertAccount(
                                        SavedAccount(
                                            id = activeAccountId,
                                            login = login,
                                            password = password,
                                            fullName = fullName,
                                            customName = customName,
                                            group = clean,
                                            scheduleTitle = scheduleTitle
                                        )
                                    )
                                }
                                showGroupDialog = false
                                val fileToRead = activeCacheFile()
                                if (fileToRead.exists()) {
                                    scope.launch {
                                        runCatching {
                                            schedule = withContext(Dispatchers.IO) {
                                                XlsxScheduleParser.parse(fileToRead.readBytes(), clean)
                                            }
                                            snapshotCurrentAccount()
                                        }
                                    }
                                } else {
                                    refreshSchedule()
                                }
                            }
                        ) { Text("Сохранить") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showGroupDialog = false }) { Text("Отмена") }
                    }
                )
            }

            if (showLayoutDialog) {
                var draft by remember(tiles, hiddenCourses, hiddenGrades, hiddenEvents) {
                    mutableStateOf(prefs.exportLayoutJson())
                }
                AlertDialog(
                    onDismissRequest = { showLayoutDialog = false },
                    title = { Text("Раскладка") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Порядок плиток и скрытые элементы уже сохраняются при обновлении. Код нужен только для переноса.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("tyuiu_layout", prefs.exportLayoutJson()))
                                        Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                                    }
                                ) { Text("Копировать") }
                                Button(
                                    onClick = {
                                        if (prefs.importLayoutJson(draft)) {
                                            tiles = prefs.getTiles()
                                            hiddenCourses = prefs.hiddenCourses
                                            hiddenGrades = prefs.hiddenGrades
                                            hiddenEvents = prefs.hiddenEvents
                                            showLayoutDialog = false
                                            Toast.makeText(context, "Применено", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Битый формат", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) { Text("Импорт") }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showLayoutDialog = false }) { Text("Закрыть") }
                    }
                )
            }

            if (!startupStage.isIntro) when (currentScreen) {
                Screen.SETTINGS -> SettingsScreen(
                    activeAccountId = activeAccountId.ifBlank { AppPrefs.normalizeAccountId(login) },
                    fullName = fullName,
                    customName = customName,
                    group = group,
                    avatarVersion = avatarVersion,
                    appIconVariant = appIconVariant,
                    customAppIconVersion = customAppIconVersion,
                    bgMode = bgMode,
                    customBgType = customBgType,
                    hasCustomBg = customBgUri.isNotBlank() && customBgType != CustomBgType.NONE,
                    particlesOverlayOnCustomBg = particlesOverlayOnCustomBg,
                    parallaxEnabled = parallaxEnabled,
                    splashesEnabled = splashesEnabled,
                    useAutoPalette = useAutoPalette,
                    activePalette = activePalette,
                    savedAccountsCount = savedAccounts.size,
                    onBack = { currentScreen = Screen.DASHBOARD },
                    onSaveCustomName = { newName ->
                        customName = newName.trim()
                        prefs.customName = customName
                        if (activeAccountId.isNotBlank()) {
                            savedAccounts = prefs.upsertAccount(
                                SavedAccount(
                                    id = activeAccountId,
                                    login = login,
                                    password = password,
                                    fullName = fullName,
                                    customName = customName,
                                    group = group,
                                    scheduleTitle = scheduleTitle
                                )
                            )
                        }
                        Toast.makeText(context, "Имя сохранено", Toast.LENGTH_SHORT).show()
                    },
                    onAvatarUpdated = {
                        val nextVer = System.currentTimeMillis()
                        avatarVersion = nextVer
                        prefs.avatarVersion = nextVer
                        Toast.makeText(context, "Аватарка обновлена", Toast.LENGTH_SHORT).show()
                    },
                    onSelectAppIcon = { variant ->
                        if (variant != appIconVariant) {
                            appIconVariant = variant
                            prefs.appIconVariant = variant
                            AppIconManager.applyAppIcon(context, variant)
                            Toast.makeText(context, "Иконка «${variant.title}» применена", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onCustomAppIconUpdated = {
                        val nextVer = System.currentTimeMillis()
                        customAppIconVersion = nextVer
                        prefs.customAppIconVersion = nextVer
                    },
                    onEditGroup = { showGroupDialog = true },
                    onSelectBgMode = { mode ->
                        bgMode = mode
                        prefs.bgMode = mode
                    },
                    onPickCustomBgUri = { uri ->
                        scope.launch {
                            val persisted = persistCustomBackgroundMedia(context, uri)
                            if (persisted != null) {
                                customBgUri = persisted.first
                                customBgType = persisted.second
                                bgMode = 4
                                prefs.customBgUri = persisted.first
                                prefs.customBgType = persisted.second
                                prefs.bgMode = 4
                                Toast.makeText(context, "Фон установлен", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Не удалось загрузить файл", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onClearCustomBg = {
                        customBgUri = ""
                        customBgType = CustomBgType.NONE
                        prefs.customBgUri = ""
                        prefs.customBgType = CustomBgType.NONE
                        if (bgMode == 4) {
                            bgMode = 1
                            prefs.bgMode = 1
                        }
                    },
                    onToggleParticlesOverlay = { enabled ->
                        particlesOverlayOnCustomBg = enabled
                        prefs.particlesOverlayOnCustomBg = enabled
                    },
                    onToggleParallax = { enabled ->
                        parallaxEnabled = enabled
                        prefs.parallaxEnabled = enabled
                    },
                    onToggleSplashes = { enabled ->
                        splashesEnabled = enabled
                        prefs.splashesEnabled = enabled
                    },
                    onToggleAutoPalette = { enabled ->
                        useAutoPalette = enabled
                        prefs.useAutoPalette = enabled
                    },
                    onSelectManualPrimary = { color ->
                        manualPrimary = color
                        prefs.manualPrimaryColor = color.toArgb()
                    },
                    onSelectManualSecondary = { color ->
                        manualSecondary = color
                        prefs.manualSecondaryColor = color.toArgb()
                    },
                    onOpenAccounts = { showAccountSwitcher = true },
                    onOpenLayout = { showLayoutDialog = true },
                    onLogout = { performLogout() }
                )

                Screen.ATTESTATION -> AttestationScreen(
                    currentUserFullName = fullName,
                    bgMode = bgMode,
                    onBack = { currentScreen = Screen.DASHBOARD }
                )

                Screen.LOGIN -> LoginScreen(
                    login = login,
                    onLoginChange = { login = it },
                    password = password,
                    onPasswordChange = { password = it },
                    savedAccounts = savedAccounts,
                    onQuickSelectAccount = { acc -> switchToAccount(acc) },
                    isLoading = isLoading,
                    errorText = errorText,
                    onSubmit = {
                        refreshSchedule(onSuccess = {
                            currentScreen = Screen.DASHBOARD
                            startupStage = StartupStage.WELCOME
                        })
                    }
                )

                Screen.PORTFOLIO -> PortfolioScreen(
                    data = portfolio,
                    isLoading = portfolioLoading,
                    errorText = portfolioError,
                    bgMode = bgMode,
                    onBack = { currentScreen = Screen.DASHBOARD },
                    onRefresh = { loadPortfolio() },
                    onOpenUrl = { title, url ->
                        webViewTitle = title
                        webViewUrl = url
                        webViewReturnScreen = Screen.PORTFOLIO
                        currentScreen = Screen.WEBVIEW
                    },
                    onDeleteItem = { deletePortfolio(it) }
                )

                Screen.DASHBOARD -> DashboardScreen(
                    activeAccountId = activeAccountId.ifBlank { AppPrefs.normalizeAccountId(login) },
                    avatarVersion = avatarVersion,
                    splashesEnabled = splashesEnabled,
                    onOpenLayout = { currentScreen = Screen.SETTINGS },
                    onOpenAccountSwitcher = { showAccountSwitcher = true },
                    schedule = schedule,
                    onEditGroup = { showGroupDialog = true },
                    fullName = fullName,
                    customName = customName,
                    group = group,
                    tiles = tiles,
                    bgMode = bgMode,
                    parallaxTilt = parallaxTilt,
                    savedAccountsCount = savedAccounts.size,
                    onTilesChange = { newTiles ->
                        tiles = newTiles
                        prefs.saveTiles(newTiles)
                    },
                    onOpenTile = { tile ->
                        when (tile) {
                            TileType.SCHEDULE -> currentScreen = Screen.SCHEDULE
                            TileType.COURSES -> {
                                currentScreen = Screen.COURSES
                                if (courses.isEmpty()) loadCourses()
                            }
                            TileType.GRADES -> {
                                currentScreen = Screen.GRADES_OVERVIEW
                                if (gradesOverview.isEmpty()) loadGradesOverview()
                            }
                            TileType.DEADLINES -> {
                                currentScreen = Screen.EVENTS
                                if (upcomingEvents.isEmpty()) loadEvents()
                            }
                            TileType.PORTFOLIO -> {
                                currentScreen = Screen.PORTFOLIO
                                if (portfolio == null) loadPortfolio()
                            }
                            TileType.ATTESTATION -> currentScreen = Screen.ATTESTATION
                        }
                    }
                )

                Screen.SCHEDULE -> ScheduleScreen(
                    diffChanges = scheduleDiff?.changes.orEmpty(),
                    onClearDiff = {
                        scheduleDiff = null
                        scope.launch(Dispatchers.IO) { ScheduleDiffStorage.clear(context) }
                    },
                    title = scheduleTitle,
                    schedule = schedule,
                    subgroupFilter = subgroupFilter,
                    onSubgroupFilterChange = { newValue ->
                        subgroupFilter = newValue
                        prefs.setSubgroupFilter(currentAccKey, newValue)
                    },
                    isLoading = isLoading,
                    errorText = errorText,
                    bgMode = bgMode,
                    onBack = { currentScreen = Screen.DASHBOARD },
                    onRefresh = { refreshSchedule() }
                )
                Screen.COURSES -> CoursesScreen(
                    courses = courses,
                    schedule = schedule,
                    recentCourseIds = recentCourseIds,
                    hiddenIds = hiddenCourses,
                    onToggleHide = { id ->
                        hiddenCourses = if (id in hiddenCourses) hiddenCourses - id else hiddenCourses + id
                        prefs.hiddenCourses = hiddenCourses
                    },
                    isLoading = isLoading,
                    errorText = errorText,
                    onBack = { currentScreen = Screen.DASHBOARD },
                    onRefresh = { loadCourses() },
                    onOpenCourse = { openCourse(it) }
                )

                Screen.COURSE_DETAIL -> CourseDetailScreen(
                    course = selectedCourse,
                    sections = courseSections,
                    isLoading = isLoading,
                    errorText = errorText,
                    onBack = { currentScreen = Screen.COURSES },
                    onRefresh = { selectedCourse?.let { openCourse(it) } },
                    onOpenActivity = { openActivity(it) }
                )

                Screen.ASSIGNMENT_DETAIL -> AssignmentDetailScreen(
                    detail = assignmentDetail,
                    isLoading = isLoading,
                    errorText = errorText,
                    onBack = { currentScreen = Screen.COURSE_DETAIL },
                    onOpenWebView = { url, title ->
                        webViewTitle = title
                        webViewUrl = url
                        webViewReturnScreen = Screen.ASSIGNMENT_DETAIL
                        currentScreen = Screen.WEBVIEW
                    }
                )

                Screen.WEBVIEW -> InAppWebViewScreen(
                    title = webViewTitle,
                    url = webViewUrl,
                    cookies = client.getCookiesForUrl(webViewUrl),
                    onBack = { currentScreen = webViewReturnScreen }
                )

                Screen.GRADES_OVERVIEW -> GradesOverviewScreen(
                    grades = gradesOverview,
                    hiddenIds = hiddenGrades,
                    onToggleHide = { id ->
                        hiddenGrades = if (id in hiddenGrades) hiddenGrades - id else hiddenGrades + id
                        prefs.hiddenGrades = hiddenGrades
                    },
                    isLoading = isLoading,
                    errorText = errorText,
                    onBack = { currentScreen = Screen.DASHBOARD },
                    onRefresh = { loadGradesOverview() },
                    onOpenCourseGrades = { openCourseGrades(it) }
                )

                Screen.COURSE_GRADES -> CourseGradesScreen(
                    courseTitle = selectedGradeCourse?.courseTitle ?: "Оценки",
                    items = courseGrades,
                    isLoading = isLoading,
                    errorText = errorText,
                    onBack = { currentScreen = Screen.GRADES_OVERVIEW },
                    onRefresh = { selectedGradeCourse?.let { openCourseGrades(it) } }
                )

                Screen.EVENTS -> EventsScreen(
                    events = upcomingEvents,
                    hiddenKeys = hiddenEvents,
                    onToggleHide = { key ->
                        hiddenEvents = if (key in hiddenEvents) hiddenEvents - key else hiddenEvents + key
                        prefs.hiddenEvents = hiddenEvents
                    },
                    isLoading = isLoading,
                    errorText = errorText,
                    onBack = { currentScreen = Screen.DASHBOARD },
                    onRefresh = { loadEvents() },
                    onOpenEvent = { ev ->
                        webViewTitle = ev.title
                        webViewUrl = ev.url
                        webViewReturnScreen = Screen.EVENTS
                        currentScreen = Screen.WEBVIEW
                    }
                )
            }

            if (startupStage == StartupStage.WELCOME) {
                WelcomeScreen(
                    displayName = resolveGreetingName(customName, fullName),
                    group = group,
                    onContinue = { startupStage = StartupStage.CONTENT }
                )
            }

            if (startupStage.isIntro) {
                // The fading intro must reveal an opaque surface, before either destination is composed.
                Box(Modifier.fillMaxSize().background(Color(0xFF07090F)))
                AppLaunchIntroOverlay(
                    selectedVariant = appIconVariant,
                    customIconVersion = customAppIconVersion,
                    onFinished = {
                        startupStage = when (startupStage) {
                            StartupStage.INTRO_TO_WELCOME -> StartupStage.WELCOME
                            StartupStage.INTRO_TO_LOGIN -> StartupStage.CONTENT
                            else -> startupStage
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun LoginScreen(
    login: String,
    onLoginChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    savedAccounts: List<SavedAccount>,
    onQuickSelectAccount: (SavedAccount) -> Unit,
    isLoading: Boolean,
    errorText: String?,
    onSubmit: () -> Unit
) {
    Scaffold(containerColor = Color.Transparent) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EngravedText(
                        text = "Вход в ТИУ",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = login,
                        onValueChange = onLoginChange,
                        label = { Text("Корпоративный email") },
                        placeholder = { Text("ivanov@std.tyuiu.ru") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = onPasswordChange,
                        label = { Text("Пароль") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (errorText != null) {
                        Text(errorText, color = MaterialTheme.colorScheme.error)
                    }

                    Button(
                        enabled = !isLoading && login.isNotBlank() && password.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onSubmit
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Войти")
                        }
                    }

                    if (savedAccounts.isNotEmpty()) {
                        HorizontalDivider(color = TechColors.Border)
                        Text(
                            text = "Быстрый вход в сохранённый профиль:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        savedAccounts.take(3).forEach { acc ->
                            OutlinedButton(
                                onClick = { onQuickSelectAccount(acc) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${acc.displayTitle} (${acc.group.ifBlank { acc.login }})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardScreen(
    activeAccountId: String,
    splashesEnabled: Boolean,
    avatarVersion: Long,
    fullName: String,
    customName: String,
    group: String,
    tiles: List<TileType>,
    schedule: List<DaySchedule>,
    bgMode: Int,
    parallaxTilt: Offset,
    savedAccountsCount: Int,
    onEditGroup: () -> Unit,
    onTilesChange: (List<TileType>) -> Unit,
    onOpenTile: (TileType) -> Unit,
    onOpenLayout: () -> Unit,
    onOpenAccountSwitcher: () -> Unit
) {
    val palette = LocalAppPalette.current
    var editMode by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    val missingTiles = TileType.entries.filter { it !in tiles }

    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(1000L)
        }
    }
    val timeText = remember(now) { now.format(DateTimeFormatter.ofPattern("HH:mm:ss")) }
    val (bellTitle, bellSub) = remember(now) { getBellStatus(now) }
    val lessonInfo = remember(schedule, now.hour, now.minute) {
        getDashboardLessonInfo(schedule, now)
    }
    val dashboardSplash = remember { EasterEggs.rollSplash() }

    val shortDisplayName = remember(fullName, customName) {
        customName.ifBlank { formatShortName(fullName) }
    }
    val avatarInitials = remember(shortDisplayName) {
        val parts = shortDisplayName.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "Т"
        }
    }

    val gridState = rememberLazyGridState()
    var draggedTile by remember { mutableStateOf<TileType?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val currentTiles by rememberUpdatedState(tiles)
    val solidCards = bgMode == 0

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenAccountSwitcher() }
                            .padding(end = 8.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        AccountAvatar(
                            accountId = activeAccountId,
                            initials = avatarInitials,
                            avatarVersion = avatarVersion,
                            size = 34.dp,
                            isActive = true
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = shortDisplayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Сменить аккаунт",
                                    tint = palette.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = if (savedAccountsCount > 1) {
                                    "${group.ifBlank { "Указать группу" }} • $savedAccountsCount акк."
                                } else {
                                    group.ifBlank { "Указать группу" }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable { onEditGroup() }
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenLayout) {
                        Icon(Icons.Default.Settings, contentDescription = "Настройки")
                    }
                    if (editMode && missingTiles.isNotEmpty()) {
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Добавить плитку")
                        }
                    }
                    IconButton(onClick = { editMode = !editMode }) {
                        Icon(
                            imageVector = if (editMode) Icons.Default.Check else Icons.Default.Edit,
                            contentDescription = "Настроить плитки"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp, horizontal = 16.dp)
                    .graphicsLayer {
                        translationX = -parallaxTilt.x * 6f
                        translationY = -parallaxTilt.y * 6f
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = timeText,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = bellTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = bellSub,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (splashesEnabled) {
                    Spacer(Modifier.height(6.dp))
                    NightSplashText(splash = dashboardSplash, rotationDeg = -7f)
                }
            }

            if (tiles.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Button(onClick = { showAddDialog = true }) {
                        Text("Добавить плитку")
                    }
                }
            } else {
                if (lessonInfo.status != null && lessonInfo.lessons.isNotEmpty()) {
                    val first = lessonInfo.lessons.first()
                    GlassCard(
                        shape = RoundedCornerShape(18.dp),
                        solidFallback = solidCards,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .graphicsLayer {
                                translationX = -parallaxTilt.x * 8f
                                translationY = -parallaxTilt.y * 8f
                            }
                            .clickable { onOpenTile(TileType.SCHEDULE) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = lessonInfo.status,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = lessonInfo.time.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            EngravedText(
                                text = first.subject,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildList {
                                first.type?.let { add(it) }
                                first.room?.let { add("ауд. $it") }
                                if (lessonInfo.lessons.size > 1) add("по подгруппам")
                            }.joinToString(" • ")
                            if (meta.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                        startOffset.x >= item.offset.x &&
                                                startOffset.x <= item.offset.x + item.size.width &&
                                                startOffset.y >= item.offset.y &&
                                                startOffset.y <= item.offset.y + item.size.height
                                    }
                                    draggedTile = hit?.index?.let { currentTiles.getOrNull(it) }
                                    dragOffset = Offset.Zero
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val activeTile = draggedTile ?: return@detectDragGesturesAfterLongPress
                                    val fromIdx = currentTiles.indexOf(activeTile)
                                    if (fromIdx == -1) return@detectDragGesturesAfterLongPress

                                    dragOffset += dragAmount

                                    val draggedItem = gridState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == fromIdx }
                                        ?: return@detectDragGesturesAfterLongPress

                                    val centerX = draggedItem.offset.x + draggedItem.size.width / 2f + dragOffset.x
                                    val centerY = draggedItem.offset.y + draggedItem.size.height / 2f + dragOffset.y

                                    val targetItem = gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                        val padX = item.size.width * 0.15f
                                        val padY = item.size.height * 0.15f
                                        item.index != fromIdx &&
                                                centerX >= item.offset.x + padX &&
                                                centerX <= item.offset.x + item.size.width - padX &&
                                                centerY >= item.offset.y + padY &&
                                                centerY <= item.offset.y + item.size.height - padY
                                    }

                                    if (targetItem != null && targetItem.index in currentTiles.indices) {
                                        val list = currentTiles.toMutableList()
                                        val moved = list.removeAt(fromIdx)
                                        list.add(targetItem.index, moved)
                                        onTilesChange(list)

                                        val dx = (draggedItem.offset.x - targetItem.offset.x).toFloat()
                                        val dy = (draggedItem.offset.y - targetItem.offset.y).toFloat()
                                        dragOffset += Offset(dx, dy)
                                    }
                                },
                                onDragEnd = {
                                    draggedTile = null
                                    dragOffset = Offset.Zero
                                },
                                onDragCancel = {
                                    draggedTile = null
                                    dragOffset = Offset.Zero
                                }
                            )
                        },
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(tiles, key = { _, item -> item.name }) { _, tile ->
                        val isDragging = draggedTile == tile
                        GlassCard(
                            shape = RoundedCornerShape(22.dp),
                            solidFallback = solidCards,
                            modifier = Modifier
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationX = dragOffset.x
                                        translationY = dragOffset.y
                                        scaleX = 1.04f
                                        scaleY = 1.04f
                                    } else {
                                        translationX = -parallaxTilt.x * 10f
                                        translationY = -parallaxTilt.y * 10f
                                    }
                                }
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clickable(enabled = !editMode && draggedTile == null) {
                                    onOpenTile(tile)
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.align(Alignment.TopStart),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    EngravedText(
                                        text = tile.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    EngravedText(
                                        text = tile.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (editMode) {
                                    IconButton(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(32.dp),
                                        onClick = {
                                            onTilesChange(tiles.filterNot { it == tile })
                                        }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Удалить")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Добавить плитку") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    missingTiles.forEach { tile ->
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onTilesChange(tiles + tile)
                                showAddDialog = false
                            }
                        ) {
                            Text(tile.title)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Закрыть")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoursesScreen(
    courses: List<CourseItem>,
    schedule: List<DaySchedule>,
    recentCourseIds: List<String>,
    hiddenIds: Set<String>,
    onToggleHide: (String) -> Unit,
    isLoading: Boolean,
    errorText: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenCourse: (CourseItem) -> Unit
) {
    var editMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(30_000L)
        }
    }

    val visibleCourses = remember(courses, hiddenIds) {
        courses.filter { it.id !in hiddenIds }
    }
    val hiddenCourses = remember(courses, hiddenIds) {
        courses.filter { it.id in hiddenIds }
    }

    val trimmedQuery = searchQuery.trim()
    val filteredCourses = remember(visibleCourses, trimmedQuery) {
        if (trimmedQuery.isEmpty()) visibleCourses
        else visibleCourses.filter {
            it.title.contains(trimmedQuery, ignoreCase = true) ||
                    it.id.contains(trimmedQuery, ignoreCase = true)
        }
    }

    val currentLessonCourses = remember(visibleCourses, schedule, now.hour, now.minute) {
        findCurrentLessonCourses(visibleCourses, schedule, now)
    }
    val currentIds = remember(currentLessonCourses) {
        currentLessonCourses.map { it.id }.toSet()
    }
    val recentCourses = remember(visibleCourses, recentCourseIds, currentIds) {
        recentCourseIds.mapNotNull { id ->
            visibleCourses.firstOrNull { it.id == id && it.id !in currentIds }
        }
    }
    val otherCourses = remember(visibleCourses, currentIds, recentCourses) {
        val pinnedIds = currentIds + recentCourses.map { it.id }
        visibleCourses.filter { it.id !in pinnedIds }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("Курсы Educon") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Назад") } },
                actions = {
                    IconButton(onClick = { editMode = !editMode }) {
                        Icon(
                            imageVector = if (editMode) Icons.Default.Check else Icons.Default.Edit,
                            contentDescription = "Скрыть курсы"
                        )
                    }
                    IconButton(enabled = !isLoading, onClick = onRefresh) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading && courses.isEmpty() -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                errorText != null && courses.isEmpty() -> Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                courses.isEmpty() -> Text("Курсы не найдены", modifier = Modifier.align(Alignment.Center))
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Поиск по курсам") },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Очистить")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (trimmedQuery.isNotEmpty()) {
                                if (filteredCourses.isEmpty()) {
                                    item(key = "search_empty") {
                                        Text(
                                            text = "По запросу «$trimmedQuery» ничего не найдено",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp)
                                        )
                                    }
                                } else {
                                    items(filteredCourses, key = { "search_${it.id}" }) { course ->
                                        CourseListCard(
                                            course = course,
                                            editMode = editMode,
                                            highlighted = course.id in currentIds,
                                            onOpen = { onOpenCourse(course) },
                                            onHide = { onToggleHide(course.id) }
                                        )
                                    }
                                }
                            } else {
                                if (currentLessonCourses.isNotEmpty()) {
                                    item(key = "header_current") {
                                        CourseSectionDivider(
                                            label = "Текущая пара",
                                            accent = true
                                        )
                                    }
                                    items(currentLessonCourses, key = { "current_${it.id}" }) { course ->
                                        CourseListCard(
                                            course = course,
                                            editMode = editMode,
                                            highlighted = true,
                                            onOpen = { onOpenCourse(course) },
                                            onHide = { onToggleHide(course.id) }
                                        )
                                    }
                                }

                                if (recentCourses.isNotEmpty()) {
                                    item(key = "header_recent") {
                                        CourseSectionDivider(label = "Недавно просмотрено")
                                    }
                                    items(recentCourses, key = { "recent_${it.id}" }) { course ->
                                        CourseListCard(
                                            course = course,
                                            editMode = editMode,
                                            highlighted = false,
                                            onOpen = { onOpenCourse(course) },
                                            onHide = { onToggleHide(course.id) }
                                        )
                                    }
                                }

                                if ((currentLessonCourses.isNotEmpty() || recentCourses.isNotEmpty()) && otherCourses.isNotEmpty()) {
                                    item(key = "header_all") {
                                        CourseSectionDivider(label = "Все курсы")
                                    }
                                }

                                items(otherCourses, key = { "all_${it.id}" }) { course ->
                                    CourseListCard(
                                        course = course,
                                        editMode = editMode,
                                        highlighted = false,
                                        onOpen = { onOpenCourse(course) },
                                        onHide = { onToggleHide(course.id) }
                                    )
                                }
                            }

                            if (editMode && hiddenCourses.isNotEmpty()) {
                                item(key = "header_hidden") {
                                    CourseSectionDivider(label = "Скрытые (${hiddenCourses.size})")
                                }
                                items(hiddenCourses, key = { "hidden_${it.id}" }) { course ->
                                    Card(
                                        border = techCardBorder(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = TechColors.Surface.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = course.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f).padding(end = 12.dp)
                                            )
                                            IconButton(onClick = { onToggleHide(course.id) }) {
                                                Icon(Icons.Default.Add, contentDescription = "Показать")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseSectionDivider(
    label: String,
    accent: Boolean = false
) {
    val lineColor = if (accent) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    } else {
        TechColors.Border
    }
    val textColor = if (accent) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = lineColor)
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (accent) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = lineColor)
    }
}

@Composable
private fun CourseListCard(
    course: CourseItem,
    editMode: Boolean,
    highlighted: Boolean,
    onOpen: () -> Unit,
    onHide: () -> Unit
) {
    Card(
        border = if (highlighted) {
            androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            )
        } else {
            techCardBorder()
        },
        colors = CardDefaults.cardColors(containerColor = TechColors.Surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !editMode) { onOpen() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = course.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "ID: ${course.id}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (editMode) {
                IconButton(onClick = onHide) {
                    Icon(Icons.Default.Delete, contentDescription = "Скрыть")
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseDetailScreen(
    course: CourseItem?,
    sections: List<CourseSection>,
    isLoading: Boolean,
    errorText: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenActivity: (CourseActivity) -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Text(
                        text = course?.title ?: "Курс",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = { TextButton(onClick = onBack) { Text("Назад") } },
                actions = {
                    IconButton(enabled = !isLoading, onClick = onRefresh) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading && sections.isEmpty() -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                errorText != null && sections.isEmpty() -> Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                sections.isEmpty() -> Text("В курсе пока пусто", modifier = Modifier.align(Alignment.Center))
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        sections.forEach { section ->
                            item {
                                Text(
                                    text = section.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                                )
                            }
                            items(section.activities) { act ->
                                Card(
                                    border = techCardBorder(),
                                    colors = CardDefaults.cardColors(containerColor = TechColors.Surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenActivity(act) }
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = act.type,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(text = act.title, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignmentDetailScreen(
    detail: AssignmentDetail?,
    isLoading: Boolean,
    errorText: String?,
    onBack: () -> Unit,
    onOpenWebView: (String, String) -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(detail?.title ?: "Задание", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Назад") } }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                errorText != null -> Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                detail != null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (detail.description.isNotBlank()) {
                            item {
                                Card(
                                    border = techCardBorder(),
                                    colors = CardDefaults.cardColors(containerColor = TechColors.Surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text("Описание", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(6.dp))
                                        Text(detail.description, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }

                        if (detail.statusRows.isNotEmpty()) {
                            item {
                                Card(
                                    border = techCardBorder(),
                                    colors = CardDefaults.cardColors(containerColor = TechColors.Surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("Статус", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        detail.statusRows.forEach { (k, v) ->
                                            Column {
                                                Text(k, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(v, style = MaterialTheme.typography.bodyMedium)
                                            }
                                            HorizontalDivider(color = TechColors.Border)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onOpenWebView(detail.url, detail.title) }
                            ) {
                                Text("Открыть / прикрепить файл")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InAppWebViewScreen(
    title: String,
    url: String,
    cookies: List<String>,
    onBack: () -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                onPause()
                clearHistory()
                removeAllViews()
                destroy()
            }
            webViewRef = null
        }
    }

    val handleBack = {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBack()
        }
    }

    BackHandler(onBack = handleBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { TextButton(onClick = handleBack) { Text("Назад") } },
                actions = { TextButton(onClick = onBack) { Text("Закрыть") } }
            )
        }
    ) { innerPadding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            factory = { ctx ->
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cookies.forEach { cm.setCookie(url, it) }
                cm.flush()

                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    loadUrl(url)
                    webViewRef = this
                }
            }
        )
    }
}

private fun getCurrentWeekParity(date: LocalDate = LocalDate.now()): String {
    val refDate = if (date.dayOfWeek == DayOfWeek.SUNDAY) date.plusDays(1) else date
    val acadYearStart = if (refDate.monthValue >= 9) {
        LocalDate.of(refDate.year, 9, 1)
    } else {
        LocalDate.of(refDate.year - 1, 9, 1)
    }
    val firstMonday = acadYearStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val currentMonday = refDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weeks = ChronoUnit.WEEKS.between(firstMonday, currentMonday)
    return if (weeks % 2L == 0L) "odd" else "even"
}

private fun parseSlotTimes(timeRange: String): Pair<LocalTime, LocalTime>? {
    val m = Regex("""(\d{2})\.(\d{2})\s*-\s*(\d{2})\.(\d{2})""").find(timeRange) ?: return null
    return runCatching {
        val start = LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt())
        val end = LocalTime.of(m.groupValues[3].toInt(), m.groupValues[4].toInt())
        start to end
    }.getOrNull()
}

private fun formatGapDuration(minutes: Long): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "$h ч $m мин"
        h > 0 -> "$h ч"
        else -> "$m мин"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleScreen(
    diffChanges: List<LessonChange>,
    title: String,
    schedule: List<DaySchedule>,
    isLoading: Boolean,
    errorText: String?,
    bgMode: Int,
    subgroupFilter: String,
    onSubgroupFilterChange: (String) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onClearDiff: () -> Unit
) {
    val currentParity = remember { getCurrentWeekParity() }
    val todayIndex = remember {
        val dow = LocalDate.now().dayOfWeek.value
        if (dow in 1..6) dow - 1 else 0
    }

    var weekFilter by remember { mutableStateOf(currentParity) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(title, maxLines = 1) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Назад") } },
                actions = {
                    IconButton(enabled = !isLoading, onClick = onRefresh) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                if (errorText != null) {
                    Text(
                        text = errorText,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = weekFilter == "all",
                        onClick = { weekFilter = "all" },
                        label = { Text("Обе нед.") }
                    )
                    FilterChip(
                        selected = weekFilter == "odd",
                        onClick = { weekFilter = "odd" },
                        label = { Text(if (currentParity == "odd") "Нечёт. •" else "Нечёт.") }
                    )
                    FilterChip(
                        selected = weekFilter == "even",
                        onClick = { weekFilter = "even" },
                        label = { Text(if (currentParity == "even") "Чёт. •" else "Чёт.") }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = subgroupFilter == "all",
                            onClick = { onSubgroupFilterChange("all") },
                            label = { Text("Вся группа") }
                        )
                        FilterChip(
                            selected = subgroupFilter == "1",
                            onClick = { onSubgroupFilterChange("1") },
                            label = { Text("1 подгр.") }
                        )
                        FilterChip(
                            selected = subgroupFilter == "2",
                            onClick = { onSubgroupFilterChange("2") },
                            label = { Text("2 подгр.") }
                        )
                    }
                }

                ScheduleDiffBanner(
                    changes = diffChanges,
                    onClear = onClearDiff,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )

                if (schedule.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (isLoading) "Загрузка..." else "Нажми обновить сверху")
                    }
                } else {
                    val pagerScope = rememberCoroutineScope()
                    val pagerState = rememberPagerState(
                        initialPage = todayIndex.coerceIn(0, schedule.lastIndex),
                        pageCount = { schedule.size }
                    )

                    // Animated day-of-week indicator ("тележка") with spring bounce, glow & trail
                    ScheduleDaySwitcher(
                        days = remember(schedule) { schedule.map { it.dayName.take(3) } },
                        pagerState = pagerState,
                        onSelectDay = { idx ->
                            pagerScope.launch { pagerState.animateScrollToPage(idx) }
                        }
                    )

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        val currentDay = schedule[page]
                        val dayItems =
                            remember(currentDay, diffChanges, weekFilter, subgroupFilter) {
                                ScheduleDiffEngine.buildDayItems(
                                    day = currentDay,
                                    changes = diffChanges,
                                    weekFilter = weekFilter,
                                    subgroupFilter = subgroupFilter
                                )
                            }

                        if (dayItems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Пар нет")
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                dayItems.forEachIndexed { idx, item ->
                                    if (idx > 0) {
                                        val prevTimes = parseSlotTimes(dayItems[idx - 1].time)
                                        val currTimes = parseSlotTimes(item.time)
                                        if (prevTimes != null && currTimes != null) {
                                            val gapMin =
                                                Duration.between(prevTimes.second, currTimes.first)
                                                    .toMinutes()
                                            if (gapMin > 35) {
                                                val fmt = DateTimeFormatter.ofPattern("HH:mm")
                                                val gapLabel =
                                                    "Окно ${prevTimes.second.format(fmt)}–${
                                                        currTimes.first.format(fmt)
                                                    } (${formatGapDuration(gapMin)})"
                                                item(key = "gap_${page}_${idx}") {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        HorizontalDivider(
                                                            modifier = Modifier.weight(1f),
                                                            color = TechColors.Border
                                                        )
                                                        Text(
                                                            text = gapLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 10.dp)
                                                        )
                                                        HorizontalDivider(
                                                            modifier = Modifier.weight(1f),
                                                            color = TechColors.Border
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    item(key = "lesson_${page}_${idx}_${item.time}_${item.diffType}") {
                                        DiffLessonCard(item = item, bgMode = bgMode)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
