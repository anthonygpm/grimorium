import * as THREE from 'three'

import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js'

import { type EstiloVisual, sementeira, type Pintura } from './estilos.ts'
import { carregarModelo, familiaDoEstilo, instanciar, orientacaoDoValor } from './modelos3d.ts'

/**
 * Dados em 3D com three.js, sem física: cada dado gira e para com o valor sorteado pelo
 * servidor de frente para a câmera, então todos na mesa veem o mesmo resultado.
 *
 * Um único WebGLRenderer, escondido, desenha todos os dados um por vez; cada dado copia a
 * imagem para o próprio canvas 2D. Assim não importa quantos dados há na tela: o navegador
 * só abre um contexto WebGL.
 */

let renderizador: THREE.WebGLRenderer | null = null

function obterRenderizador(): THREE.WebGLRenderer {
  if (!renderizador) {
    renderizador = new THREE.WebGLRenderer({ antialias: true, alpha: true })
    renderizador.setPixelRatio(1)
    renderizador.outputColorSpace = THREE.SRGBColorSpace
  }
  return renderizador
}

interface Face {
  /** Vértices em volta da face, vistos de fora. O primeiro aponta para o "alto" do número. */
  vertices: THREE.Vector3[]
  centro: THREE.Vector3
  normal: THREE.Vector3
  valor: number
}

const Z = new THREE.Vector3(0, 0, 1)

/** Faces (polígonos) de um sólido do three.js, juntando os triângulos de mesma normal. */
function facesDaGeometria(geometria: THREE.BufferGeometry): Face[] {
  const g = geometria.index ? geometria.toNonIndexed() : geometria
  const p = g.getAttribute('position')
  const grupos: { normal: THREE.Vector3; pontos: THREE.Vector3[] }[] = []
  for (let i = 0; i < p.count; i += 3) {
    const a = new THREE.Vector3().fromBufferAttribute(p, i)
    const b = new THREE.Vector3().fromBufferAttribute(p, i + 1)
    const c = new THREE.Vector3().fromBufferAttribute(p, i + 2)
    const normal = new THREE.Vector3().subVectors(b, a).cross(new THREE.Vector3().subVectors(c, a)).normalize()
    let grupo = grupos.find((x) => x.normal.dot(normal) > 0.999)
    if (!grupo) {
      grupo = { normal, pontos: [] }
      grupos.push(grupo)
    }
    for (const v of [a, b, c]) {
      if (!grupo.pontos.some((q) => q.distanceToSquared(v) < 1e-8)) {
        grupo.pontos.push(v)
      }
    }
  }
  return grupos.map(({ normal, pontos }) => face(ordenarEmVolta(pontos, normal)))
}

function ordenarEmVolta(pontos: THREE.Vector3[], normal: THREE.Vector3): THREE.Vector3[] {
  const centro = pontos.reduce((s, v) => s.add(v), new THREE.Vector3()).divideScalar(pontos.length)
  const u = new THREE.Vector3().subVectors(pontos[0], centro).normalize()
  const w = new THREE.Vector3().crossVectors(normal, u)
  const angulo = (v: THREE.Vector3) => {
    const d = new THREE.Vector3().subVectors(v, centro)
    return Math.atan2(d.dot(w), d.dot(u))
  }
  return [...pontos].sort((a, b) => angulo(a) - angulo(b))
}

function face(vertices: THREE.Vector3[]): Face {
  const centro = vertices.reduce((s, v) => s.add(v), new THREE.Vector3()).divideScalar(vertices.length)
  const normal = new THREE.Vector3()
    .subVectors(vertices[1], vertices[0])
    .cross(new THREE.Vector3().subVectors(vertices[2], vertices[0]))
    .normalize()
  if (normal.dot(centro) < 0) {
    normal.negate()
    vertices.reverse()
  }
  return { vertices, centro, normal, valor: 0 }
}

