-- RBAC 初始化种子：sys_role / sys_permission / sys_role_permission
-- 前置条件：已执行 rbac_postgresql.sql 建五张 sys_ 表，且 auth_account 中已有管理员账号。
-- 执行前请将下方示例管理员的用户主键替换为真实 sys_user.id（先按 account_id 插入 sys_user 或从现有数据确认）。
-- 本脚本幂等：重复执行不重复插入未删除记录。

BEGIN;

-- 内置角色（编码与 RoleCodes 保持一致）
INSERT INTO public.sys_role (code, name, status, remark)
VALUES
  ('super_admin', '超级管理员', 'ENABLED', '内置角色，权限集合由代码保护，种子授予全部权限'),
  ('admin', '管理员', 'ENABLED', '内置角色'),
  ('user', '普通用户', 'ENABLED', '内置角色')
ON CONFLICT DO NOTHING;

-- 权限定义（与各模块 constant.permission 常量一致）
INSERT INTO public.sys_permission (code, name, status)
VALUES
  ('system:user:query', '查询系统用户', 'ENABLED'),
  ('system:user:create', '新增系统用户', 'ENABLED'),
  ('system:user:update', '编辑系统用户', 'ENABLED'),
  ('system:user:delete', '删除系统用户', 'ENABLED'),
  ('system:user:update-status', '变更用户状态', 'ENABLED'),
  ('system:role:query', '查询角色', 'ENABLED'),
  ('system:role:create', '新增角色', 'ENABLED'),
  ('system:role:update', '编辑角色', 'ENABLED'),
  ('system:role:delete', '删除角色', 'ENABLED'),
  ('system:role:update-status', '变更角色状态', 'ENABLED'),
  ('system:permission:query', '查询权限与授权', 'ENABLED'),
  ('system:permission:create', '新增权限', 'ENABLED'),
  ('system:permission:update', '编辑权限', 'ENABLED'),
  ('system:permission:delete', '删除权限', 'ENABLED'),
  ('system:permission:update-status', '变更权限状态', 'ENABLED'),
  ('system:permission:assign-user-role', '分配用户角色', 'ENABLED'),
  ('system:permission:assign-role-permission', '分配角色权限', 'ENABLED'),
  ('auth:app:query', '查询应用', 'ENABLED'),
  ('auth:app:create', '登记应用', 'ENABLED'),
  ('auth:app:update', '修改应用', 'ENABLED'),
  ('auth:app:update-status', '启停应用', 'ENABLED'),
  ('auth:app:update-login-policy', '配置登录策略', 'ENABLED')
ON CONFLICT DO NOTHING;

-- super_admin 授予全部已启用权限（代码层禁止通过接口改写该角色权限集合）
INSERT INTO public.sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM public.sys_role r
JOIN public.sys_permission p ON NOT p.deleted AND p.status = 'ENABLED'
WHERE r.code = 'super_admin' AND NOT r.deleted
  AND NOT EXISTS (
    SELECT 1 FROM public.sys_role_permission rp
    WHERE rp.role_id = r.id AND rp.permission_id = p.id AND NOT rp.deleted
  );

-- admin 授予查询与新增用户等日常管理权限（按需增删）
INSERT INTO public.sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM public.sys_role r
JOIN public.sys_permission p ON p.code IN (
  'system:user:query', 'system:user:create',
  'system:role:query', 'system:permission:query',
  'auth:app:query'
) AND NOT p.deleted AND p.status = 'ENABLED'
WHERE r.code = 'admin' AND NOT r.deleted
  AND NOT EXISTS (
    SELECT 1 FROM public.sys_role_permission rp
    WHERE rp.role_id = r.id AND rp.permission_id = p.id AND NOT rp.deleted
  );

COMMIT;

-- 绑定示例（执行前替换管理员账号ID与用户编码，并确认 auth_account 中账号为 ACTIVE）：
/*
INSERT INTO public.sys_user (account_id, code, name, status)
VALUES (<管理员的auth_account.id>, 'admin', '管理员', 'ENABLED')
ON CONFLICT DO NOTHING;

INSERT INTO public.sys_user_role (user_id, role_id)
SELECT u.id, r.id
FROM public.sys_user u, public.sys_role r
WHERE u.account_id = <管理员的auth_account.id> AND NOT u.deleted
  AND r.code = 'super_admin' AND NOT r.deleted
  AND NOT EXISTS (
    SELECT 1 FROM public.sys_user_role ur
    WHERE ur.user_id = u.id AND ur.role_id = r.id AND NOT ur.deleted
  );
*/
