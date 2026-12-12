"""Modela um dado no Blender (headless), pinta as faces, renderiza uma prévia e exporta .glb.

Uso: venv/bin/python dado.py <d4|d6|d8|d10|d12|d20> <ornamentado|pavor> [cor_hex]

O .glb leva, em extras da cena, para cada valor a normal e o "alto" da face (já no eixo
Y-up do glTF), para o three.js virar o dado e mostrar o valor sorteado de frente.
"""
import json
import math
import random
import sys

import bpy
import bmesh
import numpy as np
from mathutils import Vector
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ARGS = [a for a in sys.argv[1:] if not a.startswith("--")]
TIPO = ARGS[0] if len(ARGS) > 0 else "d20"
ESTILO = ARGS[1] if len(ARGS) > 1 else "ornamentado"
VALOR_PREVIA = int(ARGS[2]) if len(ARGS) > 2 else None
DEZENAS = "--dezenas" in sys.argv  # d10 do d100: 00, 10, ..., 90
SEM_PREVIA = "--sem-previa" in sys.argv
COR_PREVIA = "#1f8fd8"  # tinta do ornamentado só na prévia (no site a cor vem do estilo)
SAIDA = "/home/claude/blender/saida"
SERIFA = "/usr/share/fonts/truetype/google-fonts/ofl/crimsontext/CrimsonText-BoldItalic.ttf"
SEM_SERIFA = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FONTE = SERIFA
CELULA = {"d4": 320, "d6": 384, "d8": 320, "d10": 288, "d12": 256, "d20": 224}.get(TIPO, 256)
SS = 2  # supersampling ao desenhar

random.seed(7)

# ---------------------------------------------------------------- geometria


def base(bm, tipo):
    if tipo == "d6":
        bmesh.ops.create_cube(bm, size=2 / math.sqrt(3))
    elif tipo == "d4":
        v = [Vector(p).normalized() for p in [(1, 1, 1), (-1, -1, 1), (-1, 1, -1), (1, -1, -1)]]
        vs = [bm.verts.new(p) for p in v]
        for f in [(0, 1, 2), (0, 3, 1), (0, 2, 3), (1, 3, 2)]:
            bm.faces.new([vs[i] for i in f])
    elif tipo == "d8":
        v = [(1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)]
        vs = [bm.verts.new(p) for p in v]
        for f in [(0, 2, 4), (2, 1, 4), (1, 3, 4), (3, 0, 4), (2, 0, 5), (1, 2, 5), (3, 1, 5), (0, 3, 5)]:
            bm.faces.new([vs[i] for i in f])
    elif tipo == "d10":
        c = math.cos(math.pi / 5)
        a = (1 - c) / (1 + c)
        topo = bm.verts.new((0, 0, 1))
        fundo = bm.verts.new((0, 0, -1))
        anel = [bm.verts.new((math.cos(k * math.pi / 5), math.sin(k * math.pi / 5), a if k % 2 == 0 else -a)) for k in range(10)]
        for i in range(5):
            bm.faces.new([topo, anel[2 * i], anel[2 * i + 1], anel[(2 * i + 2) % 10]][::-1])
            bm.faces.new([fundo, anel[(2 * i + 1) % 10], anel[(2 * i + 2) % 10], anel[(2 * i + 3) % 10]])
    elif tipo == "d12":
        bmesh.ops.create_icosphere(bm, subdivisions=1, radius=1)
        dual(bm)
    else:
        bmesh.ops.create_icosphere(bm, subdivisions=1, radius=1)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    # raio circunscrito = 1
    r = max(v.co.length for v in bm.verts)
    for v in bm.verts:
        v.co /= r


def dual(bm):
    """Icosaedro -> dodecaedro (centros das faces viram vértices)."""
    centros = {f.index: f.calc_center_median().normalized() for f in bm.faces}
    bm.faces.ensure_lookup_table()
    novas = []
    for v in bm.verts:
        ao_redor = [f for f in v.link_faces]
        n = v.co.normalized()
        u = (centros[ao_redor[0].index] - n * centros[ao_redor[0].index].dot(n)).normalized()
        w = n.cross(u)
        ao_redor.sort(key=lambda f: math.atan2(centros[f.index].dot(w), centros[f.index].dot(u)))
        novas.append([centros[f.index].copy() for f in ao_redor])
    bm.clear()
    cache = {}
    for poli in novas:
        vs = []
        for p in poli:
            k = tuple(round(x, 5) for x in p)
            if k not in cache:
                cache[k] = bm.verts.new(p)
            vs.append(cache[k])
        bm.faces.new(vs)


