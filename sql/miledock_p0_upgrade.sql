-- MileDock / PostgreSQL 16，已有库一次性升级。先备份，暂停写入，整份执行。
-- 保留原角色。仅新补建的用户获得 user 角色。旧平台会话失效，上线同步清理相关缓存。
-- 新注册调用 public.md_register(username, password_hash, display_name)，禁止传明文。
BEGIN;
SET LOCAL search_path = pg_catalog, public;
SET LOCAL lock_timeout = '8s';
LOCK TABLE public.auth_app, public.auth_account, public.auth_account_subject,
 public.auth_account_identity, public.auth_account_identity_subject, public.sys_user,
 public.sys_role, public.sys_user_role, public.sys_menu, public.auth_session,
 public.app_resource IN SHARE ROW EXCLUSIVE MODE;

-- 1. 应用停用或删除时使历史会话失效
ALTER TABLE public.auth_app ADD COLUMN session_version bigint NOT NULL DEFAULT 1
    CONSTRAINT ck_auth_app_version CHECK (session_version > 0);

CREATE FUNCTION public.md_app_version() RETURNS trigger
LANGUAGE plpgsql SET search_path = pg_catalog, public AS $$
BEGIN
    IF NEW.session_version < OLD.session_version THEN
        RAISE EXCEPTION '应用会话版本不能降低';
    END IF;
    IF (OLD.status = 'ENABLED' AND NEW.status = 'DISABLED')
       OR (NOT OLD.deleted AND NEW.deleted) THEN
        NEW.session_version := greatest(NEW.session_version, OLD.session_version + 1);
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_md_app_version BEFORE UPDATE ON public.auth_app
FOR EACH ROW EXECUTE FUNCTION public.md_app_version();

-- 2. 迁移当前平台身份，保留原身份记录主键和历史关联
DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM public.auth_app WHERE app_key='MILEDOCK' AND NOT deleted
        AND subject_source='MILEDOCK' AND subject_scope='DEFAULT' AND subject_type='ACCOUNT')
    OR NOT EXISTS (SELECT FROM public.sys_role WHERE code='user' AND status='ENABLED' AND NOT deleted)
    THEN RAISE EXCEPTION '缺少原平台配置或普通角色'; END IF;
    IF EXISTS (SELECT FROM public.auth_account_subject s JOIN public.auth_account a ON a.id=s.account_id
        WHERE s.subject_source='MILEDOCK' AND s.subject_scope='DEFAULT' AND s.subject_type='ACCOUNT'
        AND NOT s.deleted AND s.status<>'UNBOUND'
        AND (s.subject_id<>s.account_id::text OR a.deleted OR a.status<>'ACTIVE'
        OR (EXISTS (SELECT FROM public.sys_user u WHERE u.account_id=a.id AND u.deleted)
        AND NOT EXISTS (SELECT FROM public.sys_user u WHERE u.account_id=a.id AND NOT u.deleted))))
    THEN RAISE EXCEPTION '存在异常账号、已删除用户或非标准身份，请先核对'; END IF;
END;
$$;

WITH added AS (
    INSERT INTO public.sys_user(account_id,code,name,status)
    SELECT s.account_id, 'md_' || s.account_id, '用户' || s.account_id,
           CASE WHEN s.status='ACTIVE' THEN 'ENABLED' ELSE 'DISABLED' END
    FROM public.auth_account_subject s
    WHERE s.subject_source='MILEDOCK' AND s.subject_scope='DEFAULT' AND s.subject_type='ACCOUNT'
      AND NOT s.deleted AND s.status<>'UNBOUND'
      AND NOT EXISTS (SELECT FROM public.sys_user u WHERE u.account_id=s.account_id AND NOT u.deleted)
    ORDER BY s.account_id RETURNING id
)
INSERT INTO public.sys_user_role(user_id,role_id)
SELECT added.id,r.id FROM added CROSS JOIN public.sys_role r
WHERE r.code='user' AND NOT r.deleted AND r.status='ENABLED';

UPDATE public.auth_session SET status='REVOKED', revoked_at=now(), revoke_reason='SUBJECT_CHANGED',update_time=now()
WHERE status='ACTIVE' AND NOT deleted AND app_id IN
    (SELECT id FROM public.auth_app WHERE app_key='MILEDOCK' AND NOT deleted);

