<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" pageEncoding="UTF-8" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>

<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />
    <c:url var="saveProductImages" value="/admin/products/images/save.html" />
    <form:form method="POST" enctype="multipart/form-data" modelAttribute="contentImages" action="${saveProductImages}"
               cssClass="admin-page-card catalogue-form">
        <h3>Upload product images · <c:out value="${product.sku}" /></h3>
        <form:errors path="*" cssClass="alert alert-danger alert-error" element="div" />
        <c:if test="${not empty success}">
            <p class="alert alert-success" role="status"><s:message code="message.success" text="Saved successfully" /></p>
        </c:if>
        <div class="catalogue-filters">
            <label>Choose images <input class="form-control" id="file" name="file" type="file" multiple></label>
            <input type="hidden" name="productId" id="productId" value="${product.id}">
            <button type="submit" class="btn btn-primary"><s:message code="button.label.upload" text="Upload images" /></button>
        </div>
    </form:form>
    <s:message code="menu.catalogue-products-images" text="Product images" var="listTitle" />
    <admin:catalogueList title="${listTitle}" endpoint="/admin/products/images/page.html?productId=${product.id}"
                         remove="/admin/products/images/remove.html" update="/admin/products/images/defaultImage.html" entity="id"
                         columns="picture:label.product.image:image,name:label.entity.name,defaultImage:label.generic.default" />
</div>
