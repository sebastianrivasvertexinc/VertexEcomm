(() => {
    const panel = document.querySelector('[data-einvoice-status-url]');
    if (!panel) return;

    const badge = panel.querySelector('[data-einvoice-state]');
    const live = panel.querySelector('[data-einvoice-live]');
    const error = panel.querySelector('.order-confirmation-status-error');
    const initialDelay = 5000;
    const maximumDelay = 30000;
    let delay = initialDelay;
    let timer;
    let checking = false;
    let stopped = false;

    function schedule(nextDelay = delay) {
        clearTimeout(timer);
        if (!document.hidden && !stopped) {
            timer = setTimeout(check, nextDelay);
        }
    }

    async function check() {
        if (checking || stopped || document.hidden) return;
        checking = true;
        try {
            const response = await fetch(panel.dataset.einvoiceStatusUrl, {
                headers: {Accept: 'application/json'},
                signal: window.AbortSignal?.timeout?.(30000)
            });
            if (!response.ok) {
                stopped = response.status === 404;
                if (stopped) error.textContent = error.dataset.einvoiceExpired;
                throw new Error('Status lookup failed');
            }
            const status = await response.json();
            if (badge.dataset.einvoiceState !== status.state) {
                badge.dataset.einvoiceState = status.state;
                badge.textContent = status.label;
                delay = initialDelay;
            } else {
                delay = Math.min(delay * 2, maximumDelay);
            }
            badge.hidden = false;
            error.hidden = true;
            stopped = status.state === 'completed';
        } catch {
            if (badge.dataset.einvoiceState === 'checking') badge.hidden = true;
            error.hidden = false;
            delay = Math.min(delay * 2, maximumDelay);
        } finally {
            live.hidden = stopped || !error.hidden;
            checking = false;
            schedule();
        }
    }

    document.addEventListener('visibilitychange', () => schedule(0));
    window.addEventListener('online', () => schedule(0));
    panel.hidden = false;
    if (!document.hidden) check();
})();
