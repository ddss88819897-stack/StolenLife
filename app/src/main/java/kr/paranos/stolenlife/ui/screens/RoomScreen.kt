package kr.paranos.stolenlife.ui.screens

import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.compose.runtime.rememberCoroutineScope
import kr.paranos.stolenlife.ui.components.LocalCalmScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kr.paranos.stolenlife.R
import kr.paranos.stolenlife.data.GameRepository
import kr.paranos.stolenlife.data.GameState
import kr.paranos.stolenlife.data.LockId
import kr.paranos.stolenlife.data.RoomSpot
import kr.paranos.stolenlife.ui.components.withPressSound
import kr.paranos.stolenlife.ui.components.PixelArt
import kr.paranos.stolenlife.ui.components.PixelImage
import kr.paranos.stolenlife.ui.components.RetroButton
import kr.paranos.stolenlife.ui.components.Side
import kr.paranos.stolenlife.ui.components.blinkAlpha
import kr.paranos.stolenlife.ui.components.edge
import kr.paranos.stolenlife.ui.components.emDp
import kr.paranos.stolenlife.ui.components.ems
import kr.paranos.stolenlife.ui.components.pressSurface
import kr.paranos.stolenlife.ui.theme.Gold
import kr.paranos.stolenlife.ui.theme.Mute
import kr.paranos.stolenlife.ui.theme.RoomTone
import kr.paranos.stolenlife.ui.theme.StolenTheme
import kr.paranos.stolenlife.viewmodel.GameIntents

private enum class SpotState { IDLE, HOT, DONE }

private fun GameState.spotState(spot: RoomSpot): SpotState {
    val done = when (spot) {
        RoomSpot.COFFEE -> coffeeAt != null
        RoomSpot.VENT -> binderFound
        RoomSpot.MIRROR -> mirrorAt != null
        RoomSpot.OTP -> otpPressed
        RoomSpot.DOOR, RoomSpot.WINDOW, RoomSpot.BED -> spot in glancedSpots
    }
    val hot = when (spot) {
        RoomSpot.OTP -> LockId.VAULT in unlocked && !otpPressed
        RoomSpot.MIRROR -> chapter >= 3 && mirrorAt == null
        RoomSpot.COFFEE -> coffeeAt == null
        RoomSpot.VENT -> coffeeAt != null && !binderFound
        else -> false
    }
    return when {
        done -> SpotState.DONE
        hot -> SpotState.HOT
        else -> SpotState.IDLE
    }
}

/** 그 지점의 그림이 달라진 상태인가. [PixelArt.roomDetail] 의 changed 와 같은 뜻이다. */
private fun GameState.spotChanged(spot: RoomSpot): Boolean = when (spot) {
    RoomSpot.WINDOW, RoomSpot.DOOR -> chapter >= 3
    RoomSpot.VENT -> binderFound
    RoomSpot.COFFEE -> coffeeAt != null
    RoomSpot.OTP -> otpPressed
    RoomSpot.MIRROR, RoomSpot.BED -> false
}

/** 조사하면 문서나 창이 화면을 덮는 지점인가. 그렇다면 가까이 본 그림을 한 박자 보여 준 뒤에 연다. */
private fun GameState.spotOpensWindow(spot: RoomSpot): Boolean = when (spot) {
    RoomSpot.COFFEE, RoomSpot.VENT -> true
    RoomSpot.MIRROR -> chapter >= 3
    RoomSpot.OTP -> LockId.VAULT in unlocked && !otpPressed
    RoomSpot.DOOR, RoomSpot.WINDOW, RoomSpot.BED -> false
}

/**
 * 들여다보기 한 번의 진행 상태.
 *   lock   조준 표시가 지점을 잡는다 (0 → 1)
 *   push   화면이 지점으로 다가간다 (0 → 1)
 *   focus  가까이 본 그림의 초점 단계 ([LOOK_HIDDEN] = 아직 없음, [PixelArt.DETAIL_SHARP] = 선명)
 *   drift  보고 있는 동안 아주 천천히 더 다가간다 (0 → 1)
 */
