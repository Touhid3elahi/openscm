import assert from "node:assert/strict";
import { test } from "node:test";
import {
  fetchAuditLogs,
  fetchBillingProgress,
  fetchEdiMessageDetail,
  fetchEdiMessageRaw,
  fetchEdiMessages,
  fetchExpectedReceipt,
  fetchExpectedReceipts,
  fetchGoodsReceipts,
  fetchInvoice,
  fetchInvoices,
  fetchItems,
  fetchPlants,
  fetchPurchaseOrder,
  fetchPurchaseOrders,
  fetchReceiptProgress,
  fetchReportSummary,
  fetchLabelPdf,
  fetchShipment,
  fetchShipments,
  fetchShippableOrder,
  fetchSupplierReport,
  fetchSuppliers,
} from "../src/lib/api.ts";

test("loads invoices, invoice detail with match lines, and billing progress", async (t) => {
  const invoice = {
    id: 7,
    invoiceNo: "INV-001",
    supplierCode: "SUP001",
    poNo: "PO-2026-000001",
    invoiceDate: "2026-11-21",
    currency: "JPY",
    totalAmount: 1000,
    status: "ON_HOLD",
    matchedAt: "2026-11-21T00:00:00",
    approvedBy: null,
    approvedAt: null,
    releaseComment: null,
    rejectedBy: null,
    rejectedAt: null,
    rejectComment: null,
    createdBy: "buyer1",
    createdAt: "2026-11-21T00:00:00",
    version: 1,
    source: "MANUAL",
    ediMessageId: null,
  };
  const detail = {
    ...invoice,
    lines: [{ id: 1, invoiceId: 7, poLineNo: 1, itemCode: "ITM001", quantity: 10, unitPrice: 100, amount: 1000 }],
    match: {
      matched: false,
      lines: [{
        poLineNo: 1,
        itemCode: "ITM001",
        orderedQty: 10,
        receivedQty: 4,
        invoicedQty: 10,
        poUnitPrice: 100,
        invoiceUnitPrice: 100,
        reasons: ["QTY_EXCEEDS_RECEIVED"],
      }],
    },
  };
  const page = { content: [invoice], page: 0, size: 20, totalElements: 1, totalPages: 1 };
  const urls = [];
  const fetchMock = t.mock.method(globalThis, "fetch", async (url) => {
    urls.push(String(url));
    return Response.json(page);
  });
  assert.deepEqual(await fetchInvoices({ poNo: "PO-2026-000001", status: "ON_HOLD", size: 20 }), page);
  assert.ok(urls[0].includes("/api/invoices?"));
  assert.ok(urls[0].includes("poNo=PO-2026-000001"));
  assert.ok(urls[0].includes("status=ON_HOLD"));

  fetchMock.mock.mockImplementation(async () => Response.json(detail));
  assert.deepEqual(await fetchInvoice("7"), detail);

  fetchMock.mock.mockImplementation(async () => new Response("", { status: 404 }));
  assert.equal(await fetchInvoice("999"), "not_found");
  assert.equal(await fetchBillingProgress("PO-2026-999999"), "not_found");

  const billing = {
    poNo: "PO-2026-000001",
    status: "PARTIALLY_RECEIVED",
    supplierCode: "SUP001",
    currency: "JPY",
    lines: [{
      poLineNo: 1,
      itemCode: "ITM001",
      orderedQty: 10,
      receivedQty: 4,
      invoicedQty: 0,
      billableQty: 4,
      poUnitPrice: 100,
    }],
  };
  fetchMock.mock.mockImplementation(async () => Response.json(billing));
  assert.deepEqual(await fetchBillingProgress("PO-2026-000001"), billing);

  t.mock.method(console, "error", () => {});
  fetchMock.mock.mockImplementation(async () => Response.json({
    ...detail,
    match: { matched: false, lines: [{ ...detail.match.lines[0], reasons: ["UNKNOWN"] }] },
  }));
  assert.equal(await fetchInvoice("7"), null);
});

