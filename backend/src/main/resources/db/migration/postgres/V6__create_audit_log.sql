CREATE TABLE event_publication (
    id               UUID                     NOT NULL,
    listener_id      TEXT                     NOT NULL,
    event_type       TEXT                     NOT NULL,
    serialized_event TEXT                     NOT NULL,
    publication_date TIMESTAMP WITH TIME ZONE NOT NULL,
    completion_date  TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_event_publication PRIMARY KEY (id)
);

CREATE INDEX idx_event_pub_serialized_event_hash ON event_publication USING hash (serialized_event);
CREATE INDEX idx_event_pub_completion_date ON event_publication (completion_date);

CREATE SEQUENCE audit_log_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE audit_log (
    id          BIGINT                   NOT NULL,
    event_type  VARCHAR(100)             NOT NULL,
    entity_type VARCHAR(50)              NOT NULL,
    entity_id   BIGINT                   NOT NULL,
    entity_key  VARCHAR(64)              NOT NULL,
    actor       VARCHAR(100)             NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    payload     TEXT                     NOT NULL,
    created_at  TIMESTAMP                DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT pk_audit_log PRIMARY KEY (id)
);

CREATE INDEX idx_audit_log_entity ON audit_log (entity_type, entity_id);
CREATE INDEX idx_audit_log_occurred_at ON audit_log (occurred_at);
