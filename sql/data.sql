BEGIN;
INSERT INTO sys_role (name,code,sort,status,type) VALUES
('超级管理员','super_admin',0,'ENABLED','BUILTIN'),
('平台管理员','admin',1,'ENABLED','BUILTIN'),
('普通用户','user',2,'ENABLED','BUILTIN')
ON CONFLICT DO NOTHING;

INSERT INTO sys_menu (parent_id,name,type,path,sort,visible,keep_alive,status)
SELECT 0,'系统管理','DIRECTORY','/system',0,true,false,'ENABLED'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE path='/system' AND NOT deleted);

INSERT INTO sys_menu (parent_id,name,type,path,component,sort,visible,keep_alive,status)
SELECT root.id,m.name,'MENU',m.path,m.path,m.sort,true,true,'ENABLED'
FROM sys_menu root CROSS JOIN (VALUES
('/system/user','用户管理',1),
('/system/role','角色管理',2),
('/system/menu','菜单管理',3),
('/system/permission','权限管理',4),
('/system/login-log','登录日志',5),
('/system/operation-log','操作日志',6)
) m(path,name,sort)
WHERE root.path='/system' AND NOT root.deleted
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE path=m.path AND NOT deleted);

INSERT INTO sys_menu (parent_id,name,type,permission,sort,visible,keep_alive,status)
SELECT p.id,b.name,'BUTTON',b.permission,b.sort,false,false,'ENABLED'
FROM sys_menu p JOIN (VALUES
('/system/user','system:user:query','查询',0),
('/system/user','system:user:create','新增',1),
('/system/user','system:user:update','编辑',2),
('/system/user','system:user:delete','删除',3),
('/system/user','system:user:update-status','更改状态',4),
('/system/user','system:user:reset-password','重置密码',5),
('/system/role','system:role:query','查询',0),
('/system/role','system:role:create','新增',1),
('/system/role','system:role:update','编辑',2),
('/system/role','system:role:delete','删除',3),
('/system/role','system:role:update-status','更改状态',4),
('/system/menu','system:menu:query','查询',0),
('/system/menu','system:menu:create','新增',1),
('/system/menu','system:menu:update','编辑',2),
('/system/menu','system:menu:delete','删除',3),
('/system/menu','system:menu:update-status','更改状态',4),
('/system/permission','system:permission:query','查询授权',0),
('/system/permission','system:permission:assign-user-role','分配角色',1),
('/system/permission','system:permission:assign-role-menu','分配菜单',2),
('/system/login-log','system:login-log:query','查询',0),
('/system/operation-log','system:operation-log:query','查询',0)
) b(path,permission,name,sort) ON p.path=b.path AND NOT p.deleted
ON CONFLICT DO NOTHING;

INSERT INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r CROSS JOIN sys_menu m
WHERE NOT r.deleted AND NOT m.deleted AND r.code IN ('super_admin','admin')
AND (m.path IN ('/system','/system/user','/system/role','/system/menu','/system/permission','/system/login-log','/system/operation-log')
 OR m.permission IN ('system:user:query','system:user:create','system:user:update','system:user:delete','system:user:update-status','system:user:reset-password','system:role:query','system:role:create','system:role:update','system:role:delete','system:role:update-status','system:menu:query','system:menu:create','system:menu:update','system:menu:delete','system:menu:update-status','system:permission:query','system:permission:assign-user-role','system:permission:assign-role-menu','system:login-log:query','system:operation-log:query'))
AND (r.code='super_admin' OR m.permission IS NULL OR m.permission LIKE '%:query' OR m.permission='system:user:create')
ON CONFLICT DO NOTHING;
COMMIT;
