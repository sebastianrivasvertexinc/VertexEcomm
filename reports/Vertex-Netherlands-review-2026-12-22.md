# Netherlands e-invoicing review, 22 December 2026

This follow-up supersedes the Dutch routing finding in the [receiver audit](Vertex-receiver-audit-2026-12-22.md) for the updated implementation. The earlier workflow exports describe the pre-fix options.

## Follow-up on TEST delivery

Both checkout payment cases reached TRANSMITTED after correcting the End2End sender and buyer routing aliases. See the [portal diagnosis, corrected messages and receipts](Vertex-NL-TEST-alias-2026-12-22/README.md). The earlier local examples below predate the TEST alias change.

## Reusing the transmitted TEST values

The End2End profile saves the fields shared by the two returned original invoices under `SUCCESSFUL_TEST_FIELDS.NL.NETHERLANDS_B2G`. The synthetic billing address and name are in `CHECKOUT_TEST_DEFAULTS.NL`. Checkout uses the authority reference `AUTH-DEPT-123` independently of any purchase order.

1. Open the Netherlands merchant's e-invoicing settings. **Fill in blanks** loads the TEST sender and seller endpoint. For a different saved endpoint, clear both the scheme and ID before filling. Review and save the settings. The seller's VAT ID remains in Store Details.
2. With Vertex TEST enabled for checkout and Dutch billing and delivery, select **Government purchase** and **Fill blank test buyer fields**. The button preserves populated fields. If identifiers conflict, clear the buyer VAT, endpoint scheme and endpoint ID first.
3. Select the payment at checkout. No previous order number, card details or transfer account are copied from the receipts. The sample UBL, payment and optional PO controls remain separate.

The offline regression run passed 511 tests across 12 suites, including checkout XML for six payment methods and sample XML for both UBL versions. The 40 core XML tests also passed on rerun with the End2End profile loaded from the project root. Local JavaScript checks used simulated forms. This follow-up involved no new submission or deployment.

## Routing

