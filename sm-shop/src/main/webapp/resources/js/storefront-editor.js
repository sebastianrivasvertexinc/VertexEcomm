(() => {
    const root = document.getElementById('storefront-editor');
    if (!root) return;

    const fields = Object.fromEntries([...root.querySelectorAll('[data-editor]')]
        .map(element => [element.dataset.editor, element]));
    const home = 'homepage';
    const cards = new Map();
    const categoryDrafts = new Map();
    const removedCategories = new Set();
    const placements = new Map();
    const memberPages = new Map();
    let base;
    let order = [];
    let destination = home;
    let catalog = {ids: [], offset: 0, more: false};
    let currency;
    let sequence = 0;
    let catalogRequest = 0;
    let generation = 0;
    let busy = false;
    let dragged;
    let refreshCatalogOnReturn = false;

    function node(tag, text, className) {
        const element = document.createElement(tag);
        if (text != null) element.textContent = text;
        if (className) element.className = className;
        return element;
    }

    function action(text, callback, label = text, disabled = false) {
        const button = node('button', text, 'btn btn-outline-secondary btn-sm');
        button.type = 'button';
        button.setAttribute('aria-label', label);
        button.disabled = disabled;
        button.addEventListener('click', callback);
        return button;
    }

    function status(message, error = false) {
        fields.status.textContent = message;
        fields.status.dataset.state = error ? 'error' : '';
    }

    async function request(path, {headers = {}, ...options} = {}) {
        const response = await fetch(root.dataset.url + '/' + path, {
            credentials: 'same-origin',
            cache: 'no-store',
            headers: {'X-Requested-With': 'XMLHttpRequest', 'Accept': 'application/json', ...headers},
            ...options
        });
        if (!response.headers.get('content-type')?.includes('application/json')) {
            throw new Error('Shopizer did not return an editor response. Refresh the page and try again.');
        }
        const result = await response.json();
        if (!response.ok) {
            throw new Error(result.message || (response.status === 400
                ? 'Check the category names and placements before publishing.'
                : 'Shopizer could not complete the request. Try again.'));
        }
        return result;
    }

    function categories() {
        return [...base.categories, ...categoryDrafts.values()].filter(category => !removedCategories.has(category.id));
    }

    function categoryPath(category, list, visited = new Set()) {
        if (!category || visited.has(category.id)) return '';
        visited.add(category.id);
        const parent = list.find(item => item.id === category.parentId);
        const prefix = categoryPath(parent, list, visited);
        return prefix ? prefix + ' / ' + category.name : category.name;
    }

    function options(select, first, list, value) {
        select.replaceChildren(new Option(first.name, first.id), ...list.map(category =>
            new Option(categoryPath(category, list) + (categoryDrafts.has(category.id) ? ' (draft)' : ''), category.id)));
        select.value = [...select.options].some(option => option.value === value) ? value : first.id;
    }

    function featuredChanged() {
        return order.join() !== base.featured.map(product => product.id).join();
    }

    function dirty() {
        return base && (featuredChanged() || categoryDrafts.size || placements.size || removedCategories.size);
    }

    function categoryChanges(id) {
        return [...placements.values()].filter(change => change.category === id);
    }

    function categoryCount(category) {
        return category.productCount + categoryChanges(category.id).reduce((count, change) =>
            count + (change.placed ? 1 : -1), 0);
    }

    function placementKey(category, product) {
        return category + ':' + product;
    }

    function isPlaced(product, category) {
        const change = placements.get(placementKey(category, product.id));
        return change ? change.placed : product.categoryIds.includes(category);
    }

    function setPlacement(product, category, placed) {
        const key = placementKey(category, product.id);
        const previous = placements.get(key);
        const wasPlaced = previous ? previous.wasPlaced : product.categoryIds.includes(category);
        if (wasPlaced === placed) placements.delete(key);
        else placements.set(key, {category, product: product.id, wasPlaced, placed});
    }

    function place(id, before) {
        const product = cards.get(id);
        if (busy || !product) return;
        if (destination === home) {
            if (id === before || !product.available) return;
            order = order.filter(item => item !== id);
            const position = order.indexOf(before);
            order.splice(position < 0 ? order.length : position, 0, id);
        } else {
            setPlacement(product, destination, true);
        }
        render();
        status(product.name + ' is in the preview. Publish when ready.');
    }

    function removeProduct(id) {
        if (destination === home) order = order.filter(item => item !== id);
        else setPlacement(cards.get(id), destination, false);
        render();
        status('Removal staged. Publish to apply it.');
    }

    function photo(product) {
        if (!product.image) return node('div', 'No photo', 'storefront-editor-no-photo');
        const image = node('img');
        image.src = product.image;
        image.alt = '';
        image.draggable = false;
        image.loading = 'lazy';
        image.addEventListener('error', () => image.replaceWith(node('div', 'No photo', 'storefront-editor-no-photo')));
        return image;
    }

    function productRow(product) {
        const featured = destination === home;
        const added = featured ? order.includes(product.id) : isPlaced(product, destination);
        const canAdd = !featured || product.available;
        const row = node('div', null, 'storefront-editor-product');
        row.dataset.product = product.id;
        row.draggable = canAdd && !added;
        const details = node('div');
        const edit = node('a', 'Edit product');
        edit.href = root.dataset.editUrl + '?id=' + encodeURIComponent(product.id);
        details.append(node('strong', product.name),
            node('small', product.sku + (product.available ? '' : ' · Unavailable')), edit);
        const controls = node('div', null, 'storefront-editor-card-actions');
        controls.append(action(added ? 'Added' : featured ? 'Feature' : 'Add',
            () => place(product.id), 'Place ' + product.name, added || !canAdd));
        row.append(photo(product), details, controls);
        return row;
    }

    function shelfCard(id, index) {
        const product = cards.get(id);
        const card = node('article', null, 'storefront-editor-card');
        card.dataset.slot = id;
        const price = product.price == null ? '' : currency.format(product.price);
        card.append(photo(product), node('strong', product.name), node('small', price));
        if (!product.available) card.append(node('small', 'Unavailable on storefront'));
        const controls = node('div', null, 'storefront-editor-card-actions');
        if (destination === home) {
            card.dataset.product = id;
            card.draggable = product.available;
            controls.append(action('↑', () => place(id, order[index - 1]), 'Move ' + product.name + ' earlier',
                index === 0 || !product.available));
            controls.append(action('↓', () => place(id, order[index + 2]), 'Move ' + product.name + ' later',
                index === order.length - 1 || !product.available));
        }
        controls.append(action('Remove', () => removeProduct(id), 'Remove ' + product.name + ' from this placement'));
        card.append(controls);
        return card;
    }

    function render() {
        const list = categories();
        const category = list.find(item => item.id === destination);
        options(fields.destination, {id: home, name: 'Homepage · Featured items'}, list, destination);
        options(fields.parent, {id: '', name: 'Top level'}, list, fields.parent.value);
        const library = catalog.ids.map(id => productRow(cards.get(id)));
        const scrollTop = fields.catalog.scrollTop;
        fields.catalog.replaceChildren(...(library.length ? library : [node('p', 'No products match this search.')]));
        fields.catalog.scrollTop = scrollTop;
        fields.moreProducts.hidden = !catalog.more;

        const page = memberPages.get(destination);
        const edits = categoryChanges(destination);
        const ids = destination === home ? order : [...new Set([
            ...(page?.ids || []).filter(id => isPlaced(cards.get(id), destination)),
            ...edits.filter(change => change.placed).map(change => change.product)
        ])];
        fields.shelfTitle.textContent = category ? categoryPath(category, list) : 'Featured items';
        const empty = page?.loading ? 'Loading category products…' : 'No products in this placement.';
        fields.cards.replaceChildren(...(ids.length ? ids.map(shelfCard) : [node('p', empty)]));
        fields.moreMembers.hidden = !page?.more;
        fields.dropHint.textContent = category ? 'Drop a product here to add it to this category.'
            : 'Drop onto a product to place it before that item, or drop here to add it at the end.';
        fields.removeCategory.hidden = !category;
        fields.removeCategory.disabled = !category || categoryCount(category) !== 0
            || list.some(item => item.parentId === category.id);
        fields.removeCategory.title = fields.removeCategory.disabled ? 'Remove products and subcategories first.' : '';
        fields.publish.disabled = busy || !dirty();
        fields.revert.disabled = busy || !dirty();
    }

    function recordProducts(products) {
        products.forEach(product => cards.set(product.id, product));
        return products.map(product => product.id);
    }

    async function loadCatalog(append = false) {
        const requestId = ++catalogRequest;
        const offset = append ? catalog.offset : 0;
        const params = new URLSearchParams({query: fields.query.value.trim(), offset});
        fields.moreProducts.disabled = true;
        try {
            const result = await request('products.html?' + params);
            if (requestId !== catalogRequest) return;
            const ids = recordProducts(result.products);
            catalog = {ids: [...new Set([...(append ? catalog.ids : []), ...ids])],
                offset: offset + ids.length, more: result.more};
            render();
            if (!append) fields.catalog.scrollTop = 0;
        } catch (error) {
            if (requestId === catalogRequest) status(error.message, true);
        } finally {
            if (requestId === catalogRequest) fields.moreProducts.disabled = false;
        }
    }

    async function loadMembers(id) {
        if (id === home || categoryDrafts.has(id)) return;
        const page = memberPages.get(id) || {ids: [], offset: 0, more: true};
        if (!page.more || page.loading) return;
        const version = generation;
        page.loading = true;
        memberPages.set(id, page);
        if (destination === id) render();
        try {
            const result = await request('products.html?' + new URLSearchParams({categoryId: id, offset: page.offset}));
            if (version !== generation) return;
            const ids = recordProducts(result.products);
            page.ids = [...new Set([...page.ids, ...ids])];
            page.offset += ids.length;
            page.more = result.more;
        } catch (error) {
            if (version === generation) status(error.message, true);
        } finally {
            page.loading = false;
            if (version === generation && destination === id) render();
        }
    }

    function toggle(form, button, open) {
        form.hidden = !open;
        button.setAttribute('aria-expanded', String(open));
        if (open) form.elements.name.focus();
    }

    function setBase(layout) {
        base = layout;
        currency = new Intl.NumberFormat(undefined, {style: 'currency', currency: layout.currency});
        generation++;
        catalogRequest++;
        cards.clear();
        categoryDrafts.clear();
        removedCategories.clear();
        placements.clear();
        memberPages.clear();
        catalog = {ids: [], offset: 0, more: false};
        destination = home;
        order = recordProducts(layout.featured);
        fields.categoryForm.reset();
        toggle(fields.categoryForm, fields.newCategory, false);
        render();
    }

    async function save(revert) {
        if (busy) return;
        busy = true;
        fields.workspace.disabled = true;
        fields.publish.disabled = true;
        fields.revert.disabled = true;
        try {
            status(revert ? 'Loading the published layout…' : 'Publishing changes…');
            const layout = revert ? await request('layout.html') : await request('publish.html', {
                method: 'POST',
                headers: {'Content-Type': 'application/json'},
                body: JSON.stringify({
                    beforeFeatured: featuredChanged() ? base.featured.map(product => product.id) : null,
                    featured: featuredChanged() ? order : null,
                    categories: [...categoryDrafts.values()].map(({id, name, parentId}) => ({key: id, name, parent: parentId})),
                    products: [],
                    placements: [...placements.values()],
                    removedCategories: [...removedCategories]
                })
            });
            setBase(layout);
            status(revert ? 'Reverted to the published layout.' : 'The storefront has been updated.');
            await loadCatalog();
        } catch (error) {
            status(error.message, true);
        } finally {
            busy = false;
            fields.workspace.disabled = !base;
            if (base) render();
        }
    }

    fields.newCategory.onclick = () => {
        const open = fields.categoryForm.hidden;
        if (open) fields.parent.value = destination === home ? '' : destination;
        toggle(fields.categoryForm, fields.newCategory, open);
    };
    fields.newProduct.addEventListener('click', () => { refreshCatalogOnReturn = true; });
    document.addEventListener('visibilitychange', () => {
        if (document.hidden || !refreshCatalogOnReturn || !base || busy) return;
        refreshCatalogOnReturn = false;
        loadCatalog();
    });
    fields.categoryForm.onsubmit = event => {
        event.preventDefault();
        const name = fields.categoryForm.elements.name.value.trim();
        if (!name) return;
        const parent = fields.parent.value || null;
        if (categories().some(category => category.parentId === parent && category.name.toLowerCase() === name.toLowerCase())) {
            status('A category with that name already exists here.', true);
            return;
        }
        const id = 'category-' + (++sequence);
        categoryDrafts.set(id, {id, name, parentId: parent, productCount: 0});
        destination = id;
        fields.categoryForm.reset();
        toggle(fields.categoryForm, fields.newCategory, false);
        render();
        status(name + ' is ready for products. Publish to create the category in the shop.');
    };
    fields.removeCategory.onclick = () => {
        const category = categories().find(item => item.id === destination);
        if (!category || fields.removeCategory.disabled) return;
        if (!categoryDrafts.delete(category.id)) removedCategories.add(category.id);
        destination = home;
        render();
        status(category.name + ' removed from the preview.');
    };
    fields.destination.onchange = () => {
        destination = fields.destination.value;
        render();
        if (!memberPages.has(destination)) loadMembers(destination);
    };
    fields.searchForm.onsubmit = event => { event.preventDefault(); loadCatalog(); };
    fields.moreProducts.onclick = () => loadCatalog(true);
    fields.moreMembers.onclick = () => loadMembers(destination);
    fields.publish.onclick = () => save(false);
    fields.revert.onclick = () => save(true);
    window.addEventListener('beforeunload', event => {
        if (dirty() && !busy) event.preventDefault();
    });
    root.querySelectorAll('[data-width]').forEach(button => button.addEventListener('click', () => {
        root.querySelectorAll('[data-width]').forEach(option => option.setAttribute('aria-pressed', String(option === button)));
        fields.shelf.classList.toggle('storefront-editor-mobile', button.dataset.width === 'mobile');
    }));

    function clearDrag() {
        dragged = null;
        fields.shelf.removeAttribute('data-over');
    }

    root.addEventListener('dragstart', event => {
        const source = event.target.closest('[data-product][draggable=true]');
        if (!source || busy) return;
        dragged = source.dataset.product;
        event.dataTransfer.setData('text/plain', dragged);
        event.dataTransfer.effectAllowed = 'copyMove';
    });
    root.addEventListener('dragend', clearDrag);
    fields.shelf.addEventListener('dragover', event => {
        if (!dragged || busy) return;
        event.preventDefault();
        event.dataTransfer.dropEffect = destination === home && order.includes(dragged) ? 'move' : 'copy';
        fields.shelf.dataset.over = '';
    });
    fields.shelf.addEventListener('dragleave', event => {
        if (!fields.shelf.contains(event.relatedTarget)) fields.shelf.removeAttribute('data-over');
    });
    fields.shelf.addEventListener('drop', event => {
        if (!dragged) return;
        event.preventDefault();
        place(dragged, event.target.closest('[data-slot]')?.dataset.slot);
        clearDrag();
    });

    save(true).then(() => {
        if (base && fields.status.dataset.state !== 'error') status('Choose a placement, then drag or add products.');
    });
})();
