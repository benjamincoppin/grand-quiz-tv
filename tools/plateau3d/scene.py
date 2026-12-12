"""Plateau télé « Le Grand Quiz » — modélisé et rendu avec Blender (Cycles).
Usage : python scene.py SHOT ALT RES SAMPLES OUT [json]
  SHOT = A (large), B (écran), C (3/4 gauche), D (3/4 droite)
  ALT  = 0 ou 1 (ampoules en alternance pour l'effet chenillard)
"""
import bpy, bmesh, math, sys, json
from mathutils import Vector, Euler

SHOT, ALT, RES, SAMPLES, OUT = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]
JSON_OUT = sys.argv[6] if len(sys.argv) > 6 else None

bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene
col = sc.collection

# ---------------------------------------------------------------- matériaux
def node_mat(name):
    m = bpy.data.materials.new(name); m.use_nodes = True
    nt = m.node_tree; nt.nodes.clear()
    out = nt.nodes.new('ShaderNodeOutputMaterial')
    return m, nt, out

def emit(name, color, strength):
    m, nt, out = node_mat(name)
    e = nt.nodes.new('ShaderNodeEmission'); e.inputs[0].default_value = (*color, 1); e.inputs[1].default_value = strength
    nt.links.new(e.outputs[0], out.inputs[0]); return m

def pbr(name, color, rough=0.4, metal=0.0, spec=0.5, coat=0.0):
    m, nt, out = node_mat(name)
    b = nt.nodes.new('ShaderNodeBsdfPrincipled')
    b.inputs['Base Color'].default_value = (*color, 1); b.inputs['Roughness'].default_value = rough; b.inputs['Metallic'].default_value = metal
    try: b.inputs['Coat Weight'].default_value = coat
    except Exception: pass
    nt.links.new(b.outputs[0], out.inputs[0]); return m

def math_node(nt, op, a, b=None, val=None):
    n = nt.nodes.new('ShaderNodeMath'); n.operation = op
    if isinstance(a, float) or isinstance(a, int): n.inputs[0].default_value = a
    else: nt.links.new(a, n.inputs[0])
    if b is not None:
        if isinstance(b, float) or isinstance(b, int): n.inputs[1].default_value = b
        else: nt.links.new(b, n.inputs[1])
    return n.outputs[0]

def grid_mat(name, color, strength, nx, ny, line=0.05, coord='UV', grad=True):
    """Panneaux lumineux séparés par des joints sombres."""
    m, nt, out = node_mat(name)
    tc = nt.nodes.new('ShaderNodeTexCoord'); sep = nt.nodes.new('ShaderNodeSeparateXYZ')
    nt.links.new(tc.outputs[coord], sep.inputs[0])
    fx = math_node(nt, 'FRACT', math_node(nt, 'MULTIPLY', sep.outputs[0], float(nx)))
    fy = math_node(nt, 'FRACT', math_node(nt, 'MULTIPLY', sep.outputs[1], float(ny)))
    ex = math_node(nt, 'MINIMUM', fx, math_node(nt, 'SUBTRACT', 1.0, fx))
    ey = math_node(nt, 'MINIMUM', fy, math_node(nt, 'SUBTRACT', 1.0, fy))
    e = math_node(nt, 'MINIMUM', ex, ey)
    mask = math_node(nt, 'GREATER_THAN', e, line)
    # léger dégradé interne à chaque panneau
    g = math_node(nt, 'ADD', 0.55, math_node(nt, 'MULTIPLY', math_node(nt, 'MINIMUM', e, 0.5), 0.9)) if grad else None
    st = math_node(nt, 'MULTIPLY', mask, g if g else 1.0)
    st = math_node(nt, 'MULTIPLY', st, float(strength))
    em = nt.nodes.new('ShaderNodeEmission'); em.inputs[0].default_value = (*color, 1)
    nt.links.new(st, em.inputs[1])
    dark = nt.nodes.new('ShaderNodeBsdfPrincipled'); dark.inputs['Base Color'].default_value = (0.01, 0.01, 0.015, 1); dark.inputs['Roughness'].default_value = 0.3
    add = nt.nodes.new('ShaderNodeAddShader'); nt.links.new(em.outputs[0], add.inputs[0]); nt.links.new(dark.outputs[0], add.inputs[1])
    nt.links.new(add.outputs[0], out.inputs[0]); return m

