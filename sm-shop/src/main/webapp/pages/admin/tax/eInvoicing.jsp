<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveEinvoicing" value="/admin/tax/e-invoicing/save.html" />
<c:url var="selectEinvoicingStore" value="/admin/tax/e-invoicing/edit.html" />
<c:url var="taxAuthentication" value="/admin/tax/taxconfiguration/edit.html#taxAuthURL" />
<c:url var="einvoicingStyle" value="/resources/css/e-invoicing.css"><c:param name="v" value="12" /></c:url>
<c:url var="einvoicingGlobe" value="/resources/img/e-invoicing-globe.jpg" />
<link rel="stylesheet" href="${einvoicingStyle}">

<section class="einvoicing-page" aria-labelledby="einvoicing-title">
    <header class="tax-admin-banner">
        <div>
            <h3 id="einvoicing-title">E-invoicing</h3>
            <p>Manage the Vertex connection, country workflows, and sandbox settings for <strong><c:out value="${einvoicingStore.storename}" /></strong>.</p>
        </div>
        <img src="${einvoicingGlobe}" alt="" width="640" height="320">
    </header>
    <c:set var="germanyActive" value="${activeEinvoicingCountry eq 'DE'}" />
    <c:set var="franceActive" value="${activeEinvoicingCountry eq 'FR'}" />
    <c:set var="usActive" value="${activeEinvoicingCountry eq 'US'}" />
    <c:set var="belgiumActive" value="${activeEinvoicingCountry eq 'BE'}" />
    <c:set var="slovakiaActive" value="${activeEinvoicingCountry eq 'SK'}" />
    <c:set var="polandActive" value="${activeEinvoicingCountry eq 'PL'}" />
    <c:set var="belgianStore" value="${einvoicingStore.country.isoCode eq 'BE'}" />
    <c:set var="slovakStore" value="${einvoicingStore.country.isoCode eq 'SK'}" />
    <c:set var="polishStore" value="${einvoicingStore.country.isoCode eq 'PL'}" />
    <c:set var="germanStore" value="${einvoicingStore.country.isoCode eq 'DE'}" />
    <c:set var="frenchStore" value="${einvoicingStore.country.isoCode eq 'FR'}" />
    <c:set var="usStore" value="${einvoicingStore.country.isoCode eq 'US'}" />
    <c:if test="${not empty einvoicingStores}">
        <form method="get" action="${selectEinvoicingStore}" class="einvoicing-card tax-configuration-card mb-3">
            <label class="form-label" for="einvoicing-store">All merchant stores</label>
            <div class="d-flex flex-wrap align-items-center gap-2">
                <select class="form-select w-auto" id="einvoicing-store" name="storeId">
                    <c:forEach var="candidate" items="${einvoicingStores}">
                        <option value="${candidate.id}" ${candidate.id eq einvoicingStore.id ? 'selected' : ''}><c:out value="${candidate.storename}" /> (<c:out value="${candidate.code}" /><c:if test="${not empty candidate.country.isoCode}">, <c:out value="${candidate.country.isoCode}" /></c:if>)</option>
                    </c:forEach>
                </select>
                <button type="submit" class="btn btn-outline-secondary">Open store settings</button>
            </div>
        </form>
    </c:if>
    <c:forEach var="countryStores" items="${einvoicingCountryStores}">
        <c:if test="${not empty countryStores.value}">
            <form method="get" action="${selectEinvoicingStore}" id="einvoicing-store-form-${countryStores.key}" hidden>
                <input type="hidden" name="countryTab" value="${countryStores.key}">
            </form>
        </c:if>
    </c:forEach>
    <form:form method="POST" modelAttribute="einvoicingConfiguration" action="${saveEinvoicing}" cssClass="einvoicing-form">
        <input type="hidden" name="storeId" value="${einvoicingStore.id}">
        <input type="hidden" name="countryTab" id="einvoicing-country-tab-value" value="<c:out value='${activeEinvoicingCountry}' />">
        <form:errors path="*" cssClass="alert alert-danger" element="div" />
        <c:if test="${success}">
            <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
        </c:if>
        <fieldset class="tax-configuration-card einvoicing-card" id="einvoicing-connection">
            <legend>Vertex connection</legend>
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
                    <div id="taxEinvSecretHelp" class="form-text">Leave blank to keep the saved secret for the same client ID.</div>
                </div>
            </div>
            <p class="form-text mb-0 mt-3">
                <c:choose>
                    <c:when test="${einvoicingStore.id eq requestScope.ADMIN_STORE.id}"><a href="${taxAuthentication}">Vertex authentication URL</a></c:when>
                    <c:otherwise>Vertex authentication URL</c:otherwise>
                </c:choose>
                is shared with the tax calculation settings for this store.
                <c:if test="${not vertexAuthConfigured}">Set it before using the Vertex connection.</c:if>
            </p>
        </fieldset>

        <div class="nav nav-tabs einvoicing-country-tabs" id="einvoicing-country-tabs" role="tablist" aria-label="Country settings">
            <button type="button" class="nav-link ${germanyActive ? 'active' : ''}" id="einvoicing-germany-tab"
                    data-bs-toggle="tab" data-bs-target="#einvoicing-germany" data-country="DE" role="tab"
                    aria-controls="einvoicing-germany" aria-selected="${germanyActive}" tabindex="${germanyActive ? 0 : -1}">
                <span class="einvoicing-flag einvoicing-flag-de" aria-hidden="true"></span>Germany
            </button>
            <button type="button" class="nav-link ${franceActive ? 'active' : ''}" id="einvoicing-france-tab"
                    data-bs-toggle="tab" data-bs-target="#einvoicing-france" data-country="FR" role="tab"
                    aria-controls="einvoicing-france" aria-selected="${franceActive}" tabindex="${franceActive ? 0 : -1}">
                <span class="einvoicing-flag einvoicing-flag-fr" aria-hidden="true"></span>France
            </button>
            <button type="button" class="nav-link ${belgiumActive ? 'active' : ''}" id="einvoicing-belgium-tab"
                    data-bs-toggle="tab" data-bs-target="#einvoicing-belgium" data-country="BE" role="tab"
                    aria-controls="einvoicing-belgium" aria-selected="${belgiumActive}" tabindex="${belgiumActive ? 0 : -1}">
                <span class="einvoicing-flag einvoicing-flag-be" aria-hidden="true"></span>Belgium
            </button>
            <button type="button" class="nav-link ${slovakiaActive ? 'active' : ''}" id="einvoicing-slovakia-tab"
                    data-bs-toggle="tab" data-bs-target="#einvoicing-slovakia" data-country="SK" role="tab"
                    aria-controls="einvoicing-slovakia" aria-selected="${slovakiaActive}" tabindex="${slovakiaActive ? 0 : -1}">
                <span class="einvoicing-flag einvoicing-flag-sk" aria-hidden="true"></span>Slovakia
            </button>
            <button type="button" class="nav-link ${polandActive ? 'active' : ''}" id="einvoicing-poland-tab"
                    data-bs-toggle="tab" data-bs-target="#einvoicing-poland" data-country="PL" role="tab"
                    aria-controls="einvoicing-poland" aria-selected="${polandActive}" tabindex="${polandActive ? 0 : -1}">
                <span class="einvoicing-flag einvoicing-flag-pl" aria-hidden="true"></span>Poland
            </button>
            <button type="button" class="nav-link ${usActive ? 'active' : ''}" id="einvoicing-us-tab"
                    data-bs-toggle="tab" data-bs-target="#einvoicing-us" data-country="US" role="tab"
                    aria-controls="einvoicing-us" aria-selected="${usActive}" tabindex="${usActive ? 0 : -1}">
                <span class="einvoicing-flag einvoicing-flag-us" aria-hidden="true"></span>United States
            </button>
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
                        <fieldset class="tax-configuration-card einvoicing-card">
                            <legend>Germany domestic B2B and B2G</legend>
                            <div class="form-check mb-3">
                                <form:checkbox path="germanyInvoicePreview" id="germany-invoice-preview" cssClass="form-check-input" />
                                <label for="germany-invoice-preview" class="form-check-label">Generate local VRBL drafts</label>
                                <div class="form-text">Business buyers use Peppol UBL. Public authorities use XRechnung. Drafts use SEPA payment instructions.</div>
                            </div>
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
                        </fieldset>
                    </c:if>

                    <c:if test="${germanStore}">
                        <%@ include file="/WEB-INF/jspf/admin/einvoicing-sandbox.jspf" %>
                    </c:if>

                </div>
            </section>

            <section class="tab-pane ${franceActive ? 'active' : ''}" id="einvoicing-france" role="tabpanel" aria-labelledby="einvoicing-france-tab" tabindex="0">
                <div class="einvoicing-country">
                <c:set var="countryStoreCode" value="FR" />
                <%@ include file="/WEB-INF/jspf/admin/einvoicing-country-store.jspf" %>
                <c:forEach var="taxIdStore" items="${frenchVatStores}">
                    <c:set var="storeTaxIdField" value="einvoicing-fr-store-tax-id-${taxIdStore.id}" />
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-store-tax-id.jspf" %>
                </c:forEach>
                <fieldset class="tax-configuration-card einvoicing-card">
                    <legend>France domestic B2B</legend>
                    <c:if test="${not frenchStore}">
                        <p class="form-text">Select a French merchant store to enable B2B previews.</p>
                    </c:if>
                    <c:if test="${frenchStore}">
                    <fieldset class="mb-3">
                        <legend class="fs-6">Invoice workflow</legend>
                        <div class="form-check">
                            <form:radiobutton path="franceB2bPreview" value="false" id="france-b2b-existing" cssClass="form-check-input" />
                            <label for="france-b2b-existing" class="form-check-label">Use standard invoice only</label>
                        </div>
                        <div class="form-check">
                            <form:radiobutton path="franceB2bPreview" value="true" id="france-b2b-preview" cssClass="form-check-input"
                                              aria-describedby="france-b2b-preview-help" />
                            <label for="france-b2b-preview" class="form-check-label">Generate local VRBL previews</label>
                            <p class="form-text" id="france-b2b-preview-help">Save a local VRBL preview using the configured France Peppol profile for domestic goods orders with a business name and validated VAT number.</p>
                        </div>
                    </fieldset>
                    </c:if>
                </fieldset>
                <c:if test="${frenchStore}">
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-sandbox.jspf" %>
                </c:if>
                </div>
            </section>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-belgium.jspf" %>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-slovakia.jspf" %>
            <%@ include file="/WEB-INF/jspf/admin/einvoicing-poland.jspf" %>
            <section class="tab-pane ${usActive ? 'active' : ''}" id="einvoicing-us" role="tabpanel" aria-labelledby="einvoicing-us-tab" tabindex="0">
                <div class="einvoicing-country">
                    <c:set var="countryStoreCode" value="US" />
                    <%@ include file="/WEB-INF/jspf/admin/einvoicing-country-store.jspf" %>
                    <c:choose>
                        <c:when test="${usStore}">
                            <c:set var="taxIdStore" value="${einvoicingStore}" />
                            <c:set var="storeTaxIdField" value="einvoicing-us-store-tax-id" />
                            <%@ include file="/WEB-INF/jspf/admin/einvoicing-store-tax-id.jspf" %>
                        </c:when>
                        <c:otherwise>
                            <p class="form-text einvoicing-card tax-configuration-card">Select a U.S. merchant store to view its EIN.</p>
                        </c:otherwise>
                    </c:choose>
                </div>
            </section>
        </div>
        <div class="form-actions d-flex justify-content-end">
            <button type="submit" class="btn btn-primary">Save e-invoicing settings</button>
        </div>
    </form:form>
</section>
<c:url var="storeSandboxScript" value="/resources/js/e-invoicing-sandbox.js?v=6" />
<c:url var="einvoicingTabsScript" value="/resources/js/e-invoicing-tabs.js" />
<script defer src="<c:url value='/resources/js/einvoice-transmission.js?v=2' />"></script>
<script defer src="${storeSandboxScript}"></script>
<script defer src="${einvoicingTabsScript}"></script>
