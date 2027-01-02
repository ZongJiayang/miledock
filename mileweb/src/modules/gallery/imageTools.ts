/** 图库支持上传的图片类型、单文件大小与浏览器端缩略图/裁剪工具。 */
export const GALLERY_ACCEPT = 'image/png,image/jpeg,image/webp,image/gif,image/svg+xml'
export const GALLERY_MAX_FILE_BYTES = 10 * 1024 * 1024
export const GALLERY_MAX_FILES = 10
const SUPPORTED_MIME = /^image\/(png|jpeg|webp|gif|svg\+xml)$/
const SUPPORTED_NAME = /\.(png|jpe?g|webp|gif|svg)$/i

export function isSupportedImageFile(file: File): boolean {
  if (file.type) return SUPPORTED_MIME.test(file.type)
  return SUPPORTED_NAME.test(file.name)
}

export function validateImageFile(file: File): string {
  if (!isSupportedImageFile(file)) return `「${file.name}」不是支持的图片格式`
  if (file.size <= 0) return `「${file.name}」是空文件`
  if (file.size > GALLERY_MAX_FILE_BYTES) return `「${file.name}」超过 10 MiB 限制`
  return ''
}

interface LoadedImage {
  source: CanvasImageSource
  width: number
  height: number
  release: () => void
}

/** 解码图片：位图优先用 createImageBitmap，SVG 等无法直接解码时回退到 <img>。 */
async function loadImage(file: Blob): Promise<LoadedImage> {
  try {
    const bitmap = await createImageBitmap(file)
    return { source: bitmap, width: bitmap.width, height: bitmap.height, release: () => bitmap.close() }
  } catch {
    // 回退到 <img> 解码，兼容浏览器不支持 createImageBitmap 的 SVG 场景。
  }
  const url = URL.createObjectURL(file)
  try {
    const image = new Image()
    image.src = url
    await image.decode()
    return {
      source: image,
      width: image.naturalWidth,
      height: image.naturalHeight,
      release: () => URL.revokeObjectURL(url),
    }
  } catch (cause) {
    URL.revokeObjectURL(url)
    throw cause
  }
}

function canvasToBlob(canvas: HTMLCanvasElement, type: string, quality?: number): Promise<Blob> {
  return new Promise((resolve, reject) => {
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('canvas 无法生成图片'))), type, quality)
  })
}

/** 生成最长边不超过 512 像素的缩略图；失败时返回 null，由服务端回退读取原图。 */
export async function makeGalleryThumbnail(file: File): Promise<Blob | null> {
  let loaded: LoadedImage | undefined
  try {
    loaded = await loadImage(file)
    const { width, height } = loaded
    if (!width || !height) return null
    const scale = Math.min(1, 512 / Math.max(width, height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(width * scale))
    canvas.height = Math.max(1, Math.round(height * scale))
    const context = canvas.getContext('2d')
    if (!context) return null
    context.drawImage(loaded.source, 0, 0, canvas.width, canvas.height)
    // GIF 缩略图只保留首帧静态画面，原图仍保留完整动图；带透明通道的格式输出 PNG。
    const type = file.type === 'image/png' || file.type === 'image/svg+xml' || file.type === 'image/gif'
      ? 'image/png'
      : 'image/jpeg'
    return await canvasToBlob(canvas, type, 0.84)
  } catch {
    return null
  } finally {
    loaded?.release()
  }
}

/** 将选中图片居中裁剪为正方形 PNG，用于应用图标等需要统一尺寸的场景。 */
export async function cropImageToSquarePng(blob: Blob, size = 128): Promise<Blob> {
  const loaded = await loadImage(blob)
  try {
    if (!loaded.width || !loaded.height) throw new Error('无法读取图片尺寸')
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = size
    const context = canvas.getContext('2d')
    if (!context) throw new Error('无法创建画布')
    const side = Math.min(loaded.width, loaded.height)
    context.drawImage(
      loaded.source,
      (loaded.width - side) / 2,
      (loaded.height - side) / 2,
      side,
      side,
      0,
      0,
      size,
      size,
    )
    return await canvasToBlob(canvas, 'image/png')
  } finally {
    loaded.release()
  }
}

export async function galleryBlobToDataUrl(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => (typeof reader.result === 'string' ? resolve(reader.result) : reject(new Error('读取失败')))
    reader.onerror = () => reject(reader.error ?? new Error('读取失败'))
    reader.readAsDataURL(blob)
  })
}