def dots_mat(name, color, strength, scale, radius=0.22, base=(0.012, 0.01, 0.02), sy=None):
    """Grille de petites lumières (tableau à ampoules)."""
    m, nt, out = node_mat(name)
    tc = nt.nodes.new('ShaderNodeTexCoord'); sep = nt.nodes.new('ShaderNodeSeparateXYZ')
    nt.links.new(tc.outputs['Object'], sep.inputs[0])
    fx = math_node(nt, 'SUBTRACT', math_node(nt, 'FRACT', math_node(nt, 'MULTIPLY', sep.outputs[0], float(scale))), 0.5)
    fz = math_node(nt, 'SUBTRACT', math_node(nt, 'FRACT', math_node(nt, 'MULTIPLY', sep.outputs[1], float(sy or scale))), 0.5)
    d = math_node(nt, 'SQRT', math_node(nt, 'ADD', math_node(nt, 'MULTIPLY', fx, fx), math_node(nt, 'MULTIPLY', fz, fz)))
    mask = math_node(nt, 'LESS_THAN', d, radius)
    em = nt.nodes.new('ShaderNodeEmission'); em.inputs[0].default_value = (*color, 1)
    nt.links.new(math_node(nt, 'MULTIPLY', mask, float(strength)), em.inputs[1])
    dk = nt.nodes.new('ShaderNodeBsdfPrincipled'); dk.inputs['Base Color'].default_value = (*base, 1); dk.inputs['Roughness'].default_value = 0.35; dk.inputs['Metallic'].default_value = 0.6
    add = nt.nodes.new('ShaderNodeAddShader'); nt.links.new(em.outputs[0], add.inputs[0]); nt.links.new(dk.outputs[0], add.inputs[1])
    nt.links.new(add.outputs[0], out.inputs[0]); return m

def stars_mat():
    m, nt, out = node_mat('etoiles')
    tc = nt.nodes.new('ShaderNodeTexCoord'); vo = nt.nodes.new('ShaderNodeTexVoronoi'); vo.inputs['Scale'].default_value = 140
    nt.links.new(tc.outputs['Object'], vo.inputs['Vector'])
    mask = math_node(nt, 'LESS_THAN', vo.outputs['Distance'], 0.045)
    br = math_node(nt, 'MULTIPLY', mask, math_node(nt, 'MULTIPLY', vo.outputs['Color'] if False else 1.0, 6.0))
    em = nt.nodes.new('ShaderNodeEmission'); em.inputs[0].default_value = (0.8, 0.85, 1, 1); nt.links.new(br, em.inputs[1])
    bg = nt.nodes.new('ShaderNodeEmission'); bg.inputs[0].default_value = (0.004, 0.006, 0.03, 1); bg.inputs[1].default_value = 1
    add = nt.nodes.new('ShaderNodeAddShader'); nt.links.new(em.outputs[0], add.inputs[0]); nt.links.new(bg.outputs[0], add.inputs[1])
    nt.links.new(add.outputs[0], out.inputs[0]); return m

def bands_mat(name):
    """Intérieur des arches : bandes chaudes + une bande bleue (écran)."""
    m, nt, out = node_mat(name)
    tc = nt.nodes.new('ShaderNodeTexCoord'); sep = nt.nodes.new('ShaderNodeSeparateXYZ')
    nt.links.new(tc.outputs['Object'], sep.inputs[0])
    ramp = nt.nodes.new('ShaderNodeValToRGB'); cr = ramp.color_ramp; cr.interpolation = 'LINEAR'
    stops = [(0.0, (0.02, 0.008, 0.002)), (0.16, (1.0, 0.42, 0.12)), (0.24, (0.06, 0.02, 0.005)), (0.30, (0.9, 0.36, 0.1)),
             (0.40, (0.05, 0.02, 0.006)), (0.44, (0.05, 0.12, 0.9)), (0.62, (0.08, 0.2, 1.0)), (0.66, (0.05, 0.02, 0.006)),
             (0.74, (1.0, 0.45, 0.14)), (0.82, (0.05, 0.02, 0.005)), (0.90, (0.9, 0.38, 0.12)), (1.0, (0.02, 0.008, 0.002))]
    cr.elements[0].position = stops[0][0]; cr.elements[0].color = (*stops[0][1], 1)
    cr.elements[1].position = stops[-1][0]; cr.elements[1].color = (*stops[-1][1], 1)
    for p, c in stops[1:-1]:
        e = cr.elements.new(p); e.color = (*c, 1)
    # z de l'objet de -1 à 1 → 0..1
    zz = math_node(nt, 'MULTIPLY_ADD', sep.outputs[1], 0.5); nt.nodes[-1].inputs[2].default_value = 0.5
    nt.links.new(zz, ramp.inputs[0])
    em = nt.nodes.new('ShaderNodeEmission'); nt.links.new(ramp.outputs[0], em.inputs[0]); em.inputs[1].default_value = 2.2
    nt.links.new(em.outputs[0], out.inputs[0]); return m