test("loads goods receipts by PO number and receipt progress", async (t) => {
  const receipt = {
    id: 1,
    grNo: "GR-20261120-0001",
    poNo: "PO-2026-000001",
    receivedDate: "2026-11-20",
    receivedBy: "buyer1",
    remarks: null,
    createdAt: "2026-11-20T00:00:00",
    version: 0,
  };
  const page = { content: [receipt], page: 0, size: 50, totalElements: 1, totalPages: 1 };
  const urls = [];
  const fetchMock = t.mock.method(globalThis, "fetch", async (url) => {
    urls.push(String(url));
    return Response.json(page);
  });
  assert.deepEqual(await fetchGoodsReceipts({ poNo: "PO-2026-000001", size: 50 }), page);
  assert.ok(urls[0].includes("/api/receiving/receipts?"));
  assert.ok(urls[0].includes("poNo=PO-2026-000001"));

  const progress = {
    poNo: "PO-2026-000001",
    status: "PARTIALLY_RECEIVED",
    lines: [{ poLineNo: 1, itemCode: "ITM001", orderedQty: 10, receivedQty: 4, remainingQty: 6 }],
  };
  fetchMock.mock.mockImplementation(async () => Response.json(progress));
  assert.deepEqual(await fetchReceiptProgress("PO-2026-000001"), progress);

  fetchMock.mock.mockImplementation(async () => new Response("", { status: 404 }));
  assert.equal(await fetchReceiptProgress("PO-2026-999999"), "not_found");

  fetchMock.mock.mockImplementation(async () => Response.json({ ...progress, status: "UNKNOWN" }));
  t.mock.method(console, "error", () => {});
  assert.equal(await fetchReceiptProgress("PO-2026-000001"), null);
});

test("loads suppliers and preserves an empty result", async (t) => {
  const suppliers = [{
    id: 1,
    supplierCode: "SUP001",
    name: "Demo supplier",
    ediEnabled: true,
    active: true,
    createdAt: "2026-01-01T00:00:00",
  }];
  const fetchMock = t.mock.method(globalThis, "fetch", async () => Response.json(suppliers));
  assert.deepEqual(await fetchSuppliers(), suppliers);

  fetchMock.mock.mockImplementation(async () => Response.json([]));
  assert.deepEqual(await fetchSuppliers(), []);
});

for (const [scenario, response] of [
  ["HTTP failure", () => new Response("Unavailable", { status: 503 })],
  ["invalid JSON", () => new Response("not JSON")],
  ["non-array response", () => Response.json({ suppliers: [] })],
  ["malformed supplier", () => Response.json([{ id: 1, ediEnabled: "yes" }])],
]) {
  test(`reports ${scenario} instead of returning success-shaped data`, async (t) => {
    t.mock.method(globalThis, "fetch", async () => response());
    const errors = t.mock.method(console, "error", () => {});
    assert.equal(await fetchSuppliers(), null);
    assert.equal(errors.mock.callCount(), 1);
    assert.ok(errors.mock.calls[0].arguments[1] instanceof Error);
  });
}

test("reports connection failures", async (t) => {
  const failure = new TypeError("Connection refused");
  t.mock.method(globalThis, "fetch", async () => { throw failure; });
  const errors = t.mock.method(console, "error", () => {});
  assert.equal(await fetchSuppliers(), null);
  assert.equal(errors.mock.callCount(), 1);
  assert.equal(errors.mock.calls[0].arguments[1], failure);
});

test("loads items and passes encoded search query", async (t) => {
  const items = [{
    id: 1,
    itemCode: "ITM001",
    name: "M8 Hex Bolt",
    unitOfMeasure: "PCS",
    packagingType: "SINGLE",
    active: true,
    createdAt: "2026-01-01T00:00:00",
  }];
  const urls = [];
  t.mock.method(globalThis, "fetch", async (url) => {
    urls.push(String(url));
    return Response.json(items);
  });
  assert.deepEqual(await fetchItems("bolt m8"), items);
  assert.ok(urls[0].endsWith("/api/masterdata/items?q=bolt%20m8"));
});

