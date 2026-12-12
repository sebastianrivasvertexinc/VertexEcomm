<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />

    <s:message code="label.product.customer.reviews" text="Customer reviews" var="listTitle" />
    <admin:catalogueList title="${listTitle} · ${product.sku}" endpoint="/admin/products/reviews/paging.html?productId=${product.id}"
                         remove="/admin/products/reviews/remove.html" entity="reviewId"
                         columns="description:label.entity.details,rating:label.product.reviews.rating" />
</div>
