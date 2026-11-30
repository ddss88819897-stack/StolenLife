package kr.paranos.stolenlife.ui.theme

import android.content.res.AssetManager
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kr.paranos.stolenlife.R

/*
 * ─────────────────────────────────────────────────────────────────────────────
 *  서체 적용 가이드
 * ─────────────────────────────────────────────────────────────────────────────
 *  역할        | 웹 프로토타입                     | 앱
 *  ------------+-----------------------------------+--------------------------------------
 *  문서 명조   | Nanum Myeongjo                    | res/font/nanum_myeongjo_*.otf (동봉)
 *  UI 본문     | IBM Plex Mono + Nanum Gothic Coding| assets/fonts/Galmuri11*.ttf
 *  픽셀 포인트 | DungGeunMo                        | assets/fonts/DungGeunMo.ttf
 *
 *  1) 나눔명조(Regular · ExtraBold)는 프로젝트에 이미 들어 있다. 공문서 · 기사 · 일기 · 챕터 제목.
 *
 *  2) 둥근모꼴(DungGeunMo)은 TTF 를 받아 아래 경로에 그대로 넣으면 다음 실행부터 적용된다.
 *        app/src/main/assets/fonts/DungGeunMo.ttf
 *     시계 · 키패드 · 1998 터미널 · FIN · 내비게이션 글리프가 이 서체를 쓴다.
 *     배포 전에 라이선스 문서(OFL)를 함께 넣을 것.
 *
 *  3) UI 본문은 갈무리11(픽셀). 1998 폰 화면 느낌을 살리면서도 둥근모꼴보다 획이 얇아
 *     긴 메신저 · 독백도 읽기 편하다. 굵은체가 따로 있어 제목 · 이름표에 쓴다.
 *        app/src/main/assets/fonts/Galmuri11.ttf
 *        app/src/main/assets/fonts/Galmuri11-Bold.ttf
 *
 *  2)·3)이 없으면 시스템 고정폭(FontFamily.Monospace)으로 대체되고, 앱은 정상 동작한다.
 *  res/font 대신 assets 를 쓰는 이유가 이것이다. 파일이 없어도 컴파일이 깨지지 않는다.
 * ─────────────────────────────────────────────────────────────────────────────
 */

/** 동봉된 나눔명조. W700 요청은 ExtraBold 로, W400 이하는 Regular 로 매칭된다. */
val DocSerif = FontFamily(
    Font(R.font.nanum_myeongjo_regular, FontWeight.Normal),
    Font(R.font.nanum_myeongjo_extrabold, FontWeight.ExtraBold),
)

/** 선택 서체의 assets 경로. 파일명은 대소문자까지 정확해야 한다. */
object OptionalFontFiles {
    const val DIRECTORY = "fonts"
    const val UI_REGULAR = "Galmuri11.ttf"
    const val UI_BOLD = "Galmuri11-Bold.ttf"
    const val PIXEL = "DungGeunMo.ttf"
}

@Immutable
class StolenFonts(
    val ui: FontFamily,
    val doc: FontFamily,
    val pixel: FontFamily,
    /** 둥근모꼴이 실제로 들어 있는지. 없으면 픽셀 텍스트의 자간을 조금 줄인다. */
    val hasPixelFace: Boolean,
)

/** assets/fonts 를 한 번 훑어 있는 서체만 골라 패밀리를 만든다. 테마 생성 시 한 번 호출. */
fun loadStolenFonts(assets: AssetManager): StolenFonts {
    fun listing(dir: String): Set<String> = runCatching { assets.list(dir)?.toSet() }.getOrNull().orEmpty()
    val inFontsDir = listing(OptionalFontFiles.DIRECTORY)
    // assets 바로 아래에 넣어도 찾는다(fonts 폴더를 빠뜨리기 쉽다).
    val inRoot = listing("")

    fun asset(file: String, weight: FontWeight): Font? = when (file) {
        in inFontsDir -> Font("${OptionalFontFiles.DIRECTORY}/$file", assets, weight)
        in inRoot -> Font(file, assets, weight)
        else -> null
    }

    val uiFaces = listOfNotNull(
        asset(OptionalFontFiles.UI_REGULAR, FontWeight.Normal),
        asset(OptionalFontFiles.UI_BOLD, FontWeight.Bold),
    )
    val pixelFace = asset(OptionalFontFiles.PIXEL, FontWeight.Normal)

    return StolenFonts(
        ui = if (uiFaces.isEmpty()) FontFamily.Monospace else FontFamily(uiFaces),
        doc = DocSerif,
        pixel = pixelFace?.let { FontFamily(it) } ?: FontFamily.Monospace,
        hasPixelFace = pixelFace != null,
    )
}

