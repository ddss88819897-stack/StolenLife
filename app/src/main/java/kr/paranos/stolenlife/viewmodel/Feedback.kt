package kr.paranos.stolenlife.viewmodel

/**
 * ViewModel 이 화면 밖(스피커 · 진동 모터)으로 내보내는 신호.
 * 소리는 이름만 보내고, 실제 소리 모양은 SoundBank 가 정한다.
 */
sealed interface Feedback {
    /**
     * 이름 있는 효과음. 소리의 실제 모양은 [kr.paranos.stolenlife.feedback.SoundBank] 가 정한다.
     * [variant] 는 키패드 숫자 · 앱 종류 · 붕괴 단계처럼 같은 소리의 변형 번호.
     */
    data class Sound(val sfx: Sfx, val gain: Float = 1f, val variant: Int = 0) : Feedback

    data class Haptic(val kind: HapticKind) : Feedback
}

enum class Wave { SQUARE, TRIANGLE, SAWTOOTH, SINE, NOISE }

enum class HapticKind {
    /** 칩 획득: 짧은 틱 */
    TICK,

    /** 오답: 두 번 끊어 울림 */
    DOUBLE_BUZZ,

    /** 3장 엔딩 메신저 폭주: 0.3초마다 한 번씩 */
    FLOOD_PULSE,
}

/**
 * 배경음. 소리 파일 없이 [kr.paranos.stolenlife.feedback.AmbientSynth] 가 실시간으로 합성한다.
 * 엔딩부터는 일부러 끊는다(기획서: "효과음이 끊긴다").
 */
enum class Bgm {
    NONE,

    /** 부팅 화면: 먼바다 파도 + 높은 오르골 */
    TITLE,

    /** 1장 냉동창고: 냉각기 웅웅거림 + 물방울 */
    WAREHOUSE,

    /** 2장 파란여관: 늘어진 테이프 + 오르골 + 벽시계 */
    INN,

    /** 3장 포위망: 심장 박동 + 먼 사이렌 */
    SIEGE,
}

/**
 * 게임에서 나는 효과음 목록.
 * 버튼 반응음은 [UI_CLICK] 하나로 통일하고, 단서 획득([CHIP_GET])과 앱 입장([APP_OPEN])만 따로 만든다.
 */
enum class Sfx {
    /** 모든 버튼 공통: 짧은 딸깍 */
    UI_CLICK,

    /** 독백 타자음 */
    TYPE_TICK,

    /** 단서(키워드) 획득: 종이 스치는 소리 + 위로 올라가는 세 음 */
    CHIP_GET,

    /** 앱 입장. variant = AppId.ordinal, 앱마다 다른 소리 */
    APP_OPEN,

    /** 단서함 열기 */
    DRAWER,

    MSG_WATSON,
    MSG_OTHER,

    /** 경찰 경보 메시지 */
    MSG_ALERT,

    /** [PIN] 고정 */
    PIN_SET,

    /** 대조 실패 */
    PIN_FAIL,

    /** 교차검증 성공 */
    MATCH,

    /** 키패드 숫자. variant = 숫자 */
    KEY_DIGIT,
    KEY_DELETE,
    UNLOCK,
    WRONG_CODE,

    BEACON,
    BEACON_RED,

    /** 파란누리 접속 완료 */
    PARAN_ENTER,

    /** 챕터 카드 */
    CHAPTER,

    /** 속보 도착 */
    NEWS,

    /** 필터 강제 종료를 누르고 있는 동안 */
    PROXY_HOLD,

    /** 필터 붕괴. variant = 단계(0~3) */
    PROXY_COLLAPSE,

    /** 경찰 진입 */
    RAID,

    /** 수갑이 닫힌다: 톱니가 두 번 넘어가고 걸린다 */
    CUFF,

    /** 모뎀 다이얼 */
    MODEM,
}