private class Look {
    var spot by mutableStateOf<RoomSpot?>(null)
    var focus by mutableIntStateOf(LOOK_HIDDEN)
    val lock = Animatable(0f)
    val push = Animatable(0f)
    val drift = Animatable(0f)
    var fired = false
    var job: Job? = null
}

/** 파란여관 203호: 방 그림 위 `[ + ]` 조사 지점 + 아래 조사 목록 + 읽은 기록 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun RoomContent(state: GameState, intents: GameIntents) {
    // 조사는 '들여다보는' 동작이다:
    //   조준 표시가 지점을 잡는다 → 화면이 그쪽으로 다가간다 → 그 물건을 가까이서 본 그림이 초점이 맞으며 뜬다
    //   → 독백(또는 기록 문서) → 화면을 누르거나 잠시 두면 물러난다.
    // '화면 효과 줄이기'에서는 움직이지 않고 가까이 본 그림만 바로 뜬다.
    val calm = LocalCalmScreen.current
    val scope = rememberCoroutineScope()
    val look = remember { Look() }
    val picture = remember { BringIntoViewRequester() }
    val current by rememberUpdatedState(state)

    fun fire(spot: RoomSpot) {
        if (look.fired) return
        look.fired = true
        intents.inspect(spot)
    }

    suspend fun leave() {
        if (!calm) {
            for (step in PixelArt.DETAIL_SHARP - 1 downTo 1) {
                look.focus = step
                delay(LOOK_BLUR_MS)
            }
        }
        look.focus = LOOK_HIDDEN
        if (calm) {
            look.push.snapTo(0f)
            look.lock.snapTo(0f)
        } else {
            coroutineScope {
                launch { look.lock.animateTo(0f, tween(LOOK_PULL_MS, easing = LinearEasing)) }
                look.push.animateTo(0f, tween(LOOK_PULL_MS, easing = LookPullEase))
            }
        }
        look.drift.snapTo(0f)
        look.spot = null
    }

    suspend fun hold() {
        if (calm) delay(LOOK_HOLD_MS) else look.drift.animateTo(1f, tween(LOOK_HOLD_MS.toInt(), easing = LinearEasing))
        leave()
    }

    val inspect: (RoomSpot) -> Unit = { spot ->
        look.job?.cancel()
        look.job = scope.launch {
            launch { picture.bringIntoView() }      // 목록에서 눌렀을 때도 그림이 보이게 끌어올린다.
            look.focus = LOOK_HIDDEN
            look.lock.snapTo(0f)
            look.push.snapTo(0f)
            look.drift.snapTo(0f)
            look.fired = false
            look.spot = spot
            val opens = current.spotOpensWindow(spot)
            if (calm) {
                look.lock.snapTo(1f)
                look.push.snapTo(1f)
                look.focus = PixelArt.DETAIL_SHARP
                fire(spot)
            } else {
                look.lock.animateTo(1f, tween(LOOK_LOCK_MS, easing = LookLockEase))
                look.push.animateTo(1f, tween(LOOK_PUSH_MS, easing = LookPushEase))
                for (step in 0..PixelArt.DETAIL_SHARP) {
                    look.focus = step
                    // 말만 하는 지점은 그림이 뜨는 순간 말하기 시작한다.
                    if (step == 0 && !opens) fire(spot)
                    delay(LOOK_FOCUS_MS)
                }
                if (opens) {
                    delay(LOOK_BEAT_MS)
                    fire(spot)
                }
            }
            hold()
        }
    }

    // 보고 있는 화면을 누르면: 아직 다가가는 중이면 곧장 다 보여 주고, 다 본 뒤라면 물러난다.
    val tapPicture: () -> Unit = {
        val spot = look.spot
        if (spot != null) {
            look.job?.cancel()
            look.job = scope.launch {
                if (!look.fired) {
                    look.lock.snapTo(1f)
                    look.push.snapTo(1f)
                    look.focus = PixelArt.DETAIL_SHARP
                    fire(spot)
                    hold()
                } else {
                    leave()
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .bringIntoViewRequester(picture)
                .edge(ROOM_RULE, 1.dp, Side.BOTTOM)
                .clipToBounds(),
        ) {
            val width = maxWidth
            val height = maxHeight
            val spot = look.spot
            // 다가갈 자리: 가까이 본 그림이 놓일 4:3 틀(가운데, 좌우 4% 여백)
            val frameWidth = width * LOOK_FRAME
            val frameHeight = frameWidth * 3f / 4f
            val frameLeft = (width - frameWidth) / 2f
            val frameTop = (height - frameHeight) / 2f

            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val target = look.spot ?: return@graphicsLayer
                        val t = look.push.value
                        if (t <= 0f) return@graphicsLayer
                        val spotWidth = size.width * target.widthPct / 100f
                        val spotHeight = size.height * target.heightPct / 100f
                        val spotX = size.width * target.leftPct / 100f + spotWidth / 2f
                        val spotY = size.height * target.topPct / 100f + spotHeight / 2f
                        // 지점이 틀 안에 들어차는 배율(너무 크게는 가지 않는다).
                        val fit = minOf(frameWidth.toPx() / spotWidth, frameHeight.toPx() / spotHeight).coerceIn(1.6f, LOOK_ZOOM_MAX)
                        val zoom = 1f + (fit - 1f) * t
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = zoom
                        scaleY = zoom
                        translationX = spotX + (size.width / 2f - spotX) * t - zoom * spotX
                        translationY = spotY + (size.height / 2f - spotY) * t - zoom * spotY
                    },
            ) {
                PixelImage(PixelArt.room(), Modifier.fillMaxSize())
                if (state.chapter >= 3) Siren(width, height)
                // 들여다보는 동안에는 [ + ] 표식을 거둔다.
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - look.lock.value }) {
                    RoomSpot.entries.forEach { each ->
                        Hotspot(each, state.spotState(each), width, height) { inspect(each) }
                    }
                }
            }

            if (spot != null) {
                val hot = state.spotState(spot) == SpotState.HOT
                val mark = if (hot) Gold else RoomTone.Marker
                // 주변을 어둡게 누르고, 조준 표시(네 귀의 꺾쇠)가 지점에서 틀로 벌어진다.
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val lock = look.lock.value
                            val t = look.push.value
                            val spotLeft = size.width * spot.leftPct / 100f
                            val spotTop = size.height * spot.topPct / 100f
                            val spotWidth = size.width * spot.widthPct / 100f
                            val spotHeight = size.height * spot.heightPct / 100f
                            // 잡을 때는 조금 바깥에서 조여 든다.
                            val slack = (1f - lock) * 14.dp.toPx()
                            val left = spotLeft + (frameLeft.toPx() - spotLeft) * t - slack
                            val top = spotTop + (frameTop.toPx() - spotTop) * t - slack
                            val right = spotLeft + spotWidth + (frameLeft.toPx() + frameWidth.toPx() - spotLeft - spotWidth) * t + slack
                            val bottom = spotTop + spotHeight + (frameTop.toPx() + frameHeight.toPx() - spotTop - spotHeight) * t + slack
                            clipRect(left, top, right, bottom, ClipOp.Difference) {
                                drawRect(Color.Black.copy(alpha = LOOK_DIM * maxOf(t, lock * 0.35f)))
                            }
                            val arm = 9.dp.toPx()
                            val thick = 2.dp.toPx()
                            val gap = 3.dp.toPx()
                            val color = mark.copy(alpha = lock)
                            listOf(left - gap to top - gap, right + gap to top - gap, left - gap to bottom + gap, right + gap to bottom + gap).forEachIndexed { i, (x, y) ->
                                val sx = if (i % 2 == 0) 1f else -1f
                                val sy = if (i < 2) 1f else -1f
                                drawRect(color, Offset(if (sx > 0) x else x - arm, if (sy > 0) y else y - thick), Size(arm, thick))
                                drawRect(color, Offset(if (sx > 0) x else x - thick, if (sy > 0) y else y - arm), Size(thick, arm))
                            }
                        },
                )
                if (look.focus != LOOK_HIDDEN) {
                    Box(Modifier.offset(frameLeft, frameTop).size(frameWidth, frameHeight).clipToBounds()) {
                        PixelImage(
                            bitmap = PixelArt.roomDetail(spot, state.spotChanged(spot), look.focus),
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                val drift = 1f + LOOK_DRIFT * look.drift.value
                                scaleX = drift
                                scaleY = drift
                            },
                        )
                        // 3장의 창밖: 경광등이 유리를 번갈아 물들인다.
                        if (spot == RoomSpot.WINDOW && state.chapter >= 3 && !calm) {
                            val red = blinkAlpha(1200, low = 0f)
                            Box(Modifier.fillMaxSize().background(if (red > 0.5f) RoomTone.SirenRed else RoomTone.SirenBlue))
                        }
                    }
                    if (look.focus == PixelArt.DETAIL_SHARP) {
                        val type = StolenTheme.type
                        BasicText(
                            text = stringResource(R.string.room_look_label, spot.label),
                            style = type.ui.copy(fontSize = ems(.7f), letterSpacing = 0.1.em, color = mark),
                            modifier = Modifier.offset(frameLeft, frameTop - emDp(1.5f)),
                        )
                        BasicText(
                            text = stringResource(R.string.room_look_back),
                            style = type.ui.copy(fontSize = ems(.56f), letterSpacing = 0.06.em, color = RoomTone.MarkerName),
                            modifier = Modifier.align(Alignment.TopEnd).offset(x = -frameLeft, y = frameTop + frameHeight + emDp(.6f)),
                        )
                    }
                }
                // 들여다보는 동안 그림 전체가 '물러나기' 단추가 된다.
                Box(
                    Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = spot.label }
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = tapPicture),
                )
            }
        }
        Column(Modifier.padding(start = emDp(.9f), end = emDp(.9f), top = emDp(.7f), bottom = emDp(1.2f))) {
            Heading(stringResource(R.string.room_inspect))
            RoomSpot.entries.forEach { spot -> InspectRow(spot, state.spotState(spot)) { inspect(spot) } }
            val records = GameRepository.room.records.filter { (doc, _) -> state.hasRead(doc) }
            if (records.isNotEmpty()) {
                Spacer(Modifier.size(emDp(1.2f)))
                Heading(stringResource(R.string.room_records))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(emDp(.45f)), verticalArrangement = Arrangement.spacedBy(emDp(.45f))) {
                    records.forEach { (doc, label) -> RetroButton(label, { intents.openDocument(doc) }) }
                }
            }
        }
    }
}

private const val LOOK_HIDDEN = -1
private const val LOOK_FRAME = 0.92f
private const val LOOK_ZOOM_MAX = 3.4f
private const val LOOK_DIM = 0.78f
private const val LOOK_DRIFT = 0.06f
private const val LOOK_LOCK_MS = 150
private const val LOOK_PUSH_MS = 420
private const val LOOK_FOCUS_MS = 75L
private const val LOOK_BEAT_MS = 380L
private const val LOOK_HOLD_MS = 4_200L
private const val LOOK_BLUR_MS = 45L
private const val LOOK_PULL_MS = 300
private val LookLockEase = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)
private val LookPushEase = CubicBezierEasing(0.55f, 0f, 0.15f, 1f)
private val LookPullEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

@Composable
private fun Heading(text: String) {
    BasicText(
        text = text,
        style = StolenTheme.type.ui.copy(fontSize = ems(.62f), letterSpacing = 0.16.em, color = Mute),
        modifier = Modifier.padding(top = emDp(.2f), bottom = emDp(.4f)),
    )
}

/** 방 그림 위 조사 지점. 맥동(.35↔1, 2.6초) · 조사 완료는 흐리게 고정 · 단서 있음은 금색. 누르는 동안 이름표. */
@Composable
private fun Hotspot(spot: RoomSpot, spotState: SpotState, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val type = StolenTheme.type
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val pulse = rememberInfiniteTransition(label = "spot")
    val phase by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val alpha = if (spotState == SpotState.DONE) 0.28f else 0.35f + 0.65f * phase
    val scale = if (spotState == SpotState.DONE) 1f else 0.9f + 0.1f * phase
    Box(
        Modifier
            .offset(x = width * (spot.leftPct / 100f), y = height * (spot.topPct / 100f))
            .size(width * (spot.widthPct / 100f), height * (spot.heightPct / 100f))
            .semantics { contentDescription = spot.label }
            .clickable(source, indication = null, onClick = withPressSound(onClick)),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = stringResource(R.string.room_marker),
            style = type.ui.copy(fontSize = ems(.7f), letterSpacing = (-0.04).em, color = if (spotState == SpotState.HOT) Gold else RoomTone.Marker),
            modifier = Modifier
                .alpha(alpha)
                .scale(scale)
                .background(MARKER_WELL)
                .padding(horizontal = 2.dp),
        )
        if (pressed) {
            BasicText(
                text = spot.label,
                style = type.ui.copy(fontSize = ems(.56f), letterSpacing = 0.1.em, color = RoomTone.MarkerName),
                modifier = Modifier
                    .offset(y = emDp(1.1f))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = emDp(.35f)),
            )
        }
    }
}

