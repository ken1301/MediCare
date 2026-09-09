-- Support the recent governance-audit query without rewriting the baseline schema.
CREATE INDEX IF NOT EXISTS idx_group_governance_audit_logs_group_created
    ON public.group_governance_audit_logs (group_id, created_at DESC, id DESC);
