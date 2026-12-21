<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="/WEB-INF/shopizer-tags.tld" prefix="sm" %> 
<%@ page session="false" %>				
				

<link href="<c:url value="/resources/css/bootstrap/css/datepicker.css" />" rel="stylesheet"></link>
<script src="<c:url value="/resources/js/bootstrap/bootstrap-datepicker.js" />"></script>
<script src="<c:url value="/resources/js/jquery.formatCurrency-1.4.0.js" />"></script>
<script src="<c:url value="/resources/js/jquery.alphanumeric.pack.js" />"></script>
<script src="<c:url value="/resources/js/json2.js" />"></script>
<script src="<c:url value="/resources/js/adminFunctions.js" />"></script>

<script src="<c:url value="/resources/js/jquery.showLoading.min.js" />"></script>
<link href="<c:url value="/resources/css/showLoading.css" />" rel="stylesheet">	

<script>

function displayErrorMessage(message) {
	
}


function getZones(listDiv, textDiv, countryCode, defaultValue){
	$.ajax({
	  type: 'POST',
	  url: '<c:url value="/shop/reference/provinces.html"/>',
	  data: 'countryCode=' + countryCode + '&lang=${requestScope.LANGUAGE.code}',
	  dataType: 'json',
	  success: function(response){
			var status = response.response.status;
			var data = response.response.data;
			//console.log(status);
			if((status==0 || status ==9999) && data) {
				//console.log(data);
				if(data && data.length>0) {
					$(listDiv).show();  
					$(textDiv).hide();
					$(listDiv).addItems(listDiv, data, defaultValue);		
				} else {
					$(listDiv).hide();             
					$(textDiv).show();
					if(defaultValue!=null || defaultValue !='') {
						$(textDiv).val(defaultValue);
					}
				}
			} else {
				$(listDiv).hide();             
				$(textDiv).show();
			}
	  },
	    error: function(xhr, textStatus, errorThrown) {
	  	alert('error ' + errorThrown);
	  	$('.sm').hideLoading();
	  }

	});
	
}


$.fn.addItems = function(div, data, defaultValue) {
	//console.log('Populating div ' + div + ' defaultValue ' + defaultValue);
	var selector = div + ' > option';
	var defaultExist = false;
    $(selector).remove();
        return this.each(function() {
            var list = this;
            $.each(data, function(index, itemData) {
            	//console.log(itemData.code + ' ' + defaultValue);
            	if(itemData.code==defaultValue) {
            		defaultExist = true;
            	}
                var option = new Option(itemData.name, itemData.code);
                list.add(option);
            });
            if(defaultExist && (defaultValue!=null && defaultValue!='')) {
           	 	$(div).val(defaultValue);
            }
     });
};

function listTransactions(orderId){

	$.ajax({
		  type: 'GET',
		  url: '<c:url value="/admin/orders/listTransactions.html"/>?id=' + orderId,
		  dataType: 'json',
		  success: function(response){
				var status = response.response.status;
				var data = response.response.data;
				console.log(status);
				if((status==0 || status ==9999) && data) {
					//console.log(data);
					bootstrap.Modal.getOrCreateInstance('#transactionsModal').show();
					var transactions = data;
					//console.log(transactions);
					for(i=0;i<transactions.length;i++) {
						var tr = '<tr><td>' + transactions[i].transactionId + '</td><td>' + transactions[i].transactionDate + '</td><td>' + transactions[i].transactionType + '</td><td>' + transactions[i].transactionAmount + '</td><td>' + JSON.stringify(transactions[i].transactionDetails) + '</td>';
						$('#transactionList').append(tr);
					}
				} 
		  },
		    error: function(xhr, textStatus, errorThrown) {
		  	alert('error ' + errorThrown);
		  	$('.sm').hideLoading();
		  }
	
	});
}

function sendInvoice(orderId){

	$.ajax({
		  type: 'GET',
		  url: '<c:url value="/admin/orders/sendInvoice.html"/>?id=' + orderId,
		  dataType: 'json',
		  success: function(response){
				var status = response.response.status;
				var data = response.response.data;
				//console.log(status);
				if(status==0 || status ==9999) {
					$(".alert-success").show();
				} else {
					$(".alert-error").show();
				}
				$('.sm').hideLoading();
		  },
		    error: function(xhr, textStatus, errorThrown) {
		  	alert('error ' + errorThrown);
		  	$('.sm').hideLoading();
		  }
	
	});
}

