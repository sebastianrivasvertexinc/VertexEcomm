/**
* Javascripts for the checkout
*
**/

//apply form masks
function setCountrySettings(prefix, countryCode) {

	
}

function populateZoneSelect(list, zones, defaultValue, lang) {
	var locale = lang ? lang.replace(/_/g, '-') : undefined;
	var collator = new Intl.Collator(locale, {sensitivity: 'base'});
	var orderedZones = zones.slice().sort(function(first, second) {
		return collator.compare(first.name, second.name);
	});
	var search = list.prev('.checkout-zone-search');
	if (!search.length) {
		var searchLabel = 'Search states or provinces';
		search = $('<input>', {
			type: 'search',
			class: 'checkout-zone-search',
			autocomplete: 'off',
			placeholder: searchLabel,
			'aria-label': searchLabel,
			'aria-controls': list.attr('id')
		}).insertBefore(list);
	}

	function searchKey(value) {
		return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase();
	}

	function showOptions(query, selection) {
		var matches = orderedZones.filter(function(zone) {
			return searchKey(zone.name).indexOf(query) !== -1 || searchKey(zone.code) === query;
		});
		list.empty().append(new Option(
			matches.length ? 'Select a state or province' : 'No matching states or provinces',
			''
		));
		orderedZones.forEach(function(zone) {
			if (zone.code === selection || matches.indexOf(zone) !== -1) {
				list.append(new Option(zone.name, zone.code));
			}
		});
		list.val(selection || '');
		return matches;
	}

	search.prop('hidden', false).val('').off('.zoneSearch');
	search.on('input.zoneSearch', function() {
		showOptions(searchKey(this.value.trim()), list.val());
	});
	search.on('keydown.zoneSearch', function(event) {
		if (event.key === 'Enter') {
			event.preventDefault();
			var matches = showOptions(searchKey(this.value.trim()), list.val());
			if (matches.length === 1) {
				list.val(matches[0].code).trigger('change');
			} else {
				list.trigger('focus');
			}
		}
	});
	list.off('change.zoneSearch').on('change.zoneSearch', function() {
		search.val('');
		showOptions('', this.value);
	});

	var selected = orderedZones.some(function(zone) { return zone.code === defaultValue; }) ? defaultValue : '';
	showOptions('', selected);
}


<!-- creates a json representation of the form -->
$.fn.serializeObject = function()
{
   var o = {};
   var a = this.serializeArray();
   $.each(a, function() {
       if (o[this.name]) {
           if (!o[this.name].push) {
               o[this.name] = [o[this.name]];
           }
           o[this.name].push(this.value || '');
       } else {
           o[this.name] = this.value || '';
       }
   });
   return o;
};

//get zones

/** 
 * Specify 
 * div list container
 * text div (shown or not)
 * selected countryCode
 * preselected short zone value
 * preselected long zone value
 * language (en|fr...)
 * callback to invoke
 */
function getZones(listDiv, textDiv, countryCode, defaultValue, defaultLongValue, lang, callBackFunction){
	var list = $(listDiv);
	if (!list.length) {
		return;
	}
	var zoneRequest = (list.data('zoneRequest') || 0) + 1;
	list.data('zoneRequest', zoneRequest);
	$.ajax({
	  type: 'POST',
	  url: getContextPath() + '/shop/reference/provinces.html',
	  data: 'countryCode=' + countryCode + '&lang=' + lang,
	  dataType: 'json',
	  success: function(response){
			if (zoneRequest !== list.data('zoneRequest')) {
				return;
			}
			var status = response.response.status;
			var data = response.response.data;
			//console.log(status);
			if((status==0 || status ==9999) && data) {

				//console.log(data);
				if(data && data.length>0) {
					list.addClass('required').show();
					$(textDiv).removeClass('required').hide().val('');
					populateZoneSelect(list, data, defaultValue, lang);
				} else {
					list.empty().removeClass('required').hide();
					list.prev('.checkout-zone-search').prop('hidden', true);
					$(textDiv).addClass('required');
					$(textDiv).show().val(defaultLongValue || '');
				}
			} else {
				list.empty().removeClass('required').hide();
				list.prev('.checkout-zone-search').prop('hidden', true);
				$(textDiv).show();
				$(textDiv).val(defaultLongValue);
			}


			if(callBackFunction!=null) {
				if (typeof callBackFunction === "function") { 
					callBackFunction();
				}
			}
	  },
	    error: function(xhr, textStatus, errorThrown) {
			if (zoneRequest === list.data('zoneRequest')) {
				alert('error ' + errorThrown);
			}
	  }

	});
}



