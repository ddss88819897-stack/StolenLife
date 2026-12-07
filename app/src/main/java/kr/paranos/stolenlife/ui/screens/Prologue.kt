package kr.paranos.stolenlife.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay
import kr.paranos.stolenlife.R
import kr.paranos.stolenlife.ui.components.LocalCalmScreen
import kr.paranos.stolenlife.ui.components.emDp
import kr.paranos.stolenlife.ui.components.ems
import kr.paranos.stolenlife.ui.theme.Gold
import kr.paranos.stolenlife.ui.theme.Mute
import kr.paranos.stolenlife.ui.theme.StolenTheme
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * 프롤로그 컷신: 독방의 20년. 새 게임을 시작하면 1장 카드 앞에 한 번 흐른다(약 17초, 화면을 누르면 건너뛴다).
 *
 *   방      TV 불빛만 있는 독방. 등을 보이고 앉은 사람.                       2006
 *   눈      TV 를 보는 눈. 안광이 꺼지고, 눈꺼풀이 처지고, 눈가에 주름이 진다.   ~2013
 *   손      무릎 위의 오른손. 마디 주름, 힘줄, 핏줄, 검버섯.                  ~2020
 *   수염    까슬한 수염이 턱을 덮고 덥수룩하게 자란다.                        ~2026
 *
 * 위쪽의 연도가 2006 에서 2026 까지 올라가고, 살빛은 해가 갈수록 잿빛으로 빠진다.
 * 그림은 가로 60칸 × 세로 40칸의 도트이고 사각형으로만 그린다. 눈과 손은 엔딩 컷신(Ending.kt)에서 같은 그림으로 다시 나온다.
 * '화면 효과 줄이기'에서는 TV 불빛이 깜빡이지 않는다.
 */

internal const val COLS = 60
internal const val ROWS = 40

private const val T_START = 0.4f
private const val T_ROOM = 2.8f
private const val T_EYES = 8.0f
private const val T_HAND = 11.8f
private const val T_BEARD = 16.4f
private const val T_END = 17.6f
private const val CROSS = 0.4f
private const val FIRST_YEAR = 2006
private const val YEARS = 20

private val Wall = Color(0xFF0C1014)
private val Floor = Color(0xFF07090B)
private val TvBody = Color(0xFF22272B)
private val TvDim = Color(0xFF4A6C86)
private val TvBright = Color(0xFFC4DCEA)
private val TvLight = Color(0xFF7FA6C8)
private val Shadow = Color(0xFF040506)
internal val SkinYoung = Color(0xFFB8916F)
internal val SkinOld = Color(0xFF8E867A)
internal val Hair = Color(0xFF1C1815)
internal val GrayHair = Color(0xFF77736B)
internal val EyeWhite = Color(0xFFD9D4C6)
internal val EyeDull = Color(0xFF9D998D)
internal val Iris = Color(0xFF3A2C22)
internal val Pupil = Color(0xFF0A0908)
private val Gown = Color(0xFF434E58)
private val GownDark = Color(0xFF39424B)
private val Sleeve = Color(0xFF5A6772)
internal val Vein = Color(0xFF6F8494)
internal val Spot = Color(0xFF4E3B2C)