test("loads plants and rejects invalid item packaging type", async (t) => {
  const plants = [{
    id: 1,
    plantCode: "PLT001",
    name: "Kobe Main Plant",
    address: "Kobe, Hyogo",
    active: true,
    createdAt: "2026-01-01T00:00:00",
  }];
  const fetchMock = t.mock.method(globalThis, "fetch", async () => Response.json(plants));
  assert.deepEqual(await fetchPlants(), plants);

  fetchMock.mock.mockImplementation(async () => Response.json([{
    id: 1,
    itemCode: "ITM001",
    name: "Bolt",
    unitOfMeasure: "PCS",
    packagingType: "INVALID",
    active: true,
    createdAt: "2026-01-01T00:00:00",
  }]));
  t.mock.method(console, "error", () => {});
  assert.equal(await fetchItems(), null);
});

test("loads purchase orders with filters and loads detail", async (t) => {
  const po = {
    id: 1,
    poNo: "PO-2026-000001",
    supplierCode: "SUP001",
    plantCode: "PLT001",
    orderDate: "2026-11-16",
    requestedDeliveryDate: null,
    remarks: null,
    status: "DRAFT",
    currency: "JPY",
    totalAmount: 1000,
    version: 0,
    createdBy: "system",
    updatedBy: "system",
    createdAt: "2026-11-16T00:00:00",
    updatedAt: "2026-11-16T00:00:00",
    approvedBy: null,
    approvedAt: null,
    rejectionReason: null,
  };
  const page = { content: [po], page: 0, size: 20, totalElements: 1, totalPages: 1 };
  const urls = [];
  const fetchMock = t.mock.method(globalThis, "fetch", async (url) => {
    urls.push(String(url));
    return Response.json(page);
  });

  assert.deepEqual(await fetchPurchaseOrders({ supplierCode: "SUP001", status: "DRAFT" }), page);
  assert.ok(urls[0].includes("supplierCode=SUP001"));
  assert.ok(urls[0].includes("status=DRAFT"));

  const detail = {
    ...po,
    lines: [{
      id: 1,
      poId: 1,
      lineNo: 1,
      itemCode: "ITM001",
      quantity: 10,
      unitPrice: 100,
      amount: 1000,
      deliveryDate: null,
    }],
  };
  fetchMock.mock.mockImplementation(async () => Response.json(detail));
  assert.deepEqual(await fetchPurchaseOrder("PO-2026-000001"), detail);

  fetchMock.mock.mockImplementation(async () => new Response("", { status: 404 }));
  assert.equal(await fetchPurchaseOrder("PO-2026-999999"), "not_found");
});

test("accepts APPROVED/REJECTED purchase orders with approval fields and rejects missing ones", async (t) => {
  const approved = {
    id: 2,
    poNo: "PO-2026-000002",
    supplierCode: "SUP001",
    plantCode: "PLT001",
    orderDate: "2026-11-16",
    requestedDeliveryDate: null,
    remarks: null,
    status: "APPROVED",
    currency: "JPY",
    totalAmount: 1000,
    version: 2,
    createdBy: "buyer1",
    updatedBy: "approver1",
    createdAt: "2026-11-16T00:00:00",
    updatedAt: "2026-11-16T00:00:00",
    approvedBy: "approver1",
    approvedAt: "2026-11-16T01:00:00",
    rejectionReason: null,
  };
  const approvedPage = { content: [approved], page: 0, size: 20, totalElements: 1, totalPages: 1 };
  const fetchMock = t.mock.method(globalThis, "fetch", async () => Response.json(approvedPage));
  assert.deepEqual(await fetchPurchaseOrders({ status: "APPROVED" }), approvedPage);

  const { approvedBy, ...missingApprovedBy } = approved;
  const invalidPage = { ...approvedPage, content: [missingApprovedBy] };
  fetchMock.mock.mockImplementation(async () => Response.json(invalidPage));
  t.mock.method(console, "error", () => {});
  assert.equal(await fetchPurchaseOrders({ status: "APPROVED" }), null);
});

