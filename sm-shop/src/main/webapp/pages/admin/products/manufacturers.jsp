<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="menu.manufacturer-list" text="Manufacturers" var="listTitle" />
<div class="catalogue-page">
    <admin:catalogueList title="${listTitle}" endpoint="/admin/catalogue/manufacturer/paging.html"
                         edit="/admin/catalogue/manufacturer/edit.html" remove="/admin/catalogue/manufacturer/remove.html"
                         entity="id" columns="name:label.entity.name,code:label.entity.code,order:label.entity.order">
        <jsp:attribute name="create">
            <a class="btn btn-primary" href="<c:url value='/admin/catalogue/manufacturer/create.html' />">
                <s:message code="label.manufacturer.create" text="Create manufacturer" />
            </a>
        </jsp:attribute>
    </admin:catalogueList>
</div>
