<%@ taglib uri="jakarta.tags.core" prefix="c"%>
<%@ taglib uri="jakarta.tags.functions" prefix="fn"%>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s"%>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form"%>
<%@ taglib uri="/WEB-INF/shopizer-tags.tld" prefix="sm" %>   

<%@ page session="false" pageEncoding="UTF-8" %>



<script>
    function removeFile(id, button) {
        button.disabled = true;
        $('#fileRemovalError').hide();
        $.post('<c:url value="/admin/products/product/removeDigitalProduct.html" />', {fileId: id}, null, 'json')
            .done(function (result) {
                if (![0, 9999].includes(result.response.status)) {
                    $('#fileRemovalError').show();
                    return;
                }
                $('#productControlRemove').remove();
                $('#fileControl').html('<label for="file">Downloadable file</label><input class="form-control" id="file" name="file" type="file" multiple>');
                $(document.getElementById('store.success')).show();
            })
            .fail(function () { $('#fileRemovalError').show(); })
            .always(function () { button.disabled = false; });
    }
</script>
<jsp:include page="/common/adminTabs.jsp" />
<div class="catalogue-page">
    <c:set value="${product.id}" var="productId" scope="request" />
    <jsp:include page="/pages/admin/products/product-menu.jsp" />
    <c:url var="saveProductFile" value="/admin/products/product/saveDigitalProduct.html" />
    <form:form method="POST" enctype="multipart/form-data" modelAttribute="productFiles" action="${saveProductFile}" cssClass="admin-page-card catalogue-form">
        <h3><s:message code="label.product.digitalproduct" text="Digital product" /> · <c:out value="${product.sku}" /></h3>
        <form:errors path="*" cssClass="alert alert-danger alert-error" element="div" />
        <p id="store.success" class="alert alert-success" role="status" style="${empty success ? 'display:none' : ''}">
            <s:message code="message.success" text="Saved successfully" />
        </p>
        <input type="hidden" name="product.id" value="${product.id}">
        <p id="fileRemovalError" class="alert alert-danger" role="alert" style="display:none">
            <s:message code="message.error" text="The file could not be removed" />
        </p>
        <div id="fileControl">
            <c:choose>
                <c:when test="${empty digitalProduct}">
                    <label for="file">Downloadable file</label>
                    <input class="form-control" id="file" name="file" type="file" multiple>
                </c:when>
                <c:otherwise>
                    <a id="fileLink" href="<sm:adminProductDownload digitalProduct="${digitalProduct}" />"><c:out value="${digitalProduct.productFileName}" /></a>
                </c:otherwise>
            </c:choose>
        </div>
        <div class="admin-page-actions catalogue-heading">
            <c:if test="${not empty digitalProduct}">
                <div id="productControlRemove">
                    <button type="button" class="btn btn-outline-danger" onclick="removeFile('${digitalProduct.id}', this)">
                        <s:message code="label.generic.remove" text="Remove" />
                    </button>
                </div>
            </c:if>
            <button type="submit" class="btn btn-primary">Save file</button>
        </div>
    </form:form>
</div>
