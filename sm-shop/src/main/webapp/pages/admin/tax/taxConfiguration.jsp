<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveTaxConfiguration" value="/admin/tax/taxconfiguration/save.html" />
<c:url var="einvoicingUrl" value="/admin/tax/e-invoicing/edit.html" />
<c:url var="addressRoutingMap" value="/resources/img/address-routing-map.jpg" />
<c:url var="taxAddressRoutingStyles" value="/resources/css/tax-address-routing.css"><c:param name="v" value="8" /></c:url>
<link rel="stylesheet" href="${taxAddressRoutingStyles}">

<header class="tax-admin-banner tax-routing-banner">
    <div>
        <h3 id="address-routing-title">Address Routing</h3>
        <p>All stores use the taxpayer and address map saved on DEFAULT.</p>
    </div>
    <img src="${addressRoutingMap}" alt="" width="960" height="480">
</header>

<form:form method="POST" modelAttribute="taxConfiguration" action="${saveTaxConfiguration}">
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status">
            <s:message code="message.success" text="Settings saved" />
        </div>
    </c:if>

    <c:if test="${routingEditable}">
    <fieldset class="tax-configuration-card tax-routing" id="tax-address-routing" aria-labelledby="address-routing-title">
        <c:if test="${addressMapSaved}">
            <div class="alert alert-success" id="tax-routing-saved" role="status">Taxpayer and address routing saved for all stores.</div>
        </c:if>
        <c:url var="oseriesTaxpayersUrl" value="/admin/tax/taxconfiguration/oseries-taxpayers.html" />
        <section class="tax-routing-taxpayer" id="oseries-routing-taxpayer" aria-labelledby="routing-taxpayer-title"
                 data-taxpayers-url="<c:out value='${oseriesTaxpayersUrl}' />">
            <div>
                <h3 id="routing-taxpayer-title">O Series taxpayer</h3>
                <input type="hidden" id="oseriesTaxpayerId" name="oseriesTaxpayerId" value="">
                <output id="taxpayer-selection" for="oseries-taxpayer-choice"><c:choose>
                    <c:when test="${not empty savedAddressRouting.oseriesTaxpayerCode}">
                        <c:out value="${savedAddressRouting.oseriesTaxpayerCode}" /><c:if test="${not empty savedAddressRouting.oseriesTaxpayerName}"> · <c:out value="${savedAddressRouting.oseriesTaxpayerName}" /></c:if>
                    </c:when>
                    <c:otherwise><c:out value="${oseriesSellerCode}" /> (default company)</c:otherwise>
                </c:choose></output>
                <p class="form-text">Used for tax mappings, quotes and orders. Choose origin addresses separately below.</p>
            </div>
            <div class="taxpayer-search">
                <label class="form-label" for="oseries-taxpayer-query">Taxpayer code or name</label>
                <div class="d-flex flex-wrap gap-2">
                    <input class="form-control flex-grow-1 w-auto" type="search" id="oseries-taxpayer-query" maxlength="128"
                           placeholder="Search by exact code or name">
                    <button type="button" class="btn btn-outline-secondary" id="oseries-find-taxpayers">
                        <span class="spinner-border spinner-border-sm align-middle me-2" id="oseries-taxpayer-spinner" aria-hidden="true" hidden></span>Find taxpayers
                    </button>
                </div>
                <div class="form-text">Leave the search blank to browse active taxpayers.</div>
                <div class="mt-2" id="oseries-taxpayer-results" hidden>
                    <label class="form-label" for="oseries-taxpayer-choice">Taxpayer in O Series</label>
                    <select class="form-select" id="oseries-taxpayer-choice"></select>
                </div>
                <p class="form-text mb-0" id="oseries-taxpayer-status" role="status"></p>
            </div>
        </section>
        <p class="tax-routing-instructions" id="tax-routing-instructions">Drag a source to a role, or choose one from its menu. Leave either origin empty to omit it.</p>
        <div class="tax-routing-flow" aria-describedby="tax-routing-instructions">
            <div class="tax-routing-addresses">
                <h3>Address sources</h3>
                <div class="tax-routing-source-list">
                    <div class="tax-routing-source-group">
                        <h4>Order and store addresses</h4>
                        <span class="tax-routing-node" draggable="false" data-address-source="SELLER" data-source-label="Selling store">Selling store</span>
                        <span class="tax-routing-node" draggable="false" data-address-source="LOCAL" data-source-label="Local country store">Local country store</span>
                        <span class="tax-routing-node" draggable="false" data-address-source="SHIPPING" data-source-label="Ship-to address">Ship-to address</span>
                        <span class="tax-routing-node" draggable="false" data-address-source="BILLING" data-source-label="Billing address">Billing address</span>
                    </div>
                    <c:if test="${not empty routingStoreNodes}">
                        <div class="tax-routing-source-group">
                            <h4>Merchant stores</h4>
                            <sec:authorize access="hasRole('SUPERADMIN')" var="canConfigureMerchantInvoices" />
                            <c:forEach var="routingStore" items="${routingStoreNodes}">
                                <span class="tax-routing-node tax-routing-store" draggable="false" data-address-source="STORE:<c:out value='${routingStore.code}' />">
                                    <span><c:out value="${routingStore.storename}" /></span>
                                    <small><c:out value="${routingStore.code}" /><c:if test="${routingStore.businessAddress}"> · Business</c:if><c:if test="${routingHeadquarters[routingStore.code]}"> · HQ</c:if></small>
                                    <c:if test="${canConfigureMerchantInvoices}">
                                        <c:url var="merchantInvoices" value="/admin/tax/e-invoicing/edit.html">
                                            <c:param name="storeId" value="${routingStore.id}" />
                                        </c:url>
                                        <a href="${merchantInvoices}" draggable="false" aria-label="Configure e-invoicing for <c:out value='${routingStore.storename}' />">E-invoicing</a>
                                    </c:if>
                                </span>
                            </c:forEach>
                        </div>
                    </c:if>
                </div>
            </div>
            <canvas class="tax-routing-connections" aria-hidden="true" hidden></canvas>
            <div class="tax-routing-roles">
                <h3>O Series address roles</h3>
                <c:forTokens items="administrativeOrigin,physicalOrigin,administrativeDestination,destination" delims="," var="role">
                    <c:choose>
                        <c:when test="${role == 'administrativeOrigin'}"><c:set var="roleLabel" value="Administrative origin" /></c:when>
                        <c:when test="${role == 'physicalOrigin'}"><c:set var="roleLabel" value="Physical origin" /></c:when>
                        <c:when test="${role == 'administrativeDestination'}"><c:set var="roleLabel" value="Administrative destination" /></c:when>
                        <c:otherwise><c:set var="roleLabel" value="Destination" /></c:otherwise>
                    </c:choose>
                    <c:set var="rolePath" value="${role}Source" />
                    <c:set var="selectedSource" value="${taxConfiguration[rolePath]}" />
                    <div class="tax-routing-role" data-address-role="${role}"
                         data-saved-source="<c:out value='${savedAddressRouting[rolePath]}' />">
                        <label for="tax-route-${role}">${roleLabel}</label>
                        <form:select cssClass="form-select" path="${rolePath}" id="tax-route-${role}"
                                     htmlEscape="true">
                            <c:if test="${role != 'destination'}">
                                <form:option value="NONE" label="Leave empty" />
                            </c:if>
                            <optgroup label="Order and store addresses">
                                <form:option value="SELLER" label="Selling store" />
                                <form:option value="LOCAL" label="Local country store" />
                                <form:option value="SHIPPING" label="Ship-to address" />
                                <form:option value="BILLING" label="Billing address" />
                            </optgroup>
                            <c:if test="${not empty routingStores}">
                                <optgroup label="Merchant stores"><form:options items="${routingStores}" htmlEscape="true" /></optgroup>
                            </c:if>
                            <c:if test="${fn:startsWith(selectedSource, 'STORE:') and empty routingStores[selectedSource]}">
                                <form:option value="${selectedSource}" label="Unavailable merchant store" />
                            </c:if>
                        </form:select>
                        <form:errors path="${rolePath}" cssClass="error" />
                    </div>
                </c:forTokens>
            </div>
        </div>
        <div class="tax-routing-footer">
            <p class="form-text">Selling store uses the merchant taking the order. A named store supplies its own address. Pickup uses the collection location as the destination. Ship-to uses checkout shipping details, falling back to billing when delivery is absent.</p>
            <div class="tax-routing-actions">
                <button type="button" class="btn btn-outline-secondary btn-sm" id="tax-routing-reset" hidden>Discard changes</button>
                <button type="submit" class="btn btn-primary btn-sm" name="saveAddressMap" value="true">Save taxpayer and routing</button>
            </div>
        </div>
        <p class="tax-routing-status" id="tax-routing-status" role="status"></p>
    </fieldset>
    </c:if>
