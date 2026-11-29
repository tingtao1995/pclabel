import type { BoxData, CameraFrameView } from '@/types'

export type Point2 = [number, number]

export interface ProjectedEdge {
  a: Point2
  b: Point2
}

export interface ProjectedBox {
  corners: Array<Point2 | null>
  edges: ProjectedEdge[]
  labelAnchor: Point2 | null
  visible: boolean
}

const EDGE_INDEXES: Array<[number, number]> = [
  [0, 1], [1, 2], [2, 3], [3, 0],
  [4, 5], [5, 6], [6, 7], [7, 4],
  [0, 4], [1, 5], [2, 6], [3, 7]
]

const LOCAL_CORNERS: Array<[number, number, number]> = [
  [-1, -1, -1], [1, -1, -1], [1, 1, -1], [-1, 1, -1],
  [-1, -1, 1], [1, -1, 1], [1, 1, 1], [-1, 1, 1]
]

export function validateCalibration(view: Pick<CameraFrameView, 'intrinsics' | 'extrinsics'>): boolean {
  const k = view.intrinsics
  const t = view.extrinsics
  if (!k || !t || k.length !== 3 || t.length !== 4) return false
  return [k, t].every((matrix) => matrix.every((row) =>
    Array.isArray(row) && row.length === (matrix.length === 3 ? 3 : 4) &&
    row.every((value) => typeof value === 'number' && Number.isFinite(value))))
}

export function projectBox(
  box: BoxData,
  view: Pick<CameraFrameView, 'intrinsics' | 'extrinsics'>
): ProjectedBox | null {
  if (!validateCalibration(view)) return null
  const k = view.intrinsics as number[][]
  const t = view.extrinsics as number[][]
  const center = vector(box.center)
  const size = vector(box.size)
  const rotation = rotationZyx(number(box.roll), number(box.pitch), number(box.yaw))

  const corners: Array<Point2 | null> = LOCAL_CORNERS.map((local) => {
    const half = [size[0] / 2, size[1] / 2, size[2] / 2]
    const lx = local[0] * half[0]
    const ly = local[1] * half[1]
    const lz = local[2] * half[2]
    const wx = rotation[0][0] * lx + rotation[0][1] * ly + rotation[0][2] * lz + center[0]
    const wy = rotation[1][0] * lx + rotation[1][1] * ly + rotation[1][2] * lz + center[1]
    const wz = rotation[2][0] * lx + rotation[2][1] * ly + rotation[2][2] * lz + center[2]
    const cx = t[0][0] * wx + t[0][1] * wy + t[0][2] * wz + t[0][3]
    const cy = t[1][0] * wx + t[1][1] * wy + t[1][2] * wz + t[1][3]
    const cz = t[2][0] * wx + t[2][1] * wy + t[2][2] * wz + t[2][3]
    if (cz <= 1e-3) return null
    const px = k[0][0] * cx + k[0][1] * cy + k[0][2] * cz
    const py = k[1][0] * cx + k[1][1] * cy + k[1][2] * cz
    const pw = k[2][0] * cx + k[2][1] * cy + k[2][2] * cz
    if (Math.abs(pw) < 1e-9) return null
    const u = px / pw
    const v = py / pw
    if (!Number.isFinite(u) || !Number.isFinite(v)) return null
    return [u, v]
  })

  const edges: ProjectedEdge[] = []
  for (const [i, j] of EDGE_INDEXES) {
    const a = corners[i]
    const b = corners[j]
    if (a && b) edges.push({ a, b })
  }

  let labelAnchor: Point2 | null = null
  for (const corner of corners) {
    if (!corner) continue
    if (!labelAnchor || corner[1] < labelAnchor[1]) labelAnchor = corner
  }

  return { corners, edges, labelAnchor, visible: edges.length > 0 }
}

function vector(value: unknown): [number, number, number] {
  if (Array.isArray(value) && value.length >= 3) {
    return [number(value[0]), number(value[1]), number(value[2])]
  }
  return [0, 0, 0]
}

function number(value: unknown): number {
  const n = Number(value)
  return Number.isFinite(n) ? n : 0
}

function rotationZyx(roll: number, pitch: number, yaw: number): number[][] {
  const cy = Math.cos(yaw)
  const sy = Math.sin(yaw)
  const cp = Math.cos(pitch)
  const sp = Math.sin(pitch)
  const cr = Math.cos(roll)
  const sr = Math.sin(roll)
  return [
    [cy * cp, cy * sp * sr - sy * cr, cy * sp * cr + sy * sr],
    [sy * cp, sy * sp * sr + cy * cr, sy * sp * cr - cy * sr],
    [-sp, cp * sr, cp * cr]
  ]
}
