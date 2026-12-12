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

TIPO = sys.argv[1] if len(sys.argv) > 1 else "d20"
ESTILO = sys.argv[2] if len(sys.argv) > 2 else "ornamentado"
COR = sys.argv[3] if len(sys.argv) > 3 else "#1f8fd8"
SAIDA = "/home/claude/blender/saida"
FONTE = "/usr/share/fonts/truetype/google-fonts/ofl/crimsontext/CrimsonText-BoldItalic.ttf"
CELULA = 384  # pixels por face no atlas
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


def fonte(tam):
    return ImageFont.truetype(FONTE, int(tam))


def texto_centrado(d, xy, texto, tam, cor, giro=0, img=None):
    """Desenha texto centrado (com giro) colando uma camada rodada."""
    f = fonte(tam)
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
            r = rin * 0.34
            d.ellipse((x - r, y - r, x + r, y + r), fill=preto)
            arco_tracejado(d, (x, y), r * 1.2, preto, larg, n=18)
            texto_centrado(d, (x, y), t, r * 1.25, 255, g, img)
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


def pintar_pavor(pts, valor, rotulo, rin, rotulos_d4=None):
    """Máscara do pavor: 255 = metal da moldura, 0 = vão escuro (gaiola)."""
    L = CELULA * SS
    img = Image.new("L", (L, L), 0)
    d = ImageDraw.Draw(img)
    c = (L / 2, L / 2)
    n = len(pts)
    # moldura junto às arestas
    interno = poligono_interno(pts, rin * 0.16)
    d.polygon(pts, fill=255)
    d.polygon(interno, fill=0)
    # raios do anel até cada vértice, com ponta de flecha
    for p in pts:
        ang = math.atan2(p[1] - c[1], p[0] - c[0])
        dist = math.hypot(p[0] - c[0], p[1] - c[1])
        w = rin * 0.09
        nx, ny = -math.sin(ang), math.cos(ang)
        a = (c[0] + math.cos(ang) * rin * 0.6, c[1] + math.sin(ang) * rin * 0.6)
        b = (c[0] + math.cos(ang) * dist * 0.86, c[1] + math.sin(ang) * dist * 0.86)
        d.polygon([(a[0] + nx * w, a[1] + ny * w), (b[0] + nx * w * 0.5, b[1] + ny * w * 0.5), (b[0] - nx * w * 0.5, b[1] - ny * w * 0.5), (a[0] - nx * w, a[1] - ny * w)], fill=255)
        t = (c[0] + math.cos(ang) * dist * 0.7, c[1] + math.sin(ang) * dist * 0.7)
        s = rin * 0.2
        d.polygon([(t[0] + math.cos(ang) * s, t[1] + math.sin(ang) * s), (t[0] + nx * s * 0.6, t[1] + ny * s * 0.6), (t[0] - nx * s * 0.6, t[1] - ny * s * 0.6)], fill=255)
    # arcos entre os raios
    for i in range(n * 2):
        ang = math.pi * 2 * i / (n * 2) + math.atan2(pts[0][1] - c[1], pts[0][0] - c[0]) + math.pi / (n * 2)
        r1 = rin * 0.78
        d.arc((c[0] - r1, c[1] - r1, c[0] + r1, c[1] + r1), math.degrees(ang) - 12, math.degrees(ang) + 12, fill=255, width=int(rin * 0.05))
    # anel e disco do número
    r = rin * 0.6
    d.ellipse((c[0] - r, c[1] - r, c[0] + r, c[1] + r), fill=255)
    r2 = rin * 0.5
    d.ellipse((c[0] - r2, c[1] - r2, c[0] + r2, c[1] + r2), fill=40)
    texto_centrado(d, (c[0], c[1] - r2 * 0.05), rotulo, r2 * (1.45 if len(rotulo) == 1 else 1.05), 255, 0, img)
    return img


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
        faces.append({"indice": f.index, "normal": normal, "centro": centro, "alto": alto, "vs": vs})
    numerar(faces)

    # d4: valor por vértice
    vertices_d4 = []
    if TIPO == "d4":
        for v in bm.verts:
            vertices_d4.append(v.co.copy())

    # chanfro das arestas (preto)
    chanfro = 0.04 if ESTILO == "ornamentado" else 0.06
    bmesh.ops.bevel(bm, geom=list(bm.edges) + list(bm.verts), offset=chanfro, segments=3, affect="EDGES", profile=0.5)
    bm.faces.ensure_lookup_table()
    # as faces grandes são as originais
    grandes = []
    for f in bm.faces:
        for info in faces:
            if f.normal.dot(info["normal"]) > 0.9999 and abs((f.calc_center_median() - info["centro"]).dot(info["normal"])) < 0.02 and f.calc_area() > 0.05:
                grandes.append((f, info))
                break
    for f in bm.faces:
        f.material_index = 0
    # recuo da face colorida
    fs = [f for f, _ in grandes]
    res = bmesh.ops.inset_individual(bm, faces=fs, thickness=0.018 if ESTILO == "ornamentado" else 0.05, depth=-0.012 if ESTILO == "ornamentado" else -0.03, use_even_offset=True)
    for f in fs:
        f.material_index = 1

    # UV no atlas
    colunas = math.ceil(math.sqrt(lados))
    linhas = math.ceil(lados / colunas)
    atlas = Image.new("L", (colunas * CELULA, linhas * CELULA), 0)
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
            d = p - centro
            return d.dot(lado) / r, d.dot(alto) / r
        pts = [local(v.co) for v in f.verts]
        px = [(L / 2 + x * L / 2, L / 2 - y * L / 2) for x, y in pts]
        rin = min(dist_ponto_reta((L / 2, L / 2), px[i], px[(i + 1) % len(px)]) for i in range(len(px)))
        rotulo = str(info["valor"])
        if TIPO == "d10":
            rotulo = str(info["valor"] % 10)
        rot_d4 = None
        if TIPO == "d4":
            rot_d4 = []
            for v in info["vs"]:
                j = min(range(4), key=lambda i: (vertices_d4[i] - v).length)
                x, y = local(info["centro"] + (v - info["centro"]) * 0.52)
                g = math.atan2(x, y)
                rot_d4.append((L / 2 + x * L / 2, L / 2 - y * L / 2, g, str(j + 1)))
        pintor = pintar_ornamentado if ESTILO == "ornamentado" else pintar_pavor
        celula = pintor(px, info["valor"], rotulo, rin, rot_d4).resize((CELULA, CELULA), Image.LANCZOS)
        cx, cy = k % colunas, k // colunas
        atlas.paste(celula, (cx * CELULA, cy * CELULA))
        for loop in f.loops:
            x, y = local(loop.vert.co)
            u = (cx + 0.5 + x / 2) / colunas
            v = 1 - (cy + 0.5 - y / 2) / linhas
            loop[uv].uv = (u, v)

    malha = bpy.data.meshes.new(TIPO)
    bm.to_mesh(malha)
    bm.free()
    obj = bpy.data.objects.new(f"{TIPO}-{ESTILO}", malha)
    bpy.context.scene.collection.objects.link(obj)
    for p in malha.polygons:
        p.use_smooth = False

    # mapas: cor (máscara), relevo -> normal
    nome = f"{TIPO}-{ESTILO}"
    atlas.save(f"{SAIDA}/{nome}-mascara.png")
    alt = np.asarray(atlas.filter(ImageFilter.GaussianBlur(1.6)), dtype=np.float32) / 255.0
    gy, gx = np.gradient(alt)
    forca = 5.0 if ESTILO == "ornamentado" else 9.0
    nx, ny, nz = -gx * forca, gy * forca, np.ones_like(alt)
    comp = np.sqrt(nx * nx + ny * ny + nz * nz)
    normal = np.stack([nx / comp, ny / comp, nz / comp], axis=-1) * 0.5 + 0.5
    Image.fromarray((normal * 255).astype(np.uint8), "RGB").save(f"{SAIDA}/{nome}-normal.png")

    materiais(obj, nome)

    # metadados: normal e alto por valor, no Y-up do glTF (x, z, -y)
    gl = lambda v: [round(v.x, 5), round(v.z, 5), round(-v.y, 5)]
    meta = {"lados": lados, "faces": [{"valor": f["valor"], "normal": gl(f["normal"]), "alto": gl(f["alto"])} for f in faces]}
    if TIPO == "d4":
        meta["vertices"] = [gl(v.normalized()) for v in vertices_d4]
    obj["grimorium"] = json.dumps(meta)
    return obj, faces