/** d10: trapezoedro pentagonal, com as pipas planas e o polo no "alto" de cada número. */
function facesDoD10(): Face[] {
  const c = Math.cos(Math.PI / 5)
  const a = (1 - c) / (1 + c)
  const topo = new THREE.Vector3(0, 0, 1)
  const base = new THREE.Vector3(0, 0, -1)
  const anel = Array.from({ length: 10 }, (_, k) => {
    const t = (k * Math.PI) / 5
    return new THREE.Vector3(Math.cos(t), Math.sin(t), k % 2 === 0 ? a : -a)
  })
  const faces: Face[] = []
  for (let i = 0; i < 5; i++) {
    faces.push(face([topo, anel[2 * i], anel[2 * i + 1], anel[(2 * i + 2) % 10]]))
    faces.push(face([base, anel[(2 * i + 1) % 10], anel[(2 * i + 2) % 10], anel[(2 * i + 3) % 10]]))
  }
  // O polo fica sempre como primeiro vértice (o "alto" do número).
  for (const f of faces) {
    const polo = f.vertices.findIndex((v) => Math.abs(v.z) > 0.99)
    f.vertices = [...f.vertices.slice(polo), ...f.vertices.slice(0, polo)]
  }
  return faces
}

function facesDoDado(lados: number): Face[] {
  switch (lados) {
    case 4:
      return facesDaGeometria(new THREE.TetrahedronGeometry(1))
    case 6:
      return facesDaGeometria(new THREE.BoxGeometry(1, 1, 1))
    case 8:
      return facesDaGeometria(new THREE.OctahedronGeometry(1))
    case 10:
      return facesDoD10()
    case 12:
      return facesDaGeometria(new THREE.DodecahedronGeometry(1))
    default:
      return facesDaGeometria(new THREE.IcosahedronGeometry(1))
  }
}

/** Numera como um dado de verdade: faces opostas somam lados + 1. */
function numerar(faces: Face[]) {
  const n = faces.length
  let proximo = 1
  for (const f of faces) {
    if (f.valor) {
      continue
    }
    const oposta = faces
      .filter((o) => !o.valor && o !== f)
      .reduce((melhor, o) => (o.normal.dot(f.normal) < melhor.normal.dot(f.normal) ? o : melhor))
    f.valor = proximo
    oposta.valor = n + 1 - proximo
    proximo++
  }
}

/** O "alto" do número na face: aponta para o primeiro vértice (ou para o meio de uma aresta, no d6). */
function altoDaFace(f: Face, lados: number): THREE.Vector3 {
  const alvo = lados === 6 ? f.vertices[0].clone().add(f.vertices[1]).multiplyScalar(0.5) : f.vertices[0]
  return new THREE.Vector3().subVectors(alvo, f.centro).normalize()
}

function distanciaAteAresta(p: THREE.Vector3, a: THREE.Vector3, b: THREE.Vector3): number {
  return new THREE.Line3(a, b).closestPointToPoint(p, true, new THREE.Vector3()).distanceTo(p)
}

const LADO_DA_TEXTURA = 256

interface Rotulo {
  texto: string
  /** Posição no plano da face (0 = centro, 1 = raio da face) e giro do texto, em radianos. */
  x: number
  y: number
  giro: number
}

