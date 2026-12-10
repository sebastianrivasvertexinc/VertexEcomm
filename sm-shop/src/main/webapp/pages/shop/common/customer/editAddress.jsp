<%
    response.setCharacterEncoding( "UTF-8" );
    response.setHeader( "Cache-Control", "no-cache" );
    response.setHeader( "Pragma", "no-cache" );
    response.setDateHeader( "Expires", -1 );
%>

<%@ taglib uri="jakarta.tags.core" prefix="c"%>
<%@ taglib uri="jakarta.tags.functions" prefix="fn"%>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s"%>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form"%>
<%@ taglib uri="/WEB-INF/shopizer-tags.tld" prefix="sm"%>

<%@ taglib prefix="account" tagdir="/WEB-INF/tags" %>
<%@page contentType="text/html"%>
<%@page pageEncoding="UTF-8"%>


<!-- requires functions.jsp -->
<script src="<c:url value="/resources/js/jquery.maskedinput.min.js" />"></script>
<script src="<c:url value="/resources/js/shop-customer.js" />"></script>
<script src="<c:url value="/resources/js/address.js" />"></script>



<script type="text/javascript">

$(document).ready(function() {
	var form = $('#changeAddressForm');
	var country = $('#customer_country');
	var zones = $('#customer_zones');
	var state = $('#hidden_zones');

	form.on('input change', 'input, select', isFormValid);
	form.on('submit', isFormValid);
	getZones(country.val(), zones.attr('data-current-zone'), function() {
		if (zones.is(':visible') && !zones.attr('data-current-zone') && state.val()) {
			var region = state.val().toLowerCase();
			var match = zones.find('option').filter(function() {
				return this.value.toLowerCase() === region || this.text.toLowerCase() === region;
			}).first();
			if (match.length) {
				zones.val(match.val());
			} else {
				zones.prepend(new Option(state.val(), '', true, true));
			}
		}
		isFormValid();
	});
	country.on('change', function() {
		getZones(country.val(), '', isFormValid);
	});
	isFormValid();

	var review = document.getElementById('address-review');
	if (review && typeof review.showModal === 'function') {
		openAddressReview(review);
	}
});

function openAddressReview(review) {
	review.removeAttribute('open');
	review.showModal();

	var reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
	var slide = !reducedMotion.matches && typeof review.animate === 'function'
		? review.animate([{ transform: 'translateX(100vw)' }, { transform: 'translateX(0)' }],
			{ duration: 240, easing: 'ease-out', fill: 'both' })
		: null;
	var closing = false;

	function dismiss(onClose) {
		if (closing) {
			return;
		}
		closing = true;

		function finish() {
			review.close();
			onClose();
		}

		if (slide && !reducedMotion.matches) {
			slide.reverse();
			slide.finished.then(finish, finish);
		} else {
			finish();
		}
	}

	function returnToEdit(event) {
		event.preventDefault();
		dismiss(function() { document.getElementById('address').focus(); });
	}

	review.querySelector('[data-edit-address]').addEventListener('click', returnToEdit);
	review.addEventListener('cancel', returnToEdit);
	review.addEventListener('submit', function(event) {
		if (!review.open) {
			return;
		}
		if (closing) {
			event.preventDefault();
		} else if (event.submitter && event.submitter.name === 'confirmed') {
			event.preventDefault();
			var choiceForm = event.target;
			var choice = event.submitter;
			dismiss(function() { choiceForm.requestSubmit(choice); });
		}
	});
}

function isFormValid() {
	var msg = isCustomerFormValid($('#changeAddressForm'));
	$('#submitAddress').prop('disabled', msg !== null);
	$('#formError').text(msg || '').toggle(msg !== null);
	$('#address-region-label').attr('for', $('#customer_zones').is(':visible') ? 'customer_zones' : 'hidden_zones');
	return msg === null;
}

</script>

