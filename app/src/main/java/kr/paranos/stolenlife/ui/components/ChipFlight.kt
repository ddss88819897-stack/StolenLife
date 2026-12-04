package kr.paranos.stolenlife.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kr.paranos.stolenlife.data.Chip
import kr.paranos.stolenlife.data.GameTuning
import kr.paranos.stolenlife.ui.theme.Ink
import kr.paranos.stolenlife.ui.theme.LineInk
import kr.paranos.stolenlife.ui.theme.Paper2
import kr.paranos.stolenlife.ui.theme.StolenTheme
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val FlightEase = CubicBezierEasing(0.5f, 0f, 0.3f, 1f)

private data class Flight(val label: String, val from: Offset)

/**
 * 단서를 주운 순간, 누른 자리([origin])에서 하단의 단서함 버튼으로 종이 꼬리표가 날아간다.
 * 반응이 손끝에서 시작해 단서가 쌓이는 곳에서 끝나므로, '어디로 들어갔는지'를 따로 찾지 않아도 된다.
 * 꼬리표가 닿을 때 단서함 숫자가 튄다([GameTuning.CHIP_FLIGHT_MS] 에 맞춰 SystemNavBar 가 한다).
 * 한꺼번에 여러 개가 생기는 경우(챕터 점프 · 새 게임)에는 날리지 않는다.
 */
@Composable
fun ChipFlight(chips: List<Chip>, origin: () -> Offset, enabled: Boolean, modifier: Modifier = Modifier) {
    val type = StolenTheme.type
    val count = chips.size
    var seen by remember { mutableIntStateOf(count) }
    var flight by remember { mutableStateOf<Flight?>(null) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(count) {
        val gained = count - seen
        seen = count
        if (enabled && gained in 1..2) {
            flight = Flight(chips.last().label, origin())
            progress.snapTo(0f)
            progress.animateTo(1f, tween(GameTuning.CHIP_FLIGHT_MS, easing = FlightEase))
            flight = null
        }
    }
    val arc = with(LocalDensity.current) { 46.dp.toPx() }
    val navHalf = with(LocalDensity.current) { (NavBarHeight / 2).toPx() }
    Box(modifier.fillMaxSize().onSizeChanged { area = it }) {
        val current = flight ?: return@Box
        // 하단 바는 버튼 넷이 같은 폭이고, 단서함이 셋째다.
        val target = Offset(area.width * 0.625f, area.height - navHalf)
        BasicText(
            text = current.label,
            style = type.ui.copy(fontSize = ems(.8f), lineHeight = ems(1.04f), color = Ink),
            maxLines = 1,
            modifier = Modifier
                .offset {
                    val t = progress.value
                    IntOffset(
                        lerp(current.from.x, target.x, t).roundToInt(),
                        (lerp(current.from.y, target.y, t) - sin(t * PI).toFloat() * arc).roundToInt(),
                    )
                }
                .graphicsLayer {
                    val t = progress.value
                    // 꼬리표 한가운데가 경로를 따라가게 한다.
                    translationX = -size.width / 2f
                    translationY = -size.height / 2f
                    transformOrigin = TransformOrigin.Center
                    scaleX = lerp(1f, 0.55f, t)
                    scaleY = scaleX
                    alpha = if (t < 0.85f) 1f else (1f - t) / 0.15f
                }
                .hardShadow(2.dp)
                .background(Paper2)
                .border(1.dp, LineInk)
                .padding(horizontal = emDp(.6f), vertical = emDp(.3f)),
        )
    }
}
