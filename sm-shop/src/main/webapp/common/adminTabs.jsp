<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>

<c:if test="${fn:length(currentMenu.menus)>0}">
    <ul class="nav nav-tabs">
        <c:forEach items="${currentMenu.menus}" var="menu">
            <sec:authorize access="hasRole('${menu.role}') and fullyAuthenticated">
                <c:set var="isStorefrontEditorMenu" value="${menu.code eq 'catalogue-products-group'}" />
                <c:set var="activeClass" value="${activeMenus[menu.code]!=null ? 'active' : ''}" />
                <c:choose>
                    <c:when test="${empty menu.menus}">
                        <li class="nav-item ${activeClass}" id="${menu.code}-tab">
                            <a class="nav-link ${activeClass}" href="<c:url value="${menu.url}" />" id="${menu.code}-link">
                                <s:message code="menu.${menu.code}" text="${menu.code}" />
                            </a>
                        </li>
                    </c:when>
                    <c:otherwise>
                        <li class="nav-item dropdown ${activeClass}">
                            <a class="nav-link dropdown-toggle ${activeClass}" href="#" role="button" data-bs-toggle="dropdown" aria-expanded="false">
                                <s:message code="${isStorefrontEditorMenu ? 'menu.catalogue-storefront-editor' : 'menu.'.concat(menu.code)}"
                                           text="${isStorefrontEditorMenu ? 'Storefront Editor' : menu.code}" />
                            </a>
                            <ul class="dropdown-menu">
                                <c:forEach items="${menu.menus}" var="submenu">
                                    <sec:authorize access="hasRole('${submenu.role}') and fullyAuthenticated">
                                        <c:set var="isStorefrontEditorLink" value="${submenu.code eq 'catalogue-featured'}" />
                                        <c:set var="submenuActive" value="${isStorefrontEditorLink ? storefrontEditorActive : activeMenus[submenu.code]!=null}" />
                                        <li>
                                            <a class="dropdown-item ${submenuActive ? 'active' : ''}" href="<c:url value="${submenu.url}" />"
                                               id="${isStorefrontEditorLink ? 'storefront-editor-link' : submenu.code.concat('-link')}"
                                               aria-current="${submenuActive ? 'page' : 'false'}">
                                                <c:choose>
                                                    <c:when test="${isStorefrontEditorLink}">
                                                        <s:message code="menu.catalogue-storefront-editor" text="Storefront Editor" />
                                                    </c:when>
                                                    <c:otherwise>
                                                        <s:message code="menu.${submenu.code}" text="${submenu.code}" />
                                                    </c:otherwise>
                                                </c:choose>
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
</c:if>