UPDATE public.auth_account_subject s
SET subject_type='PLATFORM_USER',subject_id=u.id::text,session_version=s.session_version+1,update_time=now()
FROM public.sys_user u WHERE u.account_id=s.account_id AND NOT u.deleted
AND s.subject_source='MILEDOCK' AND s.subject_scope='DEFAULT' AND s.subject_type='ACCOUNT'
AND NOT s.deleted AND s.status<>'UNBOUND';
UPDATE public.auth_app SET subject_type='PLATFORM_USER',session_version=session_version+1,update_time=now()
WHERE app_key='MILEDOCK' AND NOT deleted;

-- 3. 平台身份同时匹配用户和账号。其他来源仍支持字符串主键
ALTER TABLE public.sys_user ADD CONSTRAINT uk_md_user_account UNIQUE(id,account_id);
ALTER TABLE public.auth_account_subject
    ADD COLUMN platform_user_id bigint GENERATED ALWAYS AS (
        CASE WHEN subject_source='MILEDOCK' AND subject_scope='DEFAULT' AND subject_type='PLATFORM_USER'
        THEN subject_id::bigint END
    ) STORED,
    ADD CONSTRAINT ck_md_subject_id CHECK (platform_user_id IS NULL OR subject_id=platform_user_id::text),
    ADD CONSTRAINT ck_md_old_subject CHECK (deleted OR status='UNBOUND' OR subject_source<>'MILEDOCK'
        OR subject_scope<>'DEFAULT' OR subject_type<>'ACCOUNT'),
    ADD CONSTRAINT fk_md_user_account FOREIGN KEY(platform_user_id,account_id)
        REFERENCES public.sys_user(id,account_id),
    ADD CONSTRAINT uk_md_subject_account UNIQUE(id,account_id);
CREATE UNIQUE INDEX uk_md_current_user ON public.auth_account_subject(account_id)
    WHERE platform_user_id IS NOT NULL AND NOT deleted AND status<>'UNBOUND';
ALTER TABLE public.auth_session ADD CONSTRAINT fk_md_session_subject
    FOREIGN KEY(account_subject_id,account_id) REFERENCES public.auth_account_subject(id,account_id);

-- 4. 用户名注册。由服务端规范化用户名、生成密码哈希，返回平台用户ID
CREATE FUNCTION public.md_register(p_username text,p_password_hash text,p_name text DEFAULT NULL)
RETURNS bigint LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog,public AS $$
DECLARE
    aid bigint; uid bigint; iid bigint; sid bigint; rid bigint;
BEGIN
    IF nullif(btrim(p_username),'') IS NULL OR nullif(btrim(p_password_hash),'') IS NULL
    THEN RAISE EXCEPTION '用户名和密码哈希必填'; END IF;
    PERFORM 1 FROM public.auth_app WHERE app_key='MILEDOCK' AND NOT deleted AND status='ENABLED'
        AND subject_type='PLATFORM_USER' AND subject_source='MILEDOCK' AND subject_scope='DEFAULT' FOR SHARE;
    IF NOT FOUND THEN RAISE EXCEPTION '平台未启用'; END IF;
    SELECT id INTO STRICT rid FROM public.sys_role WHERE code='user' AND NOT deleted AND status='ENABLED' FOR SHARE;
    INSERT INTO public.auth_account DEFAULT VALUES RETURNING id INTO aid;
    INSERT INTO public.auth_account_identity(account_id,identity_type,identity_scope,identifier)
        VALUES(aid,'USERNAME','DEFAULT',btrim(p_username)) RETURNING id INTO iid;
    INSERT INTO public.auth_account_credential(account_id,credential_type,credential_hash)
        VALUES(aid,'PASSWORD',p_password_hash);
    INSERT INTO public.sys_user(account_id,code,name,status)
        VALUES(aid,'md_'||aid,coalesce(nullif(btrim(p_name),''),'用户'||aid),'ENABLED') RETURNING id INTO uid;
    INSERT INTO public.auth_account_subject(account_id,subject_source,subject_scope,subject_type,subject_id,status,status_time)
        VALUES(aid,'MILEDOCK','DEFAULT','PLATFORM_USER',uid::text,'ACTIVE',now()) RETURNING id INTO sid;
    INSERT INTO public.auth_account_identity_subject(identity_id,account_subject_id) VALUES(iid,sid);
    INSERT INTO public.sys_user_role(user_id,role_id) VALUES(uid,rid);
    RETURN uid;
END;
$$;
REVOKE EXECUTE ON FUNCTION public.md_register(text,text,text) FROM PUBLIC;
-- 非对象所有者需按实际角色授权，并具备底层表及序列权限。
-- GRANT EXECUTE ON FUNCTION public.md_register(text,text,text) TO miledock_backend;

