(() => {
    const card = document.querySelector('[data-checkout-transmission-url]');
    if (!card) return;

    const order = card.querySelector('[data-checkout-transmission-order]');
    const badge = card.querySelector('[data-checkout-transmission-badge]');
    const notice = card.querySelector('[data-checkout-transmission-notice]');
    const recipient = card.querySelector('[data-transmission-recipient]');
    const completeStep = card.querySelector('[data-complete-label]');
    let timer;
    let checking = false;
    let loaded = false;

    function visible() {
        return !document.hidden && card.getClientRects().length > 0;
    }

    async function update() {
        clearTimeout(timer);
        if (checking || !visible()) return;

        checking = true;
        let delay = 30000;
        try {
            const response = await fetch(card.dataset.checkoutTransmissionUrl, {
                headers: {Accept: 'application/json'},
                signal: window.AbortSignal?.timeout?.(30000)
            });
            if (!response.ok) throw new Error('Checkout invoice status unavailable');

            const status = await response.json();
            order.hidden = status.orderId == null;
            order.textContent = status.orderId == null ? '' : `Order #${status.orderId}${status.route ? ` · ${status.route}` : ''}`;
            recipient.textContent = status.recipient || 'Invoice buyer';
            completeStep.dataset.completeLabel = status.sandbox ? 'Transmitted' : 'Complete';
            badge.textContent = status.label;
            notice.hidden = !status.statusUnavailable;
            window.einvoiceTransmission.setState(card, status.state);
            loaded = true;
            if (!status.terminal && !status.statusUnavailable) delay = 5000;
        } catch {
            notice.hidden = false;
            if (!loaded) badge.textContent = 'Status unavailable';
        } finally {
            checking = false;
            if (visible()) timer = setTimeout(update, delay);
        }
    }

    document.addEventListener('visibilitychange', update);
    document.getElementById('einvoicing-country-tabs')?.addEventListener('shown.bs.tab', update);
    window.addEventListener('online', update);
    update();
})();
