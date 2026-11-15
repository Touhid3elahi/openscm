CREATE SEQUENCE purchase_order_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE purchase_order_line_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE po_no_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE purchase_order (
    id            NUMBER(19)     NOT NULL,
    po_no         VARCHAR2(30)   NOT NULL,
    supplier_code VARCHAR2(20)   NOT NULL,
    plant_code    VARCHAR2(20)   NOT NULL,
    order_date    DATE           NOT NULL,
    status        VARCHAR2(20)   NOT NULL,
    currency      VARCHAR2(3)    DEFAULT 'JPY' NOT NULL,
    total_amount  NUMBER(19, 4)  DEFAULT 0 NOT NULL,
    version       NUMBER(10)     DEFAULT 0 NOT NULL,
    created_at    TIMESTAMP      DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at    TIMESTAMP      DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT pk_purchase_order PRIMARY KEY (id),
    CONSTRAINT uk_purchase_order_no UNIQUE (po_no),
    CONSTRAINT ck_purchase_order_status CHECK (status IN ('DRAFT', 'SUBMITTED'))
);

CREATE TABLE purchase_order_line (
    id            NUMBER(19)     NOT NULL,
    po_id         NUMBER(19)     NOT NULL,
    line_no       NUMBER(10)     NOT NULL,
    item_code     VARCHAR2(20)   NOT NULL,
    quantity      NUMBER(18, 4)  NOT NULL,
    unit_price    NUMBER(19, 4)  NOT NULL,
    amount        NUMBER(19, 4)  NOT NULL,
    delivery_date DATE,
    CONSTRAINT pk_purchase_order_line PRIMARY KEY (id),
    CONSTRAINT fk_po_line_po FOREIGN KEY (po_id) REFERENCES purchase_order (id) ON DELETE CASCADE,
    CONSTRAINT uk_po_line_no UNIQUE (po_id, line_no)
);

CREATE INDEX idx_po_supplier_code ON purchase_order (supplier_code);
CREATE INDEX idx_po_status ON purchase_order (status);
CREATE INDEX idx_po_order_date ON purchase_order (order_date);
CREATE INDEX idx_po_line_po_id ON purchase_order_line (po_id);
