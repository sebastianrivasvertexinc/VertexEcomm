<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveConfiguration" value="/admin/configuration/saveConfiguration.html" />

<form:form method="POST" modelAttribute="configuration" action="${saveConfiguration}" cssClass="admin-page">
    <h3><s:message code="menu.accounts-conf" text="Accounts configuration" /></h3>
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
    </c:if>

    <div class="admin-page-card admin-page-fields">
        <c:forEach var="merchantConfig" items="${configuration.merchantConfigs}" varStatus="counter">
            <div>
                <label class="form-label" for="merchant-config-${counter.index}">
                    <s:message code="label.configuration.${merchantConfig.key}" text="${merchantConfig.key}" />
                </label>
                <form:input id="merchant-config-${counter.index}" path="merchantConfigs[${counter.index}].value" cssClass="form-control" />
                <form:hidden path="merchantConfigs[${counter.index}].key" />
                <form:hidden path="merchantConfigs[${counter.index}].id" />
                <form:errors path="merchantConfigs[${counter.index}].key" cssClass="error" />
            </div>
        </c:forEach>
    </div>

    <div class="admin-page-actions">
        <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
    </div>
</form:form>