def numerar(faces):
    n = len(faces)
    livres = list(faces)
    proximo = 1
    valores = {}
    while livres:
        f = livres.pop(0)
        oposta = min(livres, key=lambda o: o["normal"].dot(f["normal"]))
        livres.remove(oposta)
        valores[id(f)] = proximo
        valores[id(oposta)] = n + 1 - proximo
        proximo += 1
    for f in faces:
        f["valor"] = valores[id(f)]


# ---------------------------------------------------------------- textura de cada face


def fonte(tam, arquivo=None):
    return ImageFont.truetype(arquivo or FONTE, int(tam))


def texto_centrado(d, xy, texto, tam, cor, giro=0, img=None, arquivo=None):
    """Desenha texto centrado (com giro) colando uma camada rodada."""
    f = fonte(tam, arquivo)
    caixa = d.textbbox((0, 0), texto, font=f)
    w, h = caixa[2] - caixa[0], caixa[3] - caixa[1]
    camada = Image.new("L", (int(w * 1.6) + 4, int(h * 1.6) + 4), 0)
    dl = ImageDraw.Draw(camada)
    dl.text(((camada.width - w) / 2 - caixa[0], (camada.height - h) / 2 - caixa[1]), texto, font=f, fill=255)
    if texto in ("6", "9"):
        traco_y = (camada.height + h) / 2 + h * 0.08
        dl.rectangle(((camada.width - w * 0.6) / 2, traco_y, (camada.width + w * 0.6) / 2, traco_y + max(3, h * 0.07)), fill=255)
    camada = camada.rotate(-math.degrees(giro), resample=Image.BICUBIC, expand=True)
    img.paste(cor, (int(xy[0] - camada.width / 2), int(xy[1] - camada.height / 2)), camada)


def poligono_interno(pts, recuo):
    """Polígono recuado (cada aresta deslocada para dentro por 'recuo')."""
    n = len(pts)
    cx = sum(p[0] for p in pts) / n
    cy = sum(p[1] for p in pts) / n
    # aproximação: escala pelo centro mantendo o recuo nas arestas
    rin = min(dist_ponto_reta((cx, cy), pts[i], pts[(i + 1) % n]) for i in range(n))
    k = (rin - recuo) / rin
    return [(cx + (x - cx) * k, cy + (y - cy) * k) for x, y in pts]


def dist_ponto_reta(p, a, b):
    ax, ay = a
    bx, by = b
    px, py = p
    return abs((bx - ax) * (ay - py) - (ax - px) * (by - ay)) / math.hypot(bx - ax, by - ay)


def arco_tracejado(d, c, r, cor, larg, n=28, cheio=0.55):
    for i in range(n):
        a0 = i * 360 / n
        d.arc((c[0] - r, c[1] - r, c[0] + r, c[1] + r), a0, a0 + 360 / n * cheio, fill=cor, width=larg)


def espiral(d, c, tam, giro, cor, larg, espelho=1):
    """Arabesco: uma voluta (espiral curta) com cauda."""
    pts = []
    for i in range(40):
        t = i / 39
        ang = giro + espelho * (t * 2.6 * math.pi)
        r = tam * (1 - t) * 0.9 + tam * 0.12
        pts.append((c[0] + math.cos(ang) * r, c[1] + math.sin(ang) * r))
    d.line(pts, fill=cor, width=larg, joint="curve")


def flor(d, c, tam, giro, cor):
    """Florão de canto: três pétalas e um ponto."""
    for k in (-1, 0, 1):
        a = giro + k * 0.75
        px, py = c[0] + math.cos(a) * tam * 0.55, c[1] + math.sin(a) * tam * 0.55
        r = tam * (0.32 if k == 0 else 0.26)
        d.ellipse((px - r, py - r, px + r, py + r), fill=cor)
    r = tam * 0.18
    d.ellipse((c[0] - r, c[1] - r, c[0] + r, c[1] + r), fill=cor)


