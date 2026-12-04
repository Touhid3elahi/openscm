CREATE INDEX idx_audit_log_entity_key ON audit_log (entity_type, entity_key, occurred_at);
