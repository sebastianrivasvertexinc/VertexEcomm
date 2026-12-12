<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" %>

<jsp:include page="/common/adminRichText.jsp"/>
<script src="<c:url value="/resources/js/jquery.alphanumeric.pack.js" />"></script>

	<script type="text/javascript">

	$(function(){
		$('#order').numeric();
		if($("#code").val()=="") {
			$('.btn').addClass('disabled');
		}
		<c:forEach items="${category.descriptions}" var="description" varStatus="counter">
			$("#name${counter.index}").friendurl({id : 'seUrl${counter.index}'});
		</c:forEach>
	});

	function validateCode(input) {
		$('#checkCodeStatus').html('<img src="<c:url value="/resources/img/ajax-loader.gif" />');
		$('#checkCodeStatus').show();
		var code = $("#code").val();
		var id = $("#id").val();
		checkCode(code,id,'<c:url value="/admin/categories/checkCategoryCode.html" />');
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
<c:url var="catalogueSave" value="/admin/categories/save.html" />
<div class="catalogue-page">
    <header class="catalogue-heading">
        <h3>
            <c:choose>
                <c:when test="${category.category.id gt 0}"><s:message code="label.category.editcategory" text="Edit category" /></c:when>
                <c:otherwise><s:message code="label.category.createcategory" text="Create category" /></c:otherwise>
            </c:choose>
        </h3>
        <a class="btn btn-outline-secondary" href="<c:url value='/admin/categories/categories.html' />"><s:message code="label.categories.title" text="Categories" /></a>
    </header>
    <form:form method="POST" modelAttribute="category" action="${catalogueSave}" cssClass="catalogue-form">
        <form:errors path="*" cssClass="alert alert-danger alert-error" element="div" />
        <div id="store.success" class="alert alert-success" role="status" style="${empty success ? 'display:none' : ''}">
            <s:message code="message.success" text="Saved successfully" />
        </div>
        <div id="store.error" class="alert alert-danger" role="alert" style="display:none">
            <s:message code="message.error" text="The request could not be completed" />
        </div>
        <div class="admin-page-grid">
            <section class="admin-page-card">
                <h4>Category settings</h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="code"><s:message code="label.category.code" text="Category code" /></label>
                        <form:input id="code" path="category.code" cssClass="form-control highlight" onblur="validateCode(this)" />
                        <div id="checkCodeStatus" role="status" style="display:none"></div>
                        <form:errors path="category.code" cssClass="error" />
                    </div>
                    <div>
                        <label for="parentCategory"><s:message code="label.category.parentcategory" text="Parent category" /></label>
                        <s:message code="label.category.root" text="Root" var="rootLabel" />
                        <form:select id="parentCategory" path="category.parent.id" cssClass="form-select">
                            <form:option value="-1" label="${rootLabel}" />
                            <form:options items="${categories}" itemValue="category.id" itemLabel="descriptions[0].name" />
                        </form:select>
                        <form:errors path="category.parent.id" cssClass="error" />
                    </div>
                    <div>
                        <label for="order"><s:message code="label.entity.order" text="Sort order" /></label>
                        <form:input id="order" path="category.sortOrder" cssClass="form-control" />
                        <form:errors path="category.sortOrder" cssClass="error" />
                    </div>
                </div>
            </section>
            <section class="admin-page-card">
                <h4>Storefront visibility</h4>
                <div class="admin-page-fields">
                    <div>
                        <label class="catalogue-check" for="categoryVisible"><form:checkbox path="category.visible" id="categoryVisible" /> <s:message code="label.entity.visible" text="Visible" /></label>
                        <form:errors path="category.visible" cssClass="error" />
                    </div>
                    <div>
                        <label class="catalogue-check" for="categoryFeatured"><form:checkbox path="category.featured" id="categoryFeatured" /> <s:message code="label.entity.featured" text="Featured category" /></label>
                        <form:errors path="category.featured" cssClass="error" />
                    </div>
                </div>
            </section>
        </div>
        <c:forEach items="${category.descriptions}" var="description" varStatus="counter">
            <section class="admin-page-card">
                <h4>Storefront content <span class="catalogue-language"><c:out value="${description.language.code}" /></span></h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="name${counter.index}"><s:message code="label.productedit.categoryname" text="Category name" /></label>
                        <form:input id="name${counter.index}" path="descriptions[${counter.index}].name" cssClass="form-control highlight" />
                        <form:errors path="descriptions[${counter.index}].name" cssClass="error" />
                    </div>
                    <div>
                        <label for="categoryHighlight${counter.index}"><s:message code="label.category.highlight" text="Category highlight" /></label>
                        <form:input id="categoryHighlight${counter.index}" path="descriptions[${counter.index}].categoryHighlight" cssClass="form-control" />
                        <form:errors path="descriptions[${counter.index}].categoryHighlight" cssClass="error" />
                    </div>
                    <div>
                        <label for="seUrl${counter.index}"><s:message code="label.sefurl" text="Search-friendly URL" /></label>
                        <form:input id="seUrl${counter.index}" path="descriptions[${counter.index}].seUrl" cssClass="form-control highlight" />
                        <form:errors path="descriptions[${counter.index}].seUrl" cssClass="error" />
                    </div>
                    <div class="admin-page-wide">
                        <label for="descriptions[${counter.index}].description"><s:message code="label.category.categorydescription" text="Category description" /></label>
                        <textarea rows="8" data-rich-text id="descriptions[${counter.index}].description" name="descriptions[${counter.index}].description"><c:out value="${description.description}"/></textarea>
                    </div>
                </div>
                <details class="catalogue-details">
                    <summary>Search metadata</summary>
                    <div class="admin-page-fields">
                        <div>
                            <label for="metaTitle${counter.index}"><s:message code="label.category.title" text="Meta title" /></label>
                            <form:input id="metaTitle${counter.index}" path="descriptions[${counter.index}].metatagTitle" cssClass="form-control" />
                            <form:errors path="descriptions[${counter.index}].metatagTitle" cssClass="error" />
                        </div>
                        <div>
                            <label for="metaKeywords${counter.index}"><s:message code="label.metatags.keywords" text="Meta keywords" /></label>
                            <form:input id="metaKeywords${counter.index}" path="descriptions[${counter.index}].metatagKeywords" cssClass="form-control" />
                            <form:errors path="descriptions[${counter.index}].metatagKeywords" cssClass="error" />
                        </div>
                        <div>
                            <label for="metaDescription${counter.index}"><s:message code="label.metatags.description" text="Meta description" /></label>
                            <form:input id="metaDescription${counter.index}" path="descriptions[${counter.index}].metatagDescription" cssClass="form-control" />
                            <form:errors path="descriptions[${counter.index}].metatagDescription" cssClass="error" />
                        </div>
                    </div>
                </details>
            </section>
            <form:hidden path="descriptions[${counter.index}].language.code" />
            <form:hidden path="descriptions[${counter.index}].id" />
        </c:forEach>
        <form:hidden path="category.id" />
        <div class="admin-page-actions"><button type="submit" class="btn btn-primary">Save changes</button></div>
    </form:form>
</div>
