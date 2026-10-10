"""
Prototype de référence de la chaîne PaddleOCR (détection DB + reconnaissance CTC).

Il sert à trois choses :
  1. valider notre lecture des modèles (prétraitement, dictionnaire, classes) ;
  2. mesurer ce que coûte chaque conversion (ONNX → TFLite float → TFLite int8) en
     taux d'erreur par caractère sur une page dont on connaît le texte ;
  3. produire les « fixtures » des tests Kotlin : sorties brutes du modèle et résultat
     attendu, pour que le port Kotlin soit comparé à ce prototype sur de vraies données.

Formes FIXES partout (détection 960×960, reconnaissance 48×640) : c'est ce que
demandent NNAPI et le délégué GPU, et le prototype doit mesurer exactement ce que
l'application exécutera.
"""
import json
import math
import sys
import time

import numpy as np
from PIL import Image

DET_SIZE = 960
REC_H, REC_W = 48, 640
THRESH, BOX_THRESH, UNCLIP = 0.3, 0.6, 1.5
MIN_SIZE = 3
MERGE = True


# ---------------------------------------------------------------- moteurs
class Onnx:
    def __init__(self, path):
        import onnxruntime as ort
        self.s = ort.InferenceSession(path, providers=["CPUExecutionProvider"])
        self.name = self.s.get_inputs()[0].name

    def __call__(self, x):  # x : NCHW float32
        return self.s.run(None, {self.name: x})[0]


class Tflite:
    """Les modèles convertis par onnx2tf sont en NHWC ; int8 : (dé)quantification ici."""

    def __init__(self, path):
        from ai_edge_litert.interpreter import Interpreter
        self.i = Interpreter(model_path=path, num_threads=8)
        self.i.allocate_tensors()
        self.inp = self.i.get_input_details()[0]
        self.out = self.i.get_output_details()[0]

    def __call__(self, x):
        x = np.transpose(x, (0, 2, 3, 1))
        if self.inp["dtype"] != np.float32:
            s, z = self.inp["quantization"]
            x = np.clip(np.round(x / s + z), -128, 127).astype(self.inp["dtype"])
        self.i.set_tensor(self.inp["index"], x)
        self.i.invoke()
        y = self.i.get_tensor(self.out["index"])
        if self.out["dtype"] != np.float32:
            s, z = self.out["quantization"]
            y = (y.astype(np.float32) - z) * s
        return y


# ---------------------------------------------------------------- détection
def det_input(img):
    """BGR, côté long à 960, normalisation ImageNet, complété à 960×960 par des zéros."""
    w, h = img.size
    k = DET_SIZE / max(w, h)
    nw, nh = round(w * k), round(h * k)
    a = np.asarray(img.convert("RGB").resize((nw, nh), Image.BILINEAR), dtype=np.float32)[:, :, ::-1] / 255.0
    a = (a - np.array([0.485, 0.456, 0.406], np.float32)) / np.array([0.229, 0.224, 0.225], np.float32)
    x = np.zeros((DET_SIZE, DET_SIZE, 3), np.float32)
    x[:nh, :nw] = a
    return x.transpose(2, 0, 1)[None], k


def components(mask):
    """Composantes 4-connexes, par parcours en largeur (même algorithme qu'en Kotlin)."""
    h, w = mask.shape
    label = np.zeros((h, w), np.int32)
    out = []
    n = 0
    for y0 in range(h):
        row = mask[y0]
        for x0 in np.nonzero(row)[0]:
            if label[y0, x0]:
                continue
            n += 1
            stack = [(y0, x0)]
            label[y0, x0] = n
            pts = []
            while stack:
                y, x = stack.pop()
                pts.append((x, y))
                for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    yy, xx = y + dy, x + dx
                    if 0 <= yy < h and 0 <= xx < w and mask[yy, xx] and not label[yy, xx]:
                        label[yy, xx] = n
                        stack.append((yy, xx))
            out.append(pts)
    return out


def hull(points):
    pts = sorted(set(points))
    if len(pts) <= 2:
        return pts

    def cross(o, a, b):
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])

    lo, up = [], []
    for p in pts:
        while len(lo) >= 2 and cross(lo[-2], lo[-1], p) <= 0:
            lo.pop()
        lo.append(p)
    for p in reversed(pts):
        while len(up) >= 2 and cross(up[-2], up[-1], p) <= 0:
            up.pop()
        up.append(p)
    return lo[:-1] + up[:-1]


