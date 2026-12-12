<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.fmt" prefix="fmt" %>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Upload too large</title>
    <%@ include file="/common/modernUi.jspf" %>
</head>
<body>
    <main class="container py-4">
        <h1>Upload too large</h1>
        <p>Go back to the form and choose smaller files or upload fewer files at a time.</p>
        <c:if test="${uploadFileLimit.toBytes() gt 0}">
            <p>File limit: <fmt:formatNumber value="${uploadFileLimit.toBytes() / 1048576}" maxFractionDigits="2" /> MiB per file.</p>
        </c:if>
        <c:if test="${uploadRequestLimit.toBytes() gt 0}">
            <p>Submission limit: <fmt:formatNumber value="${uploadRequestLimit.toBytes() / 1048576}" maxFractionDigits="2" /> MiB total.</p>
        </c:if>
        <button type="button" class="btn btn-primary" onclick="history.back()">Back to the form</button>
        <a class="btn btn-link" href="<c:url value='/admin/home.html' />">Admin home</a>
    </main>
</body>
</html>
