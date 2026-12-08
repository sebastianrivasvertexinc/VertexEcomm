<%
response.setCharacterEncoding("UTF-8");
response.setHeader("Cache-Control","no-cache");
response.setHeader("Pragma","no-cache");
response.setDateHeader ("Expires", -1);
%>

<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
 
<%@page contentType="text/html"%>
<%@page pageEncoding="UTF-8"%>
 

<!doctype html>
  
 <%@ taglib uri="http://tiles.apache.org/tags-tiles" prefix="tiles" %>
 <%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
  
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
					<srong><c:out value="${stackError}"/></srong>
				</td>
			</tr>
		</table>

	</div>

 	</body>
 
 </html>
 
