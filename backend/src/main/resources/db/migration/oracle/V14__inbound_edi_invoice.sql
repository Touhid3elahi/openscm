-- Inbound X12 810 (invoice): edi_message keeps the invoice number, supplier and resulting invoice id, and
-- supplier_invoice records where an invoice came from.

-- accepted_invoice_key = supplier_code || '|' || invoice_no while an inbound 810 is accepted (RECEIVED/PROCESSED);
-- NULL otherwise (FAILED rows, other transaction sets). The unique constraint makes concurrent uploads of the same
-- supplier invoice race-safe; rows with NULL are not constrained (Oracle and H2 alike).
ALTER TABLE edi_message ADD (
    invoice_no           VARCHAR2(40),
    supplier_code        VARCHAR2(20),
    invoice_id           NUMBER(19),
    accepted_invoice_key VARCHAR2(61)
);
ALTER TABLE edi_message ADD CONSTRAINT uk_edi_message_invoice_key UNIQUE (accepted_invoice_key);

ALTER TABLE supplier_invoice ADD (
    source          VARCHAR2(10) DEFAULT 'MANUAL' NOT NULL,
    edi_message_id  NUMBER(19)
);
ALTER TABLE supplier_invoice ADD CONSTRAINT ck_supplier_invoice_source CHECK (source IN ('MANUAL', 'EDI'));
-- One invoice per inbound message: a republished InvoiceReceivedViaEdi event can never create a second one.
ALTER TABLE supplier_invoice ADD CONSTRAINT uk_supplier_invoice_edi_msg UNIQUE (edi_message_id);
