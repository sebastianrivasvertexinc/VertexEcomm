<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />
    <s:message code="label.product.attributes" text="Product attributes" var="listTitle" />
    <admin:catalogueList title="${listTitle} · ${product.sku}"
                         endpoint="/admin/products/attributes/page.html?productId=${product.id}"
                         edit="/admin/products/attributes/editAttribute.html" editQuery="productId=${product.id}"
                         remove="/admin/attributes/attribute/remove.html" entity="attributeId" groupBy="attribute"
                         columns="value:label.product.productoptiosvalue.title,display:label.generic.displayonly,price:label.generic.price,order:label.entity.order">
        <jsp:attribute name="create">
            <a class="btn btn-primary" href="<c:url value='/admin/products/attribute/createAttribute.html?productId=${product.id}' />">
                <s:message code="label.product.attribute.create" text="Create product attribute" />
            </a>
        </jsp:attribute>
    </admin:catalogueList>
</div>