-- 5. 仅恢复原始菜单，不增加角色授权
UPDATE public.sys_menu SET visible=true,update_time=now()
WHERE NOT deleted AND status='ENABLED' AND NOT visible AND code IN (
    'top-home',
    'top-appcenter',
    'account-profile',
    'account-space',
    'account-appcenter',
    'account-app-access',
    'account-fav',
    'account-history',
    'account-data',
    'center-apps',
    'center-discover',
    'center-account',
    'center-preferences',
    'center-access');

-- 6. 父节点须为同一应用内的文件夹
ALTER TABLE public.app_resource
    ADD COLUMN parent_type varchar(16) GENERATED ALWAYS AS (
        CASE WHEN parent_id IS NOT NULL THEN 'FOLDER' END
    ) STORED,
    ADD CONSTRAINT uk_md_resource_type UNIQUE(id,app_id,resource_type),
    ADD CONSTRAINT fk_md_parent FOREIGN KEY(parent_id,app_id,parent_type)
        REFERENCES public.app_resource(id,app_id,resource_type),
    DROP CONSTRAINT fk_app_resource_parent;

-- 7. 表和字段注释

COMMENT ON TABLE public.sys_user_role IS '用户角色';
COMMENT ON COLUMN public.sys_user_role.id IS '主键ID';
COMMENT ON COLUMN public.sys_user_role.user_id IS '用户ID';
COMMENT ON COLUMN public.sys_user_role.role_id IS '角色ID';
COMMENT ON COLUMN public.sys_user_role.creator IS '创建人';
COMMENT ON COLUMN public.sys_user_role.create_time IS '创建时间';
COMMENT ON COLUMN public.sys_user_role.updater IS '更新人';
COMMENT ON COLUMN public.sys_user_role.update_time IS '更新时间';
COMMENT ON COLUMN public.sys_user_role.deleted IS '是否删除';

COMMENT ON TABLE public.sys_user IS '平台用户';
COMMENT ON COLUMN public.sys_user.id IS '主键ID';
COMMENT ON COLUMN public.sys_user.account_id IS '账号ID';
COMMENT ON COLUMN public.sys_user.code IS '用户编码';
COMMENT ON COLUMN public.sys_user.name IS '用户名称';
COMMENT ON COLUMN public.sys_user.avatar IS '头像';
COMMENT ON COLUMN public.sys_user.status IS '状态';
COMMENT ON COLUMN public.sys_user.remark IS '备注';
COMMENT ON COLUMN public.sys_user.creator IS '创建人';
COMMENT ON COLUMN public.sys_user.create_time IS '创建时间';
COMMENT ON COLUMN public.sys_user.updater IS '更新人';
COMMENT ON COLUMN public.sys_user.update_time IS '更新时间';
COMMENT ON COLUMN public.sys_user.deleted IS '是否删除';

COMMENT ON TABLE public.sys_role_permission IS '角色权限';
COMMENT ON COLUMN public.sys_role_permission.id IS '主键ID';
COMMENT ON COLUMN public.sys_role_permission.role_id IS '角色ID';
COMMENT ON COLUMN public.sys_role_permission.permission_id IS '权限ID';
COMMENT ON COLUMN public.sys_role_permission.creator IS '创建人';
COMMENT ON COLUMN public.sys_role_permission.create_time IS '创建时间';
COMMENT ON COLUMN public.sys_role_permission.updater IS '更新人';
COMMENT ON COLUMN public.sys_role_permission.update_time IS '更新时间';
COMMENT ON COLUMN public.sys_role_permission.deleted IS '是否删除';

COMMENT ON TABLE public.sys_role_menu IS '角色菜单';
COMMENT ON COLUMN public.sys_role_menu.id IS '主键ID';
COMMENT ON COLUMN public.sys_role_menu.role_id IS '角色ID';
COMMENT ON COLUMN public.sys_role_menu.menu_id IS '菜单ID';
COMMENT ON COLUMN public.sys_role_menu.creator IS '创建人';
COMMENT ON COLUMN public.sys_role_menu.create_time IS '创建时间';
COMMENT ON COLUMN public.sys_role_menu.updater IS '更新人';
COMMENT ON COLUMN public.sys_role_menu.update_time IS '更新时间';
COMMENT ON COLUMN public.sys_role_menu.deleted IS '是否删除';

