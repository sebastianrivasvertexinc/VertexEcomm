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
    var conditionEvaluation;
    var categoryReview = 0;
    var loadingConditions = false;
    var reviewedProduct;
    var pendingAction;
    var identifierType;
    var loadingIdentifierType = false;
    var pendingJob;
    var pollInterval = 15000;
    var pollWindow = 10 * 60 * 1000;

    function productInput() {
        var editor = window.CKEDITOR && window.CKEDITOR.instances[descriptionInput.name];
        var description = editor ? editor.getData() : descriptionInput.value;
        return {
            sku: skuInput.value.trim(),
            title: titleInput.value.trim(),
            identifier: fields.identifier.value.trim(),
            description: new DOMParser().parseFromString(description, 'text/html').body.textContent.trim()
        };
    }

    function status(message, state) {
        fields.status.hidden = !message;
        fields.statusText.textContent = message;
        if (state === 'pending') fields.status.className = 'alert alert-info';
        else if (state === 'error') fields.status.className = 'alert alert-danger';
        else if (state === 'success') fields.status.className = 'alert alert-success';
        else fields.status.className = 'alert alert-secondary';
        fields.status.dataset.state = state || '';
    }

    function refreshControls() {
        var busy = !!pendingAction;
        var sku = skuInput.value.trim();
        var title = titleInput.value.trim();
        var saved = Number(productId) > 0 && sku === savedSku && title === savedTitle;
        var categorySelected = !!fields.category.value;
        fields.saveFirst.hidden = saved;
        fields.sku.textContent = sku;
        fields.title.textContent = title;
        fields.driverMode.disabled = busy;
        fields.nameDriverOption.disabled = title.length > 40;
        if (fields.nameDriverOption.disabled) fields.driverMode.value = 'sku';
        var usesName = fields.driverMode.value === 'sku-and-name';
        fields.nameDriver.hidden = !usesName;
        fields.classDescription.textContent = title.length > 40
            ? 'To map by product name, save a name of 40 characters or fewer. O Series uses it as the Product Class code.'
            : usesName ? 'An older SKU-only mapping to the same category stays in place.' : '';
        fields.classDescription.hidden = !fields.classDescription.textContent;
        fields.recommend.disabled = busy || !!pendingJob || !identifierType;
        fields.search.disabled = busy;
        fields.query.disabled = busy;
        fields.category.disabled = busy;
        fields.identifierSpinner.hidden = !loadingIdentifierType;
        fields.recommendSpinner.hidden = pendingAction !== 'recommend';
        fields.searchSpinner.hidden = pendingAction !== 'categories';
        fields.publishSpinner.hidden = pendingAction !== 'publish';
        fields.conditionSpinner.hidden = !loadingConditions;
        fields.publish.disabled = busy || loadingConditions || !saved || !categorySelected;
    }

    function matchesCategory(selected, name) {
        return !!(selected && selected.dataset.name && name)
            && selected.dataset.name.trim().toLowerCase() === name.trim().toLowerCase();
    }

    function renderConditions(conditions) {
        fields.conditions.textContent = '';
        fields.conditionSummary.textContent = conditions.length
            ? 'Select the conditions that apply to this product.'
            : 'Condition details are unavailable for this selection. Review Vertex Tax Content and add any applicable notes below.';
        conditions.forEach(function (condition) {
            var label = document.createElement('label');
            var checkbox = document.createElement('input');
            label.className = 'smart-categorization-check';
            checkbox.type = 'checkbox';
            checkbox.value = condition;
            label.append(checkbox, document.createTextNode(condition));
            fields.conditions.appendChild(label);
        });
    }

    async function reviewCategory() {
        var review = ++categoryReview;
        var selected = fields.category.selectedOptions[0];
        var description = selected && selected.dataset.description;
        fields.categoryDescriptionText.textContent = description || '';
        fields.categoryDescription.open = false;
        fields.categoryDescription.hidden = !description;
        fields.review.hidden = !fields.category.value;
        fields.notes.value = '';
        var product = fields.category.value ? productInput() : null;
        reviewedProduct = product && JSON.stringify(product);
        var recommendationMatches = recommendation && matchesCategory(selected, recommendation.category)
            && recommendedProduct === reviewedProduct;
        var conditions = (selected && selected.qualifyingConditions) || [];
        if (recommendationMatches) {
            conditions = Array.from(new Set(conditions.concat(recommendation.qualifyingConditions || [])));
        }
        loadingConditions = !conditions.length && !!recommendationMatches;
        if (loadingConditions) {
            fields.conditions.textContent = '';
            fields.conditionSummary.textContent = 'Checking qualifying conditions with Vertex…';
        } else {
            renderConditions(conditions);
        }
        refreshControls();
        if (!loadingConditions) return;

        var evaluation = conditionEvaluation || (conditionEvaluation = send('evaluate-conditions', product));
        try {
            var result = await evaluation;
            if (review !== categoryReview) return;
            renderConditions(reviewedProduct === JSON.stringify(productInput())
                && matchesCategory(selected, result.category) ? result.qualifyingConditions || [] : []);
        } catch (error) {
            if (conditionEvaluation === evaluation) conditionEvaluation = null;
            if (review === categoryReview) {
                fields.conditionSummary.textContent = 'Vertex could not evaluate qualifying conditions. Review Vertex Tax Content and add any applicable notes below.';
            }
        } finally {
            if (review === categoryReview) {
                loadingConditions = false;
                refreshControls();
            }
        }
    }

    async function send(action, data, query) {
        var options = {
            credentials: 'same-origin',
            headers: {'X-Requested-With': 'XMLHttpRequest'}
        };
        if (data !== undefined) {
            options.method = 'POST';
            options.headers['Content-Type'] = 'application/json';
            options.body = JSON.stringify(data);
        }
        var response = await fetch(tile.dataset.url + '/' + action + '.html' + (query || ''), options);
        var contentType = response.headers.get('content-type') || '';
        if (!contentType.includes('application/json')) {
            throw new Error('The server returned an unexpected response. Refresh the product page and try again.');
        }
        var result = await response.json();
        if (!response.ok) {
            var error = new Error(result.message || 'The request could not be completed.');
            error.status = response.status;
            throw error;
        }
        return result;
    }

    async function request(action, data, loading, handleResult) {
        if (pendingAction) return;
        pendingAction = action;
        refreshControls();
        status(loading, 'pending');
        try {
            handleResult(await send(action, data));
        } catch (error) {
            status(error.message, 'error');
        } finally {
            pendingAction = null;
            refreshControls();
        }
    }

    function clearCategory() {
        fields.category.textContent = '';
        fields.results.hidden = true;
        reviewCategory();
    }

    function showJobStatus(message, state) {
        fields.jobStatus.hidden = !message;
        fields.jobStatus.className = 'alert ' + (state === 'error' ? 'alert-danger' : 'alert-info');
        if (fields.jobMessage.textContent !== message) fields.jobMessage.textContent = message;
        fields.jobSpinner.hidden = state !== 'pending';
        fields.checkStatus.hidden = state !== 'paused';
    }

    function waitForRecommendation(delay) {
        if (Date.now() + delay >= pendingJob.deadline) {
            showJobStatus('Automatic status checks have paused. Check the existing job to continue.', 'paused');
            return;
        }
        window.setTimeout(checkRecommendation, delay);
    }

    function finishRecommendation(job, result) {
        if (result.state === 'failed') {
            showJobStatus(result.message, 'error');
            return;
        }
        if (job.product !== JSON.stringify(productInput())) {
            showJobStatus('Product details changed. Request a new recommendation for the current details.', 'error');
            return;
        }
        showJobStatus('');
        fields.jobId.value = job.id;
        showRecommendation(result, job.product);
    }

    function showRecommendation(result, product) {
        recommendation = result;
        recommendedProduct = product;
        conditionEvaluation = null;
        fields.recommendation.hidden = false;
        var details = [];
        if (result.jobId) details.push('Vertex job ID: ' + result.jobId);
        if (result.identifierType) details.push(result.identifierType + ': ' + result.identifier);
        if (result.qualifyingConditions && result.qualifyingConditions.length) {
            details.push('Qualifying conditions: ' + result.qualifyingConditions.join(', '));
        }
        if (result.reasoning) details.push(result.reasoning);
        if (result.completedAt) details.push('Completed ' + new Date(result.completedAt).toLocaleString());
        fields.recommendationDetails.hidden = !details.length;
        fields.recommendationDetailText.textContent = details.join(' · ');
        if (result.category) {
            var confidence = result.confidence;
            var number = Number(confidence);
            if (confidence && number >= 0 && number <= 100) {
                confidence = new Intl.NumberFormat(undefined, {style: 'percent', maximumFractionDigits: 1})
                    .format(number > 1 ? number / 100 : number);
            }
            if (!fields.query.value.trim()) fields.query.value = result.category;
            fields.recommendation.textContent = 'Suggested category: ' + result.category
                + (confidence ? ' (' + confidence + ' confidence)' : '');
        } else {
            fields.recommendation.textContent = 'Vertex returned no category recommendation. Enter a category name or code under Vertex Tax Rules to continue.';
        }
    }

    function showConfirmation(confirmation) {
        fields.confirmationCategory.textContent = 'Published to ' + confirmation.category;
        var details = ['SKU ' + confirmation.sku];
        if (confirmation.productClassCode) details.push('Product Class ' + confirmation.productClassCode);
        details.push('Mapping ID ' + confirmation.mappingId);
        if (confirmation.keptSkuMapping) details.push('Original SKU-only mapping kept');
        fields.confirmationDetails.textContent = details.join(' · ');
        fields.confirmation.hidden = false;
        if (confirmation.sku === skuInput.value.trim()) {
            fields.driverMode.value = confirmation.includeProductClass ? 'sku-and-name' : 'sku';
            refreshControls();
        }
    }

    async function loadSavedCategorization() {
        if (!Number(productId)) return;
        try {
            var saved = await send('saved', undefined, '?productId=' + encodeURIComponent(productId));
            if (!saved.recommendation && !saved.confirmation && !saved.pendingJob) return;
            fields.enabled.checked = true;
            await toggleWorkflow();
            if (saved.confirmation && fields.confirmation.hidden) showConfirmation(saved.confirmation);
            if (saved.recommendation && !recommendation && !pendingJob) {
                var restored = saved.recommendation;
                if (identifierType === restored.identifierType && identifierType !== 'SKU' && !fields.identifier.value) {
                    fields.identifier.value = restored.identifier;
                }
                var product = productInput();
                var snapshot = restored.sku === product.sku && restored.title === product.title
                    && restored.description === product.description
                    && (restored.identifierType === 'SKU' || restored.identifier === product.identifier)
                    ? JSON.stringify(product) : null;
                showRecommendation(restored, snapshot);
            }
            if (saved.pendingJob && !pendingJob && !pendingAction) {
                var job = saved.pendingJob;
                if (identifierType === job.identifierType && identifierType !== 'SKU') {
                    fields.identifier.value = job.identifier;
                }
                beginPolling(job.id, productInput());
            }
        } catch (error) {
            status('Could not load saved Smart Categorization details. ' + error.message, 'error');
        }
    }

    async function checkRecommendation() {
        var job = pendingJob;
        showJobStatus('Vertex is categorizing this product. This may take a few minutes.', 'pending');
        try {
            var result = await send('status', {jobId: job.id});
            if (result.state === 'pending') {
                waitForRecommendation(pollInterval);
                return;
            }
            pendingJob = null;
            finishRecommendation(job, result);
        } catch (error) {
            if (error.status === 429) {
                showJobStatus(error.message + ' Status will be checked automatically.', 'pending');
                waitForRecommendation(60000);
            } else if (!error.status || error.status >= 500) {
                showJobStatus('Vertex status is temporarily unavailable. Checking again shortly.', 'pending');
                waitForRecommendation(pollInterval);
            } else {
                pendingJob = null;
                showJobStatus(error.message, 'error');
            }
        } finally {
            refreshControls();
        }
    }

    fields.checkStatus.addEventListener('click', function () {
        if (!pendingJob || fields.checkStatus.hidden) return;
        pendingJob.deadline = Date.now() + pollWindow;
        checkRecommendation();
    });

    async function toggleWorkflow() {
        fields.workflow.hidden = !fields.enabled.checked;
        if (!fields.enabled.checked || identifierType || loadingIdentifierType) return;
        loadingIdentifierType = true;
        fields.identifierStatus.textContent = 'Checking the store’s identifier type…';
        refreshControls();
        try {
            var identifierSettings = await send('identifier');
            identifierType = identifierSettings.type;
            fields.identifierStatus.textContent = 'Identifier Sent to Vertex: ' + identifierType
                + (identifierSettings.serverManaged ? ' (set on the server)' : '')
                + (identifierType === 'SKU' ? '. The product SKU will be used.' : '.');
            fields.identifierLabel.textContent = identifierType === 'GTIN' ? 'Product GTIN (Barcode Number)'
                : 'Product ' + identifierType;
            fields.identifierField.hidden = identifierType === 'SKU';
        } catch (error) {
            fields.identifierStatus.textContent = error.message + ' Turn Smart Categorization off and on to check again.';
        } finally {
            loadingIdentifierType = false;
            refreshControls();
        }
    }

    fields.enabled.addEventListener('change', toggleWorkflow);
    function beginPolling(id, product) {
        fields.jobId.value = id;
        pendingJob = {id: id, product: JSON.stringify(product), deadline: Date.now() + pollWindow};
        status('');
        showJobStatus('Vertex is categorizing this product. This may take a few minutes.', 'pending');
        refreshControls();
        waitForRecommendation(pollInterval);
    }

    fields.recommend.addEventListener('click', function () {
        if (pendingAction || pendingJob || !identifierType) return;
        var product = productInput();
        if (identifierType !== 'SKU' && !product.identifier) {
            status('Enter the product ' + identifierType + ' to get a recommendation.', 'error');
            fields.identifier.focus();
            return;
        }
        recommendation = null;
        recommendedProduct = null;
        conditionEvaluation = null;
        fields.jobId.value = '';
        fields.recommendation.hidden = true;
        fields.recommendationDetails.hidden = true;
        clearCategory();
        showJobStatus('');
        request('recommend', Object.assign({productId: productId}, product), 'Submitting the product to Vertex…', function (result) {
            beginPolling(result.jobId, product);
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
                option.qualifyingConditions = result.qualifyingConditions;
                fields.category.add(option);
            });
            fields.results.hidden = results.length === 0;
            if (results.length === 1) {
                fields.category.value = results[0].id;
                reviewCategory();
                status('');
                return;
            }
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
    fields.driverMode.addEventListener('change', refreshControls);
    fields.publish.addEventListener('click', function () {
        var product = productInput();
        if (reviewedProduct !== JSON.stringify(product)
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
            includeProductClass: fields.driverMode.value === 'sku-and-name',
            qualifyingConditions: conditions.filter(Boolean).join('\n')
        }, 'Publishing taxability drivers and mappingâ€¦', function (result) {
            var outcome = result.action === 'updated' ? 'Updated the mapping to '
                : result.alreadyMapped ? 'Already mapped to ' : 'Published to ';
            if (result.confirmation) {
                showConfirmation(result.confirmation);
                form.querySelectorAll('[data-vertex-tax-category]').forEach(function (input) {
                    input.value = result.confirmation.category;
                });
                status('');
                return;
            }
            status(outcome + result.category
                + '. O Series mapping ID: ' + result.mappingId, 'success');
        });
    });
    skuInput.addEventListener('input', refreshControls);
    titleInput.addEventListener('input', refreshControls);
    refreshControls();
    loadSavedCategorization();
}());
