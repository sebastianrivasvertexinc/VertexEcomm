<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib tagdir="/WEB-INF/tags" prefix="admin" %>
<%@ page session="false" pageEncoding="UTF-8" %>
<jsp:include page="/common/adminLists.jsp" />
<div class="catalogue-page content-media-library">
    <admin:catalogueList title="Choose an image" endpoint="/admin/content/images/paging.html"
                         entity="name" asset="picture" pickImage="true" emptyMessage="No images uploaded yet."
                         columns="picture:label.product.image:image,name:label.entity.name" />
</div>