def pintar_ornamentado(pts, valor, rotulo, rin, rotulos_d4=None):
    """Máscara da face: 255 = cor do estilo, 0 = gravação preta. Coordenadas em pixels SS."""
    L = CELULA * SS
    img = Image.new("L", (L, L), 255)
    d = ImageDraw.Draw(img)
    c = (L / 2, L / 2)
    preto = 0
    larg = max(2, int(L * 0.007))
    # filete paralelo às arestas
    d.line(poligono_interno(pts, rin * 0.1) + [poligono_interno(pts, rin * 0.1)[0]], fill=preto, width=larg)
    if rotulos_d4:
        for (x, y, g, t) in rotulos_d4:
            r = rin * 0.44
            d.ellipse((x - r, y - r, x + r, y + r), fill=preto)
            arco_tracejado(d, (x, y), r * 1.2, preto, larg, n=18)
            texto_centrado(d, (x, y), t, r * 1.5, 255, g, img)
        for i, p in enumerate(pts):
            canto = (c[0] + (p[0] - c[0]) * 0.72, c[1] + (p[1] - c[1]) * 0.72)
            flor(d, canto, rin * 0.22, math.atan2(p[1] - c[1], p[0] - c[0]), preto)
        return img
    raio_disco = rin * (0.6 if len(rotulo) == 1 else 0.62)
    larg2 = max(3, int(L * 0.009))
    for p in pts:
        ang = math.atan2(p[1] - c[1], p[0] - c[0])
        dist = math.hypot(p[0] - c[0], p[1] - c[1])
        # florão perto do vértice e um par de volutas espelhadas entre ele e o disco
        canto = (c[0] + math.cos(ang) * dist * 0.74, c[1] + math.sin(ang) * dist * 0.74)
        flor(d, canto, rin * 0.2, ang, preto)
        for lado in (-1, 1):
            nx, ny = -math.sin(ang) * lado, math.cos(ang) * lado
            pos = (c[0] + math.cos(ang) * dist * 0.52 + nx * rin * 0.2, c[1] + math.sin(ang) * dist * 0.52 + ny * rin * 0.2)
            espiral(d, pos, rin * 0.13, ang + lado * 1.2, preto, larg2, espelho=lado)
    # junto ao meio de cada aresta: uma voluta deitada de cada lado e um ponto
    for i in range(len(pts)):
        a, b = pts[i], pts[(i + 1) % len(pts)]
        m = ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
        ang = math.atan2(m[1] - c[1], m[0] - c[0])
        q = (c[0] + math.cos(ang) * rin * 0.86, c[1] + math.sin(ang) * rin * 0.86)
        r = rin * 0.045
        d.ellipse((q[0] - r, q[1] - r, q[0] + r, q[1] + r), fill=preto)
        if len(pts) > 3:
            for lado in (-1, 1):
                a2 = ang + lado * 0.5
                pos = (c[0] + math.cos(a2) * rin * 0.86, c[1] + math.sin(a2) * rin * 0.86)
                espiral(d, pos, rin * 0.08, a2, preto, larg2, espelho=lado)
    arco_tracejado(d, c, raio_disco * 1.2, preto, larg2, n=24)
    for k in range(len(pts)):
        ang = math.atan2(pts[k][1] - c[1], pts[k][0] - c[0]) + math.pi / len(pts)
        q = (c[0] + math.cos(ang) * raio_disco * 1.2, c[1] + math.sin(ang) * raio_disco * 1.2)
        r = rin * 0.05
        d.ellipse((q[0] - r, q[1] - r, q[0] + r, q[1] + r), fill=preto)
    d.ellipse((c[0] - raio_disco, c[1] - raio_disco, c[0] + raio_disco, c[1] + raio_disco), fill=preto)
    texto_centrado(d, (c[0], c[1] - raio_disco * 0.04), rotulo, raio_disco * (1.75 if len(rotulo) == 1 else 1.3), 255, 0, img)
    return img


def ruido(tamanho, escala, semente):
    """Ruído suave (0..1) do tamanho pedido, de uma grade pequena ampliada."""
    rnd = np.random.default_rng(semente)
    pequeno = Image.fromarray((rnd.random((escala, escala)) * 255).astype(np.uint8), "L")
    return np.asarray(pequeno.resize((tamanho, tamanho), Image.BICUBIC), dtype=np.float32) / 255


def cor_rgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], dtype=np.float32) / 255


def compor(fundo, camadas):
    """fundo: HxWx3 (0..1); camadas: [(mascara 0..1 HxW, cor rgb 0..1)] -> Image RGB."""
    rgb = fundo.copy()
    for m, c in camadas:
        rgb = rgb * (1 - m[..., None]) + np.asarray(c, dtype=np.float32)[None, None] * m[..., None]
    return Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8), "RGB")


def numeros(img, d, c, rotulo, rin, rotulos_d4, arquivo, escala_um, escala_dois, raio_d4=0.5):
    if rotulos_d4:
        for (x, y, g, t) in rotulos_d4:
            texto_centrado(d, (x, y), t, rin * raio_d4 * 1.9, 255, g, img, arquivo)
    else:
        texto_centrado(d, (c[0], c[1] - rin * 0.03), rotulo, rin * (escala_um if len(rotulo) == 1 else escala_dois), 255, 0, img, arquivo)


# ---------------------------------------------------------------- famílias de estilo
# Cada pintor devolve (cor RGB, altura L): altura alta = superfície, baixa = gravação.


def pintar_familia_ornamentado(pts, rotulo, rin, rot_d4, semente):
    m = pintar_ornamentado(pts, None, rotulo, rin, rot_d4)
    return m.convert("RGB"), m


