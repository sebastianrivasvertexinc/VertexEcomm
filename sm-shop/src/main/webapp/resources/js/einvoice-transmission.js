(() => {
    const states = {
        sending: {current: 0, tone: 'active', label: 'Submitting'},
        'submission-error': {current: 0, tone: 'failed', label: 'Submission failed'},
        'draft-saved': {firstStep: 'Draft saved'},
        'not-recorded': {firstStep: 'No submission recorded'},
        checking: {reached: 1, current: 1, tone: 'waiting', label: 'Checking status'},
        queued: {reached: 1, current: 1, tone: 'waiting', label: 'Queued'},
        pending: {reached: 1, current: 1, tone: 'waiting', label: 'Pending'},
        processing: {reached: 1, current: 1, tone: 'active', label: 'Processing'},
        'in-progress': {reached: 1, current: 1, tone: 'active', label: 'Processing'},
        'transient-error': {reached: 1, current: 1, tone: 'warning', label: 'Temporary error'},
        'processing-issue': {reached: 1, current: 1, tone: 'failed', label: 'Processing issue'},
        error: {reached: 1, current: 1, tone: 'failed', label: 'Processing failed'},
        'awaiting-recipient': {reached: 2, current: 2, tone: 'waiting', label: 'Awaiting confirmation'},
        'recipient-rejected': {reached: 2, current: 2, tone: 'failed', label: 'Rejected'},
        'reported-not-transmitted': {reached: 2, current: 2, tone: 'failed', label: 'Delivery failed'},
        handled: {reached: 1, current: 1, tone: 'waiting', label: 'Handled'},
        retained: {reached: 1, current: 1, tone: 'waiting', label: 'Retained'},
        completed: {reached: 3},
        transmitted: {reached: 3}
    };
    const completionLabels = ['Submitted', 'Processed'];

    function setState(card, state) {
        const {reached = 0, current, tone, label, firstStep} = Object.hasOwn(states, state) ? states[state] : {};
        card.dataset.transmissionState = state;
        card.dataset.transmissionStage = '';
        card.toggleAttribute('data-transmission-failed', tone === 'failed' || tone === 'warning');
        card.querySelectorAll('[data-transmission-step]').forEach((item, index) => {
            const done = index < reached;
            const active = index === current;
            const caption = item.querySelector('[data-transmission-label]');
            item.dataset.stepState = done ? 'complete' : active ? tone : 'idle';
            item.toggleAttribute('data-reached', done);
            const text = done ? completionLabels[index] ?? caption.dataset.completeLabel
                : active ? label : index === 0 && firstStep ? firstStep : caption.dataset.waitingLabel;
            if (caption.textContent !== text) caption.textContent = text;
            if (active) item.setAttribute('aria-current', 'step');
            else item.removeAttribute('aria-current');
            if (active || (reached === 3 && index === 2)) card.dataset.transmissionStage = item.dataset.transmissionStep;
        });
        card.querySelectorAll('[data-transmission-arrow]').forEach((arrow, index) => {
            if (index === 0 ? reached >= 1 : reached === 3) arrow.dataset.arrowState = 'complete';
            else if (tone === 'active' && current === index) arrow.dataset.arrowState = 'active';
            else if (tone === 'failed' && (current === 0 && index === 0 || current === 2 && index === 1)) {
                arrow.dataset.arrowState = 'failed';
            } else arrow.dataset.arrowState = 'idle';
        });
    }

    document.querySelectorAll('[data-invoice-transmission]').forEach(card => {
        card.querySelectorAll('[data-transmission-label]').forEach(caption => {
            caption.dataset.waitingLabel = caption.textContent;
        });
        setState(card, card.dataset.transmissionState);
        const copy = card.querySelector('[data-transmission-copy]');
        if (!copy) return;
        const originalLabel = copy.textContent;
        let reset;
        copy.addEventListener('click', async () => {
            clearTimeout(reset);
            try {
                await navigator.clipboard.writeText(card.querySelector('[data-transmission-message]').textContent.trim());
                copy.textContent = 'Copied';
            } catch {
                copy.textContent = 'Copy unavailable';
            }
            reset = setTimeout(() => { copy.textContent = originalLabel; }, 1800);
        });
    });
    window.einvoiceTransmission = {setState};
})();
