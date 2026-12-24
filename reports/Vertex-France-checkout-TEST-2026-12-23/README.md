# France checkout verification in Vertex TEST

23 December 2026. Each route sent one synthetic EUR 12 invoice with EUR 10 net and EUR 2 VAT. The seller selector was **Prod_Sales** and the buyer selector was **End-2-End Prod**. Both submissions used the Vertex - Sales account and technical sender VERTEX_PROD_SALES_COR_A_UNIT1.

| Route | Synthetic order | Checkout VRBL | TEST status | Last change UTC | Network Monitor |
| --- | --- | --- | --- | --- | --- |
| B2B | 912237351 | [FR-B2B-000f34-euf](B2B.xml) | [TRANSMITTED](B2B-status.json) | 17:42:30 | [ec12fa99-fef7-11f1-89a9-d193f8f4fd6f](https://app.test.ecosio.com/monitor/messages/ec12fa99-fef7-11f1-89a9-d193f8f4fd6f) |
| B2G | 912237352 | [FR-B2G-000f34-eug](B2G.xml) | [TRANSMITTED](B2G-status.json) | 17:46:46 | [f2ead802-fef7-11f1-bbd3-c72d2a632268](https://app.test.ecosio.com/monitor/messages/f2ead802-fef7-11f1-bbd3-c72d2a632268) |

The checkout runner passed the profile selections through the admin save controller, serialized and reloaded the settings, used the checkout buyer presets and ran the order service invoice workflow. The merchant, order storage, product lookup, tax calculation and B2B VAT verification were simulated. No storefront order, payment or live invoice was created. The shared store settings were unchanged.

The Sales TEST API and document archives provided the results. Network Monitor required a fresh login. The links above open the two message records. For each invoice both archived XML originals matched the submitted VRBL byte for byte. The transport receipts also matched the corresponding API acknowledgements. No signature verification was performed.

* **B2B** - The [AS4 receipt](B2B-ack.xml) and positive forwarding history confirm transport. The [converted UBL](B2B-final.xml) uses 0225 addresses 111111155 and 111111151, payment code 10 and profile B1. The [submitted status](B2B-200Submitted.xml) records 200 Déposée and the [PPF response](B2B-TAack.xml) records 250.
* **B2G** - The [AS2 receipt](B2G-ack.mime) reports processed. The [converted UBL](B2G-final.xml) uses 0225 addresses 111111155 and 111111151_11111115100010, payment code 58 and profile B1. The [submitted status](B2G-200Submitted.xml) records 200 Déposée and the [PPF response](B2G-TAack.xml) records 250.

These results confirm TEST transmission and filing. Sales subsequently received the [B2B buyer approval](#b2b-approval-received-by-sales). B2G approval and payment remain unverified.

## B2G destination check

Rechecked via the Vertex Sales TEST API and archives on 2026-12-24 at 02:49 UTC. **CPRO Demo acknowledged receipt of FR-B2G-000f34-eug.** The records do not establish delivery to the French government's Chorus Pro qualification environment or to a public buyer.

* The [outbound message](B2G-status.json) remained `TRANSMITTED` with transaction ID `dummyId`. The [AS2 receipt](B2G-ack.mime) identifies the final recipient as `as2_a_testfirma`. Neither record identifies a government endpoint.
* The [separate inbound message](B2G-202-status.json) logged code 202 on December 23 at 17:40:38 UTC. The [original CDAR](B2G-202-CDAR.xml) names `CPRO Demo` (ID `9999`) as sender and issuer and explicitly references the invoice number. The [converted response](B2G-202-ApplicationResponse.xml) carries `VRBL:FR:202`. The API's `PROCESSING` status belongs to that inbound message.
* The search covered all 674 records available in the Sales TEST message list. No matching 203 (made available) or 205 (approved) appeared. [Vertex defines 202 as platform receipt](https://developer.vertexinc.com/einvoicing/docs/france-cii-cdar-d22b-response-code).

To establish the destination independently, obtain the TEST routing mapping for `as2_a_testfirma` and `CPRO Demo` from Vertex or a matching deposit record from Chorus Pro qualification.

## B2B buyer lifecycle check

The Sales TEST platform reported that invoice `FR-B2B-000f34-euf` was **made available to the buyer (203)**. Before the 205 submission, no buyer-issued lifecycle response appeared in the [message list check](B2B-lifecycle-check.json).

| Code | Sales TEST received (UTC, 2026-12-23) | Original | Converted |
| --- | --- | --- | --- |
| 202 Received by the platform | [17:40:26.204](B2B-202-status.json) | [CDAR](B2B-202-CDAR.xml) | [VRBL](B2B-202-ApplicationResponse.xml) |
| 203 Made available | [17:40:26.426](B2B-203-status.json) | [CDAR](B2B-203-CDAR.xml) | [VRBL](B2B-203-ApplicationResponse.xml) |

Both CDARs reference the exact invoice and identify the issuer with role `WK`. Test Buyer (`111111151`, role `BY`) appears as a recipient. Both converted responses name the sender `PA`. [Vertex classifies 202 and 203 as platform-generated codes](https://developer.vertexinc.com/einvoicing/docs/france-cii-cdar-d22b-response-code). The archived responses establish availability only. They do not show the buyer opening, approving or paying the invoice.

The [outgoing invoice](B2B-status.json) remained `TRANSMITTED`. The two inbound messages had API status `PROCESSING` with no reported errors. The search covered the available Sales TEST message metadata using invoice, order, UUID and transport references, followed by validation of the matching archived XML. The check did not consume messages or resubmit the invoice.


## End-2-End TEST purchase and approval readiness

The [End-2-End API record](B2B-purchase-status.json) identifies purchase message `ed9a5e2f-fef7-11f1-9cbe-97e174898fd0` as `TRANSMITTED` to Vertex PROD End2End Corporation A Unit 1 on 2026-12-23 at 18:00:42 UTC. Both the [original UBL](B2B-purchase-UBL.xml) and [inbound VRBL](B2B-purchase-VRBL.xml) identify invoice `FR-B2B-000f34-euf` dated 2026-12-23, type 380, payable EUR 12.00, from seller `0225:111111155` to buyer `0225:111111151`. The archived [202](B2B-purchase-202.xml) and [203](B2B-purchase-203.xml) match the Sales copies on response ID, invoice reference, status code and description.

On 2026-12-24 at 03:06 UTC, the available TEST lists showed no matching approval across 609 End-2-End and 674 Sales records. No earlier outbound lifecycle message was identifiable by document type between this buyer unit and the France gateway in the available list. These checks do not establish tenant-level sending permissions.

The [205 draft](B2B-205-draft.xml) uses the configured End-2-End sender `VERTEX_PROD_END2END_COR_A_UNIT1`, the [French B2B lifecycle route](https://developer.vertexinc.com/einvoicing/docs/france-cii-cdar-d22b-routing-details-1) `GENERIC_PPF_B2B_COMPLIANCE_FR_1p0` and [approval code 205](https://developer.vertexinc.com/einvoicing/docs/france-cii-cdar-d22b-response-code). Local XML checks covered the route, parties, roles, invoice number, issue date, type and original issuer. At the time of this check the draft was unsent and had not undergone Vertex validation.

## B2B approval received by Sales

On 2026-12-24 UTC, End-2-End sent [one 205 Approved response](B2B-205-submission.json) for `FR-B2B-000f34-euf` in TEST. The [submitted VRBL](B2B-205-End2End-VRBL.xml) matched the prepared draft byte for byte. The response ID was `FR-B2B-000f34-euf_205_20261224030633#380_20261223`.

| Account | Message ID | API evidence |
| --- | --- | --- |
| End-2-End | [aea02e7d-ff47-11f1-89a9-153d4486e290](B2B-205-End2End-status.json) | TRANSMITTED at 03:11:18 UTC with a [positive receipt](B2B-205-End2End-ack.xml) |
| Sales | [aff7ced9-ff47-11f1-9fb2-7b8b888a7a0a](B2B-205-Sales-status.json) | Received at 03:11:23 UTC. History records code 205. The inbound message was PROCESSING with no reported error. |

The [outgoing CDAR](B2B-205-End2End-CDAR.xml) and [incoming CDAR](B2B-205-Sales-CDAR.xml) identify buyer `111111151` (BY) as issuer and seller `111111155` (SE) as recipient. The [Sales VRBL](B2B-205-Sales-VRBL.xml) carries `VRBL:FR:205` for the same invoice. It retains the buyer's `0002` party ID and omits the sender endpoint. The incoming CDAR includes the buyer's `0225` address. This confirms receipt of the TEST approval. Downstream processing and payment remain unverified.
