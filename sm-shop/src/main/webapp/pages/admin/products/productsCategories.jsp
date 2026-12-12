<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />

    <c:url var="addCategory" value="/admin/products/addProductToCategories.html" />
    <form:form method="POST" enctype="multipart/form-data" modelAttribute="product" action="${addCategory}" cssClass="admin-page-card catalogue-form">
        <h3>Assign category · <c:out value="${product.sku}" /></h3>
        <form:errors path="*" cssClass="alert alert-danger" element="div" />
        <c:if test="${not empty success}">
            <p class="alert alert-success" role="status"><s:message code="message.success" text="Saved successfully" /></p>
        </c:if>
        <div class="catalogue-filters">
            <div>
                <label for="categorySelection"><s:message code="label.productedit.categoryname" text="Category" /></label>
                <form:select id="categorySelection" cssClass="form-select" path="id">
                    <form:options items="${categories}" itemValue="category.id" itemLabel="descriptions[0].name" />
                </form:select>
                <form:errors path="id" cssClass="error" />
            </div>
            <input type="hidden" name="productId" value="${product.id}">
            <button type="submit" class="btn btn-primary"><s:message code="label.generic.add" text="Add" /></button>
        </div>
    </form:form>
    <s:message code="label.categories.title" text="Categories" var="listTitle" />
    <admin:catalogueList title="${listTitle}" endpoint="/admin/product-categories/paging.html?productId=${product.id}"
                         remove="/admin/product-categories/remove.html?productId=${product.id}"
                         entity="categoryId" columns="name:label.entity.name" />
</div>
