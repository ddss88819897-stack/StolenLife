package kr.paranos.stolenlife.ui.screens

import kr.paranos.stolenlife.ui.components.PixelArt
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import kr.paranos.stolenlife.ui.components.LocalCalmScreen
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kr.paranos.stolenlife.R
import kr.paranos.stolenlife.data.GameRepository
import kr.paranos.stolenlife.ui.components.ChromaText
import kr.paranos.stolenlife.ui.components.RetroButton
import kr.paranos.stolenlife.ui.components.emDp
import kr.paranos.stolenlife.ui.components.ems
import kr.paranos.stolenlife.ui.theme.AlertTone
import kr.paranos.stolenlife.ui.theme.BootTone
import kr.paranos.stolenlife.ui.theme.Gold
import kr.paranos.stolenlife.ui.theme.Paper
import kr.paranos.stolenlife.ui.theme.StolenTheme
import kr.paranos.stolenlife.viewmodel.BootInfo
import kr.paranos.stolenlife.viewmodel.RaidStage

/**
 * 부팅 화면. BIOS 로그가 한 줄씩 찍히고, 다 찍히면 등대에 불이 들어와 빛줄기가 돌기 시작한다.
 * 등대는 상태바 · 앱 아이콘과 같은 도트 그림이다(이 게임에서 '지켜보는 것'의 표식).
 * 제목과 버튼은 처음부터 떠 있다 — 이어하기를 누르려는 사람을 연출이 기다리게 하지 않는다.
 */
@Composable
fun BootScreen(boot: BootInfo, onNew: () -> Unit, onContinue: () -> Unit, modifier: Modifier = Modifier) {
    val type = StolenTheme.type
    val calm = LocalCalmScreen.current
    val lines = stringResource(R.string.boot_bios).split('\n')
    var typed by remember { mutableIntStateOf(if (calm) lines.size else 0) }
    LaunchedEffect(lines.size) {
        while (typed < lines.size) {
            delay(BOOT_LINE_MS)
            typed++
        }
    }
    val lit by animateFloatAsState(if (typed >= lines.size) 1f else 0f, tween(700), label = "lamp")
    Column(
        modifier
            .fillMaxSize()
            .background(BootTone.Surface)
            .padding(horizontal = emDp(1.3f), vertical = emDp(1.5f)),
    ) {
        // 아직 안 찍힌 줄은 투명하게 자리를 지킨다.
        BasicText(
            text = buildAnnotatedString {
                lines.forEachIndexed { index, line ->
                    if (index > 0) append('\n')
                    if (index < typed) append(line) else withStyle(SpanStyle(color = Color.Transparent)) { append(line) }
                }
            },
            style = type.terminal.copy(fontSize = ems(.8f), lineHeight = ems(.8f * 1.75f), color = BootTone.Text),
        )
        BootLighthouse(lit, calm, Modifier.weight(1f).fillMaxWidth())
        BasicText(
            text = stringResource(R.string.boot_title),
            style = type.chapterTitle.copy(fontSize = ems(2.5f), lineHeight = ems(3f), color = Paper, textAlign = TextAlign.Center),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = emDp(.8f), bottom = emDp(.2f)),
        )
        BasicText(
            text = stringResource(R.string.boot_subtitle),
            style = type.ui.copy(fontSize = ems(.61f), letterSpacing = 0.5.em, color = Gold, textAlign = TextAlign.Center),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = emDp(.3f), bottom = emDp(1.7f)),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = emDp(1.4f)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(emDp(.5f)),
        ) {
            RetroButton(stringResource(R.string.boot_new), onNew, Modifier.widthIn(min = emDp(10f)))
            if (boot.canContinue) RetroButton(stringResource(R.string.boot_continue), onContinue, Modifier.widthIn(min = emDp(10f)))
        }
        BasicText(
            text = stringResource(R.string.boot_foot),
            style = type.ui.copy(fontSize = ems(.61f), lineHeight = ems(1.1f), color = BootTone.Foot, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private const val BOOT_LINE_MS = 230L
private const val BEAM_TURN_MS = 9_000
private const val LIGHTHOUSE_CELL_DP = 13

/**
 * 부팅 화면의 등대. 도트 등대(8×12칸)를 크게 세우고, 등불에서 나온 빛줄기 두 가닥이 천천히 돈다.
 * 빛은 그라데이션 대신 폭이 다른 삼각형 두 겹으로 그린다. [lit] 0 → 1 로 불이 들어온다.
 */
@Composable
private fun BootLighthouse(lit: Float, calm: Boolean, modifier: Modifier = Modifier) {
    val turn = rememberInfiniteTransition(label = "beam")
    val spin by turn.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(BEAM_TURN_MS, easing = LinearEasing)),
        label = "beamAngle",
    )
    val angle = if (calm) -24f else spin
    val sprite = PixelArt.beacon()
    Canvas(modifier) {
        val cell = LIGHTHOUSE_CELL_DP.dp.toPx()
        val towerW = sprite.width * cell
        val towerH = sprite.height * cell
        val left = (size.width - towerW) / 2f
        val top = size.height - towerH - cell
        val lamp = Offset(size.width / 2f, top + cell)

        // 빛줄기: 서로 반대쪽으로 뻗은 두 가닥
        val reach = size.width * 1.5f
        listOf(0f, 180f).forEach { side ->
            rotate(angle + side, pivot = lamp) {
                listOf(0.16f to 0.05f, 0.07f to 0.09f).forEach { (spread, alpha) ->
                    val beam = Path().apply {
                        moveTo(lamp.x, lamp.y)
                        lineTo(lamp.x + reach, lamp.y - reach * spread)
                        lineTo(lamp.x + reach, lamp.y + reach * spread)
                        close()
                    }
                    drawPath(beam, Gold.copy(alpha = alpha * lit))
                }
            }
        }
        // 수평선
        drawRect(BootTone.Text.copy(alpha = 0.35f), Offset(0f, top + towerH), Size(size.width, 1.dp.toPx()))
        // 등대: 불이 들어오기 전에는 어둑하다.
        drawImage(
            image = sprite,
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(towerW.roundToInt(), towerH.roundToInt()),
            alpha = 0.4f + 0.6f * lit,
            filterQuality = FilterQuality.None,
        )
    }
}

