<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="menu.catalogue-options" text="Options" var="listTitle" />
<div class="catalogue-page">
    <admin:catalogueList title="${listTitle}" endpoint="/admin/options/paging.html"
                         edit="/admin/options/editOption.html" remove="/admin/options/remove.html"
                         entity="optionId" columns="name:label.entity.name,type:label.entity.type">
        <jsp:attribute name="create">
            <a class="btn btn-primary" href="<c:url value='/admin/options/createOption.html' />">
                <s:message code="menu.catalogue-options-create" text="Create option" />
            </a>
        </jsp:attribute>
    </admin:catalogueList>
</div>
