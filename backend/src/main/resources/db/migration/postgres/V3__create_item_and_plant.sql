CREATE SEQUENCE item_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE item (
    id              BIGINT        NOT NULL,
    item_code       VARCHAR(20)   NOT NULL,
    name            VARCHAR(200)  NOT NULL,
    unit_of_measure VARCHAR(20)   NOT NULL,
    packaging_type  VARCHAR(20)   NOT NULL,
    active          SMALLINT      DEFAULT 1 NOT NULL,
    created_at      TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT pk_item PRIMARY KEY (id),
    CONSTRAINT uk_item_code UNIQUE (item_code),
    CONSTRAINT ck_item_packaging CHECK (packaging_type IN ('SINGLE', 'MASTER', 'MIXED'))
);

CREATE SEQUENCE plant_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE plant (
    id         BIGINT        NOT NULL,
    plant_code VARCHAR(20)   NOT NULL,
    name       VARCHAR(200)  NOT NULL,
    address    VARCHAR(500)  NOT NULL,
    active     SMALLINT      DEFAULT 1 NOT NULL,
    created_at TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT pk_plant PRIMARY KEY (id),
    CONSTRAINT uk_plant_code UNIQUE (plant_code)
);

-- Dummy data only
INSERT INTO item (id, item_code, name, unit_of_measure, packaging_type, active) VALUES (nextval('item_seq'), 'ITM001', 'M8 Hex Bolt (Stainless)', 'PCS', 'SINGLE', 1);
INSERT INTO item (id, item_code, name, unit_of_measure, packaging_type, active) VALUES (nextval('item_seq'), 'ITM002', 'Aluminum Bracket A-100', 'PCS', 'MASTER', 1);
INSERT INTO item (id, item_code, name, unit_of_measure, packaging_type, active) VALUES (nextval('item_seq'), 'ITM003', 'Corrugated Carton Box 40x30', 'BOX', 'SINGLE', 1);
INSERT INTO item (id, item_code, name, unit_of_measure, packaging_type, active) VALUES (nextval('item_seq'), 'ITM004', 'Assembly Kit K-20', 'SET', 'MIXED', 1);
INSERT INTO item (id, item_code, name, unit_of_measure, packaging_type, active) VALUES (nextval('item_seq'), 'ITM005', 'Copper Gasket 12mm', 'PCS', 'SINGLE', 0);

INSERT INTO plant (id, plant_code, name, address, active) VALUES (nextval('plant_seq'), 'PLT001', 'Kobe Main Plant', '1-2-3 Minatojima, Chuo-ku, Kobe, Hyogo', 1);
INSERT INTO plant (id, plant_code, name, address, active) VALUES (nextval('plant_seq'), 'PLT002', 'Osaka Distribution Center', '4-5-6 Nanko-kita, Suminoe-ku, Osaka', 1);
