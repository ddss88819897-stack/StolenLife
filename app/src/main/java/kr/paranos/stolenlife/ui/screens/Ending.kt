package kr.paranos.stolenlife.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import kr.paranos.stolenlife.R
import kr.paranos.stolenlife.data.GameRepository
import kr.paranos.stolenlife.ui.components.ChromaText
import kr.paranos.stolenlife.ui.components.LocalCalmScreen
import kr.paranos.stolenlife.ui.components.PixelArt
import kr.paranos.stolenlife.ui.components.emDp
import kr.paranos.stolenlife.ui.components.ems
import kr.paranos.stolenlife.ui.theme.AlertTone
import kr.paranos.stolenlife.ui.theme.Gold
import kr.paranos.stolenlife.ui.theme.Mute
import kr.paranos.stolenlife.ui.theme.Paper
import kr.paranos.stolenlife.ui.theme.StolenTheme
import kr.paranos.stolenlife.viewmodel.RaidStage
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * 엔딩 컷신: 경찰 진입에서 FIN 까지. 프롤로그(독방의 20년)와 짝을 이룬다 — 같은 60×40칸 도트 화면, 같은 눈과 손.
 *
 *   BANG        문이 터지며 열린다. 흰빛.                                      2026 · 파란여관 203호
 *   SHOUT       문간의 그림자들, 방을 훑는 손전등.
 *   CUFF        바닥에 떨어진 폰 위로 오른손이 들어오고, 손목에 수갑이 닫힌다.
 *   EYES        손전등이 눈에 맺힌다. 프롤로그에서 꺼진 안광이 남의 불빛으로 돌아왔다가, 눈이 감긴다.
 *   WINDOW      창밖, 불 꺼진 먼 섬. 화면이 그쪽으로 다가가는 동안 연도가 거꾸로 돈다.     2026 → 1998
 *   FIRE        불타는 등대. 흑백이던 화면에 이 장면에서만 색이 돌아온다.              1998 · 백로도 등대
 *   LIGHTS_OUT  불길이 잦아들고, 등불이 꺼진다.
 *   DARK        어둠 속 등대의 윤곽. 그 위로 FIN 이 뜬다.
 *
 * 장면은 뷰모델이 넘긴다(수갑부터는 마지막 독백의 줄마다 한 장면). 화면을 누르면 독백이 넘어가고 장면도 따라 넘어간다.
 * 상태바와 화면 영역만 덮고 독백 바와 하단 바는 남긴다.
 * '화면 효과 줄이기'에서는 장면마다 다 그려진 한 장만 보여 준다(불빛이 깜빡이지 않고, 움직이지 않는다).
 */

private enum class Shot { BREACH, CUFF, EYES, WINDOW, FIRE }

private fun shotOf(stage: RaidStage): Shot = when (stage) {
    RaidStage.BANG, RaidStage.SHOUT -> Shot.BREACH
    RaidStage.CUFF -> Shot.CUFF
    RaidStage.EYES -> Shot.EYES
    RaidStage.WINDOW -> Shot.WINDOW
    RaidStage.FIRE, RaidStage.LIGHTS_OUT, RaidStage.DARK -> Shot.FIRE
}

private const val THIS_YEAR = 2026
private const val FIRE_YEAR = 1998

/** 연도가 2026 에서 1998 까지 거꾸로 도는 데 걸리는 시간(초) */
private const val ROLLBACK_S = 1.5f

/** 불길이 잦아들고 등불이 꺼지기까지(초). 뷰모델의 RAID_LIGHTS_OUT_MS 보다 짧아야 한다. */
private const val DIE_S = 1.5f

/** 수갑이 닫히는 때(초). 뷰모델이 같은 때에 소리를 낸다(RAID_CUFF_SNAP_MS). */
private const val CUFF_SNAP_S = 1.0f

/** '화면 효과 줄이기': 장면이 시작한 지 오래된 것으로 쳐서 다 그려진 모습만 보인다. */
private const val STILL = 60f

