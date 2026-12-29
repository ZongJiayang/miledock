-- ============================================================
-- RBAC 一批数据：与 mileweb 当前前端菜单/路由完全对齐
-- 前置：已执行 sql/miledock.sql 建 auth_* 表、rbac 建 sys_user/sys_role/sys_permission/sys_user_role/sys_role_permission，
--       及 sql/sys_menu_postgresql.sql 建 sys_menu/sys_role_menu 并已插入 14 项工作台菜单种子。
-- 执行顺序：本脚本可独立幂等执行；若 sys_menu 种子未执行，请先执行 sys_menu_postgresql.sql。
-- 本脚本幂等：角色/权限/菜单按编码 ON CONFLICT DO NOTHING，关联用 NOT EXISTS 防重复。
--
-- 数据范围：
--  1) 角色 3 个（内置）：super_admin 超级管理员、admin 管理员、user 普通用户
--  2) 权限 27 个：system:user(5) + system:role(5) + system:permission(7) + system:menu(5) + auth:app(5)
--  3) 角色权限：super_admin=27 全部；admin=日常管理子集(20)；user=无管理权限(0，靠前端 requiresAccount/游客兜底)
--  4) 角色菜单：super_admin=14 全部；admin=14 全部；user=11 公开项（排除 requires_account 或带 permission_code 的项）
--  5) 示例用户 3 个：按 auth_account.id=1/6/7 绑定（不存在时自动跳过，不建假账号），分别授 super_admin/admin/user
-- ============================================================

BEGIN;

-- ---------- 1. 角色 sys_role ----------
INSERT INTO public.sys_role (code, name, status, remark) VALUES
  ('super_admin', '超级管理员', 'ENABLED', '内置角色，权限集合由代码保护，种子授予全部权限与全部菜单'),
  ('admin',       '管理员',     'ENABLED', '内置角色，日常系统管理与应用接入管理'),
  ('user',        '普通用户',   'ENABLED', '内置角色，工作台公开菜单')
ON CONFLICT DO NOTHING;

-- ---------- 2. 权限 sys_permission（27，与各模块 constant.permission 常量逐项核对）----------
INSERT INTO public.sys_permission (code, name, status) VALUES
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
  ('auth:app:update-login-policy','配置登录策略', 'ENABLED')
ON CONFLICT DO NOTHING;

-- ---------- 3. 角色权限 sys_role_permission ----------
-- super_admin：全部已启用权限
INSERT INTO public.sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM public.sys_role r
JOIN public.sys_permission p ON NOT p.deleted AND p.status = 'ENABLED'
WHERE r.code = 'super_admin' AND NOT r.deleted
  AND NOT EXISTS (SELECT 1 FROM public.sys_role_permission rp
                  WHERE rp.role_id = r.id AND rp.permission_id = p.id AND NOT rp.deleted);

-- admin：日常管理子集（查询类全开 + 用户/角色/菜单的增改启停 + 授权分配读 + 应用接入全量；不含权限定义增删与授权写）
INSERT INTO public.sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM public.sys_role r
JOIN public.sys_permission p ON p.code IN (
    'system:user:query','system:user:create','system:user:update','system:user:update-status',
    'system:role:query','system:role:create','system:role:update','system:role:update-status',
    'system:permission:query','system:permission:assign-user-role','system:permission:assign-role-permission',
    'system:menu:query','system:menu:create','system:menu:update','system:menu:update-status',
    'auth:app:query','auth:app:create','auth:app:update','auth:app:update-status','auth:app:update-login-policy'
  ) AND NOT p.deleted AND p.status = 'ENABLED'
WHERE r.code = 'admin' AND NOT r.deleted
  AND NOT EXISTS (SELECT 1 FROM public.sys_role_permission rp
                  WHERE rp.role_id = r.id AND rp.permission_id = p.id AND NOT rp.deleted);

-- user：不授予任何管理权限（工作台公开菜单由前端 requiresAccount 与游客兜底控制）

