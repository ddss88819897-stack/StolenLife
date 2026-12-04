package kr.paranos.stolenlife.ui.components

import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import kr.paranos.stolenlife.data.GameTuning
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import kr.paranos.stolenlife.ui.theme.LineGreen
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kr.paranos.stolenlife.R
import kr.paranos.stolenlife.data.GameRepository
import kr.paranos.stolenlife.ui.theme.AlertTone
import kr.paranos.stolenlife.ui.theme.Blood
import kr.paranos.stolenlife.ui.theme.Gold
import kr.paranos.stolenlife.ui.theme.Ink
import kr.paranos.stolenlife.ui.theme.Ink2
import kr.paranos.stolenlife.ui.theme.Mute
import kr.paranos.stolenlife.ui.theme.Paper
import kr.paranos.stolenlife.ui.theme.Phosphor
import kr.paranos.stolenlife.ui.theme.Rust
import kr.paranos.stolenlife.ui.theme.ShellTone
import kr.paranos.stolenlife.ui.theme.Slate
import kr.paranos.stolenlife.ui.theme.StolenTheme
import kr.paranos.stolenlife.ui.theme.TextMain
import kr.paranos.stolenlife.ui.theme.TitleGreen
import kr.paranos.stolenlife.ui.theme.VaultTone
import kr.paranos.stolenlife.ui.theme.WindowTone
import kr.paranos.stolenlife.viewmodel.GameIntents
import kr.paranos.stolenlife.viewmodel.KeypadKey
import kr.paranos.stolenlife.viewmodel.Overlay

/*
 * 화면 전체를 덮는 창(웹판 #ov). 한 번에 하나만 뜬다.
 * 바깥(어두운 막)을 눌러 닫을 수 있는 것은 키패드와 '처음부터 다시' 확인창뿐이다.
 */

@Composable
fun OverlayHost(overlay: Overlay, intents: GameIntents, modifier: Modifier = Modifier) {
    val scrim = if (overlay is Overlay.Chapter) ShellTone.CardScrim else ShellTone.OverlayScrim
    val press = LocalPressSound.current
    Box(
        modifier
            .fillMaxSize()
            .background(scrim)
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                when (overlay) {
                    is Overlay.Chapter -> {
                        press()
                        intents.continueChapter()
                    }
                    is Overlay.Keypad, Overlay.ResetConfirm, is Overlay.MonologueLog -> intents.closeOverlay()
                    else -> Unit
                }
            }
            .padding(emDp(1.1f)),
        contentAlignment = Alignment.Center,
    ) {
        when (overlay) {
            is Overlay.Chapter -> ChapterCardView(overlay)
            is Overlay.Keypad -> KeypadWindow(overlay, intents)
            is Overlay.CrossCheck -> CrossCheckWindow(overlay, intents)
            Overlay.Otp -> OtpWindow(intents)
            Overlay.ResetConfirm -> ResetWindow(intents)
            is Overlay.Fin -> FinWindow(overlay, intents)
            is Overlay.MonologueLog -> MonologueLogWindow(overlay, intents)
        }
    }
}

