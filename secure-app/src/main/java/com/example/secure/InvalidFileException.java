package com.example.secure;

/** 업로드 검증에 실패했을 때 던지는 예외. UploadExceptionHandler 가 HTTP 400 으로 바꾼다. */
public class InvalidFileException extends RuntimeException {

    public InvalidFileException(String message) {
        super(message);
    }
}
