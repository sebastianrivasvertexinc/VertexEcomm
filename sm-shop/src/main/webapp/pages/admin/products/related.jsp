<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />
    <header class="catalogue-heading">
        <h3><s:message code="label.product.related.title" text="Related items" /> · <c:out value="${product.sku}" /></h3>
    </header>
    <div class="admin-page-grid catalogue-group" data-catalogue-group>
        <admin:catalogueList title="Find products" endpoint="/admin/products/paging.html"
                             add="/admin/catalogue/related/addItem.html?baseProductId=${product.id}"
                             addLabel="Add related item" exclude="${product.id}"
                             entity="productId" columns="name:label.entity.name,sku:label.product.sku" paged="true">
            <jsp:attribute name="filters">
                <%@ include file="/pages/admin/products/catalogueProductFilters.jspf" %>
            </jsp:attribute>
        </admin:catalogueList>
        <admin:catalogueList title="Related products" endpoint="/admin/catalogue/related/paging.html?productId=${product.id}"
                             remove="/admin/catalogue/related/removeItem.html?baseProductId=${product.id}"
                             edit="/admin/products/editProduct.html" entity="productId" columns="name:label.entity.name,sku:label.product.sku" />
    </div>
</div>
