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
<%@ taglib uri="/WEB-INF/shopizer-tags.tld" prefix="sm" %> 
 
<%@page contentType="text/html"%>
<%@page pageEncoding="UTF-8"%>
<script src="<c:url value="/resources/js/jquery.alphanumeric.pack.js" />"></script>

<script>




$(document).ready(function() {
	
	
	$('.textAttribute').alphanumeric({ichars:'&=?'});
	
	$('#attributes').on('submit',function (event) {
		$('#attributesBox').showLoading();
		$("#attributesError").hide();
		$("#attributesSuccess").hide();
		var data = $('#attributes').serialize();
		console.log('Saving attributes ' + data);
	    $.ajax({
	        url: '<c:url value="/shop/customer/attributes/save.html"/>',
	        cache: false,
	        type: 'POST',
	        data : data,
	        success: function(result) {
	            $('#attributesBox').hideLoading();
	               var response = result.response;
                   if (response.status==0) {
                        $("#attributesSuccess").show();
                   } else {
                        $("#attributesError").html(response.message);
                        $("#attributesError").show();
                   }
	        },
			error: function(jqXHR,textStatus,errorThrown) { 
					$('#attributesBox').hideLoading();
					alert('Error ' + jqXHR + "-" + textStatus + "-" + errorThrown);
			}
	    });
	    
	    event.preventDefault();
	});
});	
	
</script>


	<div id="main-content" class="container clearfix customer-hub">
		<section class="customer-hub-hero" aria-labelledby="customer-hub-title">
			<div class="customer-hub-intro">
				<c:if test="${not empty requestScope.CUSTOMER.billing.firstName}">
					<p><s:message code="label.generic.welcome" text="Welcome" />, <c:out value="${requestScope.CUSTOMER.billing.firstName}" />!</p>
				</c:if>
				<h1 id="customer-hub-title"><s:message code="label.customer.myaccount" text="My Account" /></h1>
				<a class="customer-hub-logout" href="<c:url value='/shop/customer/logout' />">
					<i class="fa fa-sign-out" aria-hidden="true"></i>
					<s:message code="button.label.logout" text="Logout" />
				</a>
			</div>
			<img class="customer-hub-illustration" src="<c:url value='/resources/img/checkout-account-bag.jpg' />"
			     width="256" height="256" alt="">
		</section>

		<nav class="customer-hub-links" aria-labelledby="customer-hub-title">
			<a class="customer-hub-link" href="<c:url value='/shop/customer/orders.html' />">
				<span class="customer-hub-icon customer-hub-icon-orders" aria-hidden="true"><i class="fa fa-shopping-cart"></i></span>
				<span class="customer-hub-label"><s:message code="label.order.recent" text="Recent orders" /></span>
				<i class="fa fa-angle-right customer-hub-arrow" aria-hidden="true"></i>
			</a>
			<a class="customer-hub-link" href="<c:url value='/shop/customer/billing.html' />">
				<span class="customer-hub-icon customer-hub-icon-address" aria-hidden="true"><i class="fa fa-map-marker"></i></span>
				<span class="customer-hub-label"><s:message code="label.customer.billingshipping" text="Billing &amp; shipping information" /></span>
				<i class="fa fa-angle-right customer-hub-arrow" aria-hidden="true"></i>
			</a>
			<a class="customer-hub-link" href="<c:url value='/shop/customer/password.html' />">
				<span class="customer-hub-icon customer-hub-icon-password" aria-hidden="true"><i class="fa fa-lock"></i></span>
				<span class="customer-hub-label"><s:message code="menu.change-password" text="Change password" /></span>
				<i class="fa fa-angle-right customer-hub-arrow" aria-hidden="true"></i>
			</a>
		</nav>

			<div class="row-fluid">

			<c:if test="${options!=null && fn:length(options)>0}">
						
						<div class="span-12 col-md-12 no-padding-left">
						<div id="attributesSuccess" class="alert alert-success" style="<c:choose><c:when test="${success!=null}">display:block;</c:when><c:otherwise>display:none;</c:otherwise></c:choose>"><s:message code="message.success" text="Request successfull"/></div>   
			            <div id="attributesError" class="alert alert-error" style="display:none;"><s:message code="message.error" text="An error occured"/></div>
						<form action="#" id="attributes">
						
						<div id="attributesBox" class="checkout-box">
								<span class="box-title">
									<p class="p-title"><s:message code="label.customer.moredetails" text="More details"/></font></p>
								</span>
						
					
							
							
							<c:forEach items="${options}" var="option" varStatus="status">
								<div class="control-group form-group"> 
			                        <label><c:out value="${option.name}"/></label>
			                        <div class="controls">	       							
											<c:choose>
												<c:when test="${option.type=='Select'}">
													<select id="<c:out value="${option.id}"/>" name="<c:out value="${option.id}"/>">
													<c:forEach items="${option.availableValues}" var="optionValue">
														<option value="${optionValue.id}" <c:if test="${option.defaultValue!=null && option.defaultValue.id==optionValue.id}"> SELECTED</c:if>>${optionValue.name}</option>
													</c:forEach>
													</select>
												</c:when>
												<c:when test="${option.type=='Radio'}">
													<c:forEach items="${option.availableValues}" var="optionValue">
														<input type="radio" id="<c:out value="${option.id}"/>" name="<c:out value="${option.id}"/>" value="<c:out value="${optionValue.id}"/>" <c:if test="${option.defaultValue!=null && option.defaultValue.id==optionValue.id}"> checked="checked" </c:if> />
														<c:out value="${optionValue.name}"/>
													</c:forEach>
												</c:when>
												<c:when test="${option.type=='Text'}">
													<input class="input-medium textAttribute form-control form-control-md form-control-50" type="text" id="<c:out value="${option.id}"/>-<c:out value="${option.availableValues[0].id}"/>" name="<c:out value="${option.id}"/>-<c:out value="${option.availableValues[0].id}"/>" class="input-large" value="<c:if test="${option.defaultValue!=null}">${option.defaultValue.name}</c:if>">
												</c:when> 
												<c:when test="${option.type=='Checkbox'}">
													<c:forEach items="${option.availableValues}" var="optionValue">
														<input type="checkbox" id="<c:out value="${option.id}"/>-<c:out value="${optionValue.id}"/>" name="<c:out value="${option.id}"/>-<c:out value="${optionValue.id}"/>" <c:if test="${option.defaultValue!=null && option.defaultValue.id==optionValue.id}"> checked="checked" </c:if>  />
														<c:out value="${optionValue.name}"/>
													</c:forEach>
												</c:when>										
												
												
											</c:choose>				       							
		                                 	<span class="help-inline"></span>
			                       
			                    </div> 
								</div>
							
							</c:forEach>
							<input id="customer" type="hidden" value="<c:out value="${requestScope.CUSTOMER.id}"/>" name="customer">
							
							<div class="form-actions">
		                 			<button type="submit" class="btn btn-large template-btn"><s:message code="button.label.submit2" text="Submit"/></button>
		           	  		 </div>
		
		
		      					
							
						</div>
						</div>
						
						</form>
						</div>
						
				</c:if>


				 <c:if test="${requestScope.CONTENT['DASHBOARD']!=null}">
			     <div class="row-fluid">	
			     	<div class="span-12 col-md-12 common-row">
			     		<c:out value="${requestScope.CONTENT['DASHBOARD']}"/>
			     	</div>
			     </div>
			     </c:if>

			</div>
		<!-- close row-fluid--> 
	</div>
	<!--close .container "main-content" -->
