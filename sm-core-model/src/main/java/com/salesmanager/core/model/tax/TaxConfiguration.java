package com.salesmanager.core.model.tax;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.json.simple.JSONAware;
import org.json.simple.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Set of various tax configuration settings saved in MerchantConfiguration
 * @author carl samson
 *
 */
@JsonIgnoreProperties({"taxEinvCredentialAuthUrl", "shippingPreset"})
public class TaxConfiguration implements JSONAware {
	
	private TaxBasisCalculation taxBasisCalculation = TaxBasisCalculation.SHIPPINGADDRESS;
	public static final class AddressSource {
		public static final String HQ = "HQ";
		public static final String SELLER = "SELLER";
		public static final String LOCAL = "LOCAL";
		public static final String SHIPPING = "SHIPPING";
		public static final String BILLING = "BILLING";
		public static final String NONE = "NONE";
		private static final String STORE_PREFIX = "STORE:";

		private AddressSource() {
		}

		public static String forStore(String code) {
			return STORE_PREFIX + code;
		}

		public static String storeCode(String source) {
			return source != null && source.startsWith(STORE_PREFIX) ? source.substring(STORE_PREFIX.length()) : null;
		}
	}

	private String administrativeOriginSource;
	private String physicalOriginSource;
	private String administrativeDestinationSource;
	private String destinationSource;
	
	private boolean collectTaxIfDifferentProvinceOfStoreCountry = true;
	private boolean collectTaxIfDifferentCountryOfStoreCountry = false;
	private String smartCategorizationClientId = "";
	private String smartCategorizationClientSecret = "";
	private String smartCategorizationIdentifierType = "SKU";
	private String oseriesConfigUrl = "";
	private String oseriesClientId = "";
	private String oseriesClientSecret = "";
	private String oseriesTaxpayerId = "";
	private String oseriesTaxpayerCode = "";
	private String oseriesTaxpayerName = "";
	public static final class SandboxRecipient {
		@Size(max = 100)
		private String senderId = "";
		@Size(max = 4)
		private String peppolScheme = "";
		@Size(max = 100)
		private String peppolEndpoint = "";

		public String getSenderId() {
			return senderId;
		}

		public void setSenderId(String senderId) {
			this.senderId = senderId;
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

		private JSONObject toJson() {
			JSONObject data = new JSONObject();
			data.put("senderId", senderId);
			data.put("peppolScheme", peppolScheme);
			data.put("peppolEndpoint", peppolEndpoint);
			return data;
		}
	}

	@Valid
	private SandboxRecipient germanySandboxB2b = new SandboxRecipient();
	@Valid
	private SandboxRecipient germanySandboxB2g = new SandboxRecipient();
	@Size(max = 46)
	private String germanySandboxLeitwegId = "";
	private boolean germanyInvoicePreview;
	private String germanyInvoiceSender = "";
	private String germanySellerVat = "";
	private String germanySellerPeppolScheme = "";
	private String germanySellerPeppolEndpoint = "";
	private String germanyPayeeIban = "";
	private boolean belgiumInvoicePreview;
	private String belgiumInvoiceSender = "";
	private String belgiumSellerPeppolScheme = "";
	private String belgiumSellerPeppolEndpoint = "";
	private String belgiumPayeeIban = "";
	private boolean peppolCheckoutPreview;
	private boolean peppolCheckoutSandbox;
	private String peppolCheckoutSender = "";
	private String peppolCheckoutSellerScheme = "";
	private String uaeSellerTradeLicense = "";
	private String uaeSellerLicensingAuthority = "";
	private String peppolCheckoutSellerEndpoint = "";
	private String peppolCheckoutPayeeIban = "";
	private boolean slovakiaInvoicePreview;
	private String slovakiaInvoiceSender = "";
	private String slovakiaSellerDic = "";
	private String slovakiaPayeeIban = "";
	private String slovakiaSandboxBuyerDic = "";
	private boolean croatiaCheckoutSandbox;
	private boolean croatiaCheckoutPreview;
	private String croatiaCheckoutKpd = "";
	private boolean mexicoCheckoutSandbox;
	private boolean mexicoCheckoutPreview;
	private String mexicoCheckoutSat = "";
	private Map<String, String> einvoicingSandboxInputs = Map.of();
	private String franceB2gPayeeBic = "";
	private boolean franceB2bPreview;
	private String franceB2bSender = "";
	private String franceB2bSellerVat = "";
	private String franceB2bLatePaymentNote = "";
	private String franceB2bRecoveryFeeNote = "";
	private String franceB2bDiscountNote = "";