/** 윈도우95 창: 타이틀바 + 본문. 창 안을 눌러도 바깥 막으로 클릭이 새지 않는다. */
@Composable
fun RetroWindow(
    title: String,
    modifier: Modifier = Modifier,
    titleBar: Color = TitleGreen,
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val type = StolenTheme.type
    Column(
        modifier
            .widthIn(max = emDp(23f))
            .fillMaxWidth()
            .hardShadow(2.dp)
            .bevel()
            .background(Slate)
            .clickable(remember { MutableInteractionSource() }, indication = null) { },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(titleBar)
                .edge(Color.Black, 1.dp, Side.BOTTOM)
                .padding(horizontal = emDp(.75f), vertical = emDp(.45f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(title, style = type.ui.copy(fontSize = ems(.72f), letterSpacing = 0.1.em, color = Paper), modifier = Modifier.weight(1f))
            trailing()
        }
        Box(Modifier.padding(emDp(.9f))) { content() }
    }
}

@Composable
private fun CloseGlyph(onClick: () -> Unit) {
    val cd = stringResource(R.string.close_cd)
    BasicText(
        text = stringResource(R.string.close_glyph),
        style = StolenTheme.type.ui.copy(fontSize = ems(1.1f), lineHeight = ems(1.1f), color = Mute),
        modifier = Modifier
            .semantics { contentDescription = cd }
            .tap(onClick = onClick)
            .padding(horizontal = emDp(.2f)),
    )
}

// ── 키패드 ───────────────────────────────────────────────────────────────────

@Composable
private fun KeypadWindow(pad: Overlay.Keypad, intents: GameIntents) {
    val type = StolenTheme.type
    val spec = GameRepository.locks.getValue(pad.lock)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(pad.shake) {
        if (pad.shake == 0) return@LaunchedEffect
        shake.animateTo(
            0f,
            keyframes {
                durationMillis = 350
                -5f at 87
                5f at 262
                0f at 350
            },
        )
    }
    val bad = pad.shake > 0 && pad.entry.isEmpty()
    RetroWindow(
        title = stringResource(R.string.keypad_title, spec.title),
        trailing = { CloseGlyph(intents::closeOverlay) },
    ) {
        Column {
            BasicText(
                text = stringResource(R.string.keypad_hint, spec.hint),
                style = type.ui.copy(fontSize = ems(.74f), lineHeight = ems(1.1f), color = WindowTone.HintText),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WindowTone.HintSurface)
                    .edge(Gold, 2.dp, Side.START)
                    .padding(start = emDp(.65f) + 2.dp, end = emDp(.65f), top = emDp(.35f), bottom = emDp(.35f)),
            )
            Box(
                Modifier
                    .padding(vertical = emDp(.65f))
                    .offset(x = shake.value.dp)
                    .fillMaxWidth()
                    .heightIn(min = emDp(3f))
                    .background(WindowTone.Display)
                    .border(1.dp, WindowTone.DisplayRule)
                    .padding(emDp(.4f)),
                contentAlignment = Alignment.Center,
            ) {
                // 비밀번호 길이만큼 빈칸을 보여 주고, 누른 숫자는 앞에서부터 채운다: 1998____
                val slots = buildAnnotatedString {
                    withStyle(SpanStyle(color = Phosphor)) { append(pad.entry) }
                    withStyle(SpanStyle(color = if (bad) AlertTone.Text else WindowTone.DisplayPlaceholder)) {
                        append("_".repeat((spec.code.length - pad.entry.length).coerceAtLeast(0)))
                    }
                }
                BasicText(
                    text = slots,
                    style = type.keypadDisplay.copy(
                        fontSize = ems(if (spec.code.length > 8) 1.3f else 1.5f),
                        lineHeight = ems(1.9f),
                        letterSpacing = 0.24.em,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }
            // 1px 검은 간격 3×4 격자
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .border(1.dp, Color.Black)
                    .padding(1.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                val rows = listOf(
                    listOf(KeypadKey.Digit(1), KeypadKey.Digit(2), KeypadKey.Digit(3)),
                    listOf(KeypadKey.Digit(4), KeypadKey.Digit(5), KeypadKey.Digit(6)),
                    listOf(KeypadKey.Digit(7), KeypadKey.Digit(8), KeypadKey.Digit(9)),
                    listOf(KeypadKey.Delete, KeypadKey.Digit(0), KeypadKey.Enter),
                )
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        row.forEach { key -> KeypadButton(key, type.keypad, Modifier.weight(1f)) { intents.pressKey(key) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(key: KeypadKey, style: TextStyle, modifier: Modifier, onClick: () -> Unit) {
    val enter = key == KeypadKey.Enter
    val label = when (key) {
        is KeypadKey.Digit -> key.value.toString()
        KeypadKey.Delete -> stringResource(R.string.keypad_delete)
        KeypadKey.Enter -> stringResource(R.string.keypad_enter)
    }
    val cd = when (key) {
        is KeypadKey.Digit -> label
        KeypadKey.Delete -> stringResource(R.string.keypad_delete_cd)
        KeypadKey.Enter -> stringResource(R.string.keypad_enter_cd)
    }
    BasicText(
        text = label,
        style = style.copy(fontSize = ems(1.15f), lineHeight = ems(1.4f), textAlign = TextAlign.Center, color = if (enter) Gold else Paper),
        modifier = modifier
            .pressSurface(if (enter) TitleGreen else WindowTone.Key, WindowTone.KeyPressed, sound = key == KeypadKey.Enter, onClick = onClick)
            .semantics { contentDescription = cd }
            .padding(vertical = emDp(.72f)),
    )
}

// ── 교차검증 ─────────────────────────────────────────────────────────────────

/*
 * 교차검증 창이 열리는 박자. 추리가 '맞아떨어지는' 걸 눈으로 따라가게 한다.
 *   0 A 증거가 왼쪽에서 → 1 B 증거가 오른쪽에서 → 2 '교차검증 성립' 도장(화면 번쩍임 · 효과음과 같은 박자)
 *   → 3 결론이 한 글자씩 → 4 확인 버튼
 * 창 크기는 처음부터 다 잡아 두고 투명도만 바꾼다(글이 찍히는 동안 창이 흔들리지 않게).
 * 기다리기 싫으면 창을 누르면 바로 끝까지 넘어간다. '화면 효과 줄이기'에서는 처음부터 다 보인다.
 */
private const val CROSS_B_MS = 260L
private const val CROSS_CONCLUSION_GAP_MS = 380L
private const val CROSS_TYPE_MS = 24L
private const val CROSS_DONE = 4
private val Arrive = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
private fun CrossCheckWindow(cross: Overlay.CrossCheck, intents: GameIntents) {
    val type = StolenTheme.type
    val calm = LocalCalmScreen.current
    val total = cross.conclusion.length
    var beat by remember(cross.deduction) { mutableIntStateOf(if (calm) CROSS_DONE else -1) }
    var typed by remember(cross.deduction) { mutableIntStateOf(if (calm) total else 0) }
    LaunchedEffect(cross.deduction) {
        if (beat >= CROSS_DONE) return@LaunchedEffect
        beat = 0
        delay(CROSS_B_MS)
        if (beat < 1) beat = 1
        delay(GameTuning.MATCH_STAMP_MS - CROSS_B_MS)
        if (beat < 2) beat = 2
        delay(CROSS_CONCLUSION_GAP_MS)
        if (beat < 3) beat = 3
        while (typed < total && beat < CROSS_DONE) {
            typed++
            delay(CROSS_TYPE_MS)
        }
        beat = CROSS_DONE
    }
    val cardA by animateFloatAsState(if (beat >= 0) 1f else 0f, tween(260, easing = Arrive), label = "crossA")
    val cardB by animateFloatAsState(if (beat >= 1) 1f else 0f, tween(260, easing = Arrive), label = "crossB")
    val stamp by animateFloatAsState(if (beat >= 2) 1f else 0f, tween(150, easing = Arrive), label = "crossStamp")
    val verdict by animateFloatAsState(if (beat >= 3) 1f else 0f, tween(200), label = "crossVerdict")
    val done by animateFloatAsState(if (beat >= CROSS_DONE) 1f else 0f, tween(200), label = "crossDone")
    val skipSource = remember { MutableInteractionSource() }

    RetroWindow(
        title = stringResource(R.string.cross_title),
        titleBar = Blood,
        trailing = { BasicText(cross.clock, style = type.ui.copy(fontSize = ems(.72f), letterSpacing = 0.1.em, color = Paper)) },
    ) {
        Column(
            if (beat < CROSS_DONE) {
                Modifier.clickable(skipSource, indication = null) {
                    typed = total
                    beat = CROSS_DONE
                }
            } else {
                Modifier
            },
        ) {
            // 도장: 크게 떠 있다가 제자리에 내려찍힌다.
            BasicText(
                text = stringResource(R.string.cross_heading),
                style = type.keypad.copy(fontSize = ems(1f), letterSpacing = 0.24.em, color = WindowTone.CrossHeading, textAlign = TextAlign.Center),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = emDp(.1f), bottom = emDp(.7f))
                    .graphicsLayer {
                        alpha = stamp
                        scaleX = 1f + (1f - stamp) * 0.55f
                        scaleY = scaleX
                    },
            )
            EvidenceCard(
                stringResource(R.string.cross_side_a, cross.a.source),
                cross.a.text,
                Modifier.graphicsLayer {
                    alpha = cardA
                    translationX = (1f - cardA) * -22.dp.toPx()
                },
            )
            BasicText(
                text = stringResource(R.string.cross_versus),
                style = type.ui.copy(fontSize = ems(.66f), letterSpacing = 0.3.em, color = Gold, textAlign = TextAlign.Center),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = emDp(.3f))
                    .graphicsLayer { alpha = cardB },
            )
            EvidenceCard(
                stringResource(R.string.cross_side_b, cross.bSource),
                cross.bText,
                Modifier.graphicsLayer {
                    alpha = cardB
                    translationX = (1f - cardB) * 22.dp.toPx()
                },
            )
            // 결론: 아직 안 찍힌 글자는 투명하게 자리를 지킨다.
            BasicText(
                text = buildAnnotatedString {
                    append(cross.conclusion.take(typed))
                    withStyle(SpanStyle(color = Color.Transparent)) { append(cross.conclusion.drop(typed)) }
                },
                style = type.ui.copy(fontSize = ems(.86f), lineHeight = ems(.86f * 1.6f), color = Gold),
                modifier = Modifier
                    .padding(top = emDp(.7f))
                    .fillMaxWidth()
                    .graphicsLayer { alpha = verdict }
                    .background(WindowTone.CrossConclusion)
                    .border(1.dp, Gold)
                    .padding(horizontal = emDp(.75f), vertical = emDp(.7f)),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = emDp(.85f))
                    .graphicsLayer { alpha = done },
                horizontalArrangement = Arrangement.End,
            ) {
                RetroButton(stringResource(R.string.ok), intents::confirmCrossCheck, enabled = beat >= CROSS_DONE)
            }
        }
    }
}

@Composable
private fun EvidenceCard(label: String, text: String, modifier: Modifier = Modifier) {
    val type = StolenTheme.type
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = emDp(.35f))
            .background(Paper)
            .edge(Rust, 3.dp, Side.START)
            .padding(start = emDp(.75f) + 3.dp, end = emDp(.75f), top = emDp(.55f), bottom = emDp(.55f)),
    ) {
        BasicText(label, style = type.ui.copy(fontSize = ems(.6f), letterSpacing = 0.02.em, color = Ink2))
        Spacer(Modifier.height(emDp(.15f)))
        BasicText(text, style = type.docBody.copy(fontSize = ems(.84f), lineHeight = ems(.84f * 1.6f), color = Ink))
    }
}

// ── 챕터 카드 ────────────────────────────────────────────────────────────────
//
// 번호 → 가는 줄과 그림 → 제목 → 장소 · 시각 → 안내 순으로 떠오른다. 챕터마다 그림이 하나씩 다르다.
//   1장 열려 있던 문        위쪽에 문틈으로 새는 빛 한 줄
//   2장 몸이 먼저 기억한다    심장 박동선(독백 바에 흐르는 그 선)
//   3장 거울 속의 타인       제목이 아래로 뒤집혀 비친다
// 화면을 누르면 언제든 넘어간다. '화면 효과 줄이기'에서는 처음부터 다 보이고 그림은 멈춰 있다.

private const val CARD_BEAT_MS = 260L
private const val CARD_BEATS = 5

@Composable
private fun ChapterCardView(chapter: Overlay.Chapter) {
    val type = StolenTheme.type
    val calm = LocalCalmScreen.current
    val card = chapter.card
    var beat by remember(card.number) { mutableIntStateOf(if (calm) CARD_BEATS else 0) }
    LaunchedEffect(card.number) {
        while (beat < CARD_BEATS) {
            beat++
            delay(CARD_BEAT_MS)
        }
    }
    val number by animateFloatAsState(if (beat >= 1) 1f else 0f, tween(420, easing = Arrive), label = "cardNumber")
    val rule by animateFloatAsState(if (beat >= 2) 1f else 0f, tween(700, easing = Arrive), label = "cardRule")
    val title by animateFloatAsState(if (beat >= 3) 1f else 0f, tween(520, easing = Arrive), label = "cardTitle")
    val place by animateFloatAsState(if (beat >= 4) 1f else 0f, tween(420), label = "cardPlace")
    val hint by animateFloatAsState(if (beat >= CARD_BEATS) 1f else 0f, tween(420), label = "cardHint")

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ChapterMotif(card.number, rule, calm, Modifier.fillMaxSize())
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = stringResource(R.string.chapter_number, card.number),
                style = type.keypad.copy(fontSize = ems(.82f), letterSpacing = 0.55.em, color = Gold),
                modifier = Modifier.graphicsLayer { alpha = number },
            )
            // 가는 줄은 가운데에서 양옆으로 그어진다.
            Swatch(
                Gold.copy(alpha = 0.55f),
                Modifier
                    .padding(vertical = emDp(1.1f))
                    .width(emDp(3.2f))
                    .height(1.dp)
                    .graphicsLayer { scaleX = rule },
            )
            val titleStyle = type.chapterTitle.copy(fontSize = ems(1.95f), lineHeight = ems(2.5f), color = Paper, textAlign = TextAlign.Center)
            ChromaText(
                text = card.title,
                style = titleStyle,
                modifier = Modifier
                    .padding(top = emDp(.15f), bottom = emDp(.5f))
                    .graphicsLayer {
                        alpha = title
                        translationY = (1f - title) * 8.dp.toPx()
                    },
            )
            if (card.number == 3) {
                // 거울: 같은 제목이 뒤집혀 흐리게 비친다.
                ChromaText(
                    text = card.title,
                    style = titleStyle,
                    spread = 2f,
                    modifier = Modifier
                        .offset(y = -emDp(.9f))
                        .graphicsLayer {
                            scaleY = -1f
                            alpha = 0.17f * title
                        },
                )
            }
            BasicText(
                text = card.place + "\n" + stringResource(R.string.chapter_date, gameDate(chapter.afterMidnight), chapter.clock),
                style = type.ui.copy(fontSize = ems(.74f), lineHeight = ems(.74f * 1.8f), color = Mute, textAlign = TextAlign.Center),
                modifier = Modifier.graphicsLayer { alpha = place },
            )
            Spacer(Modifier.height(emDp(3f)))
            BlinkText(
                text = stringResource(R.string.chapter_tap),
                style = type.ui.copy(fontSize = ems(.76f), letterSpacing = 0.2.em, color = WindowTone.ChapterHint),
                periodMs = 1600,
                // 깜빡여도 사라지지 않게: 가장 흐릴 때도 70%
                low = 0.7f,
                modifier = Modifier.graphicsLayer { alpha = hint },
            )
        }
    }
}

