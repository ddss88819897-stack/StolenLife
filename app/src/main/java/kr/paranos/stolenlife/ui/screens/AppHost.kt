package kr.paranos.stolenlife.ui.screens

import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.animation.core.LinearEasing
import kr.paranos.stolenlife.ui.components.LocalCalmScreen
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight
import kr.paranos.stolenlife.ui.components.PixelArt
import kr.paranos.stolenlife.ui.components.PixelImage
import kr.paranos.stolenlife.ui.theme.AppSkin
import kr.paranos.stolenlife.ui.theme.AppSkins
import kr.paranos.stolenlife.ui.theme.SkinPattern
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kr.paranos.stolenlife.R
import kr.paranos.stolenlife.data.AppId
import kr.paranos.stolenlife.data.GameRepository
import kr.paranos.stolenlife.data.GameState
import kr.paranos.stolenlife.ui.components.DocumentView
import kr.paranos.stolenlife.ui.components.InkState
import kr.paranos.stolenlife.ui.components.ProfileView
import kr.paranos.stolenlife.ui.components.Side
import kr.paranos.stolenlife.ui.components.edge
import kr.paranos.stolenlife.ui.components.emDp
import kr.paranos.stolenlife.ui.components.ems
import kr.paranos.stolenlife.ui.components.tap
import kr.paranos.stolenlife.ui.theme.AlertTone
import kr.paranos.stolenlife.ui.theme.AppTone
import kr.paranos.stolenlife.ui.theme.Blood
import kr.paranos.stolenlife.ui.theme.ChatTone
import kr.paranos.stolenlife.ui.theme.Gold
import kr.paranos.stolenlife.ui.theme.Paper
import kr.paranos.stolenlife.ui.theme.Paran98
import kr.paranos.stolenlife.ui.theme.ParanTone
import kr.paranos.stolenlife.ui.theme.RoomTone
import kr.paranos.stolenlife.ui.theme.Slate
import kr.paranos.stolenlife.ui.theme.StolenTheme
import kr.paranos.stolenlife.ui.theme.TitleGreen
import kr.paranos.stolenlife.ui.theme.VaultTone
import kr.paranos.stolenlife.viewmodel.AppView
import kr.paranos.stolenlife.viewmodel.GameIntents
import kr.paranos.stolenlife.viewmodel.PhoneNav

/** 앱 타이틀바 높이. [PIN] 버퍼가 이 아래에 뜬다. */
val AppBarHeight: Dp = 36.dp

/**
 * 폰 화면 한가운데. 홈이면 런처, 아니면 앱 창(타이틀바 + 본문).
 * 문서 · 프로필은 어느 앱에서 열려도 같은 모양으로 그린다(웹판 appHTML).
 */
private const val APP_OPEN_MS = 240
private const val APP_CLOSE_MS = 200
private const val APP_SCAN_DELAY_MS = 130
private const val APP_SCAN_MS = 380
// 켤 때는 천천히 떼어 내 부드럽게 멎고, 끌 때는 머뭇하다 빨려 들어간다. 둘 다 중간 과정이 눈에 보이는 곡선이다.
private val AppOpenEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private val AppCloseEase = CubicBezierEasing(0.4f, 0f, 1f, 1f)
/** 브라운관 인광의 녹색. 주사선과 그 잔광에만 쓴다. */
private val ScanGreen = Color(0xFF63F59B)

/** 닫히는 동안 붙잡아 둘 마지막 앱 화면과, 그 앱이 열린 자리(닫힐 때 그리로 돌아간다). */
private class AppMemory {
    var app: AppId? = null
    var nav: PhoneNav? = null
    var origin: Offset = Offset.Zero
}