M = {
    'floor': pbr('sol', (0.004, 0.004, 0.008), rough=0.1, spec=0.8, coat=1.0),
    'dark': pbr('sombre', (0.015, 0.014, 0.022), rough=0.25, metal=0.7),
    'gold': pbr('or', (1.0, 0.62, 0.12), rough=0.22, metal=1.0),
    'goldE': emit('or_lumineux', (1.0, 0.42, 0.03), 2.2),
    'warm': emit('chaud', (1.0, 0.55, 0.22), 9.0),
    'white': emit('blanc', (0.9, 0.92, 1.0), 4.0),
    'bulbOn': emit('ampoule_on', (1.0, 0.86, 0.5), 30.0),
    'bulbOff': emit('ampoule_off', (0.6, 0.4, 0.15), 1.2),
    'screen': emit('ecran', (0.012, 0.03, 0.16), 1.0),
    'blueLed': grid_mat('led_bleu', (0.08, 0.22, 1.0), 2.6, 1, 1, line=0.04),
    'orangeLed': grid_mat('led_orange', (1.0, 0.5, 0.2), 1.6, 1, 1, line=0.03),
    'dots': dots_mat('points', (1.0, 0.7, 0.28), 3.2, 7.5, radius=0.13, sy=7.5 * 0.93 / 1.5),
    'stars': stars_mat(),
    'bands': bands_mat('bandes'),
    'beam': None,
}
# faisceau lumineux additif
mB, ntB, outB = node_mat('faisceau')
tr = ntB.nodes.new('ShaderNodeBsdfTransparent'); emB = ntB.nodes.new('ShaderNodeEmission'); emB.inputs[0].default_value = (0.7, 0.75, 1.0, 1); emB.inputs[1].default_value = 0.022
addB = ntB.nodes.new('ShaderNodeAddShader'); ntB.links.new(tr.outputs[0], addB.inputs[0]); ntB.links.new(emB.outputs[0], addB.inputs[1]); ntB.links.new(addB.outputs[0], outB.inputs[0])
M['beam'] = mB

# ---------------------------------------------------------------- outils géométrie
def obj(ob, mat):
    if mat: ob.data.materials.clear(); ob.data.materials.append(mat)
    return ob

def cube(loc, size, mat, rot=(0, 0, 0)):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc, rotation=rot); o = bpy.context.object; o.scale = size; return obj(o, mat)

def plane(loc, w, h, mat, rot=(math.pi / 2, 0, 0)):
    bpy.ops.mesh.primitive_plane_add(size=1, location=loc, rotation=rot); o = bpy.context.object; o.scale = (w, h, 1)
    bpy.ops.object.transform_apply(scale=True)
    return obj(o, mat)

def cyl(loc, r, depth, mat, rot=(0, 0, 0), verts=96, scale=(1, 1, 1)):
    bpy.ops.mesh.primitive_cylinder_add(vertices=verts, radius=r, depth=depth, location=loc, rotation=rot); o = bpy.context.object; o.scale = scale; return obj(o, mat)

def torus(loc, R, r, mat, rot=(0, 0, 0), scale=(1, 1, 1), seg=128):
    bpy.ops.mesh.primitive_torus_add(major_radius=R, minor_radius=r, major_segments=seg, minor_segments=16, location=loc, rotation=rot); o = bpy.context.object; o.scale = scale; return obj(o, mat)

def sphere(loc, r, mat):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=12, ring_count=8, radius=r, location=loc); return obj(bpy.context.object, mat)

def keep_half(o, axis=1, keep_positive=True, offset=0.0):
    bm = bmesh.new(); bm.from_mesh(o.data)
    kill = [v for v in bm.verts if ((o.matrix_world @ v.co)[axis] < offset) == keep_positive]
    bmesh.ops.delete(bm, geom=kill, context='VERTS'); bm.to_mesh(o.data); bm.free()