	// Made some changes to the taxconfiguration toJSONString call to capture additonal persistence data fields = Dave Read
	@Override
	public String toJSONString() {
		return toJSONString(true);
	}

	@SuppressWarnings("unchecked")
	public String toJSONString(boolean includeSharedSettings) {
		JSONObject data = new JSONObject();
		data.put("taxBasisCalculation", this.getTaxBasisCalculation().name());
		if (includeSharedSettings) {
			data.put("oseriesTaxpayerId", oseriesTaxpayerId);
			data.put("oseriesTaxpayerCode", oseriesTaxpayerCode);
			data.put("oseriesTaxpayerName", oseriesTaxpayerName);
			data.put("administrativeOriginSource", getAdministrativeOriginSource());
			data.put("physicalOriginSource", getPhysicalOriginSource());
			data.put("administrativeDestinationSource", getAdministrativeDestinationSource());
			data.put("destinationSource", getDestinationSource());
			data.put("taxAuthURL", authenticationURL);
			data.put("taxCalcURL", taxCalcURL);
			data.put("taxCalcClientId", taxCalcClientId);
			data.put("taxCalcClientSecret", taxCalcClientSecret);
			data.put("taxamoValidationURL", taxamoValidationURL);
			data.put("taxamoAuthToken", taxamoAuthToken);
			data.put("taxEinvURL", taxEinvURL);
			data.put("taxEinvClientId", taxEinvClientId);
			data.put("taxEinvClientSecret", taxEinvClientSecret);
		}
		data.put("smartCategorizationClientId", smartCategorizationClientId);
		data.put("smartCategorizationClientSecret", smartCategorizationClientSecret);
		data.put("smartCategorizationIdentifierType", smartCategorizationIdentifierType);
		data.put("oseriesConfigUrl", oseriesConfigUrl);
		data.put("oseriesClientId", oseriesClientId);
		data.put("oseriesClientSecret", oseriesClientSecret);
		data.put("germanySandboxB2b", germanySandboxB2b.toJson());
		data.put("germanySandboxB2g", germanySandboxB2g.toJson());
		data.put("germanySandboxLeitwegId", germanySandboxLeitwegId);
		data.put("germanyInvoicePreview", germanyInvoicePreview);
		data.put("germanyInvoiceSender", germanyInvoiceSender);
		data.put("germanySellerVat", germanySellerVat);
		data.put("germanySellerPeppolScheme", germanySellerPeppolScheme);
		data.put("germanySellerPeppolEndpoint", germanySellerPeppolEndpoint);
		data.put("germanyPayeeIban", germanyPayeeIban);
		data.put("belgiumInvoicePreview", belgiumInvoicePreview);
		data.put("belgiumInvoiceSender", belgiumInvoiceSender);
		data.put("belgiumSellerPeppolScheme", belgiumSellerPeppolScheme);
		data.put("belgiumSellerPeppolEndpoint", belgiumSellerPeppolEndpoint);
		data.put("belgiumPayeeIban", belgiumPayeeIban);
		data.put("peppolCheckoutPreview", peppolCheckoutPreview);
		data.put("peppolCheckoutSandbox", peppolCheckoutSandbox);
		data.put("peppolCheckoutSender", peppolCheckoutSender);
		data.put("peppolCheckoutSellerScheme", peppolCheckoutSellerScheme);
		data.put("uaeSellerTradeLicense", uaeSellerTradeLicense);
		data.put("uaeSellerLicensingAuthority", uaeSellerLicensingAuthority);
		data.put("peppolCheckoutSellerEndpoint", peppolCheckoutSellerEndpoint);
		data.put("peppolCheckoutPayeeIban", peppolCheckoutPayeeIban);
		data.put("slovakiaInvoicePreview", slovakiaInvoicePreview);
		data.put("slovakiaInvoiceSender", slovakiaInvoiceSender);
		data.put("slovakiaSellerDic", slovakiaSellerDic);
		data.put("slovakiaPayeeIban", slovakiaPayeeIban);
		data.put("slovakiaSandboxBuyerDic", slovakiaSandboxBuyerDic);
		data.put("croatiaCheckoutSandbox", croatiaCheckoutSandbox);
		data.put("croatiaCheckoutPreview", croatiaCheckoutPreview);
		data.put("croatiaCheckoutKpd", croatiaCheckoutKpd);
		data.put("mexicoCheckoutSandbox", mexicoCheckoutSandbox);
		data.put("mexicoCheckoutPreview", mexicoCheckoutPreview);
		data.put("mexicoCheckoutSat", mexicoCheckoutSat);
		data.put("einvoicingSandboxInputs", einvoicingSandboxInputs);
		data.put("franceB2gPayeeBic", franceB2gPayeeBic);
		data.put("franceB2bPreview", franceB2bPreview);
		data.put("franceB2bSender", franceB2bSender);
		data.put("franceB2bSellerVat", franceB2bSellerVat);
		data.put("franceB2bLatePaymentNote", franceB2bLatePaymentNote);
		data.put("franceB2bRecoveryFeeNote", franceB2bRecoveryFeeNote);
		data.put("franceB2bDiscountNote", franceB2bDiscountNote);

		
		return data.toJSONString();
	}

