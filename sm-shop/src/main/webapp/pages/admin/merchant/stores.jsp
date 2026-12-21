<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="label.store.list" text="stores" var="listTitle" />
<admin:catalogueList title="${listTitle}" entity="storeId"
                     endpoint="/admin/store/paging.html"
                     edit="/admin/store/editStore.html"
                     remove="/admin/store/remove.html"
                     columns="storeId:label.entity.id,code:label.entity.code,name:label.entity.name,email:label.generic.email" />
