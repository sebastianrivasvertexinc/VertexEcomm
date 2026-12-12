<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" pageEncoding="UTF-8" %>
<jsp:include page="/common/adminTabs.jsp" />
<c:set var="contentKind" value="${boxes ? 'boxes' : 'pages'}" />
<c:set var="contentType" value="${boxes ? 'BOX' : 'PAGE'}" />
<s:message code="${boxes ? 'label.content.boxes' : 'label.content.pages'}" text="${boxes ? 'Content boxes' : 'Content pages'}" var="listTitle" />
<div class="catalogue-page">
    <admin:catalogueList title="${listTitle}" endpoint="/admin/content/page.html?contentType=${contentType}"
                         entity="id" columns="name:label.entity.name,code:label.entity.code,visible:label.entity.visible"
                         edit="/admin/content/${contentKind}/details.html" remove="/admin/content/remove.html"
                         emptyMessage="${boxes ? 'No content boxes yet.' : 'No content pages yet.'}">
        <jsp:attribute name="create">
            <a class="btn btn-primary" href="<c:url value='/admin/content/${contentKind}/create.html' />">
                <s:message code="${boxes ? 'menu.content-boxes-create' : 'menu.content-pages-create'}" text="${boxes ? 'Create box' : 'Create page'}" />
            </a>
        </jsp:attribute>
    </admin:catalogueList>
</div>
