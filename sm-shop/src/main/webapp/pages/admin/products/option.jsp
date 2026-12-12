<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="catalogueSave" value="/admin/options/save.html" />
<div class="catalogue-page">
    <header class="catalogue-heading">
        <h3>
            <c:choose>
                <c:when test="${option.id gt 0}"><s:message code="label.product.productoptions.edit.title" text="Edit option" /></c:when>
                <c:otherwise><s:message code="label.product.productoptions.create.title" text="Create option" /></c:otherwise>
            </c:choose>
        </h3>
        <a class="btn btn-outline-secondary" href="<c:url value='/admin/options/options.html' />"><s:message code="menu.catalogue-options" text="Options" /></a>
    </header>
    <form:form method="POST" modelAttribute="option" action="${catalogueSave}" cssClass="catalogue-form">
        <form:errors path="*" cssClass="alert alert-danger alert-error" element="div" />
        <div id="store.success" class="alert alert-success" role="status" style="${empty success ? 'display:none' : ''}">
            <s:message code="message.success" text="Saved successfully" />
        </div>
        <div id="store.error" class="alert alert-danger" role="alert" style="display:none">
            <s:message code="message.error" text="The request could not be completed" />
        </div>
        <div class="admin-page-grid">
            <section class="admin-page-card">
                <h4>Option settings</h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="code"><s:message code="label.product.option.code" text="Option code" /></label>
                        <form:input id="code" path="code" cssClass="form-control highlight" />
                        <form:errors path="code" cssClass="error" />
                    </div>
                    <div>
                        <label for="productOptionType"><s:message code="label.product.productoptions.type" text="Option type" /></label>
                        <form:select id="productOptionType" path="productOptionType" cssClass="form-select">
                            <s:message code="label.product.productoption.type.text" text="Text" var="typeText" />
                            <s:message code="label.product.productoption.type.select" text="Select" var="typeSelect" />
                            <s:message code="label.product.productoption.type.radio" text="Radio" var="typeRadio" />
                            <s:message code="label.product.productoption.type.checkbox" text="Checkbox" var="typeCheckbox" />
                            <form:option value="text" label="${typeText}" />
                            <form:option value="select" label="${typeSelect}" />
                            <form:option value="radio" label="${typeRadio}" />
                            <form:option value="checkbox" label="${typeCheckbox}" />
                        </form:select>
                        <form:errors path="productOptionType" cssClass="error" />
                    </div>
                </div>
            </section>
            <section class="admin-page-card">
                <h4>Display names</h4>
                <div class="admin-page-fields">
                    <c:forEach items="${option.descriptionsSettoList}" var="description" varStatus="counter">
                        <div>
                            <label for="name${counter.index}"><s:message code="label.product.productoptions.name" text="Option name" /> (<c:out value="${description.language.code}" />)</label>
                            <form:input id="name${counter.index}" path="descriptionsList[${counter.index}].name" cssClass="form-control" />
                            <form:errors path="descriptionsList[${counter.index}].name" cssClass="error" />
                            <form:hidden path="descriptionsList[${counter.index}].language.code" />
                            <form:hidden path="descriptionsList[${counter.index}].id" />
                        </div>
                    </c:forEach>
                </div>
            </section>
        </div>
        <form:hidden path="id" />
        <div class="admin-page-actions"><button type="submit" class="btn btn-primary">Save changes</button></div>
    </form:form>
</div>
