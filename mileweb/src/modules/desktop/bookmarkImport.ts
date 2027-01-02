import type { DeskTag } from '@/api/types'
import { tagColors } from '@/api/deskTags'

/** 浏览器书签与桌面书签共用的容量上限，超出的条目在导入时跳过。 */
export const BOOKMARK_IMPORT_TAG_LIMIT = 100
const URL_LIMIT = 500
const NAME_LIMIT = 40

export interface ParsedBookmark {
  name: string
  url: string
}

export interface ParsedBookmarkFolder {
  name: string
  bookmarks: ParsedBookmark[]
}

export interface ParsedBookmarks {
  /** 顶层文件夹内的书签，嵌套子文件夹的内容合并进最近的顶层文件夹。 */
  folders: ParsedBookmarkFolder[]
  /** 不在任何文件夹内的书签，导入后直接摆放在桌面。 */
  loose: ParsedBookmark[]
}

/** 与具体 DOM 实现无关的最小书签树，浏览器解析与单元测试共用。 */
export interface BookmarkNode {
  tag: 'dl' | 'dt' | 'h3' | 'a'
  text: string
  href?: string
  children: BookmarkNode[]
}

/** 待写入桌面的书签与所属文件夹，folder 为空表示直接放在桌面。 */
export interface PlannedBookmark {
  tag: Omit<DeskTag, 'id'>
  folder: string
}

export interface ImportPlan {
  folders: string[]
  tags: PlannedBookmark[]
  /** 因重复、地址无效或超出容量被跳过的书签数。 */
  skipped: number
}

/** 只提取书签相关标签，构建最小树；其他元素（如分隔 P、元信息）忽略。 */
export function toBookmarkTree(root: Element): BookmarkNode[] {
  const nodes: BookmarkNode[] = []
  for (const child of root.children) {
    const tag = child.tagName.toLowerCase() as BookmarkNode['tag']
    if (tag !== 'dl' && tag !== 'dt' && tag !== 'h3' && tag !== 'a') continue
    nodes.push({
      tag,
      text: (child.textContent ?? '').trim(),
      href: child.getAttribute('href')?.trim(),
      children: toBookmarkTree(child),
    })
  }
  return nodes
}

/**
 * 从书签树中整理文件夹与书签，nodes 为根目录（DL）的子节点。
 * Netscape 导出的标签不闭合，嵌套目录通常直接挂在 DT 下，部分导出器写成 DT 的兄弟节点，两种都兼容。
 */
export function collectBookmarks(nodes: BookmarkNode[]): ParsedBookmarks {
  const folders: ParsedBookmarkFolder[] = []
  const loose: ParsedBookmark[] = []
  walk({ tag: 'dl', text: '', children: nodes }, null)
  return { folders, loose }

  function walk(dl: BookmarkNode, folder: ParsedBookmarkFolder | null) {
    for (let index = 0; index < dl.children.length; index++) {
      const node = dl.children[index]
      if (node.tag !== 'dt') continue
      const heading = node.children.find(child => child.tag === 'h3')
      let nested = node.children.find(child => child.tag === 'dl')
      if (heading && !nested) {
        // 兼容子目录写成 DT 兄弟节点的导出格式。
        const next = dl.children[index + 1]
        if (next?.tag === 'dl') nested = next
      }
      if (heading) {
        if (!nested) continue
        if (folder) {
          // 嵌套子目录的内容合并进最近的顶层文件夹。
          walk(nested, folder)
          continue
        }
        const name = heading.text.slice(0, 24)
        if (!name) {
          walk(nested, null)
          continue
        }
        const created: ParsedBookmarkFolder = { name, bookmarks: [] }
        folders.push(created)
        walk(nested, created)
        continue
      }
      const anchor = node.children.find(child => child.tag === 'a')
      const url = anchor?.href ?? ''
      if (!anchor || !isHttpUrl(url)) continue
      const bookmark = {
        name: anchor.text.slice(0, NAME_LIMIT),
        url: url.slice(0, URL_LIMIT),
      }
      if (folder) folder.bookmarks.push(bookmark)
      else loose.push(bookmark)
    }
  }
}

/** 解析浏览器导出的书签 HTML（Netscape 格式），图标数据不解析，导入后统一使用网站图标。 */
export function parseBookmarksHtml(source: string): ParsedBookmarks {
  const doc = new DOMParser().parseFromString(source, 'text/html')
  const root = doc.querySelector('dl')
  return collectBookmarks(root ? toBookmarkTree(root) : [])
}

