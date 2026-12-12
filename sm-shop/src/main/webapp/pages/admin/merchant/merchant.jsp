<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>

<%@ page session="false" %>


    <link href="<c:url value="/resources/css/bootstrap/css/datepicker.css" />" rel="stylesheet"></link>
	<script src="<c:url value="/resources/js/bootstrap/bootstrap-datepicker.js" />"></script>


<script>


$(document).ready(function() {

	if($("#code").val()=="") {
		$('#store-save').addClass('disabled');
	}

	
	<c:choose>
	<c:when test="${store.storestateprovince!=null && store.storestateprovince!=''}">
		$('.zone-list').hide();          
		$('#storestateprovince').show(); 
		$('#storestateprovince').val('<c:out value="${store.storestateprovince}"/>');
	</c:when>
	<c:otherwise>
		$('.zone-list').show();           
		$('#storestateprovince').hide();
		getZones('<c:out value="${store.country.isoCode}" />'); 
	</c:otherwise>
	</c:choose>

	$(".country-list").change(function() {
		getZones($(this).val());
    })


});

$.fn.addItems = function(data) {
    $(".zone-list > option").remove();
        return this.each(function() {
            var list = this;
            $.each(data, function(index, itemData) {
                var option = new Option(itemData.name, itemData.code);
                list.add(option);
            });
     });
};

function getZones(countryCode){

	var url = '<c:url value="/admin/reference/provinces.html"/>?lang=<c:out value="${requestScope.LANGUAGE.code}"/>';	

	$.ajax({
	  type: 'POST',
	  url: url,
	  data: 'countryCode=' + countryCode,
	  dataType: 'json',
	  success: function(response){

			var status = isc.XMLTools.selectObjects(response, "/response/status");
			if(status==0 || status ==9999) {
				
				var data = isc.XMLTools.selectObjects(response, "/response/data");
				if(data && data.length>0) {
					
					$('.zone-list').show();  
					$('#storestateprovince').hide();
					$(".zone-list").addItems(data);
					<c:if test="${store.zone!=null}">
						$('.zone-list').val('<c:out value="${store.zone.code}"/>');
						$('#storestateprovince').val('');
					</c:if>
				} else {
					$('.zone-list').hide();             
					$('#storestateprovince').show();
					<c:if test="${store.storestateprovince!=null}">
						$('#storestateprovince').val('<c:out value="${store.storestateprovince}"/>');
					</c:if>
				}
			} else {
				$('.zone-list').hide();             
				$('#storestateprovince').show();
			}

	  
	  },
	  error: function(xhr, textStatus, errorThrown) {
	  	alert('error ' + errorThrown);
	  }
	  
	});
}



function validateCode() {
	$('#checkCodeStatus').html('<img src="<c:url value="/resources/img/ajax-loader.gif" />" alt="">');
	$('#checkCodeStatus').show();
	var storeCode = $("#code").val();
	var id = $("#id").val();
	checkCode(storeCode,id,'<c:url value="/admin/store/checkStoreCode.html" />');
}

function callBackCheckCode(msg,code) {
	
	if(code==0) {
		$('#store-save').removeClass('disabled');
	}
	if(code==9999) {

		$('#checkCodeStatus').html('<font color="green"><s:message code="message.code.available" text="This code is available"/></font>');
		$('#checkCodeStatus').show();
		$('#store-save').removeClass('disabled');
	}
	if(code==9998) {

		$('#checkCodeStatus').html('<font color="red"><s:message code="message.code.exist" text="This code already exist"/></font>');
		$('#checkCodeStatus').show();
		$('#store-save').addClass('disabled');
	}
	
}


</script>


<jsp:include page="/common/adminTabs.jsp" />
<c:url var="merchant" value="/admin/store/save.html" />

