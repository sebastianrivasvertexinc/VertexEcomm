<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="/WEB-INF/shopizer-tags.tld" prefix="sm" %>

<%@ page session="false" %>			
<script type="text/javascript">
var priceFormatMessage = '<s:message code="message.price.cents" text="Wrong format" />';
</script>

    <link href="<c:url value="/resources/css/bootstrap/css/datepicker.css" />" rel="stylesheet"></link>
	<script src="<c:url value="/resources/js/bootstrap/bootstrap-datepicker.js" />"></script>
    <jsp:include page="/common/adminRichText.jsp"/>
	<script src="<c:url value="/resources/js/jquery.formatCurrency-1.4.0.js" />"></script>
	<script src="<c:url value="/resources/js/jquery.alphanumeric.pack.js" />"></script>
	<script src="<c:url value="/resources/js/adminFunctions.js" />"></script>
	
	
	
<script type="text/javascript">

	
	$(function(){
		$('#dateAvailable').datepicker();
		$('#sku').alphanumeric();
		$('#productPriceAmount').numeric({allow:"."});
		$('#quantity').numeric();
		$('#ordermin').numeric();
		$('#ordermax').numeric();
		$('#order').numeric();
		$('#weight').numeric({allow:"."});
		$('#width').numeric({allow:"."});
		$('#length').numeric({allow:"."});
		$('#height').numeric({allow:"."});
		<c:forEach items="${product.descriptions}" var="description" varStatus="counter">		
			$("#name${counter.index}").friendurl({id : 'seUrl${counter.index}'});
		</c:forEach>
	});

	
	function removeImage(button, imageId) {
		const error = document.getElementById('store.error');
		error.style.display = 'none';
		button.disabled = true;

		$.ajax({
			type: 'POST',
			url: '<c:url value="/admin/products/product/removeImage.html"/>',
			data: { imageId: imageId },
			dataType: 'json',
			success: function (response) {
				const status = isc.XMLTools.selectObjects(response, '/response/status');
				if (status == 0 || status == 9999) {
					document.getElementById('productImagePreview').remove();
					document.getElementById('storedProductImage').value = '';
					const input = document.getElementById('image');
					input.hidden = false;
					button.remove();
					document.getElementById('store.success').style.display = 'block';
					input.focus();
				} else {
					error.style.display = 'block';
				}
			},
			error: function () {
				error.style.display = 'block';
			},
			complete: function () {
				button.disabled = false;
			}
		});
	}
	
	