/**
 * 경찰 진입. 상태바 + 화면 영역을 검게 덮고(독백 바와 하단 바는 남긴다), 손전등 빛이 방을 훑는다.
 *  BANG      쾅—!
 *  SHOUT     "경찰이다! 강민우, 움직이지 마!"
 *  AFTERMATH 손전등이 잦아들고, 떨어진 화면 위로 수갑 채워지는 손 그림자([CuffScene]).
 * 손전등은 그라데이션 대신 세 겹의 계단식 원으로 그린다.
 */
@Composable
fun RaidOverlay(stage: RaidStage, modifier: Modifier = Modifier) {
    val type = StolenTheme.type
    val calm = LocalCalmScreen.current
    val ending = GameRepository.ending
    val sweep = rememberInfiniteTransition(label = "torch")
    val t by sweep.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "torchSweep",
    )
    val dim = remember { Animatable(1f) }
    LaunchedEffect(stage) { if (stage == RaidStage.AFTERMATH) dim.animateTo(0.22f, tween(400)) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) { },
    ) {
        val w = maxWidth
        val h = maxHeight
        Canvas(Modifier.fillMaxSize().alpha(dim.value)) {
            // inset:-30% 상자 안에서 translate(-25%,-10%) ↔ (20%,15%)
            val box = size.width * 1.6f
            val cx = size.width / 2 + box * (-0.25f + 0.45f * t)
            val cy = size.height / 2 + box * (-0.10f + 0.25f * t)
            val center = Offset(cx, cy)
            drawCircle(AlertTone.Torch.copy(alpha = 0.05f), box * 0.30f, center)
            drawCircle(AlertTone.Torch.copy(alpha = 0.12f), box * 0.20f, center)
            drawCircle(AlertTone.Torch.copy(alpha = 0.32f), box * 0.12f, center)
            drawCircle(AlertTone.Torch.copy(alpha = 0.7f), box * 0.05f, center)
        }
        if (stage == RaidStage.AFTERMATH) CuffScene(calm)
        if (stage != RaidStage.AFTERMATH) {
            ChromaText(
                text = ending.raidBang,
                style = type.chapterTitle.copy(fontSize = ems(3f), lineHeight = ems(3.6f), color = Paper, textAlign = TextAlign.Center),
                spread = 2f,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = h * 0.28f),
            )
        }
        if (stage == RaidStage.SHOUT) {
            BasicText(
                text = ending.raidShout,
                style = type.ui.copy(fontSize = ems(1f), lineHeight = ems(1.7f), color = AlertTone.RaidShout, textAlign = TextAlign.Center),
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = h * 0.52f)
                    .padding(horizontal = emDp(1.2f)),
            )
        }
        if (stage == RaidStage.AFTERMATH) {
            // 그림이 먼저 말하고, 지문은 수갑이 닫힌 뒤에 작게 따라온다.
            val caption = remember { Animatable(if (calm) 1f else 0f) }
            LaunchedEffect(Unit) {
                if (calm) return@LaunchedEffect
                delay(CUFF_CAPTION_MS)
                caption.animateTo(1f, tween(500))
            }
            BasicText(
                text = ending.raidAftermath,
                style = type.ui.copy(fontSize = ems(.8f), lineHeight = ems(1.35f), color = AlertTone.RaidShout, textAlign = TextAlign.Center),
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = h * 0.13f)
                    .padding(horizontal = emDp(1.6f))
                    .alpha(caption.value * 0.78f),
            )
        }
    }
}

