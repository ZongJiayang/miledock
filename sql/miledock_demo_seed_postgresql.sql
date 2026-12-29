-- MileDock 演示数据。适用于已导入 public 表结构的 PostgreSQL 数据库。
-- 整份执行。已有同名平台账号会同步密码及内置角色，因此仅用于开发或演示库。
BEGIN;

-- 同一数据库内串行执行本脚本，避免并发初始化时重复创建账号。
SELECT pg_advisory_xact_lock(hashtext('miledock_demo_seed'));

INSERT INTO public.auth_app (app_key, name, subject_source, subject_scope, subject_type, lifecycle_manager)
VALUES ('MILEDOCK', 'MileDock 认证中心', 'MILEDOCK', 'DEFAULT', 'PLATFORM_USER', 'AUTH')
ON CONFLICT (app_key) WHERE NOT deleted DO NOTHING;

INSERT INTO public.auth_login_policy (app_id, code, name, auth_type, identity_type, configurable)
SELECT id, 'PASSWORD', '用户名密码登录', 'PASSWORD', 'USERNAME', false
FROM public.auth_app
WHERE app_key = 'MILEDOCK' AND NOT deleted
ON CONFLICT (app_id, code) WHERE NOT deleted DO NOTHING;

INSERT INTO public.sys_role (code, name, status)
VALUES ('super_admin', '超级管理员', 'ENABLED'),
       ('admin', '管理员', 'ENABLED'),
       ('user', '普通用户', 'ENABLED')
ON CONFLICT (code) WHERE NOT deleted DO NOTHING;

-- 用临时表限定本批菜单与权限的授权范围，避免误授已有自定义资源。
CREATE TEMP TABLE md_demo_menu ON COMMIT DROP AS
SELECT parent_id, code, name, path, icon, permission_code, placement, group_name,
       requires_account, visible, sort, status
FROM public.sys_menu WITH NO DATA;

INSERT INTO md_demo_menu VALUES
  (0,'top-home','个人空间','/home','grid',NULL,'TOP',NULL,false,true,10,'ENABLED'),
  (0,'top-appcenter','应用中心','/appcenter','box',NULL,'TOP',NULL,false,true,20,'ENABLED'),
  (0,'account-profile','个人信息','/profile','edit',NULL,'ACCOUNT',NULL,true,true,10,'ENABLED'),
  (0,'account-space','作品主页','/space','compass',NULL,'ACCOUNT',NULL,false,true,20,'ENABLED'),
  (0,'account-appcenter','应用中心','/appcenter','grid',NULL,'ACCOUNT',NULL,false,true,30,'ENABLED'),
  (0,'account-app-access','应用接入管理','/appAccess','gear','auth:app:query','ACCOUNT',NULL,true,true,40,'ENABLED'),
  (0,'account-fav','我的收藏','/fav','heart',NULL,'ACCOUNT',NULL,false,true,50,'ENABLED'),
  (0,'account-history','使用记录','/history','clock',NULL,'ACCOUNT',NULL,false,true,60,'ENABLED'),
  (0,'account-data','数据与备份','/data','box',NULL,'ACCOUNT',NULL,false,true,70,'ENABLED'),
  (0,'center-apps','我的应用','/appcenter','grid',NULL,'APPCENTER','探索与创造',false,true,10,'ENABLED'),
  (0,'center-discover','发现灵感','/appcenter?section=discover','compass',NULL,'APPCENTER','探索与创造',false,true,20,'ENABLED'),
  (0,'center-account','账号与安全','/appcenter?section=account','user',NULL,'APPCENTER','个人设置',false,true,10,'ENABLED'),
  (0,'center-preferences','偏好设置','/appcenter?section=preferences','gear',NULL,'APPCENTER','个人设置',false,true,20,'ENABLED'),
  (0,'center-access','应用接入管理','/appAccess','gear','auth:app:query','APPCENTER','系统管理',true,true,10,'ENABLED'),
  (0,'center-system-users','用户管理','/systemUsers','user','system:user:query','APPCENTER','系统管理',true,true,20,'ENABLED'),
  (0,'center-system-roles','角色管理','/systemRoles','layers','system:role:query','APPCENTER','系统管理',true,true,30,'ENABLED'),
  (0,'center-system-permissions','权限管理','/systemPermissions','shield','system:permission:query','APPCENTER','系统管理',true,true,40,'ENABLED'),
  (0,'center-system-menus','菜单管理','/systemMenus','menu','system:menu:query','APPCENTER','系统管理',true,true,50,'ENABLED');

