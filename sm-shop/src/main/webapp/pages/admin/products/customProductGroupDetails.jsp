<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <header class="catalogue-heading">
        <h3><c:out value="${group}" /></h3>
        <a class="btn btn-outline-secondary" href="<c:url value='/admin/products/groups/list.html' />">Custom groups</a>
    </header>
    <div class="admin-page-grid catalogue-group" data-catalogue-group>
        <admin:catalogueList title="Find products" endpoint="/admin/products/paging.html"
                             add="/admin/products/group/details/addItem.html" groupCode="${group}"
                             entity="productId" columns="name:label.entity.name,sku:label.product.sku" paged="true">
            <jsp:attribute name="filters">
                <%@ include file="/pages/admin/products/catalogueProductFilters.jspf" %>
            </jsp:attribute>
        </admin:catalogueList>
        <admin:catalogueList title="Products in this group" endpoint="/admin/products/group/details/paging.html"
                             remove="/admin/products/group/details/removeItem.html" groupCode="${group}"
                             edit="/admin/products/editProduct.html" entity="productId" columns="name:label.entity.name,sku:label.product.sku" />
    </div>
</div>
