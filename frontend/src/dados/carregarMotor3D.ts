/** O three.js só baixa quando o primeiro dado 3D aparece. */
let motor: Promise<typeof import('./motor3d.ts')> | null = null

export function carregarMotor3D() {
  motor ??= import('./motor3d.ts')
  return motor
}