<form:form method="POST" modelAttribute="store" action="${merchant}" cssClass="admin-page">
    <h3>
        <c:choose>
            <c:when test="${empty store.id}">
                <s:message code="menu.create-store" text="Create store" />
            </c:when>
            <c:otherwise>
                <s:message code="label.store.title" text="Merchant store" />
            </c:otherwise>
        </c:choose>
    </h3>
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
    </c:if>

    <div class="admin-page-grid">
        <section class="admin-page-card" aria-labelledby="store-information-heading">
            <h4 id="store-information-heading"><s:message code="label.store.information" text="Store information" /></h4>
            <div class="admin-page-fields">
                <div>
                    <label class="form-label" for="storename"><s:message code="label.storename" text="Name" /></label>
                    <form:input id="storename" path="storename" cssClass="form-control" />
                    <form:errors path="storename" cssClass="error" />
                </div>
                <div>
                    <c:choose>
                        <c:when test="${store.code == 'DEFAULT'}">
                            <div class="form-label fw-semibold"><s:message code="label.storecode" text="Store code" /></div>
                            <div class="form-control-plaintext"><c:out value="${store.code}" /></div>
                            <form:hidden path="code" />
                        </c:when>
                        <c:otherwise>
                            <label class="form-label" for="code"><s:message code="label.storecode" text="Store code" /></label>
                            <form:input id="code" path="code" cssClass="form-control" onblur="validateCode()" aria-describedby="checkCodeStatus" />
                        </c:otherwise>
                    </c:choose>
                    <div id="checkCodeStatus" class="form-text" role="status" style="display: none;"></div>
                    <form:errors path="code" cssClass="error" />
                </div>
                <div>
                    <label class="form-label" for="storephone"><s:message code="label.storephone" text="Phone" /></label>
                    <form:input id="storephone" path="storephone" cssClass="form-control" inputmode="tel" />
                    <form:errors path="storephone" cssClass="error" />
                </div>
                <div>
                    <label class="form-label" for="storeEmailAddress"><s:message code="label.storeemailaddress" text="Email" /></label>
                    <form:input id="storeEmailAddress" path="storeEmailAddress" cssClass="form-control" inputmode="email" />
                    <form:errors path="storeEmailAddress" cssClass="error" />
                </div>
            </div>
        </section>

        <section class="admin-page-card" aria-labelledby="store-address-heading">
            <h4 id="store-address-heading"><s:message code="label.generic.address" text="Address" /></h4>
            <div class="admin-page-fields">
                <div class="admin-page-wide">
                    <label class="form-label" for="storeaddress"><s:message code="label.storeaddress" text="Address" /></label>
                    <form:input id="storeaddress" path="storeaddress" cssClass="form-control" />
                    <form:errors path="storeaddress" cssClass="error" />
                </div>
                <div>
                    <label class="form-label" for="storecity"><s:message code="label.storecity" text="City" /></label>
                    <form:input id="storecity" path="storecity" cssClass="form-control" />
                    <form:errors path="storecity" cssClass="error" />
                </div>
                <div>
                    <label class="form-label" for="store-country"><s:message code="label.storecountry" text="Store country" /></label>
                    <form:select id="store-country" path="country.isoCode" cssClass="form-select country-list">
                        <form:options items="${countries}" itemValue="isoCode" itemLabel="name" />
                    </form:select>
                    <form:errors path="country" cssClass="error" />
                </div>
                <div>
                    <div id="store-zone-label" class="form-label fw-semibold"><s:message code="label.storezone" text="Store state / province" /></div>
                    <form:select path="zone.code" cssClass="form-select zone-list" aria-labelledby="store-zone-label" />
                    <input type="text" class="form-control" id="storestateprovince" name="storestateprovince"
                           value="<c:out value='${store.storestateprovince}' />" aria-labelledby="store-zone-label">
                    <form:errors path="zone.code" cssClass="error" />
                </div>
                <div>
                    <label class="form-label" for="storepostalcode"><s:message code="label.storepostalcode" text="Postal code" /></label>
                    <form:input id="storepostalcode" path="storepostalcode" cssClass="form-control" />
                    <form:errors path="storepostalcode" cssClass="error" />
                </div>
            </div>
        </section>

        <section class="admin-page-card" aria-labelledby="store-region-heading">
            <h4 id="store-region-heading"><s:message code="label.store.regional.settings" text="Regional settings" /></h4>
            <div class="admin-page-fields">
                <fieldset class="admin-page-wide">
                    <legend class="form-label fs-6 fw-semibold"><s:message code="label.supportedlanguages" text="Supported languages" /></legend>
                    <div class="admin-check-options">
                        <form:checkboxes path="languages" items="${languages}" itemValue="id" itemLabel="code" />
                    </div>
                    <form:errors path="languages" cssClass="error" />
                </fieldset>
                <div>
                    <label class="form-label" for="store-default-language"><s:message code="label.defaultlanguage" text="Default language" /></label>
                    <form:select id="store-default-language" path="defaultLanguage.id" cssClass="form-select" items="${languages}" itemValue="id" itemLabel="code" />
                </div>
                <div>
                    <label class="form-label" for="store-currency"><s:message code="label.currency" text="Currency" /></label>
                    <form:select id="store-currency" path="currency.id" cssClass="form-select" items="${currencies}" itemValue="id" itemLabel="code" />
                </div>
                <div class="form-check admin-page-wide">
                    <form:checkbox id="currencyFormatNational" path="currencyFormatNational" cssClass="form-check-input" aria-describedby="currencyFormatNational-help" />
                    <label class="form-check-label" for="currencyFormatNational"><s:message code="label.store.currency.format" text="National currency format" /></label>
                    <div class="form-text" id="currencyFormatNational-help"><s:message code="label.store.currency.format.help" text="Use the national currency display format." /></div>
                </div>
                <div>
                    <label class="form-label" for="weightunitcode"><s:message code="label.store.weightunit" text="Weight units" /></label>
                    <form:select id="weightunitcode" path="weightunitcode" cssClass="form-select" items="${weights}" itemValue="code" itemLabel="name" />
                </div>
                <div>
                    <label class="form-label" for="seizeunitcode"><s:message code="label.store.sizeunits" text="Size units" /></label>
                    <form:select id="seizeunitcode" path="seizeunitcode" cssClass="form-select" items="${sizes}" itemValue="code" itemLabel="name" />
                </div>
            </div>
        </section>

        <section class="admin-page-card" aria-labelledby="store-site-heading">
            <h4 id="store-site-heading"><s:message code="label.store.website.settings" text="Website settings" /></h4>
            <div class="admin-page-fields">
                <div class="admin-page-wide">
                    <label class="form-label" for="domainName"><s:message code="label.store.baseurl" text="Store base URL" /></label>
                    <form:input id="domainName" path="domainName" cssClass="form-control" inputmode="url" />
                    <form:errors path="domainName" cssClass="error" />
                </div>
                <div class="admin-page-wide">
                    <label class="form-label" for="dateBusinessSince"><s:message code="label.store.inbusinesssince" text="Website operating since" /></label>
                    <input id="dateBusinessSince" name="dateBusinessSince" value="<c:out value='${store.dateBusinessSince}' />"
                           class="form-control" type="text" data-date-format="<%=com.salesmanager.core.business.constants.Constants.DEFAULT_DATE_FORMAT%>"
                           data-datepicker="datepicker">
                    <form:errors path="dateBusinessSince" cssClass="error" />
                </div>
                <div class="form-check admin-page-wide">
                    <form:checkbox id="useCache" path="useCache" cssClass="form-check-input" />
                    <label class="form-check-label" for="useCache"><s:message code="label.store.useCache" text="Use cache" /></label>
                </div>
            </div>
        </section>
    </div>

    <form:hidden path="id" />
    <form:hidden path="storeLogo" />
    <form:hidden path="storeTemplate" />

    <div class="admin-page-actions">
        <button type="submit" class="btn btn-success" id="store-save"><s:message code="button.label.submit" text="Save" /></button>
    </div>
</form:form>