COMMENT ON TABLE public.sys_role IS '系统角色';
COMMENT ON COLUMN public.sys_role.id IS '主键ID';
COMMENT ON COLUMN public.sys_role.code IS '角色编码';
COMMENT ON COLUMN public.sys_role.name IS '角色名称';
COMMENT ON COLUMN public.sys_role.status IS '状态';
COMMENT ON COLUMN public.sys_role.remark IS '备注';
COMMENT ON COLUMN public.sys_role.creator IS '创建人';
COMMENT ON COLUMN public.sys_role.create_time IS '创建时间';
COMMENT ON COLUMN public.sys_role.updater IS '更新人';
COMMENT ON COLUMN public.sys_role.update_time IS '更新时间';
COMMENT ON COLUMN public.sys_role.deleted IS '是否删除';

COMMENT ON TABLE public.sys_permission IS '操作权限';
COMMENT ON COLUMN public.sys_permission.id IS '主键ID';
COMMENT ON COLUMN public.sys_permission.code IS '权限编码';
COMMENT ON COLUMN public.sys_permission.name IS '权限名称';
COMMENT ON COLUMN public.sys_permission.status IS '状态';
COMMENT ON COLUMN public.sys_permission.remark IS '备注';
COMMENT ON COLUMN public.sys_permission.creator IS '创建人';
COMMENT ON COLUMN public.sys_permission.create_time IS '创建时间';
COMMENT ON COLUMN public.sys_permission.updater IS '更新人';
COMMENT ON COLUMN public.sys_permission.update_time IS '更新时间';
COMMENT ON COLUMN public.sys_permission.deleted IS '是否删除';

COMMENT ON TABLE public.sys_menu IS '系统菜单';
COMMENT ON COLUMN public.sys_menu.id IS '主键ID';
COMMENT ON COLUMN public.sys_menu.parent_id IS '上级菜单ID';
COMMENT ON COLUMN public.sys_menu.code IS '菜单编码';
COMMENT ON COLUMN public.sys_menu.name IS '菜单名称';
COMMENT ON COLUMN public.sys_menu.path IS '路由路径';
COMMENT ON COLUMN public.sys_menu.icon IS '图标';
COMMENT ON COLUMN public.sys_menu.permission_code IS '权限编码';
COMMENT ON COLUMN public.sys_menu.placement IS '展示位置';
COMMENT ON COLUMN public.sys_menu.group_name IS '分组名称';
COMMENT ON COLUMN public.sys_menu.requires_account IS '需要登录';
COMMENT ON COLUMN public.sys_menu.visible IS '是否显示';
COMMENT ON COLUMN public.sys_menu.sort IS '排序';
COMMENT ON COLUMN public.sys_menu.status IS '状态';
COMMENT ON COLUMN public.sys_menu.remark IS '备注';
COMMENT ON COLUMN public.sys_menu.creator IS '创建人';
COMMENT ON COLUMN public.sys_menu.create_time IS '创建时间';
COMMENT ON COLUMN public.sys_menu.updater IS '更新人';
COMMENT ON COLUMN public.sys_menu.update_time IS '更新时间';
COMMENT ON COLUMN public.sys_menu.deleted IS '是否删除';

COMMENT ON TABLE public.auth_session IS '登录会话';
COMMENT ON COLUMN public.auth_session.id IS '主键ID';
COMMENT ON COLUMN public.auth_session.account_id IS '账号ID';
COMMENT ON COLUMN public.auth_session.app_id IS '接入应用ID';
COMMENT ON COLUMN public.auth_session.account_subject_id IS '身份关联ID';
COMMENT ON COLUMN public.auth_session.policy_id IS '策略ID';
COMMENT ON COLUMN public.auth_session.session_id IS '会话标识';
COMMENT ON COLUMN public.auth_session.client_type IS '客户端类型';
COMMENT ON COLUMN public.auth_session.status IS '状态';
COMMENT ON COLUMN public.auth_session.account_version IS '账号版本';
COMMENT ON COLUMN public.auth_session.subject_version IS '身份版本';
COMMENT ON COLUMN public.auth_session.app_version IS '应用版本';
COMMENT ON COLUMN public.auth_session.created_at IS '签发时间';
COMMENT ON COLUMN public.auth_session.last_active_at IS '最后活跃时间';
COMMENT ON COLUMN public.auth_session.access_token_expire_at IS '访问令牌到期时间';
COMMENT ON COLUMN public.auth_session.refresh_token_expire_at IS '刷新令牌到期时间';
COMMENT ON COLUMN public.auth_session.revoked_at IS '撤销时间';
COMMENT ON COLUMN public.auth_session.revoke_reason IS '撤销原因';
COMMENT ON COLUMN public.auth_session.creator IS '创建人';
COMMENT ON COLUMN public.auth_session.create_time IS '创建时间';
COMMENT ON COLUMN public.auth_session.updater IS '更新人';
COMMENT ON COLUMN public.auth_session.update_time IS '更新时间';
COMMENT ON COLUMN public.auth_session.deleted IS '是否删除';

