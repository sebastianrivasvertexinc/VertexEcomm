<%@ tag body-content="empty" pageEncoding="UTF-8" %>
<%@ attribute name="kind" required="true" %>
<%@ attribute name="base" required="true" %>
<%@ attribute name="title" required="true" %>
<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<section class="admin-page-card catalogue-list" id="${kind}-methods" data-method-list>
    <header class="catalogue-heading"><h3><c:out value="${title}" /></h3></header>
    <s:hasBindErrors name="configuration">
        <div class="alert alert-danger" role="alert">
            <c:forEach items="${errors.allErrors}" var="error"><s:message message="${error}" htmlEscape="true" /></c:forEach>
        </div>
    </s:hasBindErrors>
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status"><s:message code="message.success" text="Saved" /></div>
    </c:if>
    <div class="catalogue-list-toolbar">
        <div class="catalogue-filters" role="search">
            <label>Filter results <input type="search" class="form-control"></label>
            <label><s:message code="label.entity.status" text="Status" />
                <select class="form-select">
                    <option value="">All methods</option>
                    <option value="true"><s:message code="label.entity.active" text="Active" /></option>
                    <option value="false"><s:message code="label.entity.inactive" text="Inactive" /></option>
                </select>
            </label>
        </div>
        <p class="catalogue-list-status" role="status"></p>
    </div>
    <div class="catalogue-table-scroll" tabindex="0" role="region" aria-label="<c:out value='${title}'/>">
        <table class="catalogue-table admin-methods">
            <thead><tr>
                <th scope="col"><s:message code="label.entity.code" text="Code" /></th>
                <th scope="col"><s:message code="label.entity.name" text="Name" /></th>
                <th scope="col"><s:message code="label.entity.status" text="Status" /></th>
                <th scope="col"><s:message code="label.generic.logo" text="Logo" /></th>
            </tr></thead>
            <tbody>
                <c:forEach items="${modules}" var="module">
                    <c:set var="active" value="${configuredModules[module.code].active eq true}" />
                    <c:choose>
                        <c:when test="${module.customModule}">
                            <c:url var="methodUrl" value="${base}/${module.code}.html" />
                        </c:when>
                        <c:otherwise>
                            <c:url var="methodUrl" value="${base}/${kind}Method.html">
                                <c:param name="code" value="${module.code}" />
                            </c:url>
                        </c:otherwise>
                    </c:choose>
                    <tr data-active="${active}">
                        <td><c:out value="${module.code}" /></td>
                        <td><a href="<c:out value='${methodUrl}'/>"><s:message code="module.${kind}.${module.code}"
                                arguments="${requestScope.ADMIN_STORE.storename}" text="${module.code}" htmlEscape="true" /></a></td>
                        <td><span class="catalogue-state" data-active="${active}">
                            <s:message code="${active ? 'label.entity.active' : 'label.entity.inactive'}" text="${active ? 'Active' : 'Inactive'}" />
                        </span></td>
                        <td><c:if test="${not empty module.image}">
                            <img alt="" src="<c:url value='/resources/img/${kind}/${module.image}'/>">
                        </c:if></td>
                    </tr>
                </c:forEach>
                <tr data-empty hidden><td colspan="4">No matching methods.</td></tr>
            </tbody>
        </table>
    </div>
</section>
