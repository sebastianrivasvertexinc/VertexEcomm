<%@ tag body-content="scriptless" pageEncoding="UTF-8" %>
<%@ attribute name="title" required="true" %>
<%@ attribute name="endpoint" required="true" %>
<%@ attribute name="entity" required="true" %>
<%@ attribute name="columns" required="true" %>
<%@ attribute name="edit" %>
<%@ attribute name="editQuery" %>
<%@ attribute name="remove" %>
<%@ attribute name="add" %>
<%@ attribute name="addLabel" %>
<%@ attribute name="exclude" %>
<%@ attribute name="update" %>
<%@ attribute name="paged" %>
<%@ attribute name="localPaging" %>
<%@ attribute name="region" %>
<%@ attribute name="afterRemove" %>
<%@ attribute name="groupBy" %>
<%@ attribute name="groupCode" %>
<%@ attribute name="asset" %>
<%@ attribute name="pickImage" %>
<%@ attribute name="emptyMessage" %>
<%@ attribute name="create" fragment="true" %>
<%@ attribute name="filters" fragment="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="s" uri="http://www.springframework.org/tags" %>
<c:if test="${not requestScope.adminListsLoaded}">
    <jsp:include page="/common/adminLists.jsp" />
    <c:set var="adminListsLoaded" value="true" scope="request" />
</c:if>
<c:if test="${not empty afterRemove}"><c:url value="${afterRemove}" var="afterRemoveUrl" /></c:if>
<c:url value="${endpoint}" var="dataUrl">
    <c:if test="${not empty region}"><c:param name="region" value="${region}" /></c:if>
    <c:if test="${not empty groupCode and empty add}"><c:param name="code" value="${groupCode}" /></c:if>
</c:url>
<c:if test="${not empty edit}"><c:url value="${edit}" var="editUrl" /></c:if>
<c:if test="${not empty add}">
    <c:url value="${add}" var="addUrl">
        <c:if test="${not empty groupCode}"><c:param name="code" value="${groupCode}" /></c:if>
    </c:url>
</c:if>
<c:if test="${not empty remove}">
    <c:url value="${remove}" var="removeUrl">
        <c:if test="${not empty region}"><c:param name="region" value="${region}" /></c:if>
        <c:if test="${not empty groupCode}"><c:param name="code" value="${groupCode}" /></c:if>
    </c:url>
</c:if>
<c:if test="${not empty update}"><c:url value="${update}" var="updateUrl" /></c:if>
<s:message code="label.entity.remove.confirm" text="Remove this record?" var="confirmRemoval" />
<section class="admin-page-card catalogue-list" aria-label="<c:out value='${title}'/>"
         data-catalogue-list data-endpoint="<c:out value='${dataUrl}'/>" data-entity="<c:out value='${entity}'/>"
         data-edit="<c:out value='${editUrl}'/>" data-edit-query="<c:out value='${editQuery}'/>"
         data-add="<c:out value='${addUrl}'/>" data-remove="<c:out value='${removeUrl}'/>"
         data-add-label="<c:out value='${empty addLabel ? "Add to group" : addLabel}'/>" data-exclude="<c:out value='${exclude}'/>"
         data-update="<c:out value='${updateUrl}'/>" data-paged="${paged eq 'true'}"
         data-local-paging="${localPaging eq 'true'}" data-after-remove="<c:out value='${afterRemoveUrl}'/>"
         data-asset="<c:out value='${asset}'/>" data-pick-image="${pickImage eq 'true'}"
         data-empty-message="<c:out value='${emptyMessage}'/>"
         data-group-by="<c:out value='${groupBy}'/>" data-confirm="<c:out value='${confirmRemoval}'/>">
    <header class="catalogue-heading">
        <h3><c:out value="${title}" /></h3>
        <jsp:invoke fragment="create" />
    </header>
    <div class="catalogue-list-toolbar">
        <form class="catalogue-filters" role="search" aria-label="<c:out value='${title}'/>">
            <c:choose>
                <c:when test="${paged eq 'true'}"><jsp:invoke fragment="filters" /></c:when>
                <c:otherwise>
                    <label>Filter results <input type="search" name="filter" class="form-control"></label>
                    <jsp:invoke fragment="filters" />
                </c:otherwise>
            </c:choose>
        </form>
        <p class="catalogue-list-status" data-list-status role="status">Loading…</p>
        <button type="button" class="btn btn-outline-secondary btn-sm" data-list-retry hidden>Retry</button>
    </div>
    <div class="catalogue-table-scroll" tabindex="0" role="region" aria-label="<c:out value='${title}'/>" hidden>
        <table class="catalogue-table">
            <thead><tr>
                <c:forEach items="${fn:split(columns, ',')}" var="column">
                    <c:set var="parts" value="${fn:split(column, ':')}" />
                    <th scope="col" data-column="${parts[0]}" data-type="${parts[2]}">
                        <s:message code="${parts[1]}" text="${parts[1]}" />
                    </th>
                </c:forEach>
                <c:if test="${not empty edit or not empty remove or not empty add or not empty asset}">
                    <th scope="col" class="catalogue-actions-heading">Actions</th>
                </c:if>
            </tr></thead>
            <tbody></tbody>
        </table>
    </div>
    <div class="catalogue-pagination" data-list-pagination hidden>
        <button type="button" class="btn btn-outline-secondary btn-sm" data-list-previous>Previous</button>
        <button type="button" class="btn btn-outline-secondary btn-sm" data-list-next>Next</button>
    </div>
</section>
