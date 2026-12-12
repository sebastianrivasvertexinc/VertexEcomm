<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<s:message code="catalogue.option-values" text="Option values" var="listTitle" />
<div class="catalogue-page">
    <admin:catalogueList title="${listTitle}" endpoint="/admin/optionsvalues/paging.html"
                         edit="/admin/options/editOptionValue.html" remove="/admin/optionsvalues/remove.html"
                         entity="optionValueId" columns="name:label.entity.name,image:label.product.image:image">
        <jsp:attribute name="create">
            <a class="btn btn-primary" href="<c:url value='/admin/options/createOptionValue.html' />">
                <s:message code="menu.catalogue-optionsvalues-create" text="Create option value" />
            </a>
        </jsp:attribute>
    </admin:catalogueList>
</div>
