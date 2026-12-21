<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="label.payment.title" text="Payment methods" var="listTitle" />
<admin:methodList kind="payment" base="/admin/payments" title="${listTitle}" />
