<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="UTF-8">
<title>자료실 - 보안 적용 버전</title>
<style>
  body { font-family: "Malgun Gothic", sans-serif; max-width: 720px; margin: 32px auto; color: #222; }
  h1 { font-size: 22px; }
  h2 { font-size: 17px; margin-top: 28px; }
  .tag { font-size: 13px; padding: 2px 10px; border-radius: 10px; background: #dff3e4; color: #0b6b2b; margin-left: 8px; }
  form { padding: 16px; border: 1px solid #ccc; border-radius: 8px; background: #fafafa; }
  .hint { font-size: 13px; color: #666; margin: 8px 0 0; }
  .ok, .err { padding: 10px 14px; border-radius: 8px; margin: 16px 0; }
  .ok { background: #dff3e4; color: #0b6b2b; }
  .err { background: #fde2e2; color: #a40000; }
  ul { line-height: 1.9; }
  .meta { font-size: 13px; color: #666; }
</style>
</head>
<body>
<h1>자료실 <span class="tag">보안 적용 버전 :8081</span></h1>

<c:if test="${not empty message}"><div class="ok"><c:out value="${message}"/></div></c:if>
<c:if test="${not empty error}"><div class="err">업로드 거부: <c:out value="${error}"/></div></c:if>

<form method="post" action="/upload" enctype="multipart/form-data">
  <label>첨부파일 <input type="file" name="file" required></label>
  <button type="submit">업로드</button>
  <p class="hint">허용 형식: png, jpg, jpeg, gif, pdf / 최대 5MB</p>
</form>

<h2>업로드된 파일</h2>
<ul>
  <%-- 파일은 웹 루트 밖에 있으므로 다운로드 컨트롤러(/files/{id})로만 연결한다. 파일명은 c:out 으로 이스케이프한다. --%>
  <c:forEach var="f" items="${files}">
    <li>
      <a href="/files/${f.id()}"><c:out value="${f.originalName()}"/></a>
      <span class="meta">(<c:out value="${f.contentType()}"/>, ${f.size()} bytes, 저장명 <c:out value="${f.storedName()}"/>)</span>
    </li>
  </c:forEach>
  <c:if test="${empty files}">
    <li>아직 업로드된 파일이 없습니다.</li>
  </c:if>
</ul>
</body>
</html>
