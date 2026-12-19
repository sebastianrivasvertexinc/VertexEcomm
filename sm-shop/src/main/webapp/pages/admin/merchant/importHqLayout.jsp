<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ page session="false" %>

<c:url var="storeHome" value="/admin/store/storeLanding.html" />
<c:url var="importLayout" value="/admin/store/importHqLayout.html" />

<section class="admin-page-card" aria-labelledby="hq-layout-title">
    <header>
        <h3 id="hq-layout-title">Import HQ layout</h3>
        <p class="mb-0">Copy the storefront from <strong><c:out value="${hqSource.storename}" /></strong>
            to <strong><c:out value="${hqDestination.storename}" /> (<c:out value="${hqDestination.code}" />)</strong>.</p>
    </header>

    <ul class="mb-0">
        <li>Copy the theme, logo, home page, banners, store pages, and content blocks.</li>
        <li>Copy the category layout, featured products, and storefront product groups. Products are matched by SKU. Missing products are copied as unavailable drafts.</li>
        <li>Update matching content, categories, and layout groups as soon as you import. The destination keeps its local country, currency, tax, payment, and shipping settings.</li>
    </ul>

    <c:if test="${hqLayoutImportFailed}">
        <p class="alert alert-danger mb-0" role="alert">The HQ layout could not be imported. Try again.</p>
    </c:if>
    <form method="post" action="${importLayout}" class="d-flex flex-wrap gap-2">
        <input type="hidden" name="destinationId" value="<c:out value='${hqDestination.id}' />">
        <input type="hidden" name="<c:out value='${hqLayoutToken.parameterName}' />" value="<c:out value='${hqLayoutToken.token}' />">
        <a class="btn" href="${storeHome}"><s:message code="button.label.cancel" text="Cancel" /></a>
        <button class="btn btn-primary" type="submit">Import HQ layout</button>
    </form>
</section>