function shippingQuotes(url, useDistanceWindow, background) {

	clearTimeout(addressQuoteTimer);
	resetErrorMessage();
	var showPageLoading = !background && !getVatNumber();
	if (showPageLoading) {
		showSMLoading('#pageContainer');
	}
	var data = $(checkoutFormId).serialize();
	var quote = beginCheckoutQuote();
	
	formValid = false;

	
	$.ajax({
	  type: 'POST',
	  url: url,
	  data: data,
	  cache: false,
	  dataType: 'json',
	  success: function(response){
		  
		    if (showPageLoading) {
				hideSMLoading('#pageContainer');
			}
			if (!finishCheckoutQuote(quote, response)) {
				return;
			}
		  	if(response.errorMessage!=null && response.errorMessage!='') {

		  		showErrorMessage(response.errorMessage);
		  		//reset shipping options
				$('#shippingSection').text(response.errorMessage);
		  		
		  		$('#confirm_address').remove();
		  		$("#confirmShippingAddress").hide();
		  		
		  		return;
		  	}

			renderCheckoutShipping(response.shippingSummary);
			updateCheckoutTotals(response);
			formValid = isFormValid();
			
			//if(formValid && response.shippingSummary!=null) {
			validateConfirmShipping(response,useDistanceWindow);
			//}


			
	  },
	    error: function(xhr, textStatus, errorThrown) {
			if (showPageLoading) {
				hideSMLoading('#pageContainer');
			}
			if (finishCheckoutQuote(quote)) {
				showCheckoutQuoteFailure(xhr, function() { shippingQuotes(url, useDistanceWindow, background); });
			}
	  }

	});
	
}

function renderCheckoutShipping(summary) {
	if (!summary) {
		return;
	}
	(summary.shippingOptions || []).forEach(function(option) {
		option.checked = Boolean(summary.selectedShippingOption && option.optionId === summary.selectedShippingOption.optionId);
	});
	var template = Hogan.compile(document.getElementById('shippingTemplate').innerHTML);
	$('#shippingSection').html(template.render(summary));
	bindCalculateShipping();
}

function showCheckoutQuoteFailure(xhr, retry) {
	var notice = $('#checkoutError');
	if (xhr.status === 410) {
		showErrorMessage(xhr.responseJSON?.errorMessage || 'This checkout is no longer active. Return to your cart to continue.');
		$('<a>', {href: notice.attr('data-cart-url') || getContextPath() + '/shop/cart/shoppingCart.html',
			class: 'btn btn-outline-secondary btn-sm ms-2', text: 'View cart'}).appendTo(notice);
		return;
	}
	showErrorMessage('Checkout totals could not be refreshed. Your entries are still here.');
	$('<button>', {type: 'button', class: 'btn btn-outline-secondary btn-sm ms-2', text: 'Retry totals'})
		.one('click', retry).appendTo(notice);
}

function validateConfirmShipping(shopOrder,useDistanceWindow) {

	postalCode = null;
	shippingDistance = null;
	shippingMethod = null;
	
	//console.log('vaidateConfirmShipping');

	if(shopOrder!=null) {
	
		if(shopOrder.shippingSummary != null && shopOrder.shippingSummary.selectedShippingOption!=null) {
			shippingMethod = shopOrder.shippingSummary.selectedShippingOption.shippingModuleCode;
		}

		//build address object

		//displayConfirmShipping(shippingDistance,postalCode,shippingMethod);
		if(shopOrder.shippingSummary != null) {
			var delivery = shopOrder.shippingSummary.delivery;
			displayConfirmShipping(delivery,shippingMethod,useDistanceWindow);
		}
	
	}
	
}