	public SandboxRecipient getGermanySandboxB2b() {
		return germanySandboxB2b;
	}

	public void setGermanySandboxB2b(SandboxRecipient recipient) {
		germanySandboxB2b = recipient == null ? new SandboxRecipient() : recipient;
	}

	public SandboxRecipient getGermanySandboxB2g() {
		return germanySandboxB2g;
	}

	public void setGermanySandboxB2g(SandboxRecipient recipient) {
		germanySandboxB2g = recipient == null ? new SandboxRecipient() : recipient;
	}

	public String getGermanySandboxLeitwegId() {
		return germanySandboxLeitwegId;
	}

	public void setGermanySandboxLeitwegId(String germanySandboxLeitwegId) {
		this.germanySandboxLeitwegId = germanySandboxLeitwegId;
	}

	public boolean isBelgiumInvoicePreview() {
		return belgiumInvoicePreview;
	}

	public boolean isPeppolCheckoutPreview() {
		return peppolCheckoutPreview;
	}

	public void setPeppolCheckoutPreview(boolean peppolCheckoutPreview) {
		this.peppolCheckoutPreview = peppolCheckoutPreview;
	}

	public boolean isPeppolCheckoutSandbox() {
		return peppolCheckoutSandbox;
	}

	public void setPeppolCheckoutSandbox(boolean peppolCheckoutSandbox) {
		this.peppolCheckoutSandbox = peppolCheckoutSandbox;
	}

	public String getPeppolCheckoutSender() {
		return peppolCheckoutSender;
	}

	public void setPeppolCheckoutSender(String peppolCheckoutSender) {
		this.peppolCheckoutSender = peppolCheckoutSender;
	}

	public String getPeppolCheckoutSellerScheme() {
		return peppolCheckoutSellerScheme;
	}

	public void setPeppolCheckoutSellerScheme(String peppolCheckoutSellerScheme) {
		this.peppolCheckoutSellerScheme = peppolCheckoutSellerScheme;
	}

	public String getUaeSellerTradeLicense() {
		return uaeSellerTradeLicense;
	}

	public void setUaeSellerTradeLicense(String value) {
		uaeSellerTradeLicense = value;
	}

	public String getUaeSellerLicensingAuthority() {
		return uaeSellerLicensingAuthority;
	}

