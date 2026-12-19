<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="menu.catalogue-products" text="Products" var="listTitle" />
<c:set var="canCopyFromHq" value="${requestScope.ADMIN_STORE.code ne 'DEFAULT'}" />
<c:choose>
    <c:when test="${canCopyFromHq}">
        <s:message code="message.product.catalogue.empty.local" text="This store has no products yet. Choose Create product or Copy products from HQ to get started." var="emptyMessage" />
    </c:when>
    <c:otherwise>
        <s:message code="message.product.catalogue.empty" text="This store has no products yet. Choose Create product to add your first product." var="emptyMessage" />
    </c:otherwise>
</c:choose>
<div class="catalogue-page">
    <c:if test="${not empty hqCopyResult}">
        <div class="alert alert-info mb-3" role="status">
            <c:out value="${hqCopyResult.copied()}" /> copied as unavailable drafts.
            <c:if test="${hqCopyResult.skipped() gt 0}"><c:out value="${hqCopyResult.skipped()}" /> skipped because the SKU already exists in this store.</c:if>
            <c:if test="${hqCopyResult.unavailableImages() gt 0}"><c:out value="${hqCopyResult.unavailableImages()}" /> HQ images were unavailable. Review images on the copied products.</c:if>
        </div>
    </c:if>
    <admin:catalogueList title="${listTitle}" endpoint="/admin/products/paging.html"
                         edit="/admin/products/editProduct.html" remove="/admin/products/remove.html"
                         entity="productId" columns="name:label.entity.name,sku:label.product.sku,available:label.product.available"
                         paged="true" emptyMessage="${emptyMessage}">
        <jsp:attribute name="create">
            <div class="d-flex flex-wrap gap-2">
                <c:if test="${canCopyFromHq}">
                    <a class="btn" href="<c:url value='/admin/products/copyFromHq.html' />">Copy products from HQ</a>
                    <sec:authorize access="hasRole('STORE') and hasRole('PRODUCTS') and hasRole('CONTENT')">
                        <a class="btn" href="<c:url value='/admin/store/importHqLayout.html' />">Import HQ layout</a>
                    </sec:authorize>
                </c:if>
                <a class="btn btn-primary" href="<c:url value='/admin/products/createProduct.html' />">
                    <s:message code="menu.catalogue-products-create" text="Create product" />
                </a>
            </div>
        </jsp:attribute>
        <jsp:attribute name="filters">
            <%@ include file="/pages/admin/products/catalogueProductFilters.jspf" %>
        </jsp:attribute>
    </admin:catalogueList>
</div>
