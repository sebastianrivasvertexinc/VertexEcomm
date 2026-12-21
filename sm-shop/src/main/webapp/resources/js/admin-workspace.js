// Keep each view's translated title, controls and anchor IDs in their original positions.
(() => {
    const main = document.querySelector('.admin-main');
    if (!main) return;

    const {store, section} = document.currentScript.dataset;
    const active = document.querySelector('#admin-navigation .admin-nav-link[aria-current] span:last-child');
    const context = [store, active?.textContent.trim() || section].filter(Boolean).join('  /  ');

    // A catalogue page can contain several lists. Only its primary title gets the page banner.
    const title = main.querySelector('h3:not(.modal *, .admin-grid *, .admin-store-context *)');
    if (title && !main.querySelector('#invoice-codes')) {
        const banner = title.closest('header') || title;
        banner.classList.add('admin-panel-header');
        title.classList.add('admin-panel-title');
        title.dataset.context = context;
    }

    for (const list of main.querySelectorAll('[data-method-list]')) {
        const query = list.querySelector('input[type=search]');
        const state = list.querySelector('select');
        const rows = list.querySelectorAll('tr[data-active]');
        function filterMethods() {
            const term = query.value.trim().toLowerCase();
            let count = 0;
            for (const row of rows) {
                row.hidden = (state.value && row.dataset.active !== state.value)
                    || !row.textContent.toLowerCase().includes(term);
                if (!row.hidden) count++;
            }
            list.querySelector('[data-empty]').hidden = count !== 0;
            list.querySelector('.catalogue-list-status').textContent = count + (count === 1 ? ' result' : ' results');
        }
        query.addEventListener('input', filterMethods);
        state.addEventListener('change', filterMethods);
        filterMethods();
    }

    // Keep overflow local to the table and reachable by keyboard in older forms.
    for (const frame of main.querySelectorAll('.admin-table-scroll, .table-responsive, .ic-scroll, .admin-grid')) {
        if (!frame.hasAttribute('tabindex')) frame.tabIndex = 0;
        if (!frame.hasAttribute('aria-label') && !frame.hasAttribute('aria-labelledby')) {
            const label = frame.closest('section, .modal')?.querySelector('h2, h3, h4, .modal-title') || title;
            if (label) {
                if (!frame.hasAttribute('role')) frame.setAttribute('role', 'region');
                frame.setAttribute('aria-label', label.textContent.trim());
            }
        }
    }
})();
