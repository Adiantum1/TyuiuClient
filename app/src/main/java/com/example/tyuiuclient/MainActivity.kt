package com.example.tyuiuclient

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.webkit.ValueCallback
import android.net.Uri
import android.app.Activity
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.ImeAction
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
    SETTINGS, SESSIONS, TEACHERS, PRIVATE_FILES, DOCUMENTS, ACCENT_EDITOR,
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
    var showLayoutDialog by rememberSaveable { mutableStateOf(false) }
    var backupBusy by remember { mutableStateOf(false) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    var pendingBackup by remember { mutableStateOf<SettingsBackup?>(null) }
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

    // Keep Settings at the same scroll position when visiting its color-editor submenu.
    val settingsScrollState = rememberScrollState()

    // Background, Parallax & Dynamic Palette state
    var bgMode by remember { mutableIntStateOf(prefs.bgMode) }
    var themeMode by remember { mutableStateOf(prefs.themeMode) }
    val darkTheme = themeMode.isDark(isSystemInDarkTheme())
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
    var manualPalette by remember { mutableStateOf(prefs.accentPaletteConfig) }
    var extractedPrimary by remember { mutableStateOf(Color(prefs.extractedPrimaryColor)) }
    var extractedSecondary by remember { mutableStateOf(Color(prefs.extractedSecondaryColor)) }

    val activePalette = remember(
        useAutoPalette, bgMode, customBgUri,
        manualPalette,
        extractedPrimary, extractedSecondary
    ) {
        when {
            !useAutoPalette -> manualPalette.toPalette()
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
    val educonStore = remember(currentAccKey) { EduconLocalStore(context, currentAccKey) }
    val courseClient = remember(currentAccKey) { TyuiuClient() }
    val privateFilesClient = remember(currentAccKey) { TyuiuClient() }
    var educonTags by remember(currentAccKey) { mutableStateOf(educonStore.tags()) }
    fun changeTags(key: String, values: List<String>) {
        runCatching { educonStore.setTags(key, values) }.onSuccess {
            educonTags = educonStore.tags()
        }.onFailure { Toast.makeText(context, "Не удалось сохранить теги", Toast.LENGTH_SHORT).show() }
    }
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
    var selectedActivity by remember { mutableStateOf<CourseActivity?>(null) }
    var courseGradeItems by remember { mutableStateOf<List<GradeItem>>(emptyList()) }
    var assignmentSummaries by remember { mutableStateOf<Map<String, AssignmentSummary>>(emptyMap()) }
    var statusLoading by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }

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

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            backupBusy = true
            backupMessage = null
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val raw = SettingsBackupCodec.encode(prefs.captureSettingsBackup(currentAccKey, educonStore))
                        context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                            output.write(raw.toByteArray(Charsets.UTF_8))
                        } ?: error("Не удалось открыть файл")
                    }
                    backupMessage = "Резервная копия сохранена. Этот .json можно восстановить после переустановки."
                } catch (_: Exception) {
                    backupMessage = "Не удалось сохранить файл. Выберите другое расположение."
                } finally {
                    backupBusy = false
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            backupBusy = true
            backupMessage = null
            pendingBackup = null
            scope.launch {
                try {
                    // Parse and validate the entire file before asking to apply it.
                    pendingBackup = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { SettingsBackupCodec.read(it) }
                            ?: error("Не удалось открыть файл")
                    }
                } catch (_: Exception) {
                    backupMessage = "Не удалось прочитать резервную копию. Нужен корректный JSON ТИУ не более 2 МБ. Настройки не изменены."
                } finally {
                    backupBusy = false
                }
            }
        }
    }

    fun applyImportedSettings(backup: SettingsBackup) {
        val accountId = currentAccKey
        backupBusy = true
        backupMessage = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val account = backup.account?.takeIf { it.matches(accountId) && prefs.activeAccountId == accountId }
                    val oldTags = if (account?.tags != null) educonStore.tags() else null
                    val oldSort = if (account?.sort != null) educonStore.allSorts() else null
                    if (account != null) educonStore.applyPortableMetadata(account.tags, account.sort)
                    try {
                        prefs.applySettingsBackup(backup, if (prefs.activeAccountId == accountId) accountId else "")
                    } catch (e: Exception) {
                        if (account != null) runCatching { educonStore.applyPortableMetadata(oldTags, oldSort) }
                        throw e
                    }
                }
                tiles = prefs.getTiles()
                hiddenCourses = prefs.hiddenCourses
                hiddenGrades = prefs.hiddenGrades
                hiddenEvents = prefs.hiddenEvents
                subgroupFilter = prefs.getSubgroupFilter(currentAccKey)
                educonTags = educonStore.tags()
                bgMode = prefs.bgMode
                themeMode = prefs.themeMode
                particlesOverlayOnCustomBg = prefs.particlesOverlayOnCustomBg
                parallaxEnabled = prefs.parallaxEnabled
                splashesEnabled = prefs.splashesEnabled
                useAutoPalette = prefs.useAutoPalette
                manualPalette = prefs.accentPaletteConfig
                pendingBackup = null
                backupMessage = if (backup.account != null && !backup.account.matches(accountId))
                    "Интерфейс восстановлен. Данные другого аккаунта не перенесены."
                else "Настройки восстановлены из файла."
            } catch (_: Exception) {
                backupMessage = "Не удалось записать настройки."
            } finally {
                backupBusy = false
            }
        }
    }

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
        recentCourseIds = prefs.getRecentCourseIds()
        hiddenCourses = prefs.hiddenCourses
        hiddenGrades = prefs.hiddenGrades
        hiddenEvents = prefs.hiddenEvents
        selectedCourse = null
        selectedActivity = null
        courseSections = emptyList()
        courseGradeItems = emptyList()
        assignmentSummaries = emptyMap()
        assignmentDetail = null
        statusLoading = false
        statusError = null
        isLoading = false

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

        currentScreen = Screen.DASHBOARD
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
        hiddenCourses = emptySet()
        hiddenGrades = emptySet()
        hiddenEvents = emptySet()
        recentCourseIds = emptyList()
        schedule = emptyList()
        scheduleDiff = null
        courses = emptyList()
        gradesOverview = emptyList()
        courseGrades = emptyList()
        upcomingEvents = emptyList()
        portfolio = null
        selectedCourse = null
        selectedActivity = null
        selectedGradeCourse = null
        courseSections = emptyList()
        courseGradeItems = emptyList()
        assignmentSummaries = emptyMap()
        assignmentDetail = null
        statusLoading = false
        statusError = null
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

    LaunchedEffect(currentAccKey) {
        if (currentAccKey.isNotBlank() && prefs.isLoggedIn) {
            val cached = withContext(Dispatchers.IO) {
                Triple(educonStore.courses(), educonStore.gradeOverview(), educonStore.events())
            }
            if (courses.isEmpty()) courses = cached.first
            if (gradesOverview.isEmpty()) gradesOverview = cached.second
            if (upcomingEvents.isEmpty()) upcomingEvents = cached.third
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
                hiddenCourses = prefs.hiddenCourses
                hiddenGrades = prefs.hiddenGrades
                hiddenEvents = prefs.hiddenEvents
                recentCourseIds = prefs.getRecentCourseIds()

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
                val requestedLogin = login.trim()
                val requestedPassword = password
                val loaded = withContext(Dispatchers.IO) {
                    courseClient.fetchCourses(requestedLogin, requestedPassword).also { runCatching { educonStore.saveCourses(it) } }
                }
                if (login.trim() == requestedLogin) {
                    courses = loaded
                    snapshotCurrentAccount()
                }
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
                val requestedLogin = login.trim()
                val requestedPassword = password
                val loaded = withContext(Dispatchers.IO) {
                    courseClient.fetchGradesOverview(requestedLogin, requestedPassword).also { runCatching { educonStore.saveGradeOverview(it) } }
                }
                if (login.trim() == requestedLogin) {
                    gradesOverview = loaded
                    snapshotCurrentAccount()
                }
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
                val requestedLogin = login.trim()
                val requestedPassword = password
                val loaded = withContext(Dispatchers.IO) {
                    courseClient.fetchUpcomingEvents(requestedLogin, requestedPassword).also { runCatching { educonStore.saveEvents(it) } }
                }
                if (login.trim() == requestedLogin) {
                    upcomingEvents = loaded
                    snapshotCurrentAccount()
                }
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
        val account = currentAccKey
        val reqLogin = login.trim()
        val reqPassword = password
        val sameCourse = selectedCourse?.id == course.id
        selectedCourse = course
        if (!sameCourse) {
            courseSections = educonStore.sections(course.id)
            courseGradeItems = emptyList()
            assignmentSummaries = emptyMap()
        }
        currentScreen = Screen.COURSE_DETAIL
        isLoading = true
        statusLoading = false
        statusError = null
        errorText = null
        scope.launch {
            try {
                val sections = withContext(Dispatchers.IO) {
                    courseClient.fetchCourseContent(reqLogin, reqPassword, course.url)
                        .also { runCatching { educonStore.saveSections(course.id, it) } }
                }
                if (activeAccountId != account || selectedCourse?.id != course.id) return@launch
                courseSections = sections
            } catch (e: Exception) {
                if (activeAccountId == account && selectedCourse?.id == course.id)
                    errorText = e.message ?: "Не удалось загрузить курс"
            } finally {
                if (activeAccountId == account && selectedCourse?.id == course.id) isLoading = false
            }
            if (activeAccountId == account && selectedCourse?.id == course.id) {
                statusLoading = true
                try {
                    val grades = withContext(Dispatchers.IO) {
                        courseClient.fetchCourseGrades(reqLogin, reqPassword, "https://educon2.tyuiu.ru/grade/report/user/index.php?id=${course.id}")
                    }
                    if (activeAccountId == account && selectedCourse?.id == course.id) courseGradeItems = grades
                } catch (e: Exception) {
                    if (activeAccountId == account && selectedCourse?.id == course.id) statusError = "Баллы недоступны"
                } finally {
                    if (activeAccountId == account && selectedCourse?.id == course.id) statusLoading = false
                }
            }
        }
    }

    fun checkCourseAssignments() {
        val course = selectedCourse ?: return
        val account = currentAccKey
        val reqLogin = login.trim()
        val reqPassword = password
        val assignments = courseSections.flatMap { it.activities }.filter { it.url.contains("/mod/assign/") }.distinctBy { it.url }
        statusLoading = true
        statusError = null
        scope.launch {
            var failures = 0
            try {
                val grades = runCatching {
                    withContext(Dispatchers.IO) {
                        courseClient.fetchCourseGrades(reqLogin, reqPassword, "https://educon2.tyuiu.ru/grade/report/user/index.php?id=${course.id}")
                    }
                }.getOrNull()
                if (activeAccountId != account || selectedCourse?.id != course.id) return@launch
                if (grades != null) courseGradeItems = grades
                for (act in assignments) {
                    if (activeAccountId != account || selectedCourse?.id != course.id || currentScreen != Screen.COURSE_DETAIL) return@launch
                    val detail = runCatching {
                        withContext(Dispatchers.IO) { courseClient.fetchAssignmentDetail(reqLogin, reqPassword, act.url) }
                    }.getOrNull()
                    if (activeAccountId != account || selectedCourse?.id != course.id) return@launch
                    if (detail != null) assignmentSummaries = assignmentSummaries + (act.url to detail.summary)
                    else failures++
                }
                if (grades == null || failures > 0) statusError = "Часть данных недоступна. Повторите позже."
            } finally {
                if (activeAccountId == account && selectedCourse?.id == course.id) statusLoading = false
            }
        }
    }

    fun openResource(url: String, title: String, expectedFileName: String? = null) {
        val account = currentAccKey
        val reqLogin = login.trim()
        val reqPassword = password
        isLoading = true
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    SavedDocumentStore.find(context, account, url)
                        ?: courseClient.downloadResourceFile(reqLogin, reqPassword, url).let { (name, bytes) ->
                            SavedDocumentStore.save(context, account, url, title, expectedFileName?.takeIf(String::isNotBlank) ?: name, bytes)
                        }
                }
                if (activeAccountId == account) openSavedDocument(context, file)
            } catch (e: Exception) {
                if (activeAccountId == account) Toast.makeText(context, e.message ?: "Не удалось открыть файл", Toast.LENGTH_LONG).show()
            } finally {
                if (activeAccountId == account) isLoading = false
            }
        }
    }

    fun openActivity(act: CourseActivity) {
        when {
            act.url.contains("/mod/assign/") -> {
                val account = currentAccKey
                val reqLogin = login.trim()
                val reqPassword = password
                selectedActivity = act
                assignmentDetail = null
                currentScreen = Screen.ASSIGNMENT_DETAIL
                isLoading = true
                errorText = null
                scope.launch {
                    try {
                        val detail = withContext(Dispatchers.IO) { courseClient.fetchAssignmentDetail(reqLogin, reqPassword, act.url) }
                        if (activeAccountId == account && selectedActivity?.url == act.url) {
                            assignmentSummaries = assignmentSummaries + (act.url to detail.summary)
                            assignmentDetail = detail.copy(summary = AssignmentInfoParser.merge(
                                AssignmentInfoParser.forActivity(act, courseGradeItems), detail.summary
                            ))
                        }
                    } catch (e: Exception) {
                        if (activeAccountId == account && selectedActivity?.url == act.url)
                            errorText = e.message ?: "Не удалось загрузить задание"
                    } finally {
                        if (activeAccountId == account && selectedActivity?.url == act.url) isLoading = false
                    }
                }
            }
            act.url.contains("/mod/resource/") -> openResource(act.url, act.title)
            else -> {
                webViewTitle = act.title
                webViewUrl = act.url
                webViewReturnScreen = Screen.COURSE_DETAIL
                currentScreen = Screen.WEBVIEW
            }
        }
    }

    fun closeWebView() {
        if (webViewReturnScreen == Screen.ASSIGNMENT_DETAIL) selectedActivity?.let { openActivity(it) }
        else currentScreen = webViewReturnScreen
    }

    BackHandler(enabled = currentScreen != Screen.LOGIN && currentScreen != Screen.DASHBOARD) {
        currentScreen = when (currentScreen) {
            Screen.COURSE_DETAIL -> Screen.COURSES
            Screen.ACCENT_EDITOR -> Screen.SETTINGS
            Screen.ASSIGNMENT_DETAIL -> Screen.COURSE_DETAIL
            Screen.COURSE_GRADES -> Screen.GRADES_OVERVIEW
            Screen.WEBVIEW -> webViewReturnScreen
            else -> Screen.DASHBOARD
        }
    }

    // Only the dashboard's visible glass tiles need a recorded backdrop. Other screens
    // continue drawing the existing background directly, including native video surfaces.
    val dashboardBackdrop = if (
        currentScreen == Screen.DASHBOARD && startupStage == StartupStage.CONTENT &&
        tiles.isNotEmpty() && dashboardBackdropSupported(bgMode, customBgType)
    ) rememberDashboardBackdrop() else null
    val secondaryBackdrop = if (
        startupStage == StartupStage.CONTENT &&
        currentScreen !in setOf(Screen.DASHBOARD, Screen.LOGIN, Screen.WEBVIEW) &&
        dashboardBackdropSupported(bgMode, customBgType)
    ) rememberSecondaryBackdrop() else null

    val dotJellyInput = if (bgMode == 1) remember { DotJellyInput() } else null
    val treeController = remember(context.applicationContext) { TreeSimulationController(context) }

    val view = LocalView.current
    // The existing intro and welcome overlays stay dark, so use light icons there.
    val lightSystemBars = !darkTheme && startupStage == StartupStage.CONTENT
    LaunchedEffect(view, lightSystemBars) {
        val activity = context as? Activity ?: return@LaunchedEffect
        WindowCompat.getInsetsController(activity.window, view).apply {
            isAppearanceLightStatusBars = lightSystemBars
            isAppearanceLightNavigationBars = lightSystemBars
        }
    }
    TechTheme(palette = activePalette, darkTheme = darkTheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = rootEntrance.value
                    alpha = p
                    scaleX = 0.97f + 0.03f * p
                    scaleY = 0.97f + 0.03f * p
                }
                .then(if (dotJellyInput != null) Modifier.observeDotJellyTouches(dotJellyInput) else Modifier)
        ) {
            AppBackgroundHost(
                bgMode = bgMode,
                customBgUri = customBgUri,
                customBgType = customBgType,
                particlesOverlayOnCustomBg = particlesOverlayOnCustomBg,
                parallaxTilt = parallaxTilt,
                dotJellyInput = dotJellyInput,
                treeController = treeController,
                modifier = dashboardBackdrop?.capture() ?: secondaryBackdrop?.capture() ?: Modifier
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
                val preview = pendingBackup
                AlertDialog(
                    onDismissRequest = {
                        if (!backupBusy) {
                            showLayoutDialog = false
                            pendingBackup = null
                        }
                    },
                    title = { Text("Резервная копия интерфейса") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (preview == null) {
                                Text(
                                    "Сохраните настройки в файл .json. После переустановки выберите этот файл, чтобы восстановить интерфейс.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "В копию входят плитки, встроенный фон, цвета и анимации, а также теги, сортировка и скрытые элементы текущего аккаунта. Пароли, учебные данные, аватар и сами документы не копируются.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(enabled = !backupBusy, onClick = {
                                    backupMessage = null
                                    exportBackupLauncher.launch("TyuiuClient-settings-${LocalDate.now()}.json")
                                }, modifier = Modifier.fillMaxWidth()) { Text("Сохранить в .json") }
                                OutlinedButton(enabled = !backupBusy, onClick = {
                                    backupMessage = null
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                                }, modifier = Modifier.fillMaxWidth()) { Text("Восстановить из .json") }
                            } else {
                                Text("Проверка файла пройдена. Плиток в копии: ${preview.tiles.size}.",
                                    style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    when {
                                        preview.legacy -> "Старый формат: будут перенесены плитки и скрытые элементы текущего аккаунта."
                                        preview.account != null && !preview.account.matches(currentAccKey) ->
                                            "Копия создана в другом аккаунте. Будут восстановлены только общие настройки интерфейса."
                                        preview.account != null -> "Настройки интерфейса и персональные метки этого аккаунта будут заменены данными из файла."
                                        else -> "Будут заменены только общие настройки интерфейса."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    enabled = !backupBusy, modifier = Modifier.fillMaxWidth(),
                                    onClick = { applyImportedSettings(preview) }
                                ) { Text("Применить настройки") }
                                OutlinedButton(
                                    enabled = !backupBusy, modifier = Modifier.fillMaxWidth(),
                                    onClick = { pendingBackup = null; backupMessage = null }
                                ) { Text("Отмена") }
                            }
                            if (backupBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            backupMessage?.let { message -> Text(message, style = MaterialTheme.typography.bodySmall) }
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = !backupBusy, onClick = {
                            pendingBackup = null
                            showLayoutDialog = false
                        }) { Text("Закрыть") }
                    }
                )
            }
            CompositionLocalProvider(LocalSecondaryBackdrop provides secondaryBackdrop) {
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
                    manualPalette = manualPalette,
                    settingsScrollState = settingsScrollState,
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
                        if (bgMode == 3 && mode != 3) treeController.saveNow()
                        bgMode = mode
                        prefs.bgMode = mode
                    },
                    themeMode = themeMode,
                    onThemeModeChange = { mode -> themeMode = mode; prefs.themeMode = mode },
                    onExportTreeGenome = { treeController.export() },
                    onResetTreeSimulation = { treeController.reset() },
                    onPickCustomBgUri = { uri ->
                        scope.launch {
                            val persisted = persistCustomBackgroundMedia(context, uri)
                            if (persisted != null) {
                                customBgUri = persisted.first
                                customBgType = persisted.second
                                if (bgMode == 3) treeController.saveNow()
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
                    onOpenAccentEditor = { currentScreen = Screen.ACCENT_EDITOR },
                    onOpenAccounts = { showAccountSwitcher = true },
                    onOpenLayout = {
                        pendingBackup = null
                        backupMessage = null
                        showLayoutDialog = true
                    },
                    onLogout = { performLogout() }
                )

                Screen.ACCENT_EDITOR -> AccentPaletteScreen(
                    config = manualPalette,
                    useAutoPalette = useAutoPalette,
                    onToggleAuto = { enabled ->
                        useAutoPalette = enabled
                        prefs.useAutoPalette = enabled
                    },
                    onChange = { config ->
                        manualPalette = config
                        prefs.accentPaletteConfig = config
                        if (useAutoPalette) {
                            useAutoPalette = false
                            prefs.useAutoPalette = false
                        }
                    },
                    onBack = { currentScreen = Screen.SETTINGS }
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
                    backdrop = dashboardBackdrop,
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
                            TileType.SESSIONS -> currentScreen = Screen.SESSIONS
                            TileType.TEACHERS -> currentScreen = Screen.TEACHERS
                            TileType.PRIVATE_FILES -> currentScreen = Screen.PRIVATE_FILES
                            TileType.DOCUMENTS -> currentScreen = Screen.DOCUMENTS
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
                Screen.SESSIONS -> SessionScheduleScreen(
                    client = courseClient, login = login, password = password,
                    onBack = { currentScreen = Screen.DASHBOARD },
                    onOpenResource = { url -> openResource(url, "Расписание сессии") }
                )
                Screen.TEACHERS -> TeacherSearchScreen(
                    client = courseClient, login = login, password = password,
                    onBack = { currentScreen = Screen.DASHBOARD }
                )
                Screen.PRIVATE_FILES -> PrivateFilesScreen(
                    client = privateFilesClient, login = login, password = password,
                    accountId = currentAccKey, bgMode = bgMode,
                    onBack = { currentScreen = Screen.DASHBOARD },
                    onManage = {
                        webViewTitle = "Личные файлы Educon"
                        webViewUrl = PRIVATE_FILES_URL
                        webViewReturnScreen = Screen.PRIVATE_FILES
                        currentScreen = Screen.WEBVIEW
                    }
                )
                Screen.DOCUMENTS -> SavedDocumentsScreen(
                    accountId = currentAccKey, bgMode = bgMode, onBack = { currentScreen = Screen.DASHBOARD }
                )
                Screen.COURSES -> CoursesScreen(
                    courses = courses,
                    tags = educonTags,
                    onChangeTags = ::changeTags,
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

                Screen.COURSE_DETAIL -> key(currentAccKey, selectedCourse?.id) {
                    CourseDetailScreen(
                        course = selectedCourse,
                        sections = courseSections,
                        store = educonStore,
                        tags = educonTags,
                        onChangeTags = ::changeTags,
                        grades = courseGradeItems,
                        summaries = assignmentSummaries,
                        statusLoading = statusLoading,
                        statusError = statusError,
                        onCheckStatuses = ::checkCourseAssignments,
                        isLoading = isLoading,
                        errorText = errorText,
                        onBack = { currentScreen = Screen.COURSES },
                        onRefresh = { selectedCourse?.let { openCourse(it) } },
                        onOpenActivity = { openActivity(it) }
                    )
                }

                Screen.ASSIGNMENT_DETAIL -> AssignmentDetailScreen(
                    detail = assignmentDetail?.let { detail ->
                        detail.copy(summary = AssignmentInfoParser.merge(
                            selectedActivity?.let { AssignmentInfoParser.forActivity(it, courseGradeItems) }, detail.summary))
                    },
                    isLoading = isLoading,
                    errorText = errorText,
                    onBack = { currentScreen = Screen.COURSE_DETAIL },
                    onRetry = { selectedActivity?.let { openActivity(it) } },
                    submissionAccountId = currentAccKey,
                    onDownloadSubmission = { link ->
                        val account = currentAccKey
                        val reqLogin = login.trim()
                        val reqPassword = password
                        val sourceKey = submissionFileKey(link)
                        withContext(Dispatchers.IO) {
                            SavedDocumentStore.find(context, account, sourceKey)
                                ?: courseClient.downloadResourceFile(reqLogin, reqPassword, link.url).let { (name, bytes) ->
                                    SavedDocumentStore.save(context, account, sourceKey,
                                        link.fileName ?: link.label, link.fileName ?: name, bytes)
                                }
                        }
                    },
                    onOpenWebView = { url, title ->
                        webViewTitle = title
                        webViewUrl = url
                        webViewReturnScreen = Screen.ASSIGNMENT_DETAIL
                        currentScreen = Screen.WEBVIEW
                    },
                    onOpenDescriptionLink = { link ->
                        when (link.kind) {
                            AssignmentLinkKind.FILE -> openResource(link.url, link.label, link.fileName)
                            AssignmentLinkKind.EDUCON_PAGE -> {
                                webViewTitle = link.label
                                webViewUrl = link.url
                                webViewReturnScreen = Screen.ASSIGNMENT_DETAIL
                                currentScreen = Screen.WEBVIEW
                            }
                            AssignmentLinkKind.WEB -> {
                                // External links use the system browser, not the logged-in
                                // Educon HTTP client or its authenticated WebView.
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.url))) }
                                    .onFailure { Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show() }
                            }
                        }
                    }
                )

                Screen.WEBVIEW -> InAppWebViewScreen(
                    title = webViewTitle,
                    url = webViewUrl,
                    cookies = when (webViewReturnScreen) {
                        Screen.PRIVATE_FILES -> privateFilesClient.getCookiesForUrl(webViewUrl)
                        Screen.COURSE_DETAIL, Screen.ASSIGNMENT_DETAIL, Screen.EVENTS -> courseClient.getCookiesForUrl(webViewUrl)
                        else -> client.getCookiesForUrl(webViewUrl)
                    },
                    onBack = ::closeWebView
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
            }

            // System icons sit over narrow local strips, not the wallpaper/capture itself.
            if (lightSystemBars) {
                val bar = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(bar))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars).background(bar))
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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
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
internal fun DashboardScreen(
    activeAccountId: String,
    splashesEnabled: Boolean,
    avatarVersion: Long,
    fullName: String,
    customName: String,
    group: String,
    tiles: List<TileType>,
    schedule: List<DaySchedule>,
    bgMode: Int,
    backdrop: DashboardBackdrop?,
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
    val lightDashboard = MaterialTheme.colorScheme.surface.luminance() > 0.45f

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            DashboardHeaderBar(
                light = lightDashboard, backdrop = backdrop, solidFallback = solidCards,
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
                                    style = dashboardGlyphStyle(MaterialTheme.typography.titleMedium, lightDashboard),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Сменить аккаунт",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = if (savedAccountsCount > 1) {
                                    "${group.ifBlank { "Указать группу" }} • $savedAccountsCount акк."
                                } else {
                                    group.ifBlank { "Указать группу" }
                                },
                                style = dashboardGlyphStyle(MaterialTheme.typography.labelMedium, lightDashboard),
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
            DashboardClockPanel(lightDashboard, backdrop, solidCards,
                motion = Offset(-parallaxTilt.x * 6f, -parallaxTilt.y * 6f)) {
                DashboardOutlinedClock(
                    time = timeText,
                    color = if (lightDashboard) lightClockAccent(palette.primary) else MaterialTheme.colorScheme.primary,
                    light = lightDashboard
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = bellTitle,
                    style = dashboardGlyphStyle(MaterialTheme.typography.titleMedium, lightDashboard),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = bellSub,
                    style = dashboardGlyphStyle(MaterialTheme.typography.bodyMedium, lightDashboard),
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
                    DashboardLessonPanel(lightDashboard, backdrop, solidCards,
                        motion = Offset(-parallaxTilt.x * 8f, -parallaxTilt.y * 8f),
                        onOpen = { onOpenTile(TileType.SCHEDULE) }) {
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
                    Spacer(Modifier.height(if (lightDashboard) DashboardChromeGap else 8.dp))
                }

                ScrollErosionGridViewport(gridState) { viewportModifier ->
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(viewportModifier)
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
                    contentPadding = if (lightDashboard) PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        else PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(tiles, key = { _, item -> item.name }) { _, tile ->
                        val isDragging = draggedTile == tile
                        val tileMotion = if (isDragging) dragOffset else Offset(-parallaxTilt.x * 10f, -parallaxTilt.y * 10f)
                        val tileScale = if (isDragging) 1.04f else 1f
                        FrostedDashboardTile(
                            tile = tile,
                            backdrop = backdrop,
                            solidFallback = solidCards,
                            editMode = editMode,
                            openEnabled = draggedTile == null,
                            motion = tileMotion,
                            motionScale = tileScale,
                            onOpen = { onOpenTile(tile) },
                            onDelete = { onTilesChange(tiles.filterNot { it == tile }) },
                            modifier = Modifier
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    translationX = tileMotion.x
                                    translationY = tileMotion.y
                                    scaleX = tileScale
                                    scaleY = tileScale
                                }
                                .dashboardTileSize()
                                .testTag("dashboard-tile-${tile.name}")
                        )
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
internal fun CoursesScreen(
    courses: List<CourseItem>,
    tags: Map<String, List<String>>,
    onChangeTags: (String, List<String>) -> Unit,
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
    var tagMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var editingTags by remember { mutableStateOf<CourseItem?>(null) }
    BackHandler(enabled = tagMode && editingTags == null) { tagMode = false }
    editingTags?.let { item ->
        EduconTagsDialog(item.title, tags[courseTagKey(item)].orEmpty(),
            onDismiss = { editingTags = null },
            onSave = { values -> onChangeTags(courseTagKey(item), values); editingTags = null })
    }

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
    val filteredCourses = remember(visibleCourses, trimmedQuery, tags) {
        if (trimmedQuery.isEmpty()) visibleCourses
        else visibleCourses.filter {
            it.title.contains(trimmedQuery, ignoreCase = true) ||
                it.id.contains(trimmedQuery, ignoreCase = true) ||
                tags[courseTagKey(it)].orEmpty().any { tag -> tag.contains(trimmedQuery, ignoreCase = true) }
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
            SecondaryFloatingTopBar(
                title = "Курсы Educon",
                contentInset = SecondaryCompactInset,
                onBack = { if (tagMode) tagMode = false else onBack() },
                actions = {
                    IconButton(onClick = { tagMode = false; editMode = !editMode }) {
                        Icon(
                            imageVector = if (editMode) Icons.Default.Check else Icons.Default.Edit,
                            contentDescription = "Скрыть курсы"
                        )
                    }
                    EduconTagModeButton(active = tagMode, onToggle = { enabled ->
                        editMode = false
                        tagMode = enabled
                    })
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
                isLoading && courses.isEmpty() -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                errorText != null && courses.isEmpty() -> Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.Center).lightForegroundPlate().padding(24.dp)
                )
                courses.isEmpty() -> Text("Курсы не найдены", modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (tagMode) EduconTagModeBanner(
                            hint = "Нажмите на курс, чтобы изменить его теги.",
                            onDone = { tagMode = false }
                        )
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Поиск курсов или тегов") },
                            colors = SecondaryFieldColors(),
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
                                .padding(start = SecondaryCompactInset, end = SecondaryCompactInset, bottom = 6.dp)
                        )

                        EdgeFadedLazyColumn(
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
                                            modifier = Modifier.lightForegroundPlate().padding(vertical = 24.dp, horizontal = 8.dp)
                                        )
                                    }
                                } else {
                                    items(filteredCourses, key = { "search_${it.id}" }) { course ->
                                        CourseListCard(
                                            course = course,
                                            editMode = editMode,
                                            tagMode = tagMode,
                                            highlighted = course.id in currentIds,
                                            onOpen = { onOpenCourse(course) },
                                            onHide = { onToggleHide(course.id) },
                                            tags = tags[courseTagKey(course)].orEmpty(),
                                            onEditTags = { editingTags = course }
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
                                            tagMode = tagMode,
                                            highlighted = true,
                                            onOpen = { onOpenCourse(course) },
                                            onHide = { onToggleHide(course.id) },
                                            tags = tags[courseTagKey(course)].orEmpty(),
                                            onEditTags = { editingTags = course }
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
                                            tagMode = tagMode,
                                            highlighted = false,
                                            onOpen = { onOpenCourse(course) },
                                            onHide = { onToggleHide(course.id) },
                                            tags = tags[courseTagKey(course)].orEmpty(),
                                            onEditTags = { editingTags = course }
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
                                        tagMode = tagMode,
                                        highlighted = false,
                                        onOpen = { onOpenCourse(course) },
                                        onHide = { onToggleHide(course.id) },
                                            tags = tags[courseTagKey(course)].orEmpty(),
                                            onEditTags = { editingTags = course }
                                    )
                                }
                            }

                            if (editMode && hiddenCourses.isNotEmpty()) {
                                item(key = "header_hidden") {
                                    CourseSectionDivider(label = "Скрытые (${hiddenCourses.size})")
                                }
                                items(hiddenCourses, key = { "hidden_${it.id}" }) { course ->
                                    SecondaryGlassCard(
                                        frosted = false,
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
private fun CourseSectionDivider(label: String, accent: Boolean = false) {
    SecondarySectionHeading(
        title = label,
        accent = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.40f)
    )
}

@Composable
private fun CourseListCard(
    course: CourseItem,
    editMode: Boolean,
    tagMode: Boolean,
    highlighted: Boolean,
    onOpen: () -> Unit,
    onHide: () -> Unit,
    tags: List<String>,
    onEditTags: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val emphasis = if (highlighted || tagMode) scheme.primary else null
    SecondaryGlassCard(
        accent = emphasis,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !editMode, onClickLabel = if (tagMode) "Изменить теги" else "Открыть курс") {
                if (tagMode) onEditTags() else onOpen()
            }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = (emphasis ?: scheme.onSurface).copy(alpha = 0.11f)
            ) {
                Icon(Icons.Outlined.MenuBook, contentDescription = null,
                    tint = emphasis ?: scheme.onSurface.copy(alpha = 0.78f),
                    modifier = Modifier.padding(9.dp).size(21.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = course.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface
                )
                // Internal IDs remain searchable and visible in the management mode,
                // but no longer compete with every course title in the normal list.
                if (editMode) Text("ID: ${course.id}", style = MaterialTheme.typography.labelSmall,
                    color = glassSecondaryInk(0.66f))
                EduconTagText(tags)
            }
            when {
                editMode -> IconButton(onClick = onHide) { Icon(Icons.Default.Delete, contentDescription = "Скрыть") }
                tagMode -> Icon(Icons.Outlined.LocalOffer, contentDescription = null, tint = scheme.primary)
                else -> Icon(Icons.Default.KeyboardArrowRight, contentDescription = null,
                    tint = scheme.onSurface.copy(alpha = 0.52f), modifier = Modifier.size(20.dp))
            }
        }
    }
}
@Composable
private fun EduconTagModeButton(active: Boolean, onToggle: (Boolean) -> Unit) {
    IconToggleButton(checked = active, onCheckedChange = onToggle) {
        Icon(
            imageVector = if (active) Icons.Default.LocalOffer else Icons.Outlined.LocalOffer,
            contentDescription = if (active) "Выйти из режима тегов" else "Редактировать теги",
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EduconTagModeBanner(hint: String, onDone: () -> Unit) {
    SecondaryGlassPanel(
        modifier = Modifier.fillMaxWidth().padding(start = SecondaryCompactInset, end = SecondaryCompactInset, bottom = 4.dp),
        shape = RoundedCornerShape(14.dp),
        accent = MaterialTheme.colorScheme.primary,
        frosted = false
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text("Режим тегов", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary)
                Text(hint, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onDone) { Text("Готово") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EduconTagsDialog(title: String, initial: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    var selected by remember(title, initial) { mutableStateOf(initial.toList()) }
    var draft by remember(title, initial) { mutableStateOf("") }
    var error by remember(title, initial) { mutableStateOf<String?>(null) }

    fun addDraft(): Boolean {
        val result = addEduconTagDraft(selected, draft)
        error = result.error
        if (result.error != null) return false
        selected = result.tags
        draft = ""
        return true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Теги: $title", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            EdgeFadedColumn(modifier = Modifier.heightIn(max = 350.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (selected.isEmpty()) {
                    Text("Тегов пока нет", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        selected.forEach { tag ->
                            InputChip(
                                selected = true, onClick = {
                                    selected = selected.filterNot { it == tag }; error = null
                                },
                                label = { Text(tag, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Удалить тег $tag", modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it; error = null },
                    label = { Text("Новый тег") },
                    placeholder = { Text("Например, Важное") },
                    colors = SecondaryFieldColors(),
                    singleLine = true,
                    isError = error != null,
                    trailingIcon = {
                        IconButton(enabled = draft.isNotBlank(), onClick = { addDraft() }) {
                            Icon(Icons.Default.Add, contentDescription = "Добавить тег")
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addDraft() }),
                    supportingText = {
                        Text(error ?: "${selected.size}/$EDUCON_MAX_TAGS · можно добавить несколько через запятую")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("educonTagInput")
                )
                Text("Нажмите на существующий тег, чтобы удалить его. Изменения сохраняются только после подтверждения.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (addDraft()) onSave(selected)
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EduconTagText(tags: List<String>) {
    if (tags.isNotEmpty()) FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(top = 3.dp)
    ) {
        tags.forEach { tag ->
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            ) {
                Text("#$tag", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CourseDetailScreen(
    course: CourseItem?,
    sections: List<CourseSection>,
    store: EduconLocalStore,
    tags: Map<String, List<String>>,
    onChangeTags: (String, List<String>) -> Unit,
    grades: List<GradeItem>,
    summaries: Map<String, AssignmentSummary>,
    statusLoading: Boolean,
    statusError: String?,
    onCheckStatuses: () -> Unit,
    isLoading: Boolean,
    errorText: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenActivity: (CourseActivity) -> Unit
) {
    val courseId = course?.id.orEmpty()
    val initial = remember(courseId) { store.scroll(courseId) }
    val listState = rememberLazyListState(initial.first, initial.second)
    val scope = rememberCoroutineScope()
    var sort by remember(courseId) { mutableStateOf(store.sort(courseId)) }
    var sortMenu by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var tagMode by remember { mutableStateOf(false) }
    var editingTag by remember { mutableStateOf<Pair<String, String>?>(null) }
    BackHandler(enabled = tagMode && editingTag == null) { tagMode = false }
    val canPersist by rememberUpdatedState(query.isBlank() && sections.isNotEmpty())
    editingTag?.let { (tagKey, title) ->
        EduconTagsDialog(title, tags[tagKey].orEmpty(), onDismiss = { editingTag = null },
            onSave = { values -> onChangeTags(tagKey, values); editingTag = null })
    }

    // Persist once after scrolling stops and again when leaving for an assignment.
    LaunchedEffect(listState, courseId, query, sections.isNotEmpty()) {
        snapshotFlow {
            if (canPersist && !listState.isScrollInProgress && listState.layoutInfo.totalItemsCount > 0)
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset else null
        }.collect { position ->
            if (position != null && courseId.isNotBlank()) withContext(Dispatchers.IO) {
                runCatching { store.setScroll(courseId, position.first, position.second) }
            }
        }
    }
    DisposableEffect(courseId, listState) {
        onDispose {
            if (canPersist && courseId.isNotBlank() && listState.layoutInfo.totalItemsCount > 0)
                runCatching { store.setScroll(courseId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
        }
    }

    val visible = remember(sections, tags, query) {
        val q = query.trim()
        sections.map { section ->
            section.copy(activities = section.activities.filter { item ->
                q.isBlank() || item.title.contains(q, true) || item.type.contains(q, true) ||
                    tags[activityTagKey(item)].orEmpty().any { it.contains(q, true) }
            })
        }.filter { it.activities.isNotEmpty() }
    }
    val flattened = remember(visible, sort) {
        val items = visible.flatMap { sec -> sec.activities.map { sec.title to it } }
        when (sort) {
            CourseActivitySort.TITLE_ASC -> items.sortedBy { it.second.title.lowercase() }
            CourseActivitySort.TITLE_DESC -> items.sortedByDescending { it.second.title.lowercase() }
            CourseActivitySort.TYPE -> items.sortedWith(compareBy({ it.second.type }, { it.second.title.lowercase() }))
            else -> items
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = course?.title ?: "Курс",
                contentInset = SecondaryCompactInset,
                onBack = { if (tagMode) tagMode = false else onBack() },
                actions = {
                    if (course != null) EduconTagModeButton(active = tagMode, onToggle = { tagMode = it })
                    IconButton(enabled = !isLoading, onClick = onRefresh) {
                        if (isLoading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            if (tagMode) EduconTagModeBanner(
                hint = "Нажмите на задание, файл или другой элемент курса.",
                onDone = { tagMode = false }
            )
            if (course != null) {
                val courseTags = tags[courseTagKey(course)].orEmpty()
                if (courseTags.isNotEmpty() || tagMode) {
                    Row(Modifier.fillMaxWidth().padding(start = SecondaryCompactInset, end = SecondaryCompactInset, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { EduconTagText(courseTags) }
                        if (tagMode) TextButton(onClick = { editingTag = courseTagKey(course) to course.title }) { Text("Теги курса") }
                    }
                }
            }
            if (sections.isNotEmpty()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { new ->
                        val wasFiltered = query.isNotBlank()
                        query = new
                        scope.launch {
                            if (new.isBlank() && wasFiltered) {
                                val saved = store.scroll(courseId)
                                listState.scrollToItem(saved.first, saved.second)
                            } else if (new.isNotBlank()) listState.scrollToItem(0)
                        }
                    },
                    singleLine = true,
                    placeholder = { Text("Поиск по заданиям и тегам") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    colors = SecondaryFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = SecondaryCompactInset, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { sortMenu = true }, modifier = Modifier.fillMaxWidth().lightForegroundPlate(shape = RoundedCornerShape(13.dp)),
                            shape = RoundedCornerShape(13.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)) {
                            Icon(Icons.Outlined.Sort, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(sort.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(17.dp))
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            CourseActivitySort.entries.forEach { option ->
                                DropdownMenuItem(text = { Text(option.title) }, onClick = {
                                    sortMenu = false
                                    if (sort != option) {
                                        sort = option
                                        runCatching { store.setSort(courseId, option); store.setScroll(courseId, 0, 0) }
                                        scope.launch { listState.scrollToItem(0) }
                                    }
                                })
                            }
                        }
                    }
                    FilledTonalButton(onClick = onCheckStatuses, enabled = !statusLoading && !isLoading,
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(13.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)) {
                        if (statusLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else {
                            Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Проверить работы", textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
                statusError?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp).lightForegroundPlate(6.dp)) }
                errorText?.let { Text("Показаны сохранённые данные: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp).lightForegroundPlate(6.dp)) }
            }

            Box(Modifier.fillMaxWidth().weight(1f)) {
                when {
                    isLoading && sections.isEmpty() -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                    errorText != null && sections.isEmpty() -> Text(errorText, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center).lightForegroundPlate().padding(24.dp))
                    sections.isEmpty() -> Text("В курсе пока пусто", modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                    visible.isEmpty() -> Text("Ничего не найдено", modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                    else -> EdgeFadedLazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (sort == CourseActivitySort.SECTIONS) {
                            visible.forEach { section ->
                                item {
                                    SecondarySectionHeading(section.title)
                                }
                                items(section.activities) { act ->
                                    CourseActivityCard(act, null, tags[activityTagKey(act)].orEmpty(),
                                        AssignmentInfoParser.merge(AssignmentInfoParser.forActivity(act, grades), summaries[act.url]),
                                        tagMode = tagMode, onOpen = { onOpenActivity(act) }, onEditTags = { editingTag = activityTagKey(act) to act.title })
                                }
                            }
                        } else {
                            items(flattened) { (sectionTitle, act) ->
                                CourseActivityCard(act, sectionTitle, tags[activityTagKey(act)].orEmpty(),
                                    AssignmentInfoParser.merge(AssignmentInfoParser.forActivity(act, grades), summaries[act.url]),
                                    tagMode = tagMode, onOpen = { onOpenActivity(act) }, onEditTags = { editingTag = activityTagKey(act) to act.title })
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class EduconActivityVisual(val icon: ImageVector, val tone: Color)

@Composable
private fun educonActivityVisual(act: CourseActivity): EduconActivityVisual {
    val colors = MaterialTheme.colorScheme
    return when {
        act.url.contains("/mod/assign/") -> EduconActivityVisual(Icons.Outlined.Assignment, colors.primary)
        act.url.contains("/mod/quiz/") -> EduconActivityVisual(Icons.Outlined.HelpOutline, colors.tertiary)
        act.url.contains("/mod/resource/") -> EduconActivityVisual(Icons.Outlined.Description, colors.secondary)
        act.url.contains("/mod/forum/") -> EduconActivityVisual(Icons.Outlined.Forum, colors.secondary)
        act.url.contains("/mod/page/") -> EduconActivityVisual(Icons.Outlined.MenuBook, colors.onSurface.copy(alpha = 0.82f))
        act.url.contains("/mod/url/") -> EduconActivityVisual(Icons.Outlined.Link, colors.primary)
        else -> EduconActivityVisual(Icons.Outlined.FolderOpen, colors.onSurface.copy(alpha = 0.80f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignmentSummaryChips(summary: AssignmentSummary) {
    val scheme = MaterialTheme.colorScheme
    val attachmentTone = when (summary.attachedFileCount) {
        null -> scheme.onSurface.copy(alpha = 0.72f)
        0 -> Color(0xFFE9B56A)
        else -> TechColors.AccentGreen
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SecondaryStatusChip("Баллы: ${summary.pointsLabel ?: "нет данных"}",
            color = if (summary.pointsLabel != null) scheme.primary else scheme.onSurface.copy(alpha = 0.72f))
        SecondaryStatusChip(summary.attachmentLabel, color = attachmentTone)
    }
}

@Composable
private fun CourseActivityCard(
    act: CourseActivity, section: String?, tags: List<String>, summary: AssignmentSummary,
    tagMode: Boolean, onOpen: () -> Unit, onEditTags: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val visual = educonActivityVisual(act)
    SecondaryGlassCard(
        accent = if (tagMode) scheme.primary else null,
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = if (tagMode) "Изменить теги" else "Открыть элемент",
            onClick = if (tagMode) onEditTags else onOpen)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryStatusChip(act.type, color = visual.tone, icon = visual.icon)
                if (section != null) Text(section, style = MaterialTheme.typography.labelSmall,
                    color = glassSecondaryInk(0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                else Spacer(Modifier.weight(1f))
                Icon(if (tagMode) Icons.Outlined.LocalOffer else Icons.Default.KeyboardArrowRight,
                    contentDescription = null, tint = if (tagMode) scheme.primary else scheme.onSurface.copy(alpha = 0.48f),
                    modifier = Modifier.size(19.dp))
            }
            Text(act.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface)
            if (act.url.contains("/mod/assign/")) {
                AssignmentSummaryChips(summary)
                summary.submissionStatus?.let { Text(it, style = MaterialTheme.typography.labelMedium,
                    color = glassSecondaryInk(0.76f)) }
            }
            EduconTagText(tags)
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssignmentDetailScreen(
    detail: AssignmentDetail?,
    isLoading: Boolean,
    errorText: String?,
    onBack: () -> Unit,
    onOpenWebView: (String, String) -> Unit,
    onOpenDescriptionLink: (AssignmentDescriptionLink) -> Unit,
    onRetry: (() -> Unit)? = null,
    submissionAccountId: String = "",
    onDownloadSubmission: (suspend (AssignmentDescriptionLink) -> File)? = null
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = detail?.title ?: "Задание",
                contentInset = SecondaryWideInset,
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                errorText != null -> Column(
                    modifier = Modifier.align(Alignment.Center).lightForegroundPlate().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(errorText, color = MaterialTheme.colorScheme.error, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    onRetry?.let { Button(onClick = it) { Text("Повторить") } }
                }
                detail != null -> {
                    EdgeFadedLazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("assignment-detail-list"),
                        contentPadding = secondaryListPadding(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            SecondaryGlassCard(modifier = Modifier.fillMaxWidth(), accent = MaterialTheme.colorScheme.primary) {
                                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SecondaryStatusChip("Задание", icon = Icons.Outlined.Assignment,
                                        color = MaterialTheme.colorScheme.primary)
                                    Text(detail.title, style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    AssignmentSummaryChips(detail.summary)
                                    detail.summary.submissionStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                                }
                            }
                        }
                        if (detail.description.isNotBlank() || detail.descriptionFiles.isNotEmpty()) {
                            item {
                                SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                        SecondarySectionHeading("Описание")
                                        if (detail.description.isNotBlank()) {
                                            val linkColor = secondaryBadgeInk(MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.surface.luminance() > 0.45f)
                                            val annotated = buildAnnotatedString {
                                                append(detail.description)
                                                detail.descriptionInlineLinks.forEach { reference ->
                                                    if (reference.start >= 0 && reference.end <= length && reference.start < reference.end) {
                                                        addLink(LinkAnnotation.Clickable(
                                                            tag = reference.link.url,
                                                            styles = TextLinkStyles(style = SpanStyle(color = linkColor,
                                                                textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Medium)),
                                                            linkInteractionListener = { onOpenDescriptionLink(reference.link) }),
                                                            reference.start, reference.end)
                                                    }
                                                }
                                            }
                                            Text(annotated, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        detail.descriptionFiles.forEach { link ->
                                            SecondaryGlassCard(
                                                modifier = Modifier.fillMaxWidth().clickable(
                                                    onClickLabel = "Открыть файл ${link.fileName ?: link.label}"
                                                ) { onOpenDescriptionLink(link) },
                                                shape = RoundedCornerShape(13.dp),
                                                frosted = false
                                            ) {
                                                Row(Modifier.fillMaxWidth().padding(11.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    Icon(Icons.Outlined.Description, contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
                                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text(link.fileName ?: link.label, style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold)
                                                        if (link.fileName != null && link.fileName != link.label)
                                                            Text(link.label, style = MaterialTheme.typography.bodySmall)
                                                        link.modifiedAt?.let { Text(it, style = MaterialTheme.typography.labelSmall,
                                                            color = glassSecondaryInk(0.72f)) }
                                                    }
                                                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f), modifier = Modifier.size(20.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (detail.statusRows.isNotEmpty() || detail.submissionFileRows.isNotEmpty()) {
                            item {
                                SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SecondarySectionHeading("Статус работы")
                                        detail.statusRows.forEach { (k, v) ->
                                            Column {
                                                Text(k, style = MaterialTheme.typography.labelMedium, color = glassSecondaryInk(0.72f))
                                                Text(v, style = MaterialTheme.typography.bodyMedium)
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                        }
                                        detail.submissionFileRows.forEach { row ->
                                            Text(row.label, style = MaterialTheme.typography.labelMedium,
                                                color = glassSecondaryInk(0.72f))
                                            if (row.remainingText.isNotBlank()) Text(row.remainingText,
                                                style = MaterialTheme.typography.bodyMedium)
                                            row.files.forEach { link ->
                                                key(submissionFileKey(link)) {
                                                    AssignmentSubmissionFileCard(link, submissionAccountId, onDownloadSubmission)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        detail.comments.forEach { comments ->
                            item {
                                SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                        SecondarySectionHeading(comments.label)
                                        if (comments.count == 0 && comments.available.isEmpty()) {
                                            Text("Нет комментариев", style = MaterialTheme.typography.bodyMedium,
                                                color = glassSecondaryInk(0.76f))
                                        } else {
                                            comments.count?.let { count ->
                                                SecondaryStatusChip("Комментарии ($count)", color = MaterialTheme.colorScheme.secondary)
                                            }
                                            if (comments.available.isEmpty()) {
                                                Text("Комментарии можно просмотреть на странице задания в Educon.",
                                                    style = MaterialTheme.typography.bodyMedium)
                                            }
                                            comments.available.forEach { comment ->
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    if (comment.author != null) Text(comment.author,
                                                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                                    if (comment.date != null) Text(comment.date,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = glassSecondaryInk(0.70f))
                                                    Text(comment.text, style = MaterialTheme.typography.bodyMedium)
                                                }
                                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                                            }
                                            if (comments.officialUrl != null) {
                                                TextButton(onClick = { onOpenWebView(comments.officialUrl, comments.label) }) {
                                                    Text("Открыть комментарии в Educon")
                                                }
                                            }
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
    var chooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val fileChooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        chooserCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        chooserCallback = null
    }

    DisposableEffect(Unit) {
        onDispose {
            chooserCallback?.onReceiveValue(null)
            chooserCallback = null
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
                    webChromeClient = object : WebChromeClient() {
                        override fun onShowFileChooser(view: WebView?, callback: ValueCallback<Array<Uri>>?, params: FileChooserParams?): Boolean {
                            chooserCallback?.onReceiveValue(null)
                            chooserCallback = callback
                            try {
                                fileChooser.launch(params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                    type = "*/*"
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                })
                            } catch (_: Exception) {
                                chooserCallback?.onReceiveValue(null)
                                chooserCallback = null
                            }
                            return true
                        }
                    }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleScreen(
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
            SecondaryFloatingTopBar(
                title = title,
                contentInset = SecondaryCompactInset,
                onBack = onBack,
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
                        modifier = Modifier.padding(start = SecondaryCompactInset, end = SecondaryCompactInset, bottom = 4.dp).lightForegroundPlate(8.dp)
                    )
                }

                SecondaryGlassCard(
                    modifier = Modifier.fillMaxWidth().padding(start = SecondaryCompactInset, end = SecondaryCompactInset, bottom = 6.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val scheme = MaterialTheme.colorScheme
                        val lightFilters = scheme.surface.luminance() > 0.45f
                        val rawAccent = LocalAppPalette.current.primary
                        val filterColors = if (lightFilters) FilterChipDefaults.filterChipColors(
                            containerColor = lightScheduleFilterFill(rawAccent, false),
                            labelColor = LightGlassInk,
                            selectedContainerColor = lightScheduleFilterFill(rawAccent, true),
                            selectedLabelColor = LightGlassInk
                        ) else FilterChipDefaults.filterChipColors(
                            containerColor = scheme.onSurface.copy(alpha = 0.045f),
                            labelColor = scheme.onSurface.copy(alpha = 0.86f),
                            selectedContainerColor = scheme.primary.copy(alpha = 0.18f),
                            selectedLabelColor = scheme.primary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            FilterChip(selected = weekFilter == "all", border = scheduleFilterBorder(weekFilter == "all"), onClick = { weekFilter = "all" },
                                label = { Text("Обе нед.") }, colors = filterColors)
                            FilterChip(selected = weekFilter == "odd", border = scheduleFilterBorder(weekFilter == "odd"), onClick = { weekFilter = "odd" },
                                label = { Text(if (currentParity == "odd") "Нечёт. •" else "Нечёт.") }, colors = filterColors)
                            FilterChip(selected = weekFilter == "even", border = scheduleFilterBorder(weekFilter == "even"), onClick = { weekFilter = "even" },
                                label = { Text(if (currentParity == "even") "Чёт. •" else "Чёт.") }, colors = filterColors)
                        }
                        HorizontalDivider(color = scheme.onSurface.copy(alpha = 0.10f))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            FilterChip(selected = subgroupFilter == "all", border = scheduleFilterBorder(subgroupFilter == "all"), onClick = { onSubgroupFilterChange("all") },
                                label = { Text("Вся группа") }, colors = filterColors)
                            FilterChip(selected = subgroupFilter == "1", border = scheduleFilterBorder(subgroupFilter == "1"), onClick = { onSubgroupFilterChange("1") },
                                label = { Text("1 подгр.") }, colors = filterColors)
                            FilterChip(selected = subgroupFilter == "2", border = scheduleFilterBorder(subgroupFilter == "2"), onClick = { onSubgroupFilterChange("2") },
                                label = { Text("2 подгр.") }, colors = filterColors)
                        }
                    }
                }
                ScheduleDiffBanner(
                    changes = diffChanges,
                    onClear = onClearDiff,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )

                if (schedule.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (isLoading) "Загрузка..." else "Нажми обновить сверху", modifier = Modifier.lightForegroundPlate(10.dp))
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
                            EdgeFadedColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("Пар нет")
                            }
                        } else {
                            EdgeFadedLazyColumn(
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
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.17f)
                                                        )
                                                        Text(
                                                            text = gapLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = glassSecondaryInk(0.76f),
                                                            modifier = Modifier.padding(horizontal = 10.dp)
                                                        )
                                                        HorizontalDivider(
                                                            modifier = Modifier.weight(1f),
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.17f)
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

@Composable
internal fun scheduleFilterBorder(selected: Boolean): androidx.compose.foundation.BorderStroke? {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() > 0.45f) {
        androidx.compose.foundation.BorderStroke(1.dp, if (selected) lightControlAccent(LocalAppPalette.current.primary).copy(alpha = 0.82f)
            else Color(0xFFABBCC7).copy(alpha = 0.86f))
    } else FilterChipDefaults.filterChipBorder(enabled = true, selected = selected)
}