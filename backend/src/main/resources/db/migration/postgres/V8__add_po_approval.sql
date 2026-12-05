ALTER TABLE purchase_order ADD COLUMN approved_by VARCHAR(100);
ALTER TABLE purchase_order ADD COLUMN approved_at TIMESTAMP;
ALTER TABLE purchase_order ADD COLUMN rejection_reason VARCHAR(500);

ALTER TABLE purchase_order DROP CONSTRAINT ck_purchase_order_status;
ALTER TABLE purchase_order ADD CONSTRAINT ck_purchase_order_status
    CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED'));
