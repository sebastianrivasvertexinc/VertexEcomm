<%@ page session="false" pageEncoding="UTF-8" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.fmt" prefix="fmt" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>

<link rel="stylesheet" href="<c:url value='/resources/css/invoice-classifications.css?v=3' />">
<link rel="stylesheet" href="<c:url value='/resources/css/admin-home.css?v=2' />">
<jsp:include page="/common/adminTabs.jsp" />
<div id="messages" class="alert alert-info" style="display:none"></div>

<div class="admin-home">
    <header class="tax-admin-banner">
        <div>
            <h3><s:message code="label.storeadministration" text="Store administration" /></h3>
            <p><c:out value="${store.storename}" /> <c:if test="${not empty store.code}">(<c:out value="${store.code}" />)</c:if></p>
        </div>
        <img src="<c:url value='/resources/img/store-directory-banner.jpg' />" width="720" height="360" alt="">
    </header>

    <div class="admin-home-summary">
        <section class="admin-home-card" aria-labelledby="home-store-title">
            <svg viewBox="0 0 24 24" aria-hidden="true">
                <path d="M4 10v11h16V10M3 7l2-4h14l2 4v1a3 3 0 0 1-6 0 3 3 0 0 1-6 0 3 3 0 0 1-6 0zM9 21v-7h6v7"/>
            </svg>
            <div>
                <h4 id="home-store-title"><s:message code="label.store.information" text="Store information" /></h4>
                <address>
                    <c:if test="${not empty store.storeaddress}">
                        <c:out value="${store.storeaddress}" /><br>
                    </c:if>
                    <c:set var="region" value="${empty store.zone.code ? store.storestateprovince : store.zone.code}" />
                    <c:if test="${not empty store.storecity or not empty region or not empty store.storepostalcode}">
                        <c:out value="${store.storecity}" /><c:if test="${not empty store.storecity and not empty region}">, </c:if><c:out value="${region}" />
                        <c:out value="${store.storepostalcode}" /><br>
                    </c:if>
                    <c:out value="${country.name}" />
                    <c:if test="${not empty store.storephone}">
                        <br><c:out value="${store.storephone}" />
                    </c:if>
                </address>
            </div>
        </section>

        <section class="admin-home-card" aria-labelledby="home-profile-title">
            <svg viewBox="0 0 24 24" aria-hidden="true">
                <circle cx="12" cy="7" r="4"/>
                <path d="M4 21v-2a6 6 0 0 1 6-6h4a6 6 0 0 1 6 6v2z"/>
            </svg>
            <div>
                <h4 id="home-profile-title"><s:message code="label.profile.title" text="User profile" /></h4>
                <sec:authentication property="principal.username" htmlEscape="true" />
                <c:if test="${not empty user.lastAccess}">
                    <div class="admin-home-last-access">
                        <strong><s:message code="label.profile.lastaccess" text="Last access" /></strong>
                        <fmt:formatDate type="both" dateStyle="long" timeStyle="short" value="${user.lastAccess}" />
                    </div>
                </c:if>
            </div>
        </section>
    </div>

    <sec:authorize access="hasRole('ORDER') and hasAnyRole('ADMIN', 'SUPERADMIN', 'ADMIN_ORDER')">
        <section id="home-orders" aria-labelledby="home-orders-title"
                 data-details="<c:url value='/admin/orders/editOrder.html' />"
                 data-header="<c:out value='${_csrf.headerName}' />" data-token="<c:out value='${_csrf.token}' />">
            <header class="admin-panel-header">
                <div>
                    <small><c:out value="${store.code}" /> &nbsp; / &nbsp; <s:message code="label.order.title" text="Orders" /></small>
                    <h2 id="home-orders-title"><s:message code="label.order.recent" text="Recent orders" /></h2>
                </div>
                <a href="<c:url value='/admin/orders/list.html' />"><s:message code="label.order.viewAll" text="View all orders" /> <span aria-hidden="true">&rarr;</span></a>
            </header>
            <form class="ic-bar" role="search" method="post" action="<c:url value='/admin/orders/recent.html' />">
                <label><s:message code="label.order.search" text="Order number or customer" />
                    <input type="search" name="search" maxlength="150" />
                </label>
                <label><s:message code="label.order.module" text="Payment module" />
                    <input type="search" name="payment" maxlength="100" />
                </label>
                <label><s:message code="label.entity.status" text="Status" />
                    <select name="status">
                        <option value=""><s:message code="label.generic.all" text="All" /></option>
                        <c:forEach var="state" items="${orderStatuses}">
                            <option value="${state}"><s:message code="label.order.${state}" text="${state.value}" /></option>
                        </c:forEach>
                    </select>
                </label>
                <button type="submit"><s:message code="label.generic.search" text="Search" /></button>
                <button type="reset"><s:message code="label.order.clear" text="Clear filters" /></button>
            </form>
            <p role="status" id="home-order-summary"
               data-count="<s:message code='label.order.shown' text='Orders shown' htmlEscape='true' />"
               data-loading="<s:message code='label.order.loading' text='Loading orders…' htmlEscape='true' />"
               data-empty="<s:message code='label.order.empty' text='No orders yet.' htmlEscape='true' />"
               data-none="<s:message code='label.order.noResults' text='No matching orders. Try clearing the filters.' htmlEscape='true' />"
               data-error="<s:message code='label.order.loadError' text='Could not load orders. Try Search again or reload the page.' htmlEscape='true' />"></p>
            <div class="ic-scroll" tabindex="0" role="region" aria-labelledby="home-orders-title">
                <table aria-labelledby="home-orders-title">
                    <thead><tr>
                        <th scope="col"><s:message code="label.entity.id" text="ID" /></th>
                        <th scope="col"><s:message code="label.customer.name" text="Customer name" /></th>
                        <th scope="col"><s:message code="label.order.date" text="Order date" /></th>
                        <th scope="col"><s:message code="label.order.total" text="Total" /></th>
                        <th scope="col"><s:message code="label.entity.status" text="Status" /></th>
                        <th scope="col"><s:message code="label.order.module" text="Payment module" /></th>
                        <th scope="col" id="home-order-details"><s:message code="label.entity.details" text="Details" /></th>
                    </tr></thead>
                    <tbody></tbody>
                </table>
            </div>
        </section>
        <script defer src="<c:url value='/resources/js/admin-home-orders.js' />"></script>
    </sec:authorize>
</div>
