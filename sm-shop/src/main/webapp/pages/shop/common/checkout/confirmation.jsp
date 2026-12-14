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

<script type="text/javascript">

$(document).ready(function() {
	
	removeCart();
});

</script>



<c:if test="${requestScope.CONFIGS['google_analytics_url'] != null && confirmation!=null}">


<script type="text/javascript">
//<![CDATA[ 

	
	if(_gaq) {
		
		
	//console.log('GAQ ');

	_gaq.push(['_trackPageview']);
	_gaq.push(['_addTrans', 
		'<c:out value="${order.id}"/>', // order ID - required 
		'<c:out value="${requestScope.MERCHANT_STORE.storename}"/>', //Store Name
	    '<sm:monetary value="${order.total.value}"/>',  // total - required
		'<sm:monetary value="${order.tax.value}"/>',  // tax 
		<c:choose>
		<c:when test="${order.shipping!=null}">
		'<sm:monetary value="${order.shipping.value}"/>', // shipping 
		</c:when>
		<c:otherwise>
		'',
		</c:otherwise>
		</c:choose>
		'<c:out value="${order.customer.billing.city}"/>', // city
		<c:choose>
		<c:when test="${order.customer.billing.zone!=null}">
		'<c:out value="${order.customer.billing.zone}"/>',// state or province 
		</c:when>
		<c:otherwise>
		'<c:out value="${order.customer.billing.zone.stateProvince}"/>',// state or province 
		</c:otherwise>
		</c:choose>
		'<c:out value="${order.customer.billing.country}"/>' // country
		 ]);


	<c:forEach items="${order.products}" var="product" varStatus="status">

	_gaq.push(['_addItem', 
		'<c:out value="${order.id}"/>', // order ID - required 
		'<c:out value="${product.sku}" />', // SKU/code - required 
		'<c:out value="${product.productName}" />', // product name 
		'<c:out value="${product.price}" />', // unit price - required 
		'<c:out value="${product.orderedQuantity}" />' // quantity - required 
		]); 

	</c:forEach>

	_gaq.push(['_trackTrans']); //submits transaction to the Analytics servers 

	}


	//]]> 
</script>

</c:if>

<link rel="stylesheet" href="<c:url value='/resources/css/order-confirmation.css?v=5' />">

<div id="main-content" class="container order-confirmation">
    <section class="order-confirmation-card" aria-labelledby="order-confirmation-title">
        <header class="order-confirmation-header">
            <span class="order-confirmation-check" aria-hidden="true">✓</span>
            <div>
                <h1 id="order-confirmation-title"><s:message code="label.checkout.confirmation" text="Order completed" /></h1>
                <p><c:out value="${ordermessage}" /></p>
            </div>
        </header>

        <div class="order-confirmation-details">
            <p class="order-confirmation-number">
                <s:message code="label.checkout.confirmation.order" arguments="${order.id.toString()}" text="Order #{0}" />
            </p>
            <c:if test="${not empty orderemail}">
                <p class="order-confirmation-email"><s:message code="label.generic.email" /> &middot; <c:out value="${orderemail}" /></p>
            </c:if>
            <c:if test="${not empty orderEInvoiceIdMessage}">
                <c:url var="eInvoiceStatusUrl" value="/shop/order/${order.id}/einvoice-status.html" />
                <section class="order-confirmation-einvoice" aria-labelledby="einvoice-title">
                    <div>
                        <h2 id="einvoice-title"><s:message code="label.checkout.einvoice.status.title" /></h2>
                        <p class="order-confirmation-document"><c:out value="${orderEInvoiceIdMessage}" /></p>
                    </div>
                    <div class="order-confirmation-einvoice-actions" data-einvoice-status-url="<c:out value='${eInvoiceStatusUrl}' />" hidden>
                        <p class="order-confirmation-status" data-einvoice-state="checking" role="status">
                            <s:message code="label.checkout.einvoice.status.checking" />
                        </p>
                        <p class="order-confirmation-status-live" data-einvoice-live hidden>
                            <s:message code="label.checkout.einvoice.status.live" />
                        </p>
                        <p class="order-confirmation-status-error" role="status" hidden
                           data-einvoice-expired="<s:message code='label.checkout.einvoice.status.expired' htmlEscape='true' />">
                            <s:message code="label.checkout.einvoice.status.unavailable" />
                        </p>
                    </div>
                    <details class="order-confirmation-status-history" data-einvoice-history hidden>
                        <summary><s:message code="label.checkout.einvoice.status.history" /></summary>
                        <ol></ol>
                    </details>
                </section>
                <script defer src="<c:url value='/resources/js/order-einvoice-status.js?v=3' />"></script>
            </c:if>
            <c:if test="${not empty orderInvoiceUrl}">
                <a class="order-confirmation-invoice" href="<c:out value='${orderInvoiceUrl}' />">
                    <span class="order-confirmation-download" aria-hidden="true">↓</span>
                    <s:message code="label.checkout.confirmation.invoice" arguments="${order.id.toString()}" text="Download invoice for order #{0}" />
                </a>
            </c:if>
        </div>

        <c:if test="${not empty downloads}">
            <div class="order-confirmation-downloads">
                <c:choose>
                    <c:when test="${order.orderStatus.value eq 'processed'}">
                        <h2><s:message code="label.checkout.downloads.completed" text="Here are your download files." /></h2>
                        <ul>
                            <c:forEach items="${downloads}" var="download">
                                <li><a href="<sm:orderProductDownload productDownload="${download}" orderId="${order.id}" />">
                                    <c:out value="${download.fileName}" />
                                </a></li>
                            </c:forEach>
                        </ul>
                    </c:when>
                    <c:otherwise>
                        <p><s:message code="label.checkout.downloads.processing" text="Download instructions will be emailed after payment is complete." /></p>
                    </c:otherwise>
                </c:choose>
            </div>
        </c:if>

        <p class="order-confirmation-note"><s:message code="label.checkout.additionaltext" text="If you contact us about this purchase, please include your order ID." /></p>
    </section>

    <c:if test="${requestScope.CONTENT['confirmation'] != null}">
        <div class="order-confirmation-custom"><sm:pageContent contentCode="confirmation" /></div>
    </c:if>
</div>
