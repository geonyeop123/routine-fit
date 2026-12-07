package com.routinefit.server.archfixture.layerdirection.sample.domain

import com.routinefit.server.archfixture.layerdirection.sample.application.SampleService

// domain이 application을 참조하는 위반
class BadDomain(
    val service: SampleService,
)
