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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import kr.paranos.stolenlife.ui.components.LocalCalmScreen
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kr.paranos.stolenlife.R
import kr.paranos.stolenlife.ui.components.RetroButton
import kr.paranos.stolenlife.ui.components.emDp
import kr.paranos.stolenlife.ui.components.ems
import kr.paranos.stolenlife.ui.theme.BootTone
import kr.paranos.stolenlife.ui.theme.Gold
import kr.paranos.stolenlife.ui.theme.Paper
import kr.paranos.stolenlife.ui.theme.StolenTheme
import kr.paranos.stolenlife.viewmodel.BootInfo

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
