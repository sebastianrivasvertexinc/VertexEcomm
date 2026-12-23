# Netherlands B2G TEST routing verification, December 22, 2026 (New York)

## Portal diagnosis

Both original invoices passed validation and conversion to `XML_UBL_BIS3_3p0_INVOIC`. The TEST monitor showed **Unknown sender (260)** at forwarding. The reported detail was `Alias '9944:NL856611190B01' not configured for sender.` The message API only exposed `TRANSIENT_ERROR`.

| Payment | Original portal record | Replacement portal record | Vertex TEST result |
| --- | --- | --- | --- |
| Money order | [45a78ffe](https://app.test.ecosio.com/monitor/messages/45a78ffe-fe64-11f1-bb49-71a08f4d1fd9) | [94656450](https://app.test.ecosio.com/monitor/messages/94656450-fe69-11f1-a0b6-fd91efc2576f) | [TRANSMITTED](MONEYORDER-followup-status.json) |
| Credit card | [45f38db2](https://app.test.ecosio.com/monitor/messages/45f38db2-fe64-11f1-a0b6-e5bcf115156a) | [94b336f1](https://app.test.ecosio.com/monitor/messages/94b336f1-fe69-11f1-9124-036b2f9ca54d) | [TRANSMITTED](CREDITCARD-followup-status.json) |

## Correction

The Netherlands profile for Vertex Inc - End2End uses the account's registered TEST aliases `9930:VERTEX_PROD_END2END_COR_A_UNIT1` and `9930:VERTEX_PROD_SALES_COR_A_UNIT1`. The portal identified the Peppol T-SML partner as `9998:vx_generic_id`. These are account-specific test values. Do not copy them to a production configuration or interpret 9930 as a Dutch VAT scheme. The sender name contains PROD, but the HTTP log records the actual TEST-only host.

The XML keeps VAT numbers in PartyTaxScheme and KVK/OIN in PartyLegalEntity. Existing TEST defaults that used the two VAT numbers as endpoints are resolved to the configured aliases during rendering. The endpoint and legal identity checks still require the correct party and VAT. No merchant registration or portal settings were changed.

## Verification

The checkout service ran with synthetic orders, a synthetic merchant and synthetic tax calculations. It submitted two new invoices to Vertex TEST. No storefront payment, live submission or replay of an original message was made. The portal's non-blocking validation warning UBL-CR-006 concerned IssueTime. Both API statuses reached TRANSMITTED and both returned document archives contain acknowledgements. These results demonstrate sandbox transmission only.

| Payment | Invoice | Code | PO | Returned XML |
| --- | --- | --- | --- | --- |
| Money order | NL-B2G-c42rbu-v6s | 57 | TEST-NL-PO-34172781613156 | [Original](MONEYORDER-original.xml) - [Final](MONEYORDER-final.xml) - [Receipt](MONEYORDER-ack.xml) |
| Credit card | NL-B2G-o7ty9r-jvd | 48 | None | [Original](CREDITCARD-original.xml) - [Final](CREDITCARD-final.xml) - [Receipt](CREDITCARD-ack.xml) |

For both messages the SHA-256 of the outbound XML matched the original retrieved from Vertex. The converted files preserved the invoice number, buyer reference, payment code, PO where present, and EUR 121 total. The numbered files record early polling. The followup files record the terminal results. The original portal extracts contain the displayed message detail and history without account navigation.
