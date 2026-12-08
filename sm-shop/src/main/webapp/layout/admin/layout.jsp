<%
request.setCharacterEncoding("UTF-8");
response.setCharacterEncoding("UTF-8");
response.setHeader("Cache-Control","no-cache");
response.setHeader("Pragma","no-cache");
response.setDateHeader ("Expires", -1);
%>

<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page import="java.util.Calendar" %>
 
<%@page contentType="text/html; charset=UTF-8"%>
<%@page pageEncoding="UTF-8"%>
 
<!doctype html>
  
 <%@ taglib uri="http://tiles.apache.org/tags-tiles" prefix="tiles" %>
 <%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
  
 <c:set var="lang" scope="request" value="${requestScope.locale.language}"/> 
 
 
 <html lang="<c:out value="${lang}" default="en" />">
 
 
     <head>
     
     
        	 	<meta http-equiv="Content-Type" content="text/html; charset=UTF-8">
        	 	<meta charset="utf-8">
    			<title><s:message code="label.storeadministration" text="Store administration" /></title>
    			<meta name="viewport" content="width=device-width, initial-scale=1.0">
    			<meta name="description" content="">
    			<meta name="author" content="">
    			
    			<script src="<c:url value="/resources/js/bootstrap/jquery.js" />"></script>
    			<script src="<c:url value="/resources/js/jquery.friendurl.min.js" />"></script>
 
  
                <jsp:include page="/common/adminLinks.jsp" />
                
                


 	
 	
 	</head>
 
 <body class="vertex-admin sm">
    <header class="admin-header">
        <div class="admin-header-inner">
            <a class="admin-brand" href="<c:url value="/admin/home.html" />">
                <strong>Vertex</strong>
                <span><s:message code="label.storeadministration" text="Store administration" /></span>
            </a>
            <ul class="nav admin-account">
                <c:if test="${fn:length(requestScope.ADMIN_STORE.languages)>1}">
                    <li class="dropdown">
                        <a href="#" class="dropdown-toggle" data-bs-toggle="dropdown">
                            <s:message code="label.generic.language" text="Language" /> <b class="caret"></b>
                        </a>
                        <ul class="dropdown-menu">
                            <c:forEach items="${requestScope.ADMIN_STORE.languages}" var="lang">
                                <li><a href="<c:url value="/admin?locale=${lang.code}" />"><s:message code="${lang.code}" text="${lang.code}" /></a></li>
                            </c:forEach>
                        </ul>
                    </li>
                </c:if>
                <li class="dropdown">
                    <a href="#" class="dropdown-toggle" data-bs-toggle="dropdown">
                        <i class="icon-user icon-white" aria-hidden="true"></i>
                        <sec:authentication property="principal.username" htmlEscape="true" />
                        <b class="caret"></b>
                    </a>
                    <ul class="dropdown-menu">
                        <li><a href="<c:url value="/admin/users/displayUser.html" />"><s:message code="label.my.profile" text="My profile" /></a></li>
                        <li class="divider"></li>
                        <li><a href="<c:url value="/admin/logout" />"><s:message code="button.label.logout" text="Logout" /></a></li>
                    </ul>
                </li>
            </ul>
        </div>
    </header>

    <div class="admin-shell">
        <div class="admin-sidebar">
            <button type="button" class="admin-menu-toggle btn" aria-controls="admin-navigation" aria-expanded="false">
                <s:message code="label.generic.menu" text="Menu" /> <b class="caret"></b>
            </button>
            <nav id="admin-navigation" aria-label="<s:message code="label.storeadministration" text="Store administration" />">
                <c:forTokens items="home,storefront,operations,administration" delims="," var="section">
                    <c:set var="sectionLinks">
                        <c:forEach items="${requestScope.MENULIST}" var="menu">
                            <c:choose>
                                <c:when test="${menu.code == 'home'}"><c:set var="menuSection" value="home" /></c:when>
                                <c:when test="${menu.code == 'store' || menu.code == 'catalogue' || menu.code == 'content'}">
                                    <c:set var="menuSection" value="storefront" />
                                </c:when>
                                <c:when test="${menu.code == 'shipping' || menu.code == 'payment' || menu.code == 'customer' || menu.code == 'order' || menu.code == 'tax'}">
                                    <c:set var="menuSection" value="operations" />
                                </c:when>
                                <c:otherwise><c:set var="menuSection" value="administration" /></c:otherwise>
                            </c:choose>
                            <c:if test="${menuSection == section}">
                                <sec:authorize access="hasRole('${menu.role}') and fullyAuthenticated">
                                    <li>
                                        <a class="admin-nav-link" href="<c:url value="${menu.url}" />" <c:if test="${activeMenus[menu.code]!=null}">aria-current="true"</c:if>>
                                            <span class="admin-nav-icon" aria-hidden="true"><i class="<c:out value="${menu.icon}" />"></i></span>
                                            <span><s:message code="menu.${menu.code}" text="${menu.code}" htmlEscape="true" /></span>
                                        </a>
                                    </li>
                                </sec:authorize>
                            </c:if>
                        </c:forEach>
                    </c:set>
                    <c:if test="${not empty fn:trim(sectionLinks)}">
                        <c:if test="${section != 'home'}">
                            <p class="admin-nav-heading" id="admin-nav-${section}"><s:message code="menu.section.${section}" /></p>
                        </c:if>
                        <ul class="admin-nav-list" <c:if test="${section != 'home'}">aria-labelledby="admin-nav-${section}"</c:if>>
                            <c:out value="${sectionLinks}" escapeXml="false" />
                        </ul>
                    </c:if>
                </c:forTokens>
            </nav>
        </div>
        <main class="admin-main">
            <tiles:insertAttribute name="body" />
        </main>
        <footer class="admin-footer">
            <p>&copy; Shopizer 2010-<%=Calendar.getInstance().get(Calendar.YEAR)%></p>
        </footer>
    </div>

    <!-- Le javascript
    ================================================== -->
    <!-- Placed at the end of the document so the pages load faster -->
    
    
    
    <script src="<c:url value="/resources/js/bootstrap/bootstrap-typeahead.js" />"></script>
     

    
     	
     	
     <script>
	
		$(document).ready(function(){
            $('.admin-menu-toggle').click(function () {
                this.setAttribute('aria-expanded', this.getAttribute('aria-expanded') !== 'true');
            });

			$("#catalogue-categories-list-link").click(function() {
				window.location='<c:url value="/admin/categories/categories.html" />';
			});
			$("#catalogue-products-categories-link").click(function() {
				window.location='<c:url value="/admin/products/product-categories.html" />';
			});
			$("#catalogue-categories-hierarchy-link").click(function() {
				window.location='<c:url value="/admin/categories/hierarchy.html" />';
			});
			$("#catalogue-categories-create-link").click(function() {
  				window.location='<c:url value="/admin/categories/createCategory.html" />';
			});
			$("#catalogue-options-list-link").click(function() {
  				window.location='<c:url value="/admin/options/options.html" />';
			});
			$("#catalogue-options-create-link").click(function() {
  				window.location='<c:url value="/admin/options/createOption.html" />';
			});
			$("#catalogue-optionsvalues-list-link").click(function() {
  				window.location='<c:url value="/admin/options/optionvalues.html" />';
			});
			$("#catalogue-optionsvalues-create-link").click(function() {
  				window.location='<c:url value="/admin/options/createOptionValue.html" />';
			});
			$("#catalogue-featured-link").click(function() {
  				window.location='<c:url value="/admin/catalogue/featured/list.html" />';
			});
			$("#catalogue-products-custom-group-link").click(function() {
  				window.location='<c:url value="/admin/products/groups/list.html" />';
			});
			$("#manufacturer-list-link").click(function() {
  				window.location='<c:url value="/admin/catalogue/manufacturer/list.html" />';
			});
			$("#manufacturer-create-link").click(function() {
  				window.location='<c:url value="/admin/catalogue/manufacturer/create.html" />';
			});
			$("#myprofile-link").click(function() {
  				window.location='<c:url value="/admin/users/displayUser.html" />';
			});
			$("#user-link").click(function() {
  				window.location='<c:url value="/admin/users/displayUser.html" />';
			});
			$("#change-password-link").click(function() {
  				window.location='<c:url value="/admin/users/password.html" />';
			});
			$("#users-link").click(function() {
  				window.location='<c:url value="/admin/users/list.html" />';
			});
			$("#create-user-link").click(function() {
  				window.location='<c:url value="/admin/users/createUser.html" />';
			});
			$("#security-permissions-link").click(function() {
  				window.location='<c:url value="/admin/user/permissions.html" />';
			});
			$("#security-groups-link").click(function() {
  				window.location='<c:url value="/admin/user/groups.html" />';
			});
			$("#customer-list-link").click(function() {
  				window.location='<c:url value="/admin/customers/list.html" />';
			});
			$("#customer-create-link").click(function() {
  				window.location='<c:url value="/admin/customers/customer.html" />';
			});
			$("#customer-options-list-link").click(function() {
  				window.location='<c:url value="/admin/customers/options/list.html" />';
			});
			$("#customer-options-create-link").click(function() {
  				window.location='<c:url value="/admin/customers/options/create.html" />';
			});
			$("#customer-options-values-list-link").click(function() {
  				window.location='<c:url value="/admin/customers/options/values/list.html" />';
			});
			$("#customer-options-values-create-link").click(function() {
  				window.location='<c:url value="/admin/customers/options/values/create.html" />';
			});
			$("#customer-options-set-link").click(function() {
  				window.location='<c:url value="/admin/customers/optionsset/list.html" />';
			});
			$("#order-list-link").click(function() {
  				window.location='<c:url value="/admin/orders/list.html" />';
			});
			$("#storeDetails-link").click(function() {
  				window.location='<c:url value="/admin/store/store.html" />';
			});
			$("#create-store-link").click(function() {
  				window.location='<c:url value="/admin/store/storeCreate.html" />';
			});
			$("#store-list-link").click(function() {
  				window.location='<c:url value="/admin/store/list.html" />';
			});
			$("#storeBranding-link").click(function() {
  				window.location='<c:url value="/admin/store/storeBranding.html" />';
			});
			$("#storeLanding-link").click(function() {
  				window.location='<c:url value="/admin/store/storeLanding.html" />';
			});
			$("#content-link").click(function() {
  				window.location='<c:url value="/admin/content/contentImages.html" />';
			});
			$("#content-images-create-link").click(function() {
  				window.location='<c:url value="/admin/content/createContentImages.html" />';
			});
			$("#content-pages-link").click(function() {
  				window.location='<c:url value="/admin/content/pages/list.html" />';
			});
			$("#content-pages-create-link").click(function() {
  				window.location='<c:url value="/admin/content/pages/create.html" />';
			});
			$("#content-boxes-link").click(function() {
  				window.location='<c:url value="/admin/content/boxes/list.html" />';
			});
			$("#content-boxes-create-link").click(function() {
  				window.location='<c:url value="/admin/content/boxes/create.html" />';
			});
			$("#content-files-link").click(function() {
  				window.location='<c:url value="/admin/content/static/contentFiles.html" />';
			});
			$("#content-images-link").click(function() {
  				window.location='<c:url value="/admin/content/contentImages.html" />';
			});
			$("#shipping-configs-link").click(function() {
  				window.location='<c:url value="/admin/shipping/shippingConfigs.html" />';
			});
			$("#shipping-methods-link").click(function() {
  				window.location='<c:url value="/admin/shipping/shippingMethods.html" />';
			});
			$("#shipping-options-link").click(function() {
  				window.location='<c:url value="/admin/shipping/shippingOptions.html" />';
			});
			$("#shipping-origin-link").click(function() {
  				window.location='<c:url value="/admin/shipping/origin/get.html" />';
			});
			$("#shipping-packages-link").click(function() {
  				window.location='<c:url value="/admin/shipping/shippingPackaging.html" />';
			});
			$("#accounts-conf-link").click(function() {
  				window.location='<c:url value="/admin/configuration/accounts.html" />';
			});
			$("#email-conf-link").click(function() {
  				window.location='<c:url value="/admin/configuration/email.html" />';
			});
			$("#system-configurations-link").click(function() {
  				window.location='<c:url value="/admin/configuration/system.html" />';
			});
			$("#taxclass-link").click(function() {
  				window.location='<c:url value="/admin/tax/taxclass/list.html" />';
			});
			$("#taxconfiguration-link").click(function() {
  				window.location='<c:url value="/admin/tax/taxconfiguration/edit.html" />';
			});
			$("#taxrates-link").click(function() {
  				window.location='<c:url value="/admin/tax/taxrates/list.html" />';
			});		

		}); 
		
		function isEmpty(val){
            return (val === undefined || val == null || val.length <= 0) ? true : false;
        }

		function checkCode(code, id, url) {
			
             if(isEmpty(code))  return ;
			
			$.ajax({
					type: 'POST',
					dataType: "json",
					url: url,
					data: "code="+ code + "&id=" + id,
					success: function(response) { 
						var msg = isc.XMLTools.selectObjects(response, "/response/statusMessage");
						var status = isc.XMLTools.selectObjects(response, "/response/status");
						
						callBackCheckCode(msg,status);

						
					},
					error: function(jqXHR,textStatus,errorThrown) { 
						alert(jqXHR + "-" + textStatus + "-" + errorThrown);
					}
					
			});
			
			
			
		}
	
</script>	
     	
         
 
 	</body>
 
 </html>
 