test("loads audit logs with entityType and entityKey filters", async (t) => {
  const entry = {
    id: 1,
    eventType: "PurchaseOrderCreated",
    entityType: "PURCHASE_ORDER",
    entityId: 1,
    entityKey: "PO-2026-000001",
    actor: "system",
    occurredAt: "2026-11-18T12:00:00Z",
    payload: "{\"poNo\":\"PO-2026-000001\"}",
    createdAt: "2026-11-18T12:00:00",
  };
  const page = { content: [entry], page: 0, size: 50, totalElements: 1, totalPages: 1 };
  const urls = [];
  t.mock.method(globalThis, "fetch", async (url) => {
    urls.push(String(url));
    return Response.json(page);
  });

  assert.deepEqual(
    await fetchAuditLogs({ entityType: "PURCHASE_ORDER", entityKey: "PO-2026-000001", size: 50 }),
    page,
  );
  assert.ok(urls[0].includes("entityType=PURCHASE_ORDER"));
  assert.ok(urls[0].includes("entityKey=PO-2026-000001"));
  assert.ok(urls[0].includes("size=50"));
});

test("loads EDI messages with filters and raw X12 text", async (t) => {
  const message = {
    id: 5,
    direction: "OUT",
    transactionSet: "850",
    poNo: "PO-2026-000001",
    controlNumber: "000000001",
    status: "GENERATED",
    createdAt: "2026-11-18T09:30:00",
    shipmentId: null,
    errorText: null,
    invoiceNo: null,
    supplierCode: null,
    invoiceId: null,
    relatedMessageId: null,
  };
  const page = { content: [message], page: 0, size: 20, totalElements: 1, totalPages: 1 };
  const urls = [];
  const fetchMock = t.mock.method(globalThis, "fetch", async (url) => {
    urls.push(String(url));
    return Response.json(page);
  });
  assert.deepEqual(await fetchEdiMessages({ poNo: "PO-2026-000001", type: "850", size: 20 }), page);
  assert.ok(urls[0].includes("/api/edi/messages?"));
  assert.ok(urls[0].includes("poNo=PO-2026-000001"));
  assert.ok(urls[0].includes("type=850"));

  fetchMock.mock.mockImplementation(async () => Response.json({ ...page, content: [{ ...message, status: "LOST" }] }));
  assert.equal(await fetchEdiMessages(), null);

  fetchMock.mock.mockImplementation(async () => new Response("ISA*00*", {
    headers: { "Content-Disposition": "attachment; filename=\"850.x12\"" },
  }));
  assert.deepEqual(await fetchEdiMessageRaw("5"), {
    body: "ISA*00*",
    contentDisposition: "attachment; filename=\"850.x12\"",
  });

  fetchMock.mock.mockImplementation(async () => new Response("", { status: 404 }));
  assert.equal(await fetchEdiMessageRaw("999"), "not_found");
});