COMMENT ON TABLE public.auth_login_policy IS '登录策略';
COMMENT ON COLUMN public.auth_login_policy.id IS '主键ID';
COMMENT ON COLUMN public.auth_login_policy.app_id IS '接入应用ID';
COMMENT ON COLUMN public.auth_login_policy.code IS '策略编码';
COMMENT ON COLUMN public.auth_login_policy.name IS '策略名称';
COMMENT ON COLUMN public.auth_login_policy.auth_type IS '认证方式';
COMMENT ON COLUMN public.auth_login_policy.identity_type IS '标识类型';
COMMENT ON COLUMN public.auth_login_policy.configurable IS '允许配置';
COMMENT ON COLUMN public.auth_login_policy.policy_version IS '策略版本';
COMMENT ON COLUMN public.auth_login_policy.access_token_ttl IS '访问令牌有效期(秒)';
COMMENT ON COLUMN public.auth_login_policy.refresh_token_ttl IS '刷新令牌有效期(秒)';
COMMENT ON COLUMN public.auth_login_policy.require_perm IS '校验权限';
COMMENT ON COLUMN public.auth_login_policy.perm_system_code IS '权限系统编码';
COMMENT ON COLUMN public.auth_login_policy.callback_url IS '回调地址';
COMMENT ON COLUMN public.auth_login_policy.callback_on_refresh IS '刷新时回调';
COMMENT ON COLUMN public.auth_login_policy.captcha_required IS '需要验证码';
COMMENT ON COLUMN public.auth_login_policy.max_login_failures IS '失败次数上限';
COMMENT ON COLUMN public.auth_login_policy.lock_seconds IS '锁定时长(秒)';
COMMENT ON COLUMN public.auth_login_policy.status IS '状态';
COMMENT ON COLUMN public.auth_login_policy.creator IS '创建人';
COMMENT ON COLUMN public.auth_login_policy.create_time IS '创建时间';
COMMENT ON COLUMN public.auth_login_policy.updater IS '更新人';
COMMENT ON COLUMN public.auth_login_policy.update_time IS '更新时间';
COMMENT ON COLUMN public.auth_login_policy.deleted IS '是否删除';

COMMENT ON TABLE public.auth_login_log IS '登录日志';
COMMENT ON COLUMN public.auth_login_log.id IS '主键ID';
COMMENT ON COLUMN public.auth_login_log.account_id IS '账号ID';
COMMENT ON COLUMN public.auth_login_log.app_id IS '接入应用ID';
COMMENT ON COLUMN public.auth_login_log.policy_id IS '策略ID';
COMMENT ON COLUMN public.auth_login_log.account_subject_id IS '身份关联ID';
COMMENT ON COLUMN public.auth_login_log.identity_type IS '标识类型';
COMMENT ON COLUMN public.auth_login_log.identity_value IS '登录标识';
COMMENT ON COLUMN public.auth_login_log.auth_type IS '认证方式';
COMMENT ON COLUMN public.auth_login_log.result IS '登录结果';
COMMENT ON COLUMN public.auth_login_log.reason_code IS '原因编码';
COMMENT ON COLUMN public.auth_login_log.reason_message IS '原因说明';
COMMENT ON COLUMN public.auth_login_log.client_ip IS '客户端IP';
COMMENT ON COLUMN public.auth_login_log.user_agent IS '客户端信息';
COMMENT ON COLUMN public.auth_login_log.trace_id IS '链路ID';
COMMENT ON COLUMN public.auth_login_log.occurred_at IS '登录时间';
COMMENT ON COLUMN public.auth_login_log.creator IS '创建人';
COMMENT ON COLUMN public.auth_login_log.create_time IS '创建时间';
COMMENT ON COLUMN public.auth_login_log.updater IS '更新人';
COMMENT ON COLUMN public.auth_login_log.update_time IS '更新时间';
COMMENT ON COLUMN public.auth_login_log.deleted IS '是否删除';