/** Pinta uma face: fundo, aresta grossa (ornamentado), disco, número e enfeites do estilo. */
function texturaDaFace(
  pintura: Pintura,
  fonte: string,
  contorno: { x: number; y: number }[],
  rotulos: Rotulo[],
  tamanhoDoNumero: number,
  semente: number,
): THREE.CanvasTexture {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = LADO_DA_TEXTURA
  const g = canvas.getContext('2d')!
  const m = LADO_DA_TEXTURA / 2
  const ponto = (x: number, y: number): [number, number] => [m + x * m, m - y * m]

  if (Array.isArray(pintura.corpo)) {
    const degrade = g.createLinearGradient(0, 0, LADO_DA_TEXTURA, LADO_DA_TEXTURA)
    degrade.addColorStop(0, pintura.corpo[0])
    degrade.addColorStop(1, pintura.corpo[1])
    g.fillStyle = degrade
  } else {
    g.fillStyle = pintura.corpo
  }
  g.fillRect(0, 0, LADO_DA_TEXTURA, LADO_DA_TEXTURA)

  const aleatorio = sementeira(semente)
  if (pintura.brilho) {
    g.fillStyle = pintura.brilho
    for (let i = 0; i < 26; i++) {
      g.globalAlpha = 0.25 + aleatorio() * 0.6
      g.beginPath()
      g.arc(aleatorio() * LADO_DA_TEXTURA, aleatorio() * LADO_DA_TEXTURA, 0.6 + aleatorio() * 1.8, 0, Math.PI * 2)
      g.fill()
    }
    g.globalAlpha = 1
  }
  if (pintura.respingo) {
    g.fillStyle = pintura.respingo
    for (let i = 0; i < 5; i++) {
      const [x, y] = ponto(aleatorio() * 1.4 - 0.7, aleatorio() * 1.4 - 0.7)
      g.globalAlpha = 0.55 + aleatorio() * 0.4
      g.beginPath()
      g.arc(x, y, 3 + aleatorio() * 9, 0, Math.PI * 2)
      g.fill()
      for (let j = 0; j < 4; j++) {
        g.beginPath()
        g.arc(x + (aleatorio() - 0.5) * 34, y + (aleatorio() - 0.5) * 34, 1 + aleatorio() * 3, 0, Math.PI * 2)
        g.fill()
      }
    }
    g.globalAlpha = 1
  }

  // Aresta: o contorno do polígono, por dentro da face.
  g.beginPath()
  contorno.forEach(({ x, y }, i) => {
    const [px, py] = ponto(x, y)
    if (i === 0) {
      g.moveTo(px, py)
    } else {
      g.lineTo(px, py)
    }
  })
  g.closePath()
  g.strokeStyle = pintura.aresta
  g.lineWidth = Math.max(2, pintura.espessuraAresta * LADO_DA_TEXTURA * 5)
  g.lineJoin = 'round'
  g.stroke()

  const tamanho = tamanhoDoNumero * m
  for (const rotulo of rotulos) {
    const [x, y] = ponto(rotulo.x, rotulo.y)
    g.save()
    g.translate(x, y)
    g.rotate(rotulo.giro)
    if (pintura.disco && rotulos.length === 1) {
      g.fillStyle = pintura.disco
      g.beginPath()
      g.arc(0, 0, tamanho * 0.78, 0, Math.PI * 2)
      g.fill()
      if (pintura.anel) {
        g.strokeStyle = pintura.anel
        g.lineWidth = 2
        g.setLineDash([5, 4])
        g.beginPath()
        g.arc(0, 0, tamanho * 0.92, 0, Math.PI * 2)
        g.stroke()
        g.setLineDash([])
      }
    }
    g.font = `600 ${tamanho}px ${fonte}`
    g.textAlign = 'center'
    g.textBaseline = 'middle'
    if (pintura.contornoNumero) {
      g.strokeStyle = pintura.contornoNumero
      g.lineWidth = Math.max(3, tamanho * 0.12)
      g.strokeText(rotulo.texto, 0, tamanho * 0.06)
    }
    g.fillStyle = pintura.numero
    g.fillText(rotulo.texto, 0, tamanho * 0.06)
    // 6 e 9 (e 66, 99...) ganham um traço embaixo para não confundir.
    if (/^[69]$/.test(rotulo.texto)) {
      g.fillRect(-tamanho * 0.22, tamanho * 0.44, tamanho * 0.44, Math.max(2, tamanho * 0.07))
    }
    g.restore()
  }

  const textura = new THREE.CanvasTexture(canvas)
  textura.colorSpace = THREE.SRGBColorSpace
  textura.anisotropy = 4
  return textura
}

interface Peca {
  objeto: THREE.Group
  /** Orientação final, com o valor sorteado de frente e o número em pé. */
  fim: THREE.Quaternion
  inicio: THREE.Quaternion
  eixo: THREE.Vector3
  voltas: number
  x: number
}

