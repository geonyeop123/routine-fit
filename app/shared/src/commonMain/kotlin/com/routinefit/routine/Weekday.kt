package com.routinefit.routine

enum class Weekday(
    val isoNumber: Int,
    val label: String,
) {
    MON(1, "월"),
    TUE(2, "화"),
    WED(3, "수"),
    THU(4, "목"),
    FRI(5, "금"),
    SAT(6, "토"),
    SUN(7, "일"),
    ;

    companion object {
        fun fromIso(n: Int): Weekday = entries.firstOrNull { it.isoNumber == n } ?: throw IllegalArgumentException("알 수 없는 요일 번호: $n")
    }
}
