import type { CloudMeta } from '@/types'

export interface CloudBuffers {
  count: number
  positions: Float32Array
  rgb?: Uint8Array
  intensity?: Float32Array
  classification?: Uint8Array
}

export function parseCloud(buffer: ArrayBuffer, meta: CloudMeta, levelName = 'preview'): CloudBuffers {
  const level = meta.levels.find((l) => l.name === levelName) || meta.levels.find((l) => l.name === 'full') || meta.levels[0]
  const count = level?.pointCount ?? meta.pointCount
  const attrs = meta.attributes
  const stride = 12 + (attrs.rgb ? 3 : 0) + (attrs.intensity ? 4 : 0) + (attrs.classification ? 1 : 0)
  if (!buffer.byteLength || buffer.byteLength < count * stride) {
    throw new Error(`点云数据长度不足: ${buffer.byteLength} < ${count * stride}`)
  }
  const view = new DataView(buffer)
  const positions = new Float32Array(count * 3)
  const rgb = attrs.rgb ? new Uint8Array(count * 3) : undefined
  const intensity = attrs.intensity ? new Float32Array(count) : undefined
  const classification = attrs.classification ? new Uint8Array(count) : undefined

  let offset = 0
  for (let i = 0; i < count; i++) {
    positions[i * 3] = view.getFloat32(offset, true)
    positions[i * 3 + 1] = view.getFloat32(offset + 4, true)
    positions[i * 3 + 2] = view.getFloat32(offset + 8, true)
    offset += 12
    if (rgb) {
      rgb[i * 3] = view.getUint8(offset)
      rgb[i * 3 + 1] = view.getUint8(offset + 1)
      rgb[i * 3 + 2] = view.getUint8(offset + 2)
      offset += 3
    }
    if (intensity) {
      intensity[i] = view.getFloat32(offset, true)
      offset += 4
    }
    if (classification) {
      classification[i] = view.getUint8(offset)
      offset += 1
    }
  }
  return { count, positions, rgb, intensity, classification }
}
