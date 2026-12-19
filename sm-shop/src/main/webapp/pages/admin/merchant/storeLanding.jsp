<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>

<jsp:include page="/common/adminRichText.jsp" />
<c:url var="storeSettings" value="/admin/store/store.html" />
<c:url var="saveLanding" value="/admin/store/saveLanding.html" />
<c:url var="editorCss" value="/resources/css/storefront-editor.css"><c:param name="v" value="3" /></c:url>
<link rel="stylesheet" href="${editorCss}">

<header class="d-flex flex-wrap justify-content-between align-items-start gap-3 mb-3">
    <div class="text-break">
        <h3 class="mb-1"><s:message code="menu.storeLanding" text="Store home page" /></h3>
        <p class="mb-0">
            <s:message code="label.storefront.homepage.editing" text="Editing the home page for {0} ({1})" htmlEscape="true">
                <s:argument value="${store.storename}" />
                <s:argument value="${store.code}" />
            </s:message>
        </p>
    </div>
    <div class="d-flex flex-wrap gap-2">
        <c:if test="${store.code ne 'DEFAULT'}">
            <sec:authorize access="hasRole('STORE') and hasRole('PRODUCTS') and hasRole('CONTENT')">
                <a class="btn" href="<c:url value='/admin/store/importHqLayout.html' />">Import HQ layout</a>
            </sec:authorize>
        </c:if>
        <a class="btn" href="${storeSettings}"><s:message code="label.storefront.homepage.back" text="Back to store settings" /></a>
    </div>
</header>

<c:if test="${not empty hqLayoutImported}">
    <div class="alert alert-success mb-3" role="status">
        HQ layout imported. <c:out value="${hqLayoutImported.content()}" /> content items and
        <c:out value="${hqLayoutImported.categories()}" /> categories copied.
        <c:if test="${hqLayoutImported.drafts() gt 0}">
            <c:out value="${hqLayoutImported.drafts()}" /> products were added as unavailable drafts.
        </c:if>
        <c:if test="${hqLayoutImported.unavailableAssets() gt 0}">
            <c:out value="${hqLayoutImported.unavailableAssets()}" /> HQ media files were unavailable. Review the imported artwork.
        </c:if>
    </div>
</c:if>

<sec:authorize access="hasRole('PRODUCTS')" var="canEditStorefront" />
<c:if test="${canEditStorefront}">
    <c:set var="showBrandingShortcut" value="${true}" />
    <%@ include file="/WEB-INF/jspf/admin/storefront-editor.jspf" %>
</c:if>

<%@ include file="/WEB-INF/jspf/admin/store-branding.jspf" %>

<s:hasBindErrors name="storeLanding"><c:set var="landingHasErrors" value="${true}" /></s:hasBindErrors>
<details class="admin-page-card" ${not canEditStorefront or landingHasErrors or not empty success ? 'open' : ''}>
    <summary><s:message code="label.storefront.landingpage" text="Landing page information" /></summary>
<form:form method="POST" modelAttribute="storeLanding" action="${saveLanding}" cssClass="admin-page">
    <form:errors path="*" cssClass="alert alert-danger" element="div" />
    <c:if test="${success != null}">
        <div class="alert alert-success" role="status"><s:message code="message.success" text="Settings saved" /></div>
    </c:if>

    <c:forEach items="${storeLanding.descriptions}" var="description" varStatus="counter">
        <section class="admin-page-card" aria-labelledby="store-language-${counter.index}">
            <h4 id="store-language-${counter.index}">
                <s:message code="label.generic.language" text="Language" /> (<c:out value="${description.language.code}" />)
            </h4>
            <div class="admin-page-fields">
                <div class="admin-page-wide">
                    <label class="form-label" for="title${counter.index}">
                        <s:message code="label.storefront.landingpage.title" text="Title" />
                    </label>
                    <form:input id="title${counter.index}" cssClass="form-control" path="descriptions[${counter.index}].title" />
                    <form:errors path="descriptions[${counter.index}].title" cssClass="error" />
                </div>
                <div>
                    <label class="form-label" for="description${counter.index}">
                        <s:message code="label.storefront.metatags.description" text="Tags description" />
                    </label>
                    <form:textarea id="description${counter.index}" cssClass="form-control" path="descriptions[${counter.index}].description" rows="5" />
                    <form:errors path="descriptions[${counter.index}].description" cssClass="error" />
                </div>
                <div>
                    <label class="form-label" for="keywords${counter.index}">
                        <s:message code="label.storefront.metatags.keywords" text="Keywords" />
                    </label>
                    <form:textarea id="keywords${counter.index}" cssClass="form-control" path="descriptions[${counter.index}].keywords" rows="5" />
                    <form:errors path="descriptions[${counter.index}].keywords" cssClass="error" />
                </div>
                <div class="admin-page-wide">
                    <label class="form-label" for="landing-content-${counter.index}">
                        <s:message code="label.storefront.storetext" text="Page content" />
                    </label>
                    <textarea id="landing-content-${counter.index}" class="form-control" rows="8" data-rich-text
                              name="descriptions[${counter.index}].homePageContent"><c:out value="${description.homePageContent}" /></textarea>
                </div>
            </div>
            <form:hidden path="descriptions[${counter.index}].language.code" />
        </section>
    </c:forEach>

    <div class="admin-page-actions">
        <button type="submit" class="btn btn-success"><s:message code="button.label.submit" text="Save" /></button>
    </div>
</form:form>
</details>
