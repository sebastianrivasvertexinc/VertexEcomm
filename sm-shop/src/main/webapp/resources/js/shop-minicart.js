var storeCartDrawer;

$(function () {
    initBindings();
    storeCartDrawer = createStoreCartDrawer();
});

function initBindings() {
    const selector = '.addToCart[productId]';
    $(document).off('click.shopCartAdd', selector).on('click.shopCartAdd', selector, function (event) {
        event.preventDefault();
        addToCart(this.getAttribute('productId'));
    });
}

function removeCart() {
    $.cookie('cart', null, { path: '/' });
    storeCartDrawer?.render({});
}

function addToCart(productId) {
    if (storeCartDrawer && !storeCartDrawer.beginAdd()) {
        return;
    }
    showSMLoading('#pageContainer');

    var productForm = document.getElementById('input-' + productId);
    var quantityInput = document.getElementById('qty-productId-' + productId);
    var item = { productId: productId, quantity: Number(quantityInput?.value) || 1 };
    var cartCode = getCartCode();
    if (cartCode) {
        item.code = cartCode;
    }

    if (productForm) {
        item.shoppingCartAttributes = $(productForm).find(':input.attribute').filter(function () {
            return (!this.matches('[type="checkbox"], [type="radio"]') || this.checked) && $(this).val();
        }).map(function () {
            return { attributeId: $(this).val() };
        }).get();
    }

    $.ajax({
        type: 'POST',
        url: getContextPath() + '/shop/cart/addShoppingCartItem',
        data: JSON.stringify(item),
        contentType: 'application/json;charset=utf-8',
        dataType: 'json',
        cache: false
    }).done(function (cart) {
        if (cart?.code) {
            saveCart(cart.code);
            storeCartDrawer?.render(cart);
        }
        if (!cart?.code || cart.message) {
            log('Error while adding to cart ' + (cart?.message || ''));
        }
    }).fail(function () {
        log('Error while adding to cart');
    }).always(function () {
        hideSMLoading('#pageContainer');
        storeCartDrawer?.endAdd();
    });
}

function removeLineItem(lineItemId){
	$( "#shoppingCartRemoveLineitem_"+lineItemId).submit();		
}

function updateLineItem(lineItemId,actionURL){
	$("#shoppingCartLineitem_"+lineItemId).attr('action', actionURL);
	$( "#shoppingCartLineitem_"+lineItemId).submit();	
}

function updateUnavailableLineItem(lineItemId, actionURL) {
    $("#unavailableCartLineitem_" + lineItemId).attr('action', actionURL).submit();
}

