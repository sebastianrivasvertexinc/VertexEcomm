(() => {
    const panel = document.querySelector('[data-einvoice-status-url]');
    if (!panel) return;

    const badge = panel.querySelector('[data-einvoice-state]');
    const live = panel.querySelector('[data-einvoice-live]');
    const card = panel.closest('[data-invoice-transmission]');
    const error = card.querySelector('.order-confirmation-status-error');
    const history = card.querySelector('[data-einvoice-history]');
    const updates = history.querySelector('ol');
    const dateTime = new Intl.DateTimeFormat(undefined, {dateStyle: 'short', timeStyle: 'medium'});
    const initialDelay = 5000;
    const maximumDelay = 30000;
    let delay = initialDelay;
    let timer;
    let checking = false;
    let stopped = false;

    function schedule(nextDelay = delay) {
        clearTimeout(timer);
        live.hidden = document.hidden || stopped || !error.hidden;
        if (!document.hidden && !stopped) {
            timer = setTimeout(check, nextDelay);
        }
    }

    for (const timestamp of updates.querySelectorAll('time[datetime]')) {
        const date = new Date(timestamp.dateTime);
        if (!Number.isNaN(date.getTime())) timestamp.textContent = dateTime.format(date);
    }

    function recordUpdate(state, label) {
        if (updates.firstElementChild?.dataset.state === state) return;
        const now = new Date();
        const item = document.createElement('li');
        item.dataset.state = state;
        const status = document.createElement('span');
        status.textContent = label;
        const timestamp = document.createElement('time');
        timestamp.dateTime = now.toISOString();
        timestamp.textContent = dateTime.format(now);
        item.append(status, timestamp);
        updates.prepend(item);
        history.hidden = false;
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
                if (response.status === 503 && response.headers.get('Content-Type')?.includes('application/json')) {
                    showRestCalls(await response.json());
                }
                throw new Error('Status lookup failed');
            }
            const status = await response.json();
            showRestCalls(status);
            window.einvoiceTransmission.setState(card, status.state);
            if (badge.dataset.einvoiceState !== status.state) {
                badge.dataset.einvoiceState = status.state;
                badge.textContent = status.label;
                recordUpdate(status.state, status.label);
                delay = initialDelay;
            } else {
                delay = Math.min(delay * 2, maximumDelay);
            }
            badge.hidden = false;
            error.hidden = true;
            stopped = status.terminal === true || status.state === 'completed';
            if (stopped) document.dispatchEvent(new Event('einvoice-processing-complete'));
        } catch {
            if (badge.dataset.einvoiceState === 'checking') badge.hidden = true;
            error.hidden = false;
            delay = Math.min(delay * 2, maximumDelay);
        } finally {
            checking = false;
            schedule();
        }
    }

    function showRestCalls(status) {
        if (Array.isArray(status.restCalls) && status.restCalls.length) {
            document.dispatchEvent(new CustomEvent('einvoice-rest-calls', {detail: status.restCalls}));
        }
    }

    document.addEventListener('visibilitychange', () => schedule(0));
    window.addEventListener('online', () => schedule(0));
    panel.hidden = false;
    schedule(0);
})();
