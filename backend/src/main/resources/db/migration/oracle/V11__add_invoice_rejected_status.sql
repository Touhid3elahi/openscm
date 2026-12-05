ALTER TABLE supplier_invoice ADD (
    rejected_by    VARCHAR2(100),
    rejected_at    TIMESTAMP,
    reject_comment VARCHAR2(500)
);

ALTER TABLE supplier_invoice DROP CONSTRAINT ck_supplier_invoice_status;
ALTER TABLE supplier_invoice ADD CONSTRAINT ck_supplier_invoice_status
    CHECK (status IN ('RECEIVED', 'MATCHED', 'ON_HOLD', 'APPROVED_FOR_PAYMENT', 'REJECTED'));
