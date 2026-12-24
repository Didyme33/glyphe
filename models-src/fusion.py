# Réunit les deux largeurs dans un seul fichier : mêmes poids (partagés), deux graphes, deux signatures.
import sys,numpy as np
from tensorflow.lite.python import schema_py_generated as S
import flatbuffers
def load(p): return S.ModelT.InitFromObj(S.Model.GetRootAsModel(open(p,'rb').read(),0))
A,B=load(sys.argv[1]),load(sys.argv[2])
print("graphes",len(A.subgraphs),len(B.subgraphs),"sig",A.signatureDefs and [s.signatureKey for s in A.signatureDefs],"tampons",len(A.buffers),len(B.buffers))
ix={}
for i,b in enumerate(A.buffers):
    if b.data is not None and len(b.data): ix.setdefault(bytes(bytearray(b.data)),i)
new=0;mp={}
for i,b in enumerate(B.buffers):
    if b.data is None or not len(b.data): mp[i]=0; continue
    k=bytes(bytearray(b.data))
    if k not in ix: A.buffers.append(b); ix[k]=len(A.buffers)-1; new+=len(k)
    mp[i]=ix[k]
key=lambda c:(max(c.builtinCode,c.deprecatedBuiltinCode),c.version,c.customCode)
ops={key(c):i for i,c in enumerate(A.operatorCodes)}; om={}
for i,c in enumerate(B.operatorCodes):
    if key(c) not in ops: A.operatorCodes.append(c); ops[key(c)]=len(A.operatorCodes)-1
    om[i]=ops[key(c)]
g=B.subgraphs[0]
for t in g.tensors: t.buffer=mp[t.buffer]
for o in g.operators: o.opcodeIndex=om[o.opcodeIndex]
g.name=b"court"; A.subgraphs.append(g)
def sig(k,i):
    s=S.SignatureDefT(); s.signatureKey=k; s.subgraphIndex=i; G=A.subgraphs[i]
    def tm(n,t): m=S.TensorMapT(); m.name=n; m.tensorIndex=int(t); return m
    s.inputs=[tm(b"x",G.inputs[0])]; s.outputs=[tm(b"y",G.outputs[0])]; return s
A.signatureDefs=[sig(b"long",0),sig(b"court",1)]
f=flatbuffers.Builder(1<<20); f.Finish(A.Pack(f),b"TFL3"); d=bytes(f.Output()); open(sys.argv[3],'wb').write(d); print("ajoutés",new,"taille",len(d))
