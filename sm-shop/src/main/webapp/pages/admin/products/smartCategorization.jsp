<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>
<c:url var="categorizationUrl" value="/admin/products/smart-categorization" />
<section class="smart-categorization" id="smart-categorization" data-url="${categorizationUrl}"
         aria-labelledby="smart-categorization-title">
    <div class="smart-categorization-header">
        <div>
            <h4 id="smart-categorization-title">Smart Categorization</h4>
            <p>Review a Vertex taxability category and publish the confirmed drivers to O Series.</p>
            <sec:authorize access="hasRole('TAX')">
                <a href="<c:url value="/admin/tax/taxconfiguration/edit.html" />#smart-categorization-settings">Connection settings</a>
            </sec:authorize>
        </div>
        <label class="smart-categorization-check">
            <input type="checkbox" data-smart="enabled" role="switch" aria-controls="smart-categorization-workflow">
            Use Smart Categorization
        </label>
    </div>
    <div id="smart-categorization-workflow" data-smart="workflow" hidden>
        <button type="button" class="btn btn-primary" data-smart="recommend">Get recommendation</button>
        <p data-smart="recommendation" hidden></p>
        <div class="smart-categorization-search">
            <label class="form-label" for="smart-category-search">O Series category name or code</label>
            <div>
                <input class="form-control" type="search" id="smart-category-search" maxlength="256" data-smart="query">
                <button type="button" class="btn btn-outline-secondary" data-smart="search">Find category</button>
            </div>
        </div>
        <div data-smart="results" hidden>
            <label class="form-label" for="smart-category-select">Taxability category</label>
            <select class="form-select" id="smart-category-select" data-smart="category"></select>
            <p data-smart="categoryDescription" hidden></p>
        </div>
        <div class="smart-categorization-review" data-smart="review" hidden>
            <div>
                <h5>Qualifying conditions</h5>
                <p data-smart="conditionSummary"></p>
                <div data-smart="conditions"></div>
                <label class="form-label" for="smart-condition-notes">Additional qualifying conditions <span>(optional)</span></label>
                <textarea class="form-control" id="smart-condition-notes" data-smart="notes" rows="2" maxlength="400"></textarea>
            </div>
            <div>
                <h5>Confirm taxability drivers</h5>
                <p><strong>Product</strong> <span data-smart="sku"></span></p>
                <label class="smart-categorization-check">
                    <input type="checkbox" data-smart="includeProductClass">
                    Also require the product class <span data-smart="title"></span>
                </label>
                <p data-smart="classDescription">Selecting both drivers makes the mapping require both the SKU and the product class.</p>
                <p data-smart="saveFirst" hidden>Save the product before publishing its drivers to O Series.</p>
                <button type="button" class="btn btn-primary" data-smart="publish">Confirm and publish to O Series</button>
            </div>
        </div>
        <div class="alert" data-smart="status" role="status" aria-live="polite" hidden>
            <span class="spinner-border spinner-border-sm" data-smart="spinner" aria-hidden="true" hidden></span>
            <span data-smart="statusText"></span>
        </div>
    </div>
</section>
<script defer src="<c:url value="/resources/js/product-smart-categorization.js" />"></script>
