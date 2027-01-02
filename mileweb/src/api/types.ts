/** 登录会话模式：账密登录或游客登录。 */
export type AuthMode = 'account' | 'guest'

/** 应用接入方式与访问级别。 */
export type AppEntryMode = 'mcp' | 'folder' | 'mixed'
export type AppAccess = 'public' | 'signed' | 'private'

/** 文件夹上传解析后的产物摘要，只持久化元数据，避免撑爆本地存储。 */
export interface AppBundleFile {
  path: string
  size: number
  kind: 'html' | 'script' | 'style' | 'asset' | 'config' | 'other'
}

export interface AppBundle {
  rootName: string
  entryPath: string
  detectedType: 'static-web' | 'single-html' | 'dist-bundle'
  fileCount: number
  totalSize: number
  hasPackageJson: boolean
  hasManifest: boolean
  hasMcpConfig: boolean
  uploadedAt: string
  files: AppBundleFile[]
}

/** 工具共享的可发布内容。发布时只复制这些字段，避免带出用户数据。 */
export interface ToolContent {
  name: string
  desc: string
  version: string
  cat: number
  icon: string
  type: 'picker' | 'html' | 'url'
  instructions?: string
  source?: string
  items?: string[]
  url?: string
  slug?: string
  entryMode?: AppEntryMode
  access?: AppAccess
  bundle?: AppBundle
}

export interface Tool extends ToolContent {
  id: number
  author: string
  mine: boolean
  custom: boolean
  owned: boolean
  hidden: boolean
  pinned: boolean
  fav: boolean
  group: string
  uses: number
  lastUsed: number
  deleted?: boolean
  /** 应用中心里手动停用的应用；不影响发布快照与桌面移除状态。 */
  disabled?: boolean
  status: 'published' | 'draft'
  release?: ToolContent
  dirty: boolean
  createdAt: string
  updatedAt: string
  publishedAt?: string
  history: { version: string; date: string; note: string }[]
}

export interface Profile {
  name: string
  handle: string
  bio: string
  tone: number
  picture: string
  show: number[]
}

/** 标签类桌面图标：网址导航或自定义文字/上传图标，不属于工具目录。 */
export interface DeskTag {
  id: string
  name: string
  url: string
  text: string
  color: string
  icon: string
}

/** 坐标以桌面可移动区域为基准，x 和 y 均在 0 到 1 之间。 */
export interface Desktop {
  size: 'compact' | 'normal'
  page: number
  positions: Record<number, { x: number; y: number; page: number }>
  /** 已从个人空间移除关联关系的网页应用编码，仅隐藏桌面入口，不删除应用本身。 */
  removedApps?: string[]
  /** 文件夹和自由摆放坐标独立保存，旧备份首次打开时生成初始分组。 */
  board?: {
    folders: { id: string; name: string }[]
    membership: Record<string, string>
    anchors: Record<string, { column: number; row: number }>
  }
}

/** 本地体验数据。工具 ID 对应数组下标，删除时保留空位以免历史记录串号。 */
export interface Workspace {
  apps: Tool[]
  cats: string[]
  groups: { id: string; name: string }[]
  me: Profile
  recent: number[]
  order: number[]
  theme: 'light' | 'dark'
  wall: number
  tags: DeskTag[]
  desktop: Desktop
}
