(function () {
    'use strict';

    var tile = document.getElementById('smart-categorization');
    if (!tile) return;

    var form = tile.closest('form');
    var fields = {};
    tile.querySelectorAll('[data-smart]').forEach(function (element) {
        fields[element.dataset.smart] = element;
    });
    var skuInput = form.querySelector('#sku');
    var titleInput = form.querySelector('#name0');
    var descriptionInput = form.querySelector('[name="descriptions[0].description"]');
    var productId = form.elements.namedItem('product.id').value;
    var savedSku = skuInput.value.trim();
    var savedTitle = titleInput.value.trim();
    var recommendation;
    var recommendedProduct;
    var busy = false;

    function productInput() {
        var editor = window.CKEDITOR && window.CKEDITOR.instances[descriptionInput.name];
        var description = editor ? editor.getData() : descriptionInput.value;
        return {
            sku: skuInput.value.trim(),
            title: titleInput.value.trim(),
            description: new DOMParser().parseFromString(description, 'text/html').body.textContent.trim()
        };
    }

    function status(message, state) {
        fields.status.hidden = !message;
        fields.statusText.textContent = message;
        fields.spinner.hidden = state !== 'pending';
        if (state === 'pending') fields.status.className = 'alert alert-info';
        else if (state === 'error') fields.status.className = 'alert alert-danger';
        else if (state === 'success') fields.status.className = 'alert alert-success';
        else fields.status.className = 'alert alert-secondary';
        fields.status.dataset.state = state || '';
    }

    function refreshControls() {
        var sku = skuInput.value.trim();
        var title = titleInput.value.trim();
        var saved = Number(productId) > 0 && sku === savedSku && title === savedTitle;
        var categorySelected = !!fields.category.value;
        fields.saveFirst.hidden = saved;
        fields.sku.textContent = sku;
        fields.title.textContent = title;
        fields.includeProductClass.disabled = busy || title.length > 40;
        if (title.length > 40) fields.includeProductClass.checked = false;
        fields.classDescription.textContent = title.length > 40
            ? 'O Series limits product class codes to 40 characters.'
            : 'Selecting both drivers makes the mapping require both the SKU and the product class.';
        fields.recommend.disabled = busy;
        fields.search.disabled = busy;
        fields.query.disabled = busy;
        fields.category.disabled = busy;
        fields.publish.disabled = busy || !saved || !categorySelected;
    }

    function reviewCategory() {
        var selected = fields.category.selectedOptions[0];
        var description = selected && selected.dataset.description;
        fields.categoryDescription.textContent = description || '';
        fields.categoryDescription.hidden = !description;
        fields.review.hidden = !fields.category.value;
        fields.notes.value = '';
        fields.includeProductClass.checked = false;
        fields.conditions.textContent = '';
        var recommendationMatches = recommendation && selected && selected.dataset.name
            && selected.dataset.name.toLowerCase() === recommendation.category.toLowerCase()
            && recommendedProduct === JSON.stringify(productInput());
        var conditions = recommendationMatches ? recommendation.qualifyingConditions : [];
        fields.conditionSummary.textContent = conditions.length
            ? 'Select the conditions that apply to this product.'
            : 'Vertex supplied no condition details for this selection. Add any conditions you verified.';
        conditions.forEach(function (condition) {
            var label = document.createElement('label');
            var checkbox = document.createElement('input');
            label.className = 'smart-categorization-check';
            checkbox.type = 'checkbox';
            checkbox.value = condition;
            label.append(checkbox, document.createTextNode(condition));
            fields.conditions.appendChild(label);
        });
        refreshControls();
    }

    async function request(action, data, loading, handleResult) {
        if (busy) return;
        busy = true;
        refreshControls();
        status(loading, 'pending');
        try {
            var response = await fetch(tile.dataset.url + '/' + action + '.html', {
                method: 'POST',
                credentials: 'same-origin',
                headers: {'Content-Type': 'application/json', 'X-Requested-With': 'XMLHttpRequest'},
                body: JSON.stringify(data)
            });
            var contentType = response.headers.get('content-type') || '';
            if (!contentType.includes('application/json')) {
                throw new Error('The server returned an unexpected response. Refresh the product page and try again.');
            }
            var result = await response.json();
            if (!response.ok) throw new Error(result.message || 'The request could not be completed.');
            handleResult(result);
        } catch (error) {
            status(error.message, 'error');
        } finally {
            busy = false;
            refreshControls();
        }
    }

    function clearCategory() {
        fields.category.textContent = '';
        fields.results.hidden = true;
        reviewCategory();
    }

    fields.enabled.addEventListener('change', function () {
        fields.workflow.hidden = !fields.enabled.checked;
    });
    fields.recommend.addEventListener('click', function () {
        var product = productInput();
        recommendation = null;
        fields.recommendation.hidden = true;
        clearCategory();
        request('recommend', product, 'Checking the product with Smart Categorizationâ€¦', function (result) {
            if (JSON.stringify(product) !== JSON.stringify(productInput())) {
                status('Product details changed. Request a new recommendation to review them.', 'error');
                return;
            }
            recommendation = result;
            recommendedProduct = JSON.stringify(product);
            fields.recommendation.hidden = false;
            if (result.category) {
                fields.recommendation.textContent = 'Suggested category: ' + result.category
                    + (result.confidence ? ' (' + result.confidence + ' confidence)' : '');
                fields.query.value = result.category;
                status('Find the suggested category in O Series or enter a different name or code.');
            } else {
                fields.recommendation.textContent = 'Smart Categorization returned no category recommendation.';
                status('Enter an O Series category name or code to continue.');
            }
        });
    });
    fields.search.addEventListener('click', function () {
        var query = fields.query.value.trim();
        clearCategory();
        request('categories', {query: query}, 'Looking up O Series categoriesâ€¦', function (results) {
            fields.category.add(new Option('Select a category', ''));
            results.forEach(function (result) {
                var label = result.name + (result.code && result.code !== result.name ? ' (' + result.code + ')' : '');
                var option = new Option(label, result.id);
                option.dataset.name = result.name;
                option.dataset.description = result.description || '';
                fields.category.add(option);
            });
            fields.results.hidden = results.length === 0;
            status(results.length ? 'Select a taxability category to review its mapping.' : 'No active category matched that exact name or code.');
        });
    });
    fields.query.addEventListener('keydown', function (event) {
        if (event.key === 'Enter') {
            event.preventDefault();
            fields.search.click();
        }
    });
    fields.category.addEventListener('change', function () {
        status('');
        reviewCategory();
    });
    fields.publish.addEventListener('click', function () {
        var product = productInput();
        if (recommendedProduct && recommendedProduct !== JSON.stringify(product)
            && fields.conditions.childElementCount) {
            reviewCategory();
            status('Product details changed. Review the qualifying conditions again before publishing.', 'error');
            return;
        }
        var conditions = Array.from(fields.conditions.querySelectorAll('input:checked'), function (input) {
            return input.value;
        });
        conditions.push(fields.notes.value.trim());
        request('publish', {
            productId: productId,
            sku: product.sku,
            title: product.title,
            categoryId: fields.category.value,
            includeProductClass: fields.includeProductClass.checked,
            qualifyingConditions: conditions.filter(Boolean).join('\n')
        }, 'Publishing taxability drivers and mappingâ€¦', function (result) {
            status((result.alreadyMapped ? 'Already mapped to ' : 'Published to ') + result.category
                + '. O Series mapping ID: ' + result.mappingId, 'success');
        });
    });
    skuInput.addEventListener('input', refreshControls);
    titleInput.addEventListener('input', refreshControls);
    refreshControls();
}());
