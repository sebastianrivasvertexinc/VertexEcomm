package com.salesmanager.core.model.common;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import jakarta.validation.constraints.NotEmpty;

import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.zone.Zone;

@Embeddable
public class Billing {
	
	@NotEmpty
	@Column (name ="BILLING_LAST_NAME", length=64, nullable=false)
	private String lastName;

	@NotEmpty
	@Column (name ="BILLING_FIRST_NAME", length=64, nullable=false)
	private String firstName;
	


	@Column (name ="BILLING_COMPANY", length=100)
	private String company;
	
	@Column (name ="BILLING_STREET_ADDRESS", length=256)
	private String address;
	
	
	@Column (name ="BILLING_CITY", length=100)
	private String city;
	
	@Column (name ="BILLING_POSTCODE", length=20)
	private String postalCode;
	
	@Column(name="BILLING_TELEPHONE", length=32)
	private String telephone;
	
	@Column (name ="BILLING_STATE", length=100)
	private String state;
	
	@Column (name ="LONGITUDE", length=100)
	private String longitude;
	
	@Column (name ="LATITUDE", length=100)
	private String latitude;

	@Column (name ="VAT_NUMBER", length=20)
	private String vatNumber;

	@jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
	@Column(name = "BILLING_BUYER_TYPE", length = 16)
	private InvoiceBuyerType buyerType;

	@Column(name = "BILLING_PEPPOL_SCHEME", length = 4)
	@jakarta.validation.constraints.Size(max = 4)
	private String peppolScheme;

	@Column(name = "BILLING_PEPPOL_ENDPOINT", length = 100)
	@jakarta.validation.constraints.Size(max = 100)
	private String peppolEndpoint;

	@Column(name = "BILLING_LEITWEG_ID", length = 46)
	@jakarta.validation.constraints.Size(max = 46)
	private String leitwegId;

	@Column(name = "BILLING_BUYER_REFERENCE", length = 100)
	@jakarta.validation.constraints.Size(max = 100)
	private String buyerReference;

	@Column(name = "BILLING_COMPANY_REGISTRATION", length = 8)
	private String companyRegistrationNumber;

	@Column (name ="VAT_VALID", length=5)
	private String isVatValid;

	@ManyToOne(fetch = FetchType.LAZY, targetEntity = Country.class)
	@JoinColumn(name="BILLING_COUNTRY_ID", nullable=false)
	private Country country;
	
	
	@ManyToOne(fetch = FetchType.LAZY, targetEntity = Zone.class)
	@JoinColumn(name="BILLING_ZONE_ID", nullable=true)
	private Zone zone;



	public InvoiceBuyerType getBuyerType() {
		return buyerType;
	}

	public void setBuyerType(InvoiceBuyerType buyerType) {
		this.buyerType = buyerType;
	}

	public String getPeppolScheme() {
		return peppolScheme;
	}

	public void setPeppolScheme(String peppolScheme) {
		this.peppolScheme = peppolScheme;
	}

	public String getPeppolEndpoint() {
		return peppolEndpoint;
	}

	public void setPeppolEndpoint(String peppolEndpoint) {
		this.peppolEndpoint = peppolEndpoint;
	}

	public String getCompanyRegistrationNumber() {
		return companyRegistrationNumber;
	}

	public void setCompanyRegistrationNumber(String companyRegistrationNumber) {
		this.companyRegistrationNumber = companyRegistrationNumber;
	}

	public String getBuyerReference() {
		return buyerReference;
	}

	public void setBuyerReference(String buyerReference) {
		this.buyerReference = buyerReference;
	}

	public String getLeitwegId() {
		return leitwegId;
	}

	public void setLeitwegId(String leitwegId) {
		this.leitwegId = leitwegId;
	}

	public String getCompany() {
		return company;
	}

	public void setCompany(String company) {
		this.company = company;
	}

	public String getAddress() {
		return address;
	}

	public void setAddress(String address) {
		this.address = address;
	}

	public String getCity() {
		return city;
	}

	public void setCity(String city) {
		this.city = city;
	}

	public String getPostalCode() {
		return postalCode;
	}

	public void setPostalCode(String postalCode) {
		this.postalCode = postalCode;
	}
	
	public Country getCountry() {
		return country;
	}

	public void setCountry(Country country) {
		this.country = country;
	}

	public Zone getZone() {
		return zone;
	}

	public void setZone(Zone zone) {
		this.zone = zone;
	}
	
	public String getState() {
		return state;
	}

	public void setState(String state) {
		this.state = state;
	}

	public void setTelephone(String telephone) {
		this.telephone = telephone;
	}

	public String getTelephone() {
		return telephone;
	}
	
	
	public String getLastName() {
		return lastName;
	}

	public void setLastName(String lastName) {
		this.lastName = lastName;
	}
	
	public String getFirstName() {
		return firstName;
	}

	public void setFirstName(String firstName) {
		this.firstName = firstName;
	}

	public String getLongitude() {
		return longitude;
	}

	public void setLongitude(String longitude) {
		this.longitude = longitude;
	}

	public String getLatitude() {
		return latitude;
	}

	public void setLatitude(String latitude) {
		this.latitude = latitude;
	}

	public String getVatNumber() {
		return vatNumber;
	}

	public void setVatNumber(String vat) {
		this.vatNumber = vat;
	}

	public String getIsVatValid() {
		return this.isVatValid;
	}

	public void setIsVatValid(String vat) {
		this.isVatValid = vat;
	}
	
}
