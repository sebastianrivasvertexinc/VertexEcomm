<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ page session="false" %>

<jsp:include page="/common/adminTabs.jsp" />
<c:url var="clearCache" value="/admin/cache/clear.html" />
<c:url var="reloadCache" value="/admin/cache/cacheManagement.html" />

<section class="admin-page" id="cache-management" aria-labelledby="cache-heading">
    <h3 id="cache-heading"><s:message code="menu.cache" text="Cache management" /></h3>
    <div class="alert alert-danger d-none" role="alert"><s:message code="message.error" text="An error occurred" /></div>
    <div class="admin-page-card">
        <c:choose>
            <c:when test="${empty keys}">
                <p class="mb-0"><s:message code="label.cache.empty" text="No cache entries for this store." /></p>
            </c:when>
            <c:otherwise>
                <div class="admin-table-scroll">
                    <table class="table table-hover">
                        <thead><tr>
                            <th scope="col"><s:message code="label.cache.key" text="Cache key" /></th>
                            <th scope="col" class="text-end"><s:message code="label.generic.actions" text="Actions" /></th>
                        </tr></thead>
                        <tbody>
                            <c:forEach items="${keys}" var="key">
                                <tr>
                                    <th scope="row"><c:out value="${key}" /></th>
                                    <td class="text-end">
                                        <button type="button" class="btn btn-outline-secondary" data-clear-cache
                                                data-cache-key="<c:out value='${key}' />"><s:message code="button.label.clear" text="Clear" /></button>
                                    </td>
                                </tr>
                            </c:forEach>
                        </tbody>
                    </table>
                </div>
            </c:otherwise>
        </c:choose>
        <div class="admin-page-actions">
            <button type="button" class="btn btn-outline-secondary" data-clear-cache><s:message code="button.label.clear.all" text="Clear all" /></button>
        </div>
    </div>
</section>

<script>
    $('#cache-management').on('click', '[data-clear-cache]', function () {
        var cachePage = $('#cache-management');
        var buttons = cachePage.find('[data-clear-cache]');
        var error = cachePage.find('[role="alert"]');
        var cacheKey = $(this).attr('data-cache-key');

        buttons.prop('disabled', true);
        error.addClass('d-none');
        cachePage.attr('aria-busy', 'true').showLoading();

        function showError() {
            cachePage.hideLoading().attr('aria-busy', 'false');
            buttons.prop('disabled', false);
            error.removeClass('d-none');
        }

        $.ajax({
            type: 'POST',
            url: '${clearCache}',
            data: cacheKey === undefined ? undefined : {cacheKey: cacheKey},
            dataType: 'json'
        }).done(function (result) {
            if (result.response.status == 9999) {
                window.location = '${reloadCache}';
            } else {
                showError();
            }
        }).fail(showError);
    });
</script>
