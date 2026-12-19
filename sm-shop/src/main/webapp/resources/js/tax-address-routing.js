(() => {
    const editor = document.getElementById('tax-address-routing');
    if (!editor) return;
    const form = editor.closest('form');
    const presets = editor.querySelectorAll('input[name="shippingPreset"]');
    const rows = [...editor.querySelectorAll('[data-address-role]')];
    const sources = new Map([...editor.querySelectorAll('[data-address-source]')]
        .map(node => [node.dataset.addressSource, node]));
    const flow = editor.querySelector('.tax-routing-flow');
    const sourceList = editor.querySelector('.tax-routing-source-list');
    const canvas = editor.querySelector('.tax-routing-connections');
    const reset = editor.querySelector('#tax-routing-reset');
    const instructions = editor.querySelector('#tax-routing-instructions');
    const status = editor.querySelector('#tax-routing-status');
    const savedBanner = editor.querySelector('#tax-routing-saved');
    if (savedBanner) {
        window.setTimeout(() => { savedBanner.hidden = true; }, 5000);
    }
    let unsaved = false;
    let saveAttempt = null;
    let routingEnabled = false;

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
        status.textContent = unsaved ? 'Unsaved address mapping changes' : '';
        status.classList.toggle('is-unsaved', unsaved);
    }

    function refresh() {
        const selected = editor.querySelector('input[name="shippingPreset"]:checked');
        routingEnabled = Boolean(selected);
        const origin = selected?.value === 'LOCAL' ? 'LOCAL' : 'HQ';
        const defaults = {
            administrativeOrigin: origin,
            physicalOrigin: origin,
            administrativeDestination: 'LOCAL',
            destination: 'SHIPPING'
        };
        let hasOverrides = false;
        let changed = (selected?.value || '') !== editor.dataset.savedPreset;
        rows.forEach(row => {
            const select = row.querySelector('select');
            const defaultSource = defaults[row.dataset.addressRole];
            const label = row.dataset.addressRole === 'administrativeDestination'
                ? 'Local country store, when available' : sources.get(defaultSource).dataset.sourceLabel;
            select.options[0].textContent = selected ? 'Preset · ' + label : 'Use preset';
            select.disabled = !routingEnabled;
            row.dataset.connectedSource = routingEnabled ? select.value || defaultSource : '';
            row.classList.toggle('has-address-override', Boolean(select.value));
            hasOverrides ||= Boolean(select.value);
            changed ||= select.value !== row.dataset.savedSource;
        });
        const connected = new Set(rows.map(row => row.dataset.connectedSource));
        sources.forEach((node, key) => {
            node.classList.toggle('is-connected', connected.has(key));
            node.draggable = routingEnabled;
        });
        const message = routingEnabled
            ? 'Drag a source to a role, or choose one from its menu.'
            : 'Select Ship from HQ or Ship from Local Country Store to assign addresses.';
        if (instructions.textContent.trim() !== message) instructions.textContent = message;
        instructions.classList.toggle('is-routing-warning', !routingEnabled);
        reset.hidden = !hasOverrides;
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
        const presetColor = style.getPropertyValue('--routing-wire').trim();
        const overrideColor = style.getPropertyValue('--routing-wire-active').trim();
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
            const overridden = row.classList.contains('has-address-override');
            context.strokeStyle = overridden ? overrideColor : presetColor;
            context.lineWidth = overridden ? 2.25 : 1.5;
            context.setLineDash(overridden ? [] : [4, 3]);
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

    presets.forEach(preset => preset.addEventListener('change', refresh));
    rows.forEach(row => row.querySelector('select').addEventListener('change', refresh));
    reset.addEventListener('click', () => {
        rows.forEach(row => { row.querySelector('select').value = ''; });
        editor.querySelector('input[name="shippingPreset"]:checked')?.focus();
        refresh();
    });

    const dragType = 'application/x-vertex-address-source';
    sources.forEach(node => {
        node.addEventListener('dragstart', event => {
            if (!routingEnabled) {
                event.preventDefault();
                return;
            }
            event.dataTransfer.setData(dragType, node.dataset.addressSource);
            event.dataTransfer.effectAllowed = 'copy';
        });
    });
    rows.forEach(row => {
        row.addEventListener('dragover', event => {
            if (!routingEnabled || !event.dataTransfer.types.includes(dragType)) return;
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
            if (!routingEnabled || !source || !Array.from(select.options).some(option => option.value === source)) return;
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
