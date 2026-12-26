<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveEinvoicing" value="/admin/tax/e-invoicing/save.html" />
<c:url var="selectEinvoicingStore" value="/admin/tax/e-invoicing/edit.html" />
<c:url var="einvoicingStoreList" value="/admin/tax/e-invoicing/stores.html" />
<c:url var="taxAuthentication" value="/admin/tax/taxconfiguration/edit.html#taxAuthURL" />
<c:url var="einvoicingStyle" value="/resources/css/e-invoicing.css"><c:param name="v" value="20" /></c:url>
<c:url var="einvoicingGlobe" value="/resources/img/e-invoicing-globe.jpg" />
<link rel="stylesheet" href="${einvoicingStyle}">
<link rel="stylesheet" href="<c:url value='/resources/css/einvoice-transmission.css?v=2' />">

<section class="einvoicing-page" aria-labelledby="einvoicing-title">
    <header class="tax-admin-banner">
        <div>
            <h3 id="einvoicing-title">E-invoicing</h3>
            <p>Manage country workflows and sandbox settings for <strong><c:out value="${einvoicingStore.storename}" /></strong>.</p>
        </div>
        <img src="${einvoicingGlobe}" alt="" width="640" height="320">
    </header>
    <p><a href="<c:url value='/admin/products/invoice-classifications/edit.html'/>?country=<c:out value='${activeEinvoicingCountry}'/>">Product invoice classifications</a>
        &middot; Manage shared DEFAULT codes by SKU. Existing seller KPD and SAT mappings remain fallbacks.</p>
    <c:set var="germanyActive" value="${activeEinvoicingCountry eq 'DE'}" />
    <c:set var="franceActive" value="${activeEinvoicingCountry eq 'FR'}" />
    <c:set var="usActive" value="${activeEinvoicingCountry eq 'US'}" />
    <c:set var="belgiumActive" value="${activeEinvoicingCountry eq 'BE'}" />
    <c:set var="croatiaActive" value="${activeEinvoicingCountry eq 'HR'}" />
    <c:set var="slovakiaActive" value="${activeEinvoicingCountry eq 'SK'}" />
    <c:set var="polandActive" value="${activeEinvoicingCountry eq 'PL'}" />
    <c:set var="belgianStore" value="${einvoicingStore.country.isoCode eq 'BE'}" />
    <c:set var="slovakStore" value="${einvoicingStore.country.isoCode eq 'SK'}" />
    <c:set var="polishStore" value="${einvoicingStore.country.isoCode eq 'PL'}" />
    <c:set var="croatianStore" value="${einvoicingStore.country.isoCode eq 'HR'}" />
    <c:set var="germanStore" value="${einvoicingStore.country.isoCode eq 'DE'}" />
    <c:set var="frenchStore" value="${einvoicingStore.country.isoCode eq 'FR'}" />
    <c:set var="usStore" value="${einvoicingStore.country.isoCode eq 'US'}" />
    <c:if test="${not empty einvoicingStores}">
        <form method="get" action="${selectEinvoicingStore}" class="einvoicing-card tax-configuration-card mb-3">
            <label class="form-label" for="einvoicing-store">Merchant store for e-invoicing</label>
            <p class="form-text">The physical origin in the HQ address map determines which merchant issues the e-invoice, including orders placed through DEFAULT. Open that merchant to configure its country settings.</p>
            <div class="d-flex flex-wrap align-items-center gap-2">
                <select class="form-select w-auto${activeEinvoicingCountry eq einvoicingStore.country.isoCode and einvoicingStores.size() gt 1 ? ' selection-prompt' : ''}" id="einvoicing-store" name="storeId"
                        data-store-list-url="${einvoicingStoreList}" data-open-store-id="${einvoicingStore.id}">
                    <c:forEach var="candidate" items="${einvoicingStores}">
                        <option value="${candidate.id}" ${candidate.id eq einvoicingStore.id ? 'selected' : ''}><c:out value="${candidate.storename}" /> (<c:out value="${candidate.code}" /><c:if test="${not empty candidate.country.isoCode}">, <c:out value="${candidate.country.isoCode}" /></c:if>)</option>
                    </c:forEach>
                </select>
                <button type="submit" class="btn btn-outline-secondary">Open store settings</button>
            </div>
        </form>
    </c:if>
    <c:forEach var="tab" items="${einvoicingCountryTabs}">
        <form method="get" action="${selectEinvoicingStore}" id="einvoicing-store-form-${tab.code()}" hidden>
            <input type="hidden" name="countryTab" value="${tab.code()}">
        </form>
    </c:forEach>
    <form:form method="POST" modelAttribute="einvoicingConfiguration" action="${saveEinvoicing}" cssClass="einvoicing-form">
        <input type="hidden" name="storeId" value="${einvoicingStore.id}">
        <input type="hidden" name="countryTab" id="einvoicing-country-tab-value" value="<c:out value='${activeEinvoicingCountry}' />">
        <form:errors path="*" cssClass="alert alert-danger" element="div" />
        <c:if test="${success}">
            <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
        </c:if>
        <fieldset class="tax-configuration-card einvoicing-card" id="einvoicing-connection">
            <legend>Shared Vertex connection</legend>
            <c:if test="${sharedEinvoicingConnectionEditable}">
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
                    <div id="taxEinvSecretHelp" class="form-text">Leave blank to keep the saved secret for the same client ID and e-invoicing URL.</div>
                </div>
            </div>
            <p class="form-text mb-0 mt-3">
                <c:choose>
                    <c:when test="${requestScope.ADMIN_STORE.code eq 'DEFAULT'}"><a href="${taxAuthentication}">Vertex authentication URL</a></c:when>
                    <c:otherwise>Vertex authentication URL</c:otherwise>
                </c:choose>
                comes from the shared tax settings on Vertex HQ (DEFAULT). All storefronts use this e-invoicing connection.
                <c:if test="${not vertexAuthConfigured}">Set it before using the Vertex connection.</c:if>
            </p>
            </c:if>
            <c:if test="${not sharedEinvoicingConnectionEditable}">
                <p class="mb-0">All storefronts use the e-invoicing connection saved on Vertex HQ (DEFAULT). Open that store's e-invoicing settings to edit it.</p>
            </c:if>
        </fieldset>

        <div class="nav nav-tabs einvoicing-country-tabs" id="einvoicing-country-tabs" role="tablist" aria-label="Country settings">
            <c:forEach items="${einvoicingCountryTabs}" var="tab">
                <c:set var="tabActive" value="${activeEinvoicingCountry eq tab.code()}" />
                <button type="button" class="nav-link ${tabActive ? 'active' : ''}" id="${tab.panelId()}-tab"
                        data-bs-toggle="tab" data-bs-target="#${tab.panelId()}" data-country="${tab.code()}" role="tab"
                        aria-controls="${tab.panelId()}" aria-selected="${tabActive}" tabindex="${tabActive ? 0 : -1}">
                    <span class="einvoicing-flag einvoicing-flag-${tab.flagCode()}" aria-hidden="true"></span><c:out value="${tab.label()}" />
                </button>
            </c:forEach>
        </div>
        <div class="tab-content">
            <section class="tab-pane ${germanyActive ? 'active' : ''}" id="einvoicing-germany" role="tabpanel" aria-labelledby="einvoicing-germany-tab" tabindex="0">
                <div class="einvoicing-country">
                    <c:set var="countryStoreCode" value="DE" />
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-country-store.jspf" %>
                    <c:forEach var="taxIdStore" items="${germanVatStores}">
                        <c:set var="storeTaxIdField" value="einvoicing-de-store-tax-id-${taxIdStore.id}" />
                        <%@ include file="/WEB-INF/jspf/admin/einvoicing-store-tax-id.jspf" %>
                    </c:forEach>
                    <c:if test="${germanStore}">
                        <fieldset class="tax-configuration-card einvoicing-card einvoicing-inputs">
                            <legend>Germany domestic B2B and B2G inputs</legend>
                            <c:set var="checkoutDraftPath" value="germanyInvoicePreview" />
                            <c:set var="checkoutDraftId" value="germany-invoice-preview" />
                            <%@ include file="/WEB-INF/jspf/admin/einvoicing-checkout-draft-option.jspf" %>
                            <p class="form-text">Business buyers use Peppol UBL. Public authorities use XRechnung. Drafts use SEPA payment instructions.</p>
                            <%@ include file="/WEB-INF/jspf/admin/einvoicing-checkout-test-option.jspf" %>
                            <div class="row g-3">
                                <div class="col-md-4">
                                    <label class="form-label" for="germanyInvoiceSender">Vertex sender ID</label>
                                    <form:input path="germanyInvoiceSender" id="germanyInvoiceSender" cssClass="form-control" maxlength="100" spellcheck="false" />
                                </div>
                                <div class="col-md-4">
                                    <label class="form-label" for="germanySellerPeppolScheme">Seller Peppol scheme</label>
                                    <form:input path="germanySellerPeppolScheme" id="germanySellerPeppolScheme" cssClass="form-control" maxlength="4" spellcheck="false" />
                                </div>
                                <div class="col-md-4">
                                    <label class="form-label" for="germanySellerPeppolEndpoint">Seller Peppol endpoint ID</label>
                                    <form:input path="germanySellerPeppolEndpoint" id="germanySellerPeppolEndpoint" cssClass="form-control" maxlength="100" spellcheck="false" />
                                </div>
                                <div class="col-md-4">
                                    <label class="form-label" for="germanyPayeeIban">SEPA payee IBAN</label>
                                    <form:input path="germanyPayeeIban" id="germanyPayeeIban" cssClass="form-control" maxlength="34" spellcheck="false" />
                                </div>
                            </div>
                            <%@ include file="/WEB-INF/jspf/admin/einvoicing-sandbox-inputs.jspf" %>
                            <%@ include file="/WEB-INF/jspf/admin/einvoicing-test-fields.jspf" %>
                        </fieldset>
                        <%@ include file="/WEB-INF/jspf/admin/einvoicing-checkout-transmission.jspf" %>
                        <%@ include file="/WEB-INF/jspf/admin/einvoicing-sandbox.jspf" %>
                    </c:if>

                </div>
            </section>

            <section class="tab-pane ${franceActive ? 'active' : ''}" id="einvoicing-france" role="tabpanel" aria-labelledby="einvoicing-france-tab" tabindex="0">
                <div class="einvoicing-country">
                <c:set var="countryStoreCode" value="FR" />
                <%@ include file="/WEB-INF/jspf/admin/einvoicing-country-store.jspf" %>
                <c:url var="franceOrderReplay" value="/admin/tax/e-invoicing/demo/design-previews/vertex-ecomm-france-b2b-order.html" />
                <p class="tax-configuration-card einvoicing-card">
                    <a href="${franceOrderReplay}">Open France B2B TEST order 912237351</a>
                    &middot; Replay the sale and switch to the buyer's invoice match.
                </p>
                <c:forEach var="taxIdStore" items="${frenchVatStores}">
                    <c:set var="storeTaxIdField" value="einvoicing-fr-store-tax-id-${taxIdStore.id}" />
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-store-tax-id.jspf" %>
                </c:forEach>
                <fieldset class="tax-configuration-card einvoicing-card einvoicing-inputs">
                    <legend>France domestic checkout inputs</legend>
                    <c:if test="${not frenchStore}">
                        <p class="form-text">Select a French merchant store to enable B2B previews.</p>
                    </c:if>
                    <c:if test="${frenchStore}">
                    <c:set var="checkoutDraftPath" value="franceB2bPreview" />
                    <c:set var="checkoutDraftId" value="france-b2b-preview" />
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-checkout-draft-option.jspf" %>
                    <p class="form-text">For domestic goods sales, B2B (Flux 2) requires a business name and a verified French VAT number. For B2G (Chorus Pro), enter the public authority's purchase order as the buyer reference.</p>
                    <p class="form-text">Vertex - Sales TEST uses seller VAT FR58111111155 and scheme 0225. The seller endpoint is 111111155. The buyer endpoint is 111111151 for B2B and 111111151_11111115100010 for B2G.</p>
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-checkout-test-option.jspf" %>
                    <details>
                        <summary>B2B and B2G payment notes</summary>
                        <p class="form-text">Blank fields use illustrative TEST terms. Review them before using a draft.</p>
                        <label for="franceB2bLatePaymentNote">Late interest (PMD)</label>
                        <form:input path="franceB2bLatePaymentNote" cssClass="form-control" maxlength="1024" />
                        <label for="franceB2bRecoveryFeeNote">Recovery fee (PMT)</label>
                        <form:input path="franceB2bRecoveryFeeNote" cssClass="form-control" maxlength="1024" />
                        <label for="franceB2bDiscountNote">Early payment discount (AAB)</label>
                        <form:input path="franceB2bDiscountNote" cssClass="form-control" maxlength="1024" />
                    </details>
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-peppol-seller.jspf" %>
                    <label for="franceB2gPayeeBic">B2G payee bank BIC</label>
                    <form:input path="franceB2gPayeeBic" cssClass="form-control" maxlength="11" />
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-sandbox-inputs.jspf" %>
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-test-fields.jspf" %>
                    </c:if>
                </fieldset>
                <c:if test="${frenchStore}">
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-checkout-transmission.jspf" %>
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-sandbox.jspf" %>
                </c:if>
                </div>
            </section>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-belgium.jspf" %>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-croatia.jspf" %>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-slovakia.jspf" %>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-poland.jspf" %>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-mexico.jspf" %>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-peppol-checkout.jspf" %>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-country-profile.jspf" %>
            <section class="tab-pane ${usActive ? 'active' : ''}" id="einvoicing-us" role="tabpanel" aria-labelledby="einvoicing-us-tab" tabindex="0">
                <div class="einvoicing-country">
                    <c:set var="countryStoreCode" value="US" />
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-country-store.jspf" %>
                    <c:choose>
                        <c:when test="${usStore}">
                            <c:set var="taxIdStore" value="${einvoicingStore}" />
                            <c:set var="storeTaxIdField" value="einvoicing-us-store-tax-id" />
                            <%@ include file="/WEB-INF/jspf/admin/einvoicing-store-tax-id.jspf" %>
                            <p class="tax-configuration-card einvoicing-card">Vertex TEST sending is unavailable for this country.</p>
                            <%@ include file="/WEB-INF/jspf/admin/einvoicing-test-fields.jspf" %>
                        </c:when>
                        <c:otherwise>
                            <p class="form-text einvoicing-card tax-configuration-card">Select a U.S. merchant store to view its EIN.</p>
                        </c:otherwise>
                    </c:choose>
                </div>
            </section>
        </div>
        <div class="form-actions d-flex flex-wrap align-items-center justify-content-end gap-2">
            <button type="submit" class="btn btn-primary">Save e-invoicing settings</button>
        </div>
    </form:form>
</section>
<c:url var="storeSandboxScript" value="/resources/js/e-invoicing-sandbox.js?v=21" />
<c:url var="einvoicingTabsScript" value="/resources/js/e-invoicing-tabs.js"><c:param name="v" value="10" /></c:url>
<script defer src="<c:url value='/resources/js/einvoice-transmission.js?v=4' />"></script>
<script defer src="<c:url value='/resources/js/e-invoicing-checkout-status.js?v=1' />"></script>
<script defer src="${storeSandboxScript}"></script>
<script defer src="<c:url value='/resources/js/e-invoicing-croatia-payment.js?v=7' />"></script>
<script defer src="${einvoicingTabsScript}"></script>
