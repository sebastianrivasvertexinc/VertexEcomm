<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="/WEB-INF/shopizer-tags.tld" prefix="sm" %>			


<%@ page session="false" %>			

<link href="<c:url value="/resources/css/bootstrap/css/datepicker.css" />" rel="stylesheet"></link>
<script src="<c:url value="/resources/js/bootstrap/bootstrap-datepicker.js" />"></script>

<jsp:include page="/common/adminRichText.jsp"/>
<script src="<c:url value="/resources/js/jquery.formatCurrency-1.4.0.js" />"></script>
<script src="<c:url value="/resources/js/jquery.alphanumeric.pack.js" />"></script>
<script src="<c:url value="/resources/js/adminFunctions.js" />"></script>

<script type="text/javascript">

	
	$(function(){		
		$('#order').numeric();
		
		if($("#code").val()=="") {
			$('.btn').addClass('disabled');
		}

		<c:forEach items="${manufacturer.descriptions}" var="description" varStatus="counter">		
			$("#name${counter.index}").friendurl({id : 'url${counter.index}'});
		</c:forEach>
	});

	
	function removeImage(imageId){
			$("#store.error").show();
			$.ajax({
			  type: 'POST',
			  url: '<c:url value="/admin/manufacturers/manufacturer/removeImage.html"/>',
			  data: 'imageId=' + imageId,
			  dataType: 'json',
			  success: function(response){
		
					var status = isc.XMLTools.selectObjects(response, "/response/status");
					if(status==0 || status ==9999) {
						
						//remove delete
						$("#imageControlRemove").html('');
						//add field
						$("#imageControl").html('<input class=\"input-file\" id=\"image\" name=\"image\" type=\"file\">');
						$(".alert-success").show();
						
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
	
	
	
	function validateCode() {
		$('#checkCodeStatus').html('<img src="<c:url value="/resources/img/ajax-loader.gif" />');
		$('#checkCodeStatus').show();
		var code = $("#code").val();
		var id = $("#id").val();
		checkCode(code,id,'<c:url value="/admin/manufacturer/checkCode.html" />');
	}
	
	function callBackCheckCode(msg,code) {
		console.log(code);
		if(code==0) {
			$('.btn').removeClass('disabled');
		}
		if(code==9999) {

			$('#checkCodeStatus').html('<font color="green"><s:message code="message.code.available" text="This code is available"/></font>');
			$('#checkCodeStatus').show();
			$('.btn').removeClass('disabled');
		}
		if(code==9998) {

			$('#checkCodeStatus').html('<font color="red"><s:message code="message.code.exist" text="This code already exist"/></font>');
			$('#checkCodeStatus').show();
			$('.btn').addClass('disabled');
		}
		
	}
	
	
</script>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="catalogueSave" value="/admin/catalogue/manufacturer/save.html" />
<div class="catalogue-page">
    <header class="catalogue-heading">
        <h3>
            <c:choose>
                <c:when test="${manufacturer.manufacturer.id gt 0}"><s:message code="label.manufacturer.edit" text="Edit manufacturer" /></c:when>
                <c:otherwise><s:message code="label.manufacturer.create" text="Create manufacturer" /></c:otherwise>
            </c:choose>
        </h3>
        <a class="btn btn-outline-secondary" href="<c:url value='/admin/catalogue/manufacturer/list.html' />"><s:message code="menu.manufacturer-list" text="Manufacturers" /></a>
    </header>
    <form:form method="POST" modelAttribute="manufacturer" action="${catalogueSave}" cssClass="catalogue-form" enctype="multipart/form-data" data-image-upload="true">
        <form:errors path="*" cssClass="alert alert-danger alert-error" element="div" />
        <div id="store.success" class="alert alert-success" role="status" style="${empty success ? 'display:none' : ''}">
            <s:message code="message.success" text="Saved successfully" />
        </div>
        <div id="store.error" class="alert alert-danger" role="alert" style="display:none">
            <s:message code="message.error" text="The request could not be completed" />
        </div>
        <form:hidden path="manufacturer.id" />
        <section class="admin-page-card">
            <h4>Manufacturer settings</h4>
            <div class="admin-page-fields">
                <div>
                    <label for="code"><s:message code="label.entity.code" text="Code" /></label>
                    <form:input id="code" path="code" cssClass="form-control highlight" onblur="validateCode()" />
                    <div id="checkCodeStatus" role="status" style="display:none"></div>
                    <form:errors path="code" cssClass="error" />
                </div>
                <div>
                    <label for="order"><s:message code="label.manufactureredit.manufacturerorder" text="Sort order" /></label>
                    <form:input id="order" path="order" cssClass="form-control" />
                    <form:errors path="order" cssClass="error" />
                </div>
            </div>
        </section>
        <c:forEach items="${manufacturer.descriptions}" var="description" varStatus="counter">
            <section class="admin-page-card">
                <h4>Storefront content <span class="catalogue-language"><c:out value="${description.language.code}" /></span></h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="name${counter.index}"><s:message code="label.manufactureredit.manufacturername" text="Manufacturer name" /></label>
                        <form:input id="name${counter.index}" path="descriptions[${counter.index}].name" cssClass="form-control highlight" />
                        <form:errors path="descriptions[${counter.index}].name" cssClass="error" />
                    </div>
                    <div>
                        <label for="title${counter.index}"><s:message code="label.manufactureredit.manufacturertitle" text="Manufacturer title" /></label>
                        <form:input id="title${counter.index}" path="descriptions[${counter.index}].title" cssClass="form-control" />
                        <form:errors path="descriptions[${counter.index}].title" cssClass="error" />
                    </div>
                    <div>
                        <label for="url${counter.index}"><s:message code="label.manufactureredit.manufacturerurl" text="Website URL" /></label>
                        <form:input id="url${counter.index}" path="descriptions[${counter.index}].url" cssClass="form-control" />
                        <form:errors path="descriptions[${counter.index}].url" cssClass="error" />
                    </div>
                    <div class="admin-page-wide">
                        <label for="descriptions${counter.index}.description"><s:message code="label.manufactureredit.manufacturerdescription" text="Manufacturer description" /></label>
                        <textarea rows="8" data-rich-text id="descriptions${counter.index}.description" name="descriptions[${counter.index}].description"><c:out value="${description.description}"/></textarea>
                    </div>
                </div>
            </section>
            <form:hidden path="descriptions[${counter.index}].language.id" />
            <form:hidden path="descriptions[${counter.index}].language.code" />
            <form:hidden path="descriptions[${counter.index}].id" />
        </c:forEach>
        <div class="admin-page-actions"><button type="submit" class="btn btn-primary">Save changes</button></div>
    </form:form>
</div>
