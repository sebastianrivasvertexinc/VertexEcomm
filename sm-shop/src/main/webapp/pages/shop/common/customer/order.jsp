<%@ page contentType="text/html" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="s" uri="http://www.springframework.org/tags" %>
<%@ taglib prefix="sm" uri="/WEB-INF/shopizer-tags.tld" %>
<%@ taglib prefix="account" tagdir="/WEB-INF/tags" %>
<%
response.setHeader("Cache-Control", "no-cache");
response.setHeader("Pragma", "no-cache");
response.setDateHeader("Expires", -1);
%>

<script src="<c:url value='/resources/js/jquery.print.js' />"></script>

<div id="main-content" class="container clearfix customer-hub customer-hub-subpage">
    <s:message code="label.order.details" text="Order details" var="accountPageTitle" />
    <account:customerHubHeader title="${accountPageTitle}" section="orders" />
    <div class="customer-hub-order-actions">
        <a class="customer-hub-panel-action" href="<c:url value='/shop/customer/orders.html' />">
            <i class="fa fa-angle-left" aria-hidden="true"></i> <s:message code="label.order.recent" text="Recent orders" />
        </a>
        <button type="button" class="btn btn-outline-secondary" onclick="$('#printableOrder').print();">
            <i class="fa fa-print" aria-hidden="true"></i> <s:message code="label.generic.print" text="Print" />
        </button>
    </div>
    <article id="printableOrder" class="customer-hub-panel">
        <header class="customer-hub-panel-header">
            <div>
                <h2><s:message code="label.entity.order" text="Order" /> #<c:out value="${order.id}" /></h2>
                <p class="customer-hub-muted"><fmt:formatDate type="both" dateStyle="long" value="${order.datePurchased}" /></p>
            </div>
            <span class="customer-hub-order-status"><s:message code="label.order.${order.orderStatus.value}" text="${order.orderStatus.value}" /></span>
        </header>

        <c:if test="${not empty invoiceTransmissionState}">
            <link rel="stylesheet" href="<c:url value='/resources/css/order-confirmation.css?v=8' />">
            <%@ include file="/WEB-INF/jspf/shop/einvoice-status.jspf" %>
        </c:if>
        <c:if test="${invoiceDocumentsRevisit}">
            <c:url var="orderCompleteUrl" value="/shop/order/confirmation.html"><c:param name="orderId" value="${order.id}" /></c:url>
            <p><a href="${orderCompleteUrl}">Open Order Complete and invoice XML</a></p>
        </c:if>

        <c:if test="${not empty order.billing or not empty order.delivery}">
            <div class="customer-hub-panels customer-hub-order-addresses">
                <c:if test="${not empty order.billing}">
                    <section>
                        <h3><s:message code="label.customer.billingaddress" text="Billing address" /></h3>
                        <c:set var="address" value="${order.billing}" scope="request" />
                        <c:set var="addressType" value="billing" scope="request" />
                        <jsp:include page="/pages/shop/common/preBuiltBlocks/customerAddress.jsp" />
                    </section>
                </c:if>
                <c:if test="${not empty order.delivery}">
                    <section>
                        <h3><s:message code="label.customer.shippingaddress" text="Shipping address" /></h3>
                        <c:set var="address" value="${order.delivery}" scope="request" />
                        <c:set var="addressType" value="delivery" scope="request" />
                        <jsp:include page="/pages/shop/common/preBuiltBlocks/customerAddress.jsp" />
                    </section>
                </c:if>
            </div>
        </c:if>

        <c:if test="${downloads ne null}">
            <div class="customer-hub-downloads">
                <c:choose>
                    <c:when test="${order.orderStatus.value eq 'processed'}">
                        <p><s:message code="label.checkout.downloads.completed" /></p>
                        <c:forEach items="${downloads}" var="download">
                            <a href="<sm:orderProductDownload productDownload='${download}' orderId='${order.id}' />"><c:out value="${download.fileName}" /></a>
                        </c:forEach>
                    </c:when>
                    <c:otherwise>
                        <p><s:message code="label.checkout.downloads.processing" text="Download instructions will be sent when payment is complete." /></p>
                    </c:otherwise>
                </c:choose>
            </div>
        </c:if>

        <h3 id="customer-order-items"><s:message code="label.entity.details" text="Details" /></h3>
        <div class="customer-hub-table-wrap" role="region" tabindex="0" aria-labelledby="customer-order-items">
            <table class="customer-hub-table customer-hub-receipt">
                <thead>
                    <tr>
                        <th scope="col"><s:message code="label.productedit.productname" text="Product name" /></th>
                        <th scope="col"><s:message code="label.quantity" text="Quantity" /></th>
                        <th scope="col"><s:message code="label.generic.price" text="Price" /></th>
                        <th scope="col"><s:message code="order.total.subtotal" text="Subtotal" /></th>
                    </tr>
                </thead>
                <tbody>
                    <c:forEach items="${order.products}" var="product">
                        <tr>
                            <td>
                                <div class="customer-hub-order-product">
                                    <c:if test="${not empty product.image}">
                                        <img src="<sm:shopProductImage imageName='${product.image}' sku='${product.sku}' />" width="48" height="48" alt="">
                                    </c:if>
                                    <div>
                                        <c:choose>
                                            <c:when test="${product.product ne null}">
                                                <a href="<c:url value='/shop/product/' /><c:out value='${product.product.description.friendlyUrl}' />.html"><c:out value="${product.productName}" /></a>
                                            </c:when>
                                            <c:otherwise><c:out value="${product.productName}" /></c:otherwise>
                                        </c:choose>
                                        <c:if test="${not empty product.attributes}">
                                            <ul class="customer-hub-order-attributes">
                                                <c:forEach items="${product.attributes}" var="attribute">
                                                    <li><c:out value="${attribute.attributeName}" />: <c:out value="${attribute.attributeValue}" /></li>
                                                </c:forEach>
                                            </ul>
                                        </c:if>
                                    </div>
                                </div>
                            </td>
                            <td><c:out value="${product.orderedQuantity}" /></td>
                            <td><c:out value="${product.price}" /></td>
                            <td><c:out value="${product.subTotal}" /></td>
                        </tr>
                    </c:forEach>
                </tbody>
            </table>
        </div>
        <dl class="customer-hub-totals">
            <c:forEach items="${order.totals}" var="orderTotal">
                <div class="${orderTotal.code eq 'refund' ? 'customer-hub-refund' : ''}">
                    <dt><s:message code="${orderTotal.code}" text="${orderTotal.code}" /></dt>
                    <dd><strong><sm:monetary value="${orderTotal.value}" /></strong></dd>
                </div>
            </c:forEach>
        </dl>
    </article>
</div>