# ---------------------------------------------------------------- décor
cyl((0, 0, -0.03), 14, 0.06, M['floor'])                                   # sol brillant
for R, s in [(3.6, 3.0), (3.0, 2.2)]:
    torus((0, -0.4, 0.005), R, 0.03, M['white'], scale=(1.25, 1, 0.2))      # anneaux au sol
# logo au sol : ovale bleu, liseré or, texte
cyl((0, -0.4, 0.004), 2.1, 0.01, emit('logo_fond', (0.03, 0.1, 0.7), 1.6), scale=(1.45, 0.62, 1))
torus((0, -0.4, 0.012), 2.1, 0.045, M['goldE'], scale=(1.45, 0.62, 0.3))
bpy.ops.object.text_add(location=(0, -0.4, 0.02)); t = bpy.context.object
t.data.body = "LE GRAND QUIZ"; t.data.align_x = 'CENTER'; t.data.align_y = 'CENTER'; t.data.size = 0.62; t.data.extrude = 0.008
t.data.space_character = 1.05
obj(t, emit('logo_txt', (1.0, 0.6, 0.08), 3.0))

# fond étoilé
bpy.ops.mesh.primitive_cylinder_add(vertices=128, radius=15.5, depth=16, location=(0, 1.5, 7.5), end_fill_type='NOTHING')
obj(bpy.context.object, M['stars'])
for k in range(-14, 15):                                     # colonnes LED lointaines tout autour
    a_ = math.radians(180 + k * 9.5)
    if abs(k) < 4: continue
    x, y = 14.8 * math.sin(a_), 1.5 - 14.8 * math.cos(a_)
    plane((x, y, 3.2), 1.1, 5.6, grid_mat('led_loin', (0.08, 0.2, 0.9), 0.9, 1, 6, line=0.03), rot=(math.pi / 2, 0, math.atan2(-x, 1.5 - y) - math.pi / 2 + math.pi))
plane((0, 12, 5), 40, 16, M['stars'])
# bandeau supérieur courbe avec lignes chaudes
for z, mat in [(8.2, M['dark']), (7.6, M['warm']), (6.95, M['warm'])]:
    o = torus((0, 2.5, z), 9.4, 0.06 if mat is M['warm'] else 0.5, mat, scale=(1.0, 1.0, 1.0 if mat is M['warm'] else 0.5)); keep_half(o, 1, True, 3.2)
# grand panneau supérieur bleu (écrans en frise)
for i in range(-5, 6):
    a = i * 0.11; x, y = 9.0 * math.sin(a), 2.5 + 9.0 * math.cos(a)
    plane((x, y, 7.25), 0.92, 0.55, M['blueLed'], rot=(math.pi / 2, 0, -a))

# tableau central (ovale à ampoules) + écran
BX, BY, BZ = 0.0, 7.0, 3.55
cyl((BX, BY + 0.12, BZ), 3.0, 0.2, M['dark'], rot=(math.pi / 2, 0, 0), scale=(1.5, 0.95, 1))
o = cyl((BX, BY, BZ), 2.92, 0.02, M['dots'], rot=(math.pi / 2, 0, 0), scale=(1.5, 0.93, 1))
torus((BX, BY - 0.05, BZ), 3.0, 0.09, M['goldE'], rot=(math.pi / 2, 0, 0), scale=(1.5, 0.95, 1))
SW, SH = 6.0, 2.0                                                      # écran principal
cube((BX, BY - 0.09, BZ), (SW + 0.22, 0.06, SH + 0.22), M['goldE'])
SCREEN = plane((BX, BY - 0.13, BZ), SW, SH, M['screen'])
for sx in (-1, 1):                                                       # oreilles latérales
    cube((BX + sx * 4.95, BY + 0.05, BZ + 0.15), (1.3, 0.1, 0.95), M['dark'])
    torus((BX + sx * 4.95, BY - 0.02, BZ + 0.15), 0.6, 0.04, M['goldE'], rot=(math.pi / 2, 0, 0), scale=(1.15, 0.85, 1))
    plane((BX + sx * 4.95, BY - 0.04, BZ + 0.15), 0.95, 0.6, M['blueLed'])
cube((BX, BY - 0.05, BZ + 2.95), (1.6, 0.1, 0.75), M['dark'])           # petit écran supérieur
plane((BX, BY - 0.11, BZ + 2.95), 1.35, 0.55, M['blueLed'])
# bande bleue horizontale derrière le tableau
for sx in (-1, 1):
    plane((sx * 6.6, BY + 0.6, 3.2), 5.0, 1.1, M['blueLed'])