const HTTP_URL = /^https?:\/\//i

/** Chrome/Edge 原生书签文件（Bookmarks JSON）与 Firefox 导出 JSON 的最小节点结构。 */
interface JsonBookmarkNode {
  type?: string
  typeCode?: number
  name?: string
  title?: string
  url?: string
  uri?: string
  children?: JsonBookmarkNode[]
}

function isHttpUrl(url: string): boolean {
  return HTTP_URL.test(url.trim())
}

/** 识别 Chrome/Edge 的 Bookmarks JSON：roots 下任一根目录里存在书签节点。 */
function isChromeBookmarks(data: unknown): boolean {
  if (typeof data !== 'object' || data === null) return false
  const roots = (data as { roots?: unknown }).roots
  if (typeof roots !== 'object' || roots === null) return false
  return Object.values(roots).some(
    (root) => typeof root === 'object' && root !== null && hasJsonBookmark((root as JsonBookmarkNode).children ?? []),
  )
}

function hasJsonBookmark(nodes: JsonBookmarkNode[]): boolean {
  return nodes.some((node) =>
    (node.type === 'url' && typeof node.url === 'string') ||
    (node.type === 'folder' && Array.isArray(node.children) && hasJsonBookmark(node.children)),
  )
}

/** Chrome/Edge JSON：书签栏内容直接进桌面，其他书签与移动设备书签合并为「其他书签」文件夹。 */
function chromeToParsed(data: { roots?: Record<string, JsonBookmarkNode | null> }): ParsedBookmarks {
  const parsed: ParsedBookmarks = { folders: [], loose: [] }
  const roots = data.roots ?? {}
  collectJsonNodes(roots.bookmark_bar?.children ?? [], null, parsed, 'chrome')
  const others = [...(roots.other?.children ?? []), ...(roots.synced?.children ?? [])]
  const folder: ParsedBookmarkFolder = { name: '其他书签', bookmarks: [] }
  collectJsonNodes(others, folder, parsed, 'chrome')
  if (folder.bookmarks.length) parsed.folders.push(folder)
  return parsed
}

/** 识别 Firefox 导出的 JSON：根节点 children 内带 typeCode 的分节（menu/toolbar/unfiled/mobile）。 */
function isFirefoxBookmarks(data: unknown): boolean {
  if (typeof data !== 'object' || data === null) return false
  const children = (data as JsonBookmarkNode).children
  return Array.isArray(children) && children.some(
    (node) => typeof node === 'object' && node !== null && typeof node.typeCode === 'number',
  )
}

const FIREFOX_SECTION_NAMES: Record<string, string> = {
  menu: '书签菜单',
  unfiled: '其他书签',
  mobile: '移动设备书签',
}

/** Firefox JSON：书签工具栏内容直接进桌面，其余分节各自转为同名文件夹。 */
function firefoxToParsed(data: JsonBookmarkNode): ParsedBookmarks {
  const parsed: ParsedBookmarks = { folders: [], loose: [] }
  for (const section of data.children ?? []) {
    const key = (section.title ?? '').trim()
    if (key === 'toolbar') {
      collectJsonNodes(section.children ?? [], null, parsed, 'firefox')
      continue
    }
    const name = FIREFOX_SECTION_NAMES[key] ?? key.slice(0, 24)
    if (!name) continue
    const folder: ParsedBookmarkFolder = { name, bookmarks: [] }
    collectJsonNodes(section.children ?? [], folder, parsed, 'firefox')
    if (folder.bookmarks.length) parsed.folders.push(folder)
  }
  return parsed
}

/**
 * 把 JSON 书签节点并入解析结果，两种格式只在字段名上有差异。
 * folder 为空时顶层书签归 loose、文件夹成为顶层文件夹；嵌套子目录统一合并进最近的文件夹。
 */
