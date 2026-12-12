<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>

<%
    response.setHeader("Cache-Control", "no-cache");
    response.setHeader("Pragma", "no-cache");
    response.setDateHeader("Expires", -1);
%>

<script src="<c:url value="/resources/js/address.js"/>"></script>
<script defer src="<c:url value="/resources/js/customer-registration.js"/>"></script>
<c:url var="registerUrl" value="/shop/customer/register.html"/>
<c:url var="signInUrl" value="/shop/customer/customLogon.html"/>
<c:set var="storeTemplate" value="${requestScope.MERCHANT_STORE.storeTemplate}"/>
<c:set var="emailAccount" value="${storeTemplate eq 'generic' or storeTemplate eq 'december'}"/>
<s:message var="passwordMismatch" code="message.password.checkpassword.identical" text="Passwords must match." htmlEscape="true"/>

<div class="container customer-signin">
    <div class="customer-signin-layout">
        <section class="customer-signin-card" aria-labelledby="customer-registration-title">
            <h1 id="customer-registration-title"><s:message code="label.register.createaccount" text="Create an account"/></h1>
            <form:form method="post" action="${registerUrl}" id="registrationForm" cssClass="customer-account-form"
                       modelAttribute="customer" data-password-mismatch="${passwordMismatch}" data-email-account="${emailAccount}">
                <form:errors path="*" cssClass="customer-signin-error" element="div" role="alert"/>
                <fieldset class="customer-registration-group">
                    <legend><s:message code="label.register.personal.information" text="Personal information"/></legend>
                    <div class="customer-account-pair">
                        <div class="customer-signin-field">
                            <label for="firstName"><s:message code="label.generic.firstname" text="First name"/></label>
                            <form:input path="billing.firstName" id="firstName" cssClass="form-control" autocomplete="given-name" required="required"/>
                        </div>
                        <div class="customer-signin-field">
                            <label for="lastName"><s:message code="label.generic.lastname" text="Last name"/></label>
                            <form:input path="billing.lastName" id="lastName" cssClass="form-control" autocomplete="family-name" required="required"/>
                        </div>
                    </div>
                    <c:if test="${not emailAccount}">
                        <div class="customer-signin-field">
                            <label for="gender"><s:message code="label.generic.genre" text="Gender"/></label>
                            <form:select path="gender" id="gender" cssClass="form-select">
                                <form:option value="M"><s:message code="label.generic.male" text="Male"/></form:option>
                                <form:option value="F"><s:message code="label.generic.female" text="Female"/></form:option>
                            </form:select>
                        </div>
                    </c:if>
                    <div class="customer-account-pair">
                        <div class="customer-signin-field">
                            <label for="registration_country"><s:message code="label.generic.country" text="Country"/></label>
                            <form:select path="billing.country" id="registration_country" cssClass="form-select" autocomplete="country" required="required">
                                <form:option value=""><s:message code="label.customer.registration.selectcountry" text="Select a country"/></form:option>
                                <form:options items="${countryList}" itemValue="isoCode" itemLabel="name"/>
                            </form:select>
                        </div>
                        <div class="customer-signin-field">
                            <label id="registration-region-label" for="hidden_zones"><s:message code="label.generic.stateprovince" text="State / Province"/></label>
                            <form:select path="billing.zone" id="customer_zones" cssClass="form-select" autocomplete="address-level1"
                                         data-current-zone="${fn:escapeXml(customer.billing.zone)}" style="display:none" disabled="true"/>
                            <form:input path="billing.stateProvince" id="hidden_zones" cssClass="form-control" autocomplete="address-level1" required="required"/>
                        </div>
                    </div>
                </fieldset>
                <fieldset class="customer-registration-group">
                    <legend><s:message code="label.register.signin.information" text="Sign-in information"/></legend>
                    <c:choose>
                        <c:when test="${emailAccount}">
                            <form:hidden path="userName"/>
                        </c:when>
                        <c:otherwise>
                            <div class="customer-signin-field">
                                <label for="userName"><s:message code="label.generic.username" text="User name"/></label>
                                <form:input path="userName" id="userName" cssClass="form-control" autocomplete="username" minlength="6" required="required"/>
                            </div>
                        </c:otherwise>
                    </c:choose>
                    <div class="customer-signin-field">
                        <label for="emailAddress"><s:message code="label.generic.email" text="Email address"/></label>
                        <form:input path="emailAddress" type="email" id="emailAddress" cssClass="form-control"
                                    autocomplete="email" autocapitalize="none" spellcheck="false" required="required"/>
                    </div>
                    <div class="customer-account-pair">
                        <div class="customer-signin-field">
                            <label for="password"><s:message code="label.generic.password" text="Password"/></label>
                            <form:password path="password" id="password" cssClass="form-control" autocomplete="new-password" minlength="6" required="required"/>
                        </div>
                        <div class="customer-signin-field">
                            <label for="passwordAgain"><s:message code="label.generic.repeatpassword" text="Repeat password"/></label>
                            <form:password path="checkPassword" id="passwordAgain" cssClass="form-control" autocomplete="new-password" minlength="6" required="required"/>
                        </div>
                    </div>
                </fieldset>
                <c:if test="${not emailAccount and not empty recapatcha_public_key}">
                    <script src="https://www.google.com/recaptcha/api.js?hl=<c:out value='${requestScope.LANGUAGE.code}'/>" async defer></script>
                    <div class="g-recaptcha" data-sitekey="<c:out value='${recapatcha_public_key}'/>"></div>
                </c:if>
                <button id="submitRegistration" type="submit" class="btn btn-primary customer-signin-submit">
                    <s:message code="label.register.createaccount" text="Create an account"/>
                </button>
            </form:form>
        </section>
        <section class="customer-signin-card customer-signin-registration customer-register-benefits" aria-labelledby="customer-benefits-title">
            <div class="customer-signin-registration-copy">
                <h2 id="customer-benefits-title"><s:message code="label.register.whyregister" text="Why register?"/></h2>
                <p><s:message code="label.customer.signin.benefits" text="Check out faster, save your addresses, and track your orders."/></p>
                <a class="btn customer-signin-register" href="${signInUrl}"><s:message code="button.label.signin" text="Sign in"/></a>
            </div>
            <img class="customer-signin-illustration" src="<c:url value="/resources/img/checkout-account-bag.jpg"/>" width="256" height="256" alt="">
        </section>
    </div>
</div>
