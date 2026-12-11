<%@ tag body-content="empty" pageEncoding="UTF-8" %>
<%@ attribute name="title" required="true" %>
<%@ attribute name="section" required="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="s" uri="http://www.springframework.org/tags" %>

<header class="customer-hub-hero customer-hub-hero-compact">
    <div class="customer-hub-intro">
        <a class="customer-hub-back" href="<c:url value='/shop/customer/dashboard.html' />">
            <i class="fa fa-angle-left" aria-hidden="true"></i>
            <s:message code="label.customer.myaccount" text="My Account" />
        </a>
        <h1 id="customer-hub-title"><c:out value="${title}" /></h1>
    </div>
    <img class="customer-hub-illustration" src="<c:url value='/resources/img/checkout-account-bag.jpg' />"
         width="256" height="256" alt="">
</header>
<s:message code="label.customer.myaccount" text="My Account" var="navigationLabel" />
<nav class="customer-hub-nav" aria-label="<c:out value='${navigationLabel}' />">
    <a href="<c:url value='/shop/customer/orders.html' />" aria-current="${section eq 'orders' ? 'true' : 'false'}">
        <i class="fa fa-shopping-cart" aria-hidden="true"></i><s:message code="label.order.recent" text="Recent orders" />
    </a>
    <a href="<c:url value='/shop/customer/billing.html' />" aria-current="${section eq 'billing' ? 'true' : 'false'}">
        <i class="fa fa-map-marker" aria-hidden="true"></i><s:message code="label.customer.billingshipping" text="Billing &amp; shipping information" />
    </a>
    <a href="<c:url value='/shop/customer/password.html' />" aria-current="${section eq 'password' ? 'true' : 'false'}">
        <i class="fa fa-lock" aria-hidden="true"></i><s:message code="menu.change-password" text="Change password" />
    </a>
    <a class="customer-hub-nav-logout" href="<c:url value='/shop/customer/logout' />">
        <i class="fa fa-sign-out" aria-hidden="true"></i><s:message code="button.label.logout" text="Logout" />
    </a>
</nav>