/** Um dado montado: as faces pintadas e a orientação em que ele mostra {@code valor}. */
function montarPeca(lados: number, valor: number, pintura: Pintura, fonte: string, rotular: (v: number) => string): Peca {
  const faces = facesDoDado(lados)
  numerar(faces)
  const raio = Math.max(...faces.flatMap((f) => f.vertices.map((v) => v.length())))
  const grupo = new THREE.Group()
  const semente = Math.floor(Math.random() * 1e6)

  // d4: cada vértice tem um valor; vale o do vértice de cima (que fica de frente).
  const verticesD4: THREE.Vector3[] = []
  if (lados === 4) {
    for (const f of faces) {
      for (const v of f.vertices) {
        if (!verticesD4.some((q) => q.distanceToSquared(v) < 1e-8)) {
          verticesD4.push(v)
        }
      }
    }
  }

  faces.forEach((f, indice) => {
    const alto = altoDaFace(f, lados)
    const lado = new THREE.Vector3().crossVectors(alto, f.normal)
    const r = Math.max(...f.vertices.map((v) => v.distanceTo(f.centro)))
    const plano = (v: THREE.Vector3) => {
      const d = new THREE.Vector3().subVectors(v, f.centro)
      return { x: d.dot(lado) / r, y: d.dot(alto) / r }
    }
    const contorno = f.vertices.map(plano)
    const raioInterno =
      Math.min(...f.vertices.map((v, i) => distanciaAteAresta(f.centro, v, f.vertices[(i + 1) % f.vertices.length]))) / r

    let rotulos: Rotulo[]
    let tamanhoDoNumero: number
    if (lados === 4) {
      rotulos = f.vertices.map((v) => {
        const p = plano(f.centro.clone().lerp(v, 0.56))
        return { texto: String(verticesD4.findIndex((q) => q.distanceToSquared(v) < 1e-8) + 1), x: p.x, y: p.y, giro: Math.atan2(p.x, p.y) }
      })
      tamanhoDoNumero = raioInterno * 0.8
    } else {
      const texto = rotular(f.valor)
      rotulos = [{ texto, x: 0, y: 0, giro: 0 }]
      tamanhoDoNumero = raioInterno * (texto.length > 1 ? 0.95 : 1.15)
    }

    const textura = texturaDaFace(pintura, fonte, contorno, rotulos, tamanhoDoNumero, semente + indice)
    const posicoes: number[] = []
    const uvs: number[] = []
    const normais: number[] = []
    for (let i = 1; i < f.vertices.length - 1; i++) {
      for (const v of [f.vertices[0], f.vertices[i], f.vertices[i + 1]]) {
        posicoes.push(v.x / raio, v.y / raio, v.z / raio)
        const { x, y } = plano(v)
        uvs.push(0.5 + x / 2, 0.5 + y / 2)
        normais.push(f.normal.x, f.normal.y, f.normal.z)
      }
    }
    const geometria = new THREE.BufferGeometry()
    geometria.setAttribute('position', new THREE.Float32BufferAttribute(posicoes, 3))
    geometria.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2))
    geometria.setAttribute('normal', new THREE.Float32BufferAttribute(normais, 3))
    const material = new THREE.MeshStandardMaterial({
      map: textura,
      roughness: Array.isArray(pintura.corpo) ? 0.3 : 0.5,
      metalness: 0.05,
    })
    grupo.add(new THREE.Mesh(geometria, material))
  })

  // Orientação final: a face (ou o vértice, no d4) do valor apontando para a câmera, número em pé.
  const fim = new THREE.Quaternion()
  if (lados === 4) {
    // O vértice do valor fica no alto, inclinado para a câmera, com uma face quase de frente:
    // como olhar um d4 de verdade na mesa, lendo o número da ponta de cima.
    const v = verticesD4[valor - 1] ?? verticesD4[0]
    const alto = new THREE.Vector3(0, 0.82, 0.57).normalize()
    fim.setFromUnitVectors(v.clone().normalize(), alto)
    const vizinhas = faces.filter((f) => f.vertices.some((q) => q.distanceToSquared(v) < 1e-8))
    let melhor = 0
    let melhorFrente = -Infinity
    for (let passo = 0; passo < 72; passo++) {
      const angulo = (passo / 72) * Math.PI * 2
      const q = new THREE.Quaternion().setFromAxisAngle(alto, angulo).multiply(fim)
      const frente = Math.max(...vizinhas.map((f) => f.normal.clone().applyQuaternion(q).z))
      if (frente > melhorFrente) {
        melhorFrente = frente
        melhor = angulo
      }
    }
    fim.premultiply(new THREE.Quaternion().setFromAxisAngle(alto, melhor + (Math.random() - 0.5) * 0.2))
  } else {
    const alvo = faces.find((f) => f.valor === valor) ?? faces[0]
    fim.setFromUnitVectors(alvo.normal, Z)
    const alto = altoDaFace(alvo, lados).applyQuaternion(fim)
    const endireitar = Math.atan2(alto.x, alto.y) + (Math.random() - 0.5) * 0.24
    fim.premultiply(new THREE.Quaternion().setFromAxisAngle(Z, endireitar))
  }

  const inicio = new THREE.Quaternion().setFromEuler(
    new THREE.Euler(Math.random() * Math.PI * 2, Math.random() * Math.PI * 2, Math.random() * Math.PI * 2),
  )
  const eixo = new THREE.Vector3(Math.random() - 0.3, Math.random() + 0.4, Math.random() - 0.5).normalize()
  return { objeto: grupo, fim, inicio, eixo, voltas: 3 + Math.random() * 2, x: 0 }
}

