package com.routinefit.server.sync.web

import com.routinefit.server.sync.application.UnknownSyncAccountException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

// 이 기능의 컨트롤러에만 적용한다. 응답을 여기서 만들어 /error 전달에 기대지 않는다
@RestControllerAdvice(basePackageClasses = [SyncExceptionHandler::class])
class SyncExceptionHandler {
    // 본문 없음, JSON 깨짐, 묶음 모양이 틀림. 앱은 400을 받으면 그 묶음을 버린다(다시 보내도 같은 결과)
    @ExceptionHandler(HttpMessageNotReadableException::class, InvalidSyncRequestException::class)
    fun invalidRequest(): ResponseEntity<SyncErrorResponse> = ResponseEntity.badRequest().body(SyncErrorResponse(INVALID_REQUEST))

    // 서명은 맞아도 계정이 없거나 삭제됐으면 GET /accounts/me와 같은 401을 준다
    @ExceptionHandler(UnknownSyncAccountException::class)
    fun unknownAccount(): ResponseEntity<Void> = invalidToken()

    companion object {
        const val INVALID_REQUEST = "INVALID_REQUEST"

        fun <T : Any> invalidToken(): ResponseEntity<T> =
            ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, """Bearer error="invalid_token"""")
                .build()
    }
}
