<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="label.permissions.title" text="permissions" var="listTitle" />
<admin:catalogueList title="${listTitle}" entity="permissionId"
                     endpoint="/admin/permissions/paging.html"
                     columns="permissionId:label.entity.id,name:label.entity.name" />
