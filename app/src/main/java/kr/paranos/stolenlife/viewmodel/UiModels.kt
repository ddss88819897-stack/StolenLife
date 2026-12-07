package kr.paranos.stolenlife.viewmodel

import kr.paranos.stolenlife.data.AppId
import kr.paranos.stolenlife.data.ChapterCard
import kr.paranos.stolenlife.data.Chip
import kr.paranos.stolenlife.data.ChipFilter
import kr.paranos.stolenlife.data.Deduction
import kr.paranos.stolenlife.data.DocId
import kr.paranos.stolenlife.data.Inline
import kr.paranos.stolenlife.data.LockId
import kr.paranos.stolenlife.data.ParanBoard
import kr.paranos.stolenlife.data.PinnedEvidence
import kr.paranos.stolenlife.data.ProfileId

/*
 * 화면 전용 상태. 저장하지 않는다(웹판의 NAV · DR · fresh · 오버레이 · 토스트에 해당).
 * 저장되는 진행 상황은 data.GameState 쪽에 있다.
 */

/** 앱 안에서 쌓이는 화면 하나. 웹판 NAV.stack 의 { v: ... } 객체. */
sealed interface AppView {
    /** 앱 첫 화면(메신저 대화 · 검색창 · 터미널 · 금고 · 203호 · 설정) */
    data object Root : AppView
    data class Results(val chip: Chip) : AppView
    data class Doc(val id: DocId) : AppView
    data class Prof(val id: ProfileId) : AppView

    /** 엔딩: @lighthouse_1998 비공개 계정이 열린 화면 */
    data object LighthouseOpen : AppView

    /** 파란누리 터미널: 접속 직후 / 동호회 메뉴 / 게시판 */
    data object ParanConnected : AppView
    data object ParanMenu : AppView
    data class Board(val board: ParanBoard) : AppView
}

/** [app] 이 null 이면 홈 런처. */
data class PhoneNav(val app: AppId? = null, val stack: List<AppView> = emptyList()) {
    val atHome: Boolean get() = app == null
    val top: AppView? get() = stack.lastOrNull()
}

/** 단서함 바텀시트. [target] 은 칩을 눌렀을 때 바로 검색할 앱. [dot] 은 내비게이션 바의 붉은 점. */
data class DrawerUi(
    val open: Boolean = false,
    val target: AppId? = null,
    /** 검색 앱 밖(홈 · 문서 등)에서 열었다: 맨 위에 '어디서 검색할까' 앱 고르기 줄을 보여 준다. */
    val choosing: Boolean = false,
    /** 앱을 안 고르고 칩을 누를 때마다 1씩 오른다. 화면은 '어디서 검색할까' 줄을 붉게 흔든다(독백 바는 서랍에 가려서). */
    val nudge: Int = 0,
    val filter: ChipFilter = ChipFilter.ALL,
    val dot: Boolean = false,
)

sealed interface ToastContent {
    /** `[MSG] WATSON 문은 내가 열었다.` */
    /** 같은 사람이 연달아 보낸 메시지는 토스트 한 장으로 묶고 [count] 를 올린다. */
    data class Message(val contact: String, val text: String, val count: Int = 1) : ToastContent

    /** `[FILE] 단서 획득 오병철` */
    data class ChipAcquired(val chip: Chip) : ToastContent

    /** `[SPAM] …` */
    data class Spam(val text: String) : ToastContent

    /** `[WARN] 복원된 문서 3건 — …` */
    data class Restored(val titles: List<String>) : ToastContent
}

sealed interface ToastAction {
    data object OpenMessenger : ToastAction
    data object OpenSettings : ToastAction
    data class Say(val lines: List<String>) : ToastAction
}

data class Toast(val id: Long, val content: ToastContent, val action: ToastAction? = null)

/** 화면 전체를 덮는 창. 하나만 뜬다(웹판 #ov). */
sealed interface Overlay {
    data class Chapter(val card: ChapterCard, val clock: String, val afterMidnight: Boolean) : Overlay

    /** [shake] 는 오답마다 1씩 오른다. 화면은 값이 바뀔 때 좌우로 흔든다. */
    data class Keypad(
        val lock: LockId,
        val entry: String = "",
        val fails: Int = 0,
        val shake: Int = 0,
    ) : Overlay