@Composable
fun PrologueCutscene(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val type = StolenTheme.type
    val calm = LocalCalmScreen.current
    val done by rememberUpdatedState(onDone)
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        clock.animateTo(T_END, tween((T_END * 1000).toInt(), easing = LinearEasing))
        done()
    }
    // TV 불빛: 0.11초마다 밝기가 바뀐다.
    var tv by remember { mutableFloatStateOf(0.5f) }
    LaunchedEffect(calm) {
        if (calm) return@LaunchedEffect
        val flicker = Random(419)
        while (true) {
            tv = flicker.nextFloat()
            delay(110)
        }
    }
    val t = clock.value
    val age = ((t - T_START) / (T_BEARD - T_START)).coerceIn(0f, 1f)
    val year = FIRST_YEAR + (age * YEARS).roundToInt()
    val ending = ((T_BEARD - t) / CROSS).coerceIn(0f, 1f)

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) { done() },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(start = emDp(1.2f), bottom = emDp(.8f))) {
                BasicText(
                    text = year.toString(),
                    style = type.keypad.copy(fontSize = ems(1.6f), letterSpacing = 0.12.em, color = Gold),
                )
                BasicText(
                    text = stringResource(R.string.prologue_cell),
                    style = type.ui.copy(fontSize = ems(.66f), letterSpacing = 0.16.em, color = Mute),
                    modifier = Modifier.alpha(ending),
                )
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(COLS.toFloat() / ROWS),
            ) {
                val cell = size.width / COLS
                shot(t, T_START, T_ROOM)?.let { room(Plot(this, cell, it), t, tv) }
                shot(t, T_ROOM, T_EYES)?.let { eyes(Plot(this, cell, it), local(t, T_ROOM, T_EYES), age, tv) }
                shot(t, T_EYES, T_HAND)?.let { hand(Plot(this, cell, it), local(t, T_EYES, T_HAND), age, tv) }
                shot(t, T_HAND, T_BEARD)?.let { beard(Plot(this, cell, it), local(t, T_HAND, T_BEARD), age, tv) }
            }
            BasicText(
                text = stringResource(R.string.prologue_skip),
                style = type.ui.copy(fontSize = ems(.66f), letterSpacing = 0.1.em, color = Mute, textAlign = TextAlign.Center),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = emDp(1.4f))
                    .alpha(((t - 1.5f) / 0.6f).coerceIn(0f, 1f) * ending * 0.8f),
            )
        }
    }
}

/** 장면이 보이는 정도(0~1). 앞뒤 장면과 [CROSS] 초 동안 겹쳐 넘어간다. 안 보일 때는 null. */
private fun shot(t: Float, from: Float, to: Float): Float? {
    val alpha = minOf(((t - from) / CROSS).coerceIn(0f, 1f), ((to + CROSS - t) / CROSS).coerceIn(0f, 1f))
    return alpha.takeIf { it > 0f }
}

private fun local(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

/** 칸 단위로 찍는 도구. 좌표는 칸이고, 모든 색에 장면의 투명도가 곱해진다. */
internal class Plot(
    private val scope: DrawScope,
    private val cell: Float,
    private val alpha: Float,
    private val left: Float = 0f,
    private val top: Float = 0f,
) {
    fun box(x: Float, y: Float, w: Float, h: Float, color: Color, a: Float = 1f) {
        val shown = color.alpha * alpha * a
        if (shown <= 0f || w <= 0f || h <= 0f) return
        // 칸 사이에 실금이 보이지 않게 반 픽셀씩 겹쳐 그린다.
        scope.drawRect(color.copy(alpha = shown.coerceAtMost(1f)), Offset(left + x * cell, top + y * cell), Size(w * cell + 0.5f, h * cell + 0.5f))
    }

    /** 같은 화면 위에 칸을 [times] 배로 키운 도구. ([atX], [atY]) 칸이 새 원점이 된다. */
    fun zoomed(times: Float, atX: Float, atY: Float) = Plot(scope, cell * times, alpha, left + atX * cell, top + atY * cell)

    fun box(x: Int, y: Int, w: Int, h: Int, color: Color, a: Float = 1f) = box(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), color, a)

    fun dot(x: Int, y: Int, color: Color, a: Float = 1f) = box(x, y, 1, 1, color, a)

    fun row(x0: Int, x1: Int, y: Int, color: Color, a: Float = 1f) = box(x0, y, x1 - x0 + 1, 1, color, a)

    fun column(x: Int, y0: Int, y1: Int, color: Color, a: Float = 1f) = box(x, y0, 1, y1 - y0 + 1, color, a)

    /** 칸에 맞춰 찍은 타원. [limit] 이 있으면 가운데에서 위아래로 그 높이까지만 그린다(눈꺼풀에 가린 눈동자). */
    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, color: Color, a: Float = 1f, limit: Float = ry) {
        val reach = ceil(ry).toInt()
        for (dy in -reach..reach) {
            if (abs(dy) > limit) continue
            val k = 1f - (dy / ry) * (dy / ry)
            if (k < 0f) continue
            val half = (rx * sqrt(k)).roundToInt()
            if (half <= 0) continue
            box((cx - half).roundToInt(), (cy + dy).roundToInt(), half * 2, 1, color, a)
        }
    }
}

