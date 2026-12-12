<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" pageEncoding="UTF-8" %>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form" %>
<jsp:include page="/common/adminTabs.jsp" />
<c:url var="uploadUrl" value="/admin/content/static/saveFiles.html" />
<s:message code="label.content.files" text="File library" var="listTitle" />
<div class="catalogue-page content-media-library">
    <form:form method="POST" enctype="multipart/form-data" modelAttribute="contentFiles" action="${uploadUrl}"
               cssClass="admin-page-card catalogue-form">
        <h3><s:message code="button.label.upload.files" text="Upload files" /></h3>
        <form:errors path="*" cssClass="alert alert-danger" element="div" />
        <c:if test="${not empty success}">
            <p class="alert alert-success" role="status"><s:message code="message.success" text="Upload complete" /></p>
        </c:if>
        <div class="catalogue-filters">
            <label>
                Choose files
                <input class="form-control" id="file" name="file" type="file" multiple required>
            </label>
            <button type="submit" class="btn btn-primary"><s:message code="button.label.upload" text="Upload" /></button>
        </div>
    </form:form>
    <admin:catalogueList title="${listTitle}" endpoint="/admin/content/static/page.html"
                         remove="/admin/content/static/removeFile.html"
                         entity="name" asset="path" emptyMessage="No files uploaded yet."
                         columns="name:label.entity.name,mimeType:label.entity.type" />
</div>
