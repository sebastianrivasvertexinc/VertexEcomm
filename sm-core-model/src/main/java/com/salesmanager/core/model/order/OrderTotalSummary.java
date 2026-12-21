package com.salesmanager.core.model.order;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.io.Serializable;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;

/**
 * Output object after total calculation
 * @author Carl Samson
 *
 */
public class OrderTotalSummary implements Serializable {
	
	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;
	private BigDecimal subTotal;//one time price for items
	private BigDecimal total;//final price
	private BigDecimal taxTotal;//total of taxes
	private BigDecimal grossShipping;

	public BigDecimal getGrossShipping() {
		return grossShipping;
	}

	public void setGrossShipping(BigDecimal grossShipping) {
		this.grossShipping = grossShipping;
	}

	private BigDecimal totalLocal;//final price in local currency

	@com.fasterxml.jackson.annotation.JsonIgnore
	private BigDecimal invoiceExchangeRate;

	public BigDecimal getInvoiceExchangeRate() { return invoiceExchangeRate; }
	public void setInvoiceExchangeRate(BigDecimal rate) { invoiceExchangeRate = rate; }

	private String currency; // final price local currency
	private List<OrderTotal> totals;//all other fees (tax, shipping ....)
	private List<String> restCalls;
	private Boolean vatNumberValid;
	private String taxNotes;
	private CheckoutTaxRouting taxRouting;
	private LocalDate taxDateOverride;
	// Null infers business status from the buyer. False is an explicit retail purchase.
	private Boolean businessCustomer;

	public Boolean getBusinessCustomer() {
		return businessCustomer;
	}

	public void setBusinessCustomer(Boolean businessCustomer) {
		this.businessCustomer = businessCustomer;
	}

	public BigDecimal getSubTotal() {
		return subTotal;
	}

	public void setSubTotal(BigDecimal subTotal) {
		this.subTotal = subTotal;
	}

	public BigDecimal getTotal() {
		return total;
	}

	public void setTotal(BigDecimal total) {
		this.total = total;
	}

	public List<OrderTotal> getTotals() {
		return totals;
	}

	public void setTotals(List<OrderTotal> totals) {
		this.totals = totals;
	}

	public BigDecimal getTaxTotal() {
		return taxTotal;
	}

	public void setTaxTotal(BigDecimal taxTotal) {
		this.taxTotal = taxTotal;
	}
	public BigDecimal getTotalLocal() {
		return totalLocal;
	}
	public void setTotalLocal(BigDecimal totalLocal) {this.totalLocal = totalLocal;}

	public String getCurrency() {
		return currency;
	}
	public void setCurrency(String currency) {this.currency = currency;}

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

	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	public CheckoutTaxRouting getTaxRouting() {
		return taxRouting;
	}

	// Only a server-side quote can supply the routing used for the final tax request.
	public void recordTaxRouting(CheckoutTaxRouting taxRouting) {
		this.taxRouting = taxRouting;
	}

	public String getTaxNotes() {
		return taxNotes;
	}

	public void setTaxNotes(String taxNotes) {
		this.taxNotes = taxNotes;
	}
	public LocalDate getTaxDateOverride() {
		return taxDateOverride;
	}

	public void setTaxDateOverride(LocalDate taxDateOverride) {
		this.taxDateOverride = taxDateOverride;
	}
}
