ALTER TABLE supplier ADD active NUMBER(1) DEFAULT 1 NOT NULL;

ALTER TABLE purchase_order ADD requested_delivery_date DATE;
ALTER TABLE purchase_order ADD remarks VARCHAR2(500);
ALTER TABLE purchase_order ADD created_by VARCHAR2(100) DEFAULT 'system' NOT NULL;
ALTER TABLE purchase_order ADD updated_by VARCHAR2(100) DEFAULT 'system' NOT NULL;
