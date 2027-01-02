import { describe, expect, it } from 'vitest'
import { defaultTagsToDeskTags, isManagedDefaultTagId, mergeDefaultDeskTags } from '@/api/defaultTags'
import { createBoardFromTagGroups } from '@/modules/desktop/desktopBoard'
import {
  cleanDefaultTagGroupName,
  defaultTagHostname,
  defaultTagIconCandidates,
  normalizeDefaultTagIcon,
  normalizeDefaultTagUrl,
  parseDefaultTagJson,
} from '@/modules/system/defaultTagImport'

describe('default tag import helpers', () => {
  it('normalizes urls with the same rules as backend storage', () => {
    expect(normalizeDefaultTagUrl('example.com')).toBe('https://example.com')
    expect(normalizeDefaultTagUrl('  https://GitHub.com/ ')).toBe('https://github.com')
    expect(normalizeDefaultTagUrl('http://localhost:3000/a?b=1#frag')).toBe(
      'http://localhost:3000/a?b=1',
    )
    expect(normalizeDefaultTagUrl('https://www.bilibili.com/?x=1')).toBe(
      'https://www.bilibili.com?x=1',
    )
    expect(normalizeDefaultTagUrl('ftp://example.com')).toBe('')
    expect(normalizeDefaultTagUrl('javascript:alert(1)')).toBe('')
    expect(normalizeDefaultTagUrl('   ')).toBe('')
    expect(defaultTagHostname('https://www.zhihu.com/question/1')).toBe('zhihu.com')
  })

  it('normalizes icon fields and rejects unsafe values', () => {
    expect(normalizeDefaultTagIcon('https://a.com/icon.png', 'https://a.com')).toBe(
      'https://a.com/icon.png',
    )
    expect(normalizeDefaultTagIcon('/favicon.ico', 'https://a.com/page')).toBe(
      'https://a.com/favicon.ico',
    )
    expect(normalizeDefaultTagIcon('javascript:alert(1)', 'https://a.com')).toBe('')
    expect(
      normalizeDefaultTagIcon('data:image/png;base64,iVBORw0KGgo=', 'https://a.com'),
    ).toBe('data:image/png;base64,iVBORw0KGgo=')
  })

  it('parses arrays, wrapped payloads and nested bookmark folders', () => {
    const fromArray = parseDefaultTagJson(
      JSON.stringify([
        { name: 'GitHub', url: 'https://github.com/' },
        { name: 'GitHub 重复', url: 'github.com' },
        { title: '知乎', href: 'https://www.zhihu.com', icon: 'https://www.zhihu.com/favicon.ico' },
        { name: '无效', url: 'ftp://example.com' },
        { url: 'https://www.bilibili.com' },
      ]),
    )
    expect(fromArray.error).toBe('')
    expect(fromArray.duplicates).toBe(1)
    expect(fromArray.invalid).toBe(1)
    expect(fromArray.tags.map((tag) => tag.name)).toEqual(['GitHub', '知乎', 'bilibili.com'])
    expect(fromArray.tags.map((tag) => tag.url)).toEqual([
      'https://github.com',
      'https://www.zhihu.com',
      'https://www.bilibili.com',
    ])
    expect(fromArray.tags[1].icon).toBe('https://www.zhihu.com/favicon.ico')
    expect(fromArray.tags[2].icon).toBe('')

    const nested = parseDefaultTagJson(
      JSON.stringify({
        tags: [
          {
            name: '文件夹',
            children: [
              { name: 'Notion', url: 'https://notion.so', color: '#ff0000', sort: 20 },
              { name: 'Figma', url: 'https://figma.com', color: 'red', sort: -1 },
            ],
          },
        ],
      }),
    )
    expect(nested.error).toBe('')
    expect(nested.tags).toHaveLength(2)
    expect(nested.tags[0]).toMatchObject({ name: 'Notion', color: '#ff0000', sort: 20, groupName: '文件夹' })
    expect(nested.tags[1]).toMatchObject({ name: 'Figma', color: '', sort: undefined, groupName: '文件夹' })
    expect(nested.invalid).toBe(0)

    const grouped = parseDefaultTagJson(
      JSON.stringify([
        { name: 'GitHub', url: 'https://github.com', group: ' 开发工具 ' },
        {
          name: '办公',
          children: [
            { name: 'Notion', url: 'https://notion.so', groupName: '自定义分组' },
            { name: 'Gmail', url: 'https://mail.google.com' },
          ],
        },
        { name: '超长分组', url: 'https://example.com', group: '一二三四五六七八九十一二三四五六七八九十多余' },
      ]),
    )
    expect(grouped.tags.map((tag) => tag.groupName)).toEqual(['开发工具', '自定义分组', '办公', '一二三四五六七八九十一二三四五六七八九十'])
    expect(cleanDefaultTagGroupName('  开发   工具  ')).toBe('开发 工具')
    expect(cleanDefaultTagGroupName('<脚本>')).toBe('脚本')
  })

  it('builds desktop folders from default tag groups', () => {
    const board = createBoardFromTagGroups([
      { id: 1, groupName: '开发工具' },
      { id: 2, groupName: '办公协同' },
      { id: 3, groupName: '开发工具' },
      { id: 4, groupName: null },
      { id: 5, groupName: '  ' },
    ])
    expect(board.folders).toEqual([
      { id: 'default-group-1', name: '开发工具' },
      { id: 'default-group-2', name: '办公协同' },
    ])
    expect(board.membership).toEqual({
      'tag:tag-1': 'default-group-1',
      'tag:tag-2': 'default-group-2',
      'tag:tag-3': 'default-group-1',
    })
    expect(board.anchors).toEqual({})
  })

  it('reports format errors clearly', () => {
    expect(parseDefaultTagJson('').error).toContain('JSON')
    expect(parseDefaultTagJson('{oops').error).toContain('无法解析')
    expect(parseDefaultTagJson('{"foo": 1}').error).toContain('未找到标签数组')
  })

  it('builds icon candidates and maps defaults to desk tags', () => {
    expect(defaultTagIconCandidates('https://www.bilibili.com/video')).toEqual([
      'https://www.bilibili.com/favicon.ico',
      'https://icons.duckduckgo.com/ip3/www.bilibili.com.ico',
      'https://www.google.com/s2/favicons?domain=www.bilibili.com&sz=64',
    ])
    expect(defaultTagIconCandidates('not a url')).toEqual([])

    const deskTags = defaultTagsToDeskTags([
      {
        id: 7,
        name: 'github',
        url: 'https://github.com',
        icon: 'https://github.com/favicon.ico',
        color: '#e2e8ef',
        groupName: '开发工具',
        status: 'ENABLED',
        sort: 10,
      },
      {
        id: 8,
        name: 'Figma',
        url: 'https://figma.com',
        icon: null,
        color: null,
        groupName: null,
        status: 'ENABLED',
        sort: 20,
      },
    ])
    expect(deskTags[0]).toEqual({
      id: 'tag-7',
      name: 'github',
      url: 'https://github.com',
      text: 'G',
      color: '#e2e8ef',
      icon: 'https://github.com/favicon.ico',
    })
    expect(deskTags[1]).toMatchObject({ id: 'tag-8', text: 'F', icon: '', color: '#fbdfe9' })

    // 是否展示为 false 的默认标签不会进入我的空间，也不影响其他标签的底色顺序。
    const filtered = defaultTagsToDeskTags([
      { id: 1, name: 'A', url: 'https://a.example', icon: null, color: null, groupName: null, status: 'ENABLED', visible: true, sort: 1 },
      { id: 2, name: 'B', url: 'https://b.example', icon: null, color: null, groupName: null, status: 'ENABLED', visible: false, sort: 2 },
      { id: 3, name: 'C', url: 'https://c.example', icon: null, color: null, groupName: null, status: 'ENABLED', visible: true, sort: 3 },
    ])
    expect(filtered.map((tag) => tag.id)).toEqual(['tag-1', 'tag-3'])
    expect(filtered[0].color).toBe('#e2e8ef')
    expect(filtered[1].color).toBe('#fce4dc')

    // 停用的默认标签同样不会进入我的空间。
    const enabledOnly = defaultTagsToDeskTags([
      { id: 4, name: 'D', url: 'https://d.example', icon: null, color: null, groupName: null, status: 'DISABLED', visible: true, sort: 4 },
    ])
    expect(enabledOnly).toEqual([])
  })

  it('merges managed default tags without dropping user-created ones', () => {
    expect(isManagedDefaultTagId('tag-12')).toBe(true)
    expect(isManagedDefaultTagId('tag-m9x2-ab12')).toBe(false)

    const merged = mergeDefaultDeskTags(
      [
        { id: 'tag-1', name: '旧默认', url: 'https://old.example', text: '旧', color: '#e2e8ef', icon: '' },
        { id: 'tag-m9x2-ab12', name: '自建书签', url: 'https://custom.example', text: '自', color: '#fce4dc', icon: '' },
      ],
      [
        { id: 2, name: '新默认', url: 'https://new.example', icon: null, color: null, groupName: '工具', status: 'ENABLED', visible: true, sort: 1 },
        { id: 3, name: '隐藏默认', url: 'https://hidden.example', icon: null, color: null, groupName: null, status: 'ENABLED', visible: false, sort: 2 },
      ],
    )
    expect(merged.map((tag) => tag.id)).toEqual(['tag-2', 'tag-m9x2-ab12'])
    expect(merged[0]).toMatchObject({ name: '新默认', url: 'https://new.example' })
    expect(merged[1].name).toBe('自建书签')
  })
})
