<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>

<%@ page session="false" %>

<link rel="stylesheet" href="<c:url value='/resources/css/bootstrap/css/datepicker.css' />">
<script src="<c:url value='/resources/js/bootstrap/bootstrap-datepicker.js' />"></script>
<c:url var="storeWorkspaceStyle" value="/resources/css/store-workspace.css"><c:param name="v" value="6" /></c:url>
<link rel="stylesheet" href="${storeWorkspaceStyle}">
<c:url var="storeHomeUrl" value="/admin/store/storeLanding.html" />
<c:url var="merchant" value="/admin/store/save.html" />
<c:url var="storeUrl" value="/admin/store/store.html" />
<c:url var="createUrl" value="/admin/store/storeCreate.html" />
<c:url var="zoneUrl" value="/admin/reference/provinces.html" />
<c:url var="codeUrl" value="/admin/store/checkStoreCode.html" />
<c:url var="removeUrl" value="/admin/store/remove.html" />
<c:url var="storeBanner" value="/resources/img/store-directory-banner.jpg" />
<s:message var="codeTaken" code="message.code.exist" text="This code is already in use." />
<s:message var="editLabel" code="button.label.edit" text="Edit" />
<s:message var="deleteLabel" code="label.generic.delete" text="Delete" />
<s:message var="confirmRemove" code="message.store.remove.confirm" text="Delete {0} ({1})?" />
<s:message var="requestFailed" code="message.store.requestFailed" text="The request failed. Please try again." />

<sec:authorize access="hasRole('SUPERADMIN') and hasRole('STORE')" var="canSwitchStore" />
<c:set var="viewingOtherStore" value="${not empty store.id and store.id ne activeStore.id}" />
<c:set var="switchToStoreHome" value="${canSwitchStore and viewingOtherStore}" />
<c:set var="canLinkStoreToHq" value="${canSwitchStore and not empty store.id and store.code ne 'DEFAULT' and empty store.parent}" />
<c:if test="${canSwitchStore and not empty stores}">
    <form id="select-directory-store" method="post" action="<c:url value='/admin/store/switch.html' />" hidden>
        <input type="hidden" name="section" value="store-settings">
        <input type="hidden" name="adminStoreContext" value="<c:out value='${requestScope.adminStoreContext}' />">
    </form>
</c:if>
<c:if test="${canLinkStoreToHq}">
    <form id="link-store-to-hq" method="post" action="<c:url value='/admin/store/linkToHq.html' />" hidden>
        <input type="hidden" name="storeId" value="<c:out value='${store.id}' />">
        <input type="hidden" name="adminStoreContext" value="<c:out value='${requestScope.adminStoreContext}' />">
    </form>
</c:if>
<c:if test="${switchToStoreHome}">
    <form id="edit-store-home" method="post" action="<c:url value='/admin/store/switch.html' />" hidden>
        <input type="hidden" name="section" value="store-home">
        <input type="hidden" name="storeId" value="<c:out value='${store.id}' />">
        <input type="hidden" name="adminStoreContext" value="<c:out value='${requestScope.adminStoreContext}' />">
    </form>
</c:if>

