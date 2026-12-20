<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="menu.shipping-methods" text="Shipping methods" var="listTitle" />
<admin:methodList kind="shipping" base="/admin/shipping" title="${listTitle}" />