</form:form>

<form:form method="POST" modelAttribute="taxConfiguration" action="${saveTaxConfiguration}" id="tax-connection-settings">
    <p class="form-text">A merchant selected as Physical origin supplies the e-invoice seller, currency and country settings. The storefront keeps the order and payment. Use Selling store for the storefront&#39;s own settings. <a href="${einvoicingUrl}">Configure merchant e-invoicing</a> separately for each seller.</p>
    <c:if test="${not sharedTaxConnectionsEditable}">
        <section class="tax-configuration-card" aria-labelledby="shared-tax-connections-title">
            <h2 id="shared-tax-connections-title" class="h5">Shared tax connections</h2>
            <p class="mb-0">All storefronts use the Vertex authentication, O Series calculation, and Taxamo settings saved under Vertex HQ (DEFAULT).</p>
        </section>
    </c:if>
    <c:if test="${sharedTaxConnectionsEditable}">
    <fieldset class="tax-configuration-card">
        <legend>Vertex authentication</legend>
        <label class="form-label" for="taxAuthURL"><s:message code="label.tax.authurl" text="Authentication URL" /></label>
        <form:input cssClass="form-control" id="taxAuthURL" path="taxAuthURL" inputmode="url" spellcheck="false" />
        <p class="form-text mb-0">Used by tax calculation and <a href="${einvoicingUrl}">e-invoicing</a> across all storefronts. After changing this URL, re-enter the shared calculation and e-invoicing secrets.</p>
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

    </c:if>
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

    <fieldset id="oseries-configuration-settings" class="tax-configuration-card">
        <legend>O Series Tax Configuration</legend>
        <div class="row g-3">
            <div class="col-12">
                <label class="form-label" for="oseriesConfigUrl">Configuration API base URL</label>
                <form:input cssClass="form-control" id="oseriesConfigUrl" path="oseriesConfigUrl"
                            inputmode="url" spellcheck="false" aria-describedby="oseriesConfigHelp" />
                <div id="oseriesConfigHelp" class="form-text">Enter your Vertex HTTPS site address or the full /tax-config-api/config/v2 URL.</div>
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
        </div>
    </fieldset>

    <div class="form-actions d-flex justify-content-end">
        <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
    </div>
</form:form>
<c:url var="oseriesTaxpayerScript" value="/resources/js/oseries-taxpayer-picker.js">
    <c:param name="v" value="3" />
</c:url>
<script defer src="${oseriesTaxpayerScript}"></script>
<c:url var="taxAddressRoutingScript" value="/resources/js/tax-address-routing.js"><c:param name="v" value="8" /></c:url>
<script defer src="${taxAddressRoutingScript}"></script>