# murs LED + arches à ampoules (gauche et droite)
def arch(side):
    ang = side * math.radians(-32)
    cx, cy, cz = side * 6.4, 3.6, 2.75
    rotz = ang
    def P(dx, dy, dz):                                                   # point local → monde
        v = Euler((0, 0, rotz)).to_matrix() @ Vector((dx, dy, dz)); return (cx + v.x, cy + v.y, cz + v.z)
    # mur de panneaux bleus derrière
    for ix in range(-3, 4):
        for iz in range(0, 5):
            plane(P(ix * 0.86, 0.55, -2.2 + iz * 1.05 + 0.5), 0.8, 0.98, M['blueLed'], rot=(math.pi / 2, 0, rotz))
    # panneaux orangés à l'extérieur
    for iz in range(0, 4):
        plane(P(side * 3.6, 0.3, -2.0 + iz * 1.3 + 0.6), 1.4, 1.22, M['orangeLed'], rot=(math.pi / 2, 0, rotz + side * 0.25))
    # intérieur à bandes
    cyl(P(0, 0.35, 0), 2.25, 0.04, M['bands'], rot=(math.pi / 2, 0, rotz))
    # anneau
    torus(P(0, 0.12, 0), 2.45, 0.2, M['dark'], rot=(math.pi / 2, 0, rotz))
    n = 30
    for k in range(n):
        a = 2 * math.pi * k / n
        sphere(P(2.45 * math.cos(a), -0.12, 2.45 * math.sin(a)), 0.075, M['bulbOn'] if (k + ALT) % 2 == 0 else M['bulbOff'])
    # socle lumineux
    cube(P(0, 0.2, -2.62), (5.6, 1.2, 0.18), M['dark'])
    cube(P(0, -0.42, -2.62), (5.4, 0.04, 0.05), M['warm'])
for s in (-1, 1): arch(s)

# lyres (projecteurs) au sol + faisceaux
for x, y in [(-3.0, 5.6), (3.0, 5.6), (-5.2, 1.5), (5.2, 1.5)]:
    cyl((x, y, 0.25), 0.22, 0.5, M['dark'])
    sphere((x, y - 0.05, 0.62), 0.2, M['dark'])
    cyl((x, y - 0.24, 0.62), 0.13, 0.03, emit('lentille', (1.0, 0.9, 0.5), 40.0), rot=(math.pi / 2, 0, 0))
for x, tilt in [(-4.5, 0.35), (-1.5, 0.12), (1.5, -0.12), (4.5, -0.35)]:
    bpy.ops.mesh.primitive_cone_add(vertices=48, radius1=1.3, radius2=0.06, depth=9.0, location=(x, 4.5, 4.6), rotation=(0.08, tilt, 0))
    obj(bpy.context.object, M['beam'])
# portique de projecteurs en haut
cube((0, 4.5, 9.1), (18, 0.25, 0.25), M['dark'])
for x in range(-8, 9, 2):
    cyl((x, 4.5, 8.85), 0.14, 0.3, M['dark']); cyl((x, 4.5, 8.68), 0.1, 0.02, emit('spot', (1, 0.95, 0.8), 25.0))

# éclairage d'appoint
def area(loc, rot, size, power, color=(1, 1, 1)):
    bpy.ops.object.light_add(type='AREA', location=loc, rotation=rot); l = bpy.context.object; l.data.size = size; l.data.energy = power; l.data.color = color
area((0, -6, 8), (math.radians(40), 0, 0), 8, 900, (0.85, 0.9, 1))
area((0, 6, 9), (0, 0, 0), 10, 500, (1, 0.8, 0.6))

w = bpy.data.worlds.new('monde'); sc.world = w; w.use_nodes = True
w.node_tree.nodes['Background'].inputs[0].default_value = (0.002, 0.002, 0.006, 1)