function createStoreCartDrawer() {
    const dialog = document.getElementById('store-cart');
    if (!dialog || typeof dialog.showModal !== 'function') {
        return;
    }
    document.body.append(dialog);

    const triggers = document.querySelectorAll('[data-store-cart-trigger]');
    const counts = document.querySelectorAll('[data-store-cart-count]');
    const close = dialog.querySelector('[data-cart-close]');
    const retry = dialog.querySelector('[data-cart-retry]');
    const notice = dialog.querySelector('[data-cart-notice]');
    const loading = dialog.querySelector('[data-cart-loading]');
    const empty = dialog.querySelector('[data-cart-empty]');
    const table = dialog.querySelector('[data-cart-table]');
    const rows = dialog.querySelector('[data-cart-items]');
    const rowTemplate = dialog.querySelector('[data-cart-row]');
    const totals = dialog.querySelector('[data-cart-totals]');
    const subtotal = dialog.querySelector('[data-cart-subtotal]');
    const checkout = dialog.querySelector('[data-cart-checkout]');
    const checkoutPage = document.getElementById('checkoutForm');
    const cartPage = document.getElementById('mainCartTable');
    let cart = {};
    let loadRequest;
    let writing = false;
    let writeRequest;
    let changed = false;

    function showNotice(message, canRetry) {
        notice.textContent = message;
        notice.hidden = !message;
        retry.hidden = !canRetry;
    }

    function render(data) {
        cart = data;
        const items = cart.shoppingCartItems || [];
        for (const count of counts) {
            count.textContent = cart.quantity || 0;
        }
        rows.replaceChildren();
        for (const item of items) {
            const row = rowTemplate.content.firstElementChild.cloneNode(true);
            row.dataset.itemId = item.id;
            row.dataset.quantity = item.quantity;
            row.querySelector('[data-cart-name]').textContent = item.name;
            row.querySelector('[data-cart-quantity]').textContent = item.quantity;
            row.querySelector('[data-cart-line-total]').textContent = item.subTotal;
            row.querySelector('.store-cart-quantity').setAttribute('aria-label', item.name);
            row.querySelector('[data-cart-step="-1"]').disabled = item.quantity <= 1;
            const remove = row.querySelector('[data-cart-remove]');
            remove.setAttribute('aria-label', remove.textContent.trim() + ' ' + item.name);
            const options = row.querySelector('[data-cart-options]');
            for (const option of item.shoppingCartAttributes || []) {
                const line = document.createElement('li');
                line.textContent = [option.optionName, option.optionValue].filter(Boolean).join(' · ');
                if (line.textContent) {
                    options.append(line);
                }
            }
            options.hidden = !options.children.length;
            if (item.image) {
                const image = row.querySelector('img');
                image.hidden = false;
                image.addEventListener('error', () => { image.hidden = true; }, { once: true });
                image.src = item.image.startsWith('/') ? getContextPath() + item.image : item.image;
            }
            rows.append(row);
        }
        table.hidden = !items.length;
        empty.hidden = !!items.length;
        totals.hidden = !items.length;
        checkout.hidden = !items.length;
        subtotal.textContent = cart.subTotal || '';
    }

    function setBusy(busy) {
        dialog.setAttribute('aria-busy', String(busy));
        checkout.setAttribute('aria-disabled', String(busy));
    }

    function refresh() {
        if (writing || loadRequest) {
            return;
        }
        showNotice('', false);
        const code = getCartCode();
        loading.hidden = !table.hidden;
        empty.hidden = true;
        setBusy(true);
        loadRequest = $.ajax({
            url: getContextPath() + '/shop/cart/displayMiniCartByCode',
            data: code ? { shoppingCartCode: code } : undefined,
            dataType: 'json',
            cache: false,
            timeout: 15000
        }).done(function (data) {
            if (data.code && data.code !== code) {
                saveCart(data.code);
            } else if (!data.code && code && getCartCode() === code) {
                $.cookie('cart', null, { path: '/' });
            }
            render(data);
        }).fail(function (xhr, status) {
            if (status !== 'abort') {
                showNotice(dialog.dataset.loadError, true);
            }
        }).always(function () {
            loading.hidden = true;
            loadRequest = null;
            setBusy(writing);
        });
    }

    function beginAdd() {
        if (writing) {
            return false;
        }
        writing = true;
        loadRequest?.abort();
        setBusy(true);
        return true;
    }

    function endAdd() {
        writing = false;
        setBusy(false);
    }

    for (const trigger of triggers) {
        trigger.addEventListener('click', function (event) {
            if (event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) {
                return;
            }
            event.preventDefault();
            dialog.showModal();
            document.documentElement.classList.add('store-cart-open');
            refresh();
        });
    }

    function closeDrawer() {
        if (!writeRequest) {
            dialog.close();
        }
    }

    close.addEventListener('click', closeDrawer);
    dialog.addEventListener('cancel', function (event) {
        if (writeRequest) {
            event.preventDefault();
        }
    });
    dialog.addEventListener('click', function (event) {
        if (event.target === dialog) {
            closeDrawer();
        }
    });
    dialog.addEventListener('close', function () {
        document.documentElement.classList.remove('store-cart-open');
        if (changed && (checkoutPage || cartPage)) {
            window.location.assign(checkoutPage && cart.code ? checkout.href : triggers[0].href);
        }
    });
    dialog.querySelector('[data-cart-continue]').addEventListener('click', function () {
        if (!writeRequest && (checkoutPage || cartPage)) {
            window.location.assign(dialog.dataset.shopUrl);
        } else {
            closeDrawer();
        }
    });
    retry.addEventListener('click', refresh);
    checkout.addEventListener('click', function (event) {
        if (writing || loadRequest) {
            event.preventDefault();
        }
    });

    rows.addEventListener('click', function (event) {
        const control = event.target.closest('[data-cart-step], [data-cart-remove]');
        if (!control || writing || loadRequest || !cart.code) {
            return;
        }
        const row = control.closest('tr');
        const removing = control.hasAttribute('data-cart-remove');
        const step = control.dataset.cartStep;
        const quantity = removing ? 0 : Number(row.dataset.quantity) + Number(step);
        if (quantity < 0 || (!removing && quantity < 1)) {
            return;
        }
        beginAdd();
        showNotice('', false);
        writeRequest = $.ajax({
            type: 'POST',
            url: getContextPath() + '/shop/cart/updateMiniCartItem',
            data: { lineItemId: row.dataset.itemId, quantity, shoppingCartCode: cart.code },
            dataType: 'json',
            timeout: 15000
        }).done(function (data) {
            changed = true;
            if (!data.code) {
                $.cookie('cart', null, { path: '/' });
            }
            const hadFocus = rows.contains(document.activeElement);
            render(data);
            if (hadFocus) {
                const replacement = [...rows.children].find(item => item.dataset.itemId === row.dataset.itemId);
                const next = replacement?.querySelector(`[data-cart-step="${step}"]:not(:disabled)`)
                    || replacement?.querySelector('[data-cart-step="1"]')
                    || rows.querySelector('[data-cart-remove]')
                    || close;
                next.focus();
            }
        }).fail(function () {
            showNotice(dialog.dataset.updateError, true);
        }).always(function () {
            writeRequest = null;
            endAdd();
        });
    });

    refresh();
    return { beginAdd, endAdd, render };
}

