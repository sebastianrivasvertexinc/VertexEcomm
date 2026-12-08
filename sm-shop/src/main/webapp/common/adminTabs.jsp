<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>

<c:if test="${fn:length(currentMenu.menus)>0}">
    <ul class="nav nav-tabs">
        <c:forEach items="${currentMenu.menus}" var="menu">
            <sec:authorize access="hasRole('${menu.role}') and fullyAuthenticated">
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
</c:if>