def materiais(obj, nome):
    corpo = bpy.data.materials.new("corpo")
    corpo.use_nodes = True
    b = corpo.node_tree.nodes["Principled BSDF"]
    face = bpy.data.materials.new("face")
    face.use_nodes = True
    nt = face.node_tree
    p = nt.nodes["Principled BSDF"]
    img = nt.nodes.new("ShaderNodeTexImage")
    img.image = bpy.data.images.load(f"{SAIDA}/{nome}-mascara.png")
    nm = nt.nodes.new("ShaderNodeTexImage")
    nm.image = bpy.data.images.load(f"{SAIDA}/{nome}-normal.png")
    nm.image.colorspace_settings.name = "Non-Color"
    nmap = nt.nodes.new("ShaderNodeNormalMap")
    nt.links.new(nm.outputs["Color"], nmap.inputs["Color"])
    nt.links.new(nmap.outputs["Normal"], p.inputs["Normal"])
    cor = tuple(int(COR[i:i + 2], 16) / 255 for i in (1, 3, 5))
    srgb = lambda c: c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    linear = tuple(srgb(c) for c in cor) + (1,)
    if ESTILO == "ornamentado":
        b.inputs["Base Color"].default_value = (0.006, 0.006, 0.007, 1)
        b.inputs["Roughness"].default_value = 0.28
        p.inputs["Roughness"].default_value = 0.42
        mult = nt.nodes.new("ShaderNodeMix")
        mult.data_type = "RGBA"
        mult.blend_type = "MULTIPLY"
        mult.inputs["Factor"].default_value = 1
        nt.links.new(img.outputs["Color"], mult.inputs["A"])
        mult.inputs["B"].default_value = linear
        nt.links.new(mult.outputs["Result"], p.inputs["Base Color"])
    else:
        # metal escovado; vãos escuros pela máscara; respingos vermelhos
        b.inputs["Base Color"].default_value = (0.55, 0.55, 0.57, 1)
        b.inputs["Metallic"].default_value = 1
        b.inputs["Roughness"].default_value = 0.38
        p.inputs["Metallic"].default_value = 1
        p.inputs["Roughness"].default_value = 0.4
        nt.links.new(img.outputs["Color"], p.inputs["Base Color"])
    obj.data.materials.append(corpo)
    obj.data.materials.append(face)


