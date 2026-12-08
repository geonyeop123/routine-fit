package com.routinefit.server.event.web

import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

// 이 기능의 컨트롤러에만 적용한다. 응답을 여기서 만들어 /error 전달에 기대지 않는다
@RestControllerAdvice(basePackageClasses = [EventExceptionHandler::class])
class EventExceptionHandler {
    // 본문 없음, JSON 깨짐, 묶음 단위 값이 틀림. 앱은 400을 받으면 그 묶음을 버린다(다시 보내도 같은 결과)
    @ExceptionHandler(HttpMessageNotReadableException::class, InvalidEventBatchException::class)
    fun invalidRequest(): ResponseEntity<EventErrorResponse> = ResponseEntity.badRequest().body(EventErrorResponse(INVALID_REQUEST))

    companion object {
        const val INVALID_REQUEST = "INVALID_REQUEST"
    }
}
