import { loadWallpaperImage } from '@/stores/wallpaper'

const formats = ['image/jpeg', 'image/png', 'image/webp', 'image/avif']
const maxFileSize = 20 * 1024 * 1024
const maxEdge = 2560

/** 校验并压缩上传图片，保留适合桌面显示的尺寸和原始宽高比。 */
export async function prepareWallpaper(file: File): Promise<Blob> {
  if (!formats.includes(file.type) || file.size > maxFileSize) {
    throw new Error('请选择 20 MiB 以内的 JPG、PNG、WebP 或 AVIF 图片。')
  }
  const source = URL.createObjectURL(file)
  try {
    const image = await loadWallpaperImage(source)
    const ratio = Math.min(1, maxEdge / Math.max(image.naturalWidth, image.naturalHeight))
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(image.naturalWidth * ratio))
    canvas.height = Math.max(1, Math.round(image.naturalHeight * ratio))
    const context = canvas.getContext('2d')
    if (!context) throw new Error('当前浏览器无法处理图片。')
    context.drawImage(image, 0, 0, canvas.width, canvas.height)
    return await new Promise<Blob>((resolve, reject) => {
      canvas.toBlob((blob) => blob ? resolve(blob) : reject(new Error('图片压缩失败。')), 'image/webp', 0.86)
    })
  } finally {
    URL.revokeObjectURL(source)
  }
}
