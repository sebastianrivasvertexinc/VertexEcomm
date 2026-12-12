<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" pageEncoding="UTF-8" %>
<script type="text/javascript">
var priceFormatMessage = '<s:message code="message.price.cents" text="Wrong format" />';
</script>				
				
<link href="<c:url value="/resources/css/bootstrap/css/datepicker.css" />" rel="stylesheet"></link>
<script src="<c:url value="/resources/js/bootstrap/bootstrap-datepicker.js" />"></script>			
<script src="<c:url value="/resources/js/jquery.formatCurrency-1.4.0.js" />"></script>
<script src="<c:url value="/resources/js/jquery.alphanumeric.pack.js" />"></script>
<script src="<c:url value="/resources/js/adminFunctions.js" />"></script>


<script type="text/javascript">
	$(function(){
			
			$('#productSpecialPriceAmount').blur(function() {
				$('#help-price').html(null);
				$(this).formatCurrency({ roundToDecimalPlace: 2, eventOnDecimalsEntered: true, symbol: ''});
			})
			.keyup(function(e) {
					var e = window.event || e;
					var keyUnicode = e.charCode || e.keyCode;
					if (e !== undefined) {
						switch (keyUnicode) {
							case 16: break; // Shift
							case 17: break; // Ctrl
							case 18: break; // Alt
							case 27: this.value = ''; break; // Esc: clear entry
							case 35: break; // End
							case 36: break; // Home
							case 37: break; // cursor left
							case 38: break; // cursor up
							case 39: break; // cursor right
							case 40: break; // cursor down
							case 78: break; // N (Opera 9.63+ maps the "." from the number key section to the "N" key too!) (See: http://unixpapa.com/js/key.html search for ". Del")
							case 110: break; // . number block (Opera 9.63+ maps the "." from the number block to the "N" key (78) !!!)
							case 190: break; // .
							default: $(this).formatCurrency({ colorize: true, negativeFormat: '-%s%n', roundToDecimalPlace: -1, eventOnDecimalsEntered: true, symbol: ''});
						}
					}
				})
			.bind('decimalsEntered', function(e, cents) {
				if (String(cents).length > 2) {
					var errorMsg = priceFormatMessage + ' (0.' + cents + ')';
					$('#help-special-price').html(errorMsg);
				}
			});
			
			$('#productSpecialPriceAmount').numeric({allow:"."});


	});

</script>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveProductPrice" value="/admin/products/price/save.html" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />
    <header class="catalogue-heading">
        <h3><s:message code="label.product.price" text="Product price" /> · <c:out value="${product.sku}" /></h3>
        <a class="btn btn-outline-secondary" href="<c:url value='/admin/products/prices.html?id=${product.id}' />">
            <s:message code="label.product.prices" text="Product prices" />
        </a>
    </header>
    <form:form method="POST" modelAttribute="price" action="${saveProductPrice}" cssClass="catalogue-form">
        <form:errors path="*" cssClass="alert alert-danger" element="div" />
        <c:if test="${not empty success}">
            <p class="alert alert-success" role="status"><s:message code="message.success" text="Saved successfully" /></p>
        </c:if>
        <div class="admin-page-grid">
            <section class="admin-page-card">
                <h4>Base price</h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="productPriceAmount"><s:message code="label.product.price" text="Price" /></label>
                        <form:input id="productPriceAmount" cssClass="form-control" path="priceText" />
                        <span id="help-price"><form:errors path="priceText" cssClass="error" /></span>
                    </div>
                    <div>
                        <label for="priceCode"><s:message code="label.product.price.code" text="Price code" /></label>
                        <form:input id="priceCode" cssClass="form-control" path="price.code" />
                        <span id="priceCodeError"><form:errors path="price.code" cssClass="error" /></span>
                    </div>
                    <label class="catalogue-check" for="defaultPrice"><form:checkbox id="defaultPrice" path="price.defaultPrice" />
                        <s:message code="label.product.price.default" text="Default price" />
                    </label>
                </div>
            </section>
            <section class="admin-page-card">
                <h4>Special pricing</h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="productSpecialPriceAmount"><s:message code="label.product.price.special" text="Special price" /></label>
                        <form:input id="productSpecialPriceAmount" cssClass="form-control" path="specialPriceText" />
                        <span id="help-special-price"><form:errors path="specialPriceText" cssClass="error" /></span>
                    </div>
                    <div>
                        <label for="productPriceSpecialStartDate"><s:message code="label.product.price.special.startdate" text="Start date" /></label>
                        <input name="productPriceSpecialStartDate" id="productPriceSpecialStartDate" value="<c:out value='${price.price.productPriceSpecialStartDate}' />" class="form-control" type="text" data-datepicker="datepicker">
                        <form:errors path="productPriceSpecialStartDate" cssClass="error" />
                    </div>
                    <div>
                        <label for="productPriceSpecialEndDate"><s:message code="label.product.price.special.enddate" text="End date" /></label>
                        <input name="productPriceSpecialEndDate" id="productPriceSpecialEndDate" value="<c:out value='${price.price.productPriceSpecialEndDate}' />" class="form-control" type="text" data-datepicker="datepicker">
                        <form:errors path="productPriceSpecialEndDate" cssClass="error" />
                    </div>
                </div>
            </section>
        </div>
        <c:forEach items="${price.descriptions}" var="description" varStatus="counter">
            <section class="admin-page-card">
                <h4>Price labels <span class="catalogue-language"><c:out value="${description.language.code}" /></span></h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="name${counter.index}"><s:message code="label.product.price.name" text="Price name" /></label>
                        <form:input id="name${counter.index}" cssClass="form-control" path="descriptions[${counter.index}].name" />
                        <span id="name${counter.index}Error"><form:errors path="descriptions[${counter.index}].name" cssClass="error" /></span>
                    </div>
                    <div>
                        <label for="priceAppender${counter.index}"><s:message code="label.product.price.appender" text="Price appender" /></label>
                        <form:input id="priceAppender${counter.index}" cssClass="form-control" path="descriptions[${counter.index}].priceAppender" />
                        <span id="priceAppender${counter.index}Error"><form:errors path="descriptions[${counter.index}].priceAppender" cssClass="error" /></span>
                    </div>
                </div>
                <form:hidden path="descriptions[${counter.index}].language.id" />
                <form:hidden path="descriptions[${counter.index}].language.code" />
                <form:hidden path="descriptions[${counter.index}].id" />
            </section>
        </c:forEach>
        <form:hidden path="price.productPriceType" />
        <form:hidden path="price.id" />
        <form:hidden path="productAvailability.region" />
        <form:hidden path="productAvailability.id" />
        <form:hidden path="product.id" />
        <div class="admin-page-actions"><button type="submit" class="btn btn-primary">Save price</button></div>
    </form:form>
</div>