@Composable
fun EndingCutscene(stage: RaidStage, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val type = StolenTheme.type
    val calm = LocalCalmScreen.current
    val script = GameRepository.ending

    // 컷신 시계(초). 그릴 때만 읽으므로 매 프레임 다시 짜이지 않는다.
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(calm) {
        if (calm) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { clock.floatValue = (it - start) / 1_000_000_000f }
    }
    // 장면마다 시작한 시각
    val began = remember { mutableStateMapOf<RaidStage, Float>() }
    LaunchedEffect(stage) { if (stage !in began) began[stage] = clock.floatValue }
    fun since(at: RaidStage): Float = if (calm) STILL else began[at]?.let { (clock.floatValue - it).coerceAtLeast(0f) } ?: 0f

    val shot = shotOf(stage)

    @Composable
    fun shown(of: Shot, ms: Int): Float =
        animateFloatAsState(if (shot == of) 1f else 0f, if (calm) snap() else tween(ms), label = "shot").value

    val breach = shown(Shot.BREACH, 140)
    val cuff = shown(Shot.CUFF, 160)
    val eyes = shown(Shot.EYES, 380)
    val window = shown(Shot.WINDOW, 420)
    val fire = shown(Shot.FIRE, 520)

    // 머리글: 프롤로그에서 2006 → 2026 으로 올라간 연도가 여기서 1998 로 되감긴다.
    val year by remember(stage, calm) {
        derivedStateOf {
            when {
                stage < RaidStage.WINDOW -> THIS_YEAR
                stage == RaidStage.WINDOW -> {
                    val p = (since(RaidStage.WINDOW) / ROLLBACK_S).coerceIn(0f, 1f)
                    THIS_YEAR - (p * p * (THIS_YEAR - FIRE_YEAR)).roundToInt()
                }
                else -> FIRE_YEAR
            }
        }
    }
    val header by animateFloatAsState(
        targetValue = if (stage >= RaidStage.LIGHTS_OUT) 0f else 1f,
        animationSpec = if (calm) snap() else tween(500, delayMillis = (DIE_S * 0.8f * 1000).toInt()),
        label = "endingHeader",
    )
    val place by animateFloatAsState(if (stage == RaidStage.WINDOW) 0f else 1f, if (calm) snap() else tween(300), label = "endingPlace")

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap),
    ) {
        Column(Modifier.fillMaxWidth().align(BiasAlignment(0f, -0.3f))) {
            Column(Modifier.padding(start = emDp(1.2f), bottom = emDp(.8f)).alpha(header)) {
                BasicText(
                    text = year.toString(),
                    style = type.keypad.copy(fontSize = ems(1.6f), letterSpacing = 0.12.em, color = Gold),
                )
                BasicText(
                    text = stringResource(if (stage < RaidStage.FIRE) R.string.ending_room else R.string.ending_lighthouse),
                    style = type.ui.copy(fontSize = ems(.66f), letterSpacing = 0.16.em, color = Mute),
                    modifier = Modifier.alpha(place),
                )
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(COLS.toFloat() / ROWS)
                    .clipToBounds(),
            ) {
                val cell = size.width / COLS
                val now = clock.floatValue
                val siren = if (calm) 0 else (now * 2.4f).toInt() % 2
                if (breach > 0f) {
                    val crowd = if (stage >= RaidStage.SHOUT) since(RaidStage.SHOUT) else null
                    breach(Plot(this, cell, breach), since(RaidStage.BANG), crowd, now, siren)
                }
                if (cuff > 0f) cuffed(Plot(this, cell, cuff), since(RaidStage.CUFF))
                // '화면 효과 줄이기'에서는 감기기 전, 불빛이 맺힌 눈을 보여 준다.
                if (eyes > 0f) gaze(Plot(this, cell, eyes), if (calm) GAZE_STILL_S else since(RaidStage.EYES), now, siren)
                if (window > 0f) harbor(Plot(this, cell, window), since(RaidStage.WINDOW), now, siren)
                if (fire > 0f) {
                    val dying = when {
                        stage == RaidStage.DARK -> 1f
                        stage == RaidStage.LIGHTS_OUT -> (since(RaidStage.LIGHTS_OUT) / DIE_S).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    blaze(Plot(this, cell, fire), now, dying)
                }
            }
            // 그림 아래의 글: 쾅 — 외침 — (수갑이 닫힌 뒤) 지문. 높이를 잡아 두어 그림이 오르내리지 않는다.
            Column(Modifier.fillMaxWidth().height(emDp(9f)).padding(top = emDp(1f))) {
                when (stage) {
                    RaidStage.BANG, RaidStage.SHOUT -> {
                        ChromaText(
                            text = script.raidBang,
                            style = type.chapterTitle.copy(fontSize = ems(3f), lineHeight = ems(3.6f), color = Paper, textAlign = TextAlign.Center),
                            spread = 2f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (stage == RaidStage.SHOUT) {
                            BasicText(
                                text = script.raidShout,
                                style = type.ui.copy(fontSize = ems(1f), lineHeight = ems(1.7f), color = AlertTone.RaidShout, textAlign = TextAlign.Center),
                                modifier = Modifier.fillMaxWidth().padding(top = emDp(.6f), start = emDp(1.2f), end = emDp(1.2f)),
                            )
                        }
                    }

                    RaidStage.CUFF -> {
                        // 그림이 먼저 말하고, 지문은 수갑이 닫힌 뒤에 작게 따라온다.
                        var cue by remember { mutableStateOf(calm) }
                        LaunchedEffect(Unit) { cue = true }
                        val caption by animateFloatAsState(
                            targetValue = if (cue) 1f else 0f,
                            animationSpec = if (calm) snap() else tween(500, delayMillis = ((CUFF_SNAP_S + 0.35f) * 1000).toInt()),
                            label = "cuffCaption",
                        )
                        BasicText(
                            text = script.raidAftermath,
                            style = type.ui.copy(fontSize = ems(.8f), lineHeight = ems(1.35f), color = AlertTone.RaidShout, textAlign = TextAlign.Center),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = emDp(1.6f))
                                .alpha(caption * 0.78f),
                        )
                    }

                    else -> Unit
                }
            }
        }
    }
}

