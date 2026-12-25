package com.example.tyuiuclient

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime
import kotlin.math.abs
import kotlin.random.Random
import java.time.DayOfWeek
import java.time.LocalDate

@Immutable
data class SplashRoll(
    val text: String,
    val isSuperRare: Boolean = false
)

object EasterEggs {

    val DAY_SPLASH_PHRASES = listOf(
        "Удачных пар сегодня!",
        "Educon снова прилёг?",
        "Одна пара — это почти выходной!",
        "Окно 3 часа: классика жанра",
        "Кофеин — это тоже витамин!",
        "Сдам лабу за 2 минуты до закрытия!",
        "Ctrl+C, Ctrl+V — и в продакшн",
        "На первой паре я телом, но не душой",
        "Баллы БРС сами себя не наберут!",
        "Курсач? Начну с понедельника...",
        "Пятница уже близко, держись!",
        "Автомат — это легенда или реальность?",
        "Чай остыл, пока открывал расписание",
        "Лаба работает — лучше ничего не трогай!",
        "Зачётка работает на тебя (надеемся)",
        "Где моя аудитория?!",
        "Сессия ближе, чем кажется...",
        "Половина семестра пролетела за 3 дня",
        "Подождите, а какая сегодня неделя?",
        "Перемена 10 минут, а идти 15",
        "Столовая: очередь как в мавзолей",
        "Методичка 2004 года не подведёт!",
        "«Это вы должны были знать со школы»",
        "Флешка не читается в самый нужный момент",
        "Принтер в коридоре снова без бумаги",
        "Опять перепутал 1-ю и 2-ю подгруппу",
        "Препод задерживается на 14 минут...",
        "Конспект в виде фоток доски — тоже конспект",
        "«Отмечаю в конце пары» — ловушка!",
        "Зарядка 7%, а до конца дня ещё три пары",
        "Wi-Fi в корпусе: есть, но как бы нет",
        "Списать с первой парты — высший пилотаж",
        "Главное — кивать с умным видом",
        "Надеюсь, сегодня не вызовут к доске",
        "Пересдача — это просто вторая попытка!",
        "Учебный корпус как лабиринт Минотавра",
        "Пара в другом корпусе: бежим!",
        "«Достаём двойные листочки»",
        "Титульник по ГОСТу — половина успеха",
        "Защита лабы: «А что делает эта строка?»",
        "Пять минут позора — и зачёт в кармане",
        "Одногруппник обещал скинуть ещё вчера",
        "Сначала доживём до обеда, а там посмотрим",
        "Полезай в аудиторию, Синдзи!",
        "Автомат — это ложь",
        "Нельзя просто так взять и сдать с первого раза",
        "Один час на лекции здесь равен семи годам на Земле",
        "Мысль о том, что пары отменят, наполняет тебя решимостью",
        "Расширение территории: бесконечное окно между парами",
        "«Ты не пройдёшь!» — препод на защите лабы",
        "Первое правило сессии: никому не говорить про долги",
        "Half-Life 3 выйдет раньше, чем я закрою хвосты",
        "Это мой путь ниндзя — сдать всё в последний день",
        "«Я выиграю» — за 5 минут до экзамена",
        "У меня плохое предчувствие насчёт этой контрольной",
        "Эй, ты, наконец-то проснулся. Первая пара уже идёт",
        "Yare yare daze… опять четыре пары подряд",
        "Автомат реален!",
        "В этот день студенты вспомнили ужас первой пары",
        "I'll be back — на пересдаче",
        "Сон внутри сна на задней парте"
    )