	public void setUaeSellerLicensingAuthority(String value) {
		uaeSellerLicensingAuthority = value;
	}

	public String getPeppolCheckoutSellerEndpoint() {
		return peppolCheckoutSellerEndpoint;
	}

	public void setPeppolCheckoutSellerEndpoint(String peppolCheckoutSellerEndpoint) {
		this.peppolCheckoutSellerEndpoint = peppolCheckoutSellerEndpoint;
	}

	public String getPeppolCheckoutPayeeIban() {
		return peppolCheckoutPayeeIban;
	}

	public void setPeppolCheckoutPayeeIban(String peppolCheckoutPayeeIban) {
		this.peppolCheckoutPayeeIban = peppolCheckoutPayeeIban;
	}

	public boolean isSlovakiaInvoicePreview() {
		return slovakiaInvoicePreview;
	}

	public void setSlovakiaInvoicePreview(boolean slovakiaInvoicePreview) {
		this.slovakiaInvoicePreview = slovakiaInvoicePreview;
	}

	public String getSlovakiaInvoiceSender() {
		return slovakiaInvoiceSender;
	}

	public void setSlovakiaInvoiceSender(String slovakiaInvoiceSender) {
		this.slovakiaInvoiceSender = slovakiaInvoiceSender;
	}

	public String getSlovakiaSellerDic() {
		return slovakiaSellerDic;
	}

	public void setSlovakiaSellerDic(String slovakiaSellerDic) {
		this.slovakiaSellerDic = slovakiaSellerDic;
	}

	public String getSlovakiaPayeeIban() {
		return slovakiaPayeeIban;
	}

	public void setSlovakiaPayeeIban(String slovakiaPayeeIban) {
		this.slovakiaPayeeIban = slovakiaPayeeIban;
	}

	public String getSlovakiaSandboxBuyerDic() {
		return slovakiaSandboxBuyerDic;
	}

	public void setSlovakiaSandboxBuyerDic(String slovakiaSandboxBuyerDic) {
		this.slovakiaSandboxBuyerDic = slovakiaSandboxBuyerDic;
	}

	public boolean isCroatiaCheckoutSandbox() { return croatiaCheckoutSandbox; }
	public void setCroatiaCheckoutSandbox(boolean enabled) { this.croatiaCheckoutSandbox = enabled; }
	public boolean isCroatiaCheckoutPreview() { return croatiaCheckoutPreview; }
	public void setCroatiaCheckoutPreview(boolean enabled) { this.croatiaCheckoutPreview = enabled; }
	public String getCroatiaCheckoutKpd() { return croatiaCheckoutKpd; }
	public void setCroatiaCheckoutKpd(String classifications) { this.croatiaCheckoutKpd = classifications; }

	public boolean isMexicoCheckoutSandbox() { return mexicoCheckoutSandbox; }
	public void setMexicoCheckoutSandbox(boolean enabled) { this.mexicoCheckoutSandbox = enabled; }
	public boolean isMexicoCheckoutPreview() { return mexicoCheckoutPreview; }
	public void setMexicoCheckoutPreview(boolean enabled) { this.mexicoCheckoutPreview = enabled; }
	public String getMexicoCheckoutSat() { return mexicoCheckoutSat; }
	public void setMexicoCheckoutSat(String classifications) { this.mexicoCheckoutSat = classifications; }
	public Map<String, String> getEinvoicingSandboxInputs() { return einvoicingSandboxInputs; }
	public void setEinvoicingSandboxInputs(Map<String, String> inputs) {
		this.einvoicingSandboxInputs = inputs == null ? Map.of() : new LinkedHashMap<>(inputs);
	}

	public void setBelgiumInvoicePreview(boolean belgiumInvoicePreview) {
		this.belgiumInvoicePreview = belgiumInvoicePreview;
	}

	public String getBelgiumInvoiceSender() {
		return belgiumInvoiceSender;
	}

	public void setBelgiumInvoiceSender(String belgiumInvoiceSender) {
		this.belgiumInvoiceSender = belgiumInvoiceSender;
	}