function updateStatus(orderId){

	$.ajax({
		  type: 'GET',
		  url: '<c:url value="/admin/orders/updateStatus.html"/>?id=' + orderId,
		  dataType: 'json',
		  success: function(response){
				var status = response.response.status;
				var data = response.response.data;
				//console.log(status);
				if(status==0 || status ==9999) {
					$(".alert-success").show();
				} else {
					$(".alert-error").show();
				}
				$('.sm').hideLoading();
		  },
		    error: function(xhr, textStatus, errorThrown) {
		  	alert('error ' + errorThrown);
		  	$('.sm').hideLoading();
		  }
	
	});
}

function resetMessages() {
	$(".alert-error").hide();
	$(".alert-success").hide();
}


function sendDownloadEmail(orderId){

	$.ajax({
		  type: 'GET',
		  url: '<c:url value="/admin/orders/sendDownloadEmail.html"/>?id=' + orderId,
		  dataType: 'json',
		  success: function(response){
				var status = response.response.status;
				var data = response.response.data;
				//console.log(status);
				if(status==0 || status ==9999) {
					$(".alert-success").show();
				} else {
					$(".alert-error").show();
				}
				$('.sm').hideLoading();
		  },
		    error: function(xhr, textStatus, errorThrown) {
		  	alert('error ' + errorThrown);
		  	$('.sm').hideLoading();
		  }
	
	});
}

function captureOrder(orderId){
	$.ajax({
		  type: 'POST',
		  url: '<c:url value="/admin/orders/captureOrder.html"/>?id=' + orderId,
		  dataType: 'json',
		  success: function(response){
				var status = response.response.status;
				var data = response.response.data;
				//console.log(status);
				if(status==0 || status ==9999) {
					$(".alert-success").show();
					window.location='<c:url value="/admin/orders/editOrder.html" />?id=' + orderId;
				} else {
					$(".alert-error").show();
				}
				$('.sm').hideLoading();
				$('#captureAction').removeClass('disabled');
		  },
		    error: function(xhr, textStatus, errorThrown) {
		  	alert('error ' + errorThrown);
		  	$('.sm').hideLoading();
		  }
	
	});
}

	$(document).ready(function(){ 
	
		$("#refundAction").click(function() {
			resetMessages();
			bootstrap.Modal.getOrCreateInstance('#refundModal').show();
		}); 
		
		$("#transactionsAction").click(function() {
			resetMessages();
			listTransactions('<c:out value="${order.order.id}"/>');
		});
		
		$("#sendInvoiceAction").click(function() {
			resetMessages();
			$('.sm').showLoading();
			sendInvoice('<c:out value="${order.order.id}"/>');
		});
		
		$("#updateStatusAction").click(function() {
			resetMessages();
			$('.sm').showLoading();
			updateStatus('<c:out value="${order.order.id}"/>');
		});
		
		$("#updateDownloadsAction").click(function() {
			resetMessages();
			$('.sm').showLoading();
			sendDownloadEmail('<c:out value="${order.order.id}"/>');
		});
		
		$("#captureAction").click(function() {
			resetMessages();
			$('#captureAction').addClass('disabled');
			$('.sm').showLoading();
			captureOrder('<c:out value="${order.order.id}"/>');
		});
		
		$(".close-modal").click(function() {
			 location.href="<c:url value="/admin/orders/editOrder.html" />?id=<c:out value="${order.order.id}"/>";
		}); 
		
		$(".billing-country-list").change(function() {
			getZones('#billingZoneList','#billingZoneText',$(this).val(),'<c:out value="${order.billing.zone.code}" />');
	    })
		
		
		<c:if test="${order.billing.state!=null && order.billing.state!=''}">
			$('#billingZoneList').hide();          
			$('#billingZoneText').show(); 
			$('#billingZoneText').val('<c:out value="${order.billing.state}"/>');
		</c:if>

		<c:if test="${order.billing.state==null || order.billing.state==''}"> 
			$('#billingZoneList').show();           
			$('#billingZoneText').hide();
			getZones('#billingZoneList','#billingZoneText','<c:out value="${order.billing.country.isoCode}" />','<c:out value="${order.billing.zone.code}" />'); 
		</c:if>
		
		<c:if test="${order.delivery.state!=null && order.delivery.state!=''}">  
			$('#shippingZoneList').hide();  
			$('#shippingZoneText').show(); 
			$('#shippingZoneText').val('<c:out value="${order.delivery.state}"/>');
		</c:if>
		<c:if test="${order.delivery.state==null || order.delivery.state==''}">
			$('#shippingZoneList').show();			
			$('#shippingZoneText').hide();
			getZones('#shippingZoneList','#shippingZoneText','<c:out value="${order.delivery.country.isoCode}" />','<c:out value="${order.delivery.zone.code}" />');
		</c:if>
		
		
		
	}); 


    $(function() {

        $("#refund").submit(function() {
        	$('#refundButton').addClass('disabled');
 			$('#refundModal').showLoading();
            var data = $(this).serializeObject();
            $.ajax({
                'type': 'POST',
                'url': "<c:url value="/admin/orders/refundOrder.html"/>",
                'contentType': 'application/json',
                'data': JSON.stringify(data),
                'dataType': 'json',
                'success': function(result) {
                   $('#refundModal').hideLoading();
                   var response = result.response;
                   var status = response.status;
                   if(status==0 || status ==9999) {
                	    //window.location='<c:url value="/admin/orders/editOrder.html" />?id=<c:out value="${order.order.id}" />';
                        $(".alert-success-modal").show();
                        //$(".close-modal").show();
                   } else { 
                        $(".alert-error-modal").html(response.statusMessage);
                        $(".alert-error-modal").show();
                   }
                   $('#refundButton').removeClass('disabled');
                }
            });
 
            return false;
        });
    });
 
    $.fn.serializeObject = function() {
        var o = {};
        var a = this.serializeArray();
        $.each(a, function() {
            if (o[this.name]) {
                if (!o[this.name].push) {
                    o[this.name] = [o[this.name]];
                }
                o[this.name].push(this.value || '');
            } else {
                o[this.name] = this.value || '';
            }
        });
        return o;
    };
