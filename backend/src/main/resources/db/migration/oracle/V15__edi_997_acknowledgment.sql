-- Outbound X12 997 (functional acknowledgment): one OUT/997 row per acknowledged inbound message, linked through
-- related_message_id (a logical reference like expected_receipt.edi_message_id, no FK, so inbound rows can be purged).
-- Only 997 rows set related_message_id; the unique constraint makes "one 997 per inbound message" race-safe on
-- event redelivery or concurrent processing. Rows with NULL are not constrained (Oracle and H2 alike).
ALTER TABLE edi_message ADD (related_message_id NUMBER(19));
ALTER TABLE edi_message ADD CONSTRAINT uk_edi_message_related UNIQUE (related_message_id);
