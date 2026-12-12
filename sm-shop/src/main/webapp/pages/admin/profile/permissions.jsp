<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />

<section class="admin-page" aria-labelledby="permissions-heading">
    <h3 id="permissions-heading"><s:message code="label.permissions.title" text="Permissions" /></h3>
    <div class="admin-page-card sm-ui-component">
        <c:set var="pagingUrl" value="/admin/permissions/paging.html" scope="request" />
        <c:set var="editUrl" value="/admin/permissions/editPermission.html?id=${group.id}" scope="request" />
        <c:set var="entityId" value="groupId" scope="request" />
        <c:set var="componentTitleKey" value="label.permissions.title" scope="request" />
        <c:set var="gridHeader" value="/pages/admin/profile/permissions-gridHeader.jsp" scope="request" />
        <c:set var="canRemoveEntry" value="false" scope="request" />
        <jsp:include page="/pages/admin/components/list.jsp" />
    </div>
</section>
