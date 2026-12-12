<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>

<%
    response.setHeader("Cache-Control", "no-cache");
    response.setHeader("Pragma", "no-cache");
    response.setDateHeader("Expires", -1);
%>

<c:url var="signInUrl" value="/shop/customer/logon.html"/>
<c:url var="registrationUrl" value="/shop/customer/registration.html"/>
<s:message var="requestError" code="label.customer.signin.unavailable"
           text="We couldn’t sign you in right now. Please try again." htmlEscape="true"/>

<div class="container customer-signin">
    <div class="customer-signin-layout">
        <section class="customer-signin-card" aria-labelledby="customer-signin-heading">
            <h1 id="customer-signin-heading"><s:message code="button.label.signin" text="Sign in"/></h1>
            <form id="customer-signin-form" class="customer-account-form" method="post" action="${signInUrl}" data-request-error="${requestError}">
                <c:choose>
                    <c:when test="${signInFailed}">
                        <p id="customer-signin-error" class="customer-signin-error" role="alert"><s:message code="message.username.password" text="Login failed. Email address or password is incorrect."/></p>
                    </c:when>
                    <c:otherwise>
                        <p id="customer-signin-error" class="customer-signin-error" role="alert" hidden></p>
                    </c:otherwise>
                </c:choose>
                <div class="customer-signin-field">
                    <label for="signin_userName"><s:message code="label.generic.email" text="Email address"/></label>
                    <input type="text" class="form-control" id="signin_userName" name="userName"
                           inputmode="email" autocomplete="username" autocapitalize="none" spellcheck="false" required>
                </div>
                <div class="customer-signin-field">
                    <label for="signin_password"><s:message code="label.generic.password" text="Password"/></label>
                    <input type="password" class="form-control" id="signin_password" name="password"
                           autocomplete="current-password" required>
                </div>
                <input type="hidden" id="signin_storeCode" name="storeCode" value="<c:out value="${requestScope.MERCHANT_STORE.code}"/>">
                <input type="hidden" name="accountForm" value="true">
                <button type="submit" class="btn btn-primary customer-signin-submit">
                    <s:message code="button.label.signin" text="Sign in"/>
                </button>
            </form>
        </section>
        <section class="customer-signin-card customer-signin-registration" aria-labelledby="customer-registration-heading">
            <div class="customer-signin-registration-copy">
                <h2 id="customer-registration-heading"><s:message code="label.customer.new" text="New customer"/></h2>
                <p><s:message code="label.customer.signin.benefits"
                              text="Check out faster, save your addresses, and track your orders."/></p>
                <a class="btn customer-signin-register" href="${registrationUrl}">
                    <s:message code="button.label.createaccount" text="Create account"/>
                </a>
            </div>
            <img class="customer-signin-illustration" src="<c:url value="/resources/img/checkout-account-bag.jpg"/>"
                 width="256" height="256" alt="">
        </section>
    </div>
</div>