/** 챕터 카드 위쪽의 그림. [shown] 0 → 1 로 드러난다. 색은 카드가 이미 쓰는 색(종이색 · 금색)뿐이다. */
@Composable
private fun ChapterMotif(chapter: Int, shown: Float, calm: Boolean, modifier: Modifier = Modifier) {
    val loop = rememberInfiniteTransition(label = "motif")
    val phase by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_600, easing = LinearEasing)),
        label = "motifPhase",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        when (chapter) {
            1 -> {
                // 문틈: 가는 빛 한 줄이 조금 벌어지고, 바닥으로 빛이 번진다(계단식 두 겹).
                val gap = (1.dp.toPx() + 8.dp.toPx() * shown)
                val top = h * 0.09f
                val bottom = h * 0.31f
                // 문짝과 문틀: 아주 옅게 깔아서, 빛줄기가 '열린 문틈'으로 읽히게 한다.
                val leaf = 76.dp.toPx()
                drawRect(Paper.copy(alpha = 0.045f * shown), Offset(w / 2f - gap / 2f - leaf, top), Size(leaf, bottom - top))
                drawRect(Paper.copy(alpha = 0.12f * shown), Offset(w / 2f - gap / 2f - leaf, top), Size(leaf + gap + 1.dp.toPx(), bottom - top), style = Stroke(1.dp.toPx()))
                drawRect(Paper.copy(alpha = 0.6f * shown), Offset(w / 2f - gap / 2f, top), Size(gap, bottom - top))
                listOf(5f to 0.05f, 2.4f to 0.08f).forEach { (spread, alpha) ->
                    val spill = Path().apply {
                        moveTo(w / 2f - gap / 2f, bottom)
                        lineTo(w / 2f + gap / 2f, bottom)
                        lineTo(w / 2f + gap * spread, h * 0.37f)
                        lineTo(w / 2f - gap * spread, h * 0.37f)
                        close()
                    }
                    drawPath(spill, Paper.copy(alpha = alpha * shown))
                }
            }

            2 -> {
                // 박동선: 평평한 선 위로 뾰족한 박동 하나가 왼쪽에서 오른쪽으로 지나간다.
                val y = h * 0.27f
                val unit = 7.dp.toPx()
                val x = if (calm) w / 2f else -unit * 8 + (w + unit * 16) * phase
                val beatLine = Path().apply {
                    moveTo(0f, y)
                    lineTo(x - unit * 4, y)
                    lineTo(x - unit * 3, y - unit * 0.8f)
                    lineTo(x - unit * 2, y + unit * 1.2f)
                    lineTo(x - unit, y - unit * 5.5f)
                    lineTo(x, y + unit * 2.4f)
                    lineTo(x + unit, y)
                    lineTo(x + unit * 2.5f, y - unit * 1.1f)
                    lineTo(x + unit * 4, y)
                    lineTo(w, y)
                }
                drawPath(beatLine, Gold.copy(alpha = 0.5f * shown), style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}

/** 색수차 제목: 붉은색 · 청록색 사본을 1dp 씩 어긋나게 깔고 위에 본문을 찍는다(text-shadow, 블러 없음). */
@Composable
fun ChromaText(text: String, style: TextStyle, modifier: Modifier = Modifier, spread: Float = 1f) {
    Box(modifier) {
        BasicText(text, style = style.copy(color = AlertTone.ChromaRed), modifier = Modifier.fillMaxWidth().offset(x = spread.dp))
        BasicText(text, style = style.copy(color = AlertTone.ChromaTeal), modifier = Modifier.fillMaxWidth().offset(x = (-spread).dp))
        BasicText(text, style = style, modifier = Modifier.fillMaxWidth())
    }
}

// ── 하드웨어 OTP · 처음부터 다시 · FIN ──────────────────────────────────────

@Composable
private fun OtpWindow(intents: GameIntents) {
    val type = StolenTheme.type
    RetroWindow(stringResource(R.string.otp_title)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = GameRepository.room.otpCode,
                style = type.keypadDisplay.copy(fontSize = ems(2f), lineHeight = ems(2.4f), letterSpacing = 0.25.em, color = VaultTone.OtpDigits, textAlign = TextAlign.Center),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WindowTone.Display)
                    .border(1.dp, VaultTone.OtpRule)
                    .padding(emDp(.35f)),
            )
            BasicText(
                text = stringResource(R.string.otp_sent),
                style = type.ui.copy(fontSize = ems(.74f), color = Mute, textAlign = TextAlign.Center),
                modifier = Modifier.padding(vertical = emDp(.8f)),
            )
            RetroButton(stringResource(R.string.ok), intents::confirmOtp)
        }
    }
}