function displayConfirmShipping(delivery,shippingMethod,useDistanceWindow) {
	
	/**
	* Requires this div in the form
	* <div id="confirmShippingAddress" style="height:250px;"></div>
	*
	**/

	var $form = $('#checkoutForm');
	$('#confirm_address').remove();
	$("#confirmShippingAddress").hide();
	var deliveryAddress = buildMailAddress(delivery);
	//console.log('Use distance: ' + useDistanceWindow + ' lat: ' + delivery.latitude + ' lon: ' + delivery.longitude + ' postal code: ' + delivery.postalCode + ' shipping method: ' + shippingMethod);
	
	/**
	* quote =! storePickup
	* postal code
	* latitude
	**/
	
	/**
	* If distance is configured and has been set in the quote
	* confirm the shipping address on a Map
	**/
	if(useDistanceWindow) {
		/**
		* Requires a shipping quote (response.shippingSummary)
		* and no order form validation error
		* then display the shipping confirmation window
		**/
		if(delivery!=null && delivery.latitude!=null && delivery.longitude && delivery.postalCode!=null && shippingMethod!=null) {
			if(shippingMethod!='storePickUp') {

				$("#confirmShippingAddress").show();
				
				var distanceField = '<input type="hidden" id="confirm_address" name="confirm_address" value="true" />';
				$form.append(distanceField);
				//longitude
				//latitude
				//google maps
				var lat = Number(delivery.latitude);
				var lon = Number(delivery.longitude);
					
				var myLatlng = new google.maps.LatLng(lat,lon);
				var mapOptions = {
				  zoom: 18,
				  center: myLatlng
				}
				var map = new google.maps.Map(document.getElementById("confirmShippingAddress"), mapOptions);

				var marker = new google.maps.Marker({
				    position: myLatlng,
				    title:deliveryAddress
				});

				// To add the marker to the map, call setMap();
				marker.setMap(map);

				$("#confirmShippingAddress").show();
			}
		}
	}	
}

function bindCalculateShipping() {
	
    $(".shippingOption").click(function() {
    	console.log('shipping module code ' + $(this).attr('code'));
    	$('#shippingModule').val($(this).attr('code'));
    	var useDistance = $('#useDistanceWindow').val();
        console.log('Use distance ' + useDistance);
    	calculateTotal(calculateTotalUrl,useDistance);
    });
	
}

function calculateTotal(url,useDistanceWindow){
	console.log('URL' + url);
	console.log('Distance window ' + useDistanceWindow);
	resetErrorMessage();
	var showPageLoading = !getVatNumber();
	if (showPageLoading) {
		showSMLoading('#pageContainer');
	}
	var data = $(checkoutFormId).serialize();
	var quote = beginCheckoutQuote();
	//console.log(data);
	formValid = false;
	
	$.ajax({
	  type: 'POST',
	  url: url,
	  data: data,
	  cache: false,
	  dataType: 'json',
	  success: function(response){

		    if (showPageLoading) {
				hideSMLoading('#pageContainer');
			}
			if (!finishCheckoutQuote(quote, response)) {
				return;
			}
			if (response.errorMessage) {
		  		showErrorMessage(response.errorMessage);
		  		return;
		  	}

			renderCheckoutShipping(response.shippingSummary);
			updateCheckoutTotals(response);
			formValid = isFormValid();
			validateConfirmShipping(response,useDistanceWindow);
	  },
	    error: function(xhr, textStatus, errorThrown) {
			if (showPageLoading) {
				hideSMLoading('#pageContainer');
			}
			if (finishCheckoutQuote(quote)) {
				showCheckoutQuoteFailure(xhr, function() { calculateTotal(url, useDistanceWindow); });
			}
	  }

	});
}

function updateCheckoutTotals(order) {
	var subtotals = Hogan.compile(document.getElementById("subTotalsTemplate").innerHTML);
	var total = Hogan.compile(document.getElementById("totalTemplate").innerHTML);
	var localTotal = Hogan.compile(document.getElementById("totalLocalTemplate").innerHTML);
	$("#checkoutSubtotals").html(subtotals.render(order));
	$("#orderGrandTotal").html(total.render(order));
	$("#orderLocalAmount").html(order.grandTotalLocal && order.currency ? localTotal.render(order) : "");
	updateIndicativeTotalVisibility($(".billing-country-list").val());
}

