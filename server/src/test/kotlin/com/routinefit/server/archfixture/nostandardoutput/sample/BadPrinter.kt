package com.routinefit.server.archfixture.nostandardoutput.sample

// 표준 출력 위반
class BadPrinter {
    fun out() {
        println("hello")
    }

    fun err() {
        System.err.println("hello")
    }

    fun trace(e: Exception) {
        e.printStackTrace()
    }
}
