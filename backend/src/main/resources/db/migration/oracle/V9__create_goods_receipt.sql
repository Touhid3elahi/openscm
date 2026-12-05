CREATE SEQUENCE goods_receipt_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE goods_receipt_line_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE gr_no_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE goods_receipt (
    id            NUMBER(19)     NOT NULL,
    gr_no         VARCHAR2(30)   NOT NULL,
    po_no         VARCHAR2(30)   NOT NULL,
    received_date DATE           NOT NULL,
    received_by   VARCHAR2(100)  NOT NULL,
    remarks       VARCHAR2(500),
    created_at    TIMESTAMP      DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version       NUMBER(10)     DEFAULT 0 NOT NULL,
    CONSTRAINT pk_goods_receipt PRIMARY KEY (id),
    CONSTRAINT uk_goods_receipt_no UNIQUE (gr_no)
);

CREATE TABLE goods_receipt_line (
    id           NUMBER(19)     NOT NULL,
    gr_id        NUMBER(19)     NOT NULL,
    po_line_no   NUMBER(10)     NOT NULL,
    item_code    VARCHAR2(20)   NOT NULL,
    received_qty NUMBER(18, 4)  NOT NULL,
    CONSTRAINT pk_goods_receipt_line PRIMARY KEY (id),
    CONSTRAINT fk_gr_line_gr FOREIGN KEY (gr_id) REFERENCES goods_receipt (id) ON DELETE CASCADE,
    CONSTRAINT uk_gr_line UNIQUE (gr_id, po_line_no),
    CONSTRAINT ck_gr_line_qty CHECK (received_qty > 0)
);

CREATE INDEX idx_gr_po_no ON goods_receipt (po_no);
CREATE INDEX idx_gr_received_date ON goods_receipt (received_date);
CREATE INDEX idx_gr_line_gr_id ON goods_receipt_line (gr_id);

ALTER TABLE purchase_order DROP CONSTRAINT ck_purchase_order_status;
ALTER TABLE purchase_order ADD CONSTRAINT ck_purchase_order_status
    CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED', 'PARTIALLY_RECEIVED', 'RECEIVED'));
