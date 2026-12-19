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
    var missingSavedAttributes = !Number(productId);
    var savedSku = skuInput.value.trim();
    var savedTitle = titleInput.value.trim();
    var recommendation;
    var lastConfirmation;
    var mappingReview;
    var hierarchyRequest;
    var hierarchyBatch;
    var hierarchyView;
    var searchCategories = [];
    var categoryOptions = new WeakMap();
    var pendingAction;
    var identifierType;
    var loadingIdentifierType = false;
    var pendingJob;
    var pollInterval = 15000;
    var pollWindow = 10 * 60 * 1000;

    function descriptionEditor() {
        return descriptionInput && window.Jodit?.instances[descriptionInput.id];
    }

    function productDescription() {
        var description = descriptionEditor()?.value ?? descriptionInput?.value ?? '';
        return new DOMParser().parseFromString(description, 'text/html').body.textContent.trim();
    }

    function productInput() {
        return {
            sku: skuInput.value.trim(),
            title: titleInput.value.trim(),
            identifier: fields.identifier.value.trim(),
            description: productDescription()
        };
    }

    function refreshProductDetailsWarning() {
        if (!fields.enabled.checked) return;
        fields.descriptionWarning.hidden = !!productDescription();
        fields.attributesWarning.hidden = !missingSavedAttributes;
        fields.productDetailsWarning.hidden = fields.descriptionWarning.hidden && fields.attributesWarning.hidden;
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
        fields.publishSpinner.hidden = pendingAction !== 'publish' && pendingAction !== 'mapping-review';
        fields.publish.disabled = busy || !saved || !categorySelected;
        if (mappingReview && mappingReview.selection !== JSON.stringify(mappingInput())) {
            mappingReview = null;
            fields.mappingReview.hidden = true;
        }
        if (lastConfirmation && (sku !== lastConfirmation.sku || title !== savedTitle
                || fields.category.value !== lastConfirmation.categoryId
                || usesName !== lastConfirmation.includeProductClass)) {
            fields.confirmation.hidden = true;
        }
        fields.refreshMappings.hidden = !mappingReview;
        fields.refreshMappings.disabled = fields.publish.disabled;
        fields.publishLabel.textContent = mappingReview
            ? mappingReview.result.mappings.length ? 'Confirm and continue' : 'Confirm and publish to O Series'
            : fields.confirmation.hidden ? 'Check mappings in O Series' : 'Refresh O Series mappings';
    }

    function addCategoryOption(category) {
        var label = category.name + (category.code && category.code !== category.name ? ' (' + category.code + ')' : '');
        var option = new Option(label, category.id);
        categoryOptions.set(option, category);
        fields.category.add(option);
    }

    function updateHierarchySelection() {
        var selected = fields.category.value;
        fields.categoryHierarchy.hidden = !selected;
        var buttons = Array.from(fields.hierarchyTree.querySelectorAll('button'));
        if (!buttons.some(function (button) { return button.value === selected; })) {
            hierarchyRequest = null;
            hierarchyView = null;
            fields.categoryHierarchy.open = false;
            fields.hierarchyTree.replaceChildren();
            fields.hierarchyStatus.textContent = '';
            fields.hierarchyParent.hidden = true;
        } else {
            buttons.forEach(function (button) {
                button.setAttribute('aria-pressed', String(button.value === selected));
            });
        }
    }

    function renderHierarchy(categories, selected) {
        var ids = new Set(categories.map(function (category) { return category.id.toLowerCase(); }));
        var branches = new Map();
        var visited = new Set();
        categories.forEach(function (category) {
            var parent = (category.parentCategoryId || '').toLowerCase();
            var key = ids.has(parent) ? parent : '';
            if (!branches.has(key)) branches.set(key, []);
            branches.get(key).push(category);
        });

        function addBranch(list, category) {
            var id = category.id.toLowerCase();
            if (visited.has(id)) return;
            visited.add(id);
            var item = document.createElement('li');
            var button = document.createElement('button');
            button.type = 'button';
            button.value = Array.from(fields.category.options).find(function (option) {
                return option.value.toLowerCase() === id;
            })?.value || category.id;
            button.textContent = category.name;
            button.setAttribute('aria-pressed', String(button.value === selected));
            button.addEventListener('click', function () {
                if (pendingAction || fields.category.value === button.value) return;
                if (!Array.from(fields.category.options).some(function (option) { return option.value === button.value; })) {
                    addCategoryOption(category);
                }
                fields.category.value = button.value;
                status('');
                reviewCategory();
            });
            item.appendChild(button);
            var children = branches.get(id);
            if (children && children.length) {
                var childList = document.createElement('ul');
                children.forEach(function (child) { addBranch(childList, child); });
                if (childList.childElementCount) item.appendChild(childList);
            } else {
                var leaf = document.createElement('small');
                leaf.className = 'smart-category-leaf';
                leaf.textContent = 'No subcategories';
                item.appendChild(leaf);
            }
            list.appendChild(item);
        }

        var tree = document.createElement('ul');
        (branches.get('') || []).forEach(function (category) { addBranch(tree, category); });
        categories.forEach(function (category) { addBranch(tree, category); });
        fields.hierarchyTree.replaceChildren(tree);
    }

    function cachedHierarchy(id, includeParent, batch) {
        var key = id.toLowerCase() + ':' + includeParent;
        if (batch.loads.has(key)) return batch.loads.get(key);
        var storageKey = 'shopizer-vertex-hierarchy-v1:' + tile.dataset.storeId + ':' + key;
        var saved;
        if (!batch.refresh && tile.dataset.storeId) {
            try {
                saved = JSON.parse(localStorage.getItem(storageKey));
            } catch (ignored) {
                // Browsers can disable local storage.
            }
        }
        var load = saved && saved.checkedAt && Array.isArray(saved.categories) ? Promise.resolve(saved)
            : send('category-hierarchy', undefined, '?categoryId=' + encodeURIComponent(id) + '&includeParent=' + includeParent)
                .then(function (result) {
                    result.checkedAt = Date.now();
                    if (tile.dataset.storeId && hierarchyBatch === batch) {
                        try {
                            localStorage.setItem(storageKey, JSON.stringify(result));
                        } catch (ignored) {
                            // Keep using the in-page result when storage is unavailable or full.
                        }
                    }
                    return result;
                })
                .catch(function (error) {
                    batch.loads.delete(key);
                    throw error;
                });
        batch.loads.set(key, load);
        return load;
    }

    async function loadHierarchy(view) {
        if (!fields.categoryHierarchy.open || !fields.category.value || !hierarchyBatch) return;
        if (hierarchyView && (hierarchyView.id !== view.id || hierarchyView.includeParent !== view.includeParent)) {
            fields.hierarchyTree.replaceChildren();
            fields.hierarchyParent.hidden = true;
        }
        hierarchyView = view;
        var loading = cachedHierarchy(view.id, view.includeParent, hierarchyBatch);
        hierarchyRequest = loading;
        fields.hierarchyStatus.textContent = 'Loading the O Series category hierarchy…';
        try {
            var result = await loading;
            if (hierarchyRequest !== loading || hierarchyView !== view) return;
            renderHierarchy(result.categories, fields.category.value);
            fields.hierarchyStatus.textContent = 'Last checked ' + new Date(result.checkedAt).toLocaleString();
            fields.hierarchyParent.hidden = !view.includeParent && !result.parentCategoryId;
            fields.hierarchyParent.textContent = view.includeParent ? 'Browse selected category' : 'Browse parent branch';
        } catch (error) {
            if (hierarchyRequest !== loading) return;
            fields.hierarchyStatus.textContent = error.message
                + (fields.hierarchyTree.childElementCount ? ' Showing the previous result.' : '');
        } finally {
            if (hierarchyRequest === loading) hierarchyRequest = null;
        }
    }

    async function mapSearchHierarchies(refresh) {
        var batch = {loads: new Map(), refresh: refresh};
        hierarchyBatch = batch;
        fields.refreshHierarchy.disabled = true;
        fields.hierarchyProgress.textContent = refresh ? 'Checking for updates…' : 'Checking subcategories…';
        if (fields.categoryHierarchy.open) {
            loadHierarchy(hierarchyView || {id: fields.category.value, includeParent: false});
        }
        var completed = 0;
        for (var category of searchCategories) {
            if (hierarchyBatch !== batch) return;
            try {
                await cachedHierarchy(category.id, false, batch);
                completed++;
            } catch (ignored) {
                // Keep other search results available if one branch fails.
            }
        }
        if (hierarchyBatch !== batch) return;
        fields.refreshHierarchy.disabled = false;
        fields.hierarchyProgress.textContent = completed === searchCategories.length
            ? (refresh ? 'Category trees refreshed.' : 'Category trees ready.')
            : 'Mapped ' + completed + ' of ' + searchCategories.length + ' categories. Check for updates to retry.';
    }

    function reviewCategory() {
        var category = categoryOptions.get(fields.category.selectedOptions[0]);
        var description = responseValue(category?.description);
        var conditions = responseFields([['Qualifying conditions', category?.qualifyingConditions]]);
        fields.categoryDescriptionText.replaceChildren(...[description, conditions].filter(Boolean));
        fields.categoryDescription.open = false;
        fields.categoryDescription.hidden = !fields.categoryDescriptionText.childElementCount;
        fields.review.hidden = !fields.category.value;
        updateHierarchySelection();
        refreshControls();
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
        searchCategories = [];
        hierarchyBatch = null;
        fields.hierarchyProgress.textContent = '';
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
        showRecommendation(result);
    }

    function responseLabel(value) {
        var label = value.replace(/([a-z])([A-Z])/g, '$1 $2').replace(/_+/g, ' ');
        return label.charAt(0).toUpperCase() + label.slice(1);
    }

    function readableResponseCode(value) {
        if (typeof value !== 'string') return value;
        return value.split(/([,;]\s*)/).map(function (entry) {
            return /^[a-z\d]+(?:_[a-z\d]+)+$/i.test(entry.trim()) ? entry.replace(/_/g, ' ') : entry;
        }).join('');
    }

    function responseValue(value) {
        if (value == null || (typeof value === 'string' && !value.trim())) return null;
        if (Array.isArray(value)) {
            var list = document.createElement('ul');
            list.className = 'smart-response-list';
            value.forEach(function (entry) {
                var content = responseValue(entry);
                if (!content) return;
                var item = document.createElement('li');
                item.appendChild(content);
                list.appendChild(item);
            });
            return list.childElementCount ? list : null;
        }
        if (typeof value === 'object') {
            return responseFields(Object.entries(value).map(function ([label, entry]) {
                return [responseLabel(label), entry];
            }));
        }
        var text = document.createElement('p');
        text.className = 'smart-response-text';
        text.textContent = String(value).trim();
        return text;
    }

    function responseFields(entries) {
        var list = document.createElement('dl');
        list.className = 'smart-response-fields';
        entries.forEach(function ([label, value]) {
            if (/^(category|confidence|evidence type|sources?|source type|type)$/i.test(label)) {
                value = Array.isArray(value) ? value.map(readableResponseCode) : readableResponseCode(value);
            }
            var content = responseValue(value);
            if (!content) return;
            var row = document.createElement('div');
            var term = document.createElement('dt');
            var detail = document.createElement('dd');
            term.textContent = label;
            detail.appendChild(content);
            row.append(term, detail);
            list.appendChild(row);
        });
        return list.childElementCount ? list : null;
    }

    function recommendationReasoning(reasoning) {
        if (typeof reasoning !== 'string' || !reasoning.trim()) return responseValue(reasoning);

        // Older results put taxonomy codes and evidence fields into one text value.
        var fieldName = 'confidence|evidence(?:[ _]+types?)?|sources?(?:[ _]+types?)?';
        var fieldPattern = new RegExp('(?:^|\\s)(' + fieldName + ')[ \\t]*:[ \\t]*', 'gi');
        var endsInField = new RegExp('(?:^|\\s)(?:' + fieldName + ')\\s*:[^\\n]+$', 'i');
        var categoryPattern = /(^|\s)([a-z\d]+(?:_[a-z\d]+)+)[ \t]*:[ \t]*/gi;
        var sections = [];
        var title;
        var start = 0;
        for (var match of reasoning.matchAll(categoryPattern)) {
            var codeStart = match.index + match[1].length;
            var beforeCode = reasoning.slice(start, codeStart);
            var linePrefix = beforeCode.slice(beforeCode.lastIndexOf('\n') + 1);
            if (!/^\s*$/.test(linePrefix) && !endsInField.test(beforeCode)) continue;
            if (title || beforeCode.trim()) sections.push([title, beforeCode]);
            title = responseLabel(match[2]);
            start = match.index + match[0].length;
        }
        sections.push([title, reasoning.slice(start)]);

        var list = document.createElement('ul');
        list.className = 'smart-reasoning-list';
        sections.forEach(function ([heading, body]) {
            var item = document.createElement('li');
            if (heading) {
                var label = document.createElement('strong');
                label.textContent = heading;
                item.appendChild(label);
            }
            var matches = Array.from(body.matchAll(fieldPattern));
            var prose = responseValue(body.slice(0, matches.length ? matches[0].index : body.length));
            if (prose) item.appendChild(prose);
            var details = responseFields(matches.map(function (field, index) {
                var value = body.slice(field.index + field[0].length, matches[index + 1]?.index).trim();
                return [responseLabel(field[1].toLowerCase()), value];
            }));
            if (details) item.appendChild(details);
            if (item.childElementCount) list.appendChild(item);
        });
        return list.childElementCount ? list : responseValue(reasoning);
    }

    function showRecommendation(result) {
        recommendation = result;
        fields.recommendation.hidden = false;
        var completedAt = result.completedAt ? new Date(result.completedAt) : null;
        var jobDetails = responseFields([
            [result.identifierType || 'Product identifier', result.identifier],
            ['Completed', completedAt && !isNaN(completedAt) ? completedAt.toLocaleString() : null],
            ['Vertex job ID', result.jobId]
        ]);
        var reasoning = recommendationReasoning(result.reasoning);
        var evidence = responseFields([
            ['Evidence', result.evidence],
            ['Evidence type', result.evidenceType],
            ['Sources', result.sources],
            ['Source type', result.sourceType],
            ['Qualifying conditions', result.qualifyingConditions]
        ]);
        fields.recommendationDetailText.replaceChildren(...[reasoning, evidence, jobDetails].filter(Boolean));
        fields.recommendationDetails.hidden = !fields.recommendationDetailText.childElementCount;
        if (result.category) {
            var confidence = result.confidence;
            var number = Number(confidence);
            if (confidence && number >= 0 && number <= 100) {
                confidence = new Intl.NumberFormat(undefined, {style: 'percent', maximumFractionDigits: 1})
                    .format(number > 1 ? number / 100 : number);
            }
            if (!fields.query.value.trim()) fields.query.value = result.category;
            var readableCategory = readableResponseCode(result.category);
            var categoryLabel = readableCategory === result.category ? result.category : responseLabel(readableCategory);
            fields.recommendation.textContent = 'Suggested category: ' + categoryLabel
                + (confidence ? ' (' + confidence + ' confidence)' : '');
        } else {
            fields.recommendation.textContent = 'Vertex returned no category recommendation. Enter a category name or code under Vertex Tax Rules to continue.';
        }
    }

    function showConfirmation(confirmation, liveMapping) {
        fields.confirmationCategory.textContent = 'Verified in O Series · ' + (liveMapping?.category || confirmation.category);
        var details = liveMapping ? mappingDetails(liveMapping) : responseFields([
            ['SKU', confirmation.sku],
            ['Product Class', confirmation.productClassCode],
            ['Mapping ID', confirmation.mappingId],
            ['Original SKU-only mapping', confirmation.keptSkuMapping ? 'Kept' : null]
        ]);
        fields.confirmationDetails.replaceChildren(...[details].filter(Boolean));
        fields.confirmation.hidden = false;
    }

    function mappingDetails(mapping) {
        var entries = [
            ['Category', mapping.category], ['Mapping ID', mapping.id], ['Taxpayer ID', mapping.taxpayerId || 'Unscoped'],
            ['Status', mapping.active ? 'Active' : 'Scheduled'],
            ['Start date', mapping.startDate], ['End date', mapping.endDate]
        ];
        mapping.drivers.forEach(function (driver) {
            var type = driver.type === 'PRODUCT' ? 'SKU' : driver.type === 'PRODUCT_CLASS' ? 'Product Class' : driver.type;
            entries.push([type, driver.code], ['Driver name', driver.name]);
        });
        return responseFields(entries);
    }

    function showMappingReview(review, selection) {
        mappingReview = {result: review, selection: selection};
        var existing = review.mappings.length > 0;
        var savedMapping = review.mappings.find(function (mapping) {
            if (!lastConfirmation || !mapping.active || mapping.id !== lastConfirmation.mappingId
                    || mapping.categoryId !== lastConfirmation.categoryId
                    || (mapping.taxpayerId && mapping.taxpayerId !== review.taxpayerId)
                    || mapping.drivers.length !== (lastConfirmation.includeProductClass ? 2 : 1)) return false;
            return mapping.drivers.some(function (driver) {
                return driver.type === 'PRODUCT' && driver.code === lastConfirmation.sku;
            }) && (!lastConfirmation.includeProductClass || mapping.drivers.some(function (driver) {
                return driver.type === 'PRODUCT_CLASS' && driver.code === lastConfirmation.productClassCode;
            }));
        });
        if (savedMapping) showConfirmation(lastConfirmation, savedMapping);
        fields.mappingReview.className = existing ? 'alert alert-warning' : 'alert alert-info';
        fields.mappingReviewTitle.textContent = existing ? 'Potential duplicate or overlapping mapping' : 'No current or scheduled mapping found';
        fields.mappingReviewMessage.textContent = existing
            ? 'Review the O Series mappings below. Do you want to continue with this assignment? An exact match will be reused.'
            : 'Use these details under Tax Mapping in O Series to add a mapping manually, or confirm to publish it from here.';
        var details = responseFields([
            ['Proposed category', review.category], ['Taxpayer', review.taxpayerName || review.taxpayerCode],
            ['Taxpayer ID', review.taxpayerId], ['Start date', review.startDate],
            ['Product driver name', review.driverName], ['SKU', review.sku], ['Product Class', review.productClassCode]
        ]);
        fields.mappingReviewDetails.replaceChildren(...[details, ...review.mappings.map(mappingDetails)].filter(Boolean));
        fields.mappingReview.hidden = false;
    }

    function mappingInput() {
        return {
            productId: productId, sku: skuInput.value.trim(), title: titleInput.value.trim(),
            categoryId: fields.category.value, includeProductClass: fields.driverMode.value === 'sku-and-name'
        };
    }

    async function loadSavedCategorization() {
        if (!Number(productId)) return;
        try {
            var saved = await send('saved', undefined, '?productId=' + encodeURIComponent(productId));
            missingSavedAttributes = saved.hasSavedAttributes === false;
            refreshProductDetailsWarning();
            if (!saved.recommendation && !saved.confirmation && !saved.pendingJob) {
                return;
            }
            fields.enabled.checked = true;
            await toggleWorkflow();
            if (saved.confirmation && fields.confirmation.hidden) {
                var confirmation = saved.confirmation;
                if (confirmation.sku === savedSku && !fields.category.options.length) {
                    lastConfirmation = confirmation;
                    addCategoryOption({id: confirmation.categoryId, name: confirmation.category});
                    fields.driverMode.value = confirmation.includeProductClass ? 'sku-and-name' : 'sku';
                    fields.results.hidden = false;
                    reviewCategory();
                    if (!fields.publish.disabled) checkMapping(false);
                }
            }
            if (saved.recommendation && !recommendation && !pendingJob) {
                var restored = saved.recommendation;
                if (identifierType === restored.identifierType && identifierType !== 'SKU' && !fields.identifier.value) {
                    fields.identifier.value = restored.identifier;
                }
                showRecommendation(restored);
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
        refreshProductDetailsWarning();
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
        request('categories', {query: query}, 'Looking up O Series categories…', function (results) {
            fields.category.add(new Option('Select a category', ''));
            results.forEach(addCategoryOption);
            fields.results.hidden = results.length === 0;
            searchCategories = results;
            if (results.length) mapSearchHierarchies(false);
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
    fields.refreshHierarchy.addEventListener('click', function () { mapSearchHierarchies(true); });
    fields.categoryHierarchy.addEventListener('toggle', function () {
        if (fields.categoryHierarchy.open && !fields.hierarchyTree.childElementCount) {
            loadHierarchy(hierarchyView || {id: fields.category.value, includeParent: false});
        }
    });
    fields.hierarchyParent.addEventListener('click', function () {
        if (hierarchyRequest || !hierarchyView) return;
        loadHierarchy({id: fields.category.value, includeParent: !hierarchyView.includeParent});
    });
    fields.driverMode.addEventListener('change', refreshControls);
    function checkMapping(confirm) {
        if (fields.publish.disabled) return;
        var input = mappingInput();
        var selection = JSON.stringify(input);
        var reviewed = confirm && mappingReview?.selection === selection ? mappingReview.result.revision : '';
        mappingReview = null;
        fields.mappingReview.hidden = true;
        fields.confirmation.hidden = true;
        request(reviewed ? 'publish' : 'mapping-review', Object.assign(input, {reviewed: reviewed}), reviewed
            ? 'Checking again and publishing the mapping…' : 'Checking live O Series mappings…', function (result) {
            if (selection !== JSON.stringify(mappingInput())) {
                status('The selection changed. Check the mappings for the current selection.');
                return;
            }
            if (result.review) {
                showMappingReview(result.review, selection);
                status(reviewed ? 'O Series mappings changed. Review the current details before confirming again.' : '');
                return;
            }
            if (result.confirmation) {
                lastConfirmation = result.confirmation;
                showConfirmation(lastConfirmation);
                form.querySelectorAll('[data-vertex-tax-category]').forEach(function (input) {
                    input.value = result.confirmation.category;
                });
                status('');
                return;
            }
            status('O Series mapping ID ' + result.mappingId, 'success');
        });
    }
    fields.publish.addEventListener('click', function () { checkMapping(true); });
    fields.refreshMappings.addEventListener('click', function () { checkMapping(false); });
    skuInput.addEventListener('input', refreshControls);
    titleInput.addEventListener('input', refreshControls);
    descriptionInput?.addEventListener('input', refreshProductDetailsWarning);
    descriptionEditor()?.events.on('change', refreshProductDetailsWarning);
    refreshControls();
    loadSavedCategorization();
}());