// ── 수갑 장면 ────────────────────────────────────────────────────────────────
//
// 바닥에 떨어진 폰은 아직 켜져 있다. 그 불빛 위로 오른손 그림자가 오른쪽에서 들어오고, 손목에 수갑이 닫힌다.
// 손은 칸 단위 사각형으로만 그린다(이 세계의 그림은 전부 도트다). 한 칸 = 화면 폭의 3%.

/** 손 그림자: (x, y, 폭, 높이) 칸. 손가락 넷 · 엄지 · 손바닥 · 화면 밖으로 이어지는 팔목. */
private val HAND = listOf(
    floatArrayOf(2f, 3f, 8f, 2f),   // 검지
    floatArrayOf(1f, 6f, 9f, 2f),   // 중지
    floatArrayOf(2f, 9f, 8f, 2f),   // 약지
    floatArrayOf(4f, 12f, 6f, 2f),  // 새끼
    floatArrayOf(11f, 0f, 4f, 4f),  // 엄지
    floatArrayOf(9f, 3f, 9f, 11f),  // 손바닥
    floatArrayOf(18f, 5f, 14f, 7f), // 팔목
)
private const val HAND_ROWS = 14f
private const val CUFF_X = 19.6f
private const val CUFF_WIDTH = 3.2f
private const val CUFF_TOP = 4.1f
private const val CUFF_BOTTOM = 12.9f
private const val CUFF_OPEN = 3.6f

private const val CUFF_HAND_MS = 320L
private const val CUFF_JAWS_MS = 300L
private const val CUFF_SNAP_MS = 320L
private const val CUFF_CAPTION_MS = 2_300L

