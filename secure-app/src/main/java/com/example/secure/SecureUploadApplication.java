package com.example.secure;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * [보안 적용 버전] 자료실 애플리케이션 시작 클래스.
 * 기능은 취약한 버전과 같고, 업로드 처리 방식만 다르다.
 */
@SpringBootApplication
public class SecureUploadApplication {

    public static void main(String[] args) {
        SpringApplication.run(SecureUploadApplication.class, args);
    }
}
