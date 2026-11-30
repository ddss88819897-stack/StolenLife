package kr.paranos.stolenlife.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kr.paranos.stolenlife.R
import kr.paranos.stolenlife.ui.theme.Gold
import kr.paranos.stolenlife.ui.theme.Mute
import kr.paranos.stolenlife.ui.theme.Paper
import kr.paranos.stolenlife.ui.theme.StolenTheme
import kr.paranos.stolenlife.ui.theme.ToastTone
import kr.paranos.stolenlife.viewmodel.Toast
import kr.paranos.stolenlife.viewmodel.ToastAction
import kr.paranos.stolenlife.viewmodel.ToastContent
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * 알림. 독백 바 바로 위에서 올라온다 — 화면 위쪽(앱 바의 뒤로 버튼 · 제목, 문서 머리, 홈 시계)은 절대 가리지 않는다.
 * 최대 2장이고, 글 길이에 따라 4~10초 뒤 사라진다(ViewModel 이 관리).
 *
 *   본문을 누른다  → 알림의 동작(메신저 열기 · 설정 열기 · 혼잣말)
 *   옆으로 민다 / ✕ → 아무 일 없이 닫힌다(읽던 화면에 그대로 남는다)
 *
 * 태그는 전부 텍스트: [MSG] [FILE] [SPAM] [WARN].
 * [fromTop]: 단서함이 올라와 아래가 막혔을 때만 위에서 내려온다(그때는 앱 바가 어차피 어둡게 덮여 있다).
 */
@Composable
fun ToastStack(
    toasts: List<Toast>,
    onTap: (Toast) -> Unit,
    onDismiss: (Toast) -> Unit,
    modifier: Modifier = Modifier,
    fromTop: Boolean = false,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(emDp(.4f))) {
        toasts.forEach { toast ->
            key(toast.id) { ToastCard(toast, fromTop, onTap = { onTap(toast) }, onDismiss = { onDismiss(toast) }) }
        }
    }
}

private val DropEasing = CubicBezierEasing(.2f, .8f, .2f, 1f)

/** 이만큼(폭 대비) 밀었거나 이 속도(px/s)로 튕겼으면 닫는다. */
private const val SWIPE_AWAY_FRACTION = 0.28f
private const val SWIPE_AWAY_VELOCITY = 900f

@Composable
private fun ToastCard(toast: Toast, fromTop: Boolean, onTap: () -> Unit, onDismiss: () -> Unit) {
    val type = StolenTheme.type
    val drop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drop.animateTo(1f, tween(280, easing = DropEasing)) }
    val slide = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableIntStateOf(1) }
    val dragState = rememberDraggableState { delta -> scope.launch { slide.snapTo(slide.value + delta) } }
    val closeCd = stringResource(R.string.toast_dismiss_cd)

    val spam = toast.content is ToastContent.Spam
    val accent = when (toast.content) {
        is ToastContent.Message -> ToastTone.Message
        is ToastContent.Spam -> kr.paranos.stolenlife.ui.theme.Rust
        is ToastContent.ChipAcquired, is ToastContent.Restored -> Gold
    }
    val tag = stringResource(
        when (toast.content) {
            is ToastContent.Message -> R.string.toast_tag_msg
            is ToastContent.ChipAcquired -> R.string.toast_tag_file
            is ToastContent.Spam -> R.string.toast_tag_spam
            is ToastContent.Restored -> R.string.toast_tag_warn
        },
    )
    val newMessage = stringResource(R.string.toast_new_message)
    val acquired = stringResource(R.string.toast_chip_acquired)
    val restored = (toast.content as? ToastContent.Restored)?.let {
        stringResource(R.string.toast_restored, it.titles.size, it.titles.joinToString(" / "))
    }
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = if (spam) ToastTone.SpamTag else Mute, fontSize = 0.86.em, letterSpacing = 0.08.em)) { append(tag) }
        append("  ")
        when (val content = toast.content) {
            is ToastContent.Message -> {
                withStyle(SpanStyle(color = Gold, fontWeight = FontWeight.Medium)) { append(content.contact) }
                if (content.count > 1) {
                    withStyle(SpanStyle(color = Gold)) { append(" +${content.count}") }
                }
                append("  ")
                append(content.text.ifEmpty { newMessage })
            }

            is ToastContent.ChipAcquired -> {
                append(acquired)
                append("  ")
                withStyle(SpanStyle(color = Gold, fontWeight = FontWeight.Medium)) { append(content.chip.label) }
            }

            is ToastContent.Spam -> append(content.text)
            is ToastContent.Restored -> append(restored.orEmpty())
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .graphicsLayer {
                translationY = (1f - drop.value) * (if (fromTop) -12 else 12).dp.toPx()
                translationX = slide.value
                alpha = drop.value * (1f - abs(slide.value) / width).coerceIn(0f, 1f)
            }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStopped = { velocity ->
                    val away = abs(slide.value) > width * SWIPE_AWAY_FRACTION || abs(velocity) > SWIPE_AWAY_VELOCITY
                    if (away) {
                        val direction = if (slide.value != 0f) sign(slide.value) else sign(velocity)
                        slide.animateTo(direction * width, tween(140))
                        onDismiss()
                    } else {
                        slide.animateTo(0f, spring())
                    }
                },
            )
            .hardShadow(2.dp)
            .background(if (spam) ToastTone.SpamSurface else ToastTone.Surface)
            .border(1.dp, ToastTone.Border)
            .edge(accent, 3.dp, Side.START)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = text,
            style = type.ui.copy(fontSize = ems(.73f), lineHeight = ems(1.06f), color = if (spam) ToastTone.SpamText else Paper),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .then(if (toast.action != null) Modifier.tap(sound = toast.action is ToastAction.Say, onClick = onTap) else Modifier)
                .padding(start = emDp(.65f) + 3.dp, end = emDp(.3f), top = emDp(.42f), bottom = emDp(.42f)),
        )
        // 닫기: 누르기 쉬운 폭(44dp)으로 알림 높이 전체를 쓴다.
        Box(
            Modifier
                .fillMaxHeight()
                .widthIn(min = 44.dp)
                .semantics { contentDescription = closeCd }
                .tap(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = stringResource(R.string.close_glyph),
                style = type.ui.copy(fontSize = ems(.9f), lineHeight = ems(1f), color = Mute),
            )
        }
    }
}
