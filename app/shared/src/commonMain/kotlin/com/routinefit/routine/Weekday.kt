package com.routinefit.routine

enum class Weekday(
    val isoNumber: Int,
    val label: String,
    val fullLabel: String,
) {
    MON(1, "월", "월요일"),
    TUE(2, "화", "화요일"),
    WED(3, "수", "수요일"),
    THU(4, "목", "목요일"),
    FRI(5, "금", "금요일"),
    SAT(6, "토", "토요일"),
    SUN(7, "일", "일요일"),
    ;

    companion object {
        fun fromIso(n: Int): Weekday = entries.firstOrNull { it.isoNumber == n } ?: throw IllegalArgumentException("알 수 없는 요일 번호: $n")
    }
}