/** 늦게 나타나는 것들의 진하기: [at] 에서 나타나기 시작해 [over] 만큼 지나면 다 나온다. */
internal fun appear(p: Float, at: Float, over: Float = 0.12f): Float = ((p - at) / over).coerceIn(0f, 1f)

/** 칸마다 정해진 난수(0~1). 수염이 매번 같은 자리에 난다. */
internal fun grain(x: Int, y: Int, salt: Int = 0): Float {
    var h = x * 73856093 xor y * 19349663 xor salt * 83492791
    h = h xor (h ushr 13)
    h *= 0x5bd1e995
    h = h xor (h ushr 15)
    return (h and 0xFFFF) / 65535f
}

internal fun shade(color: Color, k: Float): Color = Color(color.red * k, color.green * k, color.blue * k, color.alpha)

// ── 방: TV 불빛과 등을 보이고 앉은 사람 ─────────────────────────────────────────

private fun room(g: Plot, t: Float, tv: Float) {
    g.box(0, 0, COLS, ROWS, Wall)
    g.box(0, 30, COLS, 10, Floor)
    // 불빛이 벽과 바닥에 번진다(계단식 두 겹).
    g.box(22, 8, 22, 22, TvLight, 0.04f + 0.04f * tv)
    g.box(22, 12, 14, 18, TvLight, 0.05f + 0.05f * tv)
    g.box(18, 30, 30, 6, TvLight, 0.07f + 0.06f * tv)
    // TV
    g.box(5, 9, 19, 17, TvBody)
    g.box(7, 11, 13, 12, lerp(TvDim, TvBright, tv))
    for (y in 11..22 step 2) g.box(7, y, 13, 1, Color.Black, 0.2f)
    g.box(7, 11 + ((t * 7f).toInt() % 12), 13, 1, Color.White, 0.35f)
    g.box(21, 12, 2, 2, shade(TvBody, 1.7f))
    g.box(21, 16, 2, 2, shade(TvBody, 1.7f))
    g.box(7, 26, 2, 4, TvBody)
    g.box(20, 26, 2, 4, TvBody)
    // 사람: 머리 · 목 · 어깨. TV 쪽 가장자리에만 빛이 걸린다.
    g.ellipse(42f, 17f, 5.5f, 6.5f, Shadow)
    g.box(40, 23, 5, 2, Shadow)
    for (y in 25 until ROWS) {
        val half = minOf(14, 7 + ((y - 25) * 0.9f).roundToInt())
        g.box(42 - half, y, half * 2, 1, Shadow)
        g.dot(42 - half, y, TvLight, 0.25f + 0.25f * tv)
    }
    for (dy in -5..5) {
        val half = (5.5f * sqrt(1f - (dy / 6.5f) * (dy / 6.5f))).roundToInt()
        g.dot(42 - half, 17 + dy, TvLight, 0.3f + 0.3f * tv)
    }
}

// ── 눈: 안광이 꺼지고 주름이 진다 ───────────────────────────────────────────────

private fun eyes(g: Plot, p: Float, age: Float, tv: Float) {
    val blink = p in 0.47f..0.49f
    paintEyes(g, p, age, open = if (blink) 0.5f else 4.2f - 1.5f * p) { cx ->
        // 안광: 눈에 맺힌 흰 빛. 절반쯤 지나면 완전히 꺼진다.
        g.box(cx - 2, 17, 2, 2, Color.White, 1f - appear(p, 0.08f, 0.42f))
        // TV 가 비친 작은 네모는 조금 더 버티다가 그마저 흐려진다.
        g.box(cx + 1, 19, 2, 1, TvLight, (0.5f + 0.4f * tv) * (1f - appear(p, 0.5f, 0.4f)))
    }
    tvGlow(g, tv)
}

