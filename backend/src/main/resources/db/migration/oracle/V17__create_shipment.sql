-- Shipping module (supplier portal ship confirmation): shipment header, packages (SINGLE / MIXED / MASTER) and
-- package lines. Receiving's expected receipts can now come from the portal as well as from an inbound EDI 856.

-- Race-safe shipment numbers: SHP-YYYYMMDD-#### where #### comes from this sequence (does not reset per day).
CREATE SEQUENCE shipment_no_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE shipment_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE shipment_package_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE shipment_package_line_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE shipment (
    id                   NUMBER(19)     NOT NULL,
    shipment_no          VARCHAR2(30)   NOT NULL,
    supplier_code        VARCHAR2(20)   NOT NULL,
    po_no                VARCHAR2(30)   NOT NULL,
    ship_to_plant_code   VARCHAR2(20)   NOT NULL,
    ship_date            DATE           NOT NULL,
    carrier              VARCHAR2(100),
    tracking_no          VARCHAR2(100),
    eta                  DATE,
    status               VARCHAR2(20)   NOT NULL,
    -- Number of goods receipts on the PO when the shipment was confirmed; cancel is refused once it grows.
    receipts_at_confirm  NUMBER(10),
    confirmed_by         VARCHAR2(100),
    confirmed_at         TIMESTAMP,
    cancelled_by         VARCHAR2(100),
    cancelled_at         TIMESTAMP,
    created_by           VARCHAR2(100)  NOT NULL,
    created_at           TIMESTAMP      DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_by           VARCHAR2(100)  NOT NULL,
    updated_at           TIMESTAMP      DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version              NUMBER(10)     DEFAULT 0 NOT NULL,
    CONSTRAINT pk_shipment PRIMARY KEY (id),
    CONSTRAINT uk_shipment_no UNIQUE (shipment_no),
    CONSTRAINT ck_shipment_status CHECK (status IN ('DRAFT', 'CONFIRMED', 'CANCELLED'))
);

CREATE INDEX idx_shipment_po_no ON shipment (po_no);
CREATE INDEX idx_shipment_supplier ON shipment (supplier_code);

-- "package" is a PL/SQL keyword, hence shipment_package / package_type.
CREATE TABLE shipment_package (
    id                 NUMBER(19)    NOT NULL,
    shipment_id        NUMBER(19)    NOT NULL,
    package_no         VARCHAR2(40)  NOT NULL,
    package_type       VARCHAR2(10)  NOT NULL,
    parent_package_id  NUMBER(19),
    label_print_count  NUMBER(10)    DEFAULT 0 NOT NULL,
    created_at         TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT pk_shipment_package PRIMARY KEY (id),
    CONSTRAINT uk_shipment_package_no UNIQUE (package_no),
    CONSTRAINT fk_shipment_package_shipment FOREIGN KEY (shipment_id) REFERENCES shipment (id),
    CONSTRAINT fk_shipment_package_parent FOREIGN KEY (parent_package_id) REFERENCES shipment_package (id),
    CONSTRAINT ck_shipment_package_type CHECK (package_type IN ('SINGLE', 'MIXED', 'MASTER')),
    CONSTRAINT ck_shipment_package_prints CHECK (label_print_count >= 0)
);

CREATE INDEX idx_shipment_package_shipment ON shipment_package (shipment_id);
CREATE INDEX idx_shipment_package_parent ON shipment_package (parent_package_id);

CREATE TABLE shipment_package_line (
    id          NUMBER(19)     NOT NULL,
    package_id  NUMBER(19)     NOT NULL,
    po_line_no  NUMBER(10)     NOT NULL,
    item_code   VARCHAR2(20)   NOT NULL,
    qty         NUMBER(18, 4)  NOT NULL,
    CONSTRAINT pk_shipment_package_line PRIMARY KEY (id),
    CONSTRAINT uk_shipment_package_line UNIQUE (package_id, po_line_no),
    CONSTRAINT fk_shipment_line_package FOREIGN KEY (package_id) REFERENCES shipment_package (id) ON DELETE CASCADE,
    CONSTRAINT ck_shipment_line_qty CHECK (qty > 0)
);

CREATE INDEX idx_shipment_line_package ON shipment_package_line (package_id);

-- Expected receipts: source EDI (inbound 856, edi_message_id set) or PORTAL (confirmed shipment, shipment_id holds
-- the shipment no, no EDI message). CANCELLED = the portal shipment was cancelled before any goods receipt.
ALTER TABLE expected_receipt MODIFY (edi_message_id NULL);
ALTER TABLE expected_receipt ADD (source VARCHAR2(10) DEFAULT 'EDI' NOT NULL);
ALTER TABLE expected_receipt ADD CONSTRAINT ck_expected_receipt_source CHECK (source IN ('EDI', 'PORTAL'));
ALTER TABLE expected_receipt DROP CONSTRAINT ck_expected_receipt_status;
ALTER TABLE expected_receipt ADD CONSTRAINT ck_expected_receipt_status
    CHECK (status IN ('EXPECTED', 'CONFIRMED', 'CANCELLED'));
