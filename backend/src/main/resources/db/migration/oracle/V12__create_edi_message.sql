CREATE SEQUENCE edi_message_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE edi_control_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE edi_message (
    id                NUMBER(19)     NOT NULL,
    direction         VARCHAR2(10)   NOT NULL,
    transaction_set   VARCHAR2(3)    NOT NULL,
    po_no             VARCHAR2(30)   NOT NULL,
    control_number    VARCHAR2(9)    NOT NULL,
    status            VARCHAR2(20)   NOT NULL,
    payload           CLOB           NOT NULL,
    created_at        TIMESTAMP      DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT pk_edi_message PRIMARY KEY (id),
    CONSTRAINT ck_edi_message_direction CHECK (direction IN ('OUT')),
    CONSTRAINT ck_edi_message_status CHECK (status IN ('GENERATED', 'SENT', 'FAILED'))
);

CREATE INDEX idx_edi_message_po_no ON edi_message (po_no);
CREATE INDEX idx_edi_message_created_at ON edi_message (created_at);
