/** 在隔离页面内把包中的相对引用转换为 data URL，浏览器可直接加载样式和脚本。 */
function renderSite(source: string, assets: Record<string, string>, preamble: string) {
  const origin = 'https://site.invalid/'
  const parsed = new DOMParser().parseFromString(preamble + source, 'text/html')
  const types: Record<string, string> = {
    js: 'text/javascript', mjs: 'text/javascript', css: 'text/css',
    png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', gif: 'image/gif',
    webp: 'image/webp', avif: 'image/avif', svg: 'image/svg+xml', ico: 'image/x-icon',
    woff: 'font/woff', woff2: 'font/woff2',
  }
  function resolve(ref: string, from: string) {
    if (!ref || ref.startsWith('#') || ref.startsWith('//') || /^[\w+.-]+:/.test(ref)) return
    try {
      const path = decodeURIComponent(new URL(ref, new URL(from, origin)).pathname.slice(1))
      if (Object.hasOwn(assets, path)) return path
    } catch {
      // 保留无法解析的引用，由沙箱的策略处理。
    }
  }
  function assetUrl(path: string): string | undefined {
    const mime = types[path.split('.').pop()?.toLowerCase() ?? '']
    if (!mime) return
    if (mime === 'text/css') {
      const bytes = Uint8Array.from(atob(assets[path]), (byte) => byte.charCodeAt(0))
      const css = rewriteCss(new TextDecoder().decode(bytes), path)
      return 'data:text/css;charset=utf-8,' + encodeURIComponent(css)
    }
    return 'data:' + mime + ';base64,' + assets[path]
  }
  function rewriteCss(css: string, from: string) {
    // 支持样式表引用包内图片和字体，避免让包内 CSS 递归展开。
    return css.replace(/url\(\s*(?:"([^"]*)"|'([^']*)'|([^\s)]+))\s*\)/gi, (original, a, b, c) => {
      const path = resolve(a ?? b ?? c, from)
      const url = path && !/\.css$/i.test(path) && assetUrl(path)
      return url ? 'url("' + url + '")' : original
    })
  }
  for (const element of parsed.querySelectorAll('script[src], link[rel~="stylesheet"][href], img[src]')) {
    const attr = element.localName === 'link' ? 'href' : 'src'
    const path = resolve(element.getAttribute(attr) ?? '', 'index.html')
    const url = path && assetUrl(path)
    if (url) element.setAttribute(attr, url)
  }
  for (const node of parsed.querySelectorAll('style')) {
    node.textContent = rewriteCss(node.textContent ?? '', 'index.html')
  }
  for (const node of parsed.querySelectorAll('[style]')) {
    node.setAttribute('style', rewriteCss(node.getAttribute('style') ?? '', 'index.html'))
  }
  document.open()
  document.write('<!doctype html>' + parsed.documentElement.outerHTML)
  document.close()
}

export function siteDocument(preamble: string, source: string, assets: string) {
  // JSON 中的尖括号必须转义，防止任意资源正文提前结束引导脚本。
  const args = JSON.stringify([source, JSON.parse(assets), preamble]).replaceAll('<', '\\u003c')
  return preamble + '<script>(' + renderSite.toString() + ')(...' + args + ')<\/script>'
}