-- 同步现有菜单的路由与展示配置，保留运营人员设置的启停和可见状态。
INSERT INTO public.sys_menu AS m
    (parent_id, code, name, path, icon, permission_code, placement, group_name,
     requires_account, visible, sort, status)
SELECT parent_id, code, name, path, icon, permission_code, placement, group_name,
       requires_account, visible, sort, status
FROM md_demo_menu
ON CONFLICT (code) WHERE NOT deleted DO UPDATE SET
    parent_id = excluded.parent_id, name = excluded.name, path = excluded.path,
    icon = excluded.icon, permission_code = excluded.permission_code, placement = excluded.placement,
    group_name = excluded.group_name, requires_account = excluded.requires_account,
    sort = excluded.sort, update_time = now()
WHERE (m.parent_id, m.name, m.path, m.icon, m.permission_code, m.placement,
       m.group_name, m.requires_account, m.sort)
    IS DISTINCT FROM
      (excluded.parent_id, excluded.name, excluded.path, excluded.icon, excluded.permission_code,
       excluded.placement, excluded.group_name, excluded.requires_account, excluded.sort);

CREATE TEMP TABLE md_demo_permission ON COMMIT DROP AS
SELECT code, name, status FROM public.sys_permission WITH NO DATA;

INSERT INTO md_demo_permission VALUES
  -- system:user 用户管理
  ('system:user:query',        '查询系统用户',   'ENABLED'),
  ('system:user:create',       '新增系统用户',   'ENABLED'),
  ('system:user:update',       '编辑系统用户',   'ENABLED'),
  ('system:user:delete',       '删除系统用户',   'ENABLED'),
  ('system:user:update-status','变更用户状态',   'ENABLED'),
  -- system:role 角色管理
  ('system:role:query',        '查询角色',       'ENABLED'),
  ('system:role:create',       '新增角色',       'ENABLED'),
  ('system:role:update',       '编辑角色',       'ENABLED'),
  ('system:role:delete',       '删除角色',       'ENABLED'),
  ('system:role:update-status','变更角色状态',   'ENABLED'),
  -- system:permission 权限与授权
  ('system:permission:query',               '查询权限与授权', 'ENABLED'),
  ('system:permission:create',              '新增权限',       'ENABLED'),
  ('system:permission:update',              '编辑权限',       'ENABLED'),
  ('system:permission:delete',              '删除权限',       'ENABLED'),
  ('system:permission:update-status',       '变更权限状态',   'ENABLED'),
  ('system:permission:assign-user-role',    '分配用户角色',   'ENABLED'),
  ('system:permission:assign-role-permission','分配角色权限', 'ENABLED'),
  -- system:menu 菜单配置（与 sys_menu_postgresql.sql 保持一致）
  ('system:menu:query',        '查询系统菜单',   'ENABLED'),
  ('system:menu:create',       '新增系统菜单',   'ENABLED'),
  ('system:menu:update',       '编辑系统菜单',   'ENABLED'),
  ('system:menu:delete',       '删除系统菜单',   'ENABLED'),
  ('system:menu:update-status','变更菜单状态',   'ENABLED'),
  -- auth:app 应用接入（前端菜单 account-app-access / center-access 挂此权限码）
  ('auth:app:query',              '查询应用',     'ENABLED'),
  ('auth:app:create',             '登记应用',     'ENABLED'),
  ('auth:app:update',             '修改应用',     'ENABLED'),
  ('auth:app:update-status',      '启停应用',     'ENABLED'),
  ('auth:app:update-login-policy','配置登录策略', 'ENABLED');

