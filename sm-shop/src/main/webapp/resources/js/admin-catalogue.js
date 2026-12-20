(function () {
    'use strict';

    const pageSize = 25;
    const lists = Array.from(document.querySelectorAll('[data-catalogue-list]'));
    const contextRoot = new URL('../../', document.currentScript.src);

    async function post(url, parameters) {
        const response = await fetch(url, {
            method: 'POST',
            headers: {'Accept': 'application/json', 'X-Requested-With': 'XMLHttpRequest'},
            body: new URLSearchParams(parameters)
        });
        const {response: result} = await response.json();
        if (!response.ok || ![0, 9999].includes(result?.status)) {
            throw new Error(result?.statusMessage);
        }
        return result;
    }

    function action(label, kind, onClick) {
        const button = document.createElement('button');
        button.type = 'button';
        button.className = 'btn btn-sm btn-outline-' + kind;
        button.textContent = label;
        button.addEventListener('click', onClick);
        return button;
    }

    function assetUrl(value) {
        try {
            const source = String(value).replace(/^\/(?=static\/)/, '');
            const url = new URL(source, contextRoot);
            if (url.protocol === 'http:' || url.protocol === 'https:') return url.href;
        } catch {
            // Keep the list usable when a stored asset URL is invalid.
        }
        return '';
    }

    lists.forEach(list => {
        const settings = list.dataset;
        const paged = settings.paged === 'true';
        const localPaging = settings.localPaging === 'true';
        const form = list.querySelector('.catalogue-filters');
        const flag = form.querySelector('[data-boolean-filter]');
        const status = list.querySelector('[data-list-status]');
        const retry = list.querySelector('[data-list-retry]');
        const table = list.querySelector('table');
        const hasActions = !!table.querySelector('.catalogue-actions-heading');
        const columns = Array.from(table.querySelectorAll('[data-column]'), header => header.dataset);
        const pagination = list.querySelector('[data-list-pagination]');
        const previous = list.querySelector('[data-list-previous]');
        const next = list.querySelector('[data-list-next]');
        const group = list.closest('[data-catalogue-group]');
        let rows = [];
        let start = 0;
        let total = 0;
        let criteria = {};
        let loading = false;
        let reloadRequested = false;
        let changing = false;
        let memberIds;
        let sortHeader;
        const collator = new Intl.Collator(undefined, {numeric: true, sensitivity: 'base'});

        // Only sort complete lists. The server owns ordering for paged results.
        if (!paged) table.querySelectorAll('th[data-column]').forEach(header => {
            if (['image', 'details'].includes(header.dataset.type)) return;
            const button = document.createElement('button');
            button.type = 'button';
            button.className = 'catalogue-sort';
            button.textContent = header.textContent.trim();
            header.replaceChildren(button);
            if (localPaging && header.dataset.column === 'name') {
                sortHeader = header;
                header.setAttribute('aria-sort', 'ascending');
            }
            button.addEventListener('click', () => {
                if (loading || changing) return;
                const descending = header.getAttribute('aria-sort') === 'ascending';
                sortHeader?.removeAttribute('aria-sort');
                sortHeader = header;
                header.setAttribute('aria-sort', descending ? 'descending' : 'ascending');
                start = 0;
                render();
            });
        });

        function updateMembership() {
            list.querySelectorAll('[data-add-to-group]').forEach(button => {
                const id = button.closest('tr').dataset.rowId;
                const included = memberIds?.has(id);
                const excluded = id === settings.exclude;
                button.disabled = !memberIds || included || excluded;
                button.textContent = excluded ? 'Current product' : included ? 'Added' : settings.addLabel;
            });
        }

        function render() {
            const query = String(form.elements.filter?.value || '').trim().toLowerCase();
            const filtered = rows.filter(row => {
                if (flag?.value && String(row[flag.dataset.booleanFilter]) !== flag.value) return false;
                return !query || String(row[settings.groupBy] ?? '').toLowerCase().includes(query)
                    || columns.some(column => column.type !== 'image'
                        && String(row[column.column] ?? '').toLowerCase().includes(query));
            });
            if (sortHeader) {
                const key = sortHeader.dataset.column;
                const direction = sortHeader.getAttribute('aria-sort') === 'ascending' ? 1 : -1;
                filtered.sort((a, b) => direction * collator.compare(a[key] ?? '', b[key] ?? ''));
            }
            if (localPaging) {
                total = filtered.length;
                if (start >= total) start = Math.max(0, Math.floor((total - 1) / pageSize) * pageSize);
            }
            const visible = localPaging ? filtered.slice(start, start + pageSize) : filtered;
            const groups = new Map();
            visible.forEach(row => {
                const group = settings.groupBy ? row[settings.groupBy] : '';
                if (!groups.has(group)) groups.set(group, []);
                groups.get(group).push(row);
            });
            const body = document.createDocumentFragment();
            groups.forEach((entries, group) => {
                if (settings.groupBy) {
                    const heading = body.appendChild(document.createElement('tr')).appendChild(document.createElement('th'));
                    heading.className = 'catalogue-table-group';
                    heading.colSpan = table.tHead.rows[0].cells.length;
                    heading.textContent = group;
                }
                entries.forEach(entry => {
                    const row = body.appendChild(document.createElement('tr'));
                    const id = entry[settings.entity];
                    row.dataset.rowId = id;
                    columns.forEach(column => {
                        const value = entry[column.column];
                        const cell = row.insertCell();
                        if (column.type === 'details' && value) {
                            const details = cell.appendChild(document.createElement('details'));
                            details.appendChild(document.createElement('summary')).textContent = 'Details';
                            details.append(document.createTextNode(value));
                        } else if (column.type === 'integer' || column.type === 'toggle') {
                            const toggle = column.type === 'toggle';
                            const input = document.createElement('input');
                            input.type = toggle ? 'checkbox' : 'number';
                            if (toggle) input.checked = value === true;
                            else {
                                input.min = '0';
                                input.required = true;
                                input.value = value;
                            }
                            input.setAttribute('aria-label', (toggle ? 'Enable ' : 'Sort order for ') + (entry.name || id));
                            input.addEventListener('change', () => {
                                if (!input.reportValidity()) return;
                                change(settings.update, {
                                    _oldValues: JSON.stringify({[settings.entity]: String(id)}),
                                    [column.column]: toggle ? input.checked : input.value
                                });
                            });
                            cell.append(input);
                        } else if (column.type === 'image') {
                            if (value) {
                                const image = document.createElement('img');
                                const source = assetUrl(value);
                                if (source) image.src = source;
                                image.alt = '';
                                image.loading = 'lazy';
                                cell.append(image);
                            }
                        } else if (typeof value === 'boolean') {
                            const badge = document.createElement('span');
                            badge.className = 'catalogue-state';
                            badge.dataset.active = value;
                            badge.textContent = value ? 'Yes' : 'No';
                            cell.append(badge);
                        } else {
                            cell.textContent = value ?? '';
                        }
                    });
                    if (!hasActions) return;
                    const actionCell = row.insertCell();
                    actionCell.className = 'catalogue-actions-cell';
                    const actions = actionCell.appendChild(document.createElement('div'));
                    actions.className = 'catalogue-row-actions';
                    const source = settings.asset && entry[settings.asset] && assetUrl(entry[settings.asset]);
                    if (source && settings.pickImage === 'true') {
                        const opener = window.opener;
                        if (opener) actions.append(action('Insert image', 'secondary', () => {
                            opener.postMessage({type: 'admin-rich-text-image', url: source}, location.origin);
                            window.close();
                        }));
                    } else if (source) {
                        const link = document.createElement('a');
                        link.className = 'btn btn-sm btn-outline-secondary';
                        link.href = source;
                        if (settings.asset === 'path') {
                            link.download = entry.name;
                            link.textContent = 'Download';
                        } else {
                            link.textContent = 'View';
                        }
                        link.target = '_blank';
                        link.rel = 'noopener';
                        actions.append(link);
                    }
                    if (settings.edit) {
                        const link = document.createElement('a');
                        const url = new URL(settings.edit, location.href);
                        url.searchParams.set('id', id);
                        new URLSearchParams(settings.editQuery).forEach((value, key) => url.searchParams.set(key, value));
                        link.href = url.href;
                        link.className = 'btn btn-sm btn-outline-secondary';
                        link.textContent = settings.add || settings.update ? 'Open' : 'Edit';
                        actions.append(link);
                    }
                    if (settings.add) {
                        const button = action(settings.addLabel, 'secondary', () => change(settings.add, {[settings.entity]: id}));
                        button.dataset.addToGroup = '';
                        actions.append(button);
                    }
                    if (settings.update && entry.defaultImage === false) {
                        actions.append(action('Set as default', 'secondary', () => change(settings.update, {[settings.entity]: id})));
                    }
                    if (settings.remove) {
                        actions.append(action('Remove', 'danger', () => {
                            if (window.confirm(settings.confirm)) change(settings.remove, {[settings.entity]: id});
                        }));
                    }
                });
            });
            table.tBodies[0].replaceChildren(body);
            if (settings.add) updateMembership();
            table.parentElement.hidden = false;
            if (!visible.length) {
                const cell = table.tBodies[0].insertRow().insertCell();
                cell.colSpan = table.tHead.rows[0].cells.length;
                const hasFilters = query || flag?.value || Object.values(criteria).some(value => value.trim() !== '');
                cell.textContent = hasFilters ? 'No matching results.' : settings.emptyMessage || 'No results found.';
            }
            status.textContent = visible.length === 0 ? '0 results'
                : paged || localPaging ? `${start + 1}–${start + visible.length} of ${total}`
                    : `${visible.length} ${visible.length === 1 ? 'result' : 'results'}`;
            pagination.hidden = !(paged || localPaging) || total <= pageSize;
            previous.disabled = start === 0;
            next.disabled = start + pageSize >= total;
        }

        async function load() {
            if (loading) {
                reloadRequested = true;
                return;
            }
            loading = true;
            list.setAttribute('aria-busy', 'true');
            status.textContent = 'Loading…';
            if (retry) retry.hidden = true;
            delete status.dataset.error;
            try {
                const parameters = {...criteria};
                if (paged) Object.assign(parameters, {_startRow: start, _endRow: start + pageSize});
                let result = await post(settings.endpoint, parameters);
                if (paged && start && (result.data?.length || 0) === 0) {
                    start = Math.max(0, Math.floor((result.endRow - 1) / pageSize) * pageSize);
                    result = await post(settings.endpoint, {...parameters, _startRow: start, _endRow: start + pageSize});
                }
                rows = result.data || [];
                total = paged ? result.endRow : rows.length;
                render();
                if (group && settings.remove) {
                    group.dispatchEvent(new CustomEvent('catalogue-membership', {
                        detail: new Set(rows.map(row => String(row[settings.entity])))
                    }));
                }
            } catch (error) {
                render();
                status.dataset.error = 'true';
                status.textContent = error.message || 'Could not load the list. Try again.';
                if (retry) retry.hidden = false;
            } finally {
                loading = false;
                list.removeAttribute('aria-busy');
                if (reloadRequested) {
                    reloadRequested = false;
                    load();
                }
            }
        }

        async function change(url, parameters) {
            if (changing || loading) return;
            changing = true;
            table.tBodies[0].querySelectorAll('button, input').forEach(control => { control.disabled = true; });
            try {
                await post(url, parameters);
                if (url === settings.remove && settings.afterRemove) {
                    location.assign(settings.afterRemove);
                    return;
                }
                list.dispatchEvent(new Event('catalogue-change', {bubbles: true}));
            } catch (error) {
                render();
                status.dataset.error = 'true';
                status.textContent = error.message || 'Could not save the change.';
            } finally {
                changing = false;
            }
        }

        form.addEventListener('submit', event => {
            event.preventDefault();
            if (loading || changing) return;
            if (!paged) return render();
            criteria = Object.fromEntries(new FormData(form));
            start = 0;
            load();
        });
        if (!paged) form.addEventListener('input', () => {
            start = 0;
            if (!loading && !changing) render();
        });
        previous.addEventListener('click', () => {
            if (!loading && !changing && start > 0) {
                start -= pageSize;
                if (localPaging) render();
                else load();
            }
        });
        next.addEventListener('click', () => {
            if (!loading && !changing && start + pageSize < total) {
                start += pageSize;
                if (localPaging) render();
                else load();
            }
        });
        (group || list).addEventListener('catalogue-change', load);
        retry?.addEventListener('click', load);
        if (settings.add) group.addEventListener('catalogue-membership', event => {
            memberIds = event.detail;
            updateMembership();
        });
        load();
    });
}());
