package com.routinefit.server.archfixture.domainpurity.sample.domain

import org.springframework.http.HttpStatus

// domain이 Spring 타입을 참조하는 위반
class BadDomain(
    val status: HttpStatus,
)
