CREATE SEQUENCE supplier_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE supplier (
    id            NUMBER(19)     NOT NULL,
    supplier_code VARCHAR2(20)   NOT NULL,
    name          VARCHAR2(200)  NOT NULL,
    edi_enabled   NUMBER(1)      DEFAULT 0 NOT NULL,
    created_at    TIMESTAMP      DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT pk_supplier PRIMARY KEY (id),
    CONSTRAINT uk_supplier_code UNIQUE (supplier_code)
);