    data class CrossCheck(
        val a: PinnedEvidence,
        val bText: String,
        val bSource: String,
        val conclusion: String,
        val clock: String,
        val deduction: Deduction,
    ) : Overlay

    data object Otp : Overlay

    /** 지난 독백 목록('0419 // 내면 기록'). 바깥을 누르면 닫힌다. */
    data class MonologueLog(val lines: List<String>) : Overlay
    data object ResetConfirm : Overlay

    data class Fin(val searches: Int, val deductions: Int, val contacts: Int, val logs: Int) : Overlay
}

sealed interface KeypadKey {
    data class Digit(val value: Int) : KeypadKey
    data object Delete : KeypadKey
    data object Enter : KeypadKey
}

/** 붉은 밑줄 문장을 눌렀을 때 뜨는 작은 메뉴의 항목 */
enum class PinOption { SET, CLEAR, MATCH, REPLACE }

data class PinMenu(val pin: Inline.PinRef, val source: String, val options: List<PinOption>)

/**
 * 일회성 시각 효과. 값이 바뀔 때마다 화면이 한 번 재생한다.
 * [beaconRed] 는 다음 비콘 신호 전까지 붉은 색을 유지한다(웹판 #beacon.red).
 */
data class Fx(
    val burst: Int = 0,
    val flash: Int = 0,
    val beacon: Int = 0,
    val beaconRed: Boolean = false,
    val shake: Int = 0,
)

/**
 * 엔딩 컷신(경찰 진입 → FIN)의 장면. 그림은 ui/screens/Ending.kt 가 그린다.
 * CUFF 부터 FIRE 까지는 마지막 독백의 줄마다 한 장면씩 넘어간다.
 */
enum class RaidStage {
    /** 쾅—! 문이 터진다 */
    BANG,

    /** "경찰이다!" 문간의 그림자와 손전등 */
    SHOUT,

    /** 떨어진 폰 위로 오른손, 손목에 수갑 */
    CUFF,

    /** 손전등이 맺힌 눈이 감긴다 */
    EYES,

    /** 창밖의 먼 섬. 연도가 1998 로 되감긴다 */
    WINDOW,

    /** 불타는 등대 */
    FIRE,

    /** 불길이 잦아들고 등불이 꺼진다 */
    LIGHTS_OUT,

    /** 어둠. 이 위로 FIN 이 뜬다 */
    DARK,
}

data class PhoneUi(
    val nav: PhoneNav = PhoneNav(),
    val drawer: DrawerUi = DrawerUi(),
    /** 방금 얻은 칩. 단서함에서 4초 동안 반짝인다. */
    val freshChips: Set<Chip> = emptySet(),
    val toasts: List<Toast> = emptyList(),
    val overlay: Overlay? = null,
    val pinMenu: PinMenu? = null,
    /** 메신저 '입력 중…' */
    val typing: Boolean = false,
    /** 새 게임을 누른 뒤 프롤로그 컷신(독방의 20년)이 흐르는 중. 끝나거나 건너뛰면 1장이 시작된다. */
    val prologue: Boolean = false,
    /** 파란누리 모뎀이 전화를 걸고 있다(ATDT ~ CONNECT 사이). 터미널이 접속 과정을 한 줄씩 찍는다. */
    val dialing: Boolean = false,
    /** 엔딩 연출 중 입력 차단(웹판 LOCK) */
    val locked: Boolean = false,
    val fx: Fx = Fx(),
    val raid: RaidStage? = null,
    /** 엔딩: 독백 바에 '눌러서 계속 ▼' 를 띄우고 플레이어의 탭을 기다리는 중 */
    val prompt: Boolean = false,
    /** FIN 에서 '대화 다시 보기' 로 엔딩 메신저를 다시 읽는 중 */
    val reviewing: Boolean = false,
)

/** 독백 바. 26ms 마다 바뀌므로 PhoneUi 와 따로 흘린다. */
data class MonologueUi(
    val text: String = "",
    /** 한 글자씩 찍는 중 → 오실로스코프 진폭이 커진다 */
    val talking: Boolean = false,
    /** 뒤에 줄이 더 남았다 → ▼ */
    val more: Boolean = false,
)

/** 부팅 화면이 알아야 할 것: 이어하기 버튼을 보일지 */
data class BootInfo(val loaded: Boolean = false, val canContinue: Boolean = false)
