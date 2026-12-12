<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="/WEB-INF/shopizer-tags.tld" prefix="sm" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="saveBrandingImage" value="/admin/store/saveBranding.html" />
<c:url var="saveTemplate" value="/admin/store/saveTemplate.html" />

<section class="admin-page" aria-labelledby="store-branding-heading">
    <h3 id="store-branding-heading"><s:message code="menu.storeBranding" text="Store branding" /></h3>
    <div id="store-branding-success" class="alert alert-success ${empty success ? 'd-none' : ''}" role="status">
        <s:message code="message.success" text="Settings saved" />
    </div>
    <div id="store-logo-error" class="alert alert-danger ${empty error ? 'd-none' : ''}" role="alert">
        <s:message code="message.error" text="The store logo could not be updated." />
    </div>

    <div class="admin-page-grid">
        <form:form method="POST" enctype="multipart/form-data" action="${saveBrandingImage}" cssClass="admin-page-card"
                   aria-labelledby="store-logo-heading">
            <h4 id="store-logo-heading"><s:message code="label.storelogo" text="Store logo" /></h4>
            <c:if test="${not empty store.storeLogo}">
                <div id="store-logo-current">
                    <s:message var="storeLogoAlt" code="label.storelogo" text="Store logo" />
                    <img class="store-logo-preview" src="<c:url value=''/><sm:contentImage imageName='${store.storeLogo}' imageType='LOGO'/>"
                         alt="<c:out value='${storeLogoAlt}' />">
                    <div class="admin-page-actions">
                        <button type="button" class="btn btn-outline-secondary" id="store-logo-remove">
                            <s:message code="label.generic.remove" text="Remove" />
                        </button>
                    </div>
                </div>
            </c:if>
            <div id="store-logo-upload" class="${not empty store.storeLogo ? 'd-none' : ''}">
                <input class="form-control" id="file" name="file" type="file" aria-labelledby="store-logo-heading">
                <div class="admin-page-actions">
                    <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
                </div>
            </div>
        </form:form>

        <form:form method="POST" enctype="multipart/form-data" modelAttribute="store" action="${saveTemplate}"
                   cssClass="admin-page-card" aria-labelledby="store-theme-heading">
            <h4 id="store-theme-heading"><s:message code="label.store.template" text="Theme" /></h4>
            <form:select cssClass="form-select" path="storeTemplate" items="${templates}" aria-labelledby="store-theme-heading" />
            <div class="admin-page-actions">
                <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
            </div>
        </form:form>
    </div>
</section>

<script>
    $('#store-logo-remove').on('click', function () {
        var removeButton = $(this);
        removeButton.prop('disabled', true);
        $('#store-logo-error, #store-branding-success').addClass('d-none');

        $.post('<c:url value="/admin/store/removeImage.html" />', null, function (response) {
            var status = isc.XMLTools.selectObjects(response, '/response/status');
            if (status == 0 || status == 9999) {
                $('#store-logo-current').remove();
                $('#store-logo-upload, #store-branding-success').removeClass('d-none');
                $('#file').trigger('focus');
            } else {
                $('#store-logo-error').removeClass('d-none');
            }
        }, 'json').fail(function () {
            $('#store-logo-error').removeClass('d-none');
        }).always(function () {
            removeButton.prop('disabled', false);
        });
    });
</script>
