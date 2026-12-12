<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="savePassword" value="/admin/users/savePassword.html" />

<form:form id="password-change-form" method="POST" modelAttribute="password" action="${savePassword}" cssClass="admin-page">
    <h3><s:message code="menu.change-password" text="Change password" /> <c:out value="${user.adminName}" /></h3>
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
    </c:if>

    <div class="admin-page-card">
        <div class="admin-page-fields">
            <div>
                <label class="form-label" for="password"><s:message code="label.generic.password" text="Current password" /></label>
                <input type="password" name="password" id="password" class="form-control" autocomplete="current-password">
                <form:errors path="password" cssClass="error" />
            </div>
            <div>
                <label class="form-label" for="newPassword"><s:message code="label.generic.newpassword" text="New password" /></label>
                <input type="password" name="newPassword" id="newPassword" class="form-control" autocomplete="new-password">
                <form:errors path="newPassword" cssClass="error" />
            </div>
            <div>
                <label class="form-label" for="repeatPassword"><s:message code="label.generic.newpassword.repeat" text="Repeat new password" /></label>
                <input type="password" name="repeatPassword" id="repeatPassword" class="form-control" autocomplete="new-password">
                <form:errors path="repeatPassword" cssClass="error" />
            </div>
        </div>
    </div>

    <form:hidden path="user.id" />
    <div class="admin-page-actions">
        <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
    </div>
</form:form>
