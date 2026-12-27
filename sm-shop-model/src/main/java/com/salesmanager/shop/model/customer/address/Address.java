package com.salesmanager.shop.model.customer.address;

import com.salesmanager.core.model.common.InvoiceBuyerType;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serializable;



/**
 * Customer or someone address
 * @author carlsamson
 *
 */
public class Address extends AddressLocation implements Serializable {
	
	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;

	@Schema(description = "Customer billing first name")
	//@NotEmpty(message="{NotEmpty.customer.firstName}")
	private String firstName;
	
	@Schema(description = "Customer billing last name")
	//@NotEmpty(message="{NotEmpty.customer.lastName}")
	private String lastName;
	
	private String bilstateOther;

	private String company;

	private String phone;
	@Schema(description = "Customer billing or shipping address")
	private String address;
	@Schema(description = "Customer billing or shipping city")
	private String city;
	

	
	@Schema(description = "Customer billing or shipping state / province (if no 2 letter codes, example: North estate)")
	private String stateProvince;
	private boolean billingAddress;
	
	private String latitude;
	private String longitude;

	private String vatNumber;

	private InvoiceBuyerType buyerType;

	@jakarta.validation.constraints.Size(max = 4)
	private String peppolScheme;

	@jakarta.validation.constraints.Size(max = 100)
	private String peppolEndpoint;

	@jakarta.validation.constraints.Size(max = 46)
	private String leitwegId;

	@jakarta.validation.constraints.Size(max = 100)
	private String buyerReference;

	private String companyRegistrationNumber;

	@jakarta.validation.constraints.Size(max = 13)
	private String mexicoCfdiRfc;
	private String isVatValid;
	
	@Schema(description = "Customer billing or shipping state / province (2 letter code CA, ON...)")
	private String zone;//code
	
	@Schema(description = "Customer billing or shipping country code (2 letter code US, CA, UK, IT, IN, CN...)")
	//@NotEmpty(message="{NotEmpty.customer.billing.country}")
	private String country;//code
	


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

	public String getMexicoCfdiRfc() {
		return mexicoCfdiRfc;
	}

	public void setMexicoCfdiRfc(String mexicoCfdiRfc) {
		this.mexicoCfdiRfc = mexicoCfdiRfc;
	}

	public String getLeitwegId() {
		return leitwegId;
	}

	public void setLeitwegId(String leitwegId) {
		this.leitwegId = leitwegId;
	}

	public void setStateProvince(String stateProvince) {
		this.stateProvince = stateProvince;
	}

	public void setCountry(String country) {
		this.country = country;
	}



	public String getCompany() {
		return company;
	}

	public void setCompany(String company) {
		this.company = company;
	}

	public String getVatNumber() {
		return vatNumber;
	}

	public void setVatNumber(String vat) {
		this.vatNumber = vat;
	}

	public void setIsVatValid(String vat) {
		this.isVatValid = vat;
	}

	public String getIsVatValid() {
		return isVatValid;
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



	public String getStateProvince() {
		return stateProvince;
	}

	public String getCountry() {
		return country;
	}

	public void setZone(String zone) {
		this.zone = zone;
	}

	public String getZone() {
		return zone;
	}

	public void setPhone(String phone) {
		this.phone = phone;
	}

	public String getPhone() {
		return phone;
	}

	public String getFirstName() {
		return firstName;
	}

	public void setFirstName(String firstName) {
		this.firstName = firstName;
	}

	public String getLastName() {
		return lastName;
	}

	public void setLastName(String lastName) {
		this.lastName = lastName;
	}

   public boolean isBillingAddress()
    {
        return billingAddress;
    }

    public void setBillingAddress( boolean billingAddress )
    {
        this.billingAddress = billingAddress;
    }

    public String getBilstateOther()
    {
        return bilstateOther;
    }

    public void setBilstateOther( String bilstateOther )
    {
        this.bilstateOther = bilstateOther;
    }

	public String getLatitude() {
		return latitude;
	}

	public void setLatitude(String latitude) {
		this.latitude = latitude;
	}

	public String getLongitude() {
		return longitude;
	}

	public void setLongitude(String longitude) {
		this.longitude = longitude;
	}

}
