<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />

<section class="admin-page" aria-labelledby="users-heading">
    <h3 id="users-heading"><s:message code="menu.users" text="Users" /></h3>
    <div class="admin-page-card sm-ui-component">
        <c:set var="pagingUrl" value="/admin/users/paging.html" scope="request" />
        <c:set var="removeUrl" value="/admin/users/remove.html" scope="request" />
        <c:set var="refreshUrl" value="/admin/users/list.html" scope="request" />
        <c:set var="editUrl" value="/admin/users/displayStoreUser.html" scope="request" />
        <c:set var="entityId" value="userId" scope="request" />
        <c:set var="componentTitleKey" value="menu.users" scope="request" />
        <c:set var="gridHeader" value="/pages/admin/profile/users-gridHeader.jsp" scope="request" />
        <sec:authorize access="hasRole('ADMIN') and fullyAuthenticated" var="canRemoveEntry" />
        <c:set var="canRemoveEntry" value="${canRemoveEntry}" scope="request" />
        <jsp:include page="/pages/admin/components/list.jsp" />
    </div>
</section>
