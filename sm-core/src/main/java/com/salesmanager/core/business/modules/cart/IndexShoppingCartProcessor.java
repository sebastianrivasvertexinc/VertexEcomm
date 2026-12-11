package com.salesmanager.core.business.modules.cart;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import com.salesmanager.core.business.modules.common.IndexEntityProcessor;
import com.salesmanager.core.business.modules.order.IndexOrderProcessor;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.shoppingcart.ShoppingCart;

@Component
public class IndexShoppingCartProcessor extends IndexEntityProcessor implements ShoppingCartProcessor {
	
	
	private static final Logger LOGGER = LoggerFactory.getLogger(IndexOrderProcessor.class);

	@Override
	public void process(String event, Object entity, MerchantStore store) {
		this.process(event, entity, new Customer(), store);

	}

	@Async
	@Override
	public void process(String event, Object entity, Customer customer, MerchantStore store) {
		
		ShoppingCart cart = (ShoppingCart)entity;
		try {
			index(store.getCode(), String.valueOf(cart.getId()), new Mapping("cart", event, cart, customer));
		} catch(Exception e) {
			LOGGER.error("Cannot index cart [" + cart.getId() + "] ", e);
		}

	}


}