    val NIGHT_SPLASH_PHRASES = listOf(
        "Не спишь, сова?",
        "Не к первой паре?",
        "Кофеин — это тоже витамин!",
        "Дедлайн сам себя не сдаст!",
        "Завтра точно высплюсь...",
        "Ещё 5 минут и спать!",
        "Тёмная тема спасает глаза!",
        "Ночной режим ботаника ON",
        "Сон для слабаков (нет, ложись!)",
        "Где мой зачёт?!",
        "ТИУ никогда не спит!",
        "Сила в ночных лабах!",
        "Educon снова прилёг?",
        "Сдам лабу за 2 минуты до закрытия!",
        "Главное — не проспать будильник №7",
        "Энергетик смотрит на тебя с осуждением",
        "Сессия ближе, чем кажется...",
        "Спи, завтра снова искать аудиторию!",
        "Лекция в 8:00 — испытание для сильных",
        "В 3 часа ночи приходят гениальные идеи!",
        "Если лечь сейчас, посплю целых 4 часа",
        "Сдать в 23:59 — это искусство",
        "Мозг проснулся ровно в полночь",
        "Завтра точно лягу в 22:00 (нет)",
        "Отчёт пишется только под давлением дедлайна",
        "«Ещё один абзац» — сказано час назад",
        "Вода в титульнике — 80% оригинальности",
        "Сосед по комнате уже видит третий сон",
        "Зачем спать, если можно обновить БРС?",
        "Ночной дожор официально открыт",
        "Код компилируется, но я уже не понимаю почему",
        "Будильник на 6:30, 6:35, 6:40, 6:45...",
        "Глаза закрываются, а курсач — нет",
        "В 2 ночи любая ошибка кажется смешной",
        "Режим «зомби на первой паре» активирован",
        "Перечитываю одно предложение уже 10 минут",
        "Ночью интернет быстрее, а мысли — нет",
        "Надеюсь, препод не заметит время отправки",
        "Синяки под глазами — признак технаря",
        "«Сделаю утром перед парой» — главная ложь",
        "Чайник кипит уже четвёртый раз за ночь",
        "Клавиатура стучит, пока город спит",
        "А может, ну её, эту первую пару?..",
        "Последний коммит в 03:47: «fix»",
        "Доброе утро, если ты ещё не ложился",
        "Проснись, студент, у нас дедлайн горит",
        "Костёр разожжён. Можно передохнуть перед лабой",
        "Заключил контракт с Демоном Дедлайна",
        "Эль Псай Конгру: кажется, я попал в ветку с допсой",
        "Он страдал, но всё равно дописывал курсач",
        "Записал расписание в тетрадь… обычную",
        "Выглядишь уставшим. Я могу… показать баллы БРС",
        "Ложки нет. И сна до утра тоже",
        "Рви и кромсай этот отчёт, пока не станет готово",
        "Ты не можешь уснуть, пока рядом дедлайны",
        "Сохранение прогресса… не выключайте кофеварку",
        "В 3 часа ночи активируется режим Берсерка"
    )

    val SUPER_RARE_SPLASHES = listOf(
        "★ ЛЕГЕНДАРНЫЙ ДРОП: автомат по всем предметам! ★",
        "✦ Секретная концовка: ты выспался! (шанс 1%) ✦",
        "★ МИФИЧЕСКАЯ НАХОДКА: Educon открылся с первого раза! ★",
        "✦ Скрытая ачивка: сдал лабу без правок и вопросов ✦",
        "★ УЛЬТРА-РЕДКИЙ ДРОП: свободный стол в столовой на большой перемене ★",
        "✦ Патч 1.0: все пары сегодня отменены (шутка… а вдруг?) ✦",
        "★ Шанс 0.01%: препод забыл, что сегодня контрольная ★"
    )

    private val LORD_REGEX = Regex(
        """(?i)(?:^|[\s,!.?;:—-])мо(?:й|его|ему|им|ём|ем)\s+господин(?:а|у|ом|е|ы)?(?:$|[\s,!.?;:—-])"""
    )

    private val LADY_REGEX = Regex(
        """(?i)(?:^|[\s,!.?;:—-])мо(?:я|ей|ю|ею|ёй)\s+госпож(?:а|и|е|у|ой|ою|ёй)?(?:$|[\s,!.?;:—-])"""
    )

