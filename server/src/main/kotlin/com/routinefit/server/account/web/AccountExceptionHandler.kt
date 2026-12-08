package com.routinefit.server.account.web

import com.routinefit.server.account.application.InvalidRefreshTokenException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

// 이 기능의 컨트롤러에만 적용한다. 응답을 여기서 만들어 /error 전달에 기대지 않는다
@RestControllerAdvice(basePackageClasses = [AccountExceptionHandler::class])
class AccountExceptionHandler {
    // 앱은 이 코드를 받았을 때만 저장된 리프레시 토큰을 버린다. 다른 401과 구별되게 본문에 코드를 둔다
    @ExceptionHandler(InvalidRefreshTokenException::class)
    fun invalidRefreshToken(): ResponseEntity<ErrorResponse> =
        ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ErrorResponse(INVALID_REFRESH_TOKEN))

    // 본문 없음, JSON 깨짐, 필드 누락·빈 값
    @ExceptionHandler(HttpMessageNotReadableException::class, InvalidRequestException::class)
    fun invalidRequest(): ResponseEntity<ErrorResponse> = ResponseEntity.badRequest().body(ErrorResponse(INVALID_REQUEST))

    companion object {
        const val INVALID_REFRESH_TOKEN = "INVALID_REFRESH_TOKEN"
        const val INVALID_REQUEST = "INVALID_REQUEST"
    }
}
