import { describe, expect, it } from 'vitest'
import {
  buildImportPlan,
  collectBookmarks,
  type BookmarkNode,
  type ParsedBookmarkFolder,
  parseBookmarksFile,
} from '../src/modules/desktop/bookmarkImport'

// 按浏览器导出的 DOM 结构构造最小书签树：DT 不闭合时嵌套目录挂在 DT 下。
function node(tag: BookmarkNode['tag'], text = '', href?: string, children: BookmarkNode[] = []): BookmarkNode {
  return { tag, text, href, children }
}

const sample: BookmarkNode = node('dl', '', undefined, [
  node('dt', '', undefined, [
    node('h3', '开发工具'),
    node('dl', '', undefined, [
      node('dt', '', undefined, [node('a', 'GitHub', 'https://github.com')]),
      node('dt', '', undefined, [node('a', 'GitLab', 'https://gitlab.com')]),
      node('dt', '', undefined, [
        node('h3', '前端'),
        node('dl', '', undefined, [node('dt', '', undefined, [node('a', 'Vite', 'https://vite.dev')])]),
      ]),
    ]),
  ]),
  node('dt', '', undefined, [node('a', '示例首页', 'https://example.com')]),
  node('dt', '', undefined, [node('a', '书签脚本', 'javascript:void(0)')]),
  node('dt', '', undefined, [node('a', '没有网址')]),
])

describe('浏览器书签导入', () => {
  it('解析文件夹、嵌套子目录与顶层书签，过滤无网址条目', () => {
    const parsed = collectBookmarks(sample.children)
    expect(parsed.folders.map(folder => folder.name)).toEqual(['开发工具'])
    expect(parsed.folders[0].bookmarks.map(bookmark => bookmark.url)).toEqual([
      'https://github.com', 'https://gitlab.com', 'https://vite.dev',
    ])
    expect(parsed.loose.map(bookmark => bookmark.url)).toEqual(['https://example.com'])
  })

  it('解析以 DT 兄弟节点形式书写的子目录，空名目录按顶层处理', () => {
    const sibling = node('dl', '', undefined, [
      node('dt', '', undefined, [node('h3', '工具'), node('dl', '', undefined, [
        node('dt', '', undefined, [node('a', 'A', 'https://a.com')]),
      ])]),
      node('dt', '', undefined, [node('h3', ''), node('dl', '', undefined, [
        node('dt', '', undefined, [node('a', 'B', 'https://b.com')]),
      ])]),
    ])
    const parsed = collectBookmarks(sibling.children)
    expect(parsed.folders[0].name).toBe('工具')
    expect(parsed.folders[0].bookmarks[0].url).toBe('https://a.com')
    expect(parsed.loose[0].url).toBe('https://b.com')
  })

  it('解析不出书签时返回空结果', () => {
    expect(collectBookmarks([])).toEqual({ folders: [], loose: [] })
    expect(collectBookmarks(node('dl', '', undefined, []).children)).toEqual({ folders: [], loose: [] })
  })

  it('生成导入计划：去重、网址过滤与默认图标', () => {
    const parsed = collectBookmarks(sample.children)
    const plan = buildImportPlan(parsed, { existingUrls: ['https://github.com'], existingFolders: [], capacity: 100 })
    expect(plan.folders).toEqual(['开发工具'])
    expect(plan.tags.map(entry => entry.tag.url)).toEqual([
      'https://gitlab.com', 'https://vite.dev', 'https://example.com',
    ])
    expect(plan.tags[0].folder).toBe('开发工具')
    expect(plan.tags[2].folder).toBe('')
    expect(plan.tags[2].tag.name).toBe('示例首页')
    expect(plan.skipped).toBe(1)
    const first = plan.tags[0].tag
    expect(first.icon).toBe('https://gitlab.com/favicon.ico')
    expect(first.text).toBe('GI')
  })

  it('与其他文件夹重名时沿用已有文件夹，不重复创建', () => {
    const parsed = collectBookmarks([
      node('dt', '', undefined, [node('h3', '开发工具'), node('dl', '', undefined, [
        node('dt', '', undefined, [node('a', 'A', 'https://a.com')]),
      ])]),
    ])
    const plan = buildImportPlan(parsed, { existingUrls: [], existingFolders: ['开发工具'], capacity: 10 })
    expect(plan.folders).toEqual([])
    expect(plan.tags[0].folder).toBe('')
  })

  it('容量不足时按顺序保留书签，其余计入跳过', () => {
    const parsed = collectBookmarks(sample.children)
    const plan = buildImportPlan(parsed, { existingUrls: [], existingFolders: [], capacity: 2 })
    expect(plan.tags).toHaveLength(2)
    expect(plan.skipped).toBe(2)
  })

  it('解析 Chrome/Edge 原生 Bookmarks JSON：书签栏进桌面，其他书签归入文件夹', () => {
    const chrome = JSON.stringify({
      roots: {
        bookmark_bar: {
          type: 'folder',
          name: '书签栏',
          children: [
            { type: 'url', name: 'GitHub', url: 'https://github.com/' },
            { type: 'folder', name: '开发工具', children: [
              { type: 'url', name: 'Vite', url: 'https://vite.dev/' },
              { type: 'folder', name: '前端', children: [{ type: 'url', name: 'Vue', url: 'https://vuejs.org/' }] },
            ] },
            { type: 'url', name: '脚本书签', url: 'javascript:void(0)' },
          ],
        },
        other: {
          type: 'folder',
          name: '其他书签',
          children: [{ type: 'url', name: 'MDN', url: 'https://developer.mozilla.org/' }],
        },
        synced: { type: 'folder', name: '移动设备书签', children: [] },
      },
      version: 1,
    })
    const parsed = parseBookmarksFile(chrome)
    expect(parsed.loose.map(bookmark => bookmark.url)).toEqual(['https://github.com/'])
    expect(parsed.folders.map(folder => folder.name)).toEqual(['开发工具', '其他书签'])
    expect(parsed.folders[0].bookmarks.map(bookmark => bookmark.url)).toEqual(['https://vite.dev/', 'https://vuejs.org/'])
    expect(parsed.folders[1].bookmarks[0].name).toBe('MDN')
  })

  it('解析 Firefox 导出的 JSON：工具栏进桌面，其余分节转为文件夹', () => {
    const firefox = JSON.stringify({
      typeCode: 2,
      title: '',
      children: [
        { typeCode: 2, title: 'menu', children: [
          { typeCode: 1, title: '书签菜单项', uri: 'https://www.mozilla.org/' },
        ] },
        { typeCode: 2, title: 'toolbar', children: [
          { typeCode: 1, title: '工具栏站点', uri: 'https://example.org/' },
        ] },
        { typeCode: 2, title: 'unfiled', children: [] },
        { typeCode: 2, title: 'mobile', children: [
          { typeCode: 1, title: '手机站点', uri: 'https://m.example.net/' },
        ] },
      ],
    })
    const parsed = parseBookmarksFile(firefox)
    expect(parsed.loose.map(bookmark => bookmark.url)).toEqual(['https://example.org/'])
    expect(parsed.folders.map(folder => folder.name)).toEqual(['书签菜单', '移动设备书签'])
    expect(parsed.folders[0].bookmarks[0].name).toBe('书签菜单项')
  })

  it('无法识别的 JSON 抛出错误（HTML 路径依赖 DOMParser，仅在浏览器内生效）', () => {
    expect(() => parseBookmarksFile('{"foo": 1}')).toThrow('未知书签 JSON 格式')
  })
})
