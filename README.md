# Spring Boot 파일 업로드 보안 실습

웹셸 업로드 공격이 왜 성립하는지 확인하고, 같은 자료실 기능을 Spring Boot 4.2.0에서 안전하게 다시 구현해 본 기록이다. 대학 웹프로그래밍 수업의 백엔드 보안 과제로 진행했다.

이 저장소에는 **방어를 적용한 버전만** 들어 있다. 실습에 쓴 웹셸 파일, 취약한 애플리케이션, 공격 스크립트는 올리지 않았다.

## 해 본 것

1. 검증 없는 업로드 코드로 자료실을 만들고, 로컬(127.0.0.1)에서 JSP 웹셸을 올려 서버 명령이 실행되는 것을 확인했다.
2. 공격이 성립하는 조건을 세 고리로 정리했다.
3. 세 고리를 각각 끊는 방어 10가지를 구현했다.
4. 같은 공격과 파일명 우회 시도가 모두 막히는지 수동 요청과 자동 테스트 18개로 확인했다.

## 웹셸 업로드가 성립하는 세 고리

| 고리 | 내용 |
| --- | --- |
| 업로드 | 서버가 `.jsp` 같은 실행 가능한 파일을 받아 준다 |
| 저장 | 파일이 웹 루트 안에, 공격자가 아는 이름으로 놓인다 |
| 실행 | URL로 요청하면 서버가 그 파일을 코드로 실행한다 |

취약한 코드는 대략 이런 모양이다. 클라이언트가 보낸 파일명을 그대로 쓰고, 웹 루트 안에 저장하고, 아무것도 검사하지 않는다.

```java
String filename = file.getOriginalFilename();
File dest = new File(servletContext.getRealPath("/uploads"), filename);
file.transferTo(dest);
```

![검증 없는 자료실에 jsp 파일이 그대로 올라간 화면](docs/screenshots/03-vuln-uploaded.png)

## 적용한 방어

| 방어 | 끊는 고리 | 위치 |
| --- | --- | --- |
| 확장자 허용 목록 (png, jpg, jpeg, gif, pdf) | 업로드 | `FileStorageService.ALLOWED_TYPES` |
| 파일명 검사 (허용 문자, 100자 이하) | 업로드 | `FileStorageService.cleanFilename()` |
| 내용 검사 (Apache Tika 매직 바이트) | 업로드 | `FileStorageService.store()` |
| 이미지 재인코딩, 화소 수 상한 | 업로드 | `FileStorageService.reencodeImage()` |
| 서버가 만든 UUID 저장명 | 저장 | `FileStorageService.store()` |
| 웹 루트 밖 저장, 경로 정규화 검사 | 저장 | `app.upload.dir` |
| 다운로드 전용 경로, `nosniff`, `Content-Disposition` | 실행 | `UploadController.download()` |
| JSP 직접 요청 404 | 실행 | `JspDirectAccessConfig` |
| 크기 제한 5MB (413) | 서비스 거부 | `application.properties` |
| 거부 사유 로그, 기본 오류 화면 끄기 | 탐지 | `UploadExceptionHandler` |

화면은 일부러 JSP로 두었다. JSP 엔진이 켜져 있어도 올린 파일이 실행되지 않는다는 것을 보이기 위해서다.

## 확인한 결과

| 시도 | 응답 |
| --- | --- |
| `.jsp` 파일 그대로 업로드 | 400 |
| 확장자만 `.png`로 바꾼 JSP | 400 |
| `Content-Type: image/png` 위조 | 400 |
| `shell.jsp.png`, `SHELL.JSP`, `shell.jsp.`, `shell.jspx`, `../../shell.jsp` | 모두 400 |
| 5.5MB 파일 | 413 |
| 정상 PNG | 302 (UUID 이름으로 웹 루트 밖에 저장) |
| `/uploads/*.jsp` 직접 요청 | 404 |

![확장자만 png로 바꾼 파일을 내용 검사로 거부한 화면](docs/screenshots/10-secure-reject-disguised.png)

![정상 이미지가 UUID 저장명으로 올라간 화면](docs/screenshots/11-secure-accept-png.png)

![JSP 직접 요청이 404로 끝난 화면](docs/screenshots/12-secure-direct-jsp-404.png)

## 실행

JDK 17 이상이 필요하다. Gradle은 Wrapper가 내려받는다.

```
# Windows
gradlew.bat :secure-app:bootRun
gradlew.bat :secure-app:test

# macOS / Linux
./gradlew :secure-app:bootRun
./gradlew :secure-app:test
```

서버는 http://127.0.0.1:8081 에서 열린다. JSP 화면이 `src/main/webapp`에 있어서 `java -jar`가 아니라 `bootRun`으로 실행한다.

## 한계

- 업로드 목록을 메모리에 보관한다. 서버를 다시 띄우면 목록이 비워진다.
- 파일 처리 방어에 집중한 예제라 로그인, 권한 검사, CSRF 방어가 없다. 실제 서비스에는 Spring Security를 함께 적용해야 한다.
- 운영 환경이라면 JSP 엔진을 빼고, 저장소를 별도 서버나 객체 스토리지로 분리하고, 업로드 파일을 백신으로 검사하는 것이 맞다.

## 환경

Spring Boot 4.2.0, 내장 Tomcat 11.0, Apache Tika 4.3.0, Gradle 8.14.4. Windows 11과 JDK 21에서 빌드와 테스트 18개 통과를 확인했다. macOS와 Linux에서는 실행해 보지 않았다.

## 참고

- [OWASP File Upload Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/File_Upload_Cheat_Sheet.html)
- [CWE-434: Unrestricted Upload of File with Dangerous Type](https://cwe.mitre.org/data/definitions/434.html)
- [KISA 소프트웨어 개발보안 가이드](https://www.kisa.or.kr/2060204/form?postSeq=5)
