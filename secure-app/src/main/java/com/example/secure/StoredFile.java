package com.example.secure;

import java.util.UUID;

/**
 * 업로드된 파일의 메타데이터.
 *
 * @param id           서버가 발급한 식별자. 다운로드 주소(/files/{id})에 쓴다.
 * @param originalName 사용자가 올린 원본 파일명. 화면 표시와 다운로드 이름에만 쓴다.
 * @param storedName   디스크에 저장한 이름({UUID}.{검증된 확장자}). 원본 파일명과 무관하다.
 * @param contentType  서버가 파일 내용으로 판별해 확정한 MIME 타입.
 * @param size         저장된 파일 크기(바이트).
 */
public record StoredFile(UUID id, String originalName, String storedName, String contentType, long size) {

    public boolean isImage() {
        return contentType.startsWith("image/");
    }
}