/**
 * 화면을 채운 두 눈. [p] 가 클수록 흰자가 탁해지고 주름이 진다(0 = 2006년, 1 = 2026년).
 * [open] 은 눈이 떠진 높이(칸)이고 0.6 아래면 감은 눈이다. [catchlight] 는 눈동자 위에 맺힌 빛을 그린다(눈 하나의 가운데 칸을 받는다).
 */
internal fun paintEyes(g: Plot, p: Float, age: Float, open: Float, catchlight: (cx: Int) -> Unit) {
    val skin = lerp(SkinYoung, SkinOld, age)
    val shadow = shade(skin, 0.74f)
    val line = shade(skin, 0.42f)
    val white = lerp(EyeWhite, EyeDull, p)
    val brow = lerp(Hair, GrayHair, p * 0.45f)
    val closed = open < 0.6f

    g.box(0, 0, COLS, ROWS, skin)
    g.box(0, 0, 4, ROWS, shadow)
    g.box(56, 0, 4, ROWS, shadow)
    g.box(28, 14, 4, 26, shadow)
    g.box(8, 9, 17, 2, brow)
    g.box(35, 9, 17, 2, brow)

    for (cx in listOf(17f, 43f)) {
        g.ellipse(cx, 18.5f, 9.5f, open + 2.4f, shadow)
        g.ellipse(cx, 19f, 8f, open, white)
        if (!closed) {
            g.ellipse(cx, 19f, 3.4f, 3.4f, lerp(Iris, shade(Iris, 0.7f), p), limit = open - 0.4f)
            g.ellipse(cx, 19f, 1.6f, 1.6f, Pupil, limit = open - 0.4f)
            catchlight(cx.toInt())
        }
        g.row(cx.toInt() - 7, cx.toInt() + 6, (19f - open).roundToInt() - 1, line)
    }

    // 눈가 주름(까마귀발): 바깥 눈꼬리에서 세 가닥씩
    val feet = listOf(
        listOf(7 to 18, 6 to 17, 5 to 16),
        listOf(7 to 19, 6 to 19, 5 to 19, 4 to 19),
        listOf(7 to 20, 6 to 21, 5 to 22),
    )
    feet.forEachIndexed { index, stroke ->
        val shown = appear(p, 0.22f + index * 0.1f)
        stroke.forEach { (x, y) ->
            g.dot(x, y, line, shown)
            g.dot(COLS - 1 - x, y, line, shown)
        }
    }
    // 눈 밑 처짐
    for (cx in listOf(17, 43)) {
        g.row(cx - 6, cx + 5, 25, line, appear(p, 0.4f))
        g.dot(cx - 7, 24, line, appear(p, 0.4f))
        g.dot(cx + 6, 24, line, appear(p, 0.4f))
        g.row(cx - 5, cx + 4, 27, line, appear(p, 0.7f) * 0.8f)
    }
    // 이마와 미간
    g.row(12, 47, 4, line, appear(p, 0.55f) * 0.8f)
    g.row(16, 43, 6, line, appear(p, 0.78f) * 0.8f)
    g.column(29, 8, 11, line, appear(p, 0.66f))
    g.column(31, 9, 11, line, appear(p, 0.66f))
}

// ── 손: 엔딩에서 수갑이 채워지는 그 오른손 ──────────────────────────────────────

/** (x, y, 폭, 높이) 칸. 검지 · 중지 · 약지 · 새끼 · 엄지 · 손바닥 · 팔목. */
private val FINGERS = listOf(intArrayOf(2, 3, 8, 2), intArrayOf(1, 6, 9, 2), intArrayOf(2, 9, 8, 2), intArrayOf(4, 12, 6, 2))
private val PALM = listOf(intArrayOf(11, 0, 4, 4), intArrayOf(9, 3, 9, 11), intArrayOf(18, 5, 12, 7))
private const val HAND_X = 0
private const val HAND_Y = 0
private const val HAND_ZOOM = 1.6f