</script>

<div class="tabbable">

		<jsp:include page="/common/adminTabs.jsp" />
					
		<div class="tab-content">

  		<div class="tab-pane active" id="order-section">

		<div class="sm-ui-component">	


		<h3>
			<div class="control-group">
                      <div class="controls">
                     		 <s:message code="label.order.id2" text="Order ID"/> 
                     		 <c:out value="${order.order.id}" /> - <span class="lead"><s:message code="label.order.${order.order.status.value}" text="${order.order.status.value}" /></span>
                     		 <br>
                       </div>       
                  </div>
           </h3>
           <c:set var="transactionRouting" value="${order.order.oseriesRouting}" />
           <c:if test="${not empty order.order.oseriesTaxpayerCode or not empty transactionRouting}">
               <section class="card card-body mb-3" aria-label="O Series transaction">
                   <p class="mb-1">O Series taxpayer <strong><c:out value="${order.order.oseriesTaxpayerCode}" /></strong>
                       <c:if test="${not empty transactionRouting and not empty transactionRouting.taxpayerName()}">
                           &middot; <c:out value="${transactionRouting.taxpayerName()}" />
                       </c:if>
                   </p>
                   <c:if test="${not empty transactionRouting}">
                       <c:if test="${transactionRouting.businessIndicator() ne null}">
                           <p class="mb-1">Business customer &middot; ${transactionRouting.businessIndicator() ? 'Yes' : 'No'}</p>
                       </c:if>
                       <details>
                           <summary>Transaction addresses</summary>
                           <dl class="row mt-2 mb-0">
                               <dt class="col-sm-4">Administrative origin</dt>
                               <dd class="col-sm-8"><c:out value="${empty transactionRouting.administrativeOrigin() ? 'No address sent' : transactionRouting.administrativeOrigin().display()}" /></dd>
                               <dt class="col-sm-4">Physical origin</dt>
                               <dd class="col-sm-8"><c:out value="${empty transactionRouting.physicalOrigin() ? 'No address sent' : transactionRouting.physicalOrigin().display()}" /></dd>
                               <dt class="col-sm-4">Administrative destination</dt>
                               <dd class="col-sm-8"><c:out value="${empty transactionRouting.administrativeDestination() ? 'No address sent' : transactionRouting.administrativeDestination().display()}" /></dd>
                               <dt class="col-sm-4">Destination</dt>
                               <dd class="col-sm-8"><c:out value="${empty transactionRouting.destination() ? 'No address sent' : transactionRouting.destination().display()}" /></dd>
                           </dl>
                       </details>
                   </c:if>
               </section>
           </c:if>
		<br/>
		    <div class="btn-group" style="z-index:400000;">
                    <button class="btn btn-info dropdown-toggle" data-bs-toggle="dropdown"><s:message code="label.generic.moreoptions" text="More options"/> ... <span class="caret"></span></button>
                     <ul class="dropdown-menu">
				    	<li><a id="transactionsAction" href="#"><s:message code="label.order.transactions" text="Transactions list"/></a></li>
				    	<li><a id="sendInvoiceAction" href="#"><s:message code="label.order.sendinvoice" text="Send email invoice"/></a></li>
				    	<li><a id="updateStatusAction" href="#"><s:message code="label.order.updatestatus" text="Send order status email"/></a></li>
				    	<li>
				    		<c:if test="${downloads!=null}">
								<a id="updateDownloadsAction" href="#"><s:message code="label.order.downloademail" text="Send download email"/></a>
							</c:if>
				    	</li>
				    	
				    	<!--<li><a href="<c:url value="/admin/orders/printInvoice.html?id=${order.id}" />"><s:message code="label.order.printinvoice" text="Print invoice"/></a></li>-->
				    	<!-- available soon <li><a href="<c:url value="/admin/orders/printShippingLabel.html?id=${order.id}" />"><s:message code="label.order.packing" text="Print packing slip"/></a></li>-->
				    	<li>
				    		<c:if test="${customer!=null}">
								<a href="<c:url value="/admin/customers/customer.html?id=${customer.id}"/>"><s:message code="label.order.editcustomer" text="Edit customer"/></a>
							</c:if>
						</li>
                     </ul>
                	&nbsp;
                	<c:if test="${order.order.total>0}">
	            	<c:if test="${capturableTransaction!=null}">
	            		 <a id="captureAction" class="btn btn-primary btn-block" href="#"><s:message code="label.order.capture" text="Capture transaction"/></a>
	            	</c:if>
	            	<c:if test="${refundableTransaction!=null}">
	            		 <a id="refundAction" class="btn btn-danger btn-block" href="#"><s:message code="label.order.refund" text="Apply refund"/></a>
	            	</c:if>  
	            	</c:if>       
                     
              </div><!-- /btn-group -->
			  <br/>
 	       	 	
        <c:if test="${not empty hrInvoiceId}">
            <c:url var="hrPaymentUrl" value="/admin/orders/croatia-payment.html"/>
            <form method="post" action="${hrPaymentUrl}" class="well" id="hr-order-payment">
                <h4>Croatia payment reporting &middot; Sandbox</h4>
                <input type="hidden" name="id" value="${order.order.id}">
                <input type="hidden" name="invoiceId" value="${hrInvoiceId}">
                <input type="hidden" name="token" value="${hrPaymentToken}">
                <c:if test="${not empty hrPaymentWarning}">
                    <p class="alert alert-warning"><c:out value="${hrPaymentWarning}"/></p>
                </c:if>
                <c:choose>
                    <c:when test="${not empty hrPayment}">
                        <p><strong>Paid in full</strong> &middot; EUR <c:out value="${hrPayment.amount}"/> &middot; <c:out value="${hrPayment.paidDate}"/></p>
                        <p>Payment report attempt <c:out value="${hrPayment.attemptCount}"/> of 3</p>
                        <c:forEach items="${hrPayment.timestampFailures}" var="failedId">
                            <p>Previous report rejected for timestamp error 335 &middot; <c:out value="${failedId}"/></p>
                        </c:forEach>
                        <c:choose>
                            <c:when test="${empty hrPayment.paymentMessageId}">
                                <p>Submission unconfirmed. Check the Vertex test outbox before taking further action.</p>
                            </c:when>
                            <c:otherwise>
                                <p role="status" aria-live="polite">
                                    <c:choose>
                                        <c:when test="${not hrPayment.terminal}">
                                            <strong>Processing</strong> &middot; Waiting for the payment acknowledgement
                                        </c:when>
                                        <c:otherwise>
                                            <c:out value="${hrPayment.transportStatus}"/> &middot; <c:out value="${hrPayment.acknowledgement}"/>
                                        </c:otherwise>
                                    </c:choose>
                                </p>
                                <dl>
                                    <dt>Payment message ID</dt><dd><c:out value="${hrPayment.paymentMessageId}"/></dd>
                                    <c:if test="${not empty hrPayment.reportingId}">
                                        <dt>Reporting ID</dt><dd><c:out value="${hrPayment.reportingId}"/></dd>
                                    </c:if>
                                    <c:if test="${not empty hrPayment.requestId}">
                                        <dt>Request ID</dt><dd><c:out value="${hrPayment.requestId}"/></dd>
                                    </c:if>
                                </dl>
                                <c:if test="${hrPayment.terminal and hrPayment.retryLimitReached and empty hrPayment.reportingId and empty hrPayment.requestId}">
                                    <p>Attempt limit reached. Check the Vertex TEST outbox before taking further action.</p>
                                </c:if>
                                <c:if test="${hrCanRetry}">
                                    <p>Vertex rejected the submission timestamp (335). Retry the report using the original payment date and amount.</p>
                                    <input type="hidden" name="failedPaymentId" value="${hrPayment.paymentMessageId}">
                                    <button class="btn btn-primary" type="submit" name="action" value="retry">Retry payment report</button>
                                </c:if>
                                <c:if test="${not hrPayment.terminal}">
                                    <button class="btn" type="submit" name="action" value="refresh">Check acknowledgement</button>
                                    <script>
                                    (function () {
                                        const form = document.getElementById('hr-order-payment');
                                        let remaining = 18;
                                        async function checkPayment() {
                                            const data = new URLSearchParams(new FormData(form));
                                            data.set('action', 'poll');
                                            data.set('displayedMessageId', '${hrPayment.paymentMessageId}');
                                            try {
                                                const result = await fetch(form.getAttribute('action'), {method: 'POST', body: data, redirect: 'error'});
                                                if (result.status === 204) {
                                                    // Leave unsaved edits in the main order form intact.
                                                    if (document.querySelector('form[data-edited]')) return;
                                                    window.location.replace('<c:url value="/admin/orders/editOrder.html"/>?id=${order.order.id}');
                                                } else if (result.status === 409) {
                                                    form.querySelector('[role="status"]').textContent =
                                                        'Payment report could not be matched to this invoice. Check the Vertex test outbox.';
                                                } else if ((result.status === 202 || result.status === 503) && --remaining > 0) {
                                                    setTimeout(checkPayment, 5000);
                                                }
                                            } catch (error) {
                                                if (--remaining > 0) setTimeout(checkPayment, 5000);
                                            }
                                        }
                                        document.addEventListener('input', event => {
                                            if (event.target.form) event.target.form.dataset.edited = 'true';
                                        });
                                        setTimeout(checkPayment, 5000);
                                    })();
                                    </script>
                                </c:if>
                            </c:otherwise>
                        </c:choose>
                    </c:when>
                    <c:when test="${hrCanPay}">
                        <p><strong>Awaiting payment</strong></p>
                        <p>Record a simulated full payment today for this fiscalised invoice. No funds will move.</p>
                        <button class="btn btn-primary" type="submit" name="action" value="paid">Mark paid and report to sandbox</button>
                    </c:when>
                    <c:otherwise>Payment reporting unavailable for this order.</c:otherwise>
                </c:choose>
                <c:if test="${hrCanRetry or (empty hrPayment and hrCanPay)}">
                        <script>
                            document.getElementById('hr-order-payment').addEventListener('submit', function (event) {
                                const button = this.querySelector('button[name="action"]');
                                if (button.hasAttribute('aria-busy')) {
                                    event.preventDefault();
                                    return;
                                }
                                button.setAttribute('aria-busy', 'true');
                                button.textContent = 'Processing';
                            });
                        </script>
                </c:if>
            </form>
        </c:if>
	     <c:url var="orderSave" value="/admin/orders/save.html"/>
         <form:form method="POST" enctype="multipart/form-data" modelAttribute="order" action="${orderSave}">
	   
                <form:errors path="*" cssClass="alert alert-error" element="div" />
	                <div id="store.success" class="alert alert-success" style="<c:choose><c:when test="${success!=null}">display:block;</c:when><c:otherwise>display:none;</c:otherwise></c:choose>"><s:message code="message.success" text="Request successfull"/></div>   
	                <div id="store.error" class="alert alert-error" style="display:none;"><s:message code="message.error" text="An error occured"/></div>
		
		  			<form:hidden path="order.id" />
		  			<form:hidden path="order.customerId" />
 			
		<div class="admin-order-addresses">
 		
			<section>
			
			<h2> <s:message code="label.customer.billinginformation" text="Billing information"/> </h2>
			<address>			        

				<label><s:message code="label.customer.firstname" text="First Name"/></label>
	            <div class="controls">
	            		
			 				<form:input id="customerFirstName" cssClass="input-large highlight" path="order.billing.firstName"/>
			 				<span class="help-inline">
			 				<form:errors path="order.billing.firstName" cssClass="error" /></span>
	            </div>
	            
	            <label><s:message code="label.customer.lastname" text="Last Name"/></label>
	            <div class="controls">
		 					<form:input id="customerLastName" cssClass="input-large highlight" path="order.billing.lastName"/>
		 					<span class="help-inline"><form:errors path="order.billing.lastName" cssClass="error" /></span>
	            </div>
	            
	            
	            		<label><s:message code="label.customer.billing.streetaddress" text="Billing address"/></label>
			            <div class="controls">
				 				<form:input id="billingAdress" cssClass="input-large highlight" path="order.billing.address"/>
				 				<span class="help-inline"><form:errors path="order.billing.address" cssClass="error" /></span>
			            </div>
			            <label><s:message code="label.customer.billing.city" text="Billing city"/></label>
			            <div class="controls">
				 				<form:input id="billingCity" cssClass="input-large highlight" path="order.billing.city"/>
				 				<span class="help-inline"><form:errors path="order.billing.city" cssClass="error" /></span>
			            </div>
			            
			            <div class="control-group"> 
	                        <label><s:message code="label.customer.billing.zone" text="State / Province"/></label>
	                        <div class="controls">		       							
	       							<form:select id="billingZoneList" cssClass="billing-zone-list" path="order.billing.zone.code"/>
                      				<form:input  class="input-large highlight" id="billingZoneText" maxlength="100"  name="billingZoneText" path="order.billing.state" /> 				       							
                                 	<span class="help-inline"><form:errors path="order.billing.zone.code" cssClass="error" /></span>
	                        </div>
	                    </div> 
			            
			            <label><s:message code="label.customer.billing.country" text="Country"/></label>
			            <div class="controls">
				 				<form:select cssClass="billing-country-list" path="order.billing.country.isoCode">
					  					<form:options items="${countries}" itemValue="isoCode" itemLabel="name"/>
				       			</form:select>
			            </div>
			            <label><s:message code="label.customer.billing.postalcode" text="Billing postal code"/></label>
			            <div class="controls">
				 				<form:input id="billingPostalCode" cssClass="input-large highlight" path="order.billing.postalCode"/>
				 				<span class="help-inline"><form:errors path="order.billing.postalCode" cssClass="error" /></span>
			            </div>
			            <label><s:message code="label.customer.telephone" text="Customer phone"/></label>
			            <div class="controls">
				 				<form:input id="phoneNumber" cssClass="input-large highlight" path="order.billing.telephone"/>
				 				<span class="help-inline"><form:errors path="order.billing.telephone" cssClass="error" /></span>
			            </div>		
			    </address>

	            
	           <label><s:message code="label.customer.email" text="Email"/></label>
	            <div class="controls">
		 				<form:input id="customerEmailAddress" cssClass="input-large highlight" path="order.customerEmailAddress"/>
		 				<span class="help-inline"><form:errors path="order.customerEmailAddress" cssClass="error" /></span>
	            </div>
	            
	            </section>
	            
	            <section>
	            
	            
				<h2><s:message code="label.customer.shippinginformation" text="Shipping information"/></h2>
				<address>
						<label><s:message code="label.customer.shipping.firstName" text="Shipping first name"/></label>
			            <div class="controls">
				 				<form:input  cssClass="input-large" path="order.delivery.firstName"/>				 							
			            </div>
			            <label><s:message code="label.customer.shipping.lastName" text="Shipping last name"/></label>
			            <div class="controls">
				 				<form:input  cssClass="input-large" path="order.delivery.lastName"/>				 							
			            </div>
			            <label><s:message code="label.customer.shipping.streetaddress" text="Shipping address"/></label>
			            <div class="controls">
				 				<form:input  cssClass="input-large" path="order.delivery.address"/>		 				
			            </div>
			            <label><s:message code="label.customer.shipping.city" text="Shipping city"/></label>
			            <div class="controls">
				 				<form:input  cssClass="input-large" path="order.delivery.city"/>
			            </div>

			            
			            <div class="control-group"> 
	                        <label><s:message code="label.customer.shipping.zone" text="State / Province"/></label>
	                        <div class="controls">		       							
	       							<form:select id="shippingZoneList" cssClass="shiiping-zone-list" path="order.delivery.zone.code"/>
                      				<form:input  class="input-large highlight" id="shippingZoneText" maxlength="100"  name="shippingZoneText" path="order.delivery.state" /> 				       							
                                 	<span class="help-inline"><form:errors path="order.delivery.zone.code" cssClass="error" /></span>
	                        </div>
	                    </div> 
 
			            <label><s:message code="label.customer.shipping.country" text="Country"/></label>
			            <div class="controls">
				 				<form:select cssClass="country-list" path="order.delivery.country.isoCode">
					  					<form:options items="${countries}" itemValue="isoCode" itemLabel="name"/>
				       			</form:select>
			            </div>
			            <label><s:message code="label.customer.shipping.postalcode" text="Postal code"/></label>
			            <div class="controls">
				 				<form:input  cssClass="input-large" path="order.delivery.postalCode"/>
			            </div>	            	            	            	            				
				</address>	
	            
	            
	            </section>
	            
	            </div>
	
   				<div class="span8">
				<s:message code="label.customer.order.date" text="Order date"/>			 		
			 	<div class="controls">
							<form:input  cssClass="input-large" path="datePurchased"  class="small" type="text"
							 data-date-format="<%=com.salesmanager.core.business.constants.Constants.DEFAULT_DATE_FORMAT%>" />
							  <script type="text/javascript">
                                 $('#datePurchased').datepicker();
                              </script>
		 						<span class="help-inline"><form:errors path="datePurchased" cssClass="error" /></span>
	            </div>  
	

	            <label><s:message code="label.customer.order.agreement.title" text="Terms and conditions"/>: <strong><c:out value="${order.order.customerAgreement}"/></strong></label>
	
				<br/><br/>
	            <label><s:message code="label.order.paymentmode" text="Payment mode"/></label>
	            <div class="controls">
		 			 <strong><c:out value="${order.order.paymentType}"/> - <c:out value="${order.order.paymentModuleCode}"/></strong>
		 			 <c:if test="${order.order.paymentType=='CREDITCARD' && order.order.creditCard!=null}">
		 			 	<br/><c:out value="${order.order.creditCard.cardType}"/> - <c:out value="${order.order.creditCard.ccNumber}"/>
		 			 </c:if>
		 			 <br/><br/>
	            </div>	
	            
	            <c:if test="${order.order.shippingModuleCode!=null}">
	            <label><s:message code="label.order.shippingmethod" text="Shipping method"/></label>
	            <div class="controls">
		 			 <strong><c:out value="${order.order.shippingModuleCode}"/></strong><form:hidden  path="order.shippingModuleCode"/>
	            </div>	
				</c:if>
	
				</dl>
				

				
				</div>

						

	
      
      	  <div class="span8" style="margin-top:20px;">
		      <div class="admin-table-scroll">
		      <table class="table table-bordered table-striped"> 
					<thead> 
						<tr> 
							<th colspan="2" width="55%"><s:message code="label.order.item" text="Item"/></th> 
							<th colspan="1" width="15%"><s:message code="label.quantity" text="Quantity"/></th> 
							<th width="15%"><s:message code="label.order.price" text="Price"/></th>
							<th width="15%"><s:message code="label.order.total" text="Total"/></th>  
						</tr> 
					</thead> 
					
 				    <tbody> 
						<c:forEach items="${order.order.orderProducts}" var="orderProduct" varStatus="counter">	 
			            	<c:set var="total" value="${orderProduct.oneTimeCharge * orderProduct.productQuantity }" />
			            	
							<tr> 
								<td colspan="2"> 
									<c:url var="orderProductUrl" value="/admin/products/viewEditProduct.html">
										<c:param name="sku" value="${orderProduct.sku}"/>
									</c:url>
									<c:out value="${orderProduct.productName}" /> - <a href="<c:out value='${orderProductUrl}'/>"><c:out value="${orderProduct.sku}" /></a>
									<c:if test="${fn:length(orderProduct.orderAttributes)>0}">
										<br/>
											<ul>
												<c:forEach items="${orderProduct.orderAttributes}" var="attribute">
												<li>${attribute.productAttributeName} - ${attribute.productAttributeValueName}</li>
												</c:forEach>
											</ul>
									</c:if>
								</td> 
								<td ><c:out value="${orderProduct.productQuantity}" /></td> 
			            		<td><strong><sm:monetary value="${orderProduct.oneTimeCharge}" currency="${order.order.currency}"/></strong> </td>
								<td><strong><sm:monetary value="${total}" currency="${order.order.currency}"/></strong></td> 
							</tr> 
			
						</c:forEach> 
					
					 	<c:forEach items="${order.order.orderTotal}" var="orderTotal" varStatus="counter">	
							<tr class="subt"> 
								<td colspan="2">&nbsp;</td> 
								<td colspan="2" ><c:if test="${orderTotal.orderTotalCode=='refund'}"><font color="red"></c:if><s:message code="${orderTotal.orderTotalCode}" text="${orderTotal.orderTotalCode}"/><c:if test="${orderTotal.orderTotalCode=='refund'}"></font></c:if></td> 
								<td ><strong><c:if test="${orderTotal.orderTotalCode=='refund'}"><font color="red"></c:if><sm:monetary value="${orderTotal.value}" currency="${order.order.currency}"/><c:if test="${orderTotal.orderTotalCode=='refund'}"></font></c:if></strong></td> 
							</tr> 
						</c:forEach> 	 
					</tbody>    
				</table>
				</div>
    	  </div>  

            <br/>   
            <div class="span8">
		           <div class="control-group">
		                  <label><s:message code="label.entity.status" text="Status"/></label>	 
		                  <div class="controls">      
	                   			<form:select path="order.status">
				  						<form:options items="${orderStatusList}" />
			       				</form:select>      
		                   </div>
		           </div>  
		     					
           	       <div class="control-group">
                       <label><s:message code="label.order.history" text="History"/></label>
                       <div class="controls">
							 <dl class="dl-horizontal">
								<c:forEach items="${order.order.orderHistory}" var="orderHistory">
									<c:if test="${orderHistory.comments != null}">
										<dd>
											<fmt:formatDate type="both" dateStyle="long" value="${orderHistory.dateAdded}" />
											<c:if test="${not empty orderHistory.einvoiceEvent and (empty sandboxInvoiceRoute or not fn:contains(orderHistory.comments, sandboxInvoiceRoute))}">
												<strong><c:out value="${empty sandboxInvoiceRoute ? 'Electronic invoice' : sandboxInvoiceRoute}" /></strong>
											</c:if>
											<c:out value="${orderHistory.comments}" />
										</dd>
									</c:if>
								</c:forEach>
							</dl> 
					   </div>
              	   </div> 
              
	     		   <div class="control-group">  
	                    <label><s:message code="label.entity.status" text="Status"/></label>
	                     <div class="controls">
	                         <form:textarea  cols="10" rows="3" path="orderHistoryComment"/>
	                    </div> 
	               </div>
              
	              <div class="form-actions">
	              		<button  type="submit" class="btn btn-medium btn-primary" ><s:message code="button.label.save" text="Save"/></button>
	      		  </div>
      		</div> 
            <br/>   
    
    	  </div>
   
   		</form:form>       

      </div>
	 </div>
  </div>