PAVOR_FONTE = "/usr/share/fonts/truetype/liberation/LiberationSerif-Bold.ttf"


def pintar_familia_pavor(pts, rotulo, rin, rot_d4, semente):
    """Prata gasta com vãos escuros; número claro e grosso num disco preto, sem sangue por cima."""
    L = CELULA * SS
    img = Image.new("L", (L, L), 0)  # metal (255) x vão (0)
    numero = Image.new("L", (L, L), 0)
    d = ImageDraw.Draw(img)
    dn = ImageDraw.Draw(numero)
    c = (L / 2, L / 2)
    n = len(pts)
    # moldura fina junto às arestas
    d.polygon(pts, fill=255)
    d.polygon(poligono_interno(pts, rin * 0.07), fill=0)
    if rot_d4:
        for (x, y, g, t) in rot_d4:
            r = rin * 0.46
            d.ellipse((x - r, y - r, x + r, y + r), fill=255)
            r2 = r * 0.84
            d.ellipse((x - r2, y - r2, x + r2, y + r2), fill=0)
            texto_centrado(dn, (x, y), t, r2 * 1.75, 255, g, numero, PAVOR_FONTE)
        for p in pts:
            ang = math.atan2(p[1] - c[1], p[0] - c[0])
            dist = math.hypot(p[0] - c[0], p[1] - c[1])
            t = (c[0] + math.cos(ang) * dist * 0.88, c[1] + math.sin(ang) * dist * 0.88)
            s2 = rin * 0.16
            nx, ny = -math.sin(ang), math.cos(ang)
            d.polygon([(t[0] + math.cos(ang) * s2, t[1] + math.sin(ang) * s2), (t[0] + nx * s2 * 0.6, t[1] + ny * s2 * 0.6), (t[0] - nx * s2 * 0.6, t[1] - ny * s2 * 0.6)], fill=255)
    else:
        r = rin * 0.7
        r2 = rin * 0.62
        for p in pts:
            ang = math.atan2(p[1] - c[1], p[0] - c[0])
            dist = math.hypot(p[0] - c[0], p[1] - c[1])
            w = rin * 0.05
            nx, ny = -math.sin(ang), math.cos(ang)
            a = (c[0] + math.cos(ang) * r, c[1] + math.sin(ang) * r)
            b = (c[0] + math.cos(ang) * dist * 0.9, c[1] + math.sin(ang) * dist * 0.9)
            d.polygon([(a[0] + nx * w, a[1] + ny * w), (b[0] + nx * w * 0.5, b[1] + ny * w * 0.5), (b[0] - nx * w * 0.5, b[1] - ny * w * 0.5), (a[0] - nx * w, a[1] - ny * w)], fill=255)
            t = (c[0] + math.cos(ang) * dist * 0.8, c[1] + math.sin(ang) * dist * 0.8)
            s2 = rin * 0.13
            d.polygon([(t[0] + math.cos(ang) * s2, t[1] + math.sin(ang) * s2), (t[0] + nx * s2 * 0.6, t[1] + ny * s2 * 0.6), (t[0] - nx * s2 * 0.6, t[1] - ny * s2 * 0.6)], fill=255)
        d.ellipse((c[0] - r, c[1] - r, c[0] + r, c[1] + r), fill=255)
        d.ellipse((c[0] - r2, c[1] - r2, c[0] + r2, c[1] + r2), fill=0)
        texto_centrado(dn, (c[0], c[1] - r2 * 0.04), rotulo, r2 * (1.6 if len(rotulo) == 1 else 1.12), 255, 0, numero, PAVOR_FONTE)
    T = CELULA
    img = img.resize((T, T), Image.LANCZOS)
    numero_t = numero.resize((T, T), Image.LANCZOS)
    metal = np.asarray(img, dtype=np.float32) / 255
    num = np.asarray(numero_t, dtype=np.float32) / 255
    # área do disco do número: sem sangue, para o número não se perder
    perto = np.asarray(numero_t.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(4)), dtype=np.float32) / 255
    rnd = random.Random(semente)
    escovado = np.repeat(ruido(T, 96, semente)[:, :1], T, axis=1) * 0.25 + ruido(T, 6, semente + 1) * 0.35
    sujeira = 1 - np.asarray(img.filter(ImageFilter.GaussianBlur(T * 0.02)), dtype=np.float32) / 255
    base = 0.5 + escovado * 0.2 - np.clip(sujeira * 1.4, 0, 0.55) * 0.45
    fundo = np.stack([base * 1.0, base * 0.98, base * 0.95], axis=-1) * metal[..., None] + np.array([0.02, 0.018, 0.016])[None, None] * (1 - metal[..., None])
    sangue = Image.new("L", (T, T), 0)
    ds = ImageDraw.Draw(sangue)
    for _ in range(int(T * T / 1300)):
        x, y = rnd.uniform(0, T), rnd.uniform(0, T)
        r = rnd.uniform(1, T * 0.022)
        ds.ellipse((x - r, y - r, x + r, y + r), fill=255)
        for _ in range(rnd.randint(1, 4)):
            a = rnd.uniform(0, 6.28)
            l = rnd.uniform(r, r * 4)
            ds.line((x, y, x + math.cos(a) * l, y + math.sin(a) * l), fill=255, width=max(1, int(r / 3)))
    s_ = np.asarray(sangue.filter(ImageFilter.GaussianBlur(0.6)), dtype=np.float32) / 255 * (1 - np.clip(perto * 1.5, 0, 1))
    cor = compor(fundo, [(s_ * 0.92, cor_rgb("#5e0a0c")), (num, cor_rgb("#ece8df"))])
    # relevo: metal e número altos, vãos fundos
    altura = np.clip(metal * 0.85 + num, 0, 1)
    alt = Image.fromarray((altura * 255).astype(np.uint8), "L").resize((CELULA * SS, CELULA * SS))
    return cor, alt


