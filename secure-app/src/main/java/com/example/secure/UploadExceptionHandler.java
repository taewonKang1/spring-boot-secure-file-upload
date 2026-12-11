package com.example.secure;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;

/**
 * 업로드 거부를 한곳에서 처리한다.
 * 사용자에게는 짧은 안내만 보여 주고, 서버 로그에는 누가 무엇을 시도했는지 남긴다(보안 이벤트 기록).
 */
@ControllerAdvice
public class UploadExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(UploadExceptionHandler.class);

    private final FileStorageService storage;

    public UploadExceptionHandler(FileStorageService storage) {
        this.storage = storage;
    }

    /** 확장자, 내용, 파일명 검증 실패 -> 400 Bad Request */
    @ExceptionHandler(InvalidFileException.class)
    public ModelAndView invalidFile(InvalidFileException e, HttpServletRequest request) {
        log.warn("업로드 거부 ip={} 사유={}", request.getRemoteAddr(), e.getMessage());
        return errorPage(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** 방어 7: spring.servlet.multipart.max-file-size 초과 -> 413 Content Too Large */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ModelAndView tooLarge(MaxUploadSizeExceededException e, HttpServletRequest request) {
        log.warn("업로드 거부 ip={} 사유=크기 제한 초과", request.getRemoteAddr());
        return errorPage(HttpStatus.CONTENT_TOO_LARGE, "파일 크기가 제한(5MB)을 넘었습니다.");
    }

    private ModelAndView errorPage(HttpStatus status, String message) {
        ModelAndView view = new ModelAndView("index");
        view.setStatus(status);
        view.addObject("error", message);
        view.addObject("files", storage.list());
        return view;
    }
}
