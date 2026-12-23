# Netherlands B2G browser checkout verification

The app was rebuilt on December 22, 2026, New York time. The main local deployment on port 8080 served the updated checkout script. Both browser orders ran on a separate loopback deployment at port 8081 with an isolated copy of the demo database. The original physical origin setting was left unchanged. These order numbers belong to that test copy. The Vertex TEST receipts use UTC on December 23.

## Browser actions

I used the default store's Vintage laptop bag (NK124), selected the Netherlands, chose Government purchase, and clicked **Fill blank test buyer fields** for each order. The form filled Example public authority, its billing address, the verified VAT ID, the endpoint and AUTH-DEPT-123. I also clicked **Fill in blanks** in the Netherlands admin screen and checked the [seller fields](Admin-fill.txt) without saving any changes. No admin sample was sent.

| Browser order | Payment | XML code | Order reference | TEST result | Evidence |
| --- | --- | --- | --- | --- | --- |
| 8551 | Money order | 57 | TEST-NL-PO-8551 | [TRANSMITTED](MONEYORDER-status.json) | [Browser](MONEYORDER-browser.png) / [Checkout XML](MONEYORDER.xml) / [Converted XML](MONEYORDER-final.xml) |
| 8601 | Offline test card | 48 | None | [TRANSMITTED](CREDITCARD-status.json) | [Browser](CREDITCARD-browser.png) / [Checkout XML](CREDITCARD.xml) / [Converted XML](CREDITCARD-final.xml) |

The checkout VRBL XML in each row matches the original returned by Vertex byte for byte. Each converted invoice retains the payment code, buyer reference, order reference where applicable and EUR 88.29 total. The ZIP files ending in -documents.zip are the original Vertex TEST responses. The browser text files are filtered accessibility snapshots. The HTTP log records the read-only retrievals.

## Test boundaries

- The normal storefront offered Money order only. The isolated card run added an offline test method in the temporary WAR. It used the existing credit card form, recorded CREDITCARD and made no authorization, capture or payment transaction. Neither checkout XML contains a card number or CVV.
- Only the test copy routed HQ to NL_EINV_TEST. It used a Taxamo test token, disabled the legacy invoice endpoint and restricted O Series calls to quotations. Vertex e-invoices went to e-invoicing-message-test.vertexcloud.com. No live invoices were sent.
- In the shared card JSP, the rendered CVV pattern was d{3} for Visa. Browser validation flagged the synthetic three-digit entry, while the application's Submit order handler accepted it. This observation is separate from the Vertex transmission result. The storefront source was not edited for this browser test.

