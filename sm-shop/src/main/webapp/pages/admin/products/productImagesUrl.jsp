<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" pageEncoding="UTF-8" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>

<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />
    <c:url var="saveProductImage" value="/admin/products/images/url/save.html" />
    <form:form method="POST" modelAttribute="productImage" action="${saveProductImage}" cssClass="admin-page-card catalogue-form">
        <h3>Add external media · <c:out value="${product.sku}" /></h3>
        <form:errors path="*" cssClass="alert alert-danger alert-error" element="div" />
        <c:if test="${not empty success}">
            <p class="alert alert-success" role="status"><s:message code="message.success" text="Saved successfully" /></p>
        </c:if>
        <div class="catalogue-filters">
            <div>
                <label for="productImageUrl"><s:message code="label.generic.url" text="URL" /></label>
                <form:input cssClass="form-control" id="productImageUrl" path="productImageUrl" />
                <form:errors path="productImageUrl" cssClass="error" />
            </div>
            <div>
                <label for="imageType"><s:message code="label.generic.imageType" text="Media type" /></label>
                <form:select id="imageType" cssClass="form-select" items="${mediaTypes}" path="imageType" />
            </div>
            <input type="hidden" name="id" value="${product.id}">
            <input type="hidden" name="defaultImage" value="false">
            <button type="submit" class="btn btn-primary"><s:message code="button.label.add" text="Add" /></button>
        </div>
    </form:form>
    <admin:catalogueList title="External media" endpoint="/admin/products/images/url/page.html?productId=${product.id}"
                         remove="/admin/products/images/remove.html" entity="id"
                         columns="image:label.product.image:image,url:label.generic.url,default:label.generic.default" />
</div>
