import * as THREE from 'three'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'

import type { EstiloVisual } from './estilos.ts'

/**
 * Dados modelados no Blender (ferramentas/dados-blender): um .glb por família de estilo e
 * por dado, em /dados/<familia>/<dado>.glb. Cada um traz, nos extras, a normal e o "alto"
 * de cada face, para virar o valor sorteado de frente.
 */

interface FaceDoModelo {
  valor: number
  normal: [number, number, number]
  alto: [number, number, number]
}

interface MetaDoModelo {
  lados: number
  faces: FaceDoModelo[]
  /** d4: direção de cada vértice; o valor é o do vértice de cima. */
  vertices?: [number, number, number][]
}

export interface Modelo {
  cena: THREE.Object3D
  meta: MetaDoModelo
}

/** Família do modelo e, no ornamentado, a cor que tinge a face. */
export function familiaDoEstilo(estilo: EstiloVisual): { familia: string; tinta?: string } {
  switch (estilo) {
    case 'ornamentado-amarelo':
      return { familia: 'ornamentado', tinta: '#e6b21d' }
    case 'ornamentado-vermelho':
      return { familia: 'ornamentado', tinta: '#c8283f' }
    case 'ornamentado-azul':
      return { familia: 'ornamentado', tinta: '#1f8fd8' }
    case 'ornamentado-verde':
      return { familia: 'ornamentado', tinta: '#2fb34a' }
    default:
      return { familia: estilo }
  }
}

const carregador = new GLTFLoader()
const cache = new Map<string, Promise<Modelo>>()

/** Baixa (uma vez) o modelo de um dado. {@code arquivo}: d4, d6, d8, d10, d12, d20 ou d10-dezenas. */
export function carregarModelo(familia: string, arquivo: string): Promise<Modelo> {
  const url = `/dados/${familia}/${arquivo}.glb`
  let pedido = cache.get(url)
  if (!pedido) {
    pedido = carregador.loadAsync(url).then((gltf) => {
      let meta: MetaDoModelo | null = null
      gltf.scene.traverse((objeto) => {
        const extra = (objeto.userData as { grimorium?: string }).grimorium
        if (extra) {
          meta = JSON.parse(extra) as MetaDoModelo
        }
      })
      if (!meta) {
        throw new Error(`Modelo sem metadados: ${url}`)
      }
      return { cena: gltf.scene, meta }
    })
    // Falhou (offline, arquivo ausente): esquece, para tentar de novo depois.
    pedido.catch(() => cache.delete(url))
    cache.set(url, pedido)
  }
  return pedido
}

const Z = new THREE.Vector3(0, 0, 1)
const v3 = (a: [number, number, number]) => new THREE.Vector3(a[0], a[1], a[2])

/** Orientação em que o modelo mostra {@code valor} de frente para a câmera, com o número em pé. */
export function orientacaoDoValor(meta: MetaDoModelo, valor: number): THREE.Quaternion {
  const fim = new THREE.Quaternion()
  if (meta.vertices) {
    // d4: o vértice do valor no alto, inclinado para a câmera, com uma face quase de frente.
    const v = v3(meta.vertices[valor - 1] ?? meta.vertices[0]).normalize()
    const alto = new THREE.Vector3(0, 0.82, 0.57).normalize()
    fim.setFromUnitVectors(v, alto)
    const vizinhas = meta.faces.map((f) => v3(f.normal)).filter((n) => n.dot(v) > 0)
    let melhor = 0
    let melhorFrente = -Infinity
    for (let passo = 0; passo < 72; passo++) {
      const angulo = (passo / 72) * Math.PI * 2
      const q = new THREE.Quaternion().setFromAxisAngle(alto, angulo).multiply(fim)
      const frente = Math.max(...vizinhas.map((n) => n.clone().applyQuaternion(q).z))
      if (frente > melhorFrente) {
        melhorFrente = frente
        melhor = angulo
      }
    }
    return fim.premultiply(new THREE.Quaternion().setFromAxisAngle(alto, melhor + (Math.random() - 0.5) * 0.2))
  }
  const face = meta.faces.find((f) => f.valor === valor) ?? meta.faces[0]
  fim.setFromUnitVectors(v3(face.normal).normalize(), Z)
  const alto = v3(face.alto).applyQuaternion(fim)
  const endireitar = Math.atan2(alto.x, alto.y) + (Math.random() - 0.5) * 0.24
  return fim.premultiply(new THREE.Quaternion().setFromAxisAngle(Z, endireitar))
}

/** Cópia do modelo para um dado; no ornamentado, a face ganha a cor do estilo. */
export function instanciar(modelo: Modelo, tinta?: string): { objeto: THREE.Object3D; descartar: () => void } {
  const objeto = modelo.cena.clone(true)
  const proprios: THREE.Material[] = []
  objeto.traverse((o) => {
    if (o instanceof THREE.Mesh) {
      const materiais = Array.isArray(o.material) ? o.material : [o.material]
      const novos = materiais.map((m: THREE.Material) => {
        if (tinta && m.name === 'face' && m instanceof THREE.MeshStandardMaterial) {
          const tingido = m.clone()
          tingido.color.set(tinta)
          proprios.push(tingido)
          return tingido
        }
        return m
      })
      o.material = Array.isArray(o.material) ? novos : novos[0]
    }
  })
  return { objeto, descartar: () => proprios.forEach((m) => m.dispose()) }
}
