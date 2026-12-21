package com.salesmanager.core.model.order;

import com.salesmanager.core.model.shipping.ShippingSummary;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;


/**
 * This object is used as input object for many services
 * such as order total calculation and tax calculation
 * @author Carl Samson
 *
 */
public class OrderSummary implements Serializable {
	
	
	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;
	private OrderSummaryType orderSummaryType = OrderSummaryType.ORDERTOTAL;
	private ShippingSummary shippingSummary;
	private String promoCode;
	private LocalDate taxDateOverride;
	// Null infers business status from the buyer. False is an explicit retail purchase.
	private Boolean businessCustomer;
	private boolean shipToBillingAddress;
	private List<ShoppingCartItem> products = new ArrayList<ShoppingCartItem>();

	public void setProducts(List<ShoppingCartItem> products) {
		this.products = products;
	}
	public List<ShoppingCartItem> getProducts() {
		return products;
	}
	public void setShippingSummary(ShippingSummary shippingSummary) {
		this.shippingSummary = shippingSummary;
	}
	public ShippingSummary getShippingSummary() {
		return shippingSummary;
	}
	public OrderSummaryType getOrderSummaryType() {
		return orderSummaryType;
	}
	public void setOrderSummaryType(OrderSummaryType orderSummaryType) {
		this.orderSummaryType = orderSummaryType;
	}
	public String getPromoCode() {
		return promoCode;
	}
	public void setPromoCode(String promoCode) {
		this.promoCode = promoCode;
	}

	public Boolean getBusinessCustomer() {
		return businessCustomer;
	}

	public void setBusinessCustomer(Boolean businessCustomer) {
		this.businessCustomer = businessCustomer;
	}

	public boolean isShipToBillingAddress() {
		return shipToBillingAddress;
	}

	public void setShipToBillingAddress(boolean shipToBillingAddress) {
		this.shipToBillingAddress = shipToBillingAddress;
	}

	public LocalDate getTaxDateOverride() {
		return taxDateOverride;
	}

	public void setTaxDateOverride(LocalDate taxDateOverride) {
		this.taxDateOverride = taxDateOverride;
	}
}
