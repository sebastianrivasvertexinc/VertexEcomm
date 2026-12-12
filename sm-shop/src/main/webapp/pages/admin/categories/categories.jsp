<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="label.categories.title" text="Categories" var="listTitle" />
<div class="catalogue-page">
    <admin:catalogueList title="${listTitle}" endpoint="/admin/categories/paging.html"
                         edit="/admin/categories/editCategory.html" remove="/admin/categories/remove.html"
                         entity="categoryId" columns="name:label.entity.name,code:label.entity.code,visible:label.entity.visible">
        <jsp:attribute name="create">
            <a class="btn btn-primary" href="<c:url value='/admin/categories/createCategory.html' />">
                <s:message code="label.category.createcategory" text="Create category" />
            </a>
        </jsp:attribute>
    </admin:catalogueList>
</div>