test("loads inbound 856 message detail and expected receipts", async (t) => {
  const message = {
    id: 9,
    direction: "IN",
    transactionSet: "856",
    poNo: null,
    controlNumber: null,
    status: "FAILED",
    createdAt: "2026-11-20T10:15:00",
    shipmentId: "SHIP-0001",
    errorText: "SE01 segment count is '9'",
    invoiceNo: null,
    supplierCode: null,
    invoiceId: null,
    relatedMessageId: null,
  };
  const detail = {
    message,
    errors: ["SE01 segment count is '9'"],
    parsed: {
      shipmentId: "SHIP-0001",
      shipDate: "2026-11-20",
      poNo: "PO-2026-000001",
      lines: [{ position: 1, poLineNo: 1, itemCode: "ITM001", shippedQty: 10 }],
    },
    parsedInvoice: null,
    acknowledgment: null,
  };
  const urls = [];
  const fetchMock = t.mock.method(globalThis, "fetch", async (url) => {
    urls.push(String(url));
    return Response.json(detail);
  });
  assert.deepEqual(await fetchEdiMessageDetail("9"), detail);
  assert.ok(urls[0].endsWith("/api/edi/messages/9"));

  fetchMock.mock.mockImplementation(async () => new Response("", { status: 404 }));
  assert.equal(await fetchEdiMessageDetail("999"), "not_found");
  assert.equal(await fetchExpectedReceipt("999"), "not_found");

  const expected = {
    id: 3,
    poNo: "PO-2026-000001",
    shipmentId: "SHIP-0001",
    shipDate: "2026-11-20",
    ediMessageId: 9,
    source: "EDI",
    status: "EXPECTED",
    grNo: null,
    confirmedBy: null,
    confirmedAt: null,
    createdAt: "2026-11-20T10:16:00",
    version: 0,
    lines: [
      {
        id: 1,
        expectedReceiptId: 3,
        asnLineNo: 1,
        poLineNo: 1,
        itemCode: "ITM001",
        shippedQty: 10,
        status: "OK",
        exceptionCode: null,
        exceptionDetail: null,
      },
      {
        id: 2,
        expectedReceiptId: 3,
        asnLineNo: 2,
        poLineNo: 2,
        itemCode: "ITM003",
        shippedQty: 40,
        status: "EXCEPTION",
        exceptionCode: "QTY_EXCEEDS_REMAINING",
        exceptionDetail: "Shipped 40 but only 4 remaining on line 2",
      },
    ],
  };
  fetchMock.mock.mockImplementation(async (url) => {
    urls.push(String(url));
    return Response.json([expected]);
  });
  assert.deepEqual(await fetchExpectedReceipts({ poNo: "PO-2026-000001", status: "EXPECTED" }), [expected]);
  const last = urls[urls.length - 1];
  assert.ok(last.includes("/api/receiving/expected-receipts?"));
  assert.ok(last.includes("poNo=PO-2026-000001"));
  assert.ok(last.includes("status=EXPECTED"));

  fetchMock.mock.mockImplementation(async () => Response.json(expected));
  assert.deepEqual(await fetchExpectedReceipt("3"), expected);

  // portal shipments: no EDI message, source PORTAL; cancelled ones are valid too
  const portal = { ...expected, ediMessageId: null, source: "PORTAL", shipmentId: "SHP-20261206-0001", status: "CANCELLED" };
  fetchMock.mock.mockImplementation(async () => Response.json([portal]));
  assert.deepEqual(await fetchExpectedReceipts({ poNo: "PO-2026-000001" }), [portal]);

  t.mock.method(console, "error", () => {});
  fetchMock.mock.mockImplementation(async () => Response.json([{ ...expected, status: "LOST" }]));
  assert.equal(await fetchExpectedReceipts(), null);
  fetchMock.mock.mockImplementation(async () => Response.json([{ ...expected, source: "FAX" }]));
  assert.equal(await fetchExpectedReceipts(), null);
});

