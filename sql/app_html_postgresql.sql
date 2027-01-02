-- 在已有 app_application 的数据库执行，可重复运行。历史独立作品保持原样。
ALTER TABLE public.app_application ADD COLUMN IF NOT EXISTS center_code varchar(64);
ALTER TABLE public.app_application ADD COLUMN IF NOT EXISTS appearance jsonb;
COMMENT ON COLUMN public.app_application.appearance IS '应用中心内置图标及背景色或 PNG 数据 URL，旧应用可为空';
COMMENT ON COLUMN public.app_application.center_code IS '应用中心编码，独立上传的作品为空';

-- 每个用户的同一应用只保留一份作品，停用时仍占用编码，软删除后可重新上传。
CREATE UNIQUE INDEX IF NOT EXISTS uk_app_application_owner_center
    ON public.app_application (owner_id, center_code)
    WHERE NOT deleted AND center_code IS NOT NULL;

CREATE TABLE IF NOT EXISTS public.app_html (
    app_id bigint PRIMARY KEY REFERENCES public.app_application(id),
    file_name varchar(255) NOT NULL,
    source text NOT NULL,
    file_size integer GENERATED ALWAYS AS (octet_length(source)) STORED,
    CONSTRAINT ck_app_html_file_size CHECK (file_size BETWEEN 1 AND 1048576)
);

COMMENT ON TABLE public.app_html IS '用户私有的单文件 HTML 作品';
COMMENT ON COLUMN public.app_html.app_id IS '所属作品主键';
COMMENT ON COLUMN public.app_html.file_name IS '上传文件的展示名称';
COMMENT ON COLUMN public.app_html.source IS 'HTML 源文，仅供所有者在隔离沙箱运行';
COMMENT ON COLUMN public.app_html.file_size IS '源文大小，单位字节';

ALTER TABLE public.app_html ADD COLUMN IF NOT EXISTS assets jsonb;
ALTER TABLE public.app_html ADD COLUMN IF NOT EXISTS package_size integer;
COMMENT ON COLUMN public.app_html.assets IS '多文件应用的相对资源路径及 Base64 内容，单文件为空';
COMMENT ON COLUMN public.app_html.package_size IS '多文件应用解压后的总字节数，单文件为空';

-- 应用发布状态：由「我的应用」发布/取消发布，不改变启停状态。
ALTER TABLE public.app_application ADD COLUMN IF NOT EXISTS published boolean NOT NULL DEFAULT false;
ALTER TABLE public.app_application ADD COLUMN IF NOT EXISTS published_at timestamptz;
COMMENT ON COLUMN public.app_application.published IS '是否已发布，默认未发布';
COMMENT ON COLUMN public.app_application.published_at IS '最近一次发布时间，未发布为空';