# ---------------------------------------------------------------- caméras + repères des personnages
# Chaque plan a sa caméra et ses repères au sol : présentateur (x, y) et ligne des candidats (x0, y0) → (x1, y1).
# Les personnages (dessinés dans la page) sont posés sur ces repères avec la perspective de la caméra.
# ---------------------------------------------------------------- disposition FIXE du plateau
# 12 pupitres sur un arc (toujours au même endroit), le présentateur sur son disque à gauche.
import os
ARC_C = (0.8, -9.0); ARC_R = 10.0; SPACING = 0.8; NSLOT = 12
DESK_W, DESK_D, DESK_H = 0.66, 0.46, 1.0; RISER_H = 0.12
HOST = (-3.05, -1.25)
SLOTS = []
for k in range(NSLOT):
    th = (k - (NSLOT - 1) / 2) * SPACING / ARC_R
    x, y = ARC_C[0] + ARC_R * math.sin(th), ARC_C[1] + ARC_R * math.cos(th)
    SLOTS.append((round(x, 4), round(y, 4), round(-th, 5)))     # rotation z : face au centre de l'arc (vers le public)
# ordre de remplissage : du centre vers l'extérieur
ORDER = sorted(range(NSLOT), key=lambda k: (abs(k - (NSLOT - 1) / 2), k))

SHOTS = {
    #        position caméra      point visé   focale horizon décalage x
    'A': ((0.3, -7.0, 1.85), (0.3, 4.0), 27, 630, 0.0),
    'B': ((-1.75, -4.6, 1.75), (-0.5, 8.0), 24, 640, 0.0),
    'C': ((-3.2, -6.0, 1.75), (1.0, 1.5), 24, 710, 0.0),
    'D': ((4.8, -6.0, 1.75), (0.4, 1.5), 24, 750, 0.0),
}
p, tgt, lens, hz, shx = SHOTS[SHOT]
W_, H_ = 1920, 1080
shy = (hz - H_ / 2) / W_
yaw = math.atan2(tgt[1] - p[1], tgt[0] - p[0]) - math.pi / 2
bpy.ops.object.camera_add(location=p, rotation=(math.pi / 2, 0, yaw)); cam = bpy.context.object
cam.data.lens = lens; cam.data.sensor_width = 36; cam.data.sensor_fit = 'HORIZONTAL'; cam.data.shift_x = shx; cam.data.shift_y = shy; sc.camera = cam
cam.data.clip_start = 0.1; cam.data.clip_end = 100
FPX = lens / 36 * W_

# estrade en arc sous les pupitres
th0 = (NSLOT / 2 + 0.6) * SPACING / ARC_R
bpy.ops.mesh.primitive_cylinder_add(vertices=256, radius=ARC_R + 0.55, depth=RISER_H, location=(ARC_C[0], ARC_C[1], RISER_H / 2))
outer = bpy.context.object
bpy.ops.mesh.primitive_cylinder_add(vertices=256, radius=ARC_R - 0.75, depth=RISER_H * 3, location=(ARC_C[0], ARC_C[1], RISER_H / 2))
inner = bpy.context.object
m = outer.modifiers.new('creux', 'BOOLEAN'); m.object = inner; m.operation = 'DIFFERENCE'
bpy.context.view_layer.objects.active = outer; bpy.ops.object.modifier_apply(modifier='creux'); bpy.data.objects.remove(inner)
keep = [v for v in outer.data.vertices]
bm = bmesh.new(); bm.from_mesh(outer.data)
kill = [v for v in bm.verts if abs(math.atan2(v.co.x, v.co.y)) > th0]
bmesh.ops.delete(bm, geom=kill, context='VERTS'); bm.to_mesh(outer.data); bm.free()
obj(outer, pbr('estrade', (0.02, 0.02, 0.05), rough=0.18, metal=0.4, coat=1.0))
# nez lumineux (avant de l'estrade) : fin anneau partiel
def arc_strip(r, z, h, t, mat):
    bm = bmesh.new(); n = 160; prev = None
    for i in range(n + 1):
        a_ = -th0 + 2 * th0 * i / n
        x, y = ARC_C[0] + r * math.sin(a_), ARC_C[1] + r * math.cos(a_)
        v1 = bm.verts.new((x, y, z)); v2 = bm.verts.new((x, y, z + h))
        if prev: bm.faces.new((prev[0], v1, v2, prev[1]))
        prev = (v1, v2)
    me = bpy.data.meshes.new('bande'); bm.to_mesh(me); bm.free()
    o = bpy.data.objects.new('bande', me); col.objects.link(o); return obj(o, mat)
