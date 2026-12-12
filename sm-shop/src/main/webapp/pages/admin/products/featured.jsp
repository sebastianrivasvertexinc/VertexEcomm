<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ page session="false" %>
<c:url var="editorUrl" value="/admin/catalogue/featured" />
<c:url var="editorCss" value="/resources/css/storefront-editor.css"><c:param name="v" value="1" /></c:url>
<c:url var="editorJs" value="/resources/js/storefront-editor.js"><c:param name="v" value="1" /></c:url>
<c:url var="editProductUrl" value="/admin/products/editProduct.html" />
<link rel="stylesheet" href="${editorCss}">

<c:set var="storefrontEditorActive" value="${true}" scope="request" />
<jsp:include page="/common/adminTabs.jsp" />
<section id="storefront-editor" class="storefront-editor" data-url="${editorUrl}" data-edit-url="${editProductUrl}"
         aria-labelledby="storefront-editor-title">
    <header class="storefront-editor-header">
        <div>
            <h3 id="storefront-editor-title"><s:message code="menu.catalogue-storefront-editor" text="Storefront Editor" /></h3>
            <p>Place products on your homepage or in a shop category.</p>
        </div>
        <div class="storefront-editor-actions">
            <button type="button" class="btn btn-outline-secondary" data-editor="revert" disabled>Revert changes</button>
            <button type="button" class="btn btn-primary" data-editor="publish" disabled>Publish changes</button>
        </div>
    </header>

    <p class="storefront-editor-status" data-editor="status" role="status">Loading the storefront…</p>
    <fieldset data-editor="workspace" disabled>
        <div class="storefront-editor-layout">
            <section class="storefront-editor-panel">
                <div class="storefront-editor-heading">
                    <h4>Catalog products</h4>
                    <button class="btn btn-outline-secondary btn-sm" data-editor="newProduct" type="button"
                            aria-expanded="false" aria-controls="storefront-product-form">New product</button>
                </div>
                <form id="storefront-product-form" class="storefront-editor-form" data-editor="productForm" hidden>
                    <label>Product name <input name="name" class="form-control" maxlength="120" required></label>
                    <label>SKU <input name="sku" class="form-control" maxlength="40" pattern="[A-Za-z0-9_]+" required></label>
                    <div class="storefront-editor-form-row">
                        <label>Price <input name="price" class="form-control" type="number" min="0" max="9999999999.99" step=".01" required></label>
                        <label>Stock <input name="quantity" class="form-control" type="number" min="0" max="2147483647" value="0" required></label>
                    </div>
                    <label>Shop category <select class="form-select" name="category" data-editor="productCategory"></select></label>
                    <label class="storefront-editor-checkbox"><input name="available" type="checkbox" checked> Available to shoppers when published</label>
                    <button class="btn btn-outline-secondary btn-sm" type="submit">Keep product draft</button>
                </form>
                <form class="storefront-editor-search" data-editor="searchForm">
                    <label for="storefront-product-search">Find a product</label>
                    <div>
                        <input class="form-control" id="storefront-product-search" data-editor="query" type="search"
                               placeholder="Name or SKU" maxlength="120">
                        <button class="btn btn-outline-secondary" type="submit">Search</button>
                    </div>
                </form>
                <div data-editor="catalog" class="storefront-editor-products"></div>
                <button class="btn btn-outline-secondary btn-sm" type="button" data-editor="moreProducts" hidden>Load more products</button>
            </section>

            <section class="storefront-editor-panel storefront-editor-preview">
                <div class="storefront-editor-heading">
                    <h4>Shop preview</h4>
                    <div class="btn-group" role="group" aria-label="Preview size">
                        <button type="button" class="btn btn-outline-secondary btn-sm" data-width="desktop" aria-pressed="true">Desktop</button>
                        <button type="button" class="btn btn-outline-secondary btn-sm" data-width="mobile" aria-pressed="false">Mobile</button>
                    </div>
                </div>
                <div class="storefront-editor-destination">
                    <label for="storefront-destination">Placement</label>
                    <div class="storefront-editor-actions">
                        <select id="storefront-destination" data-editor="destination" class="form-select"></select>
                        <button type="button" class="btn btn-outline-secondary btn-sm" data-editor="newCategory"
                                aria-expanded="false" aria-controls="storefront-category-form">New category</button>
                    </div>
                </div>
                <form id="storefront-category-form" class="storefront-editor-form" data-editor="categoryForm" hidden>
                    <label>Category name <input name="name" class="form-control" maxlength="120" required></label>
                    <label>Parent category <select name="parent" class="form-select" data-editor="parent"></select></label>
                    <button class="btn btn-outline-secondary btn-sm" type="submit">Keep category draft</button>
                </form>
                <div class="storefront-editor-shelf" data-editor="shelf">
                    <div class="storefront-editor-heading">
                        <h5 data-editor="shelfTitle">Featured items</h5>
                        <button type="button" class="btn btn-outline-secondary btn-sm" data-editor="removeCategory" hidden>Remove empty category</button>
                    </div>
                    <div data-editor="cards" class="storefront-editor-cards"></div>
                    <p class="storefront-editor-drop" data-editor="dropHint">Drop a product here to feature it.</p>
                    <button class="btn btn-outline-secondary btn-sm" type="button" data-editor="moreMembers" hidden>Load more in this category</button>
                </div>
            </section>
        </div>
    </fieldset>
</section>
<script defer src="${editorJs}"></script>
