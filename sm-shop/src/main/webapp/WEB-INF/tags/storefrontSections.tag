<%@ tag body-content="empty" pageEncoding="UTF-8" %>
<%@ attribute name="theme" required="true" %>
<%@ attribute name="hideNavigation" type="java.lang.Boolean" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<c:set var="sections" value="/pages/shop/templates/${theme}/sections" />
<c:if test="${not requestScope.jspLayoutHideStorefrontSections}">
    <jsp:include page="${sections}/header.jsp" />
    <c:if test="${not hideNavigation}">
        <jsp:include page="${sections}/navbar.jsp" />
    </c:if>
</c:if>
<c:if test="${not empty requestScope.jspLayoutBody}">
    <jsp:include page="${requestScope.jspLayoutBody}" />
</c:if>
<c:if test="${not requestScope.jspLayoutHideStorefrontSections}">
    <jsp:include page="${sections}/footer.jsp" />
</c:if>
