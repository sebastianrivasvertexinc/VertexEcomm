<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="menu.customer-options" text="Customer options" var="listTitle" />
<admin:catalogueList title="${listTitle}" entity="id"
                     endpoint="/admin/customers/options/paging.html"
                     edit="/admin/customers/options/edit.html"
                     remove="/admin/customers/options/remove.html"
                     columns="id:label.entity.id,name:label.entity.name,type:label.entity.type,active:label.entity.active,public:label.entity.public" />
