/** 默认标签 JSON 批量导入解析：与后端校验规则保持一致，便于在导入前预览与去重。 */

export const DEFAULT_TAG_IMPORT_LIMIT = 500

export interface DefaultTagDraft {
  name: string
  url: string
  icon: string
  color: string
  /** 分组名称，桌面初始化时会生成同名文件夹。 */
  groupName: string
  sort?: number
}

export interface DefaultTagParseResult {
  /** 通过校验且按网址去重后的标签。 */
  tags: DefaultTagDraft[]
  /** 缺少有效网址或名称被忽略的条目数。 */
  invalid: number
  /** 批次内重复网址被合并的条目数。 */
  duplicates: number
  /** 整体无法解析时的提示，空串表示解析成功。 */
  error: string
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function firstText(source: Record<string, unknown>, keys: string[]): string {
  for (const key of keys) {
    const value = source[key]
    if (typeof value === 'string' && value.trim()) return value.trim()
  }
  return ''
}

/**
 * 规范化网址：仅允许 http(s)，省略协议时补 https；统一小写主机、去掉根路径斜杠与锚点，
 * 与后端入库结果保持一致，避免同一站点重复导入。
 */
export function normalizeDefaultTagUrl(raw: string): string {
  const value = (raw ?? '').trim()
  if (!value) return ''
  let candidate = value
  if (!/^[a-z][a-z0-9+.-]*:\/\//i.test(candidate)) {
    // 非 http(s) 协议（如 ftp、javascript）直接拒绝，其余按裸域名补全 https。
    if (/^[a-z][a-z0-9+.-]*:/i.test(candidate) && !/^[^/:?#\s]+:\d+(?:[/?#]|$)/.test(candidate)) return ''
    candidate = 'https://' + candidate
  }
  let parsed: URL
  try {
    parsed = new URL(candidate)
  } catch {
    return ''
  }
  if ((parsed.protocol !== 'http:' && parsed.protocol !== 'https:') || !parsed.hostname) return ''
  const path = parsed.pathname === '/' ? '' : parsed.pathname
  const normalized = `${parsed.protocol}//${parsed.host}${path}${parsed.search}`
  return normalized.length <= 500 ? normalized : ''
}

/** 取网址主机名（去掉 www.）作为缺省标签名称。 */
export function defaultTagHostname(url: string): string {
  try {
    return new URL(url).hostname.replace(/^www\./i, '')
  } catch {
    return ''
  }
}

/** 清洗标签名称：合并空白、去除标签与控制字符，并限制 40 个字符。 */
export function cleanDefaultTagName(raw: string): string {
  return Array.from(raw.replace(/\s+/g, ' ').replace(/[<>\u0000-\u001f\u007f\u200b-\u200f\ufeff]/g, '').trim())
    .slice(0, 40)
    .join('')
    .trim()
}

/** 清洗分组名称：合并空白、去除标签与控制字符，并限制 20 个字符。 */
export function cleanDefaultTagGroupName(raw: string): string {
  return Array.from(
    String(raw ?? '')
      .replace(/\s+/g, ' ')
      .replace(/[<>\u0000-\u001f\u007f\u200b-\u200f\ufeff]/g, '')
      .trim(),
  )
    .slice(0, 20)
    .join('')
    .trim()
}

/** 规范化图标字段：允许 http(s) 地址、站内相对路径与 Base64 图片 Data URL，其余忽略。 */
export function normalizeDefaultTagIcon(raw: string, baseUrl: string): string {
  const value = (raw ?? '').trim()
  if (!value) return ''
  if (value.startsWith('/') || value.startsWith('./')) {
    try {
      const resolved = new URL(value, baseUrl).href
      return /^https?:\/\//i.test(resolved) && resolved.length <= 500 ? resolved : ''
    } catch {
      return ''
    }
  }
  if (/^https?:\/\/[^\s"'<>]+$/i.test(value)) return value.length <= 500 ? value : ''
  if (/^data:image\/(?:png|jpeg|jpg|webp|gif|svg\+xml);base64,[A-Za-z0-9+/]+={0,2}$/.test(value)) {
    return value.length <= 120000 ? value : ''
  }
  return ''
}

/** 解析标签 JSON：支持数组，或 tags / bookmarks / items / data 字段包裹的数组及书签 children 嵌套。 */
export function parseDefaultTagJson(text: string): DefaultTagParseResult {
  const empty = { tags: [], invalid: 0, duplicates: 0 }
  const raw = (text ?? '').trim()
  if (!raw) return { ...empty, error: '请粘贴或选择 JSON 数据' }
  let data: unknown
  try {
    data = JSON.parse(raw)
  } catch {
    return { ...empty, error: 'JSON 格式无法解析，请检查括号、引号和逗号' }
  }
  let items: unknown[] | null = null
  if (Array.isArray(data)) items = data
  else if (isRecord(data)) {
    for (const key of ['tags', 'bookmarks', 'items', 'data']) {
      if (Array.isArray(data[key])) {
        items = data[key] as unknown[]
        break
      }
    }
  }
  if (!items) {
    return { ...empty, error: '未找到标签数组，请使用 [{ "name": "名称", "url": "https://example.com" }] 格式' }
  }

  const tags: DefaultTagDraft[] = []
  const seen = new Set<string>()
  let invalid = 0
  let duplicates = 0
  // 递归遍历书签：文件夹节点没有网址时，其名称会作为子书签的默认分组。
  const walk = (nodes: unknown[], parentGroup: string) => {
    for (const item of nodes) {
      if (!isRecord(item)) continue
      const children = Array.isArray(item.children) ? item.children : null
      const folderName = cleanDefaultTagGroupName(firstText(item, ['name', 'title', 'label']))
      const rawUrl = firstText(item, ['url', 'href', 'link'])
      const url = normalizeDefaultTagUrl(rawUrl)
      if (!url) {
        if (children) walk(children, folderName || parentGroup)
        else invalid++
        continue
      }
      if (tags.length >= DEFAULT_TAG_IMPORT_LIMIT) {
        invalid++
        continue
      }
      const name = cleanDefaultTagName(folderName || defaultTagHostname(url))
      if (!name) {
        invalid++
        continue
      }
      if (seen.has(url)) {
        duplicates++
        continue
      }
      seen.add(url)
      const icon = normalizeDefaultTagIcon(firstText(item, ['icon', 'favicon', 'logo']), url)
      const rawColor = firstText(item, ['color', 'background'])
      const color = /^#[0-9a-fA-F]{6}$/.test(rawColor) ? rawColor : ''
      const rawGroup = firstText(item, ['group', 'groupName', 'folder', 'category'])
      const groupName = cleanDefaultTagGroupName(rawGroup) || parentGroup
      const rawSort = item.sort
      const sort =
        typeof rawSort === 'number' && Number.isInteger(rawSort) && rawSort >= 0 && rawSort <= 9999
          ? rawSort
          : undefined
      tags.push({ name, url, icon, color, groupName, sort })
      if (children) walk(children, parentGroup)
    }
  }
  walk(items, '')
  return { tags, invalid, duplicates, error: '' }
}

/** 根据网址生成候选图标地址：优先站点自身 favicon，其次公共图标服务。 */
export function defaultTagIconCandidates(url: string): string[] {
  let parsed: URL
  try {
    parsed = new URL(url)
  } catch {
    return []
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return []
  const host = parsed.hostname
  return [
    `${parsed.origin}/favicon.ico`,
    `https://icons.duckduckgo.com/ip3/${host}.ico`,
    `https://www.google.com/s2/favicons?domain=${encodeURIComponent(host)}&sz=64`,
  ]
}