function updateIndicativeTotalVisibility(countryCode) {
	$("#totalLocalRow").prop("hidden", countryCode === "US" || !$("#orderLocalAmount").text().trim());
}

$(function() {
	$(".summary-thumbnail img").each(function() {
		$(this).on("error", function() { this.hidden = true; });
		if (this.complete && !this.naturalWidth) {
			this.hidden = true;
		}
	});
});

function updateRestCalls(calls) {
	window.checkoutResponseDetails?.updateCalls(calls);
}


function buildMailAddress(address) {
	
	if(address==null) {
		return null;
	}
	
	var addr = '';
	
	//civic address
	addr = address.address + '\r\n';
	
	
	//municipality/town state/province postal code
	addr = addr + address.zone + ' ' + address.postalCode + '\r\n';
	
	//country
	addr = addr + address.country;
	
	return addr;
}

function setPaymentModule(module) {
	console.log('Module - ' + module);
	$('#paymentModule').val(module);
	var pType = module;
	
	if(module.indexOf('paypal') >= 0) {
		//$('#paymentMethodType').val('PAYPAL');
		$('#paymentMethodType').attr("value", 'PAYPAL');
	}
	else if(module.indexOf('stripe') >= 0) {
		$('#paymentMethodType').val('CREDITCARD');
		$('#paymentMethodType').attr("value", 'CREDITCARD');
	}		
	else if(module.indexOf('beanstream') >= 0) {
		$('#paymentMethodType').val('CREDITCARD');
		$('#paymentMethodType').attr("value", 'CREDITCARD');
		
	}
	else if(module.indexOf('braintree') >= 0) {
		$('#paymentMethodType').val('CREDITCARD');
		$('#paymentMethodType').attr("value", 'CREDITCARD');
		
	}
	else {
		pType = pType.toUpperCase();
		console.log('Other type - ' + pType);
		$('#paymentMethodType').val(pType);
	}
	
	//TODO set the TAB to the payment type
	
}

var checkoutQuoteVersion = 0;
var addressQuoteTimer;
var checkoutQuoteFailed = false;
var pendingQuoteVersion;

function markCheckoutQuotePending() {
	updateCheckoutTaxRouting(null, true);
	pendingQuoteVersion = ++checkoutQuoteVersion;
	$('#submitOrder').prop('disabled', true);
	return pendingQuoteVersion;
}

function isCheckoutQuotePending() {
	return pendingQuoteVersion === checkoutQuoteVersion;
}

function hasCheckoutQuoteFailed() {
	return checkoutQuoteFailed;
}

function scheduleAddressQuote() {
	markCheckoutQuotePending();
	clearTimeout(addressQuoteTimer);
	addressQuoteTimer = setTimeout(function() {
		shippingQuotes(shippingQuotesUrl, useDistanceWindow, true);
	}, 350);
}