export interface OpcoesDoDado3D {
  lados: number
  valor: number
  pintura: Pintura
  fonte: string
  /** Lado do canvas, em pixels reais. */
  pixels: number
}

export interface Dado3D {
  /** Desenha o dado no instante {@code progresso} (0 = começo do giro, 1 = parado) e devolve a imagem. */
  quadro: (progresso: number) => HTMLCanvasElement
  descartar: () => void
}

const suavizar = (t: number) => 1 - (1 - t) ** 3

/** Luz de estúdio para os metais e o verniz dos modelos (gerada uma vez, no renderizador comum). */
let ambiente: THREE.Texture | null = null
function obterAmbiente(): THREE.Texture {
  if (!ambiente) {
    const pmrem = new THREE.PMREMGenerator(obterRenderizador())
    ambiente = pmrem.fromScene(new RoomEnvironment(), 0.04).texture
    pmrem.dispose()
  }
  return ambiente
}

/** Cena com as peças girando até o valor; descartarPecas libera o que é só delas. */
function cenaComPecas(pecas: Peca[], lados: number, relevo: number, pixels: number, descartarPecas: () => void, comAmbiente: boolean): Dado3D {
  const cena = new THREE.Scene()
  const camera = new THREE.PerspectiveCamera(26, 1, 0.1, 50)
  camera.position.set(0, 0, 5.2)
  if (comAmbiente) {
    cena.environment = obterAmbiente()
    cena.environmentIntensity = 0.9
  }
  cena.add(new THREE.AmbientLight(0xffffff, (1.4 - relevo * 0.6) * (comAmbiente ? 0.35 : 1)))
  const luz = new THREE.DirectionalLight(0xffffff, 1.2 + relevo * 1.4)
  luz.position.set(-2.1, 3.1, 3.3)
  cena.add(luz)
  const contraluz = new THREE.DirectionalLight(0xffffff, 0.35)
  contraluz.position.set(2.5, -1.5, 2)
  cena.add(contraluz)

  const escala = lados === 100 ? 0.56 : lados === 6 ? 0.98 : 1
  for (const peca of pecas) {
    peca.objeto.scale.setScalar(escala)
    cena.add(peca.objeto)
  }

  const giro = new THREE.Quaternion()
  return {
    quadro(progresso) {
      const k = Math.min(1, Math.max(0, progresso))
      const e = suavizar(k)
      for (const peca of pecas) {
        peca.objeto.quaternion.slerpQuaternions(peca.inicio, peca.fim, e)
        giro.setFromAxisAngle(peca.eixo, (1 - e) * peca.voltas * Math.PI * 2)
        peca.objeto.quaternion.premultiply(giro)
        peca.objeto.position.set(peca.x, Math.abs(Math.sin(k * Math.PI * 3)) * (1 - k) * 0.22, (1 - e) * 0.8)
      }
      const r = obterRenderizador()
      r.setSize(pixels, pixels, false)
      r.setClearColor(0x000000, 0)
      r.render(cena, camera)
      return r.domElement
    },
    descartar: descartarPecas,
  }
}

