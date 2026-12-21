<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<sec:authorize access="hasRole('ADMIN') and fullyAuthenticated" var="canRemoveEntry" />
<s:message code="label.groups.title" text="groups" var="listTitle" />
<admin:catalogueList title="${listTitle}" entity="groupId"
                     endpoint="/admin/groups/paging.html"
                     edit="/admin/groups/editGroup.html"
                     remove="${canRemoveEntry ? '/admin/groups/delete.html' : ''}"
                     columns="groupId:label.entity.id,name:label.entity.name,type:label.entity.type,description:label.entity.details:details" />
