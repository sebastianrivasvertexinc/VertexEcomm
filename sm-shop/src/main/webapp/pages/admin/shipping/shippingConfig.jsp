<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<section id="shipping-config" aria-labelledby="shipping-heading">
    <h3 id="shipping-heading"><s:message code="label.shipping.title" text="Shipping configuration" /></h3>
    <c:url var="shippingConfigurationSave" value="/admin/shipping/saveShippingConfiguration.html" />
    <form:form method="POST" modelAttribute="configuration" action="${shippingConfigurationSave}">
        <form:errors path="*" cssClass="alert alert-danger" element="div" />
        <c:if test="${success != null}">
            <div class="alert alert-success" role="status"><s:message code="message.success" text="Saved" /></div>
        </c:if>
        <fieldset class="shipping-mode">
            <legend><s:message code="label.shipping.mode" text="Shipping mode" /></legend>
            <label><form:radiobutton path="shipType" value="NATIONAL" />
                <s:message code="label.shipping.national" text="National" /></label>
            <label><form:radiobutton path="shipType" value="INTERNATIONAL" />
                <s:message code="label.shipping.international" text="International" /></label>
            <form:hidden path="shipBaseType" />
            <form:hidden path="shipOptionPriceType" />
            <button type="submit" class="btn btn-primary">Save mode</button>
        </fieldset>
    </form:form>
    <p class="form-text">Country changes save automatically.</p>
</section>

<s:message code="label.shipping.countries" text="Shipping countries" var="listTitle" />
<admin:catalogueList title="${listTitle}" entity="code"
                     endpoint="/admin/shipping/countries/paging.html"
                     localPaging="true"
                     update="/admin/shipping/countries/update.html"
                     columns="code:label.entity.code,name:label.entity.name,supported:label.entity.enabled:toggle">
    <jsp:attribute name="filters">
        <label>Shipping status
            <select class="form-select" data-boolean-filter="supported">
                <option value="">All countries</option>
                <option value="true">Enabled</option>
                <option value="false">Disabled</option>
            </select>
        </label>
    </jsp:attribute>
</admin:catalogueList>