/** 3장: 창문에 붉고 푸른 경광등 (1.2초, 두 단계) */
@Composable
private fun Siren(width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp) {
    val red = blinkAlpha(1200, low = 0f)
    val window = RoomSpot.WINDOW
    Box(
        Modifier
            .offset(x = width * (window.leftPct / 100f), y = height * (window.topPct / 100f))
            .size(width * (window.widthPct / 100f), height * (window.heightPct / 100f))
            .background(if (red > 0.5f) RoomTone.SirenRed else RoomTone.SirenBlue),
    )
}

@Composable
private fun InspectRow(spot: RoomSpot, spotState: SpotState, onClick: () -> Unit) {
    val type = StolenTheme.type
    val (mark, label, status) = when (spotState) {
        SpotState.DONE -> Triple(RoomTone.DoneMark, RoomTone.DoneText, Mute)
        SpotState.HOT -> Triple(Gold, RoomTone.ListText, Gold)
        SpotState.IDLE -> Triple(RoomTone.ListMark, RoomTone.ListText, Mute)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .edge(RoomTone.ListRule, 1.dp, Side.BOTTOM)
            .pressSurface(Color.Transparent, RoomTone.ListPressed, onClick = onClick)
            .padding(horizontal = emDp(.15f), vertical = emDp(.58f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(stringResource(R.string.room_marker), style = type.ui.copy(fontSize = ems(.66f), color = mark))
        Spacer(Modifier.width(emDp(.75f)))
        BasicText(spot.label, style = type.ui.copy(fontSize = ems(.8f), color = label), modifier = Modifier.weight(1f))
        BasicText(
            text = stringResource(
                when (spotState) {
                    SpotState.DONE -> R.string.room_state_done
                    SpotState.HOT -> R.string.room_state_hot
                    SpotState.IDLE -> R.string.room_state_idle
                },
            ),
            style = type.ui.copy(fontSize = ems(.56f), letterSpacing = 0.06.em, color = status),
        )
    }
}

private val ROOM_RULE = Color(0xFF1D2220)
private val MARKER_WELL = Color(0x80080908)