def pintar_familia_entalhe(pts, rotulo, rin, rot_d4, semente):
    """Preto com gravação branca: filetes duplos, raios do disco e losangos nos cantos."""
    L = CELULA * SS
    img = Image.new("L", (L, L), 0)
    d = ImageDraw.Draw(img)
    c = (L / 2, L / 2)
    larg = max(3, int(L * 0.01))
    for recuo in (0.1, 0.17):
        poli = poligono_interno(pts, rin * recuo)
        d.line(poli + [poli[0]], fill=255, width=larg)
    if rot_d4:
        for (x, y, g, t) in rot_d4:
            r = rin * 0.3
            d.ellipse((x - r, y - r, x + r, y + r), outline=255, width=larg)
            texto_centrado(d, (x, y), t, r * 1.3, 255, g, img, SERIFA)
        return img.convert("RGB"), Image.eval(img, lambda v: 255 - v)
    raio = rin * 0.5
    d.ellipse((c[0] - raio, c[1] - raio, c[0] + raio, c[1] + raio), outline=255, width=larg)
    raios = 16
    for k in range(raios):
        ang = 2 * math.pi * k / raios
        comprimento = rin * (0.74 if k % 2 == 0 else 0.64)
        a = (c[0] + math.cos(ang) * raio * 1.1, c[1] + math.sin(ang) * raio * 1.1)
        b = (c[0] + math.cos(ang) * comprimento, c[1] + math.sin(ang) * comprimento)
        d.line((a, b), fill=255, width=larg)
        if k % 2 == 0:
            r = rin * 0.035
            d.ellipse((b[0] - r, b[1] - r, b[0] + r, b[1] + r), fill=255)
    for p in pts:
        ang = math.atan2(p[1] - c[1], p[0] - c[0])
        dist = math.hypot(p[0] - c[0], p[1] - c[1])
        q = (c[0] + math.cos(ang) * dist * 0.7, c[1] + math.sin(ang) * dist * 0.7)
        s2 = rin * 0.1
        nx, ny = -math.sin(ang), math.cos(ang)
        d.polygon([(q[0] + math.cos(ang) * s2 * 1.6, q[1] + math.sin(ang) * s2 * 1.6), (q[0] + nx * s2, q[1] + ny * s2), (q[0] - math.cos(ang) * s2 * 1.6, q[1] - math.sin(ang) * s2 * 1.6), (q[0] - nx * s2, q[1] - ny * s2)], outline=255, width=larg)
    texto_centrado(d, (c[0], c[1] - raio * 0.04), rotulo, raio * (1.5 if len(rotulo) == 1 else 1.1), 255, 0, img, SERIFA)
    return img.convert("RGB"), Image.eval(img, lambda v: 255 - v)


LISOS = {
    # fundo (duas cores para ruído/degradê), cor do número, fonte, brilho
    "classico": {"fundo": ("#0d0d10", "#16161b"), "numero": "#d4202c", "fonte": SEM_SERIFA, "brilho": 0},
    "nanquim": {"fundo": ("#13265e", "#2647a8"), "numero": "#d9b45a", "fonte": SERIFA, "brilho": 0.5},
    "galaxia": {"fundo": ("#1e0a34", "#8a1f9a"), "numero": "#e8b84a", "fonte": SEM_SERIFA, "brilho": 1.0},
}