function setupPeppolPurchaseType() {
	const buyer = document.getElementById('peppol-invoice-buyer');
	if (!buyer) return;

	const country = document.querySelector('.billing-country-list');
	const government = buyer.querySelector('#invoice-buyer-authority');
	const status = buyer.querySelector('#peppol-purchase-status');
	const billingFields = buyer.querySelector('#peppol-billing-fields');
	const peppol = buyer.querySelector('#peppol-endpoint-fields');
	const peppolInputs = peppol.querySelectorAll('input');
	const leitweg = buyer.querySelector('#germany-leitweg-field');
	const leitwegInput = leitweg.querySelector('input');
	const buyerReference = buyer.querySelector('#peppol-buyer-reference-field');
	const buyerReferenceInput = buyerReference.querySelector('input');
	const company = document.getElementById('customer.billing.company');
	const companyLabel = company.labels[0];
	const originalCompanyLabel = companyLabel.textContent;
	const vat = document.getElementById('customerBillingVatNumber');
	const slovakia = buyer.dataset.country === 'SK';
	const spain = buyer.dataset.country === 'ES';
	const authorityOnly = ['AU', 'DK', 'EE', 'FI', 'GB', 'IE', 'LT', 'NO', 'SI'].includes(buyer.dataset.country);
	const australia = buyer.dataset.country === 'AU';
	const uae = buyer.dataset.country === 'AE';
	const endpoint = peppol.querySelector('#invoice-peppol-endpoint');
	const fillTestBuyer = buyer.querySelector('#fill-peppol-test-buyer');
	const scheme = peppol.querySelector('#invoice-peppol-scheme');
	const vatLabel = vat.labels?.[0];
	const originalVatLabel = vatLabel?.textContent;
	const billing = ['checkout-billing-company-field', 'checkout-billing-vat-field'].map(id => {
		const field = document.getElementById(id);
		const position = document.createComment('Billing field position');
		field.before(position);
		return { field, position };
	});
	function update() {
		const applies = country.value === buyer.dataset.country;
		const publicAuthority = applies && !slovakia && !spain && government.checked;
		const germanAuthority = publicAuthority && country.value === 'DE';
		const needsBuyerReference = publicAuthority && !germanAuthority;
		const hasCompany = Boolean(company.value.trim());
		const hasVat = Boolean(vat.value.trim()) && vat.value.trim().toLowerCase() !== 'n/a';
		const showEndpoint = applies && (slovakia ? hasCompany || hasVat || Boolean(endpoint.value.trim())
			: publicAuthority || (!authorityOnly && hasCompany && hasVat));

		buyer.hidden = !applies;
		if (fillTestBuyer) fillTestBuyer.hidden = !applies || (!publicAuthority && !spain && !uae);
		government.disabled = !applies || slovakia || spain;
		peppol.hidden = !showEndpoint;
		peppolInputs.forEach(input => { input.disabled = !showEndpoint || (slovakia && input !== endpoint); });
		endpoint.required = showEndpoint && slovakia;
		if (slovakia && vatLabel) vatLabel.textContent = applies ? 'VAT number (IČ DPH, if registered)' : originalVatLabel;
		if (australia && vatLabel) vatLabel.textContent = applies ? 'Australian Business Number (ABN, optional)' : originalVatLabel;
		if (uae && vatLabel) vatLabel.textContent = applies ? 'Tax Registration Number (TRN)' : originalVatLabel;
		leitweg.hidden = !germanAuthority;
		leitwegInput.disabled = !germanAuthority;
		leitwegInput.required = germanAuthority;
		buyerReference.hidden = !needsBuyerReference;
		buyerReferenceInput.disabled = !needsBuyerReference;
		buyerReferenceInput.required = needsBuyerReference;
		companyLabel.textContent = applies ? (publicAuthority ? 'Public authority name' : 'Business name') : originalCompanyLabel;
		billing.forEach(({ field, position }) => {
			if (applies && field.parentNode !== billingFields) billingFields.append(field);
			if (!applies && field.parentNode === billingFields) position.after(field);
		});

		let message = 'Personal purchase';
		if (publicAuthority) {
			message = germanAuthority ? 'B2G: XRechnung requires a Leitweg-ID. VAT number is optional.'
				: australia ? 'B2G: enter the public authority?s Peppol endpoint and buyer reference.'
					: 'B2G: Peppol requires the public authority?s buyer reference. VAT number is optional.';
		} else if (slovakia && showEndpoint) {
			message = hasVat && vat.closest('.vat-check').dataset.state !== 'valid'
				? 'Business purchase: verify the VAT number you entered.'
				: 'B2B: enter the business name and DIČ for Peppol invoicing.';
		} else if (authorityOnly && (hasCompany || hasVat)) {
			message = 'Business purchase';
		} else if (uae && showEndpoint) {
			message = 'B2B: enter the buyer’s Peppol endpoint for a local invoice draft.';
		} else if (hasCompany && hasVat) {
			message = vat.closest('.vat-check').dataset.state === 'valid'
				? 'B2B: Peppol invoice'
				: 'Business purchase: verify the VAT number to use B2B invoicing.';
		} else if (hasCompany || hasVat) {
			message = 'Enter both the business name and VAT number for B2B, or leave both blank for personal.';
		}
		if (status.textContent !== message) status.textContent = message;
	}

	fillTestBuyer?.addEventListener('click', () => {
		if (fillTestBuyer.hidden) return;
		const defaults = fillTestBuyer.dataset;
		for (const [field, value] of [[scheme, defaults.scheme], [endpoint, defaults.endpoint],
			[buyerReferenceInput, defaults.reference], [vat, defaults.vat]]) {
			if (field.readOnly || field.value.trim() || !value) continue;
			field.value = value;
			field.dispatchEvent(new Event('input', {bubbles: true}));
		}
		update();
	});
	$(government).add(country).on('change', update);
	$(company).add(vat).on('input change', update);
	$(endpoint).on('input change', update);
	$(vat).on('checkout:vat-status', update);
	$(window).on('pageshow', update);
	update();
}

