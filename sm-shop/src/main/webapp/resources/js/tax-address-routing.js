(() => {
    const editor = document.getElementById('tax-address-routing');
    if (!editor) return;
    const form = editor.closest('form');
    const taxpayer = editor.querySelector('#oseriesTaxpayerId');
    const rows = [...editor.querySelectorAll('[data-address-role]')];
    const sources = new Map([...editor.querySelectorAll('[data-address-source]')]
        .map(node => [node.dataset.addressSource, node]));
    const flow = editor.querySelector('.tax-routing-flow');
    const sourceList = editor.querySelector('.tax-routing-source-list');
    const canvas = editor.querySelector('.tax-routing-connections');
    const reset = editor.querySelector('#tax-routing-reset');
    const status = editor.querySelector('#tax-routing-status');
    const savedBanner = editor.querySelector('#tax-routing-saved');
    if (savedBanner) {
        window.setTimeout(() => { savedBanner.hidden = true; }, 5000);
    }
    let unsaved = false;
    let saveAttempt = null;

    function warnBeforeLeaving(event) {
        if (saveAttempt && !saveAttempt.defaultPrevented) return;
        event.preventDefault();
        event.returnValue = '';
    }

    function updateSaveStatus(changed) {
        if (changed === unsaved) return;
        unsaved = changed;
        if (unsaved) {
            window.addEventListener('beforeunload', warnBeforeLeaving);
        } else {
            window.removeEventListener('beforeunload', warnBeforeLeaving);
        }
        status.textContent = unsaved ? 'Unsaved taxpayer or address changes' : '';
        status.classList.toggle('is-unsaved', unsaved);
    }

    function refresh() {
        let changed = Boolean(taxpayer.value);
        rows.forEach(row => {
            const select = row.querySelector('select');
            row.dataset.connectedSource = select.value;
            row.classList.toggle('has-address-override', select.value !== 'NONE');
            changed ||= select.value !== row.dataset.savedSource;
        });
        const connected = new Set(rows.map(row => row.dataset.connectedSource));
        sources.forEach((node, key) => {
            node.classList.toggle('is-connected', connected.has(key));
            node.draggable = true;
        });
        reset.hidden = !changed;
        updateSaveStatus(changed);
        drawConnections();
    }

    function drawConnections() {
        const style = getComputedStyle(flow);
        canvas.hidden = style.getPropertyValue('--routing-diagram-active').trim() !== '1';
        if (canvas.hidden) return;
        const bounds = canvas.getBoundingClientRect();
        if (!bounds.width || !bounds.height) return;
        const scale = devicePixelRatio || 1;
        canvas.width = Math.round(bounds.width * scale);
        canvas.height = Math.round(bounds.height * scale);
        const context = canvas.getContext('2d');
        context.scale(scale, scale);
        const visible = sourceList.getBoundingClientRect();
        const wireColor = style.getPropertyValue('--routing-wire-active').trim();
        rows.forEach(row => {
            const source = sources.get(row.dataset.connectedSource);
            if (!source) return;
            const from = source.getBoundingClientRect();
            const to = row.getBoundingClientRect();
            const sourceCenter = from.top + from.height / 2;
            if (sourceCenter < visible.top || sourceCenter > visible.bottom) return;
            const x1 = from.right - bounds.left;
            const x2 = to.left - bounds.left;
            const y1 = sourceCenter - bounds.top;
            const y2 = to.top + to.height / 2 - bounds.top;
            const middle = (x1 + x2) / 2;
            context.strokeStyle = wireColor;
            context.lineWidth = 2.25;
            context.beginPath();
            context.moveTo(x1, y1);
            context.bezierCurveTo(middle, y1, middle, y2, x2, y2);
            context.stroke();
            context.fillStyle = context.strokeStyle;
            context.beginPath();
            context.arc(x1, y1, 3, 0, 2 * Math.PI);
            context.arc(x2, y2, 3, 0, 2 * Math.PI);
            context.fill();
        });
    }

    taxpayer.addEventListener('change', refresh);
    rows.forEach(row => row.querySelector('select').addEventListener('change', refresh));
    reset.addEventListener('click', () => {
        form.reset();
        taxpayer.value = '';
        rows.forEach(row => { row.querySelector('select').value = row.dataset.savedSource; });
        editor.querySelector('#oseries-taxpayer-query').focus();
        refresh();
    });

    const dragType = 'application/x-vertex-address-source';
    sources.forEach(node => {
        node.addEventListener('dragstart', event => {
            event.dataTransfer.setData(dragType, node.dataset.addressSource);
            event.dataTransfer.effectAllowed = 'copy';
        });
    });
    rows.forEach(row => {
        row.addEventListener('dragover', event => {
            if (!event.dataTransfer.types.includes(dragType)) return;
            event.preventDefault();
            event.dataTransfer.dropEffect = 'copy';
            row.classList.add('is-drop-target');
        });
        row.addEventListener('dragleave', event => {
            if (!row.contains(event.relatedTarget)) row.classList.remove('is-drop-target');
        });
        row.addEventListener('drop', event => {
            const select = row.querySelector('select');
            const source = event.dataTransfer.getData(dragType);
            if (!source || !Array.from(select.options).some(option => option.value === source)) return;
            event.preventDefault();
            row.classList.remove('is-drop-target');
            select.value = source;
            select.focus();
            refresh();
        });
    });
    editor.addEventListener('dragend', () => rows.forEach(row => row.classList.remove('is-drop-target')));
    sourceList.addEventListener('scroll', drawConnections, { passive: true });
    form.addEventListener('submit', event => { saveAttempt = event; });
    window.addEventListener('pageshow', () => {
        saveAttempt = null;
        refresh();
    });
    new ResizeObserver(drawConnections).observe(flow);
    refresh();
})();
