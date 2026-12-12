<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />

<section class="admin-page" aria-labelledby="store-list-heading">
    <h3 id="store-list-heading"><s:message code="label.store.list" text="Stores" /></h3>
    <div class="admin-page-card sm-ui-component">
        <c:set var="pagingUrl" value="/admin/store/paging.html" scope="request" />
        <c:set var="removeUrl" value="/admin/store/remove.html" scope="request" />
        <c:set var="editUrl" value="/admin/store/editStore.html" scope="request" />
        <c:set var="refreshUrl" value="/admin/store/list.html" scope="request" />
        <c:set var="entityId" value="storeId" scope="request" />
        <c:set var="componentTitleKey" value="label.store.list" scope="request" />
        <c:set var="gridHeader" value="/pages/admin/merchant/stores-gridHeader.jsp" scope="request" />
        <c:set var="canRemoveEntry" value="true" scope="request" />
        <jsp:include page="/pages/admin/components/list.jsp" />
    </div>
</section>
