<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ taglib uri="jakarta.tags.functions" prefix="fn" %>
<%@ taglib uri="http://www.springframework.org/tags" prefix="s" %>
<%@ taglib uri="http://www.springframework.org/security/tags" prefix="sec" %>
<%@ page session="false" %>

<c:set var="activeStore" value="${requestScope.ADMIN_STORE}" />
<c:if test="${not empty activeStore}">
    <c:choose>
        <c:when test="${currentMenu.code eq 'catalogue'}">
            <sec:authorize access="hasRole('SUPERADMIN') and hasRole('PRODUCTS')" var="canSwitchStore" />
        </c:when>
        <c:otherwise>
            <sec:authorize access="hasRole('SUPERADMIN') and hasRole('SHIPPING')" var="canSwitchStore" />
        </c:otherwise>
    </c:choose>
    <section class="admin-store-context" aria-label="Store selection">
        <div class="admin-store-current text-break">
            <span><s:message code="label.admin.store.active" text="Active store" /></span>
            <strong><c:out value="${activeStore.storename}" /></strong>
            <small><c:out value="${activeStore.code}" /></small>
        </div>
        <c:if test="${canSwitchStore and fn:length(adminStoreChoices) gt 1}">
            <form action="<c:url value='/admin/store/switch.html' />" method="post"
                  class="admin-store-switch">
                <input type="hidden" name="section" value="<c:out value='${currentMenu.code}' />">
                <input type="hidden" name="adminStoreContext" value="<c:out value='${requestScope.adminStoreContext}' />">
                <s:message var="chooseStore" code="label.admin.store.choose" text="Choose another store" />
                <label class="form-label mb-0" for="admin-active-store">
                    <s:message code="label.admin.store.select" text="Select the store to manage" />
                </label>
                <select class="form-select selection-prompt" id="admin-active-store" name="storeId" required>
                    <option value="" selected disabled><c:out value="${chooseStore}" /></option>
                    <c:forEach var="choice" items="${adminStoreChoices}">
                        <c:if test="${choice.id ne activeStore.id}">
                            <option value="<c:out value='${choice.id}' />"><c:out value="${choice.storename} (${choice.code})" /></option>
                        </c:if>
                    </c:forEach>
                </select>
                <button type="submit" class="btn btn-primary"><s:message code="label.admin.store.switch" text="Switch store" /></button>
            </form>
        </c:if>
    </section>
</c:if>
