<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveConfiguration" value="/admin/configuration/saveSystemConfiguration.html" />

<form:form method="POST" modelAttribute="configuration" action="${saveConfiguration}" cssClass="admin-page">
    <h3><s:message code="menu.system-configurations" text="System configurations" /></h3>
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
    </c:if>

    <div class="admin-page-grid">
        <section class="admin-page-card" aria-labelledby="system-storefront-heading">
            <h4 id="system-storefront-heading"><s:message code="menu.section.storefront" text="Storefront" /></h4>
            <div class="form-check">
                <form:checkbox id="displayCustomerSection" path="displayCustomerSection" cssClass="form-check-input" />
                <label class="form-check-label" for="displayCustomerSection"><s:message code="label.customer.displaycustomersection" text="Display customer section" /></label>
            </div>
            <div class="form-check">
                <form:checkbox id="displayContactUs" path="displayContactUs" cssClass="form-check-input" />
                <label class="form-check-label" for="displayContactUs"><s:message code="label.store.displaycontactussection" text="Display contact us page" /></label>
            </div>
            <div class="form-check">
                <form:checkbox id="displayStoreAddress" path="displayStoreAddress" cssClass="form-check-input" />
                <label class="form-check-label" for="displayStoreAddress"><s:message code="label.store.displaystoreaddress" text="Display store address" /></label>
            </div>
            <div class="form-check">
                <form:checkbox id="displaySearchBox" path="displaySearchBox" cssClass="form-check-input" />
                <label class="form-check-label" for="displaySearchBox"><s:message code="label.store.displaysearchbox" text="Display search box" /></label>
            </div>
            <div class="form-check">
                <form:checkbox id="displayPagesMenu" path="displayPagesMenu" cssClass="form-check-input" />
                <label class="form-check-label" for="displayPagesMenu"><s:message code="label.store.displaypagesmenu" text="Display pages menu" /></label>
            </div>
        </section>

        <section class="admin-page-card" aria-labelledby="system-orders-heading">
            <h4 id="system-orders-heading"><s:message code="menu.order" text="Orders" /></h4>
            <div class="form-check">
                <form:checkbox id="allowPurchaseItems" path="allowPurchaseItems" cssClass="form-check-input" />
                <label class="form-check-label" for="allowPurchaseItems"><s:message code="label.store.allowPurchaseItems" text="Allow purchase items" /></label>
            </div>
            <div class="form-check">
                <form:checkbox id="displayAddToCartOnFeaturedItems" path="displayAddToCartOnFeaturedItems" cssClass="form-check-input" />
                <label class="form-check-label" for="displayAddToCartOnFeaturedItems"><s:message code="label.store.displayaddtocartfeatured" text="Allow add to cart on featured items" /></label>
            </div>
            <div class="form-check">
                <form:checkbox id="displayCustomerAgreement" path="displayCustomerAgreement" cssClass="form-check-input" />
                <label class="form-check-label" for="displayCustomerAgreement"><s:message code="label.order.displayagreement" text="Display customer terms and policy agreement in order page" /></label>
            </div>
        </section>

        <section class="admin-page-card" aria-labelledby="system-modes-heading">
            <h4 id="system-modes-heading"><s:message code="label.configuration.modes" text="Store modes" /></h4>
            <div class="form-check">
                <form:checkbox id="testMode" path="testMode" cssClass="form-check-input" />
                <label class="form-check-label" for="testMode"><s:message code="label.store.testmode" text="Test mode" /></label>
            </div>
            <div class="form-check">
                <form:checkbox id="debugMode" path="debugMode" cssClass="form-check-input" />
                <label class="form-check-label" for="debugMode"><s:message code="label.store.debugmode" text="Debug mode" /></label>
            </div>
        </section>

        <c:if test="${not empty store.languages}">
            <section class="admin-page-card" aria-labelledby="system-search-heading">
                <h4 id="system-search-heading"><s:message code="label.configuration.search_suggestions" text="Search suggestions" /></h4>
                <c:forEach items="${store.languages}" var="language" varStatus="counter">
                    <fieldset>
                        <legend class="form-label fs-6 fw-semibold"><s:message code="label.generic.language" text="Language" /> (<c:out value="${language.code}" />)</legend>
                        <div class="form-check">
                            <form:checkbox id="search-default-${counter.index}" path="useDefaultSearchConfig['${language.code}']" cssClass="form-check-input" value="on" />
                            <label class="form-check-label" for="search-default-${counter.index}"><s:message code="label.configuration.useglobalsearch_suggestions" text="Use global pre-defined search suggestions" /></label>
                        </div>
                        <label class="form-label" for="search-path-${counter.index}">
                            <s:message code="label.configuration.globalsearch_suggestions_path" text="Global pre-defined search suggestions file path" />
                        </label>
                        <form:input id="search-path-${counter.index}" path="defaultSearchConfigPath['${language.code}']" cssClass="form-control" />
                    </fieldset>
                </c:forEach>
            </section>
        </c:if>
    </div>

    <div class="admin-page-actions">
        <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
    </div>
</form:form>