$(function() {
	$('.billing-country-list, .shipping-country-list').on('change', function() {
		checkoutQuoteVersion++;
		clearTimeout(addressQuoteTimer);
		var address = $(this).hasClass('billing-country-list') ? 'billing' : 'delivery';
		$('#' + address + 'StateList').empty().prev('.checkout-zone-search').prop('hidden', true);
		$('#' + address + 'StateProvince').val('');
	});
	setupPeppolPurchaseType();
	var input = $('#customerBillingVatNumber');
	if (!input.length) {
		return;
	}
	var company = $('#customer\\.billing\\.company');
	var country = $('.billing-country-list');
	var timer;

	function updateVatField() {
		var countryCode = country.val();
		var peppolInvoice = countryCode === document.getElementById('peppol-invoice-buyer')?.dataset.country;
		var eligible = Boolean(peppolInvoice || (countryCode && countryCode !== 'US' && (company.val() || '').trim()));
		var changed = input.prop('disabled') === eligible;
		input.prop('disabled', !eligible);
		var insideInvoiceDetails = input.closest('#peppol-billing-fields').length > 0;
		input.closest('.vat-field').prop('hidden', !eligible && !insideInvoiceDetails);
		if (changed) {
			clearTimeout(timer);
			checkoutQuoteVersion++;
			setVatCheckState('');
		}
		return changed;
	}

	function queueVatQuote() {
		markCheckoutQuotePending();
		setVatCheckState(getVatNumber() ? 'checking' : '');
		clearTimeout(timer);
		timer = setTimeout(function() {
			shippingQuotes(shippingQuotesUrl, useDistanceWindow, true);
		}, 450);
	}

	updateVatField();
	var initial = input.closest('.vat-check').attr('data-vat-valid');
	if (getVatNumber() && (initial === 'true' || initial === 'false')) {
		setVatCheckState(initial === 'true' ? 'valid' : 'invalid');
	}
	input.on('input', queueVatQuote);
	company.on('input change', function() {
		var enabledChanged = updateVatField();
		var peppolInvoice = country.val() === document.getElementById('peppol-invoice-buyer')?.dataset.country;
		if ((enabledChanged || peppolInvoice) && (input.val() || '').trim()) {
			queueVatQuote();
		}
	});
	country.on('change', function() {
		clearTimeout(timer);
		updateVatField();
	});
	$(window).on('pageshow', updateVatField);
});

function getVatNumber() {
	return ($('#customerBillingVatNumber:enabled').val() || '').trim();
}

function beginCheckoutQuote() {
	if (getVatNumber()) {
		setVatCheckState('checking');
	}
	return markCheckoutQuotePending();
}

function finishCheckoutQuote(request, order) {
	if (request !== checkoutQuoteVersion) {
		return false;
	}
	pendingQuoteVersion = undefined;
	checkoutQuoteFailed = !order || Boolean(order.errorMessage);
	updateCheckoutTaxRouting(checkoutQuoteFailed ? null : order.taxRouting, false);
	updateCheckoutTaxNotes(order && order.taxNotes, Boolean(order && !order.errorMessage));
	if (order && (order.restCalls || !order.errorMessage)) {
		updateRestCalls(order.restCalls);
	}
	if (!getVatNumber()) {
		return true;
	}
	var valid = order && order.vatNumberValid;
	if (valid === true) {
		setVatCheckState('valid');
	} else if (valid === false) {
		setVatCheckState('invalid');
	} else {
		setVatCheckState('unavailable');
	}
	return true;
}

