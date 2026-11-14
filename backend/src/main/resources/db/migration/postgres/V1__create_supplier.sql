CREATE SEQUENCE supplier_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE supplier (
    id            BIGINT        NOT NULL,
    supplier_code VARCHAR(20)   NOT NULL,
    name          VARCHAR(200)  NOT NULL,
    edi_enabled   SMALLINT      DEFAULT 0 NOT NULL,
    created_at    TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT pk_supplier PRIMARY KEY (id),
    CONSTRAINT uk_supplier_code UNIQUE (supplier_code)
);