/**
 * 앱이 켜지고 꺼지는 전환. 낡은 브라운관이 화면을 그려 내는 순서를 따른다.
 *
 *   켤 때  ① 누른 아이콘 자리([origin])에서 창틀이 화면 크기로 벌어진다. 창 안은 아직 켜지지 않아 검다.
 *          ② 창이 거의 다 벌어질 즈음 녹색 주사선이 위에서 아래로 한 번 내려온다.
 *             주사선이 지나간 자리에만 앱 화면이 그려지고, 선 바로 위에는 잔광이 두 겹 남는다.
 *   끌 때  창이 열렸던 아이콘 자리로 다시 줄어든다(켤 때보다 빠르게, 주사선 없이).
 *
 * 그동안 뒤에는 홈 화면이 그대로 보인다. 앱 안에서의 이동은 바로 바뀐다.
 * '화면 효과 줄이기'에서는 이 동작이 통째로 빠지고 바로 바뀐다.
 */
@Composable
fun AppStage(
    nav: PhoneNav,
    state: GameState,
    typing: Boolean,
    intents: GameIntents,
    origin: () -> Offset,
    modifier: Modifier = Modifier,
    dialing: Boolean = false,
) {
    val app = nav.app
    val open = app != null
    val calm = LocalCalmScreen.current
    // 직전에 그린 화면. 그리는 중에 읽고, 그린 뒤에 고친다.
    val memory = remember { AppMemory() }
    val opening = open && memory.app == null && !calm
    val closing = !open && memory.app != null && !calm
    // 창이 벌어진 정도
    val reveal = remember(open) {
        Animatable(
            when {
                opening -> 0f
                closing -> 1f
                else -> if (open) 1f else 0f
            },
        )
    }
    // 주사선이 내려온 정도. 켤 때만 0 에서 시작한다.
    val scan = remember(open) { Animatable(if (opening) 0f else 1f) }
    val from = remember(open) { if (open) origin() else memory.origin }
    LaunchedEffect(open) {
        if (open) {
            launch {
                delay(APP_SCAN_DELAY_MS.toLong())
                scan.animateTo(1f, tween(APP_SCAN_MS, easing = LinearEasing))
            }
            reveal.animateTo(1f, tween(APP_OPEN_MS, easing = AppOpenEase))
        } else {
            reveal.animateTo(0f, tween(APP_CLOSE_MS, easing = AppCloseEase))
        }
    }
    SideEffect {
        memory.app = app
        if (open) {
            memory.nav = nav
            memory.origin = from
        }
    }

    val shown = if (open) nav else memory.nav
    Box(modifier.fillMaxSize()) {
        if (!open || reveal.value < 1f) HomeScreen(state, intents)
        if (shown != null && (open || reveal.value > 0f)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val t = reveal.value
                        val swept = scan.value
                        if (t >= 1f && swept >= 1f) {
                            drawContent()
                            return@drawWithContent
                        }
                        val half = 36.dp.toPx()
                        val left = lerp(from.x - half, 0f, t).coerceAtLeast(0f)
                        val top = lerp(from.y - half, 0f, t).coerceAtLeast(0f)
                        val right = lerp(from.x + half, size.width, t).coerceAtMost(size.width)
                        val bottom = lerp(from.y + half, size.height, t).coerceAtMost(size.height)
                        val width = right - left
                        val line = top + (bottom - top) * swept
                        // 아직 켜지지 않은 화면은 검다. 주사선이 지나간 위쪽만 앱이 그려져 있다.
                        drawRect(Color.Black, Offset(left, top), Size(width, bottom - top))
                        if (swept > 0f) clipRect(left, top, right, line) { this@drawWithContent.drawContent() }
                        if (swept > 0f && swept < 1f) {
                            clipRect(left, top, right, bottom) {
                                // 잔광 두 겹(위로 갈수록 옅다) + 주사선
                                drawRect(ScanGreen.copy(alpha = 0.10f), Offset(left, line - 34.dp.toPx()), Size(width, 34.dp.toPx()))
                                drawRect(ScanGreen.copy(alpha = 0.24f), Offset(left, line - 12.dp.toPx()), Size(width, 12.dp.toPx()))
                                drawRect(ScanGreen, Offset(left, line - 1.dp.toPx()), Size(width, 2.dp.toPx()))
                            }
                        }
                        if (t < 1f) {
                            // 창 테두리: 바깥 검은 줄 + 안쪽 밝은 줄(도톰한 95 창틀)
                            drawRect(Color.Black, Offset(left, top), Size(width, bottom - top), style = Stroke(3.dp.toPx()))
                            drawRect(Paper.copy(alpha = 0.85f), Offset(left, top), Size(width, bottom - top), style = Stroke(1.dp.toPx()))
                        }
                    },
            ) {
                AppHost(shown, state, typing, intents, dialing = dialing)
            }
        }
    }
}

