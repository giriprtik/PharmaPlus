-- Supervisor override approvals (ADR-016 D3). One row per approval: who asked, who approved, what, why, when used.
-- Rows are updated once (consumed_at) and never deleted.
CREATE TABLE dbo.override_approval (
    id               BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_override_approval PRIMARY KEY,
    token_hash       VARCHAR(64)    NOT NULL,    -- SHA-256 hex of the token; the token itself is never stored
    action           VARCHAR(40)    NOT NULL,
    target_ref       NVARCHAR(100)  NOT NULL,    -- e.g. "bill:123"
    location_id      BIGINT         NOT NULL,
    requested_by_id  BIGINT         NOT NULL,    -- the cashier
    approved_by_id   BIGINT         NOT NULL,    -- the supervisor
    reason           NVARCHAR(500)  NULL,
    expires_at       DATETIME2(3)   NOT NULL,
    consumed_at      DATETIME2(3)   NULL,
    version          INT            NOT NULL CONSTRAINT df_override_approval_version DEFAULT 0,
    created_at       DATETIME2(3)   NOT NULL,
    created_by       NVARCHAR(100)  NOT NULL,
    updated_at       DATETIME2(3)   NOT NULL,
    updated_by       NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_override_approval_token UNIQUE (token_hash),
    CONSTRAINT fk_override_approval_location FOREIGN KEY (location_id) REFERENCES dbo.location (id),
    CONSTRAINT fk_override_approval_requested_by FOREIGN KEY (requested_by_id) REFERENCES dbo.app_user (id),
    CONSTRAINT fk_override_approval_approved_by FOREIGN KEY (approved_by_id) REFERENCES dbo.app_user (id),
    CONSTRAINT ck_override_approval_action CHECK (action IN
        ('VOID_BILL', 'DISCOUNT_ABOVE_LIMIT', 'PRICE_CHANGE', 'RETURN', 'BELOW_COST_SALE', 'REPRINT_ORIGINAL')),
    CONSTRAINT ck_override_approval_expiry CHECK (expires_at > created_at)
);

CREATE INDEX ix_override_approval_location     ON dbo.override_approval (location_id, created_at);
CREATE INDEX ix_override_approval_requested_by ON dbo.override_approval (requested_by_id);
CREATE INDEX ix_override_approval_approved_by  ON dbo.override_approval (approved_by_id);

DENY DELETE ON dbo.override_approval TO pp_runtime;