	public String getBelgiumSellerPeppolScheme() {
		return belgiumSellerPeppolScheme;
	}

	public void setBelgiumSellerPeppolScheme(String belgiumSellerPeppolScheme) {
		this.belgiumSellerPeppolScheme = belgiumSellerPeppolScheme;
	}

	public String getBelgiumSellerPeppolEndpoint() {
		return belgiumSellerPeppolEndpoint;
	}

	public void setBelgiumSellerPeppolEndpoint(String belgiumSellerPeppolEndpoint) {
		this.belgiumSellerPeppolEndpoint = belgiumSellerPeppolEndpoint;
	}

	public String getBelgiumPayeeIban() {
		return belgiumPayeeIban;
	}

	public void setBelgiumPayeeIban(String belgiumPayeeIban) {
		this.belgiumPayeeIban = belgiumPayeeIban;
	}

	public boolean isGermanyInvoicePreview() {
		return germanyInvoicePreview;
	}

	public void setGermanyInvoicePreview(boolean germanyInvoicePreview) {
		this.germanyInvoicePreview = germanyInvoicePreview;
	}

	public String getGermanyInvoiceSender() {
		return germanyInvoiceSender;
	}

	public void setGermanyInvoiceSender(String germanyInvoiceSender) {
		this.germanyInvoiceSender = germanyInvoiceSender;
	}

	public String getGermanySellerVat() {
		return germanySellerVat;
	}

	public void setGermanySellerVat(String germanySellerVat) {
		this.germanySellerVat = germanySellerVat;
	}

	public String getGermanySellerPeppolScheme() {
		return germanySellerPeppolScheme;
	}

	public void setGermanySellerPeppolScheme(String germanySellerPeppolScheme) {
		this.germanySellerPeppolScheme = germanySellerPeppolScheme;
	}

	public String getGermanySellerPeppolEndpoint() {
		return germanySellerPeppolEndpoint;
	}

	public void setGermanySellerPeppolEndpoint(String germanySellerPeppolEndpoint) {
		this.germanySellerPeppolEndpoint = germanySellerPeppolEndpoint;
	}

	public String getGermanyPayeeIban() {
		return germanyPayeeIban;
	}

	public void setGermanyPayeeIban(String germanyPayeeIban) {
		this.germanyPayeeIban = germanyPayeeIban;
	}

	public String getFranceB2gPayeeBic() { return franceB2gPayeeBic; }
	public void setFranceB2gPayeeBic(String bic) { franceB2gPayeeBic = bic; }

	public boolean isFranceB2bPreview() {
		return franceB2bPreview;
	}

	public void setFranceB2bPreview(boolean preview) {
		this.franceB2bPreview = preview;
	}

	public String getFranceB2bSender() {
		return franceB2bSender;
	}

	public void setFranceB2bSender(String sender) {
		this.franceB2bSender = sender;
	}

	public String getFranceB2bSellerVat() {
		return franceB2bSellerVat;
	}

	public void setFranceB2bSellerVat(String vat) {
		this.franceB2bSellerVat = vat;
	}

	public String getFranceB2bLatePaymentNote() {
		return franceB2bLatePaymentNote;
	}

	public void setFranceB2bLatePaymentNote(String note) {
		this.franceB2bLatePaymentNote = note;
	}

	public String getFranceB2bRecoveryFeeNote() {
		return franceB2bRecoveryFeeNote;
	}

	public void setFranceB2bRecoveryFeeNote(String note) {
		this.franceB2bRecoveryFeeNote = note;
	}

	public String getFranceB2bDiscountNote() {
		return franceB2bDiscountNote;
	}

	public void setFranceB2bDiscountNote(String note) {
		this.franceB2bDiscountNote = note;
	}

	public String getSmartCategorizationClientId() {
		return smartCategorizationClientId;
	}

