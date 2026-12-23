# Netherlands B2G checkout test, December 22, 2026 (New York)

Two synthetic orders ran through OrderServiceImpl.createCountryProfileInvoice and VertexFranceSandbox.submitCountryProfile against the real Vertex TEST message service. A local Java harness provided the merchant, buyer, order and tax calculation. It bypassed the storefront and payment gateways. No production submission, card charge or resubmission occurred.

| Method | Invoice | Payment code | PO | Vertex TEST message ID |
| --- | --- | --- | --- | --- |
| Money order | NL-B2G-50l7n7-ibu | 57 | TEST-NL-PO-14151724211082 | 45a78ffe-fe64-11f1-bb49-71a08f4d1fd9 |
| Credit card | NL-B2G-dh1lmo-fbt | 48 | None | 45f38db2-fe64-11f1-a0b6-e5bcf115156a |

Both EUR 121.00 invoices used UBL 2.1 and the Dutch B2G receiver GENERIC_PEPPOL_UBL_NL_1p0p0. The configured sender name includes PROD. The actual destination was https://e-invoicing-message-test.vertexcloud.com/api/v1/messages for both requests.

## Results

Vertex returned HTTP 200 with message IDs and initially reported PROCESSING. Both then showed TRANSIENT_ERROR, still present at the recheck on 2026-12-23 00:05 UTC. Vertex identified XML_UBL_BIS3_3p0_INVOIC. The API supplied no error detail, history or acknowledgement. The archive endpoint returned HTTP 409 and the message body endpoint returned HTTP 404, both with code 364. Delivery and the cause of the error remain unconfirmed.

## Files

- MONEYORDER.xml and CREDITCARD.xml contain the exact XML decoded from the outbound POST bodies before transmission. Vertex's final documents were unavailable.
- The submission JSON files are the HTTP response bodies. Numbered status files are successive detail lookups. The recheck files contain the latest status, details and archive response.
- http.txt records request methods, TEST URLs, UTC timestamps, HTTP codes and response filenames. Authentication data and headers are excluded.

