<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>

<%@ page session="false" %>

    <!-- Le styles -->
    
    <%@ include file="/common/modernUi.jspf" %>
    
 
 


    <!-- Le HTML5 shim, for IE6-8 support of HTML5 elements -->
    <!--[if lt IE 9]>
      <!--<script src="http://html5shim.googlecode.com/svn/trunk/html5.js"></script>-->
    <![endif]-->
	<link href="<c:url value="/resources/css/shopizer-admin.css" />" rel="stylesheet">
    <c:url var="vertexAdminCss" value="/resources/css/vertex-admin.css">
        <c:param name="v" value="20" />
    </c:url>
    <link href="${vertexAdminCss}" rel="stylesheet">
    <link href="<c:url value='/resources/css/admin-workspace.css?v=3' />" rel="stylesheet">
    <script defer src="<c:url value='/resources/js/admin-workspace.js?v=3' />"
            data-store="<c:out value='${requestScope.ADMIN_STORE.code}' />"
            data-section="<s:message code='label.storeadministration' text='Store administration' htmlEscape='true' />"></script>


    <script src="<c:url value="/resources/js/jquery.showLoading.min.js" />"></script>
	<link href="<c:url value="/resources/css/showLoading.css" />" rel="stylesheet">


    <script>var isomorphicDir="<c:url value="/resources/smart-client/" />";</script>
    <script SRC="<c:url value="/resources/smart-client/system/modules/ISC_Core.js" />"></script>
    <script SRC="<c:url value="/resources/smart-client/system/modules/ISC_Foundation.js" />"></script>
    <script SRC="<c:url value="/resources/smart-client/system/modules/ISC_Containers.js" />"></script>
    <script SRC="<c:url value="/resources/smart-client/system/modules/ISC_Grids.js" />"></script>
    <script SRC="<c:url value="/resources/smart-client/system/modules/ISC_Forms.js" />"></script>
    <script SRC="<c:url value="/resources/smart-client/system/modules/ISC_DataBinding.js" />"></script>
    <script SRC="<c:url value="/resources/smart-client/skins/Graphite/load_skin.js" />"></script>
    <script src="<c:url value="/resources/js/vertex-admin.js?v=3" />"></script>
    <c:if test="${not empty requestScope.adminStoreContext}">
        <script src="<c:url value='/resources/js/admin-store-context.js' />"
                data-store-context="<c:out value='${requestScope.adminStoreContext}' />"
                data-admin-path="<c:url value='/admin/' />"></script>
    </c:if>
