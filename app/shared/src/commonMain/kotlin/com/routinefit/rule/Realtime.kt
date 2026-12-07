package com.routinefit.rule

/** 앱 규칙이 실시간으로 필요한 이유. */
enum class RealtimeReason {
    /** 위젯이 네트워크 없이 그리는 값(자정 전환 포함). */
    WIDGET,

    /** 기기에 미리 예약하는 알림 문구. */
    NOTIFICATION,

    /** 체크한 순간 화면에 바뀌어야 하는 값. */
    CHECK_FEEDBACK,
}

/**
 * 앱 규칙은 실시간 이유가 있을 때만 둔다. 나머지 판정은 서버가 하고 동기화 응답으로 내려준다.
 * `confirmedBy`는 서버가 이 값을 확정해 내려주는 동기화 응답 필드 이름이다.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.SOURCE)
annotation class Realtime(
    val reason: RealtimeReason,
    val confirmedBy: String,
)
