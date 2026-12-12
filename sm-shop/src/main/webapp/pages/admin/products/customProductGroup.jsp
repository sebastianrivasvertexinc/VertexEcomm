<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveGroup" value="/admin/products/groups/save.html" />
<s:message code="catalogue.custom-groups" text="Custom groups" var="listTitle" />
<div class="catalogue-page">
    <form:form method="POST" modelAttribute="group" action="${saveGroup}" cssClass="admin-page-card catalogue-form">
        <h3><s:message code="label.product.customgroup.add" text="Add custom group" /></h3>
        <form:errors path="*" cssClass="alert alert-danger" element="div" />
        <c:if test="${not empty success}">
            <p class="alert alert-success"><s:message code="message.success" text="Group saved" /></p>
        </c:if>
        <div class="catalogue-filters">
            <div>
                <label for="code"><s:message code="label.product.customgroup.code" text="Group code" /></label>
                <form:input id="code" cssClass="form-control highlight" path="code" />
            </div>
            <button type="submit" class="btn btn-primary">Add group</button>
        </div>
    </form:form>
    <admin:catalogueList title="${listTitle}" endpoint="/admin/products/groups/paging.html"
                         edit="/admin/products/group/edit.html" remove="/admin/products/groups/remove.html"
                         update="/admin/products/groups/update.html" entity="code"
                         columns="code:label.entity.code,active:label.entity.enabled:toggle" />
</div>
