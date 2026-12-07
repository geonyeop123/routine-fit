package com.routinefit.server.archfixture.nofieldinjection.sample

import org.springframework.beans.factory.annotation.Autowired

class Dependency

// 필드 주입 위반
class BadInjected {
    @Autowired
    lateinit var dependency: Dependency
}