<section class="store-workspace" aria-labelledby="store-workspace-title" data-store-workspace
         data-zones-url="${zoneUrl}" data-code-url="${codeUrl}" data-remove-url="${removeUrl}"
         data-store-url="${storeUrl}" data-code-taken="<c:out value='${codeTaken}' />"
         data-confirm-remove="<c:out value='${confirmRemove}' />" data-request-failed="<c:out value='${requestFailed}' />"
         data-zones-failed="Could not load states or provinces. Enter the region manually."
         data-csrf-name="<c:out value='${_csrf.parameterName}' />" data-csrf-token="<c:out value='${_csrf.token}' />">
    <header class="tax-admin-banner store-workspace-banner">
        <div>
            <h3 id="store-workspace-title"><s:message code="label.store.list" text="Stores" /></h3>
            <c:choose>
                <c:when test="${viewingOtherStore}">
                    <p><s:message code="label.admin.store.selected" text="Selected store" /> <strong><c:out value="${store.storename}" /></strong></p>
                </c:when>
                <c:when test="${not empty activeStore}">
                    <p><s:message code="label.admin.store.active" text="Active store" /> <strong><c:out value="${activeStore.storename}" /></strong></p>
                </c:when>
            </c:choose>
            <sec:authorize access="hasRole('SUPERADMIN')">
                <c:if test="${not empty store.id}">
                    <a class="btn btn-primary" href="${createUrl}"><s:message code="menu.create-store" text="Create store" /></a>
                </c:if>
            </sec:authorize>
        </div>
        <img src="${storeBanner}" alt="" width="720" height="360">
    </header>

    <div class="store-workspace-layout ${empty stores ? 'store-workspace-layout-single' : ''}">
        <c:if test="${not empty stores}">
            <section class="admin-page-card store-directory" aria-labelledby="store-directory-title">
                <h4 id="store-directory-title"><s:message code="label.store.directory" text="Store directory" /></h4>
                <div data-store-directory-search hidden>
                    <s:message var="storeSearchLabel" code="label.store.directory.search" text="Search by name or code" />
                    <label class="visually-hidden" for="store-directory-search"><c:out value="${storeSearchLabel}" /></label>
                    <input class="form-control" type="search" id="store-directory-search"
                           placeholder="<c:out value='${storeSearchLabel}' />" aria-controls="store-directory-list">
                </div>
                <ul class="store-directory-list" id="store-directory-list">
                    <c:forEach var="entry" items="${stores}">
                        <c:url var="entryUrl" value="/admin/store/editStore.html"><c:param name="id" value="${entry.id}" /></c:url>
                        <c:set var="detailsUrl" value="${entry.id eq activeStore.id ? storeUrl : entryUrl}" />
                        <li class="${entry.id eq store.id ? 'is-selected' : ''}">
                            <c:set var="entryLabel" value="${editLabel} ${entry.storename} (${entry.code})" />
                            <c:set var="currentEntry" value="${entry.id eq store.id ? 'page' : 'false'}" />
                            <c:choose>
                                <c:when test="${canSwitchStore and entry.id ne activeStore.id}">
                                    <button class="store-directory-entry" type="submit" form="select-directory-store"
                                            name="storeId" value="<c:out value='${entry.id}' />"
                                            aria-label="<c:out value='${entryLabel}' />" aria-current="${currentEntry}">
                                        <strong><c:out value="${entry.storename}" /></strong>
                                        <small class="store-code"><c:out value="${entry.code}" /></small>
                                    </button>
                                </c:when>
                                <c:otherwise>
                                    <a class="store-directory-entry" href="${detailsUrl}"
                                       aria-label="<c:out value='${entryLabel}' />" aria-current="${currentEntry}">
                                        <strong><c:out value="${entry.storename}" /></strong>
                                        <small class="store-code"><c:out value="${entry.code}" /></small>
                                    </a>
                                </c:otherwise>
                            </c:choose>
                            <sec:authorize access="hasRole('ADMIN') and hasRole('SUPERADMIN')">
                                <c:if test="${entry.code ne 'DEFAULT' and entry.id ne activeStore.id}">
                                    <button type="button" class="store-icon-button store-icon-delete" data-remove-store="${entry.id}"
                                            data-store-name="<c:out value='${entry.storename}' />"
                                            data-store-code="<c:out value='${entry.code}' />"
                                            title="<c:out value='${deleteLabel} ${entry.storename} (${entry.code})' />"
                                            aria-label="<c:out value='${deleteLabel} ${entry.storename} (${entry.code})' />">
                                        <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
                                            <path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5m4-5v5" />
                                        </svg>
                                    </button>
                                </c:if>
                            </sec:authorize>
                        </li>
                    </c:forEach>
                </ul>
                <p class="store-directory-empty" data-store-directory-empty role="status" hidden>
                    <s:message code="label.store.directory.empty" text="No stores match your search." />
                </p>
                <p class="mb-0 text-danger" data-directory-status role="status" hidden></p>
            </section>
        </c:if>

        <form:form method="POST" modelAttribute="store" action="${merchant}" cssClass="admin-page store-settings" id="store-settings-form">
            <header class="store-details-header">
                <div class="store-settings-heading">
                    <div class="store-settings-identity">
                        <h4 class="store-settings-title">
                            <c:choose>
                                <c:when test="${empty store.id}">
                                    <s:message code="menu.create-store" text="Create store" />
                                </c:when>
                                <c:otherwise>
                                    <c:out value="${store.storename}" />
                                </c:otherwise>
                            </c:choose>
                        </h4>
                        <c:if test="${not empty store.id}">
                            <div class="store-settings-meta">
                                <span class="store-code"><c:out value="${store.code}" /></span>
                                <span>
                                    <c:out value="${store.storecity}" />
                                    <c:if test="${not empty store.storecity and not empty store.country.isoCode}">&middot;</c:if>
                                    <c:out value="${store.country.isoCode}" />
                                </span>
                            </div>
                            <c:if test="${not empty store.parent}">
                                <p class="store-settings-meta mb-0">
                                    <s:message code="label.store.hqLink.parent" htmlEscape="true">
                                        <s:argument value="${store.parent.storename}" />
                                        <s:argument value="${store.parent.code}" />
                                    </s:message>
                                </p>
                            </c:if>
                        </c:if>
                    </div>
                    <c:if test="${not empty store.id}">
                        <div class="store-settings-actions">
                            <c:if test="${canLinkStoreToHq}">
                                <button type="submit" class="btn" form="link-store-to-hq">
                                    <s:message code="button.label.store.linkToHq" />
                                </button>
                            </c:if>
                            <c:choose>
                                <c:when test="${store.id eq activeStore.id}">
                                    <a class="btn" href="${storeHomeUrl}"><s:message code="label.storefront.homepage.edit" text="Edit store home page" /></a>
                                </c:when>
                                <c:when test="${switchToStoreHome}">
                                    <button type="submit" class="btn" form="edit-store-home"><s:message code="label.storefront.homepage.edit" text="Edit store home page" /></button>
                                </c:when>
                            </c:choose>
                            <c:if test="${not empty store.code}">
                                <c:url var="storefrontUrl" value="/shop/">
                                    <c:param name="store" value="${store.code}" />
                                </c:url>
                                <a class="btn d-inline-flex align-items-center gap-2"
                                   href="<c:out value='${storefrontUrl}' />" target="_blank" rel="noopener">
                                    <s:message code="label.storefront.view" text="View storefront" />
                                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                                         stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"
                                         aria-hidden="true" focusable="false">
                                        <path d="M13 5h6v6m0-6-8 8M10 5H5v14h14v-5" />
                                    </svg>
                                    <span class="visually-hidden"><s:message code="label.storefront.opensNewTab" text="(opens in a new tab)" /></span>
                                </a>
                            </c:if>
                        </div>
                    </c:if>
                </div>
                <nav class="store-settings-nav" aria-label="Store settings">
                    <a href="#store-information-heading"><s:message code="label.store.information" text="Store information" /></a>
                    <a href="#store-address-heading"><s:message code="label.generic.address" text="Address" /></a>
                    <a href="#store-region-heading"><s:message code="label.store.regional.settings" text="Regional settings" /></a>
                    <a href="#store-site-heading"><s:message code="label.store.website.settings" text="Website settings" /></a>
                </nav>
            </header>
            <form:errors path="*" cssClass="alert alert-danger" element="div" />
            <c:if test="${hqLinkSucceeded}">
                <p class="alert alert-success" role="status"><s:message code="message.store.hqLink.success" /></p>
            </c:if>
            <c:if test="${not empty hqLinkError}">
                <p class="alert alert-danger" role="alert"><s:message code="${hqLinkError}" /></p>
            </c:if>
            <c:if test="${success != null}">
                <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
            </c:if>

            <c:if test="${not storeEditable}">
                <div class="alert alert-info">
                    <s:message code="label.store.readOnly" text="You can edit settings for your active store." />
                    <a class="alert-link" href="${storeUrl}"><c:out value="${activeStore.storename}" /></a>
                </div>
            </c:if>
            <fieldset class="store-settings-sections" ${storeEditable ? '' : 'disabled'}>
                <section class="admin-page-card" aria-labelledby="store-information-heading">
                    <h4 id="store-information-heading"><s:message code="label.store.information" text="Store information" /></h4>
                    <div class="admin-page-fields">
                        <div>
                            <label class="form-label" for="storename"><s:message code="label.storename" text="Name" /></label>
                            <form:input id="storename" path="storename" cssClass="form-control" />
                            <form:errors path="storename" cssClass="error" />
                        </div>
                        <div>
                            <c:choose>
                                <c:when test="${store.code == 'DEFAULT'}">
                                    <div class="form-label fw-semibold"><s:message code="label.storecode" text="Store code" /></div>
                                    <div class="form-control-plaintext"><c:out value="${store.code}" /></div>
                                    <form:hidden path="code" />
                                </c:when>
                                <c:otherwise>
                                    <label class="form-label" for="code"><s:message code="label.storecode" text="Store code" /></label>
                                    <form:input id="code" path="code" cssClass="form-control" pattern="[a-zA-Z0-9_]+" required="required" aria-describedby="checkCodeStatus" />
                                </c:otherwise>
                            </c:choose>
                            <div id="checkCodeStatus" class="form-text" role="status" hidden></div>
                            <form:errors path="code" cssClass="error" />
                        </div>
                        <div>
                            <label class="form-label" for="storephone"><s:message code="label.storephone" text="Phone" /></label>
                            <form:input id="storephone" path="storephone" cssClass="form-control" inputmode="tel" />
                            <form:errors path="storephone" cssClass="error" />
                        </div>
                        <div>
                            <label class="form-label" for="storeEmailAddress"><s:message code="label.storeemailaddress" text="Email" /></label>
                            <form:input id="storeEmailAddress" path="storeEmailAddress" cssClass="form-control" type="email" />
                            <form:errors path="storeEmailAddress" cssClass="error" />
                        </div>
                        <div class="store-tax-field admin-page-wide">
                            <c:set var="usStore" value="${store.country.isoCode eq 'US'}" />
                            <c:set var="croatianStore" value="${store.country.isoCode eq 'HR'}" />
                            <c:set var="vatHelp" value="Prefilled from the e-invoicing profile when available. Enter the VAT number for this store if it differs." />
                            <c:set var="einHelp" value="Enter the 9-digit Employer Identification Number issued by the IRS." />
                            <c:set var="croatianVatHelp" value="For a VAT-registered store, enter HR followed by its 11-digit OIB." />
                            <label id="store-vat-label" class="form-label" for="store-vat-number">${usStore ? 'IRS FEIN / EIN' : (croatianStore ? 'Croatian VAT ID (HR + OIB)' : 'VAT number')}</label>
                            <input id="store-vat-number" name="vatNumber" class="form-control" maxlength="32" spellcheck="false"
                                   value="<c:out value='${storeVatNumber}' />" data-defaulted="${storeVatDefaulted}"
                                   aria-describedby="store-vat-help">
                            <div id="store-vat-help" class="form-text" data-vat-help="${vatHelp}" data-ein-help="${einHelp}"
                                 data-croatian-vat-help="${croatianVatHelp}">${usStore ? einHelp : (croatianStore ? croatianVatHelp : vatHelp)}</div>
                            <form:errors path="vatNumber" cssClass="error" />
                            <template id="store-vat-defaults">
                                <c:forEach items="${configuredVatNumbers}" var="vatDefault">
                                    <span data-country="<c:out value='${vatDefault.key}' />" data-vat="<c:out value='${vatDefault.value}' />"></span>
                                </c:forEach>
                            </template>
                        </div>
                    </div>
                </section>

                <section class="admin-page-card" aria-labelledby="store-address-heading">
                    <h4 id="store-address-heading"><s:message code="label.generic.address" text="Address" /></h4>
                    <div class="admin-page-fields">
                        <div class="admin-page-wide">
                            <label class="form-label" for="storeaddress"><s:message code="label.storeaddress" text="Address" /></label>
                            <form:input id="storeaddress" path="storeaddress" cssClass="form-control" />
                            <form:errors path="storeaddress" cssClass="error" />
                        </div>
                        <div>
                            <label class="form-label" for="storecity"><s:message code="label.storecity" text="City" /></label>
                            <form:input id="storecity" path="storecity" cssClass="form-control" />
                            <form:errors path="storecity" cssClass="error" />
                        </div>
                        <div>
                            <label class="form-label" for="store-country"><s:message code="label.storecountry" text="Store country" /></label>
                            <form:select id="store-country" path="country.isoCode" cssClass="form-select" required="required">
                                <form:option value="" label="Select a country" />
                                <form:options items="${countries}" itemValue="isoCode" itemLabel="name" />
                            </form:select>
                            <form:errors path="country.isoCode" cssClass="error" />
                        </div>
                        <div>
                            <div id="store-zone-label" class="form-label fw-semibold"><s:message code="label.storezone" text="Store state / province" /></div>
                            <c:set var="useZoneList" value="${not empty zones and empty store.storestateprovince}" />
                            <form:select id="store-zone" path="zone.code" cssClass="form-select"
                                         aria-labelledby="store-zone-label" hidden="${useZoneList ? null : 'hidden'}"
                                         disabled="${not useZoneList}">
                                <form:option value="" label="Select a state or province" />
                                <form:options items="${zones}" itemValue="code" itemLabel="name" />
                            </form:select>
                            <form:input path="storestateprovince" id="storestateprovince" cssClass="form-control"
                                        aria-labelledby="store-zone-label" hidden="${useZoneList ? 'hidden' : null}"
                                        disabled="${useZoneList}" />
                            <div class="form-text text-danger" data-zones-status role="status" hidden></div>
                            <form:errors path="zone.code" cssClass="error" />
                        </div>
                        <div>
                            <label class="form-label" for="storepostalcode"><s:message code="label.storepostalcode" text="Postal code" /></label>
                            <form:input id="storepostalcode" path="storepostalcode" cssClass="form-control" />
                            <form:errors path="storepostalcode" cssClass="error" />
                        </div>
                        <div class="admin-page-wide form-check">
                            <form:checkbox id="store-headquarters" path="headquarters" cssClass="form-check-input"
                                           aria-describedby="store-headquarters-help" />
                            <label for="store-headquarters" class="form-check-label">Use this address as headquarters (HQ)</label>
                            <div id="store-headquarters-help" class="form-text">Designate one headquarters per country.</div>
                            <form:errors path="headquarters" cssClass="error" htmlEscape="true" />
                        </div>
                        <div class="admin-page-wide form-check">
                            <form:checkbox id="store-business-address" path="businessAddress" cssClass="form-check-input"
                                           aria-describedby="store-business-address-help" />
                            <label for="store-business-address" class="form-check-label">Treat this address as a business customer</label>
                            <div id="store-business-address-help" class="form-text">When this store supplies Destination or Administrative destination, checkout marks the customer as a business in O Series. This does not grant a tax exemption.</div>
                        </div>
                    </div>
                </section>

                <section class="admin-page-card" aria-labelledby="store-region-heading">
                    <h4 id="store-region-heading"><s:message code="label.store.regional.settings" text="Regional settings" /></h4>
                    <div class="admin-page-fields">
                        <fieldset class="admin-page-wide">
                            <legend class="form-label fs-6 fw-semibold"><s:message code="label.supportedlanguages" text="Supported languages" /></legend>
                            <div class="admin-check-options">
                                <form:checkboxes path="languages" items="${languages}" itemValue="id" itemLabel="code" />
                            </div>
                            <form:errors path="languages" cssClass="error" />
                        </fieldset>
                        <div>
                            <label class="form-label" for="store-default-language"><s:message code="label.defaultlanguage" text="Default language" /></label>
                            <form:select id="store-default-language" path="defaultLanguage.id" cssClass="form-select" items="${languages}" itemValue="id" itemLabel="code" />
                        </div>
                        <div>
                            <label class="form-label" for="store-currency"><s:message code="label.currency" text="Currency" /></label>
                            <form:select id="store-currency" path="currency.id" cssClass="form-select" required="required">
                                <form:option value="" label="Select a currency" />
                                <form:options items="${currencies}" itemValue="id" itemLabel="code" />
                            </form:select>
                            <form:errors path="currency.id" cssClass="error" />
                        </div>
                        <div class="form-check admin-page-wide">
                            <form:checkbox id="currencyFormatNational" path="currencyFormatNational" cssClass="form-check-input" aria-describedby="currencyFormatNational-help" />
                            <label class="form-check-label" for="currencyFormatNational"><s:message code="label.store.currency.format" text="National currency format" /></label>
                            <div class="form-text" id="currencyFormatNational-help"><s:message code="label.store.currency.format.help" text="Use the national currency display format." /></div>
                        </div>
                        <div>
                            <label class="form-label" for="weightunitcode"><s:message code="label.store.weightunit" text="Weight units" /></label>
                            <form:select id="weightunitcode" path="weightunitcode" cssClass="form-select">
                                <c:forEach var="unit" items="${weightUnits}">
                                    <s:message var="unitLabel" code="label.generic.weightunit.${unit}" />
                                    <form:option value="${unit}" label="${unitLabel}" />
                                </c:forEach>
                            </form:select>
                            <form:errors path="weightunitcode" cssClass="error" />
                        </div>
                        <div>
                            <label class="form-label" for="seizeunitcode"><s:message code="label.store.sizeunits" text="Size units" /></label>
                            <form:select id="seizeunitcode" path="seizeunitcode" cssClass="form-select">
                                <c:forEach var="unit" items="${sizeUnits}">
                                    <s:message var="unitLabel" code="label.generic.sizeunit.${unit}" />
                                    <form:option value="${unit}" label="${unitLabel}" />
                                </c:forEach>
                            </form:select>
                            <form:errors path="seizeunitcode" cssClass="error" />
                        </div>
                    </div>
                </section>

                <section class="admin-page-card" aria-labelledby="store-site-heading">
                    <h4 id="store-site-heading"><s:message code="label.store.website.settings" text="Website settings" /></h4>
                    <div class="admin-page-fields">
                        <div class="admin-page-wide">
                            <label class="form-label" for="domainName"><s:message code="label.store.baseurl" text="Store base URL" /></label>
                            <form:input id="domainName" path="domainName" cssClass="form-control" inputmode="url" />
                            <form:errors path="domainName" cssClass="error" />
                        </div>
                        <div class="admin-page-wide">
                            <label class="form-label" for="dateBusinessSince"><s:message code="label.store.inbusinesssince" text="Website operating since" /></label>
                            <input id="dateBusinessSince" name="dateBusinessSince" value="<c:out value='${store.dateBusinessSince}' />"
                                   class="form-control" type="text" data-date-format="<%=com.salesmanager.core.business.constants.Constants.DEFAULT_DATE_FORMAT%>"
                                   data-datepicker="datepicker">
                            <form:errors path="dateBusinessSince" cssClass="error" />
                        </div>
                        <div class="form-check admin-page-wide">
                            <form:checkbox id="useCache" path="useCache" cssClass="form-check-input" />
                            <label class="form-check-label" for="useCache"><s:message code="label.store.useCache" text="Use cache" /></label>
                        </div>
                    </div>
                </section>
            </fieldset>

            <form:hidden path="id" />

            <c:if test="${storeEditable}">
                <div class="admin-page-actions">
                    <c:if test="${empty store.id}">
                        <a class="btn btn-outline-secondary" href="${storeUrl}"><s:message code="button.label.cancel" text="Cancel" /></a>
                    </c:if>
                    <button type="submit" class="btn btn-success" id="store-save"><s:message code="button.label.submit" text="Save" /></button>
                </div>
            </c:if>
        </form:form>
    </div>
</section>
<script defer src="<c:url value='/resources/js/store-workspace.js?v=6' />"></script>
