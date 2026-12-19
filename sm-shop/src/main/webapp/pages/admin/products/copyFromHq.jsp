<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ page session="false" %>

<c:url var="copyUrl" value="/admin/products/copyFromHq.html" />
<c:url var="productsUrl" value="/admin/products/products.html" />
<section class="admin-page-card mt-3" aria-labelledby="hq-copy-heading">
    <header class="d-flex flex-wrap align-items-start justify-content-between gap-3">
        <div>
            <h3 id="hq-copy-heading">Copy products from HQ</h3>
            <p class="mb-1">Copy from <strong><c:out value="${hqStoreName}" /></strong> to <strong><c:out value="${requestScope.ADMIN_STORE.storename}" /></strong>.</p>
            <p class="form-text mb-0">Products are copied as unavailable drafts. Physical products share the HQ stock for their SKU. Review prices and shipping before making them available. Existing store SKUs are skipped.</p>
        </div>
        <a class="btn" href="${productsUrl}">Back to products</a>
    </header>
    <c:if test="${hqCopyEmpty}">
        <p class="alert alert-info mb-0" role="status">Select at least one product to copy.</p>
    </c:if>
    <c:if test="${hqCopyError}">
        <p class="alert alert-danger mb-0" role="alert">The products could not be copied. No drafts were added. Try again.</p>
    </c:if>
    <form class="row g-2 align-items-end" method="get" action="${copyUrl}" role="search" aria-label="Search HQ products">
        <div class="col-sm">
            <label class="form-label" for="hq-product-name">Product name</label>
            <input class="form-control" type="search" name="name" id="hq-product-name" maxlength="120" value="<c:out value='${hqName}' />">
        </div>
        <div class="col-sm">
            <label class="form-label" for="hq-product-sku">SKU</label>
            <input class="form-control" type="search" name="sku" id="hq-product-sku" maxlength="120" value="<c:out value='${hqSku}' />">
        </div>
        <div class="col-sm-auto"><button type="submit" class="btn">Search</button></div>
    </form>
    <c:choose>
        <c:when test="${empty hqProducts}"><p class="mb-0" role="status">No HQ products found.</p></c:when>
        <c:otherwise>
            <form method="post" action="${copyUrl}" class="d-grid gap-3">
                <input type="hidden" name="${hqCopyToken.parameterName}" value="<c:out value='${hqCopyToken.token}' />">
                <input type="hidden" name="destinationId" value="${requestScope.ADMIN_STORE.id}">
                <fieldset class="selection-prompt">
                    <legend class="fs-6 mb-2">Select products to copy</legend>
                    <div class="table-responsive">
                        <table class="table align-middle mb-0">
                            <thead><tr><th scope="col">Product</th><th scope="col">SKU</th></tr></thead>
                            <tbody>
                                <c:forEach var="item" items="${hqProducts}">
                                    <tr>
                                        <td>
                                            <label class="d-flex align-items-center gap-2">
                                                <input class="form-check-input m-0 flex-shrink-0" type="checkbox" name="productIds" value="${item.id}">
                                                <span><c:out value="${item.name}" /></span>
                                            </label>
                                        </td>
                                        <td><c:out value="${item.sku}" /></td>
                                    </tr>
                                </c:forEach>
                            </tbody>
                        </table>
                    </div>
                </fieldset>
                <div><button type="submit" class="btn btn-primary">Copy selected products</button></div>
            </form>
        </c:otherwise>
    </c:choose>
    <c:if test="${hqPage gt 1 or hqHasNext}">
        <nav class="d-flex flex-wrap align-items-center gap-2" aria-label="HQ product pages">
            <c:if test="${hqPage gt 1}">
                <c:url var="previous" value="/admin/products/copyFromHq.html">
                    <c:param name="page" value="${hqPage - 1}" /><c:param name="name" value="${hqName}" /><c:param name="sku" value="${hqSku}" />
                </c:url>
                <a class="btn" href="<c:out value='${previous}' />">Previous</a>
            </c:if>
            <span>Page <c:out value="${hqPage}" /></span>
            <c:if test="${hqHasNext}">
                <c:url var="next" value="/admin/products/copyFromHq.html">
                    <c:param name="page" value="${hqPage + 1}" /><c:param name="name" value="${hqName}" /><c:param name="sku" value="${hqSku}" />
                </c:url>
                <a class="btn" href="<c:out value='${next}' />">Next</a>
            </c:if>
        </nav>
    </c:if>
</section>
