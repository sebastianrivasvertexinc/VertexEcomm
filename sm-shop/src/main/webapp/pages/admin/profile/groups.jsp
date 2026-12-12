<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />

<section class="admin-page" aria-labelledby="groups-heading">
    <h3 id="groups-heading"><s:message code="label.groups.title" text="Groups" /></h3>
    <div class="admin-page-card sm-ui-component">
        <c:set var="pagingUrl" value="/admin/groups/paging.html" scope="request" />
        <c:set var="editUrl" value="/admin/groups/editGroup.html" scope="request" />
        <c:set var="removeUrl" value="/admin/groups/delete.html" scope="request" />
        <c:set var="refreshUrl" value="/admin/groups/groups.html" scope="request" />
        <c:set var="entityId" value="groupId" scope="request" />
        <c:set var="expandDetails" value="description" scope="request" />
        <c:set var="componentTitleKey" value="label.groups.title" scope="request" />
        <c:set var="gridHeader" value="/pages/admin/profile/groups-gridHeader.jsp" scope="request" />
        <sec:authorize access="hasRole('ADMIN') and fullyAuthenticated" var="canRemoveEntry" />
        <c:set var="canRemoveEntry" value="${canRemoveEntry}" scope="request" />
        <jsp:include page="/pages/admin/components/list.jsp" />
    </div>
</section>