def min_area_rect(h):
    """Rectangle d'aire minimale : un de ses côtés porte une arête de l'enveloppe convexe."""
    best = None
    n = len(h)
    for i in range(n):
        x1, y1 = h[i]
        x2, y2 = h[(i + 1) % n]
        L = math.hypot(x2 - x1, y2 - y1)
        if L == 0:
            continue
        ux, uy = (x2 - x1) / L, (y2 - y1) / L
        a = [p[0] * ux + p[1] * uy for p in h]
        b = [-p[0] * uy + p[1] * ux for p in h]
        area = (max(a) - min(a)) * (max(b) - min(b))
        if best is None or area < best[0]:
            best = (area, ux, uy, min(a), max(a), min(b), max(b))
    if best is None:
        return None
    _, ux, uy, a0, a1, b0, b1 = best
    return ux, uy, a0, a1, b0, b1


def det(model, img):
    x, k = det_input(img)
    t0 = time.perf_counter()
    prob = model(x)
    t1 = time.perf_counter()
    prob = prob.reshape(DET_SIZE, DET_SIZE)
    boxes = db_postprocess(prob, k, img.size)
    return boxes, prob, (t1 - t0) * 1000


def db_postprocess(prob, k, size):
    mask = prob > THRESH
    out = []
    for pts in components(mask):
        if len(pts) < 4:
            continue
        score = float(np.mean([prob[y, x] for x, y in pts]))
        if score < BOX_THRESH:
            continue
        r = min_area_rect(hull(pts))
        if r is None:
            continue
        ux, uy, a0, a1, b0, b1 = r
        # Les pixels sont des carrés de côté 1 : le rectangle couvre leurs bords.
        a0, a1, b0, b1 = a0 - 0.5, a1 + 0.5, b0 - 0.5, b1 + 0.5
        w, h = a1 - a0, b1 - b0
        if min(w, h) < MIN_SIZE:
            continue
        d = w * h * UNCLIP / (2 * (w + h))  # distance de dilatation de DBNet
        a0, a1, b0, b1 = a0 - d, a1 + d, b0 - d, b1 + d
        # Le repère (u, n) doit suivre le texte : u le long du grand côté, vers la droite.
        if (a1 - a0) < (b1 - b0):  # u portait le petit côté : quart de tour
            ux, uy, a0, a1, b0, b1 = -uy, ux, b0, b1, -a1, -a0
        if ux < 0:  # demi-tour
            ux, uy, a0, a1, b0, b1 = -ux, -uy, -a1, -a0, -b1, -b0
        corners = [(a0, b0), (a1, b0), (a1, b1), (a0, b1)]  # tl, tr, br, bl dans le repère (u, n)
        quad = [((a * ux - b * uy) / k, (a * uy + b * ux) / k) for a, b in corners]
        W, H = size
        quad = [(min(max(x, 0), W - 1), min(max(y, 0), H - 1)) for x, y in quad]
        out.append({"quad": quad, "score": score})
    return out


# ---------------------------------------------------------------- reconnaissance
def load_dict(path):
    chars = open(path, encoding="utf-8").read().split("\n")
    if chars and chars[-1] == "":
        chars = chars[:-1]
    return ["<blank>"] + chars + [" "]


def crop_line(img_arr, quad, out_w):
    """Échantillonne la ligne (quadrilatère) en 48 px de haut, bilinéaire. Largeur ≤ out_w."""
    (x0, y0), (x1, y1), (x2, y2), (x3, y3) = quad
    top = math.hypot(x1 - x0, y1 - y0)
    side = math.hypot(x3 - x0, y3 - y0)
    w = max(1, min(out_w, round(REC_H * top / max(side, 1))))
    u = np.linspace(0, 1, w, dtype=np.float32)[None, :]
    v = np.linspace(0, 1, REC_H, dtype=np.float32)[:, None]
    # interpolation bilinéaire des coins → coordonnées source
    sx = (1 - v) * ((1 - u) * x0 + u * x1) + v * ((1 - u) * x3 + u * x2)
    sy = (1 - v) * ((1 - u) * y0 + u * y1) + v * ((1 - u) * y3 + u * y2)
    H, W, _ = img_arr.shape
    fx, fy = np.clip(sx, 0, W - 1.001), np.clip(sy, 0, H - 1.001)
    ix, iy = fx.astype(int), fy.astype(int)
    dx, dy = (fx - ix)[..., None], (fy - iy)[..., None]
    p = (img_arr[iy, ix] * (1 - dx) * (1 - dy) + img_arr[iy, ix + 1] * dx * (1 - dy)
         + img_arr[iy + 1, ix] * (1 - dx) * dy + img_arr[iy + 1, ix + 1] * dx * dy)
    return p, w


def rec(model, img_arr_bgr, quad, charset):
    patch, w = crop_line(img_arr_bgr, quad, REC_W)
    x = np.zeros((REC_H, REC_W, 3), np.float32)
    x[:, :w] = (patch / 255.0 - 0.5) / 0.5
    y = model(x.transpose(2, 0, 1)[None])[0]  # (T, C)
    T = y.shape[0]
    ids = y.argmax(1)
    text, steps = [], []
    prev = 0
    for t, c in enumerate(ids):
        if c != 0 and c != prev:
            text.append(charset[c])
            steps.append(t)
        prev = c
    return "".join(text), steps, T, w


