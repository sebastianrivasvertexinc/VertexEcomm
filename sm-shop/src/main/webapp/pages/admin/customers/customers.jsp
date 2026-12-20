<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="label.customer.list" text="customers" var="listTitle" />
<admin:catalogueList title="${listTitle}" entity="id"
                     endpoint="/admin/customers/page.html"
                     edit="/admin/customers/customer.html"
                     paged="true"
                     columns="id:label.entity.id,firstName:label.customer.firstname,lastName:label.customer.lastname,email:label.generic.email,country:label.customer.country">
    <jsp:attribute name="filters">
        <label><s:message code="label.customer.firstname" text="firstName" />
            <input type="search" name="firstName" class="form-control">
        </label>
        <label><s:message code="label.customer.lastname" text="lastName" />
            <input type="search" name="lastName" class="form-control">
        </label>
        <label><s:message code="label.generic.email" text="email" />
            <input type="search" name="email" class="form-control">
        </label>
        <label><s:message code="label.customer.country" text="country" />
            <input type="search" name="country" class="form-control">
        </label>
        <button type="submit" class="btn btn-primary">Search</button>
    </jsp:attribute>
</admin:catalogueList>