def respingos_pavor(nome):
    """Respingos vermelhos por cima da máscara do pavor -> textura de cor (RGB)."""
    m = Image.open(f"{SAIDA}/{nome}-mascara.png").convert("L")
    metal = np.asarray(m, dtype=np.float32) / 255
    base_metal = np.array([0.72, 0.71, 0.70])
    vao = np.array([0.06, 0.05, 0.05])
    rgb = vao[None, None] * (1 - metal[..., None]) + base_metal[None, None] * metal[..., None]
    sangue = Image.new("L", m.size, 0)
    d = ImageDraw.Draw(sangue)
    rnd = random.Random(13)
    for _ in range(int(m.size[0] * m.size[1] / 2600)):
        x, y = rnd.uniform(0, m.size[0]), rnd.uniform(0, m.size[1])
        r = rnd.uniform(2, 12)
        d.ellipse((x - r, y - r, x + r, y + r), fill=255)
        for _ in range(rnd.randint(1, 5)):
            a = rnd.uniform(0, 6.28)
            l = rnd.uniform(r, r * 4)
            d.line((x, y, x + math.cos(a) * l, y + math.sin(a) * l), fill=255, width=max(1, int(r / 3)))
    s = np.asarray(sangue.filter(ImageFilter.GaussianBlur(0.8)), dtype=np.float32)[..., None] / 255
    vermelho = np.array([0.62, 0.03, 0.05])
    rgb = rgb * (1 - s) + vermelho[None, None] * s
    Image.fromarray((rgb * 255).astype(np.uint8), "RGB").save(f"{SAIDA}/{nome}-cor.png")
    return f"{SAIDA}/{nome}-cor.png"


# ---------------------------------------------------------------- prévia e exportação


def mostrar_valor(obj, faces, valor):
    """Gira o objeto para o valor ficar de frente para a câmera (eixo -Y do Blender)."""
    from mathutils import Quaternion
    f = next(x for x in faces if x["valor"] == valor)
    frente = Vector((0, -1, 0))
    q = f["normal"].rotation_difference(frente)
    alto = q @ f["alto"]
    # endireita em volta do eixo de visão, com uma leve inclinação para mostrar volume
    ang = math.atan2(alto.x, alto.z)
    q = Quaternion(frente, ang) @ q
    q = Quaternion((1, 0, 0), math.radians(-14)) @ Quaternion((0, 0, 1), math.radians(18)) @ q
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = q


def cena_de_previa():
    cena = bpy.context.scene
    cena.render.engine = "CYCLES"
    cena.cycles.device = "CPU"
    cena.cycles.samples = 48
    cena.cycles.use_denoising = True
    cena.render.resolution_x = 640
    cena.render.resolution_y = 640
    cena.render.film_transparent = False
    mundo = bpy.data.worlds.new("mundo")
    mundo.use_nodes = True
    mundo.node_tree.nodes["Background"].inputs["Color"].default_value = (0.05, 0.045, 0.04, 1)
    mundo.node_tree.nodes["Background"].inputs["Strength"].default_value = 1.0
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


if __name__ == "__main__":
    import os
    os.makedirs(SAIDA, exist_ok=True)
    obj, faces = montar()
    nome = f"{TIPO}-{ESTILO}"
    if ESTILO == "pavor":
        cor = respingos_pavor(nome)
        face = obj.data.materials[1]
        no = next(n for n in face.node_tree.nodes if n.type == "TEX_IMAGE" and "mascara" in n.image.filepath)
        no.image = bpy.data.images.load(cor)
    cena_de_previa()
    valor_previa = int(sys.argv[4]) if len(sys.argv) > 4 else len(faces)
    mostrar_valor(obj, faces, valor_previa)
    bpy.context.scene.render.filepath = f"{SAIDA}/{nome}-previa.png"
    bpy.ops.render.render(write_still=True)
    # exporta parado na orientação de origem
    obj.rotation_quaternion = (1, 0, 0, 0)
    bpy.ops.object.select_all(action="DESELECT")
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.export_scene.gltf(filepath=f"{SAIDA}/{nome}.glb", use_selection=True, export_extras=True, export_image_format="AUTO")
    print("ok", nome)
