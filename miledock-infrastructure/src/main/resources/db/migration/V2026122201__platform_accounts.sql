-- 平台账号与后台 Sa-Token 主体、md_user 业务资料分别拥有独立的身份空间。
CREATE TABLE md_account (
    id UUID PRIMARY KEY,
    display_name VARCHAR(64) NOT NULL CHECK (btrim(display_name) <> ''),
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    session_version BIGINT NOT NULL DEFAULT 1 CHECK (session_version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
COMMENT ON COLUMN md_account.session_version IS '登录时写入会话，递增后此前签发的会话全部失效';

CREATE TABLE md_account_identity (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID NOT NULL REFERENCES md_account(id) ON DELETE CASCADE,
    provider VARCHAR(32) NOT NULL,
    issuer VARCHAR(128) NOT NULL,
    subject VARCHAR(128) NOT NULL,
    password_hash TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (provider, issuer, subject),
    UNIQUE (account_id, provider, issuer),
    CHECK (provider <> 'PASSWORD' OR subject ~ '^[a-z0-9_]{3,32}$')
);
COMMENT ON COLUMN md_account_identity.subject IS '平台口令登录使用小写用户名，唯一性由同一提供方与签发方共同限定';
