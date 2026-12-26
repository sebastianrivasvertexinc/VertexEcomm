(() => {
  const query = new URLSearchParams(location.search);
  if (query.get('view') !== 'purchases') return;

  document.title = 'Vertex AP · Purchases';
  document.getElementById('demo-view').hidden = true;
  document.getElementById('demo-header').hidden = true;
  document.getElementById('steps').hidden = true;
  document.getElementById('purchases-link').setAttribute('aria-current', 'page');
  document.getElementById('demo-link').hidden = false;
  document.getElementById('purchases-view').hidden = false;

  const filters = document.getElementById('purchase-filters');
  const message = document.getElementById('purchase-message');
  const rows = document.getElementById('purchase-rows');
  const previous = document.getElementById('purchase-prev');
  const next = document.getElementById('purchase-next');
  if (location.protocol === 'file:') {
    filters.hidden = true;
    previous.parentElement.hidden = true;
    message.textContent = 'Open AP Purchases from the running Ecomm admin to review live orders.';
    return;
  }

  const adminOrders = new URL('../../../../orders/', location.href);
  const reviewOrder = query.get('order');
  if (reviewOrder && /^\d+$/.test(reviewOrder)) {
    openReview(reviewOrder);
    return;
  }

  function openReview(orderId) {
    const byId = id => document.getElementById(id);
    const endpoint = new URL(orderId + '/ap-review', adminOrders);
    const orderLink = new URL('editOrder.html', adminOrders);
    orderLink.searchParams.set('id', orderId);
    byId('purchase-list').hidden = true;
    byId('purchase-review').hidden = false;
    byId('live-review-title').textContent = 'Invoice review · Order #' + orderId;
    byId('live-ecomm-order').href = orderLink.href;
    byId('live-invoice-download').href = endpoint.href + '/invoice.xml';
    const status = byId('live-review-status');
    const upload = byId('live-invoice-form');
    const load = byId('live-load-invoice');
    const approve = byId('live-approve');
    const rematch = byId('live-rematch');
    let current;
    let busy = false;

    function render(review) {
      current = review;
      byId('live-order-summary').textContent = [review.seller, review.buyer, review.orderStatus].filter(Boolean).join(' · ');
      upload.hidden = false;
      load.hidden = !review.linkedInvoiceAvailable;
      byId('live-invoice-result').hidden = !review.invoiceNumber;
      approve.hidden = !review.approvalToken || Boolean(review.approvedAt);
      if (!review.invoiceNumber) {
        status.textContent = 'Load the linked invoice or attach the issued UBL XML to begin.';
        return;
      }
      byId('live-invoice-number').textContent = review.invoiceNumber;
      byId('live-invoice-source').textContent = [review.source, review.currency].filter(Boolean).join(' · ');
      byId('live-invoice-checks').replaceChildren(...review.checks.map(check => {
        const row = document.createElement('tr');
        row.classList.toggle('review-row', !check.matched);
        for (const value of [check.field, check.order, check.invoice, check.matched ? 'Match' : 'Review']) {
          row.insertCell().textContent = value || '—';
        }
        return row;
      }));
      if (review.approvedAt) {
        status.textContent = 'Approved in AP · ' + review.approvedBy + ' · ' + new Date(review.approvedAt).toLocaleString();
      } else if (review.approvalToken) {
        status.textContent = 'Order and invoice match. Ready for AP approval.';
      } else {
        status.textContent = review.checks.some(check => !check.matched) ? 'The invoice has discrepancies to review.'
          : 'Approval requires an issued invoice on an active order.';
      }
    }

    async function request(path = '', body) {
      if (busy) return;
      busy = true;
      [load, approve, rematch, upload.querySelector('button')].forEach(button => { button.disabled = true; });
      status.textContent = 'Checking invoice…';
      try {
        const result = await fetch(endpoint.href + path, {
          method: path ? 'POST' : 'GET',
          headers: { Accept: 'application/json', 'X-AP-Review': '1' },
          body,
          cache: 'no-store'
        });
        const payload = await result.json();
        if (!result.ok) throw new Error(payload.message || 'The invoice review could not be opened.');
        render(payload);
      } catch (error) {
        status.textContent = error instanceof SyntaxError ? 'Sign in to Ecomm admin with order access.' : error.message;
      } finally {
        busy = false;
        [load, approve, rematch, upload.querySelector('button')].forEach(button => { button.disabled = false; });
      }
    }

    upload.addEventListener('submit', event => {
      event.preventDefault();
      request('/invoice', new FormData(upload));
    });
    load.addEventListener('click', () => request('/linked-invoice'));
    rematch.addEventListener('click', () => request());
    approve.addEventListener('click', () => request('/approve', new URLSearchParams({ token: current.approvalToken })));
    request();
  }

  const pageSize = 25;
  let start = 0;
  let customer = '';
  let loading = false;

  function orderRow(order) {
    const row = document.createElement('tr');
    const reference = document.createElement('th');
    reference.scope = 'row';
    const link = document.createElement('a');
    const target = new URL('editOrder.html', adminOrders);
    target.searchParams.set('id', order.orderId);
    link.href = target.href;
    link.textContent = '#' + order.orderId;
    link.setAttribute('aria-label', 'Review order ' + order.orderId);
    reference.append(link);
    row.append(reference);
    for (const value of [order.customer, order.date, order.amount, order.status, order.paymentModule]) {
      row.insertCell().textContent = value || '—';
    }
    const reviewLink = document.createElement('a');
    reviewLink.href = '?' + new URLSearchParams({ view: 'purchases', order: order.orderId });
    reviewLink.textContent = 'AP review';
    reviewLink.setAttribute('aria-label', 'AP review for order ' + order.orderId);
    row.insertCell().append(reviewLink);
    return row;
  }

  async function fetchOrders(offset) {
    const result = await fetch(new URL('paging.html', adminOrders), {
      method: 'POST',
      headers: { Accept: 'application/json' },
      body: new URLSearchParams({ _startRow: offset, _endRow: offset + pageSize, customer })
    });
    if (result.status === 401 || result.status === 403 || result.redirected) {
      throw new Error('Sign in to Ecomm admin with order access to review purchases.');
    }
    if (!result.ok) throw new Error();
    const { response } = await result.json();
    if (response?.status !== 0) throw new Error();
    return response;
  }

  async function load(offset) {
    if (loading) return;
    loading = true;
    previous.disabled = true;
    next.disabled = true;
    filters.querySelectorAll('button').forEach(button => { button.disabled = true; });
    rows.replaceChildren();
    message.textContent = 'Loading purchases…';
    try {
      let page = await fetchOrders(offset);
      if (offset > 0 && offset >= page.endRow) {
        offset = Math.max(0, Math.floor((page.endRow - 1) / pageSize) * pageSize);
        page = await fetchOrders(offset);
      }
      start = offset;
      const orders = page.data || [];
      rows.replaceChildren(...orders.map(orderRow));
      message.textContent = orders.length
        ? 'Showing ' + (start + 1) + '–' + (start + orders.length) + ' of ' + page.endRow + ' purchases.'
        : customer ? 'No purchases match that buyer name.' : 'No placed orders yet for this store.';
      previous.disabled = start === 0;
      next.disabled = start + orders.length >= page.endRow || orders.length === 0;
    } catch (error) {
      message.textContent = error.message || 'Purchases could not be loaded. Try refreshing the list.';
    } finally {
      loading = false;
      filters.querySelectorAll('button').forEach(button => { button.disabled = false; });
    }
  }

  filters.addEventListener('submit', event => {
    event.preventDefault();
    if (loading) return;
    customer = new FormData(filters).get('customer').trim();
    load(0);
  });
  document.getElementById('purchase-refresh').addEventListener('click', () => load(start));
  previous.addEventListener('click', () => load(Math.max(0, start - pageSize)));
  next.addEventListener('click', () => load(start + pageSize));
  window.addEventListener('pageshow', event => { if (event.persisted) load(start); });
  load(0);
})();
