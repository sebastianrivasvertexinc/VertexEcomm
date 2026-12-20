<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="label.order.title" text="orders" var="listTitle" />
<admin:catalogueList title="${listTitle}" entity="orderId"
                     endpoint="/admin/orders/paging.html"
                     edit="/admin/orders/editOrder.html"
                     paged="true"
                     columns="orderId:label.entity.id,customer:label.customer.name,amount:label.order.total,date:label.order.date,status:label.entity.status,paymentModule:label.order.module">
    <jsp:attribute name="filters">
        <label><s:message code="label.customer.name" text="customer" />
            <input type="search" name="customer" class="form-control">
        </label>
        <label><s:message code="label.order.module" text="paymentModule" />
            <input type="search" name="paymentModule" class="form-control">
        </label>
        <button type="submit" class="btn btn-primary">Search</button>
    </jsp:attribute>
</admin:catalogueList>
