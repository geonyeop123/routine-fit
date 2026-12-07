package com.routinefit.server.archfixture.featureboundary.alpha.application

import com.routinefit.server.archfixture.featureboundary.beta.domain.BetaDomain

// 다른 기능의 domain을 직접 참조하는 위반
class BadCaller(
    val other: BetaDomain,
)
