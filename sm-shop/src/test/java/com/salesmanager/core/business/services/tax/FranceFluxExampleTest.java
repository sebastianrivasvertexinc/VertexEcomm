package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.hc.client5.http.classic.HttpClient;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FranceFluxExampleTest {
    @ParameterizedTest
    @EnumSource(value = Route.class, names = {"FRANCE_PEPPOL", "FRANCE_B2G"})
    void renderShopExamplesWithoutTransport(Route route) throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var sandbox = new VertexFranceSandbox(documents, client, SuccessfulSandboxFields.profilePath());
        var seller = new MerchantStore(1, "FR_TEST", "Test Seller");
        var country = new Country();
        country.setIsoCode("FR");
        seller.setCountry(country);
        seller.setVatNumber(HardcodedValueFetcher.configuredSellerVat("FR"));
        seller.setStoreaddress("1 Rue Test");
        seller.setStorepostalcode("75001");
        seller.setStorecity("Paris");
        seller.setStorephone("+33123456789");
        seller.setStoreEmailAddress("seller@example.test");
        var config = new TaxConfiguration();
        config.setPeppolCheckoutPayeeIban(HardcodedValueFetcher.checkoutTestValue("FR", "PayeeIban"));
        config.setFranceB2gPayeeBic(HardcodedValueFetcher.checkoutTestValue("FR", "PayeeBic"));
        assertEquals("", HardcodedValueFetcher.getHardcodedValue("FR", "Sender"));
        var xml = sandbox.renderStoreSample(route, seller, config, null, null, null);
        verifyNoInteractions(documents, client);
        var invoice = InvoiceRestCall.parse(xml);
        FranceFlux.validate(invoice, route);
        String receiver = route.authority() ? "GENERIC_PPF_B2G_COMPLIANCE_FR_1p0" : "GENERIC_PPF_B2B_COMPLIANCE_FR_1p0";
        assertEquals(receiver, invoice.getElementsByTagNameNS(SandboxStoreInvoice.VRBL, "Receiver").item(0).getTextContent());
        assertEquals("VERTEX_PROD_SALES_COR_A_UNIT1", invoice.getElementsByTagNameNS(SandboxStoreInvoice.VRBL, "Sender").item(0).getTextContent());
        var supplier = SandboxStoreInvoice.at(invoice, "AccountingSupplierParty/Party");
        var buyer = SandboxStoreInvoice.at(invoice, "AccountingCustomerParty/Party");
        assertEquals("111111155", SandboxStoreInvoice.at(supplier, "EndpointID").getTextContent());
        assertEquals(route.authority() ? "111111151_11111115100010" : "111111151", SandboxStoreInvoice.at(buyer, "EndpointID").getTextContent());
        assertEquals("FR58111111155", SandboxStoreInvoice.at(supplier, "PartyTaxScheme/CompanyID").getTextContent());
        assertEquals("111111151", SandboxStoreInvoice.at(buyer, "PartyLegalEntity/CompanyID").getTextContent());
        assertEquals(route.authority() ? "58" : "10", SandboxStoreInvoice.at(invoice, "PaymentMeans/PaymentMeansCode").getTextContent());
        assertEquals(1, invoice.getElementsByTagNameNS(SandboxStoreInvoice.CAC, "TaxTotal").getLength());
        assertEquals("C62", SandboxStoreInvoice.at(invoice, "InvoiceLine/InvoicedQuantity").getAttribute("unitCode"));
        assertEquals("12.00", SandboxStoreInvoice.at(invoice, "LegalMonetaryTotal/PayableAmount").getTextContent());
        if (route.authority()) {
            assertFalse(FranceFlux.endpoint("0225", "111111151", true));
            assertTrue(FranceFlux.sellerEndpoint("0225", "111111155"));
            var xmlWithDefaults = sandbox.renderStoreSample(route, seller, null, null, null, null);
            var defaults = InvoiceRestCall.parse(xmlWithDefaults);
            assertEquals("58", SandboxStoreInvoice.at(defaults, "PaymentMeans/PaymentMeansCode").getTextContent());
            assertEquals("PSSTFRPP", SandboxStoreInvoice.at(defaults,
                    "PaymentMeans/PayeeFinancialAccount/FinancialInstitutionBranch/ID").getTextContent());
            assertEquals("11111115500011", SandboxStoreInvoice.at(supplier, "PartyIdentification/ID").getTextContent());
            assertEquals("11111115100010", SandboxStoreInvoice.at(buyer, "PartyIdentification/ID").getTextContent());
            assertEquals(0, buyer.getElementsByTagNameNS(SandboxStoreInvoice.CAC, "PartyTaxScheme").getLength());
            assertEquals(config.getFranceB2gPayeeBic(),
                    SandboxStoreInvoice.at(invoice, "PaymentMeans/PayeeFinancialAccount/FinancialInstitutionBranch/ID").getTextContent());
        }
        var alternate = new TaxConfiguration();
        alternate.setEinvoicingSandboxInputs(java.util.Map.of("country", "FR", SandboxProfiles.SELLER, "SALES",
                SandboxProfiles.BUYER, "SALES"));
        var changed = InvoiceRestCall.parse(sandbox.renderStoreSample(route, seller, alternate, null, null, null));
        assertEquals("111111155", SandboxStoreInvoice.at(changed, "AccountingSupplierParty/Party/EndpointID").getTextContent());
        assertEquals("200000008_20000000800017", SandboxStoreInvoice.at(changed, "AccountingCustomerParty/Party/EndpointID").getTextContent());
        verifyNoInteractions(documents, client);
        var directory = Files.createDirectories(Path.of("target", "france-flux-examples"));
        Files.write(directory.resolve(route.authority() ? "b2g.xml" : "b2b.xml"), xml);
    }
}
