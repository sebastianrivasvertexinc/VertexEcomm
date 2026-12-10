
<%
    response.setCharacterEncoding( "UTF-8" );
    response.setHeader( "Cache-Control", "no-cache" );
    response.setHeader( "Pragma", "no-cache" );
    response.setDateHeader( "Expires", -1 );
%>
 <!-- Import the ECW javascript library -->
 <script src="https://ccwizard.vertexsmb.com/wizard/button.js"></script>
 <script src="https://ajax.googleapis.com/ajax/libs/jquery/1.11.0/jquery.min.js"></script>

<%@ taglib uri="jakarta.tags.core" prefix="c"%>
<%@ taglib uri="jakarta.tags.functions" prefix="fn"%>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s"%>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form"%>
<%@ taglib uri="/WEB-INF/shopizer-tags.tld" prefix="sm"%>
<%@ taglib prefix="account" tagdir="/WEB-INF/tags" %>

<%@page contentType="text/html"%>
<%@page pageEncoding="UTF-8"%>
<c:url var="editAddress" value="/shop/customer/editAddress.html"/>
<div id="main-content" class="container clearfix customer-hub customer-hub-subpage">
    <s:message code="label.customer.billingshipping" text="Billing &amp; shipping information" var="accountPageTitle" />
    <account:customerHubHeader title="${accountPageTitle}" section="billing" />
    <div class="customer-hub-panels">
				<section id="billing-address" class="customer-hub-panel customer-address-tile">
					<header class="customer-hub-panel-header">
						<h2>
							<s:message
									code="label.customer.billingaddress" text="Billing Address" />
						</h2>
						<c:if test="${not empty customer}">
							<button type="submit" form="editBillingAddress_${customer.id}" class="customer-hub-panel-action"><s:message code="label.generic.edit" text="Edit"/></button>
						</c:if>
					</header>
                    <c:if test="${savedAddress eq 'billing-address'}">
                        <div class="alert alert-success" role="status" data-address-saved><s:message code="label.customer.address.saved" text="Address saved."/></div>
                    </c:if>

					<c:if test="${not empty customer}">
					
						<form:form action="${editAddress}" method="GET" id="editBillingAddress_${customer.id}">
						<input type="hidden" name="customerId" value="${customer.id}">
						<input type="hidden" name="billingAddress" value="true"/>
						<address>
							<c:choose>
								<c:when test="${not empty customer.billing.company}">
									${customer.billing.company}<br/>
								</c:when>
								<c:otherwise>
									${customer.billing.firstName}&nbsp;${customer.billing.lastName}<br />
								</c:otherwise>
							</c:choose>


							<c:if test="${not empty customer.billing.address}"> ${customer.billing.address} <br />
							</c:if>
							
							
							<c:if test="${not empty customer.billing.city}">${customer.billing.city} <br />
							</c:if>
							<c:choose><c:when test="${not empty customer.billing.stateProvince}"><c:out value="${customer.billing.stateProvince}"/></c:when><c:otherwise><script>$.ajax({url: "<c:url value="/shop/reference/zoneName"/>",type: "GET",data: "zoneCode=${customer.billing.zone}",success: function(data){$('#billingZoneName').html(data)}})</script><span id="billingZoneName"><c:out value="${customer.billing.zone}"/></span></c:otherwise></c:choose>,
							
							<c:if test="${not empty customer.billing.country}">
							<span id="customerCountryName"><script>$.ajax({url: "<c:url value="/shop/reference/countryName"/>",type: "GET",data: "countryCode=${customer.billing.country}",success: function(data){$('#customerCountryName').html(data)}})</script></span><br/>
							</c:if>
							<c:if test="${not empty customer.billing.postalCode}"> ${customer.billing.postalCode}<br />
							</c:if>
							<c:if test="${not empty customer.billing.phone}">${customer.billing.phone}</c:if>

						
						</address>
					   </form:form>
					</c:if>
				</section>
				<section id="shipping-address" class="customer-hub-panel customer-address-tile">
					<header class="customer-hub-panel-header">
						<h2>
							<s:message
									code="label.customer.shippingaddress" text="Shipping Address" />
						</h2>
						<c:if test="${not empty customer.delivery}">
							<button type="submit" form="editShippingAddress_${customer.id}" class="customer-hub-panel-action"><s:message code="label.generic.edit" text="Edit"/></button>
						</c:if>
					</header>
                    <c:if test="${savedAddress eq 'shipping-address'}">
                        <div class="alert alert-success" role="status" data-address-saved><s:message code="label.customer.address.saved" text="Address saved."/></div>
                    </c:if>
					<c:if test="${not empty customer.delivery}">
					<form:form action="${editAddress}" id="editShippingAddress_${customer.id}">
					  <input type="hidden" name="customerId" value="${customer.id}">
						<input type="hidden" name="billingAddress" value="false"/>
						<address>
							${customer.delivery.firstName}&nbsp;${customer.delivery.lastName}
							<br />
							<c:if test="${not empty customer.delivery.company}"> ${customer.delivery.company} <br />
							</c:if>
							<c:if test="${not empty customer.delivery.address}"> ${customer.delivery.address} <br />
							</c:if>
							<c:if test="${not empty customer.delivery.city}">${customer.delivery.city} <br />
							</c:if>

							
							<c:choose><c:when test="${not empty customer.delivery.stateProvince}"><c:out value="${customer.delivery.stateProvince}"/></c:when><c:otherwise><script>$.ajax({url: "<c:url value="/shop/reference/zoneName"/>",type: "GET",data: "zoneCode=${customer.delivery.zone}",success: function(data){$('#deliveryZoneName').html(data)}})</script><span id="deliveryZoneName"><c:out value="${customer.delivery.zone}"/></span></c:otherwise></c:choose>,
							
							<c:if test="${not empty customer.delivery.country}">
							<span id="customerDeliveryName"><script>$.ajax({url: "<c:url value="/shop/reference/countryName"/>",type: "GET",data: "countryCode=${customer.delivery.country}",success: function(data){$('#customerDeliveryName').html(data)}})</script></span><br/>
							</c:if>
							<c:if test="${not empty customer.delivery.postalCode}"> ${customer.delivery.postalCode}<br />
							</c:if>
							<c:if test="${not empty customer.delivery.phone}">${customer.delivery.phone} <br/></c:if>
						
						</address>
					  </form:form>
					</c:if>
					
					<c:if test="${empty customer.delivery}">
							<form:form action="${editAddress}" id="addShippingAddress_${customer.id}">
							<input type="hidden" name="customerId" value="${customer.id}">
							<input type="hidden" name="billingAddress" value="false"/>
							<button type="submit" class="customer-hub-panel-action"><s:message code="menu.addaddress" text="Add a new address" /></button>
							</form:form>
				    </c:if>

                </section>
    </div>
    <section class="customer-hub-panel customer-hub-certificate" aria-labelledby="customer-certificate-heading">
        <div>
            <h2 id="customer-certificate-heading"><s:message code="label.customer.certificate" text="Exemption certificate"/></h2>
            <p><s:message code="label.customer.certificate.description" text="Submit a tax exemption certificate for your account."/></p>
        </div>
        <button id="wizard-btn" type="button" class="btn btn-primary" aria-haspopup="dialog" disabled>
            <s:message code="button.label.customer.certificate" text="Open certificate wizard"/>
        </button>
        <p id="customer-certificate-status" class="customer-certificate-status" role="status" hidden>
            <s:message code="label.customer.certificate.unavailable" text="The certificate wizard is temporarily unavailable."/>
        </p>
    </section>
