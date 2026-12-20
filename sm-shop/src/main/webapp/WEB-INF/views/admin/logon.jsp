<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%
    response.setHeader("Cache-Control", "no-cache");
    response.setHeader("Pragma", "no-cache");
    response.setDateHeader("Expires", -1);
%>
<!doctype html>
<html lang="<c:out value="${pageContext.response.locale.language}" default="en" />">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><s:message code="label.storeadministration" text="Store administration" /></title>
    <%@ include file="/common/modernUi.jspf" %>
    <link href="<c:url value="/resources/css/shopizer-admin.css" />" rel="stylesheet">
    <link href="<c:url value="/resources/css/vertex-admin.css" />" rel="stylesheet">
    <link href="<c:url value="/resources/css/admin-workspace.css" />" rel="stylesheet">
</head>
<body class="vertex-admin admin-auth sm">
    <main class="admin-auth-card">
        <header class="admin-panel-header">
            <small>Vertex</small>
            <h1><s:message code="label.storeadministration" text="Store administration" /></h1>
        </header>
        <c:if test="${not empty param.login_error}">
            <div class="alert alert-error" role="alert">
                <s:message code="errors.invalidcredentials" text="Invalid username or password" />
            </div>
        </c:if>
        <form method="post" id="logonForm" action="<c:url value="/admin/performUserLogin" />">
            <div class="control-group">
                <label for="username"><s:message code="label.username" text="Username" /></label>
                <input type="text" id="username" name="username" autocomplete="username" required>
            </div>
            <div class="control-group">
                <label for="password"><s:message code="label.password" text="Password" /></label>
                <input type="password" id="password" name="password" autocomplete="current-password" required>
            </div>
            <div class="admin-auth-options">
                <label class="checkbox">
                    <input type="checkbox" id="remember">
                    <s:message code="label.logonform.rememberusername" text="Remember my user name" />
                </label>
                <a href="#getPassword" id="changePassword" data-bs-toggle="modal"><s:message code="label.logonform.forgotpassword" text="Forgot password" />?</a>
            </div>
            <button type="submit" class="btn btn-primary"><s:message code="button.label.logon" text="Logon" /></button>
        </form>
    </main>

    <div id="getPassword" class="modal" role="dialog" aria-labelledby="resetTitle" aria-hidden="true" tabindex="-1">
        <div class="modal-dialog modal-dialog-centered modal-dialog-scrollable">
            <div class="modal-content">
                <div class="modal-header">
                    <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="<s:message code="button.label.close" text="Close" />"></button>
                    <h3 id="resetTitle"><s:message code="label.logonform.resetpassword" text="Password reset" /></h3>
                </div>
                <form method="post" action="<c:url value="/admin/users/resetPassword.html" />">
                    <div class="modal-body">
                        <div class="alert alert-error hide" role="alert"></div>
                        <label for="resetUsername"><s:message code="label.username" text="Username" /></label>
                        <input type="text" id="resetUsername" name="username" autocomplete="username" required>
                    </div>
                    <div class="modal-footer">
                        <button type="submit" class="btn btn-primary"><s:message code="label.generic.next" text="Next" /></button>
                    </div>
                </form>
            </div>
        </div>
    </div>

    <div id="getSecurityQtn" class="modal" role="dialog" aria-labelledby="questionsTitle" aria-hidden="true" tabindex="-1">
        <div class="modal-dialog modal-dialog-centered modal-dialog-scrollable">
            <div class="modal-content">
                <div class="modal-header">
                    <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="<s:message code="button.label.close" text="Close" />"></button>
                    <h3 id="questionsTitle"><s:message code="label.logonform.securityquestion" text="Security questions" /></h3>
                </div>
                <form method="post" action="<c:url value="/admin/users/resetPasswordSecurityQtn.html" />">
                    <div class="modal-body">
                        <div class="alert alert-error hide" role="alert"></div>
                        <c:forEach begin="1" end="3" var="question">
                            <label id="question${question}" for="answer${question}"><s:message code="security.question${question}" text="Security question ${question}" /></label>
                            <input type="text" id="answer${question}" name="answer${question}" required>
                        </c:forEach>
                    </div>
                    <div class="modal-footer">
                        <button type="submit" class="btn btn-primary"><s:message code="button.label.submit2" text="Submit" /></button>
                    </div>
                </form>
            </div>
        </div>
    </div>

    <div id="finalWindow" class="modal" role="dialog" aria-labelledby="resultTitle" aria-hidden="true" tabindex="-1">
        <div class="modal-dialog modal-dialog-centered modal-dialog-scrollable">
            <div class="modal-content">
                <div class="modal-header">
                    <h3 id="resultTitle"><s:message code="label.logonform.resetpassword" text="Password reset" /></h3>
                </div>
                <div class="modal-body">
                    <p id="resetResult" role="status"></p>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn" data-bs-dismiss="modal"><s:message code="button.label.close" text="Close" /></button>
                </div>
            </div>
        </div>
    </div>

    <script src="<c:url value="/resources/js/bootstrap/jquery.js" />"></script>
    <script src="<c:url value="/resources/js/jquery-cookie.js" />"></script>
    <script>
        $(function () {
            var rememberedName = $.cookie('usernamecookie');
            var username = $('#username');
            var remember = $('#remember');
            var resetDialog = $('#getPassword');
            var questionsDialog = $('#getSecurityQtn');
            var errorMessage = '<s:message code="message.error" text="An error occurred" javaScriptEscape="true" />';

            if (rememberedName) {
                username.val(rememberedName);
                remember.prop('checked', true);
            }
            $('#logonForm').submit(function () {
                $.cookie('usernamecookie', remember.prop('checked') ? username.val() : null, {
                    expires: 1024,
                    path: '/'
                });
            });
            resetDialog.on('shown', function () {
                $(this).find('.alert').hide();
                $('#resetUsername').val(username.val()).focus();
            });
            questionsDialog.on('shown', function () {
                $(this).find('.alert').hide();
                $('#answer1, #answer2, #answer3').val('');
                $('#answer1').focus();
            });

            function submitReset(form, onSuccess) {
                form.submit(function (event) {
                    event.preventDefault();
                    var error = form.find('.alert').hide();
                    var submit = form.find('[type="submit"]').prop('disabled', true);
                    $.post(form.attr('action'), form.serialize(), null, 'json')
                        .done(function (result) {
                            var response = result.response;
                            if (response && (response.status === 0 || response.status === 9999)) {
                                onSuccess(response);
                            } else {
                                error.text(response && response.statusMessage || errorMessage).show();
                            }
                        })
                        .fail(function () { error.text(errorMessage).show(); })
                        .always(function () { submit.prop('disabled', false); });
                });
            }

            submitReset(resetDialog.find('form'), function (response) {
                var questions = response.data && response.data[0];
                if (!questions) {
                    resetDialog.find('.alert').text(errorMessage).show();
                    return;
                }
                $('#question1').text(questions.question1);
                $('#question2').text(questions.question2);
                $('#question3').text(questions.question3);
                bootstrap.Modal.getOrCreateInstance(resetDialog[0]).hide();
                bootstrap.Modal.getOrCreateInstance(questionsDialog[0]).show();
            });
            submitReset(questionsDialog.find('form'), function (response) {
                $('#resetResult').text(response.statusMessage);
                bootstrap.Modal.getOrCreateInstance(questionsDialog[0]).hide();
                bootstrap.Modal.getOrCreateInstance('#finalWindow').show();
            });
        });
    </script>
</body>
</html>
