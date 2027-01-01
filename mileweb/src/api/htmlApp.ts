import { request } from './auth'

/** 私有 HTML 应用的列表只返回文件信息，点击运行时才加载源码。 */
export interface HtmlApp {
  appCode: string
  /** 从应用详情上传时关联的应用中心编码，仅在当前账号下有效。 */
  centerCode?: string
  name: string
  /** 关联卡片保存的图标，未设置时使用默认图标。 */
  appearanceJson?: string
  fileName: string
  size: number
  createTime: string
  /** 旧版服务端可能不返回版本，此时直接读取源码。 */
  version?: string
}

export interface HtmlAppDetail extends HtmlApp {
  source: string
  assets?: string
}

export const htmlAppApi = {
  list: () => request<HtmlApp[]>({ path: '/htmlApp/list' }),
  summary: (appCode: string) => request<HtmlApp>({ path: '/htmlApp/summary', query: { appCode } }),
  get: (appCode: string) => request<HtmlAppDetail>({ path: '/htmlApp/get', query: { appCode } }),
  upload(files: File[], target?: { centerCode: string; name: string }) {
    const body = new FormData()
    for (const file of files) body.append('file', file, file.webkitRelativePath || file.name)
    if (target) {
      body.append('centerCode', target.centerCode)
      body.append('name', target.name)
    }
    return request<HtmlApp>({ method: 'POST', path: '/htmlApp/upload', body })
  },
}
