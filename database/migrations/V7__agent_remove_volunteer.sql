-- V7__agent_remove_volunteer.sql
-- EvenTra agent approval-gated remove_volunteer action
-- PostgreSQL 16 | uuid via gen_random_uuid() | all timestamps are timestamptz | default now()

-- target_volunteer_id intentionally has NO foreign key constraint because executing remove_volunteer deletes the volunteer row.
ALTER TABLE agent_approvals
    ADD COLUMN target_volunteer_id uuid NULL;

DO $$
DECLARE
    c_name text;
BEGIN
    SELECT conname INTO c_name
    FROM pg_constraint
    WHERE conrelid = 'agent_approvals'::regclass
      AND contype = 'c'
      AND pg_get_constraintdef(oid) LIKE '%generate_plan%';
    IF c_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE agent_approvals DROP CONSTRAINT %I', c_name);
    END IF;
END $$;

ALTER TABLE agent_approvals
    ADD CONSTRAINT chk_agent_approvals_action CHECK (action IN ('generate_plan', 'remove_volunteer'));

DROP INDEX uq_agent_approvals_pending;

CREATE UNIQUE INDEX uq_agent_approvals_pending
    ON agent_approvals (
        event_id,
        action,
        COALESCE(target_volunteer_id, '00000000-0000-0000-0000-000000000000'::uuid)
    )
    WHERE status = 'pending';
