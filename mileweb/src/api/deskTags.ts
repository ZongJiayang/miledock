import type { DeskTag } from './types'

// 使用 new URL 解析静态资源，避免数据层在单元测试中直接导入 .svg 模块。
const asset = (name: string) => new URL(`../assets/site-icons/${name}.svg`, import.meta.url).href

// 自定义图标可选的文字底色，与「自定义图标」参考面板的色板一致。
export const tagColors = [
  { name: '天蓝', value: '#3b82f6' },
  { name: '明黄', value: '#facc15' },
  { name: '亮红', value: '#ef4444' },
  { name: '深棕', value: '#6b4e4e' },
  { name: '青绿', value: '#4ade80' },
  { name: '藏蓝', value: '#1e3a8a' },
  { name: '麦黄', value: '#f5dda4' },
  { name: '梅紫', value: '#581c3e' },
  { name: '玫红', value: '#e11d48' },
  { name: '钴蓝', value: '#2563eb' },
  { name: '浅薄荷', value: '#a7f3d0' },
  { name: '纯白', value: '#ffffff' },
]

// Simple Icons 16.35.0 的品牌图标作为默认标签类应用，用户可通过「自定义图标」编辑或移除。
export const sitePlaceholders = [
  { name: 'GitHub', icon: asset('github'), surface: '#e2e8ef', url: 'https://github.com' },
  { name: '哔哩哔哩', icon: asset('bilibili'), surface: '#fbdfe9', url: 'https://www.bilibili.com' },
  { name: 'Gmail', icon: asset('gmail'), surface: '#fce4dc', url: 'https://mail.google.com' },
  { name: 'Notion', icon: asset('notion'), surface: '#f3eadc', url: 'https://www.notion.so' },
  { name: 'Figma', icon: asset('figma'), surface: '#e8e0fb', url: 'https://www.figma.com' },
  { name: 'YouTube', icon: asset('youtube'), surface: '#f8dede', url: 'https://www.youtube.com' },
  { name: '知乎', icon: asset('zhihu'), surface: '#dceafa', url: 'https://www.zhihu.com' },
  { name: 'Spotify', icon: asset('spotify'), surface: '#d9f0e1', url: 'https://open.spotify.com' },
  { name: 'Google Drive', icon: asset('googledrive'), surface: '#e1ede2', url: 'https://drive.google.com' },
  { name: 'Discord', icon: asset('discord'), surface: '#e3e7ff', url: 'https://discord.com' },
  { name: 'Reddit', icon: asset('reddit'), surface: '#fce6d7', url: 'https://www.reddit.com' },
  { name: '维基百科', icon: asset('wikipedia'), surface: '#e8e9ed', url: 'https://www.wikipedia.org' },
]

/** 首次使用或旧备份升级时生成一组可编辑的标签类应用。 */
export function defaultDeskTags(): DeskTag[] {
  return sitePlaceholders.map((site, index) => ({
    id: `tag-${index + 1}`,
    name: site.name,
    url: site.url,
    text: site.name.slice(0, 1).toUpperCase(),
    color: site.surface,
    icon: site.icon,
  }))
}
