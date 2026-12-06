# Screenshots to capture

Run the app with demo data (see the root README), then save PNGs in this folder with these names.
Use the English UI, a 1440x900 window, and the user named in brackets.

| File | Screen | Notes |
|---|---|---|
| `dashboard.png` | Dashboard (`/dashboard`, the landing page after sign-in) | KPI tiles, supplier table sorted by on-time rate, bar chart; default 90-day range [buyer1] |
| `po-list.png` | Purchase orders list (`/purchasing/orders`) | Shows one PO in each status [buyer1] |
| `po-detail-approved.png` | PO detail of an APPROVED / PARTIALLY_RECEIVED order, with the EDI section | Shows the generated 850 [approver1] |
| `po-approval.png` | PO detail of the SUBMITTED order, approve/reject controls | Also try approving as buyer1 to show the 403 [approver1] |
| `receipt-new.png` | New goods receipt (`/receiving/receipts/new`) | Per-line received vs. ordered quantity [buyer1] |
| `invoice-list.png` | Invoice list (`/invoices`) | MATCHED and ON_HOLD rows [buyer2] |
| `invoice-on-hold.png` | Invoice detail with the price-variance hold reasons | Release / reject controls visible [approver1] |
| `edi-messages.png` | EDI message list (`/edi/messages`) | Download link for the raw X12 [buyer1] |
| `language-switch.png` | Any screen in Japanese | Shows the bilingual UI |
| `shipment-list.png` | Shipment list (`/shipping/shipments`) | The seeded CONFIRMED shipment; supplier portal banner [supplier1] |
| `shipment-new.png` | New shipment (`/shipping/shipments/new?poNo=...`) | Master pallet with two mixed cartons, left-to-ship column [supplier1] |
| `shipment-detail.png` | Shipment detail (`/shipping/shipments/{id}`) | Package tree, print counts, print/reissue links, history with LabelReissued [supplier1] |
| `shipping-label.png` | A 4x6 label PDF (Print label) | Code128 barcode of the package no. [supplier1] |