    private val LORD_QUIPS = listOf(
        "Слушаюсь и повинуюсь, ваше величество… но лабы всё равно сдавать придётся 👑",
        "Как прикажете, милорд! Автомат по матану наколдовать не смогу, но расписание покажу ⚔️",
        "Принял, мой господин. Трон в 1-й аудитории свободен (но это не точно) 🏰"
    )

    private val LADY_QUIPS = listOf(
        "Как прикажете, ваша светлость! Кофе в аудиторию подать не смогу, но расписание покажу 👑",
        "Слушаюсь, моя госпожа! Все дедлайны преклоняются перед вами… ну, почти ✨",
        "Воля ваша, миледи. Осталось только покорить Educon и зачётку 💎"
    )

    fun isNightSplashTime(now: LocalTime = LocalTime.now()): Boolean {
        val h = now.hour
        return h >= 23 || h < 6
    }

    /**
     * Rolls a Minecraft-style splash phrase for any time of day:
     * - ~2% chance for a super-rare legendary drop
     * - 23:00..05:59 prioritizes night-owl phrases
     * - 06:00..22:59 picks from the daytime student pool
     */
    fun rollSplash(now: LocalTime = LocalTime.now(), random: Random = Random.Default): SplashRoll {
        if (random.nextFloat() < 0.02f) {
            return SplashRoll(text = SUPER_RARE_SPLASHES.random(random), isSuperRare = true)
        }
        val pool = if (isNightSplashTime(now)) NIGHT_SPLASH_PHRASES else DAY_SPLASH_PHRASES
        return SplashRoll(text = pool.random(random), isSuperRare = false)
    }

    fun rollNightSplash(random: Random = Random.Default): SplashRoll = rollSplash(LocalTime.now(), random)

    private val SQLI_REGEX = Regex("""(?i)(drop\s+table|<script|select\s+\*|union\s+select|--\s*$)""")
    private val ROOT_REGEX = Regex("""(?i)^(?:root|admin|sudo|superuser)$""")
    private val DEAN_REGEX = Regex("""(?i)(?:ректор|декан|зав\.?\s*каф)""")
    private val EXPEL_REGEX = Regex("""(?i)(?:отчислен|академ|на\s+отчисление)""")
    private val DINNERBONE_REGEX = Regex("""(?i)^(?:dinnerbone|grumm)$""")

    fun isUpsideDownName(input: String): Boolean =
        DINNERBONE_REGEX.matches(input.trim())

    fun getHonorificQuip(input: String): String? {
        val normalized = input.trim()
        if (normalized.isBlank()) return null
        val seed = abs(normalized.lowercase().hashCode())
        return when {
            DINNERBONE_REGEX.matches(normalized) ->
                "Австралийский филиал ТИУ активирован 🙃"
            SQLI_REGEX.containsMatchIn(normalized) ->
                "Хорошая попытка, но Educon и сам отлично падает без инъекций 🛡️"
            ROOT_REGEX.matches(normalized) ->
                "sudo apt-get install автомат — отказано (вы не в списке sudoers) 💻"
            DEAN_REGEX.containsMatchIn(normalized) ->
                "Прошу прощения, расписание уже выглажено и подано 📋"
            EXPEL_REGEX.containsMatchIn(normalized) ->
                "Спокойно, приказ ещё не подписан. Пока просто сходи на пару 📄"
            normalized == "404" ->
                "404: Студент не найден. Попробуйте на пересдаче 🔍"
            normalized == "42" ->
                "Ответ на главный вопрос сессии, жизни и вообще 🌌"
            LORD_REGEX.containsMatchIn(normalized) ->
                LORD_QUIPS[seed % LORD_QUIPS.size]
            LADY_REGEX.containsMatchIn(normalized) ->
                LADY_QUIPS[seed % LADY_QUIPS.size]
            else -> null
        }
    }
}

/**
 * Minecraft-style tilted, gently pulsing splash text.
 * Super-rare drops render with an animated iridescent gold/cyan shimmer & glowing aura.
 */