INSERT INTO public.sys_permission (code, name, status)
SELECT code, name, status FROM md_demo_permission
ON CONFLICT (code) WHERE NOT deleted DO NOTHING;

-- 超级管理员获得本批全部权限，系统管理员沿用后台日常管理权限。
INSERT INTO public.sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM public.sys_role r
CROSS JOIN md_demo_permission seed
JOIN public.sys_permission p ON p.code = seed.code AND NOT p.deleted AND p.status = 'ENABLED'
WHERE NOT r.deleted AND r.status = 'ENABLED'
  AND (r.code = 'super_admin' OR (r.code = 'admin' AND p.code IN (
    'system:user:query','system:user:create','system:user:update','system:user:update-status',
    'system:role:query','system:role:create','system:role:update','system:role:update-status',
    'system:permission:query','system:permission:assign-user-role','system:permission:assign-role-permission',
    'system:menu:query','system:menu:create','system:menu:update','system:menu:update-status',
    'auth:app:query','auth:app:create','auth:app:update','auth:app:update-status','auth:app:update-login-policy'
  )))
ON CONFLICT (role_id, permission_id) WHERE NOT deleted DO NOTHING;

-- requires_account 只限制游客，普通登录用户也应获得「个人信息」等无需管理权限的菜单。
INSERT INTO public.sys_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM public.sys_role r
CROSS JOIN md_demo_menu seed
JOIN public.sys_menu m ON m.code = seed.code AND NOT m.deleted AND m.status = 'ENABLED'
WHERE NOT r.deleted AND r.status = 'ENABLED'
  AND (r.code IN ('super_admin', 'admin') OR (r.code = 'user' AND m.permission_code IS NULL))
ON CONFLICT (role_id, menu_id) WHERE NOT deleted DO NOTHING;

DO $seed$
DECLARE
    entry record;
    v_identity_id bigint;
    v_account_id bigint;
    v_user_id bigint;
    v_subject_id bigint;
    target_role_id bigint;
    changed_credential_id bigint;
    new_account boolean;
