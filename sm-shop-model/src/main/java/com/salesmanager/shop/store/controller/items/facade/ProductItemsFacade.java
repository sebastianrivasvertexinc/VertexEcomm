package com.salesmanager.shop.store.controller.items.facade;

import java.util.HashMap;
import java.util.Comparator;
import java.util.List;

import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.model.catalog.product.ReadableProductList;
import com.salesmanager.shop.model.catalog.product.group.ProductGroup;

public interface ProductItemsFacade {
	
	/**
	 * List items attached to a Manufacturer
	 * @param store
	 * @param language
	 * @return
	 */
	ReadableProductList listItemsByManufacturer(MerchantStore store, Language language, Long manufacturerId, int startCount, int maxCount) throws Exception;

	ProductGroup createProductGroup(ProductGroup group, MerchantStore store);
	
	List<ProductGroup> listProductGroups(MerchantStore store, Language language);
	
	/**
	 * Update product group visible flag
	 * @param code
	 * @param group
	 * @param store
	 */
	void updateProductGroup(String code, ProductGroup group, MerchantStore store);
	
	/**
	 * List product items by id
	 * @param store
	 * @param language
	 * @param ids
	 * @param startCount
	 * @param maxCount
	 * @return
	 * @throws Exception
	 */
	ReadableProductList listItemsByIds(MerchantStore store, Language language, List<Long> ids, int startCount, int maxCount) throws Exception;

	default ReadableProductList listItemsInOrder(MerchantStore store, Language language, List<Long> ids) throws Exception {
		ReadableProductList list = listItemsByIds(store, language, ids, 0, 0);
		var positions = new HashMap<Long, Integer>();
		for (int i = 0; i < ids.size(); i++) {
			positions.putIfAbsent(ids.get(i), i);
		}
		list.setProducts(list.getProducts().stream()
				.sorted(Comparator.comparingInt(product -> positions.getOrDefault(product.getId(), Integer.MAX_VALUE)))
				.toList());
		return list;
	}

	
	/**
	 * List products created in a group, for instance FEATURED group
	 * @param group
	 * @param store
	 * @param language
	 * @return
	 * @throws Exception
	 */
	ReadableProductList listItemsByGroup(String group, MerchantStore store, Language language) throws Exception;

	/**
	 * Add product to a group
	 * @param product
	 * @param group
	 * @param store
	 * @param language
	 * @return
	 * @throws Exception
	 */
	ReadableProductList addItemToGroup(Product product, String group, MerchantStore store, Language language) ;
	
	/**
	 * Removes a product from a group
	 * @param product
	 * @param group
	 * @param store
	 * @param language
	 * @return
	 * @throws Exception
	 */
	ReadableProductList removeItemFromGroup(Product product, String group, MerchantStore store, Language language) throws Exception;
	
	void deleteGroup(String group, MerchantStore store);
	

}
