<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="/WEB-INF/shopizer-tags.tld" prefix="sm" %>
<%@ page session="false" %>		



<script>
    function removeImage(id, button) {
        button.disabled = true;
        const error = $(document.getElementById('store.error')).hide();
        $.post('<c:url value="/admin/optionsvalues/removeImage.html" />', {optionId: id}, null, 'json')
            .done(function (result) {
                if (![0, 9999].includes(result.response.status)) {
                    error.show();
                    return;
                }
                $('#imageControlRemove').remove();
                $('#productOptionValueImage').val('');
                $('#imageControl').html('<label for="image">Upload an image</label><input class="form-control" id="image" name="image" type="file">');
                $(document.getElementById('store.success')).show();
            })
            .fail(function () { error.show(); })
            .always(function () { button.disabled = false; });
    }
</script>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="catalogueSave" value="/admin/options/saveOptionValue.html" />
<div class="catalogue-page">
    <header class="catalogue-heading">
        <h3>
            <c:choose>
                <c:when test="${optionValue.id gt 0}"><s:message code="label.product.productoptionvalue.edit.title" text="Edit option value" /></c:when>
                <c:otherwise><s:message code="label.product.productoptionvalue.create.title" text="Create option value" /></c:otherwise>
            </c:choose>
        </h3>
        <a class="btn btn-outline-secondary" href="<c:url value='/admin/options/optionvalues.html' />"><s:message code="catalogue.option-values" text="Option values" /></a>
    </header>
    <form:form method="POST" modelAttribute="optionValue" action="${catalogueSave}" cssClass="catalogue-form" enctype="multipart/form-data">
        <form:errors path="*" cssClass="alert alert-danger alert-error" element="div" />
        <div id="store.success" class="alert alert-success" role="status" style="${empty success ? 'display:none' : ''}">
            <s:message code="message.success" text="Saved successfully" />
        </div>
        <div id="store.error" class="alert alert-danger" role="alert" style="display:none">
            <s:message code="message.error" text="The request could not be completed" />
        </div>
        <div class="admin-page-grid">
            <section class="admin-page-card">
                <h4>Value details</h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="code"><s:message code="label.entity.code" text="Option value code" /></label>
                        <form:input id="code" path="code" cssClass="form-control highlight" />
                        <form:errors path="code" cssClass="error" />
                    </div>
                    <c:forEach items="${optionValue.descriptionsSettoList}" var="description" varStatus="counter">
                        <div>
                            <label for="name${counter.index}"><s:message code="label.product.productoptions.name" text="Value name" /> (<c:out value="${description.language.code}" />)</label>
                            <form:input id="name${counter.index}" path="descriptionsList[${counter.index}].name" cssClass="form-control" />
                            <form:errors path="descriptionsList[${counter.index}].name" cssClass="error" />
                            <form:hidden path="descriptionsList[${counter.index}].language.code" />
                            <form:hidden path="descriptionsList[${counter.index}].id" />
                        </div>
                    </c:forEach>
                </div>
            </section>
            <section class="admin-page-card">
                <h4>Image</h4>
                <div id="imageControl">
                    <c:choose>
                        <c:when test="${empty optionValue.productOptionValueImage}">
                            <label for="image">Upload an image</label>
                            <input class="form-control" id="image" name="image" type="file">
                        </c:when>
                        <c:otherwise>
                            <img src="<c:url value=""/><sm:contentImage imageName="${optionValue.productOptionValueImage}" imageType="PROPERTY"/>" width="80" alt="">
                        </c:otherwise>
                    </c:choose>
                </div>
                <c:if test="${not empty optionValue.productOptionValueImage}">
                    <div id="imageControlRemove">
                        <button class="btn btn-outline-danger btn-sm" type="button" onclick="removeImage('${optionValue.id}', this)">
                            <s:message code="label.generic.remove" text="Remove image" />
                        </button>
                    </div>
                </c:if>
            </section>
        </div>
        <form:hidden path="productOptionValueImage" />
        <form:hidden path="id" />
        <div class="admin-page-actions"><button type="submit" class="btn btn-primary">Save changes</button></div>
    </form:form>
</div>
