-- Supplier performance reporting: approval lead time = approved_at - submitted_at.
-- Set on every DRAFT -> SUBMITTED transition (so a reopened and resubmitted order measures its last submission)
-- and cleared on reopen. Orders submitted before this migration keep NULL and are left out of the lead time.
ALTER TABLE purchase_order ADD submitted_at TIMESTAMP;