/**
 * '0419 // 내면 기록': 지나간 독백을 위에서부터 차례로. 맨 아래(가장 최근)에서 시작한다.
 * 놓친 혼잣말을 다시 읽는 곳이라 독백 바와 같은 글꼴 · 색을 쓴다.
 */
@Composable
private fun MonologueLogWindow(log: Overlay.MonologueLog, intents: GameIntents) {
    val type = StolenTheme.type
    val scroll = rememberScrollState()
    LaunchedEffect(log.lines.size) { scroll.scrollTo(scroll.maxValue) }
    RetroWindow(
        title = stringResource(R.string.mono_log_title),
        trailing = { CloseGlyph(intents::closeOverlay) },
    ) {
        if (log.lines.isEmpty()) {
            BasicText(stringResource(R.string.mono_log_empty), style = type.ui.copy(fontSize = ems(.82f), color = Mute))
            return@RetroWindow
        }
        Column(
            Modifier
                .heightIn(max = emDp(24f))
                .verticalScroll(scroll),
        ) {
            log.lines.forEachIndexed { index, line ->
                val latest = index == log.lines.lastIndex
                BasicText(
                    text = line,
                    style = type.monologue.copy(
                        fontSize = ems(.84f),
                        lineHeight = ems(.84f * 1.55f),
                        color = if (latest) ShellTone.MonoText else ShellTone.MonoText.copy(alpha = 0.72f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (index < log.lines.lastIndex) Modifier.edge(LineGreen.copy(alpha = 0.5f), 1.dp, Side.BOTTOM) else Modifier)
                        .padding(vertical = emDp(.45f)),
                )
            }
        }
    }
}

@Composable
private fun ResetWindow(intents: GameIntents) {
    val type = StolenTheme.type
    RetroWindow(stringResource(R.string.set_reset)) {
        Column {
            BasicText(stringResource(R.string.set_reset_confirm), style = type.ui.copy(fontSize = ems(.86f), lineHeight = ems(1.3f), color = TextMain))
            Row(Modifier.fillMaxWidth().padding(top = emDp(.8f)), horizontalArrangement = Arrangement.End) {
                RetroButton(stringResource(R.string.yes), { intents.answerReset(true) })
                Spacer(Modifier.width(emDp(.4f)))
                RetroButton(stringResource(R.string.no), { intents.answerReset(false) })
            }
        }
    }
}

@Composable
private fun FinWindow(fin: Overlay.Fin, intents: GameIntents) {
    val type = StolenTheme.type
    Column(
        Modifier
            .fillMaxWidth()
            .background(ShellTone.CardScrim)
            .border(1.dp, AlertTone.FinRule)
            .clickable(remember { MutableInteractionSource() }, indication = null) { }
            .padding(horizontal = emDp(1.2f), vertical = emDp(2.3f)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = stringResource(R.string.fin_title),
            style = type.fin.copy(fontSize = ems(2.8f), lineHeight = ems(3.2f), letterSpacing = 0.5.em, color = Paper, textAlign = TextAlign.Center),
            modifier = Modifier.padding(start = emDp(1.4f)),
        )
        BasicText(
            text = stringResource(R.string.fin_subtitle),
            style = type.docTitle.copy(fontSize = ems(1f), color = AlertTone.FinSub, textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = emDp(.3f)),
        )
        BasicText(
            text = stringResource(R.string.fin_stats, fin.searches, fin.deductions, fin.contacts, fin.logs),
            style = type.ui.copy(fontSize = ems(.72f), lineHeight = ems(1.44f), color = Mute, textAlign = TextAlign.Center),
            modifier = Modifier.padding(vertical = emDp(1.5f)),
        )
        Row {
            RetroButton(stringResource(R.string.fin_review), intents::reviewEnding)
            Spacer(Modifier.width(emDp(.6f)))
            RetroButton(stringResource(R.string.fin_restart), intents::restartFromFin)
        }
    }
}
