-- 系统管理「素材管理」：权限、菜单与角色授权。
-- 在已执行 gallery_postgresql.sql 的数据库执行，可重复运行。
BEGIN;

-- 素材管理权限（与 GalleryAdminPermissions 常量一致）
INSERT INTO public.sys_permission (code, name, status) VALUES
  ('gallery:asset:query',  '查询图库素材', 'ENABLED'),
  ('gallery:asset:delete', '删除图库素材', 'ENABLED')
ON CONFLICT DO NOTHING;

-- 系统管理分组下的素材管理菜单，展示全部账号的图库素材。
INSERT INTO public.sys_menu (parent_id, code, name, path, icon, permission_code, placement, group_name, requires_account, visible, sort, status) VALUES
  (0, 'center-system-gallery', '素材管理', '/systemGallery', 'image', 'gallery:asset:query', 'APPCENTER', '系统管理', true, true, 70, 'ENABLED')
ON CONFLICT DO NOTHING;

UPDATE public.sys_menu
SET name = '素材管理', path = '/systemGallery', icon = 'image',
    permission_code = 'gallery:asset:query', placement = 'APPCENTER', group_name = '系统管理',
    requires_account = true, visible = true, sort = 70, status = 'ENABLED', update_time = CURRENT_TIMESTAMP
WHERE code = 'center-system-gallery' AND NOT deleted;

-- super_admin：授予全部已启用权限
INSERT INTO public.sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM public.sys_role r
JOIN public.sys_permission p ON NOT p.deleted AND p.status = 'ENABLED'
WHERE r.code = 'super_admin' AND NOT r.deleted
  AND NOT EXISTS (
    SELECT 1 FROM public.sys_role_permission rp
    WHERE rp.role_id = r.id AND rp.permission_id = p.id AND NOT rp.deleted
  );

-- admin：素材查询与删除权限（删除操作仍需超级管理员角色）
INSERT INTO public.sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM public.sys_role r
JOIN public.sys_permission p ON p.code IN ('gallery:asset:query', 'gallery:asset:delete')
  AND NOT p.deleted AND p.status = 'ENABLED'
WHERE r.code = 'admin' AND NOT r.deleted
  AND NOT EXISTS (
    SELECT 1 FROM public.sys_role_permission rp
    WHERE rp.role_id = r.id AND rp.permission_id = p.id AND NOT rp.deleted
  );

-- super_admin 与 admin 均可见素材管理菜单
INSERT INTO public.sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM public.sys_role r
JOIN public.sys_menu m ON m.code = 'center-system-gallery' AND NOT m.deleted
WHERE r.code IN ('super_admin', 'admin') AND NOT r.deleted
  AND NOT EXISTS (
    SELECT 1 FROM public.sys_role_menu rm
    WHERE rm.role_id = r.id AND rm.menu_id = m.id AND NOT rm.deleted
  );

COMMIT;