	public void copyAddressRoutingFrom(TaxConfiguration shared) {
		oseriesTaxpayerId = shared == null ? "" : shared.oseriesTaxpayerId;
		oseriesTaxpayerCode = shared == null ? "" : shared.oseriesTaxpayerCode;
		oseriesTaxpayerName = shared == null ? "" : shared.oseriesTaxpayerName;
		administrativeOriginSource = shared == null ? null : shared.administrativeOriginSource;
		physicalOriginSource = shared == null ? null : shared.physicalOriginSource;
		administrativeDestinationSource = shared == null ? null : shared.administrativeDestinationSource;
		destinationSource = shared == null ? null : shared.destinationSource;
	}

	public String getOseriesTaxpayerCode() { return oseriesTaxpayerCode; }
	public void setOseriesTaxpayerCode(String code) { oseriesTaxpayerCode = code; }
	public String getOseriesTaxpayerName() { return oseriesTaxpayerName; }
	public void setOseriesTaxpayerName(String name) { oseriesTaxpayerName = name; }

	public String taxpayerCompany(String fallback) {
		return oseriesTaxpayerCode == null || oseriesTaxpayerCode.isBlank() ? fallback : oseriesTaxpayerCode;
	}

	// Legacy HQ meant omit the address. An explicit STORE:DEFAULT is an actual store address.
	private static String addressSource(String source, String fallback) {
		return source == null || source.isBlank() || AddressSource.HQ.equals(source) ? fallback : source;
	}

	public String getAdministrativeOriginSource() {
		return addressSource(administrativeOriginSource, AddressSource.NONE);
	}

	public void setAdministrativeOriginSource(String source) {
		this.administrativeOriginSource = source == null || source.isBlank() ? null : source;
	}

	public String getPhysicalOriginSource() {
		return addressSource(physicalOriginSource, AddressSource.NONE);
	}

	public void setPhysicalOriginSource(String source) {
		this.physicalOriginSource = source == null || source.isBlank() ? null : source;
	}

	public String getAdministrativeDestinationSource() {
		return addressSource(administrativeDestinationSource, AddressSource.NONE);
	}

	public void setAdministrativeDestinationSource(String source) {
		this.administrativeDestinationSource = source == null || source.isBlank() ? null : source;
	}

	public String getDestinationSource() {
		return addressSource(destinationSource, AddressSource.SHIPPING);
	}

	public void setDestinationSource(String source) {
		this.destinationSource = source == null || source.isBlank() ? null : source;
	}

	public void setSmartCategorizationClientId(String smartCategorizationClientId) {
		this.smartCategorizationClientId = smartCategorizationClientId;
	}

	public String getSmartCategorizationClientSecret() {
		return smartCategorizationClientSecret;
	}

	public void setSmartCategorizationClientSecret(String smartCategorizationClientSecret) {
		this.smartCategorizationClientSecret = smartCategorizationClientSecret;
	}

	public String getSmartCategorizationIdentifierType() {
		return smartCategorizationIdentifierType;
	}

	public void setSmartCategorizationIdentifierType(String smartCategorizationIdentifierType) {
		this.smartCategorizationIdentifierType = smartCategorizationIdentifierType;
	}

	public String getOseriesConfigUrl() {
		return oseriesConfigUrl;
	}

	public void setOseriesConfigUrl(String oseriesConfigUrl) {
		this.oseriesConfigUrl = oseriesConfigUrl;
	}

	public String getOseriesClientId() {
		return oseriesClientId;
	}

	public void setOseriesClientId(String oseriesClientId) {
		this.oseriesClientId = oseriesClientId;
	}

	public String getOseriesClientSecret() {
		return oseriesClientSecret;
	}

	public void setOseriesClientSecret(String oseriesClientSecret) {
		this.oseriesClientSecret = oseriesClientSecret;
	}

	public String getOseriesTaxpayerId() {
		return oseriesTaxpayerId;
	}

	public void setOseriesTaxpayerId(String oseriesTaxpayerId) {
		this.oseriesTaxpayerId = oseriesTaxpayerId;
	}

	public void setTaxBasisCalculation(TaxBasisCalculation taxBasisCalculation) {
		this.taxBasisCalculation = taxBasisCalculation;
	}

