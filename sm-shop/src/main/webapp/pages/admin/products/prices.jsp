<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />

    <s:message code="label.product.prices" text="Product prices" var="listTitle" />
    <admin:catalogueList title="${listTitle} · ${product.sku}" endpoint="/admin/products/prices/paging.html?productId=${product.id}"
                         edit="/admin/products/price/edit.html" editQuery="productId=${product.id}"
                         remove="/admin/products/price/remove.html?productId=${product.id}"
                         entity="priceId" columns="name:label.entity.name,price:label.product.price,specialPrice:label.product.price.special">
        <jsp:attribute name="create">
            <c:url value="/admin/products/price/create.html" var="createPriceUrl">
                <c:param name="productId" value="${product.id}" />
                <c:param name="availabilityId" value="${availability.id}" />
            </c:url>
            <a class="btn btn-primary" href="${createPriceUrl}"><s:message code="label.product.price.create" text="Create price" /></a>
        </jsp:attribute>
    </admin:catalogueList>
</div>