test("loads shipments, shipment detail, shippable order and label PDFs with the demo user header", async (t) => {
  const summary = {
    id: 5,
    shipmentNo: "SHP-20261206-0001",
    supplierCode: "SUP001",
    poNo: "PO-2026-000001",
    shipToPlantCode: "PLT001",
    shipDate: "2026-12-06",
    carrier: "Yamato",
    trackingNo: null,
    eta: null,
    status: "CONFIRMED",
    confirmedBy: "supplier1",
    confirmedAt: "2026-12-06T10:00:00",
    createdAt: "2026-12-06T09:00:00",
    version: 1,
    packageCount: 3,
    totalQty: 210,
  };
  const page = { content: [summary], page: 0, size: 20, totalElements: 1, totalPages: 1 };
  const detail = {
    ...summary,
    cancelledBy: null,
    cancelledAt: null,
    createdBy: "supplier1",
    updatedBy: "supplier1",
    updatedAt: "2026-12-06T10:00:00",
    packages: [
      { id: 1, packageNo: "PKG-00000001", packageType: "MASTER", parentPackageId: null, labelPrintCount: 0, childCount: 1, lines: [] },
      { id: 2, packageNo: "PKG-00000002", packageType: "MIXED", parentPackageId: 1, labelPrintCount: 2, childCount: 0,
        lines: [{ id: 1, packageId: 2, poLineNo: 1, itemCode: "ITM001", qty: 100 }, { id: 2, packageId: 2, poLineNo: 2, itemCode: "ITM004", qty: 5 }] },
    ],
    lineTotals: [{ poLineNo: 1, itemCode: "ITM001", qty: 100 }, { poLineNo: 2, itemCode: "ITM004", qty: 5 }],
  };
  const shippable = {
    poNo: "PO-2026-000001",
    supplierCode: "SUP001",
    shipToPlantCode: "PLT001",
    poStatus: "APPROVED",
    shippable: true,
    lines: [{ poLineNo: 1, itemCode: "ITM001", orderedQty: 1000, receivedQty: 0, inTransitQty: 100, remainingQty: 900 }],
  };
  const calls = [];
  let body = page;
  const fetchMock = t.mock.method(globalThis, "fetch", async (url, init) => {
    calls.push({ url: String(url), user: init?.headers?.["X-Demo-User"] });
    return Response.json(body);
  });
  assert.deepEqual(await fetchShipments({ poNo: "PO-2026-000001", status: "CONFIRMED" }), page);
  assert.ok(calls[0].url.endsWith("/api/shipping/shipments?poNo=PO-2026-000001&status=CONFIRMED"));
  assert.ok(calls[0].user, "X-Demo-User header is sent");

  body = detail;
  assert.deepEqual(await fetchShipment("5"), detail);
  assert.ok(calls[1].url.endsWith("/api/shipping/shipments/5"));

  body = shippable;
  assert.deepEqual(await fetchShippableOrder("PO-2026-000001"), shippable);
  assert.ok(calls[2].url.endsWith("/api/shipping/orders/PO-2026-000001/shippable"));

  fetchMock.mock.mockImplementation(async (url, init) => {
    calls.push({ url: String(url), user: init?.headers?.["X-Demo-User"] });
    return new Response(new Uint8Array([37, 80, 68, 70]), {
      headers: { "Content-Type": "application/pdf", "Content-Disposition": "inline; filename=\"label-2.pdf\"" },
    });
  });
  const pdf = await fetchLabelPdf("package", "2");
  assert.ok(pdf && typeof pdf === "object");
  assert.equal(pdf.body.byteLength, 4);
  assert.equal(pdf.contentDisposition, "inline; filename=\"label-2.pdf\"");
  assert.ok(calls[3].url.endsWith("/api/shipping/packages/2/label.pdf"));
  assert.ok(calls[3].user, "X-Demo-User header is sent");
  await fetchLabelPdf("shipment", "5");
  assert.ok(calls[4].url.endsWith("/api/shipping/shipments/5/labels.pdf"));

  fetchMock.mock.mockImplementation(async () => new Response("", { status: 409 }));
  assert.equal(await fetchLabelPdf("package", "2"), "conflict");
  fetchMock.mock.mockImplementation(async () => new Response("", { status: 404 }));
  assert.equal(await fetchShipment("404"), "not_found");
  assert.equal(await fetchLabelPdf("shipment", "404"), "not_found");

  t.mock.method(console, "error", () => {});
  fetchMock.mock.mockImplementation(async () => Response.json({ ...detail, status: "SHIPPED" }));
  assert.equal(await fetchShipment("5"), null);
  fetchMock.mock.mockImplementation(async () => new Response("", { status: 500 }));
  assert.equal(await fetchShipments(), null);
});

