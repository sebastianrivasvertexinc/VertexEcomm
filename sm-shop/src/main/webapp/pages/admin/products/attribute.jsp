<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" pageEncoding="UTF-8" %>
<script type="text/javascript">
var priceFormatMessage = '<s:message code="message.price.cents" text="Wrong format" />';
</script>				

<script src="<c:url value="/resources/js/jquery.formatCurrency-1.4.0.js" />"></script>
<script src="<c:url value="/resources/js/jquery.alphanumeric.pack.js" />"></script>
<script src="<c:url value="/resources/js/adminFunctions.js" />"></script>

<script type="text/javascript">

$(document).ready(function() {

	$('#productPriceAmount').numeric({allow:"."});
	$('#order').numeric();
	$('#weight').numeric({allow:"."});
	var optionId = $('#productOption').find(":selected").val();
	if (optionId) {
		checkReadOnlyAttribute(optionId);
	}
	
	$( "#productOption" ).change(function() {
		checkReadOnlyAttribute($(this).val());
	});


});
	
function checkReadOnlyAttribute(optionId){
		//$('#displayOnly').removeAttr("disabled");
		$.ajax({
			  type: 'POST',
			  url: '<c:url value="/admin/products/attributes/getAttributeType.html"/>',
			  data: 'optionId=' + optionId,
			  dataType: 'json',
			  success: function(response){
		
					var status = isc.XMLTools.selectObjects(response, "/response/status");
					if(status==0 || status ==9999) {

						var type = isc.XMLTools.selectObjects(response, "/response/data/type");
						if(type=='text') {
							//$('#displayOnly').prop("checked", true);
							//$('#displayOnly').attr("disabled", true);
							$("#attributeValueText").show();
							$("#optionValue").hide();
						} else {
							$("#attributeValueText").hide();
							$("#optionValue").show();
						}
						
					} else {
						
						//display message
						$(".alert-error").show();
					}
		
			  
			  },
			  error: function(xhr, textStatus, errorThrown) {
			  	alert('error ' + errorThrown);
			  }
			  
		});
}
	
	
</script>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="attributeSave" value="/admin/attributes/attribute/save.html" />
<div class="catalogue-page">
    <c:if test="${product.id gt 0}">
        <c:set value="${product.id}" var="productId" scope="request" />
        <jsp:include page="/pages/admin/products/product-menu.jsp" />
    </c:if>
    <header class="catalogue-heading">
        <h3><s:message code="label.product.attribute" text="Attribute" /> · <c:out value="${product.sku}" /></h3>
        <a class="btn btn-outline-secondary" href="<c:url value='/admin/products/attributes/list.html?id=${product.id}' />">
            <s:message code="label.product.attributes" text="Product attributes" />
        </a>
    </header>
    <form:form method="POST" modelAttribute="attribute" action="${attributeSave}" cssClass="catalogue-form">
        <form:errors path="*" cssClass="alert alert-danger alert-error" element="div" />
        <c:if test="${not empty success}">
            <p class="alert alert-success" role="status"><s:message code="message.success" text="Attribute saved" /></p>
        </c:if>
        <section class="admin-page-card">
            <h4>Attribute and value</h4>
            <div class="admin-page-fields">
                <div>
                    <label for="productOption"><s:message code="label.product.attribute.option.name" text="Option or attribute name" /></label>
                    <form:select cssClass="form-select highlight" id="productOption" path="productOption.id">
                        <form:options items="${options}" itemValue="id" itemLabel="descriptionsSettoList[0].name" />
                    </form:select>
                    <form:errors path="productOption.id" cssClass="error" />
                </div>
                <div id="optionValue" style="${attribute.productOption.productOptionType eq 'text' ? 'display:none' : ''}">
                    <label for="selectedOptionValue"><s:message code="label.product.productoptiosvalue.title" text="Option value" /></label>
                    <form:select cssClass="form-select highlight" id="selectedOptionValue" path="productOptionValue.id">
                        <form:options items="${optionsValues}" itemValue="id" itemLabel="descriptionsSettoList[0].name" />
                    </form:select>
                    <form:errors path="productOptionValue.id" cssClass="error" />
                </div>
            </div>
            <div id="attributeValueText" style="${attribute.productOption.productOptionType eq 'text' ? '' : 'display:none'}">
                <div class="admin-page-fields">
                    <c:forEach items="${attribute.productOptionValue.descriptionsSettoList}" var="description" varStatus="counter">
                        <div>
                            <label for="name${counter.index}">
                                <s:message code="label.product.attribute.value" text="Attribute value" /> (<c:out value="${description.language.code}" />)
                            </label>
                            <form:input cssClass="form-control" id="name${counter.index}" path="productOptionValue.descriptionsList[${counter.index}].description" />
                            <form:errors path="productOptionValue.descriptionsList[${counter.index}].description" cssClass="error" />
                            <form:hidden path="productOptionValue.descriptionsList[${counter.index}].language.code" />
                            <form:hidden path="productOptionValue.descriptionsList[${counter.index}].language.id" />
                            <form:hidden path="productOptionValue.descriptionsList[${counter.index}].id" />
                        </div>
                    </c:forEach>
                </div>
            </div>
        </section>
        <div class="admin-page-grid">
            <section class="admin-page-card">
                <h4>Storefront behavior</h4>
                <div class="admin-page-fields">
                    <div>
                        <label class="catalogue-check" for="displayOnly"><form:checkbox id="displayOnly" path="attributeDisplayOnly" />
                            <s:message code="label.product.attribute.display" text="Display only" />
                        </label>
                        <form:errors path="attributeDisplayOnly" cssClass="error" />
                    </div>
                    <div>
                        <label class="catalogue-check" for="attributeDefault"><form:checkbox id="attributeDefault" path="attributeDefault" />
                            <s:message code="label.product.attribute.default" text="Default" />
                        </label>
                        <form:errors path="attributeDefault" cssClass="error" />
                    </div>
                    <div>
                        <label class="catalogue-check" for="attributeRequired"><form:checkbox id="attributeRequired" path="attributeRequired" />
                            <s:message code="label.product.attribute.required" text="Required" />
                        </label>
                        <form:errors path="attributeRequired" cssClass="error" />
                    </div>
                    <div>
                        <label for="order"><s:message code="label.entity.order" text="Sort order" /></label>
                        <form:input id="order" cssClass="form-control highlight" path="attributeSortOrder" />
                        <form:errors path="attributeSortOrder" cssClass="error" />
                    </div>
                </div>
            </section>
            <section class="admin-page-card">
                <h4>Price and weight</h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="productPriceAmount"><s:message code="label.product.productoptions.price" text="Price" /></label>
                        <form:input id="productPriceAmount" cssClass="form-control highlight" path="attributePrice" />
                        <span id="help-price"><form:errors path="attributePrice" cssClass="error" /></span>
                    </div>
                    <div>
                        <label for="weight"><s:message code="label.product.attribute.otherweight" text="Additional weight" /></label>
                        <form:input id="weight" cssClass="form-control highlight" path="attributeAdditionalWeight" />
                        <form:errors path="attributeAdditionalWeight" cssClass="error" />
                    </div>
                </div>
            </section>
        </div>
        <form:hidden path="id" />
        <form:hidden path="product.id" />
        <div class="admin-page-actions"><button type="submit" class="btn btn-primary">Save attribute</button></div>
    </form:form>
</div>