<c:url var="updateAddress" value="/shop/customer/updateAddress.html"/>
<div id="main-content" class="container clearfix customer-hub customer-hub-subpage">
    <c:choose>
        <c:when test="${address.billingAddress}">
            <s:message code="label.customer.edit.billingaddress" text="Edit Billing Address" var="accountPageTitle" />
        </c:when>
        <c:otherwise>
            <s:message code="label.customer.edit.shippinginformation" text="Edit Shipping Address" var="accountPageTitle" />
        </c:otherwise>
    </c:choose>
    <account:customerHubHeader title="${accountPageTitle}" section="billing" />
    <c:if test="${not empty suggestedAddress}">
        <c:set var="enteredParts" value="${[fn:trim(address.address), fn:trim(address.city), fn:trim(originalAddressRegion), fn:trim(address.postalCode)]}"/>
        <c:set var="suggestedParts" value="${[fn:trim(suggestedAddress.address), fn:trim(suggestedAddress.city), fn:trim(suggestedAddressRegion), fn:trim(suggestedAddress.postalCode)]}"/>
        <dialog id="address-review" class="customer-address-review" aria-labelledby="address-review-title"
                aria-describedby="address-review-description" open>
            <h2 id="address-review-title" tabindex="-1" autofocus><s:message code="label.customer.address.review" text="Confirm your address"/></h2>
            <p id="address-review-description">
                <s:message code="label.customer.address.review.description" text="Choose which address to save."/>
                <c:if test="${enteredParts ne suggestedParts}">
                    <s:message code="label.customer.address.review.highlighted" text="Vertex’s changes are highlighted."/>
                </c:if>
            </p>
            <div class="customer-address-options">
                <c:forEach items="address,suggestedAddress" var="addressOption">
                    <c:set var="isSuggested" value="${addressOption eq 'suggestedAddress'}"/>
                    <c:set var="reviewAddress" value="${isSuggested ? suggestedAddress : address}"/>
                    <form:form action="${updateAddress}" method="POST" modelAttribute="${addressOption}"
                               id="review-${addressOption}" cssClass="customer-address-option">
                        <input type="hidden" name="billingAddress" value="${reviewAddress.billingAddress}">
                        <c:forEach items="firstName,lastName,company,address,city,country,zone,stateProvince,postalCode,phone" var="field">
                            <form:hidden path="${field}" id="review-${addressOption}-${field}" htmlEscape="true"/>
                        </c:forEach>
                        <h3>
                            <c:choose>
                                <c:when test="${isSuggested}"><s:message code="label.customer.address.suggested" text="Vertex suggestion"/></c:when>
                                <c:otherwise><s:message code="label.customer.address.entered" text="As entered"/></c:otherwise>
                            </c:choose>
                        </h3>
                        <address>
                            <c:forEach items="${isSuggested ? suggestedParts : enteredParts}" var="part" varStatus="position">
                                <c:choose>
                                    <c:when test="${isSuggested and part ne enteredParts[position.index]}"><mark class="customer-address-change"><span class="sr-only"><s:message code="label.customer.address.review.updated" text="Updated"/> </span><c:out value="${part}"/></mark></c:when>
                                    <c:otherwise><c:out value="${part}"/></c:otherwise>
                                </c:choose><c:if test="${position.index eq 1}">,</c:if>
                                <c:if test="${position.first or position.last}"><br></c:if>
                            </c:forEach>
                            <c:out value="${reviewAddressCountry}"/>
                        </address>
                        <c:choose>
                            <c:when test="${isSuggested}">
                                <button type="submit" name="confirmed" value="true" class="btn btn-primary"><s:message code="button.label.address.suggested" text="Use Vertex suggestion"/></button>
                            </c:when>
                            <c:otherwise>
                                <button type="submit" name="confirmed" value="true" class="btn customer-address-secondary"><s:message code="button.label.address.entered" text="Use as entered"/></button>
                            </c:otherwise>
                        </c:choose>
                    </form:form>
                </c:forEach>
            </div>
            <a class="customer-address-review-edit" href="#address" data-edit-address><s:message code="button.label.address.edit" text="Edit address"/></a>
        </dialog>
    </c:if>
    <section class="customer-hub-panel customer-hub-form">
					<div id="formError"  class="alert alert-warning" style="display:none;"></div>
					<form:form method="POST" id="changeAddressForm" modelAttribute="address" action="${updateAddress}">
				         <input type="hidden" name="billingAddress" value="${address.billingAddress}">
				       
						<form:errors id="address.error" path="*" cssClass="alert alert-error" element="div" />
					
				        <div class="control-group form-group">
	                        <label for="firstName"><s:message code="label.customer.firstname" text="First Name"/></label>
		                        <div class="controls">
		                        		<s:message code="NotEmpty.customer.firstName" text="First name is required" var="msgFirstName"/>
		                        		<form:input  cssClass="input-large required form-control form-control-md"  maxlength="64"  path="firstName" title="${msgFirstName}"/>
		                                <span class="help-inline"><form:errors path="firstName" cssClass="error" /></span>
		                        </div>
		                </div>
		                <div class="control-group form-group">
	                        <label for="lastName"><s:message code="label.customer.lastname" text="Last Name"/></label>
		                        <div class="controls">
		                                <s:message code="NotEmpty.customer.lastName" text="Last name is required" var="msgLastName"/>
		                        		<form:input  cssClass="input-large required form-control form-control-md"  maxlength="64"  path="lastName" title="${msgLastName}"/>
		                                <span class="help-inline"><form:errors path="lastName" cssClass="error" /></span>
		                        </div>
		                </div>

					   <div class="control-group form-group">
						<label for="company"><s:message code="label.customer.companyname" text="Company"/></label>
						<div class="controls">
		              		
		              		<form:input  cssClass="input-large form-control form-control-md"  maxlength="100" path="company"/>	
			            </div>
			            </div>

						<div class="control-group form-group">
                            <label for="address"><s:message code="label.customer.streetaddress" text="Street Address"/></label>
			            <div class="controls">
			            	
			            	<s:message code="NotEmpty.customer.address2" text="Address is required" var="msgAddress"/>
				 			<form:input  cssClass="input-large required form-control form-control-md"  maxlength="256"  path="address" title="${msgAddress}"/>		 				
			            </div>
			            </div>
			            
			            <div class="control-group form-group">
                            <label for="city"><s:message code="label.customer.city" text="City"/></label>
			            <div class="controls">
			            	
			            	<s:message code="NotEmpty.customer.city" text="City is required" var="msgCity"/>
				 			<form:input  cssClass="input-large required form-control form-control-md"  maxlength="100" path="city" title="${msgCity}"/>
			            </div>
		            	</div>
		            
 	 		            <div class="control-group form-group">
	                        <label for="customer_country"><s:message code="label.customer.country" text="Country"/></label>
	                        <div class="controls"> 				       							
	       							<form:select cssClass="billing-country-list form-control form-control-lg" path="country" id="customer_country">
		  								<form:options items="${countries}" itemValue="isoCode" itemLabel="name"/>
	       							</form:select>
                                 	<span class="help-inline"><form:errors path="country" cssClass="error" /></span>
	                        </div>  
	                    </div> 
	                 
	                    <div class="control-group form-group"> 
	                        <label id="address-region-label" for="customer_zones"><s:message code="label.customer.zone" text="State / Province"/></label>
	                        <div class="controls">		       							
                                <form:select cssClass="billing-zone-list form-control form-control-lg" path="zone" id="customer_zones" data-current-zone="${fn:escapeXml(address.zone)}"/>
	       							<s:message code="NotEmpty.customer.stateProvince" text="State / Province is required" var="msgStateProvince"/>
                      				<form:input  class="input-large required form-control form-control-md" id="hidden_zones" maxlength="100"  name="stateProvince" path="stateProvince" title="${msgStateProvince}" />		       							
                                 	<span class="help-inline"><form:errors path="zone" cssClass="error" /></span>
	                        </div>
	                    </div>  
	                  
	                  <div class="control-group form-group">
                            <label for="billingPostalCode"><s:message code="label.generic.postalcode" text="Postal code"/></label>
	                    <div class="controls">
			 				<s:message code="NotEmpty.customer.billing.postalCode" text="Postal code is required" var="msgPostalCode"/>
			 				<form:input id="billingPostalCode" cssClass="input-large required customer-postalCode form-control form-control-md" maxlength="20"  path="postalCode" title="${msgPostalCode}"/>
			 				<span class="help-inline"><form:errors path="postalCode" cssClass="error" /></span>
			            </div>	     
		            </div>
	                  
	                   <div class="control-group form-group">
	                        <label for="phone"><s:message code="label.customer.telephone" text="Phone"/></label>
	                        <div class="controls">
	                        			<s:message code="NotEmpty.customer.billing.phone" text="Phone number is required" var="msgPhone"/>
	                                    <form:input cssClass="input-large required customer-phone form-control form-control-md"  maxlength="32" path="phone" title="${msgPhone}"/>
	                                    <span class="help-inline"><form:errors path="phone" cssClass="error" /></span>
	                        </div>
	                  </div>
	                  
	               

					 <div class="form-actions customer-address-actions">
							<button id="submitAddress" class="btn btn-primary" type="submit"><s:message code="button.label.submit" text="Save"/></button>
					  </div>



      					
				</form:form>
    </section>
</div>
