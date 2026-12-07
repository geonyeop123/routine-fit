package com.routinefit.rule

class ClassBodyLimit {
    val bodyLimit = 3

    val brokenGetter: Boolean get() = bodyLimit > 2
}