@Composable
fun NightSplashText(
    splash: SplashRoll,
    modifier: Modifier = Modifier,
    rotationDeg: Float = -11f
) {
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.45f
    val infinite = rememberInfiniteTransition(label = "minecraft_splash")
    val pulseScale by infinite.animateFloat(
        initialValue = if (splash.isSuperRare) 0.96f else 0.94f,
        targetValue = if (splash.isSuperRare) 1.11f else 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (splash.isSuperRare) 580 else 680, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splash_scale"
    )
    val shimmerOffset by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rare_shimmer"
    )

    val safeModifier = if (light) modifier.padding(horizontal = 12.dp, vertical = 3.dp) else modifier
    val containerModifier = if (splash.isSuperRare) {
        safeModifier
            .graphicsLayer {
                rotationZ = rotationDeg
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0x33FDE047),
                        Color(0x33EC4899),
                        Color(0x3338BDF8)
                    )
                ),
                shape = RoundedCornerShape(12.dp)
            )
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFFDE047),
                        Color(0xFFF472B6),
                        Color(0xFF38BDF8)
                    )
                ),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
    } else {
        safeModifier.graphicsLayer {
            rotationZ = rotationDeg
            scaleX = pulseScale
            scaleY = pulseScale
        }
    }

    Box(modifier = containerModifier) {
        if (splash.isSuperRare) {
            val rareBrush = Brush.linearGradient(
                colors = if (light) listOf(Color(0xFFFF4D26), Color(0xFFDB2777), Color(0xFF008FEF), Color(0xFFFF4D26)).map { themeAccentForSurface(it, false) } else listOf(
                    Color(0xFFFFF066),
                    Color(0xFFFF9DE2),
                    Color(0xFF7DD3FC),
                    Color(0xFFFDE047)
                ),
                start = Offset(shimmerOffset - 220f, 0f),
                end = Offset(shimmerOffset + 220f, 80f)
            )
            Text(
                text = splash.text,
                fontSize = 15.sp,
                fontWeight = if (light) FontWeight.SemiBold else FontWeight.Black,
                textAlign = TextAlign.Center,
                style = if (light) dashboardGlyphStyle(MaterialTheme.typography.labelLarge.copy(brush = rareBrush), true) else MaterialTheme.typography.labelLarge.copy(
                    brush = rareBrush,
                    shadow = Shadow(
                        color = if (light) Color.White.copy(alpha = 0.45f) else Color(0xFF4C1D95),
                        offset = Offset(2f, 2f),
                        blurRadius = 8f
                    )
                )
            )
        } else {
            Text(
                text = splash.text,
                color = if (light) themeAccentForSurface(Color(0xFFFF4D26), false) else Color(0xFFFDE047),
                fontSize = 15.sp,
                fontWeight = if (light) FontWeight.SemiBold else FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                style = if (light) dashboardGlyphStyle(MaterialTheme.typography.labelLarge, true) else MaterialTheme.typography.labelLarge.copy(
                    shadow = Shadow(
                        color = if (light) Color.White.copy(alpha = 0.55f) else Color(0xE63B2F00),
                        offset = Offset(2.5f, 2.5f),
                        blurRadius = 2f
                    )
                )
            )
        }
    }
}

@Composable
fun HonorificQuipBanner(
    input: String,
    modifier: Modifier = Modifier
) {
    val quip = remember(input) { EasterEggs.getHonorificQuip(input) }
    val upsideDown = remember(input) { EasterEggs.isUpsideDownName(input) }

    AnimatedVisibility(
        visible = quip != null,
        enter = fadeIn(tween(240)) + expandVertically(tween(240)),
        exit = fadeOut(tween(180)) + shrinkVertically(tween(180)),
        modifier = modifier
    ) {
        if (quip != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { rotationZ = if (upsideDown) 180f else 0f }
                    .background(
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = quip,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