private fun hand(g: Plot, p: Float, age: Float, tv: Float) {
    // 환자복 무릎
    g.box(0, 0, COLS, ROWS, GownDark)
    for (x in 0 until COLS step 6) g.box(x, 0, 3, ROWS, Gown)
    g.box(0, 31, COLS, 9, Color.Black, 0.28f)

    // 손은 화면을 채우도록 1.6배로 키워 그린다.
    paintHand(g.zoomed(HAND_ZOOM, 6f, 9f), lerp(SkinYoung, SkinOld, age), p, Sleeve)

    tvGlow(g, tv)
}

/**
 * 오른손(손끝이 왼쪽, 팔목이 오른쪽). [g] 의 원점이 손의 왼쪽 위 귀다(가로 36칸 × 세로 14칸).
 * [p] 가 클수록 마디 주름 · 힘줄 · 핏줄 · 검버섯이 드러난다. 그림자는 ([shadowX], [shadowY]) 만큼 떨어져 깔린다.
 */
internal fun paintHand(
    g: Plot,
    skin: Color,
    p: Float,
    sleeve: Color,
    shadowX: Float = 0.6f,
    shadowY: Float = 0.7f,
    shadowAlpha: Float = 0.4f,
    sleeveLength: Int = 9,
) {
    val shadow = shade(skin, 0.74f)
    val line = shade(skin, 0.45f)
    val parts = FINGERS + PALM
    parts.forEach { (x, y, w, h) -> g.box(HAND_X + x + shadowX, HAND_Y + y + shadowY, w.toFloat(), h.toFloat(), Color.Black, shadowAlpha) }
    g.box(HAND_X + 27 + shadowX, HAND_Y + 3 + shadowY, sleeveLength.toFloat(), 11f, Color.Black, shadowAlpha)
    parts.forEach { (x, y, w, h) -> g.box(HAND_X + x, HAND_Y + y, w, h, skin) }
    // 소매
    g.box(HAND_X + 27, HAND_Y + 3, sleeveLength, 11, sleeve)
    g.column(HAND_X + 27, HAND_Y + 3, HAND_Y + 13, shade(sleeve, 1.25f))

    FINGERS.forEach { (x, y, w, h) ->
        // 손톱
        g.box(HAND_X + x, HAND_Y + y, 2, h, lerp(skin, Color.White, 0.3f))
        // 마디 주름: 두 마디
        g.column(HAND_X + x + w - 5, HAND_Y + y, HAND_Y + y + h - 1, line, appear(p, 0.1f) * 0.85f)
        g.column(HAND_X + x + w - 2, HAND_Y + y, HAND_Y + y + h - 1, line, appear(p, 0.24f) * 0.85f)
    }
    // 손등의 힘줄
    listOf(4, 7, 10).forEachIndexed { index, y -> g.row(HAND_X + 10, HAND_X + 17, HAND_Y + y, shadow, appear(p, 0.36f + index * 0.05f)) }
    // 핏줄
    listOf(11 to 6, 12 to 6, 13 to 5, 14 to 5, 15 to 6, 16 to 6, 17 to 7, 18 to 8, 19 to 8).forEach { (x, y) ->
        g.dot(HAND_X + x, HAND_Y + y, lerp(skin, Vein, 0.6f), appear(p, 0.52f))
    }
    // 손목 주름
    listOf(19, 21, 23).forEachIndexed { index, x -> g.column(HAND_X + x, HAND_Y + 5, HAND_Y + 11, line, appear(p, 0.6f + index * 0.05f) * 0.7f) }
    // 검버섯
    listOf(12 to 9, 15 to 11, 11 to 12, 16 to 8, 13 to 4, 20 to 9).forEachIndexed { index, (x, y) ->
        g.dot(HAND_X + x, HAND_Y + y, lerp(skin, Spot, 0.65f), appear(p, 0.7f + index * 0.03f))
    }
}

// ── 수염: 까슬한 점에서 덥수룩한 턱수염까지 ─────────────────────────────────────

/** 얼굴 폭의 절반(칸). 광대까지는 넓고 턱으로 갈수록 좁아진다. */
private fun jaw(y: Int): Float = if (y < 16) 21f else 21f - 13f * ((y - 16) / 14f) * ((y - 16) / 14f)