	public TaxBasisCalculation getTaxBasisCalculation() {
		return taxBasisCalculation;
	}

	public void setCollectTaxIfDifferentProvinceOfStoreCountry(
			boolean collectTaxIfDifferentProvinceOfStoreCountry) {
		this.collectTaxIfDifferentProvinceOfStoreCountry = collectTaxIfDifferentProvinceOfStoreCountry;
	}

	public boolean isCollectTaxIfDifferentProvinceOfStoreCountry() {
		return collectTaxIfDifferentProvinceOfStoreCountry;
	}

	public void setCollectTaxIfDifferentCountryOfStoreCountry(
			boolean collectTaxIfDifferentCountryOfStoreCountry) {
		this.collectTaxIfDifferentCountryOfStoreCountry = collectTaxIfDifferentCountryOfStoreCountry;
	}

	public boolean isCollectTaxIfDifferentCountryOfStoreCountry() {
		return collectTaxIfDifferentCountryOfStoreCountry;
	}


	//Used to get and set the URL configuration data from the front end JSP page: David Read
	// Will need to store values to communicate to Vertex and Taxamo URLs

	public String taxCalcURL = "This value is the Calc Vertex O Series URL";
	public String getTaxCalcURL()
	{
		return this.taxCalcURL ;
	}
	public void setTaxCalcURL(String taxcalcurl) {
		this.taxCalcURL = taxcalcurl;
	}

	public String taxCalcClientId = "This value is the Calc Vertex O Series Client Id";
	public String getTaxCalcClientId()
	{
		return this.taxCalcClientId ;
	}
	public void setTaxCalcClientId(String tccid) {
		this.taxCalcClientId  = tccid;
	}

	public String taxCalcClientSecret = "This value is the Calc Vertex O Series Client Secret";
	public String getTaxCalcClientSecret()
	{
		return this.taxCalcClientSecret;
	}
	public void setTaxCalcClientSecret(String tccsec) {
		this.taxCalcClientSecret  = tccsec;
	}
	public String taxAdminURL =  "";
	public String taxAdminClientId =  "";
	public String taxAdminClientSecret =  "";
	public String taxEinvURL =  "This value is the Envoicing Vertex O Series URL";	// should have a function to read from DB or persistence file
	public String getTaxEinvURL()
	{
		return this.taxEinvURL ;
	}
	public void setTaxEinvURL(String taxadminurl) {
		this.taxEinvURL = taxadminurl;
	}

	public String taxEinvClientId =  "This value is the Envoicing Vertex O Series Client Id";	// should have a function to read from DB or persistence file
	public String getTaxEinvClientId()
	{
		return this.taxEinvClientId ;
	}
	public void setTaxEinvClientId(String tacid) {
		this.taxEinvClientId = tacid;
	}

	public String taxEinvClientSecret =  "This value is the Envoicing Vertex O Series Client Secret";	// should have a function to read from DB or persistence file
	public String getTaxEinvClientSecret()
	{
		return this.taxEinvClientSecret ;
	}
	public void setTaxEinvClientSecret(String tacsec) {
		this.taxEinvClientSecret = tacsec;
	}

	public String taxamoValidationURL =  "This value is the Taxamo Validation URL";	// should have a function to read from DB or persistence file
	public String getTaxamoValidationURL()
	{
		return this.taxamoValidationURL ;
	}
	public void setTaxamoValidationURL(String txurl) {
		this.taxamoValidationURL = txurl;
	}

	public String taxamoAuthToken =  "This value is the Taxamo Auth Token";	// should have a function to read from DB or persistence file
	public String getTaxamoAuthToken()
	{
		return this.taxamoAuthToken ;
	}
	public void setTaxamoAuthToken(String txat) {
		this.taxamoAuthToken = txat;
	}

	public String authenticationURL =  "This value is the Auth URL for Vertex Solutions";
	public String getTaxAuthURL()
	{
		return this.authenticationURL ;
	}
	public void setTaxAuthURL(String auth) {
		this.authenticationURL = auth;
	}
}