$(function() {
	const initial = document.getElementById('checkout-tax-routing-initial')?.content.firstElementChild;
	if (!initial) return;

	const routing = {
		alternativeAddresses: initial.dataset.alternative === 'true',
		situs: Array.from(initial.querySelectorAll('[data-situs]'), item => item.textContent)
	};
	initial.querySelectorAll('[data-location]').forEach(item => {
		routing[item.dataset.location] = item.dataset;
	});
	updateCheckoutTaxRouting(routing, false);
});

function updateCheckoutTaxRouting(routing, pending) {
	const panel = document.getElementById('checkout-tax-routing');
	if (!panel) return;

	const treatment = panel.querySelector('#checkout-tax-treatment');
	const origin = panel.querySelector('#checkout-tax-ship-from');
	const alternate = panel.querySelector('#checkout-tax-alternate');
	const result = panel.querySelector('#checkout-tax-routing-result');
	const help = panel.querySelector('#checkout-tax-routing-help');
	const situsValues = panel.querySelector('#checkout-tax-situs-values');
	const destinationLabel = panel.querySelector('[data-tax-role="destination"]')?.previousElementSibling;

	origin.hidden = !routing;
	alternate.hidden = !routing?.alternativeAddresses;
	result.hidden = !routing;
	help.hidden = Boolean(routing);
	if (!routing) {
		treatment.textContent = pending ? 'Calculating tax\u2026' : 'Tax routing unavailable';
		help.textContent = pending ? 'Waiting for the latest O Series quote.' : 'Address details appear when O Series returns a quote.';
		return;
	}

	const labels = (routing.situs || []).map(value => {
		const words = value.toLowerCase().replaceAll('_', ' ');
		return words.charAt(0).toUpperCase() + words.slice(1);
	});
	treatment.textContent = labels.length > 1 ? 'Multiple sourcing locations' : (labels[0] || 'No sourcing location reported');
	situsValues.hidden = labels.length === 0;
	situsValues.textContent = 'Sourcing from quote \u00b7 ' + labels.join(' \u00b7 ');

	const countryNames = typeof Intl.DisplayNames === 'function'
		? new Intl.DisplayNames(undefined, { type: 'region' }) : null;
	function locationText(location, showSource = false) {
		if (!location) return 'No address sent';
		const code = location.country || '';
		const country = countryNames && /^[a-z]{2}$/i.test(code) ? countryNames.of(code.toUpperCase()) : code;
		const store = location.storeName || location.source;
		const identity = location.storeCode ? store + ' (' + location.storeCode + ')' : store;
		const source = showSource && location.storeName && location.source !== 'Merchant store' ? location.source : '';
		const address = showSource ? [location.street, location.city, location.region, location.postalCode, country]
			: [location.region, country];
		return [source, identity, address.filter(Boolean).join(', ')].filter(Boolean).join(' \u00b7 ');
	}

	origin.textContent = 'Ship from \u00b7 ' + locationText(routing.physicalOrigin);
	if (destinationLabel) {
		destinationLabel.textContent = routing.destination?.source === 'Store pickup'
			? 'Store pickup \u00b7 Destination' : 'Ship to \u00b7 Destination';
	}
	panel.querySelectorAll('[data-tax-role]').forEach(row => {
		row.textContent = locationText(routing[row.dataset.taxRole], true);
	});
}

function updateCheckoutTaxNotes(taxNotes, complete) {
	if (window.checkoutResponseDetails) {
		window.checkoutResponseDetails.updateTaxes(taxNotes, complete);
	} else {
		$('#checkoutTaxNotes').val(taxNotes || '');
	}
}

function setVatCheckState(state) {
	var messages = {
		checking: 'Checking VAT number…',
		valid: 'VAT number verified',
		invalid: 'VAT number could not be verified. Check the number and try again.',
		unavailable: 'VAT verification is unavailable right now.'
	};
	var input = $('#customerBillingVatNumber');
	input.attr('aria-invalid', state === 'invalid' ? 'true' : 'false');
	input.closest('.vat-check').attr('data-state', state);
	var status = $('#vatStatus');
	var message = messages[state] || '';
	if (status.text() !== message) {
		status.text(message);
	}
	input.trigger('checkout:vat-status');
}