test("loads inbound 810 message detail with parsed invoice and the EDI invoice source", async (t) => {
  const detail = {
    message: {
      id: 12,
      direction: "IN",
      transactionSet: "810",
      poNo: "PO-2026-000001",
      controlNumber: "000000021",
      status: "PROCESSED",
      createdAt: "2026-11-25T09:30:00",
      shipmentId: null,
      errorText: null,
      invoiceNo: "INV-0001",
      supplierCode: "SUP001",
      invoiceId: 7,
      relatedMessageId: null,
    },
    errors: [],
    parsed: null,
    parsedInvoice: {
      invoiceNo: "INV-0001",
      invoiceDate: "2026-11-25",
      poNo: "PO-2026-000001",
      supplierCode: "SUP001",
      currency: null,
      totalAmount: 1400,
      lines: [{ position: 1, poLineNo: 1, quantity: 10, unitOfMeasure: "PC", unitPrice: 100, buyerPart: "ITM001" }],
    },
    acknowledgment: { id: 13, controlNumber: "000000030", code: "A", createdAt: "2026-11-25T09:30:02" },
  };
  const fetchMock = t.mock.method(globalThis, "fetch", async () => Response.json(detail));
  assert.deepEqual(await fetchEdiMessageDetail("12"), detail);

  t.mock.method(console, "error", () => {});
  fetchMock.mock.mockImplementation(async () => Response.json({
    ...detail,
    parsedInvoice: { ...detail.parsedInvoice, lines: [{ ...detail.parsedInvoice.lines[0], poLineNo: "1" }] },
  }));
  assert.equal(await fetchEdiMessageDetail("12"), null);

  const invoice = {
    id: 7,
    invoiceNo: "INV-0001",
    supplierCode: "SUP001",
    poNo: "PO-2026-000001",
    invoiceDate: "2026-11-25",
    currency: "JPY",
    totalAmount: 1400,
    status: "MATCHED",
    matchedAt: "2026-11-25T09:30:01",
    approvedBy: null,
    approvedAt: null,
    releaseComment: null,
    rejectedBy: null,
    rejectedAt: null,
    rejectComment: null,
    createdBy: "buyer1",
    createdAt: "2026-11-25T09:30:01",
    version: 1,
    source: "EDI",
    ediMessageId: 12,
    lines: [],
    match: null,
  };
  fetchMock.mock.mockImplementation(async () => Response.json(invoice));
  assert.deepEqual(await fetchInvoice("7"), invoice);
  fetchMock.mock.mockImplementation(async () => Response.json({ ...invoice, source: "FAX" }));
  assert.equal(await fetchInvoice("7"), null);
});

test("loads the 997 of an inbound message and the 997 message linked back to it", async (t) => {
  const inbound = {
    message: {
      id: 20,
      direction: "IN",
      transactionSet: "856",
      poNo: "PO-2026-000002",
      controlNumber: "000000007",
      status: "PROCESSED",
      createdAt: "2026-12-01T10:00:00",
      shipmentId: "SHIP-0002",
      errorText: null,
      invoiceNo: null,
      supplierCode: null,
      invoiceId: null,
      relatedMessageId: null,
    },
    errors: [],
    parsed: { shipmentId: "SHIP-0002", shipDate: "2026-12-01", poNo: "PO-2026-000002", lines: [] },
    parsedInvoice: null,
    acknowledgment: { id: 21, controlNumber: "000000042", code: "E", createdAt: "2026-12-01T10:00:01" },
  };
  const ack = {
    message: {
      ...inbound.message,
      id: 21,
      direction: "OUT",
      transactionSet: "997",
      controlNumber: "000000042",
      status: "GENERATED",
      shipmentId: null,
      relatedMessageId: 20,
    },
    errors: [],
    parsed: null,
    parsedInvoice: null,
    acknowledgment: null,
  };
  const headers = [];
  const fetchMock = t.mock.method(globalThis, "fetch", async (_url, init) => {
    headers.push(init?.headers?.["X-Demo-User"]);
    return Response.json(inbound);
  });
  assert.deepEqual(await fetchEdiMessageDetail("20"), inbound);
  assert.ok(headers[0], "X-Demo-User header is sent");

  fetchMock.mock.mockImplementation(async () => Response.json(ack));
  assert.deepEqual(await fetchEdiMessageDetail("21"), ack);

  t.mock.method(console, "error", () => {});
  fetchMock.mock.mockImplementation(async () => Response.json({
    ...inbound,
    acknowledgment: { ...inbound.acknowledgment, code: "X" },
  }));
  assert.equal(await fetchEdiMessageDetail("20"), null);
  fetchMock.mock.mockImplementation(async () => Response.json({ ...ack, message: { ...ack.message, relatedMessageId: "20" } }));
  assert.equal(await fetchEdiMessageDetail("21"), null);
});

