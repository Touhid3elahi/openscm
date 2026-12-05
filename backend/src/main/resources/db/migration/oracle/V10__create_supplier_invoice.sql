CREATE SEQUENCE supplier_invoice_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE supplier_invoice_line_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE supplier_invoice (
    id              NUMBER(19)     NOT NULL,
    invoice_no      VARCHAR2(40)   NOT NULL,
    supplier_code   VARCHAR2(20)   NOT NULL,
    po_no           VARCHAR2(30)   NOT NULL,
    invoice_date    DATE           NOT NULL,
    currency        VARCHAR2(3)    NOT NULL,
    total_amount    NUMBER(19, 4)  NOT NULL,
    status          VARCHAR2(20)   NOT NULL,
    match_result    CLOB,
    matched_at      TIMESTAMP,
    approved_by     VARCHAR2(100),
    approved_at     TIMESTAMP,
    release_comment VARCHAR2(500),
    created_by      VARCHAR2(100)  NOT NULL,
    created_at      TIMESTAMP      DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version         NUMBER(10)     DEFAULT 0 NOT NULL,
    CONSTRAINT pk_supplier_invoice PRIMARY KEY (id),
    CONSTRAINT uk_supplier_invoice_no UNIQUE (supplier_code, invoice_no),
    CONSTRAINT ck_supplier_invoice_status
        CHECK (status IN ('RECEIVED', 'MATCHED', 'ON_HOLD', 'APPROVED_FOR_PAYMENT')),
    CONSTRAINT ck_supplier_invoice_total CHECK (total_amount >= 0)
);

CREATE TABLE supplier_invoice_line (
    id          NUMBER(19)     NOT NULL,
    invoice_id  NUMBER(19)     NOT NULL,
    po_line_no  NUMBER(10)     NOT NULL,
    item_code   VARCHAR2(20)   NOT NULL,
    quantity    NUMBER(18, 4)  NOT NULL,
    unit_price  NUMBER(19, 4)  NOT NULL,
    amount      NUMBER(19, 4)  NOT NULL,
    CONSTRAINT pk_supplier_invoice_line PRIMARY KEY (id),
    CONSTRAINT fk_si_line_invoice FOREIGN KEY (invoice_id) REFERENCES supplier_invoice (id) ON DELETE CASCADE,
    CONSTRAINT uk_si_line UNIQUE (invoice_id, po_line_no),
    CONSTRAINT ck_si_line_qty CHECK (quantity > 0),
    CONSTRAINT ck_si_line_price CHECK (unit_price >= 0),
    CONSTRAINT ck_si_line_amount CHECK (amount >= 0)
);

CREATE INDEX idx_si_po_no ON supplier_invoice (po_no);
CREATE INDEX idx_si_status ON supplier_invoice (status);
CREATE INDEX idx_si_line_invoice_id ON supplier_invoice_line (invoice_id);
