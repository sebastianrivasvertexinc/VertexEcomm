    $(function() {
    	    	
    	$("#signinDrop").click(function(e){
    		//log('Signin drop down');
    		$("#loginError").hide();
    		e.preventDefault();
    	});
    	
        $('.dropdown-menu').click(function(e) {
        	//log('Drop down menu clicked');
        	//e.preventDefault();
        	//e.stopPropagation();
        });
        
        $('#registerLink').click(function(e) {
        	e.preventDefault();
        	e.stopPropagation();
        });
        
        $("#login-button").click(function(e) {
        	//log('Calling login');
        	e.preventDefault();
        	e.stopPropagation();
        	login();
        });
        
        $("#customer-signin-form").on("submit", function(event) {
            event.preventDefault();
            genericLogin(this);
        });

    });
    
    function login() {
        	$("#loginError").hide();
        	
        	var userName = $('#signin_userName').val();
        	var password = $('#signin_password').val();
        	var storeCode = $('#signin_storeCode').val();
        	if(userName=='' || password=='') {
        		 $("#loginError").html(getLoginErrorLabel());
        		 $("#loginError").show();
        		 return;
        	}
        	
        	//log('Before showLoading');
        	
        	//Need to have the logon table id signinPane
        	//showSMLoading('#pageContainer');
        	$('#signinPane').showLoading();
        	
        	//log('username ' + userName + ' password ' + password + ' storeCode ' + storeCode);

            $.ajax({
                 type: "POST",
                 //my version
                 url: getContextPath() + "/shop/customer/logon.html",
                 data: "userName=" + userName + "&password=" + password + "&storeCode=" + storeCode,
                 cache:false,
              	 dataType:'json',
                 'success': function(response) {
                     $('#signinPane').hideLoading();
                	 //hideSMLoading('#pageContainer');
					//log(response);
                    if (response.response.status==0) {//success
                	   //SHOPPING_CART
                	   //log(response.response.SHOPPING_CART);
                	   if(response.response.SHOPPING_CART!=null && response.response.SHOPPING_CART != ""){
       					  //log('saving cart ' + response.response.SHOPPING_CART);
                		  /** save cart in cookie **/
       					  var cartCode = buildCartCode(response.response.SHOPPING_CART);
       					  $.cookie('cart',cartCode, { expires: 1024, path:'/' });
          			      
                	   }
                	   //redirect to the same url
                	   log('Before redirection');
                	   location.href=  $(location).attr('href');
                    } else {
                        $("#loginError").html(getLoginErrorLabel());
                        $("#loginError").show();
                    }
                }
            });
            return false;
        //});
        }
    
    function genericLogin(form) {
        var $form = $(form);
        var $button = $form.find('button[type="submit"]');
        var $error = $form.find('#customer-signin-error');
        if ($button.prop('disabled')) {
            return;
        }

        function showError(message) {
            $error.prop('hidden', false).text(message);
        }

        $error.prop('hidden', true).empty();
        $button.prop('disabled', true);
        showSMLoading('#pageContainer');

        $.ajax({
            type: 'POST',
            url: form.action,
            data: $form.serialize(),
            dataType: 'json'
        }).done(function(result) {
            if (result.response.status != 0) {
                showError(getLoginErrorLabel());
                return;
            }

            var cart = result.response.SHOPPING_CART;
            if (cart) {
                $.cookie('cart', buildCartCode(cart), { expires: 1024, path: '/' });
            }
            location.href = getContextPath() + '/shop/customer/dashboard.html';
        }).fail(function() {
            showError($form.attr('data-request-error'));
        }).always(function() {
            hideSMLoading('#pageContainer');
            $button.prop('disabled', false);
        });
    }