</script>
	
				
<div class="tabbable">


					<jsp:include page="/common/adminTabs.jsp" />
  					
  					 <div class="tab-content">

    					<div class="tab-pane active" id="catalogue-section">


								<div class="sm-ui-component">
								
								
								<c:if test="${product.product.id!=null && product.product.id>0}">
									<c:set value="${product.product.id}" var="productId" scope="request"/>
									<jsp:include page="/pages/admin/products/product-menu.jsp" />
								</c:if>	
								
								
				<h3>
					<c:choose>
						<c:when test="${product.product.id!=null && product.product.id>0}">
								<s:message code="label.product.edit" text="Edit product" /> <c:out value="${product.product.sku}"/>
						</c:when>
						<c:otherwise>
								<s:message code="label.product.create" text="Create product" />
						</c:otherwise>
					</c:choose>
					
				</h3>	

      					<c:url var="productSave" value="/admin/products/save.html"/>
                        <form:form method="POST" enctype="multipart/form-data" modelAttribute="product" action="${productSave}" data-image-upload="true">

                            <form:errors path="*" cssClass="alert alert-error" element="div" />
                            <div id="store.success" class="alert alert-success" style="<c:choose><c:when test="${success!=null}">display:block;</c:when><c:otherwise>display:none;</c:otherwise></c:choose>"><s:message code="message.success" text="Request successfull"/></div>   
                            <div id="store.error" class="alert alert-error" style="display:none;"><s:message code="message.error" text="An error occured"/></div>

                            <section class="product-edit-card product-storefront-display" aria-labelledby="product-display-heading">
                                <h4 id="product-display-heading">Storefront display</h4>
                                <div class="product-storefront-fields">
                                    <c:if test="${not empty productLinks}">
                                        <div class="product-storefront-links">
                                            <h5>Storefront links</h5>
                                            <ul class="list-unstyled mb-0">
                                                <c:forEach items="${productLinks}" var="productLink">
                                                    <li><a href="<c:out value='${productLink}'/>" target="_blank" rel="noopener noreferrer"><c:out value="${productLink}"/></a></li>
                                                </c:forEach>
                                            </ul>
                                        </div>
                                    </c:if>
                                    <div class="product-storefront-order">
                                        <label for="order"><s:message code="label.product.sortorder" text="Sort order"/></label>
                                        <form:input id="order" path="product.sortOrder"/>
                                        <form:errors path="product.sortOrder" cssClass="error"/>
                                    </div>
                                    <div class="product-storefront-image">
                                        <c:if test="${not empty product.productImage.productImage}">
                                            <img id="productImagePreview" src="<sm:productImage imageName="${product.productImage.productImage}" product="${product.product}"/>" width="72" height="72" alt="">
                                        </c:if>
                                        <div>
                                            <label for="image"><s:message code="label.product.image" text="Image"/></label>
                                            <c:choose>
                                                <c:when test="${empty product.productImage.productImage}">
                                                    <input class="input-file" id="image" name="image" type="file">
                                                </c:when>
                                                <c:otherwise>
                                                    <input class="input-file" id="image" name="image" type="file" hidden>
                                                    <button type="button" class="product-storefront-remove" onclick="removeImage(this, '${product.productImage.id}')"><s:message code="label.generic.remove" text="Remove"/></button>
                                                </c:otherwise>
                                            </c:choose>
                                        </div>
                                    </div>
                                </div>
                            </section>

                            <jsp:include page="/pages/admin/products/smartCategorization.jsp" />

                            <form:hidden path="product.id" />
                            <form:hidden path="availability.region" />
                            <form:hidden path="availability.id" />
                            <form:hidden path="price.id" />
                            <form:hidden path="product.productVirtual" />
                            <form:hidden id="storedProductImage" path="productImage.productImage" />

                            <div class="product-edit-grid">
                                <section class="product-edit-card" aria-labelledby="product-identity-heading">
                                    <h4 id="product-identity-heading">Product identity</h4>
                                    <div class="product-edit-fields">
                                        <div>
                                            <label for="sku"><s:message code="label.product.sku" text="SKU"/></label>
                                            <form:input cssClass="highlight" id="sku" path="product.sku"/>
                                            <small class="form-text"><s:message code="label.generic.alphanumeric" text="Alphanumeric"/></small>
                                            <c:if test="${requestScope.ADMIN_STORE.code eq 'DEFAULT' and product.product.id gt 0 and not empty product.product.sku}">
                                                <c:url var="invoiceCodesUrl" value="/admin/products/invoice-classifications/edit.html">
                                                    <c:param name="sku" value="${product.product.sku}"/>
                                                </c:url>
                                                <a class="form-text" href="<c:out value='${invoiceCodesUrl}'/>" target="_blank" rel="noopener">Invoice classifications for <c:out value="${product.product.sku}"/></a>
                                            </c:if>
                                            <form:errors path="product.sku" cssClass="error"/>
                                        </div>
                                        <div>
                                            <label for="refSku"><s:message code="label.product.refsku" text="External system identifier"/></label>
                                            <form:input id="refSku" path="product.refSku"/>
                                        </div>
                                        <div>
                                            <label for="manufacturerId"><s:message code="label.product.manufacturer" text="Manufacturer"/></label>
                                            <form:select id="manufacturerId" items="${manufacturers}" itemValue="id" itemLabel="descriptions[0].name" path="product.manufacturer.id"/>
                                        </div>
                                        <div>
                                            <label for="productTypeId"><s:message code="label.productedit.producttype" text="Product type"/></label>
                                            <form:select id="productTypeId" items="${productTypes}" itemValue="id" itemLabel="code" path="product.type.id"/>
                                        </div>
                                    </div>
                                </section>

                                <section class="product-edit-card" aria-labelledby="product-availability-heading">
                                    <h4 id="product-availability-heading">Pricing and availability</h4>
                                    <div class="product-edit-fields">
                                        <div>
                                            <label class="required" for="productPriceAmount"><s:message code="label.product.price" text="Price"/></label>
                                            <form:input id="productPriceAmount" cssClass="highlight" path="productPrice"/>
                                            <span id="help-price"><form:errors path="productPrice" cssClass="error"/></span>
                                        </div>
                                        <div>
                                            <label for="quantity"><s:message code="label.productedit.qtyavailable" text="Quantity available"/></label>
                                            <c:choose>
                                                <c:when test="${not empty headquartersQuantity}">
                                                    <input id="quantity" class="highlight" value="<c:out value='${headquartersQuantity}' />" readonly aria-describedby="headquarters-stock-help">
                                                    <small id="headquarters-stock-help" class="form-text">Stock is shared by SKU. Manage the quantity on Vertex HQ (DEFAULT).</small>
                                                </c:when>
                                                <c:otherwise>
                                                    <form:input id="quantity" cssClass="highlight" path="availability.productQuantity"/>
                                                    <form:errors path="availability.productQuantity" cssClass="error"/>
                                                </c:otherwise>
                                            </c:choose>
                                        </div>
                                        <div>
                                            <label for="ordermin"><s:message code="label.product.ordermin" text="Quantity order minimum"/></label>
                                            <form:input id="ordermin" cssClass="highlight" path="availability.productQuantityOrderMin"/>
                                            <form:errors path="availability.productQuantityOrderMin" cssClass="error"/>
                                        </div>
                                        <div>
                                            <label for="ordermax"><s:message code="label.product.ordermax" text="Quantity order maximum"/></label>
                                            <form:input id="ordermax" cssClass="highlight" path="availability.productQuantityOrderMax"/>
                                            <form:errors path="availability.productQuantityOrderMax" cssClass="error"/>
                                        </div>
                                        <div>
                                            <label for="dateAvailable"><s:message code="label.product.availabledate" text="Date available"/></label>
                                            <input id="dateAvailable" name="dateAvailable" value="<c:out value='${product.dateAvailable}'/>" type="text"
                                                   data-date-format="<%=com.salesmanager.core.business.constants.Constants.DEFAULT_DATE_FORMAT%>" data-datepicker="datepicker">
                                            <form:errors path="dateAvailable" cssClass="error"/>
                                        </div>
                                        <div class="product-edit-checks">
                                            <label><form:checkbox path="product.available"/> <s:message code="label.product.available" text="Product available"/></label>
                                            <label><form:checkbox path="product.preOrder"/> <s:message code="label.product.preorder" text="Pre-order"/></label>
                                        </div>
                                    </div>
                                </section>

                                <section class="product-edit-card product-edit-wide" aria-labelledby="product-content-heading">
                                    <h4 id="product-content-heading">Storefront content</h4>
                                    <c:forEach items="${product.descriptions}" var="description" varStatus="counter">
                                        <section class="smart-categorization-card" aria-labelledby="product-language${counter.index}">
                                            <h5 id="product-language${counter.index}"><c:out value="${fn:toUpperCase(description.language.code)}"/></h5>
                                            <div class="product-edit-fields">
                                                <div>
                                                    <label class="required" for="name${counter.index}"><s:message code="label.productedit.productname" text="Product name"/></label>
                                                    <form:input cssClass="highlight" id="name${counter.index}" path="descriptions[${counter.index}].name"/>
                                                    <form:errors path="descriptions[${counter.index}].name" cssClass="error"/>
                                                </div>
                                                <div>
                                                    <label class="required" for="seUrl${counter.index}"><s:message code="label.sefurl" text="Search engine friendly URL"/></label>
                                                    <form:input id="seUrl${counter.index}" path="descriptions[${counter.index}].seUrl"/>
                                                    <form:errors path="descriptions[${counter.index}].seUrl" cssClass="error"/>
                                                </div>
                                                <div class="product-edit-wide">
                                                    <label class="required" for="highlight${counter.index}"><s:message code="label.productedit.producthl" text="Product highlight"/></label>
                                                    <form:input id="highlight${counter.index}" path="descriptions[${counter.index}].productHighlight"/>
                                                    <form:errors path="descriptions[${counter.index}].productHighlight" cssClass="error"/>
                                                </div>
                                                <div class="product-edit-wide">
                                                    <label class="required" id="productDescriptionLabel${counter.index}" for="descriptions${counter.index}.description"><s:message code="label.productedit.productdesc" text="Product description"/></label>
                                                    <textarea rows="8" id="descriptions${counter.index}.description" name="descriptions[${counter.index}].description"
                                                              aria-labelledby="productDescriptionLabel${counter.index}" data-rich-text><c:out value="${description.description}"/></textarea>
                                                </div>
                                                <div>
                                                    <label class="required" for="metaTitle${counter.index}"><s:message code="label.product.title" text="Product title"/></label>
                                                    <form:input id="metaTitle${counter.index}" path="descriptions[${counter.index}].metatagTitle"/>
                                                    <form:errors path="descriptions[${counter.index}].metatagTitle" cssClass="error"/>
                                                </div>
                                                <div>
                                                    <label class="required" for="metaDescription${counter.index}"><s:message code="label.metatags.description" text="Metatag description"/></label>
                                                    <form:input id="metaDescription${counter.index}" path="descriptions[${counter.index}].metatagDescription" data-vertex-tax-category="true"/>
                                                    <form:errors path="descriptions[${counter.index}].metatagDescription" cssClass="error"/>
                                                </div>
                                            </div>
                                            <form:hidden path="descriptions[${counter.index}].language.id"/>
                                            <form:hidden path="descriptions[${counter.index}].language.code"/>
                                            <form:hidden path="descriptions[${counter.index}].id"/>
                                            <form:hidden path="descriptions[${counter.index}].metatagKeywords"/>
                                            <form:hidden path="descriptions[${counter.index}].productExternalDl"/>
                                        </section>
                                    </c:forEach>
                                </section>

                                <section class="product-edit-card" aria-labelledby="product-measurements-heading">
                                    <h4 id="product-measurements-heading">Shipping and measurements</h4>
                                    <div class="product-edit-fields">
                                        <div class="product-edit-checks product-edit-wide">
                                            <label><form:checkbox path="product.productShipeable"/> <s:message code="label.product.shipeable" text="Product will be shipped"/></label>
                                        </div>
                                        <div>
                                            <label for="weight"><s:message code="label.product.weight" text="Weight"/></label>
                                            <form:input id="weight" path="product.productWeight"/>
                                            <form:errors path="product.productWeight" cssClass="error"/>
                                        </div>
                                        <div>
                                            <label for="taxMeasurementUnit">O Series measurement unit</label>
                                            <form:select id="taxMeasurementUnit" path="product.taxMeasurementUnit" aria-describedby="taxMeasurementHelp">
                                                <form:option value="FLUID_OUNCES">Fluid ounces (fl oz)</form:option>
                                                <form:option value="POUNDS">Pounds (lb)</form:option>
                                            </form:select>
                                            <form:errors path="product.taxMeasurementUnit" cssClass="error"/>
                                        </div>
                                        <small class="form-text product-edit-wide" id="taxMeasurementHelp">Choose how O Series uses the Weight value. Fluid ounces are sent as volume and pounds as weight in kilograms.</small>
                                        <div>
                                            <label for="height"><s:message code="label.product.height" text="Height"/></label>
                                            <form:input id="height" path="product.productHeight"/>
                                            <form:errors path="product.productHeight" cssClass="error"/>
                                        </div>
                                        <div>
                                            <label for="width"><s:message code="label.product.width" text="Width"/></label>
                                            <form:input id="width" path="product.productWidth"/>
                                            <form:errors path="product.productWidth" cssClass="error"/>
                                        </div>
                                        <div>
                                            <label for="length"><s:message code="label.product.length" text="Length"/></label>
                                            <form:input id="length" path="product.productLength"/>
                                            <form:errors path="product.productLength" cssClass="error"/>
                                        </div>
                                    </div>
                                </section>

                                <section class="product-edit-card" aria-labelledby="product-tax-heading">
                                    <h4 id="product-tax-heading">Tax settings</h4>
                                    <div class="product-edit-fields">
                                        <div>
                                            <label for="productTaxClass"><s:message code="label.taxclass" text="Tax class"/></label>
                                            <form:select id="productTaxClass" items="${taxClasses}" itemValue="id" itemLabel="code" path="product.taxClass.id"/>
                                        </div>
                                    </div>
                                </section>
                            </div>

                            <div class="product-edit-actions">
                                <c:if test="${product.product.id!=null && product.product.id>0}">
                                    <button type="submit" class="btn" form="duplicate-product-form"><s:message code="label.product.createsimilar" text="Create similar product"/></button>
                                </c:if>
                                <button type="submit" class="btn btn-success"><s:message code="button.label.submit2" text="Submit"/></button>
                            </div>
                        </form:form>
                        
                  <c:if test="${product.product.id!=null && product.product.id>0}">      
                  <c:url var="createSimilar" value="/admin/products/product/duplicate.html"/>
                  <form:form id="duplicate-product-form" method="POST" enctype="multipart/form-data" modelAttribute="product" action="${createSimilar}">
							<input type="hidden" name="productId" value="${product.product.id}" />

                   </form:form>
                   </c:if>
                   
                   
                   
                   
                   	    
                        
      				</div>
      					

      			     
      			     


      			     
      			     
    


   					</div>


  					</div>

				</div>
