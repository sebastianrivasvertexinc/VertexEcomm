package com.salesmanager.shop.model.order;

import java.io.Serializable;
import java.util.List;

import com.salesmanager.core.model.order.CheckoutTaxRouting;

import com.salesmanager.shop.model.order.shipping.ReadableShippingSummary;
import com.salesmanager.shop.model.order.total.ReadableOrderTotal;
import com.salesmanager.shop.model.order.v0.ReadableOrder;

public class ReadableShopOrder extends ReadableOrder implements Serializable {

	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;
	
	private ReadableShippingSummary shippingSummary;

	private String errorMessage = null;//global error message
	private List<ReadableOrderTotal> subTotals;//order calculation	
	private String grandTotal;//grand total - order calculation
	private String grandTotalLocal; // grand total - order calculation local currency
	private List<String> restCalls;
	private Boolean vatNumberValid;
	private String taxNotes;
	private CheckoutTaxRouting taxRouting;
	

	public String getErrorMessage() {
		return errorMessage;
	}
	public void setErrorMessage(String errorMessage) {
		this.errorMessage = errorMessage;
	}
	public String getGrandTotal() {
		return grandTotal;
	}
	public void setGrandTotal(String grandTotal) {
		this.grandTotal = grandTotal;
	}
	public List<ReadableOrderTotal> getSubTotals() {
		return subTotals;
	}
	public void setSubTotals(List<ReadableOrderTotal> subTotals) {
		this.subTotals = subTotals;
	}
	public ReadableShippingSummary getShippingSummary() {
		return shippingSummary;
	}
	public void setShippingSummary(ReadableShippingSummary shippingSummary) {
		this.shippingSummary = shippingSummary;
	}

	public String getGrandTotalLocal() {
		return grandTotalLocal;
	}
	public void setGrandTotalLocal(String grandTotalLocal) {
		this.grandTotalLocal = grandTotalLocal;
	}

	public List<String> getRestCalls() {
		return restCalls;
	}

	public void setRestCalls(List<String> restCalls) {
		this.restCalls = restCalls;
	}

	public Boolean getVatNumberValid() {
		return vatNumberValid;
	}

	public void setVatNumberValid(Boolean vatNumberValid) {
		this.vatNumberValid = vatNumberValid;
	}

	public CheckoutTaxRouting getTaxRouting() {
		return taxRouting;
	}

	public void setTaxRouting(CheckoutTaxRouting taxRouting) {
		this.taxRouting = taxRouting;
	}

	public String getTaxNotes() {
		return taxNotes;
	}

	public void setTaxNotes(String taxNotes) {
		this.taxNotes = taxNotes;
	}
}