def merge_rows(boxes, max_gap=2.0):
    """Recolle les fragments d'une même ligne visuelle séparés de moins de `max_gap` hauteurs,
    avant la reconnaissance : un mot isolé se lit moins bien que sa ligne entière."""
    if not boxes:
        return boxes
    dx = sum(b["quad"][1][0] - b["quad"][0][0] for b in boxes)
    dy = sum(b["quad"][1][1] - b["quad"][0][1] for b in boxes)
    L = math.hypot(dx, dy); ux, uy = dx / L, dy / L
    def frame(b):
        a = [p[0] * ux + p[1] * uy for p in b["quad"]]
        n = [-p[0] * uy + p[1] * ux for p in b["quad"]]
        return [min(a), max(a), min(n), max(n)]
    fs = [frame(b) + [b["score"]] for b in boxes]
    fs.sort(key=lambda f: ((f[2] + f[3]) / 2, f[0]))
    out = []
    for f in fs:
        for g in out:
            h = min(f[3] - f[2], g[3] - g[2])
            ov = min(f[3], g[3]) - max(f[2], g[2])
            gap = max(f[0], g[0]) - min(f[1], g[1])
            if ov > 0.6 * h and gap < max_gap * h:
                g[0], g[1], g[2], g[3] = min(g[0], f[0]), max(g[1], f[1]), min(g[2], f[2]), max(g[3], f[3])
                break
        else:
            out.append(list(f))
    res = []
    for a0, a1, b0, b1, sc in out:
        q = [(a * ux - b * uy, a * uy + b * ux) for a, b in ((a0, b0), (a1, b0), (a1, b1), (a0, b1))]
        res.append({"quad": q, "score": sc})
    return res


def reading_order(boxes):
    """Même règle que l'app (TextLayoutBuilder.reflow) : dans le repère du texte, même
    ligne visuelle si les centres sont à moins d'une demi-hauteur médiane."""
    if not boxes:
        return boxes
    dx = sum(b["quad"][1][0] - b["quad"][0][0] for b in boxes)
    dy = sum(b["quad"][1][1] - b["quad"][0][1] for b in boxes)
    L = math.hypot(dx, dy)
    ux, uy = dx / L, dy / L
    def c(b):
        q = b["quad"]
        x, y = sum(p[0] for p in q) / 4, sum(p[1] for p in q) / 4
        return x * ux + y * uy, -x * uy + y * ux
    hs = sorted(math.hypot(b["quad"][3][0] - b["quad"][0][0], b["quad"][3][1] - b["quad"][0][1]) for b in boxes)
    tol = hs[len(hs) // 2] * 0.5
    rows = []
    for b in sorted(boxes, key=lambda b: c(b)[1]):
        a = c(b)[1]
        if rows and a - rows[-1][0] <= tol:
            rows[-1][1].append(b)
        else:
            rows.append([a, [b]])
    return [b for _, r in rows for b in sorted(r, key=lambda b: c(b)[0])]


def levenshtein(a, b):
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb)))
        prev = cur
    return prev[-1]


def run(det_path, rec_path, dict_path, image_path, truth_path=None, dump=None):
    backend = Tflite if det_path.endswith(".tflite") else Onnx
    dm, rm = backend(det_path), backend(rec_path)
    charset = load_dict(dict_path)
    img = Image.open(image_path).convert("RGB")
    arr = np.asarray(img, dtype=np.float32)[:, :, ::-1].copy()  # BGR
    boxes, prob, det_ms = det(dm, img)
    if MERGE:
        boxes = merge_rows(boxes)
    boxes = reading_order(boxes)
    t0 = time.perf_counter()
    lines = []
    for b in boxes:
        text, steps, T, w = rec(rm, arr, b["quad"], charset)
        lines.append({**b, "text": text, "steps": steps, "T": T, "w": w})
    rec_ms = (time.perf_counter() - t0) * 1000
    got = " ".join(l["text"] for l in lines)
    res = {"lines": len(lines), "det_ms": round(det_ms), "rec_ms": round(rec_ms)}
    if truth_path:
        truth = " ".join(open(truth_path, encoding="utf-8").read().split())
        g = " ".join(got.split())
        res["cer"] = round(levenshtein(g, truth) / len(truth), 4)
    if dump:
        np.save(dump + "_prob.npy", prob.astype(np.float32))
        json.dump({"k": DET_SIZE / max(img.size), "size": img.size, "lines": lines}, open(dump + ".json", "w"), ensure_ascii=False, indent=1)
    return res, lines


if __name__ == "__main__":
    res, lines = run(*sys.argv[1:6], dump=sys.argv[6] if len(sys.argv) > 6 else None)
    for l in lines:
        print(repr(l["text"]))
    print(res)