-- ---------- 4. 角色菜单 sys_role_menu（与前端 14 项菜单对齐）----------
-- 前端菜单清单（code / 路由 / 可见条件）：
--   TOP:      top-home /home, top-appcenter /appcenter
--   ACCOUNT:  account-profile /profile(账密), account-space /space, account-appcenter /appcenter,
--             account-app-access /appAccess(账密+auth:app:query), account-fav /fav, account-history /history, account-data /data
--   APPCENTER:center-apps /appcenter, center-discover /appcenter?section=discover,
--             center-account /appcenter?section=account, center-preferences /appcenter?section=preferences,
--             center-access /appAccess(账密+auth:app:query)
-- super_admin / admin：全部 14 项
INSERT INTO public.sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM public.sys_role r
JOIN public.sys_menu m ON NOT m.deleted AND m.status = 'ENABLED' AND m.visible = true
WHERE r.code IN ('super_admin','admin') AND NOT r.deleted
  AND NOT EXISTS (SELECT 1 FROM public.sys_role_menu rm
                  WHERE rm.role_id = r.id AND rm.menu_id = m.id AND NOT rm.deleted);

-- user：仅公开项 11 项（requires_account=false 且 permission_code IS NULL）
INSERT INTO public.sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM public.sys_role r
JOIN public.sys_menu m ON NOT m.deleted AND m.status = 'ENABLED' AND m.visible = true
  AND m.requires_account = false AND m.permission_code IS NULL
WHERE r.code = 'user' AND NOT r.deleted
  AND NOT EXISTS (SELECT 1 FROM public.sys_role_menu rm
                  WHERE rm.role_id = r.id AND rm.menu_id = m.id AND NOT rm.deleted);

-- ---------- 5. 示例用户 sys_user + sys_user_role ----------
-- sys_user 外键关联 auth_account.id，账号不存在时整条跳过，不伪造账号。
-- 默认绑定 sql/miledock.sql 中已存在的 ACTIVE 账号 1/6/7；如需更换，改下面三行 account_id 即可（保持 username 语义一致）。
INSERT INTO public.sys_user (account_id, code, name, status)
SELECT a.id, v.code, v.name, 'ENABLED'
FROM (VALUES (1,'admin','管理员'), (6,'operator','运营专员'), (7,'demo_user','演示用户')) AS v(account_id, code, name)
JOIN public.auth_account a ON a.id = v.account_id AND NOT a.deleted AND a.status = 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM public.sys_user u WHERE u.account_id = v.account_id AND NOT u.deleted)
ON CONFLICT DO NOTHING;

-- admin(account 1) -> super_admin；operator(account 6) -> admin；demo_user(account 7) -> user
INSERT INTO public.sys_user_role (user_id, role_id)
SELECT u.id, r.id FROM public.sys_user u
JOIN public.sys_role r ON r.code = CASE u.code WHEN 'admin' THEN 'super_admin' WHEN 'operator' THEN 'admin' ELSE 'user' END
  AND NOT r.deleted AND r.status = 'ENABLED'
WHERE u.code IN ('admin','operator','demo_user') AND NOT u.deleted AND u.status = 'ENABLED'
  AND NOT EXISTS (SELECT 1 FROM public.sys_user_role ur
                  WHERE ur.user_id = u.id AND ur.role_id = r.id AND NOT ur.deleted);

COMMIT;

-- ---------- 校验（执行后可单独跑，确认授权矩阵）----------
-- SELECT r.code AS role, count(DISTINCT rp.permission_id) AS perm_count, count(DISTINCT rm.menu_id) AS menu_count
-- FROM public.sys_role r
-- LEFT JOIN public.sys_role_permission rp ON rp.role_id = r.id AND NOT rp.deleted
-- LEFT JOIN public.sys_role_menu rm ON rm.role_id = r.id AND NOT rm.deleted
-- WHERE r.code IN ('super_admin','admin','user') AND NOT r.deleted
-- GROUP BY r.code ORDER BY r.code;
-- 期望：super_admin 27/14，admin 20/14，user 0/11