<div id="transactionsModal" class="modal" tabindex="-1" role="dialog" aria-labelledby="transactionsModalTitle" aria-hidden="true">
  <div class="modal-dialog modal-dialog-centered modal-dialog-scrollable modal-lg">
    <div class="modal-content">
      <div class="modal-header">
              <button type="button" class="btn-close close-modal" data-bs-dismiss="modal" aria-label="<s:message code="button.label.close" text="Close" />"></button>
              <h3 id="transactionsModalTitle"><s:message code="label.order.transactions" text="List of transactions" /></h3>
      </div>
        <div class="modal-body">
               <div class="admin-table-scroll">
                <table class="table table-hover">
                <thead>
                    <tr>
                    <th><s:message code="label.entity.id" text="Id" /></th>
                    <th><s:message code="label.generic.date" text="Date" /></th>
                    <th><s:message code="label.entity.type" text="Type" /></th>
                    <th><s:message code="label.entity.amount" text="Amount" /></th>
                    <th><s:message code="label.entity.details" text="Details" /></th>
                    </tr>
                </thead>
                <tbody id="transactionList">
                </tbody>
                </table>
                </div>
             
        </div>
        <div class="modal-footer">
               <button class="btn btn-primary" id="closeModal" data-bs-dismiss="modal" aria-hidden="true"><s:message code="button.label.close" text="Close" /></button>
        </div>
    </div>
  </div>