/**
 * 화면 역할별 글자 스타일. Material 의 bodyMedium 같은 이름 대신 쓰임새로 부른다.
 * 기준 크기 13sp 는 웹판 clamp(11px, 3.6cqw, 17px)를 360dp 폭 폰에 대입한 값이다.
 */
@Immutable
data class StolenTypography(
    /** 바 · 버튼 · 메신저 본문 */
    val ui: TextStyle,
    /** 검색 결과 출처 · 보조 설명 */
    val uiSmall: TextStyle,
    /** [PER] 같은 말머리 · 상태바 · 관리번호. 자간을 넓혀 관공서 서식 느낌을 낸다. */
    val tag: TextStyle,
    /** 문서 본문 (명조) */
    val docBody: TextStyle,
    /** 문서 제목 (명조 ExtraBold) */
    val docTitle: TextStyle,
    /** 문서 상단 출처 줄 · 표 왼쪽 칸 */
    val docMeta: TextStyle,
    /** 챕터 카드 · 부팅 타이틀 */
    val chapterTitle: TextStyle,
    /** 독백 바 */
    val monologue: TextStyle,
    /** 홈 시계 */
    val clock: TextStyle,
    /** 키패드 숫자 · 내비게이션 글리프 */
    val keypad: TextStyle,
    /** 키패드 표시창 */
    val keypadDisplay: TextStyle,
    /** 1998 터미널 · 부팅 BIOS */
    val terminal: TextStyle,
    /** FIN */
    val fin: TextStyle,
)

/**
 * 글자 크기 배율. 웹판 수치를 그대로 옮긴 1.0 은 폰에서 너무 작다는 플레이 피드백으로 키웠다.
 * [kr.paranos.stolenlife.ui.components.ems] 의 기준값도 같은 비율로 맞춰져 있다.
 */
const val TYPE_SCALE = 1.2f

fun stolenTypography(fonts: StolenFonts): StolenTypography {
    val pixelTracking = if (fonts.hasPixelFace) 0.04.em else 0.em
    return StolenTypography(
        ui = TextStyle(fontFamily = fonts.ui, fontSize = (13f * TYPE_SCALE).sp, lineHeight = (19.5f * TYPE_SCALE).sp),
        uiSmall = TextStyle(fontFamily = fonts.ui, fontSize = (10.5f * TYPE_SCALE).sp, lineHeight = (15f * TYPE_SCALE).sp),
        tag = TextStyle(fontFamily = fonts.ui, fontSize = (9.5f * TYPE_SCALE).sp, lineHeight = (12f * TYPE_SCALE).sp, letterSpacing = 0.12.em),
        docBody = TextStyle(fontFamily = fonts.doc, fontSize = (13f * TYPE_SCALE).sp, lineHeight = (22f * TYPE_SCALE).sp),
        docTitle = TextStyle(
            fontFamily = fonts.doc,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (14f * TYPE_SCALE).sp,
            lineHeight = (20f * TYPE_SCALE).sp,
        ),
        docMeta = TextStyle(fontFamily = fonts.ui, fontSize = (9f * TYPE_SCALE).sp, lineHeight = (13f * TYPE_SCALE).sp, letterSpacing = 0.02.em),
        chapterTitle = TextStyle(
            fontFamily = fonts.doc,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (25f * TYPE_SCALE).sp,
            lineHeight = (32f * TYPE_SCALE).sp,
        ),
        monologue = TextStyle(fontFamily = fonts.ui, fontSize = (11.5f * TYPE_SCALE).sp, lineHeight = (17.5f * TYPE_SCALE).sp),
        clock = TextStyle(fontFamily = fonts.pixel, fontSize = (35f * TYPE_SCALE).sp, lineHeight = (35f * TYPE_SCALE).sp, letterSpacing = pixelTracking),
        keypad = TextStyle(fontFamily = fonts.pixel, fontSize = (15f * TYPE_SCALE).sp, lineHeight = (18f * TYPE_SCALE).sp),
        keypadDisplay = TextStyle(fontFamily = fonts.pixel, fontSize = (19f * TYPE_SCALE).sp, lineHeight = (24f * TYPE_SCALE).sp, letterSpacing = 0.24.em),
        terminal = TextStyle(fontFamily = fonts.pixel, fontSize = (11f * TYPE_SCALE).sp, lineHeight = (18f * TYPE_SCALE).sp, letterSpacing = pixelTracking),
        fin = TextStyle(fontFamily = fonts.pixel, fontSize = (36f * TYPE_SCALE).sp, lineHeight = (40f * TYPE_SCALE).sp, letterSpacing = 0.5.em),
    ).flowed()
}