COMMENT ON TABLE public.auth_app IS '认证应用';
COMMENT ON COLUMN public.auth_app.id IS '主键ID';
COMMENT ON COLUMN public.auth_app.app_key IS '应用编码';
COMMENT ON COLUMN public.auth_app.name IS '应用名称';
COMMENT ON COLUMN public.auth_app.description IS '应用描述';
COMMENT ON COLUMN public.auth_app.subject_source IS '身份来源';
COMMENT ON COLUMN public.auth_app.subject_scope IS '身份范围';
COMMENT ON COLUMN public.auth_app.subject_type IS '身份类型';
COMMENT ON COLUMN public.auth_app.lifecycle_manager IS '生命周期管理方';
COMMENT ON COLUMN public.auth_app.status IS '状态';
COMMENT ON COLUMN public.auth_app.creator IS '创建人';
COMMENT ON COLUMN public.auth_app.create_time IS '创建时间';
COMMENT ON COLUMN public.auth_app.updater IS '更新人';
COMMENT ON COLUMN public.auth_app.update_time IS '更新时间';
COMMENT ON COLUMN public.auth_app.deleted IS '是否删除';
COMMENT ON COLUMN public.auth_app.session_version IS '会话版本';

COMMENT ON TABLE public.auth_account_subject IS '业务身份';
COMMENT ON COLUMN public.auth_account_subject.id IS '主键ID';
COMMENT ON COLUMN public.auth_account_subject.account_id IS '账号ID';
COMMENT ON COLUMN public.auth_account_subject.subject_source IS '身份来源';
COMMENT ON COLUMN public.auth_account_subject.subject_scope IS '身份范围';
COMMENT ON COLUMN public.auth_account_subject.subject_type IS '身份类型';
COMMENT ON COLUMN public.auth_account_subject.subject_id IS '业务用户ID';
COMMENT ON COLUMN public.auth_account_subject.status IS '状态';
COMMENT ON COLUMN public.auth_account_subject.status_time IS '状态变更时间';
COMMENT ON COLUMN public.auth_account_subject.session_version IS '会话版本';
COMMENT ON COLUMN public.auth_account_subject.creator IS '创建人';
COMMENT ON COLUMN public.auth_account_subject.create_time IS '创建时间';
COMMENT ON COLUMN public.auth_account_subject.updater IS '更新人';
COMMENT ON COLUMN public.auth_account_subject.update_time IS '更新时间';
COMMENT ON COLUMN public.auth_account_subject.deleted IS '是否删除';
COMMENT ON COLUMN public.auth_account_subject.platform_user_id IS '平台用户ID';

COMMENT ON TABLE public.auth_account_identity_subject IS '标识身份关联';
COMMENT ON COLUMN public.auth_account_identity_subject.id IS '主键ID';
COMMENT ON COLUMN public.auth_account_identity_subject.identity_id IS '标识ID';
COMMENT ON COLUMN public.auth_account_identity_subject.account_subject_id IS '身份关联ID';
COMMENT ON COLUMN public.auth_account_identity_subject.creator IS '创建人';
COMMENT ON COLUMN public.auth_account_identity_subject.create_time IS '创建时间';
COMMENT ON COLUMN public.auth_account_identity_subject.updater IS '更新人';
COMMENT ON COLUMN public.auth_account_identity_subject.update_time IS '更新时间';
COMMENT ON COLUMN public.auth_account_identity_subject.deleted IS '是否删除';

COMMENT ON TABLE public.auth_account_identity IS '登录标识';
COMMENT ON COLUMN public.auth_account_identity.id IS '主键ID';
COMMENT ON COLUMN public.auth_account_identity.account_id IS '账号ID';
COMMENT ON COLUMN public.auth_account_identity.identity_type IS '标识类型';
COMMENT ON COLUMN public.auth_account_identity.identity_scope IS '标识范围';
COMMENT ON COLUMN public.auth_account_identity.identifier IS '标识值';
COMMENT ON COLUMN public.auth_account_identity.verified IS '是否已验证';
COMMENT ON COLUMN public.auth_account_identity.verified_time IS '验证时间';
COMMENT ON COLUMN public.auth_account_identity.creator IS '创建人';
COMMENT ON COLUMN public.auth_account_identity.create_time IS '创建时间';
COMMENT ON COLUMN public.auth_account_identity.updater IS '更新人';
COMMENT ON COLUMN public.auth_account_identity.update_time IS '更新时间';
COMMENT ON COLUMN public.auth_account_identity.deleted IS '是否删除';

