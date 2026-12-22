-- MileDock RBAC 第一版。连接目标库后，在同一事务内执行一次。
-- psql --single-transaction --set ON_ERROR_STOP=1 --file sql/manual/V2026120601__rbac.sql
CREATE TABLE md_role (
    code varchar(64) PRIMARY KEY CHECK (code ~ '^[A-Z][A-Z0-9_]{0,63}$'),
    name varchar(80) NOT NULL CHECK (btrim(name) <> ''),
    kind varchar(8) NOT NULL CHECK (kind IN ('SYSTEM', 'BUSINESS')),
    enabled boolean NOT NULL DEFAULT true,
    UNIQUE (code, kind)
);
COMMENT ON TABLE md_role IS '系统角色由部署维护，业务角色由角色管理 API 维护';
CREATE TABLE md_permission (
    code varchar(80) PRIMARY KEY CHECK (code ~ '^[a-z][a-z0-9_]*(:[a-z][a-z0-9_]*)+$'),
    name varchar(80) NOT NULL,
    kind varchar(8) NOT NULL CHECK (kind IN ('SYSTEM', 'BUSINESS')),
    UNIQUE (code, kind)
);
COMMENT ON TABLE md_permission IS '接口权限目录，SYSTEM 权限仅允许授予系统角色';
CREATE TABLE md_role_permission (
    role_code varchar(64) NOT NULL,
    role_kind varchar(8) NOT NULL,
    permission_code varchar(80) NOT NULL,
    permission_kind varchar(8) NOT NULL,
    PRIMARY KEY (role_code, permission_code),
    FOREIGN KEY (role_code, role_kind) REFERENCES md_role (code, kind),
    FOREIGN KEY (permission_code, permission_kind) REFERENCES md_permission (code, kind),
    CHECK (role_kind = 'SYSTEM' OR permission_kind = 'BUSINESS')
);
COMMENT ON TABLE md_role_permission IS '复合外键保证类型真实，约束阻止业务角色获得系统权限';
CREATE TABLE md_subject_role (
    login_id varchar(128) NOT NULL CHECK (btrim(login_id) <> ''),
    role_code varchar(64) NOT NULL REFERENCES md_role (code),
    PRIMARY KEY (login_id, role_code)
);
COMMENT ON COLUMN md_subject_role.login_id IS 'Sa-Token 登录主体标识，独立于业务资料 md_user.id';

INSERT INTO md_role (code, name, kind) VALUES
    ('ADMIN', '系统管理员', 'SYSTEM'), ('USER_READER', '用户资料只读', 'BUSINESS');
INSERT INTO md_permission (code, name, kind) VALUES
    ('rbac:manage', '管理角色及授权', 'SYSTEM'),
    ('user:read', '查询用户资料', 'BUSINESS'),
    ('user:create', '创建用户资料', 'BUSINESS'),
    ('user:disable', '禁用业务用户', 'BUSINESS');
INSERT INTO md_role_permission (role_code, role_kind, permission_code, permission_kind)
SELECT 'ADMIN', 'SYSTEM', code, kind FROM md_permission;
INSERT INTO md_role_permission VALUES ('USER_READER', 'BUSINESS', 'user:read', 'BUSINESS');
-- admin 是会话中的固定主体标识；ADMIN_USERNAME 只影响登录凭证。
INSERT INTO md_subject_role VALUES ('admin', 'ADMIN');