function collectJsonNodes(
  nodes: JsonBookmarkNode[],
  folder: ParsedBookmarkFolder | null,
  parsed: ParsedBookmarks,
  kind: 'chrome' | 'firefox',
) {
  for (const node of nodes) {
    const url = (kind === 'chrome' ? node.url : node.uri) ?? ''
    if ((kind === 'chrome' ? node.type === 'url' : node.typeCode === 1) && isHttpUrl(url)) {
      const bookmark = { name: (node.name ?? node.title ?? '').slice(0, NAME_LIMIT), url: url.trim().slice(0, URL_LIMIT) }
      if (folder) folder.bookmarks.push(bookmark)
      else parsed.loose.push(bookmark)
      continue
    }
    if ((kind === 'chrome' ? node.type === 'folder' : node.typeCode === 2) && Array.isArray(node.children)) {
      if (folder) {
        collectJsonNodes(node.children, folder, parsed, kind)
        continue
      }
      const name = (node.name ?? node.title ?? '').trim().slice(0, 24)
      if (!name) {
        collectJsonNodes(node.children, null, parsed, kind)
        continue
      }
      const created: ParsedBookmarkFolder = { name, bookmarks: [] }
      parsed.folders.push(created)
      collectJsonNodes(node.children, created, parsed, kind)
    }
  }
}

/**
 * 解析浏览器导出的书签文件，按内容自动识别格式：
 * JSON（Chrome/Edge 原生 Bookmarks 文件、Firefox 导出）或 Netscape HTML。
 */
export function parseBookmarksFile(source: string): ParsedBookmarks {
  const trimmed = source.trim()
  if (trimmed.startsWith('{') || trimmed.startsWith('[')) {
    const data = JSON.parse(trimmed) as unknown
    if (isChromeBookmarks(data)) return chromeToParsed(data as { roots?: Record<string, JsonBookmarkNode | null> })
    if (isFirefoxBookmarks(data)) return firefoxToParsed(data as JsonBookmarkNode)
    throw new Error('未知书签 JSON 格式')
  }
  return parseBookmarksHtml(source)
}

function hostname(url: string) {
  try {
    return new URL(url).hostname.replace(/^www\./, '')
  } catch {
    return ''
  }
}

/** 去掉文件夹名称里的空白与非法长度，与其他文件夹重名时返回空表示沿用已有文件夹。 */
function usableFolderName(name: string, taken: Set<string>): string {
  const value = name.trim().replace(/\s+/g, ' ').slice(0, 24)
  return value && !taken.has(value) ? value : ''
}

/** 名称留空时回退到域名，重复网址只保留第一条。 */
function usableBookmark(raw: ParsedBookmark, seen: Set<string>): ParsedBookmark | null {
  const url = raw.url.replace(/\s+/g, '')
  if (!url || seen.has(url)) return null
  const name = raw.name.trim().slice(0, NAME_LIMIT) || hostname(url).slice(0, NAME_LIMIT)
  if (!name) return null
  seen.add(url)
  return { name, url }
}

/**
 * 把解析结果整理成可写入桌面的导入计划：文件夹级书签归入同名文件夹，
 * 其余直接放在桌面；容量不足或重复的条目计入 skipped。
 */
export function buildImportPlan(
  parsed: ParsedBookmarks,
  options: {
    existingUrls: string[]
    existingFolders: string[]
    capacity: number
  },
): ImportPlan {
  const seen = new Set(options.existingUrls)
  const taken = new Set(options.existingFolders)
  const folders: string[] = []
  const tags: PlannedBookmark[] = []
  let skipped = 0
  let colorIndex = 0

  function plan(raw: ParsedBookmark, folder: string) {
    const bookmark = usableBookmark(raw, seen)
    if (!bookmark) {
      skipped++
      return
    }
    if (tags.length >= options.capacity) {
      skipped++
      return
    }
    tags.push({
      folder,
      tag: {
        name: bookmark.name,
        url: bookmark.url,
        text: bookmark.name.slice(0, 2).toUpperCase(),
        color: tagColors[colorIndex++ % tagColors.length].value,
        icon: new URL('/favicon.ico', bookmark.url).href,
      },
    })
  }

  for (const folder of parsed.folders) {
    const name = usableFolderName(folder.name, taken)
    if (!name) {
      // 空文件夹或重名文件夹的书签直接归入已有同名文件夹，不额外建目录。
      for (const bookmark of folder.bookmarks) plan(bookmark, '')
      continue
    }
    taken.add(name)
    folders.push(name)
    for (const bookmark of folder.bookmarks) plan(bookmark, name)
  }
  for (const bookmark of parsed.loose) plan(bookmark, '')
  return { folders, tags, skipped }
}