BEGIN
    IF NOT EXISTS (
        SELECT FROM public.auth_app a JOIN public.auth_login_policy p ON p.app_id = a.id
        WHERE a.app_key = 'MILEDOCK' AND a.status = 'ENABLED' AND NOT a.deleted
          AND a.subject_source = 'MILEDOCK' AND a.subject_scope = 'DEFAULT' AND a.subject_type = 'PLATFORM_USER'
          AND p.code = 'PASSWORD' AND p.auth_type = 'PASSWORD' AND p.identity_type = 'USERNAME'
          AND p.status = 'ENABLED' AND NOT p.deleted
    ) THEN
        RAISE EXCEPTION 'MileDock 平台用户名密码登录策略不可用';
    END IF;

    -- 每个账号使用独立随机盐，哈希格式与后端 PasswordHasher 一致。
    FOR entry IN SELECT * FROM (VALUES
        ('admin', '超级管理员', 'super_admin', 'pbkdf2-sha256$600000$II1nKTP7ZvBJMA6+W1IXCA==$+uYIbZHZgjEqHkoTF+gbJv6CTIgzp+y5ZqFY66m51AU='),
        ('sysAdmin', '系统管理员', 'admin', 'pbkdf2-sha256$600000$6twqZWab5Ol9Q+NL8GL/0g==$uBh0JKh/4hqjMKk9CrKCFBas81XI5dAN9DIbh+yFd0A='),
        ('user', '普通用户', 'user', 'pbkdf2-sha256$600000$1DXTXMUyge5BK6FfxFmNrg==$HjWjlW97z6UTsQvTBfx2IRTK4A/JN1ZcdpjJijj+gmo=')
    ) AS seed(username, display_name, role_code, password_hash)
    LOOP
        SELECT r.id INTO STRICT target_role_id
        FROM public.sys_role r
        WHERE r.code = entry.role_code AND r.status = 'ENABLED' AND NOT r.deleted;

        SELECT i.id, i.account_id INTO v_identity_id, v_account_id
        FROM public.auth_account_identity i
        WHERE i.identity_type = 'USERNAME' AND i.identity_scope = 'DEFAULT'
          AND i.identifier = entry.username AND NOT i.deleted;
        new_account := NOT FOUND;

        IF new_account THEN
            -- 按平台注册流程串起账号、登录标识、用户及平台身份，兼容只导出表结构的数据库。
            INSERT INTO public.auth_account DEFAULT VALUES RETURNING id INTO v_account_id;
            INSERT INTO public.auth_account_identity (account_id, identity_type, identity_scope, identifier)
            VALUES (v_account_id, 'USERNAME', 'DEFAULT', entry.username) RETURNING id INTO v_identity_id;
            INSERT INTO public.sys_user (account_id, code, name, status)
            VALUES (v_account_id, 'md_' || v_account_id, entry.display_name, 'ENABLED') RETURNING id INTO v_user_id;
            INSERT INTO public.auth_account_subject
                (account_id, subject_source, subject_scope, subject_type, subject_id)
            VALUES (v_account_id, 'MILEDOCK', 'DEFAULT', 'PLATFORM_USER', v_user_id::text)
            RETURNING id INTO v_subject_id;
            INSERT INTO public.auth_account_identity_subject (identity_id, account_subject_id)
            VALUES (v_identity_id, v_subject_id);
        ELSE
            -- 现有用户名必须已关联启用的平台用户，避免接管外部身份或重新启用禁用账号。
            SELECT u.id INTO v_user_id
            FROM public.auth_account a
            JOIN public.sys_user u ON u.account_id = a.id AND NOT u.deleted AND u.status = 'ENABLED'
            JOIN public.auth_account_subject s ON s.platform_user_id = u.id AND s.account_id = a.id
                AND NOT s.deleted AND s.status = 'ACTIVE'
            JOIN public.auth_account_identity_subject l ON l.account_subject_id = s.id AND NOT l.deleted
            WHERE a.id = v_account_id AND l.identity_id = v_identity_id
              AND NOT a.deleted AND a.status = 'ACTIVE' AND a.security_status = 'NORMAL'
              AND (a.locked_until IS NULL OR a.locked_until <= now())
            FOR UPDATE OF a, u;
            IF NOT FOUND THEN
                RAISE EXCEPTION '用户名 % 已存在，但没有可用的平台用户身份', entry.username;
            END IF;
        END IF;

        INSERT INTO public.auth_account_credential AS c (account_id, credential_type, credential_hash)
        VALUES (v_account_id, 'PASSWORD', entry.password_hash)
        ON CONFLICT (account_id, credential_type) DO UPDATE SET
            credential_hash = excluded.credential_hash, status = 'ENABLED', version = c.version + 1,
            changed_time = now(), update_time = now()
        WHERE c.credential_hash IS DISTINCT FROM excluded.credential_hash OR c.status <> 'ENABLED'
        RETURNING id INTO changed_credential_id;

        IF NOT new_account AND changed_credential_id IS NOT NULL THEN
            -- 密码实际变更后提高账号会话版本，使已有会话失效。
            UPDATE public.auth_account a
            SET session_version = a.session_version + 1, update_time = now()
            WHERE a.id = v_account_id;
        END IF;

        -- 三个示例账号分别使用指定的内置角色，已有自定义角色交由管理员维护。
        UPDATE public.sys_user_role ur SET deleted = true, update_time = now()
        FROM public.sys_role r
        WHERE ur.user_id = v_user_id AND NOT ur.deleted AND r.id = ur.role_id
          AND r.code IN ('super_admin', 'admin', 'user') AND r.id <> target_role_id;
        INSERT INTO public.sys_user_role (user_id, role_id) VALUES (v_user_id, target_role_id)
        ON CONFLICT DO NOTHING;
    END LOOP;
END
$seed$;

COMMIT;