def pintar_familia_liso(pts, rotulo, rin, rot_d4, semente):
    cfg = LISOS[ESTILO]
    L = CELULA * SS
    img = Image.new("L", (L, L), 0)
    d = ImageDraw.Draw(img)
    c = (L / 2, L / 2)
    numeros(img, d, c, rotulo, rin, rot_d4, cfg["fonte"], 1.55, 1.15)
    T = CELULA
    num = np.asarray(img.resize((T, T), Image.LANCZOS), dtype=np.float32) / 255
    a, b = cor_rgb(cfg["fundo"][0]), cor_rgb(cfg["fundo"][1])
    nuvem = ruido(T, 5, semente) * 0.7 + ruido(T, 14, semente + 7) * 0.3
    fundo = a[None, None] * (1 - nuvem[..., None]) + b[None, None] * nuvem[..., None]
    camadas = []
    if cfg["brilho"]:
        rnd = np.random.default_rng(semente)
        brilho = (rnd.random((T, T)) > 1 - 0.006 * cfg["brilho"]).astype(np.float32)
        brilho = np.asarray(Image.fromarray((brilho * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.5)), dtype=np.float32) / 255 * 2
        camadas.append((np.clip(brilho, 0, 1) * 0.85, (1.0, 0.92, 0.98) if ESTILO == "galaxia" else cor_rgb("#e9c66a")))
    camadas.append((num, cor_rgb(cfg["numero"])))
    cor = compor(fundo, camadas)
    return cor, Image.eval(img, lambda v: 255 - v)


FAMILIAS = {
    # chanfro, segmentos, recuo (espessura, profundidade) da face; corpo (cor, metal, aspereza); força do relevo
    "ornamentado": dict(pintor=pintar_familia_ornamentado, chanfro=0.04, segmentos=3, recuo=(0.018, -0.012), corpo=((0.006, 0.006, 0.007), 0, 0.28), face=(0, 0.42), relevo=5.0),
    "pavor": dict(pintor=pintar_familia_pavor, chanfro=0.03, segmentos=3, recuo=(0.015, -0.02), corpo=((0.16, 0.155, 0.15), 1, 0.52), face=(1, 0.5), relevo=9.0),
    "entalhe": dict(pintor=pintar_familia_entalhe, chanfro=0.05, segmentos=3, recuo=(0.02, -0.008), corpo=((0.008, 0.008, 0.01), 0, 0.3), face=(0, 0.36), relevo=4.0),
    "classico": dict(pintor=pintar_familia_liso, chanfro=0.11, segmentos=5, recuo=None, corpo=((0.006, 0.006, 0.008), 0, 0.18), face=(0, 0.2), relevo=6.0),
    "nanquim": dict(pintor=pintar_familia_liso, chanfro=0.1, segmentos=5, recuo=None, corpo=((0.012, 0.03, 0.14), 0, 0.25), face=(0, 0.3), relevo=6.0),
    "galaxia": dict(pintor=pintar_familia_liso, chanfro=0.11, segmentos=5, recuo=None, corpo=((0.05, 0.008, 0.11), 0, 0.12), face=(0, 0.14), relevo=6.0),
}
FAM = FAMILIAS[ESTILO]
if ESTILO in ("classico", "galaxia"):
    FONTE = SEM_SERIFA


# ---------------------------------------------------------------- monta o dado


