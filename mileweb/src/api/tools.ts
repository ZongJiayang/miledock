import type { Tool, ToolContent } from './types'

export const palette = [
  '#7866ed',
  '#1cbba4',
  '#6579eb',
  '#f2a349',
  '#f57968',
  '#3c9d7e',
  '#509bee',
  '#a56ee4',
  '#e3ad42',
  '#765acb',
  '#ef8776',
  '#5b8def',
]
export const today = () => new Date().toLocaleDateString('sv-SE')

export function typeName({ type }: ToolContent) {
  return { picker: '随机选择器', html: 'HTML 应用', url: '网址工具', builtin: '内置工具' }[type]
}

/** 只允许绝对 HTTP(S) 链接。导入、编辑和打开时均经此校验。 */
export function safeURL(value: unknown): string {
  if (typeof value !== 'string') return ''
  try {
    const url = new URL(value)
    return ['https:', 'http:'].includes(url.protocol) ? url.href : ''
  } catch {
    return ''
  }
}

/** 不信任导入包内声明的工具类型，逐类校验运行所需的数据。 */
export function validTool(value: unknown): value is ToolContent {
  if (!value || typeof value !== 'object') return false
  const a = value as Partial<ToolContent>
  if (
    typeof a.name !== 'string' ||
    !a.name.trim() ||
    a.name.length > 60 ||
    typeof a.desc !== 'string' ||
    !Number.isInteger(a.cat) ||
    (a.cat ?? -1) < 0 ||
    typeof a.version !== 'string' ||
    typeof a.icon !== 'string' ||
    (a.instructions != null && typeof a.instructions !== 'string')
  )
    return false
  switch (a.type) {
    case 'html':
      // 允许刚创建但尚未上传文件夹的应用作为草稿存在；有源码时校验大小限制。
      if (typeof a.source !== 'string') return false
      if (!a.source.trim()) return !!a.slug
      return new Blob([a.source]).size <= 350000
    case 'url':
      return !!safeURL(a.url)
    case 'picker':
      return (
        Array.isArray(a.items) &&
        a.items.length >= 2 &&
        a.items.length <= 200 &&
        a.items.every((item) => typeof item === 'string' && !!item.trim() && item.length <= 200)
      )
    case 'builtin':
      return true
    default:
      return false
  }
}

/** 白名单快照也用于工具包，不能带出便签、历史记录或本地使用偏好。 */
export function releaseFields(a: ToolContent): ToolContent {
  const { name, desc, cat, icon, instructions, version, type, slug, entryMode, access, bundle } = a
  const content: ToolContent = { name, desc, cat, icon, instructions, version, type }
  if (slug) content.slug = slug
  if (entryMode) content.entryMode = entryMode
  if (access) content.access = access
  if (bundle) content.bundle = { ...bundle, files: bundle.files.slice(0, 200).map((f) => ({ ...f })) }
  if (type === 'picker') content.items = a.items?.slice()
  if (type === 'html') content.source = a.source
  if (type === 'url') content.url = safeURL(a.url)
  return content
}

/** 已发布的旧工具继续使用备份中保留的发布快照。 */
export function releaseView(a: Tool): Tool {
  if (a.status !== 'published' || !a.release) return a
  return { ...a, source: undefined, url: undefined, items: undefined, ...releaseFields(a.release) }
}

export function createDraft(id: number, fields: ToolContent, author: string): Tool {
  return {
    ...releaseFields(fields),
    id,
    author,
    mine: true,
    custom: true,
    owned: false,
    fav: false,
    hidden: false,
    pinned: false,
    group: fields.cat === 3 ? 'play' : fields.cat === 2 ? 'life' : 'work',
    uses: 0,
    lastUsed: 0,
    status: 'draft',
    dirty: false,
    createdAt: today(),
    updatedAt: today(),
    history: [],
  }
}

export function saveJson(name: string, data: unknown) {
  const file = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' })
  const url = URL.createObjectURL(file)
  const link = document.createElement('a')
  link.href = url
  link.download = name
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export function exportTool(a: Tool, category: string) {
  saveJson('MileDock-工具-' + a.name.replace(/[\\/:*?"<>|]/g, '_') + '.json', {
    format: 'miledock-tool-v1',
    builtin: a.type === 'builtin' ? a.id : undefined,
    tool: { ...releaseFields(a), category },
  })
}