private val PhoneLit = Color(0xFF3F5448)
private val PhoneBubble = Color(0xFF2C3B33)
private val HandShadow = Color(0xF0000000)
private val CuffMetal = Color(0xFFB9B4A2)
private val HandEase = androidx.compose.animation.core.CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
private fun CuffScene(calm: Boolean) {
    val hand = remember { Animatable(if (calm) 1f else 0f) }  // 손이 들어온 정도
    val jaws = remember { Animatable(if (calm) 1f else 0f) }  // 수갑이 닫힌 정도
    val cuff = remember { Animatable(if (calm) 1f else 0f) }  // 수갑이 보이는 정도
    val glint = remember { Animatable(0f) }                   // 닫히는 순간의 금속 반짝임
    LaunchedEffect(Unit) {
        if (calm) return@LaunchedEffect
        delay(CUFF_HAND_MS)
        hand.animateTo(1f, tween(560, easing = HandEase))
        delay(CUFF_JAWS_MS)
        cuff.animateTo(1f, tween(120))
        delay(CUFF_SNAP_MS)
        jaws.animateTo(1f, tween(110, easing = FastOutLinearInEasing))
        glint.snapTo(1f)
        glint.animateTo(0f, tween(450))
    }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val u = w * 0.03f

        // 떨어진 폰: 기울어진 채 아직 켜져 있다. 말풍선 몇 줄이 방금까지 보던 메신저를 떠올리게 한다.
        val phone = Size(w * 0.56f, h * 0.64f)
        val corner = Offset(w * 0.22f, h * 0.372f)
        rotate(-24f, pivot = Offset(corner.x + phone.width / 2, corner.y + phone.height / 2)) {
            drawRect(PhoneLit, corner, phone)
            listOf(0.10f to 0.62f, 0.19f to 0.74f, 0.30f to 0.50f, 0.39f to 0.68f).forEach { (y, width) ->
                drawRect(PhoneBubble, Offset(corner.x + phone.width * 0.07f, corner.y + phone.height * y), Size(phone.width * width, phone.height * 0.06f))
            }
            drawRect(AlertTone.RaidDropRule, corner, phone, style = Stroke(1.dp.toPx()))
        }

        // 손 그림자: 옅은 겹을 반 칸 어긋나게 먼저 깔고(반그림자) 그 위에 짙은 겹.
        val left = w * 0.16f + (1f - hand.value) * w
        val top = h * 0.50f - HAND_ROWS / 2f * u
        listOf(0.5f to HandShadow.copy(alpha = 0.38f), 0f to HandShadow).forEach { (shift, color) ->
            HAND.forEach { (x, y, cw, ch) ->
                drawRect(color, Offset(left + (x + shift) * u, top + (y + shift) * u), Size(cw * u, ch * u))
            }
        }

        // 수갑: 손목을 가로지르는 띠가 위아래에서 맞물린다. 닫히는 순간 잠깐 밝아진다.
        if (cuff.value > 0f) {
            val gap = (1f - jaws.value) * CUFF_OPEN * u
            val middle = (CUFF_TOP + CUFF_BOTTOM) / 2f
            val metal = androidx.compose.ui.graphics.lerp(CuffMetal, Color.White, glint.value).copy(alpha = cuff.value)
            val x = left + CUFF_X * u
            drawRect(metal, Offset(x, top + CUFF_TOP * u - gap), Size(CUFF_WIDTH * u, (middle - CUFF_TOP) * u))
            drawRect(metal, Offset(x, top + middle * u + gap), Size(CUFF_WIDTH * u, (CUFF_BOTTOM - middle) * u))
            if (jaws.value >= 1f) {
                // 맞물린 자리의 이음매와 열쇠 구멍
                drawRect(HandShadow, Offset(x, top + middle * u - 1.dp.toPx()), Size(CUFF_WIDTH * u, 2.dp.toPx()))
                drawRect(HandShadow, Offset(x + CUFF_WIDTH * u * 0.36f, top + (middle + 1.2f) * u), Size(CUFF_WIDTH * u * 0.28f, u * 0.9f))
            }
            // 사슬: 화면 아래로 이어지는 고리 다섯 개
            repeat(5) { link ->
                drawRect(
                    metal,
                    Offset(x + (CUFF_WIDTH * 0.25f + link * 1.25f) * u, top + (CUFF_BOTTOM + 0.5f + link * 1.5f) * u + gap),
                    Size(u * 1.1f, u * 1.1f),
                    style = Stroke(u * 0.3f),
                )
            }
        }
    }
}