</div>

<div id="refundModal" class="modal" tabindex="-1" role="dialog" aria-labelledby="refundModalTitle" aria-hidden="true">
  <div class="modal-dialog modal-dialog-centered modal-dialog-scrollable">
    <div class="modal-content">
      <div class="modal-header">
              <button type="button" class="btn-close close-modal" data-bs-dismiss="modal" aria-label="<s:message code="button.label.close" text="Close" />"></button>
              <h3 id="refundModalTitle"><s:message code="label.order.refund" text="Apply refund"/> -
                      <s:message code="label.order.id2" text="Order ID"/>
                    <c:out value="${order.order.id}" />
               </h3>
      </div>
        <div class="modal-body">
    
              <div id="store.success" class="alert alert-success alert-success-modal" style="<c:choose><c:when test="${success!=null}">display:block;</c:when><c:otherwise>display:none;</c:otherwise></c:choose>"><s:message code="message.success" text="Request successfull"/></div>
              <div id="store.error" class="alert alert-error alert-error-modal" style="display:none;"><s:message code="message.error" text="An error occured"/></div>

               <p>
                       <s:message code="label.order.total" text="Total" />: <strong><c:out value="${order.order.total}"/></strong>
                       <span id="refundMessage" style="display:none;"><s:message code="" text=""/><span id="refundAmount"></span></span>
               </p>
               <p>
                       <form id="refund" class="form-inline">
                           <label><s:message code="label.generic.amount" text="Amount" /></label>&nbsp;<input type="text" id="amount" name="amount" class="input-small" placeholder="<s:message code="label.generic.amount" text="Amount" />">
                           <input name="orderId" id="orderId" type="hidden" value="<c:out value="${order.id}"/>">
                           <button id="refundButton" type="submit" class="btn btn-danger"><s:message code="label.order.refund" text="Apply refund"/></button>
                        </form>
           
               </p>
             
        </div>
        <div class="modal-footer">
               <button class="btn btn-primary close-modal" id="closeModal" data-bs-dismiss="modal" aria-hidden="true"><s:message code="button.label.close" text="Close" /></button>
        </div>
    </div>
  </div>
</div>
