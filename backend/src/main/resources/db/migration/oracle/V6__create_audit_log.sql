CREATE TABLE event_publication (
    id               VARCHAR2(36)   NOT NULL,
    listener_id      VARCHAR2(512)  NOT NULL,
    event_type       VARCHAR2(512)  NOT NULL,
    serialized_event VARCHAR2(4000) NOT NULL,
    publication_date TIMESTAMP(6)   NOT NULL,
    completion_date  TIMESTAMP(6),
    CONSTRAINT pk_event_publication PRIMARY KEY (id)
);

CREATE INDEX idx_event_pub_listener_event ON event_publication (listener_id, serialized_event);
CREATE INDEX idx_event_pub_completion_date ON event_publication (completion_date);

CREATE SEQUENCE audit_log_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE audit_log (
    id          NUMBER(19)    NOT NULL,
    event_type  VARCHAR2(100) NOT NULL,
    entity_type VARCHAR2(50)  NOT NULL,
    entity_id   NUMBER(19)    NOT NULL,
    entity_key  VARCHAR2(64)  NOT NULL,
    actor       VARCHAR2(100) NOT NULL,
    occurred_at TIMESTAMP     NOT NULL,
    payload     CLOB          NOT NULL,
    created_at  TIMESTAMP     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT pk_audit_log PRIMARY KEY (id)
);

CREATE INDEX idx_audit_log_entity ON audit_log (entity_type, entity_id);
CREATE INDEX idx_audit_log_occurred_at ON audit_log (occurred_at);