</div>

    <script type="text/javascript">
      const savedBanner = document.querySelector('[data-address-saved]');
      if (savedBanner) {
        window.setTimeout(function() {
          const removeBanner = function() { savedBanner.remove(); };
          if (window.matchMedia('(prefers-reduced-motion: reduce)').matches || typeof savedBanner.animate !== 'function') {
            removeBanner();
          } else {
            savedBanner.animate([{opacity: 1}, {opacity: 0}],
                {duration: 300, easing: 'ease-out', fill: 'forwards'}).finished.then(removeBanner, removeBanner);
          }
        }, 5000);
      }

      // Call the ECW authentication service to obtain an access token
      $(document).ready(function() {
        const wizardButton = document.getElementById('wizard-btn');
        const wizardStatus = document.getElementById('customer-certificate-status');
        function showWizardUnavailable() {
          wizardStatus.hidden = false;
        }
        if (!window.vertex || typeof window.vertex.Wizard !== 'function') {
          showWizardUnavailable();
          return;
        }

        $.ajax({
          url: "https://tokenguard.vertexcloud.com/cached/oauth/token",
          method: "POST",
       //   headers: { 'x-partition-uuid': 'a659c8f3-dab0-4734-9d83-a18a9148866b' },
          data: {
          "audience": "verx://migration-api",
            "client_id": "JoNZH8yU87kX7E0yRmDE2S9U1Hd4SNPJ",
            "client_secret": "SpHheKxq9i6OQskK3cM0dT56--SioWf-AblH8__NYOQZcFUHVf1Tu_Xsdlgxz0kv",
            "grant_type": "client_credentials",
            "scope": "vtms-internal-api ecw-wizard-api",
          },
        }).then(function(response) {
          if (!response || !response.access_token) {
            showWizardUnavailable();
            return;
          }
          // Configure the wizard
                   new vertex.Wizard({
                     domNode: wizardButton,
                     wizardPath: 'https://ccwizard.vertexsmb.com/',
                     accessToken: response.access_token,
                     action: "CREATE",
                     clientCode: "SHOPIZER",
                     partitionUuid: "a659c8f3-dab0-4734-9d83-a18a9148866b",
                     sellerCodes: ["Vertex HQ"],
                     buyerCode:  "${customer.emailAddress}", //Enter Shopizer email address of the buyer, or username
                     overrides: [
                       {qId:2, value: "${customer.firstName}"},
                       {qId:3, value: "${customer.billing.address}"},
                       {qId:4, value: "${customer.billing.city}"},
                       {qId:5, value: "${customer.billing.stateProvince}"},
                       {qId:6, value: "${customer.billing.postalCode}"},
                       {qId:7, value: "${customer.billing.country}"},
                       {qId:19, value: "${customer.emailAddress}"},
                       {qId:22, value: "${customer.billing.phone}"}
                     ]
                   });
        wizardButton.addEventListener('click', function() {
          const frame = document.querySelector('#vertex-wizard-modal > iframe');
          if (frame) {
            frame.title = wizardButton.textContent.trim();
          }
        });
        wizardButton.disabled = false;

        // Add an event listener to get notifications when a certificate is created
        window.addEventListener("message", function(event) {
          if (event.data && event.data.type == 'createdCertificates') {
            for (var i = 0; i < event.data.data.length; i++) {
              console.log("certificateId=" + event.data.data[i].id);
              console.log("buyerCode=" + event.data.data[i].buyerCode);
            }
          }
        })
        }, showWizardUnavailable);
    });
    </script>
<!--close .container "main-content" -->
