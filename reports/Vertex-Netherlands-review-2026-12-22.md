# Netherlands e-invoicing review, 22 December 2026

This follow-up supersedes the Dutch routing finding in the [receiver audit](Vertex-receiver-audit-2026-12-22.md) for the updated implementation. The earlier workflow exports describe the pre-fix options.

## Routing

- **B2G** uses `GENERIC_PEPPOL_UBL_NL_1p0p0` for the domestic public authority option. See the [Vertex receiver table](https://developer.vertexinc.com/einvoicing/docs/netherlands-receiver).
- **B2B** has no receiver listed in that table or in the [format matrix](https://developer.vertexinc.com/einvoicing/docs/vrbl-formats). The [Dutch overview](https://developer.vertexinc.com/einvoicing/docs/netherlands-overview) discusses voluntary business invoicing. It does not supply a Vertex B2B key. Business purchases can continue without a Dutch e-invoice. Existing `NL_B2B_PROFILE_SANDBOX:` references remain readable for status and history.

## XML and checkout

The [Dutch examples](https://developer.vertexinc.com/einvoicing/docs/netherlands-examples) use `urn:vertexinc:vrbl:billing:1` for both VRBL IDs. The checkout sale uses invoice code `380`. Vertex illustrates `381` for a credit note. This checkout does not issue credit notes.

The [country rules](https://developer.vertexinc.com/einvoicing/docs/netherlands-rules) require party addresses with street, city and postal code. Both parties need a registration name and legal ID. The profile also requires VAT IDs, endpoints and an authority buyer reference. Checkout uses the physical-origin merchant and the billing authority. The invoice carries an order reference. The example has no tax representative or line-level order reference.

The implementation supports KVK (`0106`, eight digits) and OIN (`0190`, twenty digits) as endpoints that identify the legal registration directly. For Dutch VAT endpoints (`9944`), the profile pairs each VAT ID with a separate configured KVK or OIN. This follows the [seller](https://developer.vertexinc.com/einvoicing/docs/netherlands-sellers-legal-entity) and [buyer](https://developer.vertexinc.com/einvoicing/docs/netherlands-buyers-legal-entity) rules even where example values resemble VAT numbers. These are the schemes supported by this checkout. Peppol lists additional schemes.

The example and TEST checkout assume [payment code 57](https://developer.vertexinc.com/einvoicing/docs/netherlands-payment-means) for a standing agreement. There is no transfer account. The synthetic example uses EUR 100.00 plus EUR 21.00 VAT. Checkout uses its actual calculated amounts. The Dutch XML omits Italian routing fields, placeholder banking details and the unrelated regional code.

## Verification and limits

[Generated XML](Vertex-Netherlands-B2G-example.xml) uses a synthetic merchant, test sender and illustrative legal registrations. The configured account sender remains separate from the VAT endpoint. Confirm the onboarded TEST sender, endpoints, registrations and payment arrangement before use. The sandbox submission guard still matches sender, receiver, VAT IDs and endpoints against the selected TEST account.

Local regression tests parsed the example and intercepted checkout XML. They checked routing, buyer eligibility, legal IDs, addresses, payment, totals and historical references. The saved example passed local UBL 2.1 and 2.4 invoice schema checks. Those checks do not certify Vertex extension rules, Peppol Schematron or network registration. No invoice was sent to Vertex.
