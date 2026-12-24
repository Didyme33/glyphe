"""
Reconnaissance chinoise : ch_PP-OCRv5_rec_mobile.onnx (RapidOCR) → formes fixes.
    python prep_zh.py source.onnx rec_zh.onnx 640|192
puis surgery2.py --minmax --fc2conv --gap2pool, onnx2tf, et fusion.py pour réunir les deux largeurs.
Le dictionnaire (assets/paddle/zh_dict.txt) est la donnée « character » du fichier source.
"""
import sys
import onnx
from onnxsim import simplify

src, dst, width = sys.argv[1], sys.argv[2], int(sys.argv[3])
m = onnx.load(src)
del m.metadata_props[:]
m, ok = simplify(m, overwrite_input_shapes={"x": [1, 3, 48, width]})
assert ok
onnx.save(m, dst)