def montar():
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o)
    bm = bmesh.new()
    base(bm, TIPO)
    bm.faces.ensure_lookup_table()

    lados = len(bm.faces)
    faces = []
    for f in bm.faces:
        vs = [v.co.copy() for v in f.verts]
        centro = f.calc_center_median()
        normal = f.normal.copy()
        if TIPO == "d6":
            alto = ((vs[0] + vs[1]) / 2 - centro).normalized()
        elif TIPO == "d10":
            polo = max(vs, key=lambda v: abs(v.z))
            alto = (polo - centro).normalized()
        else:
            alto = (vs[0] - centro).normalized()
        faces.append({"normal": normal, "centro": centro, "alto": alto, "vs": vs})
    numerar(faces)

    vertices_d4 = [v.co.copy() for v in bm.verts] if TIPO == "d4" else []

    bmesh.ops.bevel(bm, geom=list(bm.edges) + list(bm.verts), offset=FAM["chanfro"], segments=FAM["segmentos"], affect="EDGES", profile=0.5)
    bm.faces.ensure_lookup_table()
    grandes = []
    for f in bm.faces:
        for info in faces:
            if f.normal.dot(info["normal"]) > 0.9999 and abs((f.calc_center_median() - info["centro"]).dot(info["normal"])) < 0.02 and f.calc_area() > 0.03:
                grandes.append((f, info))
                break
    assert len(grandes) == lados, (len(grandes), lados)
    for f in bm.faces:
        f.material_index = 0
    fs = [f for f, _ in grandes]
    if FAM["recuo"]:
        bmesh.ops.inset_individual(bm, faces=fs, thickness=FAM["recuo"][0], depth=FAM["recuo"][1], use_even_offset=True)
    for f in fs:
        f.material_index = 1

    colunas = math.ceil(math.sqrt(lados))
    linhas = math.ceil(lados / colunas)
    atlas = Image.new("RGB", (colunas * CELULA, linhas * CELULA), (0, 0, 0))
    altura = Image.new("L", (colunas * CELULA, linhas * CELULA), 255)
    uv = bm.loops.layers.uv.new("UVMap")
    for f in bm.faces:
        for loop in f.loops:
            loop[uv].uv = (0.001, 0.001)
    L = CELULA * SS
    for k, (f, info) in enumerate(grandes):
        n, alto = info["normal"], info["alto"]
        lado = alto.cross(n)
        centro = f.calc_center_median()
        r = max((v.co - centro).length for v in f.verts) * 1.02

        def local(p):
            dd = p - centro
            return dd.dot(lado) / r, dd.dot(alto) / r
        pts = [local(v.co) for v in f.verts]
        px = [(L / 2 + x * L / 2, L / 2 - y * L / 2) for x, y in pts]
        rin = min(dist_ponto_reta((L / 2, L / 2), px[i], px[(i + 1) % len(px)]) for i in range(len(px)))
        valor = info["valor"]
        rotulo = str(valor)
        if TIPO == "d10":
            rotulo = f"{valor % 10}0" if DEZENAS else str(valor % 10)
        rot_d4 = None
        if TIPO == "d4":
            rot_d4 = []
            for v in info["vs"]:
                j = min(range(4), key=lambda i: (vertices_d4[i] - v).length)
                x, y = local(info["centro"] + (v - info["centro"]) * 0.5)
                rot_d4.append((L / 2 + x * L / 2, L / 2 - y * L / 2, math.atan2(x, y), str(j + 1)))
        cor, alt = FAM["pintor"](px, rotulo, rin, rot_d4, 1000 + k)
        cx, cy = k % colunas, k // colunas
        atlas.paste(cor.resize((CELULA, CELULA), Image.LANCZOS), (cx * CELULA, cy * CELULA))
        altura.paste(alt.resize((CELULA, CELULA), Image.LANCZOS), (cx * CELULA, cy * CELULA))
        for loop in f.loops:
            x, y = local(loop.vert.co)
            loop[uv].uv = ((cx + 0.5 + x / 2) / colunas, 1 - (cy + 0.5 - y / 2) / linhas)

    malha = bpy.data.meshes.new(TIPO)
    bm.to_mesh(malha)
    bm.free()
    obj = bpy.data.objects.new(NOME, malha)
    bpy.context.scene.collection.objects.link(obj)

    atlas.save(f"{SAIDA}/{NOME}-cor.png")
    alt = np.asarray(altura.filter(ImageFilter.GaussianBlur(1.2)), dtype=np.float32) / 255.0
    gy, gx = np.gradient(alt)
    forca = FAM["relevo"]
    nx, ny, nz = -gx * forca, gy * forca, np.ones_like(alt)
    comp = np.sqrt(nx * nx + ny * ny + nz * nz)
    normal = np.stack([nx / comp, ny / comp, nz / comp], axis=-1) * 0.5 + 0.5
    mapa = Image.fromarray((normal * 255).astype(np.uint8), "RGB")
    mapa.resize((mapa.width // 2, mapa.height // 2), Image.LANCZOS).save(f"{SAIDA}/{NOME}-normal.png")

    materiais(obj)

    gl = lambda v: [round(v.x, 5), round(v.z, 5), round(-v.y, 5)]
    meta = {"lados": lados, "faces": [{"valor": f["valor"], "normal": gl(f["normal"]), "alto": gl(f["alto"])} for f in faces]}
    if TIPO == "d4":
        meta["vertices"] = [gl(v.normalized()) for v in vertices_d4]
    obj["grimorium"] = json.dumps(meta)
    return obj, faces


def materiais(obj):
    corpo = bpy.data.materials.new("corpo")
    corpo.use_nodes = True
    b = corpo.node_tree.nodes["Principled BSDF"]
    cor_corpo, metal, aspereza = FAM["corpo"]
    b.inputs["Base Color"].default_value = (*cor_corpo, 1)
    b.inputs["Metallic"].default_value = metal
    b.inputs["Roughness"].default_value = aspereza
    face = bpy.data.materials.new("face")
    face.use_nodes = True
    nt = face.node_tree
    p = nt.nodes["Principled BSDF"]
    p.inputs["Metallic"].default_value = FAM["face"][0]
    p.inputs["Roughness"].default_value = FAM["face"][1]
    img = nt.nodes.new("ShaderNodeTexImage")
    img.image = bpy.data.images.load(f"{SAIDA}/{NOME}-cor.png")
    nm = nt.nodes.new("ShaderNodeTexImage")
    nm.image = bpy.data.images.load(f"{SAIDA}/{NOME}-normal.png")
    nm.image.colorspace_settings.name = "Non-Color"
    nmap = nt.nodes.new("ShaderNodeNormalMap")
    nt.links.new(nm.outputs["Color"], nmap.inputs["Color"])
    nt.links.new(nmap.outputs["Normal"], p.inputs["Normal"])
    nt.links.new(img.outputs["Color"], p.inputs["Base Color"])
    obj.data.materials.append(corpo)
    obj.data.materials.append(face)
    return img, p


def tingir_para_previa(obj):
    """Só na prévia: multiplica a máscara do ornamentado pela cor (no site, a cor vem do estilo)."""
    nt = obj.data.materials[1].node_tree
    img = next(n for n in nt.nodes if n.type == "TEX_IMAGE" and n.image.filepath.endswith("-cor.png"))
    p = nt.nodes["Principled BSDF"]
    mult = nt.nodes.new("ShaderNodeMix")
    mult.data_type = "RGBA"
    mult.blend_type = "MULTIPLY"
    mult.inputs["Factor"].default_value = 1
    srgb = lambda c: c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    mult.inputs["B"].default_value = tuple(srgb(x) for x in cor_rgb(COR_PREVIA)) + (1,)
    nt.links.new(img.outputs["Color"], mult.inputs["A"])
    nt.links.new(mult.outputs["Result"], p.inputs["Base Color"])
    return lambda: nt.links.new(img.outputs["Color"], p.inputs["Base Color"])


# ---------------------------------------------------------------- prévia e exportação


def mostrar_valor(obj, faces, valor):
    from mathutils import Quaternion
    f = next(x for x in faces if x["valor"] == valor)
    frente = Vector((0, -1, 0))
    q = f["normal"].rotation_difference(frente)
    alto = q @ f["alto"]
    ang = math.atan2(alto.x, alto.z)
    q = Quaternion(frente, ang) @ q
    q = Quaternion((1, 0, 0), math.radians(-14)) @ Quaternion((0, 0, 1), math.radians(18)) @ q
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = q


def cena_de_previa():
    cena = bpy.context.scene
    cena.render.engine = "CYCLES"
    cena.cycles.device = "CPU"
    cena.cycles.samples = 32
    cena.cycles.use_denoising = True
    cena.render.resolution_x = 420
    cena.render.resolution_y = 420
    mundo = bpy.data.worlds.new("mundo")
    mundo.use_nodes = True
    mundo.node_tree.nodes["Background"].inputs["Color"].default_value = (0.05, 0.045, 0.04, 1)
    cena.view_settings.view_transform = "Standard"
    cena.world = mundo
    cam = bpy.data.cameras.new("cam")
    cam.lens = 85
    co = bpy.data.objects.new("cam", cam)
    co.location = (0, -6.4, 0)
    co.rotation_euler = (math.radians(90), 0, 0)
    cena.collection.objects.link(co)
    cena.camera = co
    for loc, energia, tam in [((-3, -4, 4), 500, 3), ((4, -2, 1), 180, 4), ((0, 3, 3), 220, 3)]:
        luz = bpy.data.lights.new("luz", "AREA")
        luz.energy = energia
        luz.size = tam
        lo = bpy.data.objects.new("luz", luz)
        lo.location = loc
        lo.rotation_euler = (Vector((0, 0, 0)) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()
        cena.collection.objects.link(lo)


NOME = f"{TIPO}{'-dezenas' if DEZENAS else ''}-{ESTILO}"

if __name__ == "__main__":
    import os
    os.makedirs(SAIDA, exist_ok=True)
    obj, faces = montar()
    if not SEM_PREVIA:
        desfazer = tingir_para_previa(obj) if ESTILO == "ornamentado" else None
        cena_de_previa()
        mostrar_valor(obj, faces, VALOR_PREVIA or len(faces))
        bpy.context.scene.render.filepath = f"{SAIDA}/{NOME}-previa.png"
        bpy.ops.render.render(write_still=True)
        if desfazer:
            desfazer()
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = (1, 0, 0, 0)
    bpy.ops.object.select_all(action="DESELECT")
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.export_scene.gltf(filepath=f"{SAIDA}/{NOME}.glb", use_selection=True, export_extras=True, export_image_format="JPEG", export_jpeg_quality=88)
    print("ok", NOME, os.path.getsize(f"{SAIDA}/{NOME}.glb") // 1024, "KB")