@Composable
fun AppHost(
    nav: PhoneNav,
    state: GameState,
    typing: Boolean,
    intents: GameIntents,
    modifier: Modifier = Modifier,
    dialing: Boolean = false,
) {
    val app = nav.app
    if (app == null) {
        HomeScreen(state, intents, modifier)
        return
    }
    val top = nav.top ?: AppView.Root
    val repo = GameRepository
    val title = when (top) {
        is AppView.Doc -> repo.document(top.id).title
        is AppView.Prof -> repo.profile(top.id).name
        else -> if (app == AppId.MESSENGER) {
            repo.contactName(state) + if (state.contactRevealed) "" else stringResource(R.string.msg_secure_suffix)
        } else {
            app.title
        }
    }
    val ink = remember(state) { InkState.of(state) }
    // 같은 화면에 머무는 동안은 스크롤 위치를 지킨다. 다른 화면으로 가면 맨 위에서 시작.
    val scroll = remember(app, top) { ScrollState(0) }
    val skin = skinOf(app)
    val bodyColor = if (top is AppView.LighthouseOpen) AlertTone.LighthouseWrap else skin.body
    val pad = when {
        app == AppId.ROOM && top == AppView.Root -> 0.dp
        app == AppId.MESSENGER && top == AppView.Root -> emDp(.75f)
        else -> emDp(.85f)
    }
    val pinPad = if (state.pin != null) emDp(3.2f) else 0.dp

    Column(modifier.fillMaxSize().background(Slate)) {
        AppBar(app, skin, title, intents::back)
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(bodyColor)
                .skinPattern(skin),
        ) {
            val bodyWidth = maxWidth
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(start = pad, end = pad, bottom = pad, top = maxOf(pad, pinPad)),
            ) {
                when {
                    top is AppView.Doc -> DocumentView(repo.document(top.id), ink, intents)
                    top is AppView.Prof -> ProfileView(repo.profile(top.id), ink, intents)
                    top is AppView.LighthouseOpen -> LighthouseOpenView()
                    else -> when (app) {
                        AppId.MESSENGER -> MessengerContent(state, typing, ink, bodyWidth, scroll, intents)
                        AppId.WEB, AppId.INSTA, AppId.FACEBOOK -> SearchContent(app, top, state, intents)
                        AppId.PARAN -> ParanContent(top, intents, dialing)
                        AppId.VAULT -> VaultContent(state, ink, intents)
                        AppId.ROOM -> RoomContent(state, intents)
                        AppId.SETTINGS -> SettingsContent(state, intents)
                    }
                }
            }
        }
    }
}

/** 앱 → 겉모습. 문서를 열어도 그 앱의 타이틀바와 바탕은 그대로 남는다. */
fun skinOf(app: AppId): AppSkin = when (app) {
    AppId.MESSENGER -> AppSkins.Messenger
    AppId.WEB -> AppSkins.Web
    AppId.INSTA -> AppSkins.Insta
    AppId.FACEBOOK -> AppSkins.Facebook
    AppId.PARAN -> AppSkins.Paran
    AppId.ROOM -> AppSkins.Room
    AppId.VAULT -> AppSkins.Vault
    AppId.SETTINGS -> AppSkins.Settings
}

/**
 * 타이틀바: [뒤로] [앱 아이콘] 제목 …… [앱 이름표].
 * 바 색과 아래 2dp 강조선, 아이콘, 이름표가 모두 앱마다 달라서 한눈에 구분된다.
 */