COMMENT ON TABLE public.auth_account_credential IS '认证凭据';
COMMENT ON COLUMN public.auth_account_credential.id IS '主键ID';
COMMENT ON COLUMN public.auth_account_credential.account_id IS '账号ID';
COMMENT ON COLUMN public.auth_account_credential.credential_type IS '凭据类型';
COMMENT ON COLUMN public.auth_account_credential.credential_hash IS '凭据哈希';
COMMENT ON COLUMN public.auth_account_credential.status IS '状态';
COMMENT ON COLUMN public.auth_account_credential.version IS '凭据版本';
COMMENT ON COLUMN public.auth_account_credential.changed_time IS '变更时间';
COMMENT ON COLUMN public.auth_account_credential.creator IS '创建人';
COMMENT ON COLUMN public.auth_account_credential.create_time IS '创建时间';
COMMENT ON COLUMN public.auth_account_credential.updater IS '更新人';
COMMENT ON COLUMN public.auth_account_credential.update_time IS '更新时间';
COMMENT ON COLUMN public.auth_account_credential.deleted IS '是否删除';

COMMENT ON TABLE public.auth_account IS '统一账号';
COMMENT ON COLUMN public.auth_account.id IS '主键ID';
COMMENT ON COLUMN public.auth_account.status IS '账号状态';
COMMENT ON COLUMN public.auth_account.security_status IS '安全状态';
COMMENT ON COLUMN public.auth_account.locked_until IS '锁定截止时间';
COMMENT ON COLUMN public.auth_account.session_version IS '会话版本';
COMMENT ON COLUMN public.auth_account.cancelled_time IS '注销时间';
COMMENT ON COLUMN public.auth_account.creator IS '创建人';
COMMENT ON COLUMN public.auth_account.create_time IS '创建时间';
COMMENT ON COLUMN public.auth_account.updater IS '更新人';
COMMENT ON COLUMN public.auth_account.update_time IS '更新时间';
COMMENT ON COLUMN public.auth_account.deleted IS '是否删除';

COMMENT ON TABLE public.app_resource IS '应用资源';
COMMENT ON COLUMN public.app_resource.id IS '主键ID';
COMMENT ON COLUMN public.app_resource.app_id IS '应用ID';
COMMENT ON COLUMN public.app_resource.parent_id IS '父目录ID';
COMMENT ON COLUMN public.app_resource.resource_type IS '资源类型';
COMMENT ON COLUMN public.app_resource.name IS '资源名称';
COMMENT ON COLUMN public.app_resource.file_extension IS '扩展名';
COMMENT ON COLUMN public.app_resource.mime_type IS '媒体类型';
COMMENT ON COLUMN public.app_resource.file_size IS '文件大小(字节)';
COMMENT ON COLUMN public.app_resource.storage_provider IS '存储服务';
COMMENT ON COLUMN public.app_resource.storage_key IS '存储键';
COMMENT ON COLUMN public.app_resource.file_hash IS '文件哈希';
COMMENT ON COLUMN public.app_resource.parse_status IS '解析状态';
COMMENT ON COLUMN public.app_resource.error_message IS '错误信息';
COMMENT ON COLUMN public.app_resource.sort_order IS '排序';
COMMENT ON COLUMN public.app_resource.creator IS '创建人';
COMMENT ON COLUMN public.app_resource.create_time IS '创建时间';
COMMENT ON COLUMN public.app_resource.updater IS '更新人';
COMMENT ON COLUMN public.app_resource.update_time IS '更新时间';
COMMENT ON COLUMN public.app_resource.deleted IS '是否删除';
COMMENT ON COLUMN public.app_resource.parent_type IS '父节点类型';

COMMENT ON TABLE public.app_document_chunk IS '文档切片';
COMMENT ON COLUMN public.app_document_chunk.id IS '主键ID';
COMMENT ON COLUMN public.app_document_chunk.app_id IS '应用ID';
COMMENT ON COLUMN public.app_document_chunk.resource_id IS '资源ID';
COMMENT ON COLUMN public.app_document_chunk.chunk_index IS '切片序号';
COMMENT ON COLUMN public.app_document_chunk.content IS '切片内容';
COMMENT ON COLUMN public.app_document_chunk.token_count IS '词元数量';
COMMENT ON COLUMN public.app_document_chunk.start_offset IS '起始偏移';
COMMENT ON COLUMN public.app_document_chunk.end_offset IS '结束偏移';
COMMENT ON COLUMN public.app_document_chunk.embedding IS '文本向量';
COMMENT ON COLUMN public.app_document_chunk.creator IS '创建人';
COMMENT ON COLUMN public.app_document_chunk.create_time IS '创建时间';
COMMENT ON COLUMN public.app_document_chunk.updater IS '更新人';
COMMENT ON COLUMN public.app_document_chunk.update_time IS '更新时间';
COMMENT ON COLUMN public.app_document_chunk.deleted IS '是否删除';

