<%@ page contentType="text/html" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="s" uri="http://www.springframework.org/tags" %>
<%@ taglib prefix="sm" uri="/WEB-INF/shopizer-tags.tld" %>
<%@ taglib prefix="account" tagdir="/WEB-INF/tags" %>
<%
response.setHeader("Cache-Control", "no-cache");
response.setHeader("Pragma", "no-cache");
response.setDateHeader("Expires", -1);
%>

<div id="main-content" class="container clearfix customer-hub customer-hub-subpage">
    <s:message code="label.order.recent" text="Recent orders" var="accountPageTitle" />
    <account:customerHubHeader title="${accountPageTitle}" section="orders" />
    <section class="customer-hub-panel" aria-labelledby="order-list-title">
        <header class="customer-hub-panel-header">
            <h2 id="order-list-title"><s:message code="menu.order-list" text="List of orders" /></h2>
            <c:if test="${not empty customerOrders.orders}">
                <span class="customer-hub-muted">
                    <s:message code="label.entitylist.paging" arguments="${paginationData.offset};${paginationData.countByPage};${paginationData.totalCount}"
                               argumentSeparator=";" htmlEscape="false" text="" />
                </span>
            </c:if>
        </header>
        <c:choose>
            <c:when test="${not empty customerOrders.orders}">
                <div class="customer-hub-table-wrap" role="region" tabindex="0" aria-labelledby="order-list-title">
                    <table class="customer-hub-table">
                        <thead>
                            <tr>
                                <th scope="col"><s:message code="label.entity.order" text="Order" /></th>
                                <th scope="col"><s:message code="label.customer.order.date" text="Order date" /></th>
                                <th scope="col"><s:message code="label.generic.amount" text="Amount" /></th>
                                <th scope="col"><s:message code="label.entity.status" text="Status" /></th>
                            </tr>
                        </thead>
                        <tbody>
                            <c:forEach items="${customerOrders.orders}" var="order">
                                <c:url value="/shop/customer/order.html" var="orderUrl"><c:param name="orderId" value="${order.id}" /></c:url>
                                <tr>
                                    <th scope="row"><a href="${orderUrl}">#<c:out value="${order.id}" /></a></th>
                                    <td><fmt:formatDate value="${order.datePurchased}" pattern="yyyy-MM-dd" /></td>
                                    <td><sm:monetary value="${order.total.value}" />
                                        <small class="customer-hub-muted">(${fn:length(order.products)}
                                            <c:choose>
                                                <c:when test="${fn:length(order.products) eq 1}"><s:message code="label.generic.item" text="item" /></c:when>
                                                <c:otherwise><s:message code="label.generic.items" text="items" /></c:otherwise>
                                            </c:choose>)
                                        </small>
                                    </td>
                                    <td><span class="customer-hub-order-status"><c:out value="${order.orderStatus}" /></span></td>
                                </tr>
                            </c:forEach>
                        </tbody>
                    </table>
                </div>
                <c:if test="${paginationData.totalPages gt 1}">
                    <ul class="pagination customer-hub-pagination">
                        <c:forEach begin="1" end="${paginationData.totalPages}" var="pageNumber">
                            <c:url value="/shop/customer/orders.html" var="pageUrl"><c:param name="page" value="${pageNumber}" /></c:url>
                            <li class="page-item ${paginationData.currentPage eq pageNumber ? 'active' : ''}">
                                <a class="page-link" href="${pageUrl}" aria-current="${paginationData.currentPage eq pageNumber ? 'page' : 'false'}">${pageNumber}</a>
                            </li>
                        </c:forEach>
                    </ul>
                </c:if>
            </c:when>
            <c:otherwise>
                <div class="customer-hub-empty">
                    <span class="customer-hub-icon customer-hub-icon-orders" aria-hidden="true"><i class="fa fa-shopping-cart"></i></span>
                    <p><s:message code="label.customer.orders.empty" text="Your orders will appear here." /></p>
                    <a class="btn btn-primary" href="<c:url value='/shop/' />"><s:message code="button.label.continue" text="Continue shopping" /></a>
                </div>
            </c:otherwise>
        </c:choose>
    </section>
</div>
