<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ page session="false" %>

<nav class="catalogue-product-nav" aria-label="Product management">
    <a class="btn btn-outline-secondary btn-sm" href="<c:url value='/admin/products/products.html' />">
        <s:message code="menu.catalogue-products" text="Products" />
    </a>
    <a class="btn btn-outline-secondary btn-sm" href="<c:url value='/admin/products/editProduct.html?id=${productId}' />">
        <s:message code="label.product.details" text="Product details" />
    </a>
    <div class="dropdown">
        <button type="button" class="btn btn-outline-secondary btn-sm dropdown-toggle" data-bs-toggle="dropdown" aria-expanded="false">
            Manage product
        </button>
        <ul class="dropdown-menu">
            <li><h6 class="dropdown-header">Product setup</h6></li>
            <li><a class="dropdown-item" href="<c:url value='/admin/products/prices.html?id=${productId}' />"><s:message code="label.product.prices" text="Prices" /></a></li>
            <li><a class="dropdown-item" href="<c:url value='/admin/products/attributes/list.html?id=${productId}' />"><s:message code="label.product.attributes" text="Attributes" /></a></li>
            <li><a class="dropdown-item" href="<c:url value='/admin/products/digitalProduct.html?id=${productId}' />"><s:message code="label.product.digitalproduct" text="Digital product" /></a></li>
            <li><hr class="dropdown-divider"></li>
            <li><h6 class="dropdown-header">Storefront content</h6></li>
            <li><a class="dropdown-item" href="<c:url value='/admin/products/images/list.html?id=${productId}' />"><s:message code="menu.catalogue-products-images" text="Product images" /></a></li>
            <li><a class="dropdown-item" href="<c:url value='/admin/products/images/url/list.html?id=${productId}' />"><s:message code="menu.catalogue-products-images-url" text="External image URLs" /></a></li>
            <li><a class="dropdown-item" href="<c:url value='/admin/products/product/keywords.html?id=${productId}' />"><s:message code="label.product.searchkeywords" text="Search keywords" /></a></li>
            <li><hr class="dropdown-divider"></li>
            <li><h6 class="dropdown-header">Merchandising</h6></li>
            <li><a class="dropdown-item" href="<c:url value='/admin/products/displayProductToCategories.html?id=${productId}' />"><s:message code="menu.product.category" text="Associate to categories" /></a></li>
            <li><a class="dropdown-item" href="<c:url value='/admin/catalogue/related/list.html?id=${productId}' />"><s:message code="label.product.related.title" text="Related items" /></a></li>
            <li><a class="dropdown-item" href="<c:url value='/admin/products/reviews.html?id=${productId}' />"><s:message code="label.product.customer.reviews" text="Reviews" /></a></li>
        </ul>
    </div>
</nav>
