package com.routinefit.rule

val TopLevelLimit = 3

object HolderObject {
    val objectLimit = 5
}

class WithCompanion(
    val allowedCtorProperty: Int,
) {
    companion object {
        const val COMPANION_LIMIT = 7
    }
}