//update full cart
function updateCart(cartDiv) {
	$('.alert-error').hide();
	$('.quantity').removeClass('required');
	//$('#mainCartTable').showLoading();
	hideSMLoading('#mainCartTable');
	var inputs = $(cartDiv).find('.quantity');
	var cartCode = getCartCode();
	if(inputs !=null && cartCode!=null) {
		var items = new Array();
		for(var i = 0; i< inputs.length; i++) {
			var item = new Object();
			var qty = inputs[i].value;
			if(qty =='' || qty<1) {
				$('#' + inputs[i].id).addClass('required');
				$('#mainCartTable').hideLoading();
				return;
			}
			var id = inputs[i].id;

			item.id = id;
			item.quantity = qty;
			item.code=cartCode;
			items[i] = item;
		}
		//update cart
		json_data = JSON.stringify(items);
		var promoCode = $('#promoCode').val();
		var url = getContextPath() + '/shop/cart/updateShoppingCartItem.html';
		if(promoCode != null) {
			url = url + '?promoCode=' + promoCode;
		}
		$.ajax({  
			 type: 'POST',  
			 url: url,
			 data: json_data,
			 contentType: 'application/json;charset=utf-8',
			 dataType: 'json', 
			 cache:false,
			 error: function(e) { 
				 console.log('error ' + e);
				 //$('#mainCartTable').hideLoading();
				 hideSMLoading('#mainCartTable');
			 },
			 success: function(response) {
				 //$('#mainCartTable').hideLoading();
				 hideSMLoading('#mainCartTable');
				 if(response.response.status==-1) {
					 $('.alert-error').show();
				 } else {
					 location.href= getContextPath() + '/shop/cart/shoppingCart.html';
				 }
			} 
		});
		
	}	
}

/** returns the cart code **/
function getCartCode() {
	
	var cart = $.cookie('cart'); //should be [storecode_cartid]
	var code = new Array();
	
	if(cart!=null) {
		code = cart.split('_');
		if(code[0]==getMerchantStoreCode()) {
			return code[1];
		}
	}
}

function buildCartCode(code) {
	var cartCode = getMerchantStoreCode() + '_' + code;
	return cartCode;
}

function saveCart(code) {
	var cartCode = buildCartCode(code);
	$.cookie('cart',cartCode, { expires: 1024, path:'/' });
}


