from PIL import Image
import numpy as np
src=r"C:\Users\55632\.dsh\attachments\v1\objects\ea\ea7a5c7452cb4d8384791ae3f384c3ac93b2c3d3d9d4add69ca65bd61d32d73e"
im=np.asarray(Image.open(src).convert("L")).astype(float)
h,w=im.shape
print("size",w,h)
# front panel x 0..517 ; building region approx y 330..640
# find bounding box of non-background (background is uniform ~ 197?)
bg=np.median(im[:, 5:20])
print("bg",bg)
mask=np.abs(im-bg)>8
ys,xs=np.nonzero(mask[:, :517])
print("front bbox x",xs.min(),xs.max(),"y",ys.min(),ys.max())
ys2,xs2=np.nonzero(mask[:, 517:1035]); print("side bbox x",xs2.min()+517,xs2.max()+517,"y",ys2.min(),ys2.max())
ys3,xs3=np.nonzero(mask[:, 1035:]); print("top bbox x",xs3.min()+1035,xs3.max()+1035,"y",ys3.min(),ys3.max())
# profile of edges for front panel: gradient magnitude summed
g=np.abs(np.diff(im,axis=1))
# vertical lines in roof region y 340..470
prof=g[340:470,:517].sum(axis=0)
# peaks
def peaks(p, thr):
    idx=[]
    for i in range(1,len(p)-1):
        if p[i]>=p[i-1] and p[i]>p[i+1] and p[i]>thr: idx.append(i)
    return idx
pk=peaks(prof, np.percentile(prof,90))
print("vpeaks",pk[:60])
d=np.diff(pk); print("vp gaps",d)
