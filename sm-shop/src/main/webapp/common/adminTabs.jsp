<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>

<c:choose>
<c:when test="${currentMenu.code eq 'catalogue'}">
    <sec:authorize access="hasRole('PRODUCTS') and fullyAuthenticated">
        <ul class="nav nav-tabs">
            <sec:authorize access="!hasRole('STORE')">
                <li class="nav-item">
                    <a class="nav-link" href="<c:url value='/admin/catalogue/featured/list.html' />">
                        <s:message code="menu.catalogue-storefront-editor" text="Storefront Editor" />
                    </a>
                </li>
            </sec:authorize>
            <li class="nav-item dropdown active">
                <a class="nav-link dropdown-toggle active" href="#" role="button"
                   data-bs-toggle="dropdown" aria-expanded="false">
                    <s:message code="menu.catalogue-manage" text="Manage catalogue" />
                </a>
                <ul class="dropdown-menu">
                    <c:forEach items="${currentMenu.menus}" var="section">
                        <sec:authorize access="hasRole('${section.role}') and fullyAuthenticated">
                            <c:forEach items="${section.menus}" var="entry">
                                <c:if test="${entry.code ne 'catalogue-featured' and not fn:endsWith(entry.code, '-create')}">
                                    <sec:authorize access="hasRole('${entry.role}') and fullyAuthenticated">
                                        <li>
                                            <a class="dropdown-item" href="<c:url value="${entry.url}" />" id="${entry.code}-link">
                                                <c:choose>
                                                    <c:when test="${entry.code eq 'catalogue'}">
                                                        <s:message code="menu.catalogue-products" text="Products" />
                                                    </c:when>
                                                    <c:when test="${entry.code eq 'catalogue-categories-list'}">
                                                        <s:message code="menu.catalogue-categories" text="Categories" />
                                                    </c:when>
                                                    <c:when test="${entry.code eq 'catalogue-options-list'}">
                                                        <s:message code="menu.catalogue-options" text="Options" />
                                                    </c:when>
                                                    <c:when test="${entry.code eq 'catalogue-optionsvalues-list'}">
                                                        <s:message code="catalogue.option-values" text="Option values" />
                                                    </c:when>
                                                    <c:when test="${entry.code eq 'catalogue-products-custom-group'}">
                                                        <s:message code="catalogue.custom-groups" text="Custom groups" />
                                                    </c:when>
                                                    <c:otherwise>
                                                        <s:message code="menu.${entry.code}" text="${entry.code}" />
                                                    </c:otherwise>
                                                </c:choose>
                                            </a>
                                        </li>
                                    </sec:authorize>
                                </c:if>
                            </c:forEach>
                        </sec:authorize>
                    </c:forEach>
                </ul>
            </li>
        </ul>
        <jsp:include page="/common/adminLists.jsp" />
    </sec:authorize>
</c:when>
<c:when test="${currentMenu.code ne 'store' and fn:length(currentMenu.menus)>0}">
    <c:if test="${currentMenu.code eq 'content'}"><jsp:include page="/common/adminLists.jsp" /></c:if>
    <c:set var="taxSection" value="${currentMenu.code eq 'tax'}" />
    <ul class="nav nav-tabs${taxSection ? ' tax-section-tabs' : ''}" id="admin-section-tabs">
        <c:forEach items="${currentMenu.menus}" var="menu">
            <sec:authorize access="hasRole('${menu.role}') and fullyAuthenticated">
                <c:set var="activeClass" value="${activeMenus[menu.code]!=null ? 'active' : ''}" />
                <c:choose>
                    <c:when test="${empty menu.menus or menu.code eq 'storeDetails'}">
                        <li class="nav-item ${activeClass}" id="${menu.code}-tab">
                            <a class="nav-link ${activeClass}" href="<c:url value="${menu.url}" />" id="${menu.code}-link"
                               aria-current="${empty activeClass ? 'false' : 'page'}">
                                <s:message code="menu.${menu.code}" text="${menu.code}" />
                            </a>
                        </li>
                    </c:when>
                    <c:otherwise>
                        <li class="nav-item dropdown ${activeClass}">
                            <a class="nav-link dropdown-toggle ${activeClass}" href="#" role="button" data-bs-toggle="dropdown" aria-expanded="false">
                                <s:message code="menu.${menu.code}" text="${menu.code}" />
                            </a>
                            <ul class="dropdown-menu">
                                <c:forEach items="${menu.menus}" var="submenu">
                                    <sec:authorize access="hasRole('${submenu.role}') and fullyAuthenticated">
                                        <li>
                                            <a class="dropdown-item ${activeMenus[submenu.code]!=null ? 'active' : ''}" href="<c:url value="${submenu.url}" />" id="${submenu.code}-link">
                                                <s:message code="menu.${submenu.code}" text="${submenu.code}" />
                                            </a>
                                        </li>
                                    </sec:authorize>
                                </c:forEach>
                            </ul>
                        </li>
                    </c:otherwise>
                </c:choose>
            </sec:authorize>
        </c:forEach>
    </ul>
</c:when>
</c:choose>
