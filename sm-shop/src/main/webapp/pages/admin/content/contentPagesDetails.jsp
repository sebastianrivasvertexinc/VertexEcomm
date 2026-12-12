<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<%@ page session="false" pageEncoding="UTF-8" %>

<jsp:include page="/common/adminTabs.jsp" />
<jsp:include page="/common/adminRichText.jsp" />
<c:set var="contentKind" value="${boxes ? 'boxes' : 'pages'}" />
<c:url var="saveContent" value="/admin/content/${contentKind}/save.html" />
<c:url var="contentList" value="/admin/content/${contentKind}/list.html" />

<div class="catalogue-page">
    <header class="catalogue-heading">
        <h3>
            <c:choose>
                <c:when test="${not empty content.id}">Edit ${boxes ? 'box' : 'page'} · <c:out value="${content.code}" /></c:when>
                <c:otherwise>Create ${boxes ? 'box' : 'page'}</c:otherwise>
            </c:choose>
        </h3>
        <a class="btn btn-outline-secondary" href="${contentList}">Back to ${contentKind}</a>
    </header>
    <form:form method="POST" modelAttribute="content" action="${saveContent}" cssClass="catalogue-form">
        <form:errors path="*" cssClass="alert alert-danger" element="div" />
        <c:if test="${not empty success}">
            <p class="alert alert-success" role="status"><s:message code="message.success" text="Content saved" /></p>
        </c:if>
        <section class="admin-page-card">
            <h4>Settings</h4>
            <div class="admin-page-fields">
                <div>
                    <label for="code"><s:message code="label.entity.code" text="Code" /></label>
                    <form:input id="code" path="code" cssClass="form-control" />
                    <form:errors path="code" cssClass="error" />
                </div>
                <div>
                    <label for="order"><s:message code="label.entity.order" text="Sort order" /></label>
                    <form:input id="order" path="sortOrder" cssClass="form-control" />
                    <form:errors path="sortOrder" cssClass="error" />
                </div>
                <c:if test="${boxes}">
                    <div>
                        <label for="contentPosition"><s:message code="label.content.boxes.position" text="Box position" /></label>
                        <form:select id="contentPosition" path="contentPosition" cssClass="form-select">
                            <form:options items="${boxPositions}" />
                        </form:select>
                        <form:errors path="contentPosition" cssClass="error" />
                    </div>
                </c:if>
                <label class="catalogue-check" for="contentVisible">
                    <form:checkbox id="contentVisible" path="visible" /> <s:message code="label.entity.visible" text="Visible" />
                </label>
                <label class="catalogue-check" for="linkToMenu">
                    <form:checkbox id="linkToMenu" path="linkToMenu" /> <s:message code="label.content.page.displaymainmenu" text="Show in main menu" />
                </label>
            </div>
            <c:if test="${not boxes}">
                <c:choose>
                    <c:when test="${not empty productGroups}">
                        <div>
                            <label for="productGroup"><s:message code="label.product.customGroup.title" text="Product group" /></label>
                            <form:select id="productGroup" path="productGroup" cssClass="form-select">
                                <form:option value="" label="None" />
                                <form:options items="${productGroups}" itemValue="code" itemLabel="code" />
                            </form:select>
                            <form:errors path="productGroup" cssClass="error" />
                        </div>
                    </c:when>
                    <c:otherwise><form:hidden path="productGroup" /></c:otherwise>
                </c:choose>
            </c:if>
        </section>
        <c:forEach items="${content.descriptions}" var="description" varStatus="counter">
            <section class="admin-page-card">
                <h4>Content <span class="catalogue-language"><c:out value="${description.language.code}" /></span></h4>
                <div class="admin-page-fields">
                    <div>
                        <label for="name${counter.index}"><s:message code="label.entity.name" text="Name" /></label>
                        <form:input id="name${counter.index}" path="descriptions[${counter.index}].name" cssClass="form-control" />
                        <form:errors path="descriptions[${counter.index}].name" cssClass="error" />
                    </div>
                    <c:if test="${not boxes}">
                        <div>
                            <label for="seUrl${counter.index}"><s:message code="label.sefurl" text="Search-friendly URL" /></label>
                            <form:input id="seUrl${counter.index}" path="descriptions[${counter.index}].seUrl" cssClass="form-control" />
                            <form:errors path="descriptions[${counter.index}].seUrl" cssClass="error" />
                        </div>
                    </c:if>
                    <div class="admin-page-wide">
                        <label for="contentDescription${counter.index}"><s:message code="label.content.pages.page.content" text="Content" /></label>
                        <textarea id="contentDescription${counter.index}" name="descriptions[${counter.index}].description" rows="8" data-rich-text><c:out value="${description.description}" /></textarea>
                        <form:errors path="descriptions[${counter.index}].description" cssClass="error" />
                    </div>
                </div>
                <c:if test="${not boxes}">
                    <details class="catalogue-details">
                        <summary>Search metadata</summary>
                        <div class="admin-page-fields">
                            <div>
                                <label for="metatagTitle${counter.index}"><s:message code="label.generic.title" text="Meta title" /></label>
                                <form:input id="metatagTitle${counter.index}" path="descriptions[${counter.index}].metatagTitle" cssClass="form-control" />
                                <form:errors path="descriptions[${counter.index}].metatagTitle" cssClass="error" />
                            </div>
                            <div>
                                <label for="metatagKeywords${counter.index}"><s:message code="label.generic.keywords" text="Meta keywords" /></label>
                                <form:input id="metatagKeywords${counter.index}" path="descriptions[${counter.index}].metatagKeywords" cssClass="form-control" />
                                <form:errors path="descriptions[${counter.index}].metatagKeywords" cssClass="error" />
                            </div>
                            <div>
                                <label for="metatagDescription${counter.index}"><s:message code="label.content.metatag.description" text="Meta description" /></label>
                                <form:input id="metatagDescription${counter.index}" path="descriptions[${counter.index}].metatagDescription" cssClass="form-control" />
                                <form:errors path="descriptions[${counter.index}].metatagDescription" cssClass="error" />
                            </div>
                        </div>
                    </details>
                </c:if>
                <form:hidden path="descriptions[${counter.index}].language.code" />
                <form:hidden path="descriptions[${counter.index}].id" />
            </section>
        </c:forEach>
        <form:hidden path="id" />
        <div class="admin-page-actions"><button type="submit" class="btn btn-primary">Save changes</button></div>
    </form:form>
</div>
<c:if test="${not boxes}">
    <script>
        $(function () {
            <c:forEach items="${content.descriptions}" varStatus="counter">
                $('#name${counter.index}').friendurl({id: 'seUrl${counter.index}'});
            </c:forEach>
        });
    </script>
</c:if>
