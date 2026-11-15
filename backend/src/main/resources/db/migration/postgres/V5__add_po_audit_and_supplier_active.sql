ALTER TABLE supplier ADD COLUMN active SMALLINT DEFAULT 1 NOT NULL;

ALTER TABLE purchase_order ADD COLUMN requested_delivery_date DATE;
ALTER TABLE purchase_order ADD COLUMN remarks VARCHAR(500);
ALTER TABLE purchase_order ADD COLUMN created_by VARCHAR(100) DEFAULT 'system' NOT NULL;
ALTER TABLE purchase_order ADD COLUMN updated_by VARCHAR(100) DEFAULT 'system' NOT NULL;