test("loads the supplier report and summary with the demo user header", async (t) => {
  const perf = {
    supplierCode: "SUP001",
    supplierName: "Kansai Precision Parts Co.",
    poCount: 3,
    poAmounts: [{ currency: "JPY", amount: 1500 }, { currency: "USD", amount: 250.5 }],
    receiptCount: 2,
    onTimeReceiptCount: 1,
    onTimeDeliveryRate: 0.5,
    orderedQty: 40,
    receivedQty: 15,
    fillRate: 0.375,
    invoiceCount: 4,
    heldInvoiceCount: 3,
    invoiceHoldRate: 0.75,
    approvalCount: 2,
    avgApprovalLeadTimeHours: 15,
    asnCount: 0,
    asnExceptionCount: 0,
    asnExceptionRate: null,
  };
  const report = {
    from: "2026-01-01",
    to: "2026-01-31",
    suppliers: [perf],
    totals: { ...perf, supplierCode: null, supplierName: null },
  };
  const summary = {
    purchaseOrders: [{ status: "APPROVED", count: 3 }],
    invoices: [{ status: "ON_HOLD", count: 2 }],
    ediSince: "2026-11-06T10:00:00",
    ediMessages: [{ direction: "OUT", transactionSet: "850", status: "GENERATED", count: 2 }],
  };
  const calls = [];
  const fetchMock = t.mock.method(globalThis, "fetch", async (url, init) => {
    calls.push({ url: String(url), user: init?.headers?.["X-Demo-User"] });
    return Response.json(report);
  });
  assert.deepEqual(await fetchSupplierReport({ from: "2026-01-01", to: "2026-01-31" }), report);
  assert.ok(calls[0].url.endsWith("/api/reports/suppliers?from=2026-01-01&to=2026-01-31"));
  assert.ok(calls[0].user, "X-Demo-User header is sent");

  await fetchSupplierReport();
  assert.ok(calls[1].url.endsWith("/api/reports/suppliers"));

  fetchMock.mock.mockImplementation(async (url, init) => {
    calls.push({ url: String(url), user: init?.headers?.["X-Demo-User"] });
    return Response.json(summary);
  });
  assert.deepEqual(await fetchReportSummary(), summary);
  assert.ok(calls[2].url.endsWith("/api/reports/summary"));
  assert.ok(calls[2].user, "X-Demo-User header is sent");

  fetchMock.mock.mockImplementation(async () => new Response("{}", { status: 400 }));
  assert.equal(await fetchSupplierReport({ from: "2026-02-01", to: "2026-01-01" }), "invalid_range");

  t.mock.method(console, "error", () => {});
  fetchMock.mock.mockImplementation(async () => Response.json({ ...report, totals: { ...perf, fillRate: "1" } }));
  assert.equal(await fetchSupplierReport(), null);
  fetchMock.mock.mockImplementation(async () => new Response("", { status: 500 }));
  assert.equal(await fetchReportSummary(), null);
});