/** ModalBottomSheet 같은 Material 컴포넌트가 기본값으로 집어 가는 슬롯만 최소 매핑. */
fun StolenTypography.asMaterial(): Typography = Typography(
    bodyLarge = ui,
    bodyMedium = ui,
    bodySmall = uiSmall,
    labelLarge = ui,
    labelMedium = uiSmall,
    labelSmall = tag,
    titleMedium = docTitle,
    titleLarge = chapterTitle,
    displaySmall = clock,
)

/**
 * 한글 줄바꿈 규칙. 기본값은 글자 단위로 끊어서 "불렀\n다." 처럼 한 글자만 다음 줄로 떨어진다.
 * 어절(띄어쓰기) 단위로 끊고([WordBreak.Phrase], Android 13+), 짧은 글은 줄 길이를 고르게 맞춘다.
 */
private val ParagraphFlow = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase)
private val ShortFlow = LineBreak(LineBreak.Strategy.Balanced, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase)

/**
 * 줄 높이 안에서 글자를 가운데 두고 위아래 여백을 자르지 않는다.
 * Compose 기본값(Trim.Both)은 첫 줄 위 · 끝 줄 아래 여백을 잘라서, 한 줄짜리 글이 연달아 놓이면 서로 붙어 보인다.
 */
private val Breathing = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** 본문 글에 줄바꿈 규칙과 줄 여백을 입힌다. 문서 뷰처럼 TextStyle 을 새로 만드는 곳에서도 쓴다. */
fun TextStyle.flowing(short: Boolean = false): TextStyle =
    copy(lineBreak = if (short) ShortFlow else ParagraphFlow, lineHeightStyle = Breathing, localeList = Korean)

/**
 * 어절 단위 줄바꿈은 글의 언어가 한국어일 때만 켜진다. 폰 언어가 영어여도 같은 줄바꿈이 나오도록 못박는다.
 */
private val Korean = LocaleList("ko-KR")

private fun StolenTypography.flowed() = copy(
    ui = ui.flowing(),
    uiSmall = uiSmall.flowing(),
    tag = tag.flowing(short = true),
    docBody = docBody.flowing(),
    docTitle = docTitle.flowing(short = true),
    docMeta = docMeta.flowing(),
    chapterTitle = chapterTitle.flowing(short = true),
    // 독백은 두 줄을 넘지 않는 짧은 글이라 줄 길이를 맞춘다.
    monologue = monologue.flowing(short = true),
    clock = clock.flowing(short = true),
    keypad = keypad.flowing(short = true),
    keypadDisplay = keypadDisplay.flowing(short = true),
    terminal = terminal.flowing(),
    fin = fin.flowing(short = true),
)
