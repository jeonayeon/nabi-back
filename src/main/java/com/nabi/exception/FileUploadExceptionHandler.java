package com.nabi.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class FileUploadExceptionHandler {

    // 파일 업로드 용량 초과 예외 처리
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException e) {

        Map<String, Object> response = new LinkedHashMap<>();

        response.put("status", 413);
        response.put("error", "Payload Too Large");
        response.put("message",
                "파일당 10MB 또는 전체 요청 55MB의 용량 제한을 초과했습니다.");

        return new ResponseEntity<>(
                response, HttpStatus.PAYLOAD_TOO_LARGE);
    }
}