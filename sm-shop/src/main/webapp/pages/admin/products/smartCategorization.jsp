<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>
<c:url var="categorizationUrl" value="/admin/products/smart-categorization" />
<c:url var="categorizationScript" value="/resources/js/product-smart-categorization.js">
    <c:param name="v" value="13" />
</c:url>
<section class="smart-categorization" id="smart-categorization" data-url="${categorizationUrl}"
         aria-labelledby="smart-categorization-title">
    <div class="smart-categorization-header">
        <div>
            <h4 id="smart-categorization-title">Smart Categorization</h4>
            <sec:authorize access="hasRole('TAX')">
                <div class="smart-categorization-links">
                    <a href="<c:url value="/admin/tax/taxconfiguration/edit.html" />#smart-categorization-settings">Connection settings</a>
                    <a href="<c:url value="/admin/tax/taxconfiguration/edit.html" />#oseries-configuration-settings">O Series connection settings</a>
                </div>
            </sec:authorize>
        </div>
        <label class="smart-categorization-check">
            <input type="checkbox" data-smart="enabled" role="switch" aria-controls="smart-categorization-workflow">
            Use Smart Categorization
        </label>
    </div>
    <div id="smart-categorization-workflow" data-smart="workflow" hidden>
        <input type="hidden" name="smartCategorizationJobId" data-smart="jobId" value="<c:out value='${param.smartCategorizationJobId}' />">
        <div class="smart-categorization-grid">
            <section class="smart-categorization-card" aria-labelledby="smart-recommendation-heading">
                <h5 id="smart-recommendation-heading">Vertex Recommendation</h5>
                <p role="status">
                    <span class="spinner-border spinner-border-sm align-middle me-2" data-smart="identifierSpinner" aria-hidden="true" hidden></span>
                    <span data-smart="identifierStatus"></span>
                </p>
                <div class="smart-categorization-controls">
                    <div data-smart="identifierField" hidden>
                        <label class="form-label" for="smart-product-identifier" data-smart="identifierLabel">Smart Categorization Identifier</label>
                        <input class="form-control" type="text" id="smart-product-identifier" maxlength="20"
                               data-smart="identifier" autocomplete="off">
                    </div>
                    <button type="button" class="btn btn-outline-secondary" data-smart="recommend" disabled>
                        <span class="spinner-border spinner-border-sm align-middle me-2" data-smart="recommendSpinner" aria-hidden="true" hidden></span>Get Recommendation
                    </button>
                </div>
                <p class="smart-categorization-suggestion" data-smart="recommendation" role="status" hidden></p>
                <details class="smart-categorization-details" data-smart="recommendationDetails" hidden>
                    <summary>Recommendation Details</summary>
                    <p data-smart="recommendationDetailText"></p>
                </details>
                <div class="alert alert-info" data-smart="jobStatus" hidden>
                    <span class="spinner-border spinner-border-sm" data-smart="jobSpinner" aria-hidden="true" hidden></span>
                    <span data-smart="jobMessage" role="status"></span>
                    <button type="button" class="btn btn-outline-secondary btn-sm ms-2" data-smart="checkStatus" hidden>Check Status</button>
                </div>
            </section>
            <section class="smart-categorization-card" aria-labelledby="smart-category-heading">
                <h5 id="smart-category-heading">Vertex Tax Rules</h5>
                <label class="form-label" for="smart-category-search">Category Name or Code</label>
                <div class="smart-categorization-controls">
                    <input class="form-control" type="search" id="smart-category-search" maxlength="256" data-smart="query">
                    <button type="button" class="btn btn-outline-secondary" data-smart="search">
                        <span class="spinner-border spinner-border-sm align-middle me-2" data-smart="searchSpinner" aria-hidden="true" hidden></span>Find Category
                    </button>
                </div>
                <div data-smart="results" hidden>
                    <label class="form-label" for="smart-category-select">Taxability Category</label>
                    <select class="form-select" id="smart-category-select" data-smart="category"></select>
                    <details class="smart-categorization-details" data-smart="categoryDescription" hidden>
                        <summary>Category Description</summary>
                        <p data-smart="categoryDescriptionText"></p>
                    </details>
                </div>
            </section>
        </div>
        <div class="smart-categorization-review" data-smart="review" hidden>
            <div class="smart-categorization-grid">
                <section class="smart-categorization-card" aria-labelledby="smart-driver-heading">
                    <h5 id="smart-driver-heading">Taxability drivers</h5>
                    <label class="form-label" for="smart-driver-mode">Map the selected category using</label>
                    <select class="form-select" id="smart-driver-mode" data-smart="driverMode" aria-describedby="smart-driver-help">
                        <option value="sku">SKU only</option>
                        <option value="sku-and-name" data-smart="nameDriverOption">SKU and product name</option>
                    </select>
                    <dl class="smart-categorization-drivers">
                        <div>
                            <dt>Product driver</dt>
                            <dd data-smart="sku"></dd>
                        </div>
                        <div data-smart="nameDriver" hidden>
                            <dt>Product Class driver</dt>
                            <dd data-smart="title"></dd>
                        </div>
                    </dl>
                    <p id="smart-driver-help" class="form-text" data-smart="classDescription"></p>
                </section>
                <section class="smart-categorization-card" aria-labelledby="smart-conditions-heading">
                    <h5 id="smart-conditions-heading">Qualifying conditions</h5>
                    <p role="status">
                        <span class="spinner-border spinner-border-sm align-middle me-2" data-smart="conditionSpinner" aria-hidden="true" hidden></span>
                        <span data-smart="conditionSummary"></span>
                    </p>
                    <div class="smart-categorization-conditions" data-smart="conditions"></div>
                    <details class="smart-categorization-details">
                        <summary>Add qualifying notes</summary>
                        <label class="visually-hidden" for="smart-condition-notes">Additional qualifying conditions</label>
                        <textarea class="form-control" id="smart-condition-notes" data-smart="notes" rows="3" maxlength="400"></textarea>
                    </details>
                </section>
            </div>
            <div class="smart-categorization-actions">
                <p data-smart="saveFirst" hidden>Save the product before publishing to O Series.</p>
                <button type="button" class="btn btn-primary" data-smart="publish">
                    <span class="spinner-border spinner-border-sm align-middle me-2" data-smart="publishSpinner" aria-hidden="true" hidden></span>Confirm and publish to O Series
                </button>
            </div>
        </div>
        <div class="smart-categorization-confirmation" data-smart="confirmation" role="status" hidden>
            <strong data-smart="confirmationCategory"></strong>
            <div data-smart="confirmationDetails"></div>
        </div>
        <div class="alert" data-smart="status" role="status" aria-live="polite" hidden>
            <span data-smart="statusText"></span>
        </div>
    </div>
</section>
<script defer src="${categorizationScript}"></script>