arc_strip(ARC_R - 0.752, 0.035, 0.045, 0, emit('nez_estrade', (0.1, 0.55, 1.0), 6.0))
arc_strip(ARC_R - 0.752, RISER_H - 0.02, 0.018, 0, M['goldE'])
arc_strip(ARC_R + 0.552, 0.035, 0.045, 0, emit('nez_estrade2', (0.1, 0.55, 1.0), 3.0))
# lumière douce sur les candidats
bpy.ops.object.light_add(type='AREA', location=(0.8, -4.0, 5.0)); l = bpy.context.object
l.data.size = 10; l.data.energy = 1500; l.data.color = (1, 0.9, 0.75)
l.rotation_euler = (Vector((0.8, 1.0, 0.8)) - l.location).to_track_quat('-Z', 'Y').to_euler()

# repère du présentateur : disque lumineux
hx, hy = HOST
cyl((hx, hy, 0.03), 0.62, 0.06, pbr('disque', (0.02, 0.02, 0.04), rough=0.2, metal=0.6, coat=1.0), verts=64)
torus((hx, hy, 0.065), 0.6, 0.025, M['goldE'], seg=64)
cyl((hx, hy, 0.064), 0.48, 0.004, emit('disque_lum', (1.0, 0.75, 0.35), 1.4), verts=64)
bpy.ops.object.light_add(type='SPOT', location=(hx, hy - 0.5, 6.0)); l = bpy.context.object
l.data.energy = 900; l.data.spot_size = math.radians(28); l.data.spot_blend = 0.6; l.data.color = (1, 0.88, 0.7)
l.rotation_euler = (Vector((hx, hy, 0)) - l.location).to_track_quat('-Z', 'Y').to_euler()
MK = {'host': HOST}

if os.environ.get('PREVIEW'):   # silhouettes de contrôle (pupitres + corps)
    for k in range(int(os.environ.get('PREVIEW'))):
        x, y, rz = SLOTS[ORDER[k]]
        cube((x, y, RISER_H + DESK_H / 2), (DESK_W, DESK_D, DESK_H), emit('pupitre', (0.15, 0.1, 0.5), 1.0), rot=(0, 0, rz))
        v = Euler((0, 0, rz)).to_matrix() @ Vector((0, 0.45, 0))
        cyl((x + v.x, y + v.y, RISER_H + 0.75), 0.2, 1.5, emit('corps', (0.2, 1, 0.4), 1.2), verts=16)
        sphere((x + v.x, y + v.y, RISER_H + 1.65), 0.28, emit('tete', (1, 0.8, 0.5), 1.2))
    cyl((hx, hy, 0.06 + 0.92), 0.25, 1.85, emit('hote', (1, 0.3, 0.2), 1.2), verts=16)

# ---------------------------------------------------------------- rendu
sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'; sc.cycles.samples = SAMPLES
sc.cycles.use_denoising = True
try: sc.cycles.denoiser = 'OPENIMAGEDENOISE'
except Exception: pass
sc.cycles.max_bounces = 4; sc.cycles.glossy_bounces = 2; sc.cycles.diffuse_bounces = 1; sc.cycles.transparent_max_bounces = 8
sc.cycles.caustics_reflective = False; sc.cycles.caustics_refractive = False
sc.render.resolution_x = RES; sc.render.resolution_y = RES * 9 // 16; sc.render.resolution_percentage = 100
try:
    sc.view_settings.view_transform = 'AgX'; sc.view_settings.look = 'AgX - Punchy'
except Exception: pass
sc.render.image_settings.file_format = 'PNG'; sc.render.filepath = OUT
bpy.ops.render.render(write_still=True)

if JSON_OUT:
    from bpy_extras.object_utils import world_to_camera_view
    bpy.context.view_layer.update()
    W = 1920; H = 1080
    mw = cam.matrix_world.inverted()
    def proj(q):
        c = world_to_camera_view(sc, cam, Vector(q)); return [round(c.x * W, 2), round((1 - c.y) * H, 2)]
    out = {'shot': SHOT, 'screen': [proj(SCREEN.matrix_world @ v.co) for v in SCREEN.data.vertices],
           'view': [list(r) for r in mw], 'fpx': FPX, 'shift': [shx * W, shy * W], 'cam': list(p),
           'host': list(HOST), 'slots': SLOTS, 'order': ORDER, 'riser': RISER_H, 'desk': [DESK_W, DESK_D, DESK_H],
           'check': [[HOST[0], HOST[1], 1.0], proj((HOST[0], HOST[1], 1.0))]}
    json.dump(out, open(JSON_OUT, 'w'))
