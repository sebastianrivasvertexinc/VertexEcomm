<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="groupSave" value="/admin/group/save.html" />

<form:form method="POST" modelAttribute="group" action="${groupSave}" cssClass="admin-page">
    <h3>
        <c:choose>
            <c:when test="${group.group.id != null && group.group.id > 0}">
                <s:message code="label.group.editgroup" text="Edit group" />
            </c:when>
            <c:otherwise>
                <s:message code="label.group.creategroup" text="Create group" />
            </c:otherwise>
        </c:choose>
    </h3>
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
    </c:if>

    <div class="admin-page-card">
        <div class="admin-page-fields">
            <div>
                <label class="form-label" for="group-name"><s:message code="label.group.name" text="Group name" /></label>
                <form:input id="group-name" path="group.groupName" cssClass="form-control" />
                <form:errors path="group.groupName" cssClass="error" />
            </div>
            <div>
                <label class="form-label" for="group-type"><s:message code="label.entity.type" text="Type" /></label>
                <form:select id="group-type" path="group.groupType" cssClass="form-select">
                    <form:options items="${group.types}" />
                </form:select>
                <form:errors path="group.groupType" cssClass="error" />
            </div>
        </div>
    </div>

    <form:hidden path="group.id" />
    <c:if test="${group.group.groupType != 'ADMIN'}">
        <div class="admin-page-actions">
            <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
        </div>
    </c:if>
</form:form>
