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

$(function() {
	$('.billing-country-list, .shipping-country-list').on('change', function() {
		checkoutQuoteVersion++;
		clearTimeout(addressQuoteTimer);
		var address = $(this).hasClass('billing-country-list') ? 'billing' : 'delivery';
		$('#' + address + 'StateList').empty().prev('.checkout-zone-search').prop('hidden', true);
		$('#' + address + 'StateProvince').val('');
	});
	var input = $('#customerBillingVatNumber');
	if (!input.length) {
		return;
	}
	var company = $('#customer\\.billing\\.company');
	var country = $('.billing-country-list');
	var timer;

	function updateVatField() {
		var countryCode = country.val();
		var eligible = !!countryCode && countryCode !== 'US' && !!(company.val() || '').trim();
		var changed = input.prop('disabled') === eligible;
		input.prop('disabled', !eligible);
		input.closest('.vat-field').prop('hidden', !eligible);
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
		if (updateVatField() && (input.val() || '').trim()) {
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
}
