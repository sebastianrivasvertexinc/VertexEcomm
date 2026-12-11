<%
response.setCharacterEncoding("UTF-8");
response.setHeader("Cache-Control","no-cache");
response.setHeader("Pragma","no-cache");
response.setDateHeader ("Expires", -1);
%>

<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
 
<%@page contentType="text/html"%>
<%@page pageEncoding="UTF-8"%>
 

<!doctype html>
  
 <%@ taglib prefix="c" uri="jakarta.tags.core" %>
  
 <c:set var="lang" scope="request" value="${requestScope.locale.language}"/> 
 
 
 <html>
 
 
     <head>
        	 	<meta charset="utf-8">
    			<title><s:message code="message.error" text="An error occured !"/></title>
    			<meta name="viewport" content="width=device-width, initial-scale=1.0">
                <%@ include file="/common/modernUi.jspf" %>

 	</head>
 
 	<body>
 	
	<div id="pageContainer" class="container">
	
			<table>
			<tr>
				<td><img src="<c:url value="/resources/img/icon_error.png"/>" width="50"></td>
				<td><h3><s:message code="message.error" text="An error occured with this request"/></h3></td>
			</tr>
			<tr>
				<td colspan="2">
					<c:if test="${checkoutUnavailable}">
						<p><s:message code="message.checkout.total.unavailable"
							text="We couldn't calculate your order total. Please try again from your cart."/></p>
						<a class="btn btn-primary" href="<c:url value='/shop/cart/shoppingCart.html'/>">
							<s:message code="label.checkout.back.to.cart" text="Back to cart"/>
						</a>
					</c:if>
				</td>
			</tr>
		</table>

	</div>

 	</body>
 
 </html>
 
