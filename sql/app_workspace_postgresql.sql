-- 在已有 miledock 数据库执行，可重复运行。
-- 按账号保存「我的空间」工作区快照：应用布局、应用分组、桌面文件夹与书签等。
CREATE TABLE IF NOT EXISTS public.app_workspace (
    owner_id int8 NOT NULL,
    payload jsonb NOT NULL,
    creator varchar(64) COLLATE "pg_catalog"."default",
    create_time timestamptz(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) COLLATE "pg_catalog"."default",
    update_time timestamptz(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_app_workspace PRIMARY KEY (owner_id)
);

COMMENT ON TABLE public.app_workspace IS '用户私有工作区快照：桌面布局、分组与书签';
COMMENT ON COLUMN public.app_workspace.owner_id IS '快照所有者平台用户ID，主键';
COMMENT ON COLUMN public.app_workspace.payload IS '工作区 JSON 快照，与前端备份格式一致';
COMMENT ON COLUMN public.app_workspace.creator IS '创建人';
COMMENT ON COLUMN public.app_workspace.create_time IS '创建时间';
COMMENT ON COLUMN public.app_workspace.updater IS '最后更新人';
COMMENT ON COLUMN public.app_workspace.update_time IS '最后更新时间';
