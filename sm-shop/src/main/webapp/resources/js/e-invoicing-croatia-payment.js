(() => {
    const panel = document.querySelector('[data-croatia-payment]');
    if (!panel) return;
    const invoice = panel.querySelector('[data-payment-invoice]');
    const report = panel.querySelector('[data-payment-report]');
    const submit = panel.querySelector('[data-payment-submit]');
    const check = panel.querySelector('[data-payment-check]');
    const notice = panel.querySelector('[data-payment-notice]');
    const result = panel.querySelector('[data-payment-result]');
    const uuid = /^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i;
    let currentInvoice = panel.dataset.currentInvoice;
    let busy = false;
    let deadline = 0;
    let timer;

    function update() {
        if (submit) submit.disabled = busy || !currentInvoice || invoice.value.trim() !== currentInvoice || Boolean(report.value.trim());
        check.disabled = busy || !uuid.test(invoice.value.trim()) || !uuid.test(report.value.trim());
    }

    function display(data) {
        for (const [selector, label, value] of [
            ['[data-payment-transport]', null, data.transportStatus],
            ['[data-payment-ack]', null, data.acknowledgement],
            ['[data-payment-reporting-id]', '[data-payment-reporting-label]', data.reportingId],
            ['[data-payment-request-id]', '[data-payment-request-label]', data.requestId],
            ['[data-payment-diagnostic]', '[data-payment-diagnostic-label]', data.diagnostic]
        ]) {
            const field = panel.querySelector(selector);
            field.textContent = value || '';
            if (label) {
                field.hidden = !value;
                panel.querySelector(label).hidden = !value;
            }
        }
        result.hidden = false;
    }

    async function request(send) {
        clearTimeout(timer);
        const url = new URL(panel.dataset.endpoint, location.href);
        const invoiceId = invoice.value.trim();
        const params = new URLSearchParams({invoiceMessageId: invoiceId});
        const options = {method: send ? 'POST' : 'GET', cache: 'no-store', headers: {
            Accept: 'application/json', 'X-Vertex-Sandbox-Token': panel.dataset.token
        }};
        if (send) options.body = params;
        else {
            url.searchParams.set('invoiceMessageId', params.get('invoiceMessageId'));
            url.searchParams.set('paymentMessageId', report.value.trim());
        }
        busy = true;
        invoice.disabled = report.disabled = true;
        update();
        notice.hidden = false;
        notice.textContent = send ? 'Submitting payment report…' : 'Checking payment acknowledgement…';
        try {
            const response = await fetch(url, options);
            const data = await response.json();
            if (invoiceId !== invoice.value.trim()) return;
            if (!response.ok) throw new Error(data.message);
            if (send) {
                report.value = data.paymentMessageId;
                deadline = Date.now() + 300000;
                display({transportStatus: 'Submitted', acknowledgement: 'Awaiting payment e-report acknowledgement'});
            } else {
                display(data);
                if (data.terminal === 'true') deadline = 0;
            }
            notice.hidden = true;
        } catch (error) {
            deadline = 0;
            if (invoiceId === invoice.value.trim()) {
                notice.textContent = error.message || 'The payment e-report result is unavailable.';
            }
        } finally {
            busy = false;
            invoice.disabled = report.disabled = false;
            update();
            if (!document.hidden && Date.now() < deadline && !check.disabled) timer = setTimeout(() => request(false), 12000);
        }
    }

    for (const input of [invoice, report]) {
        input.addEventListener('input', () => {
            clearTimeout(timer);
            deadline = 0;
            result.hidden = notice.hidden = true;
            update();
        });
        input.addEventListener('keydown', event => { if (event.key === 'Enter') event.preventDefault(); });
    }
    document.addEventListener('croatia-sandbox-invoice', event => {
        currentInvoice = event.detail;
        invoice.value = currentInvoice;
        report.value = '';
        clearTimeout(timer);
        deadline = 0;
        result.hidden = notice.hidden = true;
        update();
    });
    submit?.addEventListener('click', () => request(true));
    check.addEventListener('click', () => request(false));
    update();
    if (!check.disabled) request(false);
})();