@Composable
private fun AppBar(app: AppId, skin: AppSkin, title: String, onBack: () -> Unit) {
    val type = StolenTheme.type
    val backCd = stringResource(R.string.appbar_back_cd)
    Row(
        Modifier
            .fillMaxWidth()
            .height(AppBarHeight)
            .background(skin.bar)
            .edge(skin.accent, 2.dp, Side.BOTTOM)
            .padding(horizontal = emDp(.6f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = stringResource(R.string.appbar_back),
            style = type.keypad.copy(fontSize = ems(1.05f), lineHeight = ems(1.3f), color = skin.accent),
            modifier = Modifier
                .semantics { contentDescription = backCd }
                .border(1.dp, skin.accent.copy(alpha = 0.45f))
                .tap(onClick = onBack)
                .padding(horizontal = emDp(.55f)),
        )
        Spacer(Modifier.width(emDp(.55f)))
        PixelImage(
            PixelArt.icon(app),
            Modifier
                .size(AppBarHeight - 12.dp)
                .border(1.dp, skin.accent.copy(alpha = 0.6f)),
        )
        Spacer(Modifier.width(emDp(.55f)))
        BasicText(
            text = title,
            style = type.ui.copy(fontSize = ems(.86f), fontWeight = FontWeight.Bold, color = Paper),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(emDp(.6f)))
        BasicText(
            text = app.homeLabel,
            style = type.ui.copy(fontSize = ems(.66f), lineHeight = ems(.9f), color = skin.bar, fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier
                .background(skin.accent)
                .padding(horizontal = emDp(.4f), vertical = 1.dp),
        )
    }
}

/** 앱 바탕 무늬. 본문 뒤에 한 번 그리고, 스크롤해도 따라 움직이지 않는다(벽지처럼). */
private fun Modifier.skinPattern(skin: AppSkin): Modifier = this.drawBehind {
    val ink = skin.patternInk
    val px = 1.dp.toPx()
    when (skin.pattern) {
        SkinPattern.NONE -> Unit

        SkinPattern.DOTS -> {
            val step = 10.dp.toPx()
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) {
                    drawRect(ink, Offset(x, y), Size(px * 1.5f, px * 1.5f))
                    x += step
                }
                y += step
            }
        }

        SkinPattern.GRID -> {
            val step = 18.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawRect(ink, Offset(x, 0f), Size(px, size.height))
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawRect(ink, Offset(0f, y), Size(size.width, px))
                y += step
            }
        }

        SkinPattern.MOSAIC -> {
            val cell = 14.dp.toPx()
            var row = 0
            var y = 0f
            while (y < size.height) {
                var col = 0
                var x = 0f
                while (x < size.width) {
                    // 옅은 바둑판: 저해상도 사진 타일 느낌. 글자 뒤가 시끄럽지 않게 한 겹만.
                    if ((row + col) % 2 == 0) drawRect(ink, Offset(x, y), Size(cell, cell))
                    x += cell
                    col++
                }
                y += cell
                row++
            }
        }

        SkinPattern.BRICKS -> {
            val w = 28.dp.toPx()
            val h = 14.dp.toPx()
            var row = 0
            var y = 0f
            while (y < size.height) {
                drawRect(ink, Offset(0f, y), Size(size.width, px))
                var x = if (row % 2 == 0) 0f else w / 2
                while (x < size.width) {
                    drawRect(ink, Offset(x, y), Size(px, h))
                    x += w
                }
                y += h
                row++
            }
        }

        SkinPattern.SCANLINES -> {
            var y = 0f
            while (y < size.height) {
                drawRect(ink, Offset(0f, y), Size(size.width, 1f))
                y += 3f
            }
        }

        SkinPattern.HAZARD -> {
            val step = 22.dp.toPx()
            val band = 8.dp.toPx()
            var x = -size.height
            while (x < size.width) {
                drawLine(ink, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = band)
                x += step
            }
        }

        SkinPattern.PLUSES -> {
            val step = 24.dp.toPx()
            val arm = 3.dp.toPx()
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) {
                    drawRect(ink, Offset(x - arm, y), Size(arm * 2 + px, px))
                    drawRect(ink, Offset(x, y - arm), Size(px, arm * 2 + px))
                    x += step
                }
                y += step
            }
        }
    }
}
