-- V6__agent_approvals.sql
-- EvenTra agent approvals and audit trail for approval-gated write tools
-- PostgreSQL 16 | uuid via gen_random_uuid() | all timestamps are timestamptz | default now()
-- Note: events with rows in agent_approvals or agent_audit cannot be deleted by the existing delete path because FKs have no CASCADE.

-- -------------------------------------------------------------------------
-- agent_approvals
-- -------------------------------------------------------------------------
CREATE TABLE agent_approvals (
    id              uuid            PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id        uuid            NOT NULL REFERENCES events (id),
    requested_by    uuid            NOT NULL REFERENCES users (id),
    action          varchar(30)     NOT NULL CHECK (action IN ('generate_plan')),
    status          varchar(20)     NOT NULL CHECK (status IN ('pending', 'approved', 'rejected', 'executed', 'failed')),
    decided_by      uuid            NULL REFERENCES users (id),
    created_at      timestamptz     NOT NULL DEFAULT now(),
    decided_at      timestamptz     NULL,
    executed_at     timestamptz     NULL
);

CREATE UNIQUE INDEX uq_agent_approvals_pending
    ON agent_approvals (event_id, action)
    WHERE status = 'pending';

-- -------------------------------------------------------------------------
-- agent_audit
-- -------------------------------------------------------------------------
CREATE TABLE agent_audit (
    id              uuid            PRIMARY KEY DEFAULT gen_random_uuid(),
    approval_id     uuid            NULL REFERENCES agent_approvals (id),
    event_id        uuid            NOT NULL REFERENCES events (id),
    actor_id        uuid            NOT NULL REFERENCES users (id),
    event_type      varchar(30)     NOT NULL CHECK (event_type IN ('proposed', 'approved', 'rejected', 'executed', 'failed')),
    created_at      timestamptz     NOT NULL DEFAULT now()
);
