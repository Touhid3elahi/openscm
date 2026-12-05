ALTER TABLE purchase_order ADD approved_by VARCHAR2(100);
ALTER TABLE purchase_order ADD approved_at TIMESTAMP;
ALTER TABLE purchase_order ADD rejection_reason VARCHAR2(500);

ALTER TABLE purchase_order DROP CONSTRAINT ck_purchase_order_status;
ALTER TABLE purchase_order ADD CONSTRAINT ck_purchase_order_status
    CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED'));
