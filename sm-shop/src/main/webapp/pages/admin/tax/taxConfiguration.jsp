<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveTaxConfiguration" value="/admin/tax/taxconfiguration/save.html" />

<form:form method="POST" modelAttribute="taxConfiguration" action="${saveTaxConfiguration}">
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status">
            <s:message code="message.success" text="Settings saved" />
        </div>
    </c:if>

    <fieldset>
        <legend><s:message code="label.tax.taxconfiguration" text="Tax basis calculation" /></legend>
        <div class="form-check">
            <form:radiobutton cssClass="form-check-input" id="taxBasisStore" path="taxBasisCalculation" value="STOREADDRESS" />
            <label for="taxBasisStore" class="form-check-label"><s:message code="label.tax.storeaddress" text="Store address" /></label>
        </div>
        <div class="form-check">
            <form:radiobutton cssClass="form-check-input" id="taxBasisShipping" path="taxBasisCalculation" value="SHIPPINGADDRESS" />
            <label for="taxBasisShipping" class="form-check-label"><s:message code="label.shipping.shippingaddress" text="Shipping address" /></label>
        </div>
        <div class="form-check">
            <form:radiobutton cssClass="form-check-input" id="taxBasisBilling" path="taxBasisCalculation" value="BILLINGADDRESS" />
            <label for="taxBasisBilling" class="form-check-label"><s:message code="label.shipping.billingaddress" text="Billing address" /></label>
        </div>
    </fieldset>

    <fieldset class="tax-configuration-card">
        <legend>Vertex authentication</legend>
        <label class="form-label" for="taxAuthURL"><s:message code="label.tax.authurl" text="Authentication URL" /></label>
        <form:input cssClass="form-control" id="taxAuthURL" path="taxAuthURL" inputmode="url" spellcheck="false" />
    </fieldset>

    <fieldset class="tax-configuration-card">
        <legend>Vertex O Series calculation</legend>
        <div class="row g-3">
            <div class="col-xl-6">
                <label class="form-label" for="taxCalcURL"><s:message code="label.tax.vertextaxcalcurl" text="Tax calculation URL" /></label>
                <form:input cssClass="form-control" id="taxCalcURL" path="taxCalcURL" inputmode="url" spellcheck="false" />
            </div>
            <div class="col-md-6 col-xl-3">
                <label class="form-label" for="taxCalcClientId"><s:message code="label.tax.vertexcalcclientid" text="Client ID" /></label>
                <form:input cssClass="form-control" id="taxCalcClientId" path="taxCalcClientId" autocomplete="off" spellcheck="false" />
            </div>
            <div class="col-md-6 col-xl-3">
                <label class="form-label" for="taxCalcClientSecret"><s:message code="label.tax.vertexcalcclientsecret" text="Client secret" /></label>
                <form:password cssClass="form-control" id="taxCalcClientSecret" path="taxCalcClientSecret" showPassword="false"
                               autocomplete="new-password" aria-describedby="taxCalcSecretHelp" />
                <div id="taxCalcSecretHelp" class="form-text">Leave blank to keep the saved secret for the same client ID and authentication URL.</div>
            </div>
        </div>
    </fieldset>

    <fieldset class="tax-configuration-card">
        <legend>Vertex eInvoicing</legend>
        <div class="row g-3">
            <div class="col-xl-6">
                <label class="form-label" for="taxEinvURL"><s:message code="label.tax.vertexeinvurl" text="eInvoicing URL" /></label>
                <form:input cssClass="form-control" id="taxEinvURL" path="taxEinvURL" inputmode="url" spellcheck="false" />
            </div>
            <div class="col-md-6 col-xl-3">
                <label class="form-label" for="taxEinvClientId"><s:message code="label.tax.vertexeinvclientid" text="Client ID" /></label>
                <form:input cssClass="form-control" id="taxEinvClientId" path="taxEinvClientId" autocomplete="off" spellcheck="false" />
            </div>
            <div class="col-md-6 col-xl-3">
                <label class="form-label" for="taxEinvClientSecret"><s:message code="label.tax.vertexeinvclientSecret" text="Client secret" /></label>
                <form:password cssClass="form-control" id="taxEinvClientSecret" path="taxEinvClientSecret" showPassword="false"
                               autocomplete="new-password" aria-describedby="taxEinvSecretHelp" />
                <div id="taxEinvSecretHelp" class="form-text">Leave blank to keep the saved secret for the same client ID and authentication URL.</div>
            </div>
        </div>
    </fieldset>

    <fieldset class="tax-configuration-card">
        <legend>Taxamo</legend>
        <div class="row g-3">
            <div class="col-md-6">
                <label class="form-label" for="taxamoValidationURL"><s:message code="label.tax.taxamovalidationurl" text="Validation URL" /></label>
                <form:input cssClass="form-control" id="taxamoValidationURL" path="taxamoValidationURL" inputmode="url" spellcheck="false"
                            aria-describedby="taxamoUrlHelp" />
                <div id="taxamoUrlHelp" class="form-text">Use the Taxamo v2 API base URL, for example https://services.taxamo.com/api/v2.</div>
            </div>
            <div class="col-md-6">
                <label class="form-label" for="taxamoAuthToken"><s:message code="label.tax.taxamoauthtoken" text="Authentication token" /></label>
                <form:password cssClass="form-control" id="taxamoAuthToken" path="taxamoAuthToken" showPassword="false"
                               autocomplete="new-password" aria-describedby="taxamoTokenHelp" />
                <div id="taxamoTokenHelp" class="form-text">Leave blank to keep the saved token for the same validation URL.</div>
            </div>
        </div>
    </fieldset>

    <fieldset id="smart-categorization-settings" class="tax-configuration-card">
        <legend>Smart Categorization</legend>
        <div class="row g-3">
            <div class="col-md-5">
                <label class="form-label" for="smartCatClientId">Client ID</label>
                <form:input cssClass="form-control" id="smartCatClientId" path="smartCategorizationClientId" autocomplete="off" />
            </div>
            <div class="col-md-5">
                <label class="form-label" for="smartCatSecret">Client secret</label>
                <form:password cssClass="form-control" id="smartCatSecret" path="smartCategorizationClientSecret" showPassword="false"
                               autocomplete="new-password" aria-describedby="smartCatSecretHelp" />
                <div id="smartCatSecretHelp" class="form-text">Leave blank to keep the saved secret for the same client ID.</div>
            </div>
            <div class="col-md-2">
                <label class="form-label" for="smartCatIdentifier">Identifier type</label>
                <form:input cssClass="form-control" id="smartCatIdentifier" path="smartCategorizationIdentifierType" placeholder="SKU" maxlength="24" aria-describedby="smartCatIdentifierHelp" />
                <div id="smartCatIdentifierHelp" class="form-text">Match the identifier type in your Vertex Smart Categorization account. For example, GTIN uses the number on the product barcode.</div>
            </div>
        </div>
    </fieldset>

    <c:url var="oseriesTaxpayersUrl" value="/admin/tax/taxconfiguration/oseries-taxpayers.html" />
    <fieldset id="oseries-configuration-settings" class="tax-configuration-card"
              data-taxpayers-url="<c:out value='${oseriesTaxpayersUrl}' />" data-seller-code="<c:out value='${oseriesSellerCode}' />">
        <legend>O Series Tax Configuration</legend>
        <div class="row g-3">
            <div class="col-md-7">
                <label class="form-label" for="oseriesConfigUrl">Configuration API base URL</label>
                <form:input cssClass="form-control" id="oseriesConfigUrl" path="oseriesConfigUrl"
                            inputmode="url" spellcheck="false" aria-describedby="oseriesConfigHelp" />
                <div id="oseriesConfigHelp" class="form-text">Enter your Vertex HTTPS site address or the full /tax-config-api/config/v2 URL.</div>
            </div>
            <div class="col-md-5">
                <label class="form-label" for="oseriesTaxpayerId">Taxpayer ID (UUID)</label>
                <form:input cssClass="form-control" id="oseriesTaxpayerId" path="oseriesTaxpayerId" maxlength="36" spellcheck="false" />
                <div class="form-text">Choose a taxpayer from the connected O Series partition.</div>
            </div>
            <div class="col-md-6">
                <label class="form-label" for="oseriesClientId">Configuration client ID</label>
                <form:input cssClass="form-control" id="oseriesClientId" path="oseriesClientId" autocomplete="off" spellcheck="false" />
            </div>
            <div class="col-md-6">
                <label class="form-label" for="oseriesClientSecret">Configuration client secret</label>
                <form:password cssClass="form-control" id="oseriesClientSecret" path="oseriesClientSecret" showPassword="false"
                               autocomplete="new-password" aria-describedby="oseriesSecretHelp" />
                <div id="oseriesSecretHelp" class="form-text">
                    <c:choose>
                        <c:when test="${not empty taxConfiguration.oseriesClientSecret}">
                            A configuration secret is saved. Leave blank to keep it for the same client ID and site.
                        </c:when>
                        <c:otherwise>
                            Leave both credential fields blank to use the saved calculation credentials on the same Vertex host.
                        </c:otherwise>
                    </c:choose>
                </div>
            </div>
            <div class="col-12">
                <label class="form-label" for="oseries-taxpayer-query">Taxpayer code or name</label>
                <div class="d-flex flex-wrap gap-2">
                    <input class="form-control flex-grow-1 w-auto" type="search" id="oseries-taxpayer-query" maxlength="128"
                           value="<c:out value='${oseriesSellerCode}' />">
                    <button type="button" class="btn btn-outline-secondary" id="oseries-find-taxpayers">
                        <span class="spinner-border spinner-border-sm align-middle me-2" id="oseries-taxpayer-spinner" aria-hidden="true" hidden></span>Find taxpayers
                    </button>
                </div>
                <div class="form-text">Uses the saved connection. Clear the search to browse active taxpayers.</div>
                <div class="mt-2" id="oseries-taxpayer-results" hidden>
                    <label class="form-label" for="oseries-taxpayer-choice">Taxpayer in O Series</label>
                    <select class="form-select" id="oseries-taxpayer-choice"></select>
                </div>
                <p class="form-text mb-0" id="oseries-taxpayer-status" role="status"></p>
            </div>
        </div>
    </fieldset>

    <div class="form-actions d-flex justify-content-end">
        <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
    </div>
</form:form>
<c:url var="oseriesTaxpayerScript" value="/resources/js/oseries-taxpayer-picker.js">
    <c:param name="v" value="2" />
</c:url>
<script defer src="${oseriesTaxpayerScript}"></script>