COMMENT ON TABLE public.app_application IS '用户应用';
COMMENT ON COLUMN public.app_application.id IS '主键ID';
COMMENT ON COLUMN public.app_application.owner_id IS '所有者用户ID';
COMMENT ON COLUMN public.app_application.app_code IS '应用编码';
COMMENT ON COLUMN public.app_application.name IS '应用名称';
COMMENT ON COLUMN public.app_application.description IS '应用描述';
COMMENT ON COLUMN public.app_application.icon IS '图标';
COMMENT ON COLUMN public.app_application.status IS '状态';
COMMENT ON COLUMN public.app_application.storage_limit IS '容量上限(字节)';
COMMENT ON COLUMN public.app_application.creator IS '创建人';
COMMENT ON COLUMN public.app_application.create_time IS '创建时间';
COMMENT ON COLUMN public.app_application.updater IS '更新人';
COMMENT ON COLUMN public.app_application.update_time IS '更新时间';
COMMENT ON COLUMN public.app_application.deleted IS '是否删除';

COMMENT ON TABLE public.app_access_log IS '应用访问日志';
COMMENT ON COLUMN public.app_access_log.id IS '主键ID';
COMMENT ON COLUMN public.app_access_log.app_id IS '应用ID';
COMMENT ON COLUMN public.app_access_log.access_key_id IS '密钥ID';
COMMENT ON COLUMN public.app_access_log.protocol IS '协议';
COMMENT ON COLUMN public.app_access_log.action IS '操作';
COMMENT ON COLUMN public.app_access_log.result IS '结果';
COMMENT ON COLUMN public.app_access_log.http_status IS 'HTTP状态码';
COMMENT ON COLUMN public.app_access_log.latency_ms IS '耗时(毫秒)';
COMMENT ON COLUMN public.app_access_log.client_ip IS '客户端IP';
COMMENT ON COLUMN public.app_access_log.trace_id IS '链路ID';
COMMENT ON COLUMN public.app_access_log.error_message IS '错误信息';
COMMENT ON COLUMN public.app_access_log.request_time IS '请求时间';
COMMENT ON COLUMN public.app_access_log.creator IS '创建人';
COMMENT ON COLUMN public.app_access_log.create_time IS '创建时间';
COMMENT ON COLUMN public.app_access_log.updater IS '更新人';
COMMENT ON COLUMN public.app_access_log.update_time IS '更新时间';
COMMENT ON COLUMN public.app_access_log.deleted IS '是否删除';

COMMENT ON TABLE public.app_access_key IS '应用密钥';
COMMENT ON COLUMN public.app_access_key.id IS '主键ID';
COMMENT ON COLUMN public.app_access_key.app_id IS '应用ID';
COMMENT ON COLUMN public.app_access_key.key_name IS '密钥名称';
COMMENT ON COLUMN public.app_access_key.key_type IS '密钥类型';
COMMENT ON COLUMN public.app_access_key.key_prefix IS '密钥前缀';
COMMENT ON COLUMN public.app_access_key.secret_hash IS '密钥哈希';
COMMENT ON COLUMN public.app_access_key.status IS '状态';
COMMENT ON COLUMN public.app_access_key.expire_time IS '过期时间';
COMMENT ON COLUMN public.app_access_key.last_used_time IS '最后使用时间';
COMMENT ON COLUMN public.app_access_key.creator IS '创建人';
COMMENT ON COLUMN public.app_access_key.create_time IS '创建时间';
COMMENT ON COLUMN public.app_access_key.updater IS '更新人';
COMMENT ON COLUMN public.app_access_key.update_time IS '更新时间';
COMMENT ON COLUMN public.app_access_key.deleted IS '是否删除';

COMMIT;

-- 升级后核对
SELECT (SELECT count(*) FROM public.sys_user WHERE NOT deleted) AS users,
       (SELECT count(*) FROM public.auth_account_subject WHERE platform_user_id IS NOT NULL AND NOT deleted AND status='ACTIVE') AS active_subjects,
       (SELECT count(*) FROM public.sys_menu WHERE visible AND NOT deleted AND status='ENABLED') AS visible_menus;
