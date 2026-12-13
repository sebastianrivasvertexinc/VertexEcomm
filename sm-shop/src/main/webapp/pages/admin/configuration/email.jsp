<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveConfiguration" value="/admin/configuration/saveEmailConfiguration.html" />
<c:url var="saveSmtpDelivery" value="/admin/configuration/saveSmtpDelivery.html" />

<div class="admin-page">
    <h3><s:message code="menu.email-conf" text="Email settings" /></h3>

    <form method="post" action="${saveSmtpDelivery}" class="admin-page-card mb-3" aria-labelledby="smtp-delivery-heading">
        <c:if test="${not empty _csrf}">
            <input type="hidden" name="<c:out value='${_csrf.parameterName}' />" value="<c:out value='${_csrf.token}' />">
        </c:if>
        <h4 id="smtp-delivery-heading"><s:message code="label.emailconfig.delivery" /></h4>
        <div class="form-check form-switch">
            <input class="form-check-input" type="checkbox" role="switch" id="smtpEnabled" name="smtpEnabled" value="true"
                   aria-describedby="smtp-delivery-help" <c:if test="${smtpEnabled}">checked</c:if>>
            <label class="form-check-label" for="smtpEnabled"><s:message code="label.emailconfig.smtpenabled" /></label>
        </div>
        <p class="form-text" id="smtp-delivery-help"><s:message code="label.emailconfig.delivery.help" /></p>
        <c:if test="${smtpSaved}">
            <p class="text-success" role="status"><s:message code="message.success" text="Settings saved" /></p>
        </c:if>
        <button type="submit" class="btn btn-outline-secondary"><s:message code="label.emailconfig.delivery.save" /></button>
    </form>

<form:form method="POST" modelAttribute="configuration" action="${saveConfiguration}">
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
    </c:if>

    <div class="admin-page-grid">
        <section class="admin-page-card" aria-labelledby="email-server-heading">
            <h4 id="email-server-heading"><s:message code="label.emailconfig.server" text="Mail server" /></h4>
            <div class="admin-page-fields">
                <div>
                    <label class="form-label" for="protocol"><s:message code="label.emailconfig.protocol" text="Protocol" /></label>
                    <form:input id="protocol" path="protocol" cssClass="form-control" />
                    <form:errors path="protocol" cssClass="error" />
                </div>
                <div>
                    <label class="form-label" for="host"><s:message code="label.emailconfig.host" text="Host" /></label>
                    <form:input id="host" path="host" cssClass="form-control" />
                    <form:errors path="host" cssClass="error" />
                </div>
                <div>
                    <label class="form-label" for="port"><s:message code="label.emailconfig.port" text="Port" /></label>
                    <form:input id="port" path="port" cssClass="form-control" inputmode="numeric" />
                    <form:errors path="port" cssClass="error" />
                </div>
                <div class="form-check">
                    <form:checkbox id="starttls" path="starttls" cssClass="form-check-input" aria-describedby="starttls-help" />
                    <label class="form-check-label" for="starttls"><s:message code="label.emailconfig.starttls" text="STARTTLS" /></label>
                    <div id="starttls-help" class="form-text"><s:message code="label.emailconfig.requiresstarttls" text="Some mail servers require STARTTLS." /></div>
                </div>
            </div>
        </section>

        <section class="admin-page-card" aria-labelledby="email-auth-heading">
            <h4 id="email-auth-heading"><s:message code="label.emailconfig.authentication" text="Authentication" /></h4>
            <div class="form-check">
                <form:checkbox id="smtpAuth" path="smtpAuth" cssClass="form-check-input" />
                <label class="form-check-label" for="smtpAuth"><s:message code="label.emailconfig.smtpauth" text="Requires authentication" /></label>
            </div>
            <div>
                <label class="form-label" for="username"><s:message code="label.emailconfig.username" text="Username" /></label>
                <form:input id="username" path="username" cssClass="form-control" autocomplete="off" />
                <form:errors path="username" cssClass="error" />
            </div>
            <div>
                <label class="form-label" for="password"><s:message code="label.emailconfig.password" text="Password" /></label>
                <form:password id="password" path="password" cssClass="form-control" showPassword="false" autocomplete="new-password" aria-describedby="email-password-help" />
                <div class="form-text" id="email-password-help"><s:message code="label.emailconfig.password.keep" text="Leave blank to keep the saved password." /></div>
                <form:errors path="password" cssClass="error" />
            </div>
        </section>
    </div>

    <div class="admin-page-actions">
        <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
    </div>
</form:form>
</div>