// ── 그리기 도구 ───────────────────────────────────────────────────────────────

/** 0 → 1 로 부드럽게(양 끝에서 느리게). */
private fun ease(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private val RoomDark = Color(0xFF0C1014)
private val RoomStripe = Color(0xFF10151B)
private val RoomFloor = Color(0xFF07090B)
private val Baseboard = Color(0xFF1A1410)
private val WindowFrame = Color(0xFF23262A)
private val NightSky = Color(0xFF0A1430)
private val DoorFrame = Color(0xFF1C130C)
private val DoorWood = Color(0xFF3A2416)
private val DoorPanel = Color(0xFF2E1C11)
private val DoorEdge = Color(0xFF6A4A2E)
private val Silhouette = Color(0xFF050607)
private val TorchLight = Color(0xFFFFF6DA)
private val TorchWarm = Color(0xFFE8D9A8)
private val SirenRed = Color(0xFFC8423A)
private val SirenBlue = Color(0xFF3C63C8)

// ── 진입: 문이 터지고, 문간에 그림자들이 선다 ────────────────────────────────────

private const val DOOR_LEFT = 25
private const val DOOR_WIDTH = 16
private const val DOOR_CENTER = 33f

/** 문짝에서 튄 나무 조각이 날아가는 방향(칸/초의 비율) */
private val SPLINTERS = listOf(-0.9f to -0.5f, -0.6f to -0.8f, -1.1f to -0.2f, -0.4f to -0.3f, -0.8f to 0.1f, -1.3f to -0.6f)

/**
 * [opened] 문이 터진 뒤 흐른 시간(초). [crowd] 가 있으면 진입한 뒤다(문간에 사람이 서고, 화면이 한 걸음 다가간다).
 */
private fun breach(canvas: Plot, opened: Float, crowd: Float?, now: Float, siren: Int) {
    val push = if (crowd == null) 1f else 1f + 0.3f * ease(crowd / 0.25f)
    val g = if (push == 1f) canvas else canvas.zoomed(push, DOOR_CENTER * (1f - push), 19f * (1f - push))
    val open = (opened / 0.16f).coerceIn(0f, 1f)
    val sirenColor = if (siren == 0) SirenRed else SirenBlue

    g.box(0, 0, COLS, ROWS, RoomDark)
    for (x in 0 until COLS step 6) g.box(x, 0, 3, 32, RoomStripe)
    g.box(0, 32, COLS, 1, Baseboard)
    g.box(0, 33, COLS, 7, RoomFloor)

    // 창: 항구의 경광등이 번갈아 물들고, 벽에도 번진다.
    g.box(3, 6, 13, 14, WindowFrame)
    g.box(4, 7, 11, 12, NightSky)
    g.box(4, 7, 11, 12, sirenColor, 0.45f)
    g.box(9, 7, 1, 12, WindowFrame)
    g.box(4, 12, 11, 1, WindowFrame)
    g.box(0, 2, 20, 24, sirenColor, 0.07f)

    // 문틀과 문간의 빛
    g.box(DOOR_LEFT - 2, 3, DOOR_WIDTH + 4, 30, DoorFrame)
    g.box(DOOR_LEFT, 5, DOOR_WIDTH, 28, TorchLight, open)
    g.box(DOOR_LEFT - 8, 0, DOOR_WIDTH + 16, 33, TorchWarm, 0.07f * open)
    // 바닥으로 쏟아지는 빛(아래로 갈수록 퍼지고 옅어진다)
    for (y in 33 until ROWS) {
        val spread = (y - 33) * 1.7f
        g.box(DOOR_LEFT - spread, y.toFloat(), DOOR_WIDTH + spread * 2f, 1f, TorchLight, 0.5f * open * (1f - (y - 33) / 10f))
    }

    // 문간의 사람들: 뒤에 한 명, 앞에 한 명. 앞사람의 손전등은 방을 훑고, 뒷사람의 것은 이쪽을 겨눈다.
    if (crowd != null) {
        val step = if (crowd >= 0.3f) 0 else 1
        BEHIND.forEach { (x, y, w, h) -> g.box(x, y + step, w, h, Silhouette) }
        FRONT.forEach { (x, y, w, h) -> g.box(x, y, w, h, Silhouette) }
        g.box(20, 16, 2, 2, Color.White)
        beam(g, 20f, 17f, -1f, 0.25f + 0.4f * sin(now * 2.1f), 12, 0.8f, 0.26f)
        // 겨눈 손전등: 빛이 똑바로 올 때마다 눈이 부시다.
        val glare = if (now == 0f) 0.25f else maxOf(0f, sin(now * 2.6f + 0.6f)).pow(4)
        g.ellipse(38f, 21f, 2.5f + 4.5f * glare, 2f + 3f * glare, TorchLight, 0.2f + 0.25f * glare)
        g.ellipse(38f, 21f, 1.2f + 1.6f * glare, 1.2f + 1.2f * glare, Color.White, 0.9f)
        beam(g, 39f, 22f, 1f, 0.5f, 7, 0.9f, 0.1f + 0.12f * glare)
        canvas.box(0, 0, COLS, ROWS, Color.White, 0.16f * glare)
    }

    // 문짝: 경첩 쪽으로 젖혀져 좁은 판으로 남는다.
    val leaf = (DOOR_WIDTH * (1f - open)).roundToInt().coerceAtLeast(2)
    g.box(DOOR_LEFT, 5, leaf, 28, DoorWood)
    if (leaf > 8) {
        g.box(DOOR_LEFT + 3, 8, leaf - 6, 9, DoorPanel)
        g.box(DOOR_LEFT + 3, 20, leaf - 6, 10, DoorPanel)
    }
    g.column(DOOR_LEFT + leaf - 1, 5, 32, DoorEdge)

    // 튀는 나무 조각
    if (opened < 0.9f) {
        SPLINTERS.forEachIndexed { index, (vx, vy) ->
            val x = DOOR_LEFT + DOOR_WIDTH - 1 + vx * opened * 30f
            val y = 20f + vy * opened * 30f + 40f * opened * opened
            g.box(x, y, 1f + index % 2, 1f, DoorEdge, 1f - opened / 0.9f)
        }
    }
    // 터지는 순간의 흰빛
    canvas.box(0, 0, COLS, ROWS, Color.White, (1f - opened / 0.22f).coerceIn(0f, 1f) * 0.9f)
}

/**
 * 문간의 사람 그림자(칸 단위의 x, y, 폭, 높이): 모자 · 챙 · 머리 · 목 · 어깨 · 몸통 · 두 다리. 다리 사이와 두 사람 사이로 빛이 샌다.
 * 앞사람은 방 안으로 한 발 들어와 왼팔을 뻗고 있고, 뒷사람은 복도에 있어 더 작다.
 */
private val FRONT = listOf(
    listOf(27, 8, 6, 2), listOf(26, 10, 8, 1), listOf(28, 11, 4, 3), listOf(29, 14, 2, 1),
    listOf(25, 15, 10, 2), listOf(26, 17, 8, 8), listOf(26, 25, 3, 8), listOf(31, 25, 3, 8),
    listOf(21, 16, 4, 2),
)
private val BEHIND = listOf(
    listOf(36, 12, 3, 1), listOf(35, 13, 5, 1), listOf(36, 14, 3, 2), listOf(37, 16, 1, 1),
    listOf(34, 17, 7, 2), listOf(35, 19, 5, 7), listOf(35, 26, 2, 7), listOf(38, 26, 2, 7),
)

/**
 * 손전등 빛줄기. ([x], [y]) 에서 [dir](-1 왼쪽 · 1 오른쪽)으로 뻗으며 세로로 퍼진다.
 * 그라데이션 대신 폭 2칸의 조각을 이어 붙이고, 멀수록 옅게 한다. [slope] 는 한 조각마다 내려가는 칸.
 */
private fun beam(g: Plot, x: Float, y: Float, dir: Float, slope: Float, steps: Int, spread: Float, strength: Float) {
    for (i in 1..steps) {
        val left = if (dir < 0f) x - i * 2f else x + (i - 1) * 2f
        val half = 1f + i * spread
        g.box(left, y + slope * i * 2f - half, 2f, half * 2f, TorchLight, strength * (1f - i / (steps + 1f)))
    }
}

// ── 수갑: 떨어진 폰 위로 오른손 ─────────────────────────────────────────────────

private val FloorWood = Color(0xFF2E2218)
private val FloorSeam = Color(0xFF1F1610)
private val PhoneBody = Color(0xFF14181A)
private val PhoneLit = Color(0xFF4C6455)
private val PhoneBar = Color(0xFF2A3830)
private val PhoneBubble = Color(0xFF31423A)
private val PhoneLast = Color(0xFF8FA394)
private val Jacket = Color(0xFF23272B)
private val CuffMetal = Color(0xFFB9B4A2)

private const val CUFF_X = 19.6f
private const val CUFF_WIDTH = 3.2f
private const val CUFF_TOP = 4.1f
private const val CUFF_MIDDLE = 8.5f
private const val CUFF_BOTTOM = 12.9f

/** [p] 장면이 시작한 뒤 흐른 시간(초). 손이 들어오고(0.25~0.75) → 수갑이 보이고(0.85) → 닫힌다([CUFF_SNAP_S]). */
private fun cuffed(g: Plot, p: Float) {
    val arrive = ease((p - 0.25f) / 0.5f)
    val shown = appear(p, 0.85f, 0.1f)
    val jaws = ((p - CUFF_SNAP_S) / 0.09f).coerceIn(0f, 1f)
    val glint = if (p < CUFF_SNAP_S + 0.09f) 0f else (1f - (p - CUFF_SNAP_S - 0.09f) / 0.5f).coerceIn(0f, 1f)

    // 마룻바닥과 손전등 빛웅덩이
    g.box(0, 0, COLS, ROWS, FloorWood)
    for (y in 7 until ROWS step 8) g.box(0, y, COLS, 1, FloorSeam)
    listOf(14 to 0, 40 to 0, 26 to 8, 52 to 8, 8 to 16, 34 to 16, 20 to 24, 46 to 24, 12 to 32, 38 to 32).forEach { (x, y) -> g.box(x, y, 1, 7, FloorSeam) }
    g.ellipse(30f, 20f, 28f, 18f, TorchWarm, 0.07f)
    g.ellipse(30f, 20f, 20f, 13f, TorchWarm, 0.08f)
    g.ellipse(30f, 20f, 12f, 8f, TorchWarm, 0.08f)

    // 떨어진 폰: 화면은 아직 켜져 있다. 금이 갔고, 마지막 메시지 한 줄이 가장 밝다.
    g.box(5, 3, 20, 35, Color.Black, 0.4f)
    g.box(4, 2, 19, 34, PhoneBody)
    g.box(5, 4, 17, 29, PhoneLit)
    g.box(5, 4, 17, 2, PhoneBar)
    listOf(8 to 9, 12 to 11, 16 to 7, 20 to 12, 24 to 9).forEach { (y, width) -> g.box(6, y, width, 2, PhoneBubble) }
    g.box(6, 28, 13, 3, PhoneLast)
    listOf(20 to 5, 19 to 6, 18 to 7, 18 to 8, 17 to 9, 16 to 9, 15 to 10, 19 to 8, 20 to 9).forEach { (x, y) -> g.dot(x, y, Color.Black, 0.55f) }
    g.box(11, 34, 5, 1, PhoneBar)
    g.box(2, 0, 23, 38, PhoneLit, 0.07f)

    // 오른손: 프롤로그의 그 손. 오른쪽에서 들어와 화면 위에 그림자를 떨군다.
    val h = g.zoomed(1.25f, 9f + (1f - arrive) * 52f, 9f)
    // 프롤로그보다 왼쪽에 놓이므로 소매를 화면 밖까지 늘인다.
    paintHand(h, lerp(SkinOld, TorchLight, 0.14f), 1f, Jacket, shadowX = 1.3f, shadowY = 1.5f, shadowAlpha = 0.5f, sleeveLength = 40)

    // 수갑: 손목을 가로지르는 띠가 위아래에서 맞물리고, 닫히는 순간 번쩍인다.
    if (shown > 0f) {
        val gap = (1f - jaws) * 3.2f
        val metal = lerp(CuffMetal, Color.White, glint)
        h.box(CUFF_X, CUFF_TOP - gap, CUFF_WIDTH, CUFF_MIDDLE - CUFF_TOP, metal, shown)
        h.box(CUFF_X, CUFF_MIDDLE + gap, CUFF_WIDTH, CUFF_BOTTOM - CUFF_MIDDLE, metal, shown)
        h.box(CUFF_X + 0.5f, CUFF_TOP - gap, 0.6f, CUFF_MIDDLE - CUFF_TOP, Color.White, 0.35f * shown)
        h.box(CUFF_X + 0.5f, CUFF_MIDDLE + gap, 0.6f, CUFF_BOTTOM - CUFF_MIDDLE, Color.White, 0.35f * shown)
        if (jaws >= 1f) {
            // 맞물린 이음매와 열쇠 구멍
            h.box(CUFF_X, CUFF_MIDDLE - 0.2f, CUFF_WIDTH, 0.4f, Color.Black, 0.8f)
            h.box(CUFF_X + 1.3f, CUFF_MIDDLE + 1.4f, 0.8f, 1f, Color.Black, 0.8f)
        }
        // 사슬: 고리가 가로 · 세로로 번갈아 물리며 오른쪽 아래로 이어진다.
        repeat(7) { link ->
            val x = CUFF_X + CUFF_WIDTH + 0.2f + link * 1.5f
            val y = CUFF_BOTTOM - 0.6f + link * 1.2f + gap
            if (link % 2 == 0) h.box(x, y, 1.8f, 0.9f, metal, shown) else h.box(x + 0.4f, y - 0.4f, 0.9f, 1.8f, metal, shown)
        }
        if (glint > 0f) {
            h.box(CUFF_X + 1.1f, CUFF_TOP - 3f, 1f, 2.4f, Color.White, glint)
            h.box(CUFF_X - 0.4f, CUFF_TOP - 2.2f, 4f, 0.8f, Color.White, glint)
        }
    }

    // 빛 바깥은 어둡다.
    g.box(0, 0, COLS, 3, Color.Black, 0.4f)
    g.box(0, 37, COLS, 3, Color.Black, 0.4f)
    g.box(54, 0, 6, ROWS, Color.Black, 0.25f)
}

// ── 눈: 남의 불빛이 맺혔다가, 감긴다 ─────────────────────────────────────────────

/** 눈이 감기기 시작하는 때(초) */
private const val GAZE_CLOSE_S = 3.0f
private const val GAZE_STILL_S = 1.5f

private fun gaze(g: Plot, p: Float, now: Float, siren: Int) {
    val closing = ease((p - GAZE_CLOSE_S) / 1.3f)
    val torch = appear(p, 0.35f, 0.08f) * (1f - closing)
    val flicker = if (now == 0f) 1f else 0.8f + 0.2f * grain((now * 14f).toInt(), 3)
    // 프롤로그의 마지막 얼굴 그대로(2026년): 탁한 흰자, 처진 눈꺼풀, 주름.
    paintEyes(g, p = 1f, age = 1f, open = 2.7f - 2.2f * closing) { cx ->
        // 프롤로그에서 꺼진 안광 자리에 손전등이 맺힌다.
        g.box(cx - 2, 17, 3, 2, Color.White, torch * flicker)
        g.dot(cx + 2, 20, Color.White, torch * 0.5f)
    }
    // 손전등은 오른쪽에서 온다: 그쪽 얼굴이 하얗게 날아가고 반대쪽은 그늘진다.
    val lit = appear(p, 0.3f, 0.1f)
    g.ellipse(62f, 19f, 42f, 34f, TorchLight, 0.07f * lit)
    g.ellipse(62f, 19f, 30f, 26f, TorchLight, 0.07f * lit)
    g.ellipse(62f, 19f, 18f, 17f, TorchLight, 0.08f * lit)
    g.ellipse(-2f, 19f, 20f, 30f, Color.Black, 0.16f)
    g.ellipse(-2f, 19f, 11f, 24f, Color.Black, 0.16f)
    g.box(0, 0, COLS, ROWS, if (siren == 0) SirenRed else SirenBlue, 0.1f)
    // 눈이 감기면 화면도 가라앉는다.
    g.box(0, 0, COLS, ROWS, Color.Black, 0.6f * closing)
}

// ── 창밖: 불 꺼진 먼 섬 ─────────────────────────────────────────────────────────

// 이 장면은 흑백으로 보인다. 하늘 · 바다 · 섬이 밝기로 갈리게 골랐다.
private val SkyHigh = Color(0xFF1B2540)
private val SkyLow = Color(0xFF2A3654)
private val Sea = Color(0xFF111A2E)
private val SeaNear = Color(0xFF0A1020)
private val Horizon = Color(0xFF080C16)
private val Isle = Color(0xFF04060B)
private val Star = Color(0xFF9FB3D1)
private val Moon = Color(0xFFD8DCE8)
private val HarborLamp = Color(0xFFE2BE6A)
private val Pier = Color(0xFF03050A)

private const val ISLE_X = 41f
private const val ISLE_Y = 12f
private const val HARBOR_ZOOM = 3f

private val STARS = listOf(6 to 5, 12 to 9, 18 to 4, 24 to 11, 33 to 6, 37 to 10, 44 to 5, 47 to 9, 54 to 12, 36 to 13, 46 to 12, 40 to 7, 52 to 6, 21 to 14)

/** [p] 장면이 시작한 뒤 흐른 시간(초). 창살을 지나 수평선의 섬으로 다가간다. */
private fun harbor(canvas: Plot, p: Float, now: Float, siren: Int) {
    val near = ease(p / 1.7f)
    val zoom = HARBOR_ZOOM.pow(near)
    // 화면 한가운데에 놓일 자리: 창 가운데 → 섬
    val cx = 30f + (ISLE_X - 30f) * near
    val cy = 20f + (ISLE_Y - 20f) * near
    val g = canvas.zoomed(zoom, 30f - cx * zoom, 20f - cy * zoom)
    val sirenColor = if (siren == 0) SirenRed else SirenBlue
    val twinkle = (now * 3f).toInt()

    g.box(0, 0, COLS, 17, SkyHigh)
    g.box(0, 11, COLS, 6, SkyLow)
    g.box(0, 17, COLS, 23, Sea)
    g.box(0, 17, COLS, 1, Horizon)
    // 별은 다가가도 커지지 않는다(멀리 있으므로). 자리만 벌어진다.
    STARS.forEach { (x, y) ->
        canvas.box(30f + (x - cx) * zoom, 20f + (y - cy) * zoom, 1f, 1f, Star, 0.55f + 0.45f * grain(x + twinkle, y))
    }
    // 초승달과 물에 진 달빛
    g.box(51, 4, 3, 1, Moon)
    g.box(50, 5, 2, 3, Moon)
    g.box(51, 8, 3, 1, Moon)
    listOf(19 to 3, 21 to 5, 24 to 4).forEach { (y, width) -> g.box(52 - width / 2, y, width, 1, Moon, 0.16f) }

    // 수평선의 섬과 등대. 오늘 밤은 불이 꺼져 있다.
    g.box(35, 16, 13, 1, Isle)
    g.box(37, 15, 9, 1, Isle)
    // 지붕 · 등롱 · 난간 · 몸통. 다 다가가면 다음 장면의 불타는 등대와 같은 자리, 비슷한 크기가 된다.
    g.dot(41, 8, Isle)
    g.box(40, 9, 3, 1, Isle)
    g.box(39, 10, 5, 1, Isle)
    g.box(40, 11, 3, 4, Isle)

    // 항구: 방파제의 가로등과 경찰차 두 대
    g.box(0, 31, COLS, 3, Pier)
    g.box(0, 34, COLS, 6, SeaNear)
    for (x in 4 until 58 step 7) {
        g.dot(x, 30, HarborLamp)
        g.box(x, 34, 1, 2, HarborLamp, 0.4f)
        g.dot(x, 37, HarborLamp, 0.2f)
    }
    listOf(11, 19).forEach { x ->
        g.box(x, 29, 5, 2, Pier)
        g.dot(x + 1, 28, if (siren == 0) SirenRed else SirenBlue)
        g.dot(x + 3, 28, if (siren == 0) SirenBlue else SirenRed)
    }
    g.box(5, 23, 26, 9, sirenColor, 0.1f)
    g.box(8, 34, 18, 4, sirenColor, 0.12f)

    // 창틀과 창살, 유리에 비친 방 불빛
    g.box(0, 0, COLS, 3, WindowFrame)
    g.box(0, 37, COLS, 3, WindowFrame)
    g.box(0, 0, 3, ROWS, WindowFrame)
    g.box(57, 0, 3, ROWS, WindowFrame)
    g.box(29, 0, 2, ROWS, WindowFrame)
    g.box(0, 20, COLS, 2, WindowFrame)
    g.box(6, 5, 1, 9, Color.White, 0.06f)
    g.box(8, 4, 1, 6, Color.White, 0.04f)
}

// ── 1998년: 불타는 등대, 그리고 꺼지는 등불 ───────────────────────────────────────

private val FireSky = Color(0xFF070A12)
private val FireSea = Color(0xFF05080F)
private val Rock = Color(0xFF030405)
private val FlameCore = Color(0xFFFFF0B0)
private val FlameMid = Color(0xFFF09A30)
private val FlameTip = Color(0xFFC0402A)
private val Smoke = Color(0xFF2A2624)
private val LampLit = Color(0xFFFFE9A8)
private val LampOut = Color(0xFF2A251B)
private val TowerWhite = Color(0xFFAEB8B1)
private val TowerRed = Color(0xFF8C2D2D)
private val TowerDark = Color(0xFF1A1D1C)

private const val TOWER_X = 22
private const val TOWER_Y = 8
private const val LAMP_X = 30f
private const val LAMP_Y = 10f

/**
 * 부팅 화면에 서 있던 그 등대(8×12칸 도트를 두 배로)가 탄다.
 * [dying] 0 = 한창 타는 중 → 1 = 불길이 잦아들고 등불까지 꺼진 뒤. 등불은 끝까지 켜져 있다가 마지막에 한 번에 꺼진다.
 */
private fun blaze(g: Plot, now: Float, dying: Float) {
    val fire = 1f - ease(dying / 0.7f)
    val lamp = dying < 0.82f
    val after = ((dying - 0.82f) / 0.18f).coerceIn(0f, 1f)
    val step = (now * 9f).toInt()

    g.box(0, 0, COLS, ROWS, FireSky)
    // 불빛이 밤하늘과 바위에 둥글게 번진다(계단식 세 겹).
    g.ellipse(30f, 22f, 30f, 20f, FlameMid, 0.035f * fire)
    g.ellipse(30f, 22f, 21f, 15f, FlameMid, 0.045f * fire)
    g.ellipse(30f, 20f, 12f, 11f, FlameMid, 0.06f * fire)
    STARS.forEach { (x, y) -> g.dot(x, y / 2 + 1, Star, 0.45f - 0.25f * fire) }
    g.box(0, 35, COLS, 5, FireSea)
    // 물에 비친 불
    for (y in 35 until ROWS) {
        val width = 3 + (grain(y, step, 4) * 5f).toInt()
        val x = 30 - width / 2 + ((grain(y, step, 5) - 0.5f) * 16f).roundToInt()
        g.box(x, y, width, 1, FlameMid, 0.4f * fire)
    }
    // 바위섬
    g.box(12, 34, 36, 2, Rock)
    g.box(16, 33, 28, 1, Rock)
    g.box(20, 32, 20, 1, Rock)
    g.box(20, 32, 20, 1, FlameMid, 0.22f * fire)

    // 등불의 빛줄기: 양쪽으로 뻗은 두 가닥이 번갈아 밝아진다(도는 것처럼 보인다).
    if (lamp) {
        val turn = if (now == 0f) 0.5f else 0.5f + 0.5f * sin(now * 1.1f)
        for (i in 1..14) {
            val half = 0.5f + i * 0.35f
            val far = 1f - i / 15f
            g.box(LAMP_X - 2f - i * 2f, LAMP_Y - half, 2f, half * 2f, LampLit, 0.08f * far * turn)
            g.box(LAMP_X + i * 2f, LAMP_Y - half, 2f, half * 2f, LampLit, 0.08f * far * (1f - turn))
        }
    }

    // 등대: 불빛을 받는 쪽은 주황빛이 돌고, 불이 꺼지면 윤곽만 남는다.
    val bright = (0.34f + 0.3f * fire) * (1f - 0.55f * after)
    PixelArt.LIGHT_SPRITE.forEachIndexed { row, line ->
        line.forEachIndexed { col, ch ->
            val base = when (ch) {
                'y' -> if (lamp) LampLit else LampOut
                'w' -> TowerWhite
                'r' -> TowerRed
                'k' -> TowerDark
                else -> return@forEachIndexed
            }
            val color = if (ch == 'y' && lamp) base else shade(lerp(base, FlameMid, 0.3f * fire), if (col >= 5) bright * 0.75f else bright)
            g.box(TOWER_X + col * 2, TOWER_Y + row * 2, 2, 2, color)
        }
    }
    // 그을음
    for (y in 14 until 30) for (x in 26 until 34) if (grain(x, y, 21) < 0.1f) g.dot(x, y, Color.Black, 0.45f)
    if (lamp) g.ellipse(LAMP_X, LAMP_Y, 5f, 3.5f, LampLit, 0.16f)

    if (fire > 0f) {
        // 연기: 꼭대기에서 왼쪽 위로 흘러간다.
        for (i in 0 until 26) {
            val rise = (now * 3.5f + i * 1.7f) % 14f
            val x = 29f - rise * 1.6f + (grain(i, 7) - 0.5f) * 5f
            val y = 6f - rise * 0.45f + (grain(i, 9) - 0.5f) * 3f
            g.box(x, y, 2f + rise * 0.15f, 1.5f + rise * 0.1f, Smoke, 0.4f * fire * (1f - rise / 14f))
        }
        // 등롱을 삼킨 불
        for (x in 24..35) flame(g, x, 13, 6f + 5f * (1f - abs(x - 29.5f) / 6f), fire, step)
        // 창으로 내뿜는 불, 문간의 불, 바위에 떨어진 불씨
        flame(g, 25, 19, 4f, fire, step)
        flame(g, 24, 20, 3f, fire, step)
        flame(g, 34, 23, 4f, fire, step)
        flame(g, 35, 24, 3f, fire, step)
        for (x in 27..32) flame(g, x, 31, 3f + (x % 2) * 2f, fire, step)
        flame(g, 18, 32, 2f, fire, step)
        flame(g, 41, 32, 2f, fire, step)
        // 날리는 불티
        for (i in 0 until 12) {
            val life = (now * (0.35f + 0.25f * grain(i, 1)) + grain(i, 2)) % 1f
            val x = 30f + (grain(i, 3) - 0.5f) * 16f + sin(now * 2f + i) * 1.2f + life * (grain(i, 4) - 0.7f) * 10f
            g.box(x, 14f - life * 16f, 1f, 1f, FlameMid, fire * (1f - life))
        }
    }
    // 등불이 꺼진 뒤: 하늘과 바다도 가라앉는다.
    g.box(0, 0, COLS, ROWS, Color.Black, 0.35f * after)
}

/** 한 칸 폭의 불꽃. 아래는 희고 위로 갈수록 붉다. 높이가 [step] 마다 들쭉날쭉 바뀐다. */
private fun flame(g: Plot, x: Int, base: Int, height: Float, fire: Float, step: Int) {
    val tall = (height * fire * (0.55f + 0.45f * grain(x, step, base))).roundToInt()
    for (i in 0 until tall) {
        val k = i / maxOf(1f, tall - 1f)
        g.dot(x, base - i, if (k < 0.3f) FlameCore else if (k < 0.65f) FlameMid else FlameTip, if (k > 0.85f) 0.7f else 1f)
    }
}