private const val FACE_X = 30
private const val CHIN_Y = 30

private fun beard(g: Plot, p: Float, age: Float, tv: Float) {
    val skin = lerp(SkinYoung, SkinOld, age)
    val shadow = shade(skin, 0.74f)
    val line = shade(skin, 0.42f)

    g.box(0, 0, COLS, ROWS, Color(0xFF0A0C0E))
    // 목과 환자복 깃
    g.box(23, CHIN_Y, 14, 10, shadow)
    g.box(12, 36, 36, 4, Gown)
    g.box(27, 36, 6, 2, shadow)
    // 얼굴
    for (y in 0..CHIN_Y) {
        val half = jaw(y).roundToInt()
        g.box(FACE_X - half, y, half * 2, 1, skin)
        g.box(FACE_X - half, y, 2, 1, shadow)
        g.box(FACE_X + half - 2, y, 2, 1, shadow)
    }
    // 코 · 팔자주름 · 입
    g.box(28, 0, 4, 7, shadow)
    g.box(27, 6, 6, 2, lerp(skin, Color.White, 0.12f))
    g.dot(27, 8, line)
    g.dot(32, 8, line)
    listOf(25 to 9, 24 to 11, 23 to 13, 22 to 15).forEach { (x, y) ->
        g.dot(x, y, line, 0.75f)
        g.dot(COLS - 1 - x, y, line, 0.75f)
    }
    g.row(24, 35, 16, line)
    g.row(26, 33, 18, shadow)

    // 수염이 나는 자리: 콧수염, 볼과 턱선, 턱. 입술은 한동안 보이다가 덮인다.
    val density = appear(p, 0f, 0.55f)
    val gray = 0.12f + 0.4f * p
    fun whisker(x: Int, y: Int) {
        val color = if (grain(x, y, 7) < gray) GrayHair else Hair
        g.dot(x, y, color)
    }
    for (y in 9..CHIN_Y) {
        val half = jaw(y).roundToInt()
        for (x in FACE_X - half until FACE_X + half) {
            val off = abs(x - FACE_X + 0.5f)
            val moustache = y in 11..15 && off < 8f
            val cheek = y in 10..18 && off >= 12f
            val chin = y >= 19
            val lip = y in 17..18 && off < 5f
            if (y == 16 && off < 6f) continue
            if (lip && p < 0.7f) continue
            if (!(moustache || cheek || chin || lip)) continue
            if (grain(x, y) < density) whisker(x, y)
        }
    }
    // 덥수룩: 턱선 아래로 들쭉날쭉 자라고, 옆으로도 번진다.
    val growth = appear(p, 0.35f, 0.65f)
    if (growth > 0f) {
        for (x in FACE_X - 20 until FACE_X + 20) {
            val off = abs(x - FACE_X + 0.5f)
            // 그 세로줄에서 얼굴이 끝나는 높이
            val bottom = if (off >= 21f) continue else (16f + 14f * sqrt((21f - off) / 13f)).coerceAtMost(CHIN_Y.toFloat()).roundToInt()
            if (bottom < 17) continue
            val length = (growth * (5f + 6f * grain(x, 3, 11))).roundToInt()
            for (y in bottom + 1..minOf(ROWS - 1, bottom + length)) {
                if (grain(x, y, 5) < 0.12f) continue
                whisker(x, y)
            }
        }
        for (y in 12..CHIN_Y - 2) {
            val half = jaw(y).roundToInt()
            val extra = (growth * (1f + 2f * grain(y, 9, 2))).roundToInt()
            for (k in 0 until extra) {
                whisker(FACE_X - half - 1 - k, y)
                whisker(FACE_X + half + k, y)
            }
        }
    }

    tvGlow(g, tv)
}

/** TV 불빛이 화면 왼쪽에서 들어온다. */
private fun tvGlow(g: Plot, tv: Float) {
    g.box(0, 0, COLS, ROWS, TvLight, 0.04f + 0.07f * tv)
    g.box(0, 0, 18, ROWS, TvLight, 0.05f)
}
