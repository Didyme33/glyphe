"""
Deux réécritures exactes pour que le graphe int8 plaise à NNAPI sans perdre en précision.

--minmax : HardSigmoid(x) → Min(Max(6αx + 6β, 0), 6) / 6. Avec Clip(0,6), onnx2tf
           reconnaissait x·HardSigmoid(x) et fusionnait en HARD_SWISH, dont la version int8
           dégradait la détection (lignes coupées en mots). MAXIMUM/MINIMUM sont connus de NNAPI.
--fc2conv : MatMul à poids constants (→ FULLY_CONNECTED) → convolution 1×1. NNAPI refuse les
           poids int8 « par canal » sur FULLY_CONNECTED, mais les accepte sur CONV_2D : on garde
           donc la quantification par canal, plus précise que « par tenseur ».
"""
import sys
import numpy as np
import onnx
from onnx import helper, numpy_helper, shape_inference

src, dst, *modes = sys.argv[1:]
m0 = onnx.load(src)
# Formes fixes (celles de l'application) pour que l'inférence connaisse chaque étendue spatiale.
width = next((d.dim_value for i in m0.graph.input for d in [i.type.tensor_type.shape.dim[3]]), 0) or 640
fixed = [1, 3, 48, width] if "rec" in src else [1, 3, 960, 960]
for d, v in zip(m0.graph.input[0].type.tensor_type.shape.dim, fixed):
    d.ClearField("dim_param"); d.dim_value = v
m = shape_inference.infer_shapes(m0)
g = m.graph
inits = {i.name: i for i in g.initializer}
ranks = {v.name: len(v.type.tensor_type.shape.dim) for v in list(g.value_info) + list(g.input) + list(g.output)}
shapes = {v.name: [d.dim_value for d in v.type.tensor_type.shape.dim] for v in list(g.value_info) + list(g.input) + list(g.output)}
out, n = [], 0

def const(name, val, dtype=np.float32):
    g.initializer.append(numpy_helper.from_array(np.array(val, dtype), name))
    return name

for node in g.node:
    p = f"s{n}"
    if "--minmax" in modes and node.op_type == "HardSigmoid":
        a = next((x.f for x in node.attribute if x.name == "alpha"), 0.2)
        b = next((x.f for x in node.attribute if x.name == "beta"), 0.5)
        x, y = node.input[0], node.output[0]
        out += [
            helper.make_node("Mul", [x, const(p + "_a", 6 * a)], [p + "_m"]),
            helper.make_node("Add", [p + "_m", const(p + "_b", 6 * b)], [p + "_s"]),
            helper.make_node("Max", [p + "_s", const(p + "_lo", 0.0)], [p + "_c0"]),
            helper.make_node("Min", [p + "_c0", const(p + "_hi", 6.0)], [p + "_c"]),
            helper.make_node("Mul", [p + "_c", const(p + "_inv", 1 / 6)], [y]),
        ]
        n += 1
    elif "--fc2conv" in modes and node.op_type == "MatMul" and node.input[1] in inits and ranks.get(node.input[0]) == 3:
        W = numpy_helper.to_array(inits[node.input[1]])  # (C, D)
        x, y = node.input[0], node.output[0]
        wc = const(p + "_w", W.T.reshape(W.shape[1], W.shape[0], 1, 1))
        out += [
            helper.make_node("Transpose", [x], [p + "_t"], perm=[0, 2, 1]),          # [1,C,N]
            helper.make_node("Unsqueeze", [p + "_t", const(p + "_ax", [2], np.int64)], [p + "_u"]),  # [1,C,1,N]
            helper.make_node("Conv", [p + "_u", wc], [p + "_c"], kernel_shape=[1, 1]),  # [1,D,1,N]
            helper.make_node("Squeeze", [p + "_c", p + "_ax"], [p + "_q"]),          # [1,D,N]
            helper.make_node("Transpose", [p + "_q"], [y], perm=[0, 2, 1]),          # [1,N,D]
        ]
        n += 1
    elif "--gap2pool" in modes and node.op_type == "GlobalAveragePool":
        # MEAN int8 dont l'échelle de sortie diffère de l'entrée : refusé par le délégué NNAPI.
        # AVERAGE_POOL_2D sur toute l'étendue spatiale calcule la même chose et passe.
        dims = shapes.get(node.input[0])
        if dims and all(d > 0 for d in dims[2:]):
            out.append(helper.make_node("AveragePool", [node.input[0]], [node.output[0]], kernel_shape=dims[2:], strides=[1, 1]))
            n += 1
        else:
            out.append(node)
    else:
        out.append(node)
del g.node[:]
g.node.extend(out)
del g.value_info[:]
onnx.checker.check_model(m)
onnx.save(m, dst)
print(n, "nœuds réécrits")

import onnxruntime as ort
shape = [1, 3, 48, width] if "rec" in src else [1, 3, 960, 960]
x = np.random.default_rng(0).standard_normal(shape).astype(np.float32)
r0 = ort.InferenceSession(src).run(None, {"x": x})[0]
r1 = ort.InferenceSession(dst).run(None, {"x": x})[0]
print("écart max avec l'original :", float(np.abs(r0 - r1).max()))
