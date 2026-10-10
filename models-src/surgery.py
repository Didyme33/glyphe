"""
Réécrit chaque HardSigmoid(x) = clip(αx + β, 0, 1) en opérations que NNAPI connaît :
    y = Relu6(6αx + 6β) / 6    (Mul, Add, Clip[0,6] → RELU6, Mul)
onnx2tf traduisait HardSigmoid en RELU_0_TO_1, opération inconnue de NNAPI : elle coupait
le graphe en dizaines de morceaux et le TPU n'en recevait presque rien.
Mathématiquement identique ; vérifié ci-dessous sur une vraie entrée.
"""
import sys
import numpy as np
import onnx
from onnx import helper, numpy_helper

src, dst = sys.argv[1], sys.argv[2]
m = onnx.load(src)
g = m.graph
out_nodes = []
n = 0
for node in g.node:
    if node.op_type != "HardSigmoid":
        out_nodes.append(node)
        continue
    a = next((x.f for x in node.attribute if x.name == "alpha"), 0.2)
    b = next((x.f for x in node.attribute if x.name == "beta"), 0.5)
    x, y = node.input[0], node.output[0]
    p = f"hsig{n}"
    n += 1
    for name, val in ((f"{p}_a", 6 * a), (f"{p}_b", 6 * b), (f"{p}_lo", 0.0), (f"{p}_hi", 6.0), (f"{p}_inv", 1 / 6)):
        g.initializer.append(numpy_helper.from_array(np.array(val, np.float32), name))
    out_nodes += [
        helper.make_node("Mul", [x, f"{p}_a"], [f"{p}_m"]),
        helper.make_node("Add", [f"{p}_m", f"{p}_b"], [f"{p}_s"]),
        helper.make_node("Clip", [f"{p}_s", f"{p}_lo", f"{p}_hi"], [f"{p}_c"]),
        helper.make_node("Mul", [f"{p}_c", f"{p}_inv"], [y]),
    ]
del g.node[:]
g.node.extend(out_nodes)
onnx.checker.check_model(m)
onnx.save(m, dst)
print(f"{n} HardSigmoid réécrits")

import onnxruntime as ort
shape = [1, 3, 48, 640] if "rec" in src else [1, 3, 960, 960]
x = np.random.default_rng(0).standard_normal(shape).astype(np.float32)
r0 = ort.InferenceSession(src).run(None, {"x": x})[0]
r1 = ort.InferenceSession(dst).run(None, {"x": x})[0]
print("écart max avec l'original :", float(np.abs(r0 - r1).max()))