function giroInicial(): Pick<Peca, 'inicio' | 'eixo' | 'voltas'> {
  return {
    inicio: new THREE.Quaternion().setFromEuler(
      new THREE.Euler(Math.random() * Math.PI * 2, Math.random() * Math.PI * 2, Math.random() * Math.PI * 2),
    ),
    eixo: new THREE.Vector3(Math.random() - 0.3, Math.random() + 0.4, Math.random() - 0.5).normalize(),
    voltas: 3 + Math.random() * 2,
  }
}

/** Monta um dado desenhado aqui mesmo (sólido simples), para quando o modelo não carrega. */
export function montarDado({ lados, valor, pintura, fonte, pixels }: OpcoesDoDado3D): Dado3D {
  // d100: dezena (00 a 90) e unidade (0 a 9), como na mesa física; 100 é 00 + 0.
  const pecas: Peca[] =
    lados === 100
      ? [
          { ...montarPeca(10, Math.floor((valor % 100) / 10) + 1, pintura, fonte, (v) => `${v - 1}0`.padStart(2, '0')), x: -0.62 },
          { ...montarPeca(10, (valor % 10) + 1, pintura, fonte, (v) => String(v - 1)), x: 0.62 },
        ]
      : [{ ...montarPeca(lados === 4 || lados === 6 || lados === 8 || lados === 10 || lados === 12 ? lados : 20, valor, pintura, fonte, String), x: 0 }]
  const cena = new THREE.Group()
  pecas.forEach((p) => cena.add(p.objeto))
  return cenaComPecas(pecas, lados, pintura.relevo, pixels, () => {
    cena.traverse((objeto) => {
      if (objeto instanceof THREE.Mesh) {
        objeto.geometry.dispose()
        const material = objeto.material as THREE.MeshStandardMaterial
        material.map?.dispose()
        material.dispose()
      }
    })
  }, false)
}

/**
 * Monta o dado com o modelo do Blender do estilo. No d10 o 10 aparece como 0; no d100,
 * dezena (d10 de dezenas) e unidade. Rejeita se o modelo não carregar (aí vale o sólido simples).
 */
export async function montarDadoModelado(estilo: EstiloVisual, opcoes: OpcoesDoDado3D): Promise<Dado3D> {
  const { lados, valor, pintura, pixels } = opcoes
  const { familia, tinta } = familiaDoEstilo(estilo)
  const naFace = (n: number) => (n === 0 ? 10 : n)
  const pedidos: { arquivo: string; valor: number; x: number }[] =
    lados === 100
      ? [
          { arquivo: 'd10-dezenas', valor: naFace(Math.floor((valor % 100) / 10)), x: -0.62 },
          { arquivo: 'd10', valor: naFace(valor % 10), x: 0.62 },
        ]
      : [{ arquivo: `d${lados}`, valor, x: 0 }]
  const modelos = await Promise.all(pedidos.map((p) => carregarModelo(familia, p.arquivo)))
  const descartes: (() => void)[] = []
  const pecas: Peca[] = modelos.map((modelo, i) => {
    const { objeto, descartar } = instanciar(modelo, tinta)
    descartes.push(descartar)
    const grupo = new THREE.Group()
    grupo.add(objeto)
    return { objeto: grupo, fim: orientacaoDoValor(modelo.meta, pedidos[i].valor), x: pedidos[i].x, ...giroInicial() }
  })
  return cenaComPecas(pecas, lados, pintura.relevo, pixels, () => descartes.forEach((d) => d()), true)
}