- **B2G** uses `GENERIC_PEPPOL_UBL_NL_1p0p0` for the domestic public authority option. See the [Vertex receiver table](https://developer.vertexinc.com/einvoicing/docs/netherlands-receiver).
- **B2B** has no receiver listed in that table or in the [format matrix](https://developer.vertexinc.com/einvoicing/docs/vrbl-formats). The [Dutch overview](https://developer.vertexinc.com/einvoicing/docs/netherlands-overview) discusses voluntary business invoicing. It does not supply a Vertex B2B key. Business purchases can continue without a Dutch e-invoice. Existing `NL_B2B_PROFILE_SANDBOX:` references remain readable for status and history.

## XML and checkout

The [Dutch examples](https://developer.vertexinc.com/einvoicing/docs/netherlands-examples) use `urn:vertexinc:vrbl:billing:1` for both VRBL IDs. The checkout sale uses invoice code `380`. Vertex illustrates `381` for a credit note. This checkout does not issue credit notes.

The [country rules](https://developer.vertexinc.com/einvoicing/docs/netherlands-rules) require party addresses with street, city and postal code. Both parties need a registration name and legal ID. The profile also requires VAT IDs, endpoints and an authority buyer reference. Checkout uses the physical-origin merchant and the billing authority. The invoice carries an order reference. The example has no tax representative or line-level order reference.

The implementation supports KVK (`0106`, eight digits) and OIN (`0190`, twenty digits) as endpoints that identify the legal registration directly. For Dutch VAT endpoints (`9944`), the profile pairs each VAT ID with a separate configured KVK or OIN. This follows the [seller](https://developer.vertexinc.com/einvoicing/docs/netherlands-sellers-legal-entity) and [buyer](https://developer.vertexinc.com/einvoicing/docs/netherlands-buyers-legal-entity) rules even where example values resemble VAT numbers. These are the schemes supported by this checkout. Peppol lists additional schemes.

### Sandbox version and payment choices

The Netherlands sandbox inputs choose the VRBL document's `cbc:UBLVersionID` for both Download and Send. UBL 2.1 is the default. UBL 2.4 exercises the same XML content with the 2.4 declaration. Neither selection changes the receiver, CustomizationID or ProfileID. [Vertex describes UBL 2.4 mapping](https://developer.vertexinc.com/einvoicing/docs/vrbl-formats) and the [Dutch Peppol destination uses BIS Billing 3.0 based on UBL 2.1](https://developer.vertexinc.com/einvoicing/docs/netherlands-overview). Vertex controls the final transformation. Its documentation does not promise a destination version override.

| [Dutch payment method](https://developer.vertexinc.com/einvoicing/docs/netherlands-payment-means) | XML in the test invoice |
| --- | --- |
| Standing agreement (57) | Payment terms already agreed by both parties |
| Credit or debit card (48) | Synthetic card ending and network |
| Credit transfer (30) or SEPA credit transfer (58) | Synthetic payee IBAN |
| Direct debit (49) or SEPA direct debit (59) | Synthetic mandate, payer IBAN and creditor identifier |
| Cash (10) | Unavailable under the Dutch rules. The server rejects it. |

A [standing agreement](https://docs.peppol.eu/poac/eu/pint-eu/trn-invoice/codelist/UNCL4461/) describes an existing payment arrangement. The optional PO number goes in `cac:OrderReference/cbc:ID` independently of the method. The authority buyer reference is still required. The test fields do not override checkout orders.

The default sandbox example uses payment code 57 and UBL 2.1. The synthetic example uses EUR 100.00 plus EUR 21.00 VAT. Checkout uses its actual calculated amounts. The Dutch XML omits Italian routing fields, placeholder banking details and the unrelated regional code.

### Checkout payment mapping

Checkout reads the order's payment type. It does not use the sample version, payment or PO fields. The Dutch invoice uses UBL 2.1 and retains the public authority's buyer reference. The order retains its actual payment method.

| Customer selection | Invoice payment code | Checkout details |
| --- | --- | --- |
| Credit card | 48 | No card number, CVC or synthetic card data is copied into the XML. |
| Direct bank transfer | 30 | The seller's checkout IBAN must pass a format and checksum check. No example bank account is substituted. |
| Money order, cash on delivery, invoice or PayPal | 57 | This test app assumes an existing PO arrangement. It generates `TEST-NL-PO-<order ID>` as the order reference, stable across retries. |

The code 57 mapping is a test convention for this app. Vertex does not list cash, money order or PayPal as Dutch payment means. The generated PO is synthetic and does not identify a real purchase order from an authority. Missing and unsupported payment types fail Dutch government invoice validation. This mapping only applies to payment methods offered by the store and does not add new payment providers.

The [six checkout XML examples](Vertex-Netherlands-checkout-payments.zip) were generated locally using the checkout renderer with synthetic orders and a test IBAN. Each passed the OASIS UBL 2.1 invoice schema. During this check, the separate sandbox settings were UBL 2.4, payment code 59 and PO `EXAMPLE-ONLY`. None of these values overrode the checkout selection.

## Verification and limits

[Generated XML](Vertex-Netherlands-B2G-example.xml) uses a synthetic merchant, test sender and illustrative legal registrations. The configured account sender remains separate from the VAT endpoint. Confirm the onboarded TEST sender, endpoints, registrations and payment arrangement before use. The sandbox submission guard still matches sender, receiver, VAT IDs and endpoints against the selected TEST account.

Local regression tests parsed the example and intercepted checkout XML. They checked routing, buyer eligibility, legal IDs, addresses, payment, totals and historical references. All [12 generated examples](Vertex-Netherlands-UBL-examples.zip) passed the matching OASIS UBL 2.1 or 2.4 invoice XSD using a local Java validator. The regression tests mock the Vertex client and status results. No response from Vertex was used as evidence of acceptance. Those checks do not certify Vertex extension rules, Peppol Schematron or network registration. That initial local verification did not submit invoices. The subsequent sandbox runs are recorded above.
