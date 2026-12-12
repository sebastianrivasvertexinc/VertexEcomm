<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="userSave" value="/admin/users/save.html" />

<form:form method="POST" modelAttribute="user" action="${userSave}" cssClass="admin-page">
    <h3>
        <c:choose>
            <c:when test="${user.id != null && user.id > 0}">
                <s:message code="label.user.edituser" text="Edit user" /> <c:out value="${user.adminName}" />
            </c:when>
            <c:otherwise>
                <s:message code="label.user.createuser" text="Create user" />
            </c:otherwise>
        </c:choose>
    </h3>
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
    </c:if>

    <section class="admin-page-card" aria-labelledby="profile-account-heading">
        <h4 id="profile-account-heading"><s:message code="label.user.account.details" text="Account details" /></h4>
        <div class="admin-page-fields">
            <div>
                <label class="form-label" for="adminName"><s:message code="label.user.name" text="User name" /></label>
                <form:input id="adminName" path="adminName" cssClass="form-control" onblur="validateCode()" aria-describedby="checkCodeStatus" />
                <div id="checkCodeStatus" class="form-text d-none" role="status"></div>
                <form:errors path="adminName" cssClass="error" />
            </div>
            <div>
                <label class="form-label" for="adminEmail"><s:message code="label.user.email" text="Email" /></label>
                <form:input id="adminEmail" path="adminEmail" cssClass="form-control" inputmode="email" autocomplete="email" />
                <form:errors path="adminEmail" cssClass="error" />
            </div>
            <div>
                <label class="form-label" for="firstName"><s:message code="label.user.firstName" text="First name" /></label>
                <form:input id="firstName" path="firstName" cssClass="form-control" autocomplete="given-name" />
                <form:errors path="firstName" cssClass="error" />
            </div>
            <div>
                <label class="form-label" for="lastName"><s:message code="label.user.lastName" text="Last name" /></label>
                <form:input id="lastName" path="lastName" cssClass="form-control" autocomplete="family-name" />
                <form:errors path="lastName" cssClass="error" />
            </div>
            <div>
                <label class="form-label" for="user-store"><s:message code="label.store.title" text="Store" /></label>
                <form:select id="user-store" path="merchantStore.id" cssClass="form-select" items="${stores}" itemValue="id" itemLabel="code" />
                <form:errors path="merchantStore" cssClass="error" />
            </div>
            <div>
                <label class="form-label" for="user-language"><s:message code="label.user.defaultLanguage" text="Default language" /></label>
                <form:select id="user-language" path="defaultLanguage.id" cssClass="form-select" items="${languages}" itemValue="id" itemLabel="code" />
                <form:errors path="defaultLanguage" cssClass="error" />
            </div>
            <c:if test="${user.id == null || user.id == 0}">
                <div>
                    <label class="form-label" for="adminPassword"><s:message code="label.user.password" text="Password" /></label>
                    <form:password id="adminPassword" path="adminPassword" cssClass="form-control" autocomplete="new-password" />
                    <form:errors path="adminPassword" cssClass="error" />
                </div>
            </c:if>
        </div>
    </section>

    <sec:authorize access="hasRole('ADMIN') and fullyAuthenticated">
        <section class="admin-page-card" aria-labelledby="profile-access-heading">
            <h4 id="profile-access-heading"><s:message code="label.user.access" text="Access" /></h4>
            <fieldset>
                <legend class="form-label fs-6 fw-semibold"><s:message code="label.groups.title" text="Groups" /></legend>
                <div class="admin-check-options">
                    <form:checkboxes items="${groups}" itemValue="id" itemLabel="groupName" path="groups" />
                </div>
                <form:errors path="groups" cssClass="error" />
            </fieldset>
            <div class="form-check">
                <form:checkbox id="active" path="active" cssClass="form-check-input" />
                <label class="form-check-label" for="active"><s:message code="label.entity.active" text="Active" /></label>
            </div>
        </section>
    </sec:authorize>

    <section class="admin-page-card" aria-labelledby="profile-questions-heading">
        <h4 id="profile-questions-heading"><s:message code="label.user.security.questions" text="Security questions" /></h4>
        <div class="admin-page-fields">
            <c:forEach var="number" begin="1" end="3">
                <div class="admin-page-card">
                    <div>
                        <label class="form-label" for="question${number}">
                            <s:message code="security.question${number}" text="Question ${number}" />
                        </label>
                        <form:select id="question${number}" cssClass="form-select" items="${questions}"
                                     itemValue="label" itemLabel="label" path="question${number}" />
                    </div>
                    <div>
                        <label class="form-label" for="answer${number}"><s:message code="label.user.security.answer" text="Answer" /></label>
                        <form:input id="answer${number}" cssClass="form-control" path="answer${number}" />
                        <form:errors path="answer${number}" cssClass="error" />
                    </div>
                </div>
            </c:forEach>
        </div>
    </section>

    <form:hidden path="id" />
    <c:if test="${user.id != null && user.id > 0}">
        <form:hidden path="adminPassword" />
    </c:if>

    <div class="admin-page-actions">
        <button type="submit" class="btn btn-success" id="profile-save"><s:message code="button.label.submit" text="Save" /></button>
    </div>
</form:form>

<script>
    $(function () {
        if (!$('#adminName').val()) {
            $('#profile-save').prop('disabled', true);
        }
    });

    function validateCode() {
        var adminName = $('#adminName').val();
        if (!adminName) {
            $('#profile-save').prop('disabled', true);
            $('#checkCodeStatus').addClass('d-none');
            return;
        }

        $('#checkCodeStatus').html('<img src="<c:url value="/resources/img/ajax-loader.gif" />" alt="">')
                .removeClass('d-none text-success text-danger');
        checkCode(adminName, $('#id').val(), '<c:url value="/admin/users/checkUserCode.html" />');
    }

    function callBackCheckCode(msg, code) {
        var status = $('#checkCodeStatus');
        if (code == 0) {
            status.addClass('d-none');
            $('#profile-save').prop('disabled', false);
        } else if (code == 9999) {
            status.text('<s:message code="message.code.available" text="This code is available" javaScriptEscape="true" />')
                    .addClass('text-success');
            $('#profile-save').prop('disabled', false);
        } else if (code == 9998) {
            status.text('<s:message code="message.code.exist" text="This code already exists" javaScriptEscape="true" />')
                    .addClass('text-danger');
            $('#profile-save').prop('disabled', true);
        }
    }
</script>
