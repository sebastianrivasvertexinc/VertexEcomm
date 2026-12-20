<%@ taglib uri="jakarta.tags.core" prefix="c" %>
<%@ page session="false" pageEncoding="UTF-8" %>
<jsp:include page="/common/adminTabs.jsp" />
<link rel="stylesheet" href="<c:url value='/resources/css/invoice-classifications.css?v=5'/>">
<section id="invoice-codes" data-url="<c:url value='/admin/products/invoice-classifications/'/>"
         data-header="<c:out value='${_csrf.headerName}'/>" data-token="<c:out value='${_csrf.token}'/>">
  <header class="admin-panel-header"><small>DEFAULT &nbsp; / &nbsp; CATALOG</small>
    <h2>Product invoice classifications</h2>
    <p>Checkout uses the physical-origin merchant and buyer type to select each invoice line's code.</p>
  </header>
  <c:choose>
    <c:when test="${requestScope.ADMIN_STORE.code ne 'DEFAULT'}">
      <p>Open this page from the DEFAULT store to manage the shared product catalog.</p>
    </c:when>
    <c:otherwise>
      <div class="ic-bar">
        <label>Product SKU <select id="ic-sku"></select></label>
        <label>Coverage <select id="ic-filter"><option value="">All routes</option><option value="missing">Missing shared codes</option></select></label>
        <button type="button" id="ic-suggest">Suggest codes</button>
        <button type="button" id="ic-examples">Load SKU examples</button>
      </div>
      <p id="ic-hint">Suggestions use local product descriptions and saved category labels. Review them before approval.</p>
      <section class="ic-drivers" aria-label="O Series taxability">
        <div class="ic-bar">
          <div><strong>O Series tax drivers</strong>
            <span id="ic-check" role="status"></span>
            <div id="ic-detail"></div>
          </div>
          <button type="button" id="ic-validate">Recheck drivers</button>
          <label>Quote inputs
            <select id="ic-mode"><option value="both">SKU and class</option><option value="sku">SKU only</option></select>
          </label>
          <button type="button" id="ic-test">Test calculation</button>
        </div>
        <small id="ic-basis"></small>
        <div id="ic-quote" role="status"></div>
      </section>
      <p role="status" aria-live="polite" id="ic-status">Loading classifications…</p>
      <div class="ic-scroll">
        <table><thead><tr><th>Invoice country</th><th>Buyer</th><th>Scheme</th><th>Code</th><th>Unit</th><th>Shared mapping</th></tr></thead>
          <tbody id="ic-lines"></tbody></table>
      </div>
      <p>Examples apply only to previews and sandbox checkout. Approved mappings take precedence over seller KPD and SAT values, then examples.
      Clear an approved code and unit to restore fallback behavior. Check shipping separately under SHIPPING.</p>
      <div class="ic-bar">
        <button type="button" id="ic-save" disabled>Approve and save</button>
        <button type="button" id="ic-reset">Discard edits</button>
        <button type="button" id="ic-export">Export approved CSV</button>
        <label>Import CSV for review <input type="file" accept=".csv,text/csv" id="ic-import"></label>
      </div>
      <details><summary>CSV format and rule coverage</summary>
        <p>Use one line per mapping, up to 5,000 lines. Import stages changes for approval across products.
        Keep leading zeros. Only plain, comma-separated values are accepted.</p>
        <pre>sku,profile,code,unit
CB100,HR,47.25.20,C62
CB100,MX,50202306,H87
CB100,MY,022,C62</pre>
        <p>Profiles are HR, MX, MY, AE, PT, RO, GR, RO_CN and DK. RO_CN and DK are optional.
        Denmark uses UNSPSC 26.08.01. Mexico needs a SAT unit. Other units may be left blank to use the order unit.
        A valid format does not verify the classification. Check the seller role and buyer contract before approval.</p>
      </details>
      <dialog id="ic-approval" aria-labelledby="ic-title" aria-describedby="ic-summary ic-message">
        <header class="admin-panel-header">
          <small>DEFAULT &nbsp; / &nbsp; CHECKOUT</small>
          <h2 id="ic-title">Approve invoice codes?</h2>
        </header>
        <div class="ic-review">
          <p id="ic-summary"></p>
          <p id="ic-message" role="status"></p>
        </div>
        <footer>
          <button type="button" id="ic-cancel" autofocus>Cancel</button>
          <button type="button" id="ic-confirm">Approve and save</button>
        </footer>
      </dialog>
      <script defer src="<c:url value='/resources/js/invoice-classifications.js'/>?v=4"></script>
    </c:otherwise>
  </c:choose>
</section>
