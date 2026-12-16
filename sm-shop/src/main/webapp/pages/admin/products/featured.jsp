<%@ page session="false" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<c:url var="editorCss" value="/resources/css/storefront-editor.css"><c:param name="v" value="3" /></c:url>
<link rel="stylesheet" href="${editorCss}">
<jsp:include page="/common/adminTabs.jsp" />
<%@ include file="/WEB-INF/jspf/admin/storefront-editor.jspf" %>
