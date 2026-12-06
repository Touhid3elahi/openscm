-- Inbound X12 856 (ASN): edi_message gets IN rows (possibly unparseable, so po_no/control_number are optional),
-- and receiving gets "expected receipts" created from accepted ASNs.
ALTER TABLE edi_message MODIFY (po_no NULL);
ALTER TABLE edi_message MODIFY (control_number NULL);
ALTER TABLE edi_message ADD (
    shipment_id VARCHAR2(30),
    error_text  CLOB
);

ALTER TABLE edi_message DROP CONSTRAINT ck_edi_message_direction;
ALTER TABLE edi_message ADD CONSTRAINT ck_edi_message_direction CHECK (direction IN ('OUT', 'IN'));
ALTER TABLE edi_message DROP CONSTRAINT ck_edi_message_status;
ALTER TABLE edi_message ADD CONSTRAINT ck_edi_message_status
    CHECK (status IN ('GENERATED', 'SENT', 'FAILED', 'RECEIVED', 'PROCESSED'));

CREATE INDEX idx_edi_message_shipment ON edi_message (shipment_id);

CREATE SEQUENCE expected_receipt_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE expected_receipt_line_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE expected_receipt (
    id              NUMBER(19)    NOT NULL,
    po_no           VARCHAR2(30)  NOT NULL,
    shipment_id     VARCHAR2(30)  NOT NULL,
    ship_date       DATE,
    edi_message_id  NUMBER(19)    NOT NULL,
    status          VARCHAR2(20)  NOT NULL,
    gr_no           VARCHAR2(30),
    confirmed_by    VARCHAR2(100),
    confirmed_at    TIMESTAMP,
    created_at      TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version         NUMBER(10)    DEFAULT 0 NOT NULL,
    CONSTRAINT pk_expected_receipt PRIMARY KEY (id),
    CONSTRAINT uk_expected_receipt_shipment UNIQUE (po_no, shipment_id),
    CONSTRAINT uk_expected_receipt_message UNIQUE (edi_message_id),
    CONSTRAINT ck_expected_receipt_status CHECK (status IN ('EXPECTED', 'CONFIRMED'))
);

CREATE TABLE expected_receipt_line (
    id                   NUMBER(19)     NOT NULL,
    expected_receipt_id  NUMBER(19)     NOT NULL,
    asn_line_no          NUMBER(10)     NOT NULL,
    po_line_no           NUMBER(10),
    item_code            VARCHAR2(48),
    shipped_qty          NUMBER(18, 4)  NOT NULL,
    status               VARCHAR2(20)   NOT NULL,
    exception_code       VARCHAR2(40),
    exception_detail     VARCHAR2(200),
    CONSTRAINT pk_expected_receipt_line PRIMARY KEY (id),
    CONSTRAINT fk_expected_line_receipt FOREIGN KEY (expected_receipt_id)
        REFERENCES expected_receipt (id) ON DELETE CASCADE,
    CONSTRAINT ck_expected_line_status CHECK (status IN ('OK', 'EXCEPTION')),
    CONSTRAINT ck_expected_line_qty CHECK (shipped_qty > 0)
);

CREATE INDEX idx_expected_receipt_po_no ON expected_receipt (po_no);
CREATE INDEX idx_expected_line_receipt ON expected_receipt_line (expected_receipt_id);
