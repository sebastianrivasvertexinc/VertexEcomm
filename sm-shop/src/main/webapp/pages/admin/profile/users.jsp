<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<sec:authorize access="hasRole('ADMIN') and fullyAuthenticated" var="canRemoveEntry" />
<s:message code="menu.users" text="users" var="listTitle" />
<admin:catalogueList title="${listTitle}" entity="userId"
                     endpoint="/admin/users/paging.html"
                     edit="/admin/users/displayStoreUser.html"
                     remove="${canRemoveEntry ? '/admin/users/remove.html' : ''}"
                     columns="userId:label.entity.id,name:label.entity.name,email:label.generic.email,active:label.entity.active" />
