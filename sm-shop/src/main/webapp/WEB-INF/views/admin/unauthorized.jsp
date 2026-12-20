<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%
    response.setHeader("Cache-Control", "no-cache");
    response.setHeader("Pragma", "no-cache");
    response.setDateHeader("Expires", -1);
%>
<!doctype html>
<html lang="<c:out value="${pageContext.response.locale.language}" default="en" />">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><s:message code="label.storeadministration" text="Store administration" /></title>
    <%@ include file="/common/modernUi.jspf" %>
    <link href="<c:url value="/resources/css/shopizer-admin.css" />" rel="stylesheet">
    <link href="<c:url value="/resources/css/vertex-admin.css" />" rel="stylesheet">
    <link href="<c:url value="/resources/css/admin-workspace.css" />" rel="stylesheet">
</head>
<body class="vertex-admin admin-auth sm">
    <main class="admin-auth-card">
        <header class="admin-panel-header">
            <small>Vertex</small>
            <h1><s:message code="label.storeadministration" text="Store administration" /></h1>
        </header>
        <p role="alert"><s:message code="message.login.duallogin" text="Dual login not authorized on the same browser" /></p>
        <a class="btn btn-primary" href="<c:url value="/admin/logon.html" />"><s:message code="button.label.logon" text="Logon" /></a>
    </main>
</body>
</html>
