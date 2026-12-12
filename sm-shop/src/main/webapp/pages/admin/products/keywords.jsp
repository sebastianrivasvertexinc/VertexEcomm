<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />

    <c:url var="addKeyword" value="/admin/products/product/addKeyword.html" />
    <form:form method="POST" enctype="multipart/form-data" modelAttribute="productKeyword" action="${addKeyword}" cssClass="admin-page-card catalogue-form">
        <h3>Add search keyword · <c:out value="${product.sku}" /></h3>
        <form:errors path="*" cssClass="alert alert-danger" element="div" />
        <c:if test="${not empty success}">
            <p class="alert alert-success" role="status"><s:message code="message.success" text="Saved successfully" /></p>
        </c:if>
        <div class="catalogue-filters">
            <div>
                <label for="languageCode"><s:message code="label.generic.language" text="Language" /></label>
                <form:select id="languageCode" cssClass="form-select" path="languageCode">
                    <form:options items="${store.languages}" itemValue="code" itemLabel="code" />
                </form:select>
                <form:errors path="languageCode" cssClass="error" />
            </div>
            <div>
                <label for="keyword"><s:message code="label.generic.keyword" text="Keyword" /></label>
                <form:input id="keyword" cssClass="form-control" path="keyword" />
                <form:errors path="keyword" cssClass="error" />
            </div>
            <input type="hidden" name="productId" value="${product.id}">
            <button type="submit" class="btn btn-primary"><s:message code="label.generic.add" text="Add" /></button>
        </div>
    </form:form>
    <s:message code="label.product.searchkeywords" text="Search keywords" var="listTitle" />
    <admin:catalogueList title="${listTitle}" endpoint="/admin/products/product/keywords/paging.html?id=${product.id}"
                         remove="/admin/products/product/removeKeyword.html?id=${product.id}" entity="code" groupBy="language"
                         columns="keyword:label.generic.keyword" />
</div>
