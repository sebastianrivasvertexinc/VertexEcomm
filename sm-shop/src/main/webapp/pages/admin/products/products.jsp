<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="menu.catalogue-products" text="Products" var="listTitle" />
<div class="catalogue-page">
    <admin:catalogueList title="${listTitle}" endpoint="/admin/products/paging.html"
                         edit="/admin/products/editProduct.html" remove="/admin/products/remove.html"
                         entity="productId" columns="name:label.entity.name,sku:label.product.sku,available:label.product.available"
                         paged="true">
        <jsp:attribute name="create">
            <a class="btn btn-primary" href="<c:url value='/admin/products/createProduct.html' />">
                <s:message code="menu.catalogue-products-create" text="Create product" />
            </a>
        </jsp:attribute>
        <jsp:attribute name="filters">
            <%@ include file="/pages/admin/products/catalogueProductFilters.jspf" %>
        </jsp:attribute>
    </admin:catalogueList>
</div>
