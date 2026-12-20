<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="menu.customer-options-values-list" text="Customer option values" var="listTitle" />
<admin:catalogueList title="${listTitle}" entity="id"
                     endpoint="/admin/customers/options/values/paging.html"
                     edit="/admin/customers/options/values/edit.html"
                     remove="/admin/customers/options/values/remove.html"
                     columns="id:label.entity.id,code:label.entity.code,name:label.entity.name" />
