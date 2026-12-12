/**
 * 
 */
package com.salesmanager.shop.store.controller.shoppingCart;

import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shoppingcart.ShoppingCart;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.model.shoppingcart.ShoppingCartData;
import com.salesmanager.shop.store.controller.AbstractController;
import com.salesmanager.shop.store.controller.shoppingCart.facade.ShoppingCartFacade;
import org.apache.commons.collections4.CollectionUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;

import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * @author Umesh A
 *
 */
@Controller
@RequestMapping("/shop/cart")
public class MiniCartController extends AbstractController{

	private static final Logger LOG = LoggerFactory.getLogger(MiniCartController.class);
	
	@Inject
	private ShoppingCartFacade shoppingCartFacade;
	
	

	
	@RequestMapping(value={"/displayMiniCartByCode"},  method = { RequestMethod.GET, RequestMethod.POST })
	public @ResponseBody ShoppingCartData displayMiniCart(final String shoppingCartCode, HttpServletRequest request, Model model){
		
		Language language = (Language)request.getAttribute(Constants.LANGUAGE);
		
		try {
			MerchantStore merchantStore = (MerchantStore)request.getAttribute(Constants.MERCHANT_STORE);
		    Customer customer = getSessionAttribute(  Constants.CUSTOMER, request );
			ShoppingCartData cart =  shoppingCartFacade.getShoppingCartData(customer,merchantStore,shoppingCartCode, language);
			if(cart!=null) {
				request.getSession().setAttribute(Constants.SHOPPING_CART, cart.getCode());
			}
			else {
				request.getSession().removeAttribute(Constants.SHOPPING_CART);//make sure there is no cart here
				cart = new ShoppingCartData();//create an empty cart
			}
			return cart;
			
			
		} catch(Exception e) {
			LOG.error("Error while getting the shopping cart",e);
		}
		
		return null;

	}

	@PostMapping("/updateMiniCartItem")
	@ResponseBody
	public ResponseEntity<ShoppingCartData> updateMiniCartItem(@RequestParam long lineItemId, @RequestParam int quantity,
			@RequestParam String shoppingCartCode, HttpServletRequest request) throws Exception {
		if (quantity < 0) {
			return ResponseEntity.badRequest().build();
		}
		HttpSession session = request.getSession(false);
		if (session == null || !shoppingCartCode.equals(session.getAttribute(Constants.SHOPPING_CART))) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		MerchantStore store = (MerchantStore) request.getAttribute(Constants.MERCHANT_STORE);
		Language language = (Language) request.getAttribute(Constants.LANGUAGE);
		ShoppingCart cart = shoppingCartFacade.getShoppingCartModel(shoppingCartCode, store);
		if (cart == null || (cart.getOrderId() != null && cart.getOrderId() > 0)
				|| cart.getLineItems().stream().noneMatch(item -> item.getId().equals(lineItemId))) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		ShoppingCartData updated = quantity == 0
				? shoppingCartFacade.removeCartItem(lineItemId, shoppingCartCode, store, language)
				: shoppingCartFacade.updateCartItem(lineItemId, shoppingCartCode, quantity, store, language);
		if (updated == null) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		session.removeAttribute(Constants.ORDER);
		session.removeAttribute(Constants.ORDER_SUMMARY);
		session.removeAttribute(Constants.SHIPPING_OPTIONS);
		session.removeAttribute(Constants.SHIPPING_SUMMARY);
		if (CollectionUtils.isEmpty(updated.getShoppingCartItems())) {
			session.removeAttribute(Constants.SHOPPING_CART);
			return ResponseEntity.ok(new ShoppingCartData());
		}
		return ResponseEntity.ok(updated);
	}

	
	@RequestMapping(value={"/removeMiniShoppingCartItem"},   method = { RequestMethod.GET, RequestMethod.POST })
	public @ResponseBody ShoppingCartData removeShoppingCartItem(Long lineItemId, final String shoppingCartCode, HttpServletRequest request, Model model) throws Exception {
		Language language = (Language)request.getAttribute(Constants.LANGUAGE);
		MerchantStore merchantStore = (MerchantStore)request.getAttribute(Constants.MERCHANT_STORE);
		ShoppingCartData cart =  shoppingCartFacade.getShoppingCartData(null, merchantStore, shoppingCartCode, language);
		
		if(cart==null) {
			return null;
		}
		
		ShoppingCartData shoppingCartData=shoppingCartFacade.removeCartItem(lineItemId, cart.getCode(), merchantStore,language);
		
	    if(shoppingCartData==null) {
            return null;
        }
		
		if(CollectionUtils.isEmpty(shoppingCartData.getShoppingCartItems())) {
			shoppingCartFacade.deleteShoppingCart(shoppingCartData.getId(), merchantStore);
			request.getSession().removeAttribute(Constants.SHOPPING_CART);
			return null;
		}
		
		request.getSession().setAttribute(Constants.SHOPPING_CART, cart.getCode());
		
		LOG.debug("removed item" + lineItemId + "from cart");
		return shoppingCartData;
	}
	
	
}
