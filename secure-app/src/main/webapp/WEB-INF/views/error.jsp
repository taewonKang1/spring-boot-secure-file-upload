<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="UTF-8">
<title>오류</title>
<style>
  body { font-family: "Malgun Gothic", sans-serif; max-width: 720px; margin: 32px auto; color: #222; }
  h1 { font-size: 22px; }
  .code { color: #666; }
</style>
</head>
<body>
<%-- 프레임워크 기본 오류 화면(Whitelabel) 대신 쓰는 공통 오류 화면. 상태 코드 외의 내부 정보는 보여 주지 않는다. --%>
<h1>요청을 처리할 수 없습니다</h1>
<p class="code">상태 코드: <c:out value="${status}"/></p>
<p><a href="/">자료실로 돌아가기</a></p>
</body>
</html>
