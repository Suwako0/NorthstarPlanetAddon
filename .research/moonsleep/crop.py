from PIL import Image
src=r"C:\Users\55632\.dsh\attachments\v1\objects\ea\ea7a5c7452cb4d8384791ae3f384c3ac93b2c3d3d9d4add69ca65bd61d32d73e"
im=Image.open(src).convert("RGB")
print(im.size)
w,h=im.size
out=r"D:\game\mod\NorthstarPlanetAddon\.research\moonsleep"
# three panels separated by light vertical lines at approx x=517, 1035
panels=[(0,0,517,1024),(517,0,1035,1024),(1035,0,1536,1024)]
names=["front","side","top"]
for (a,b,c,d),n in zip(panels,names):
    im.crop((a,b,c,d)).resize(((c-a)*2,(d-b)*2),Image.LANCZOS).save(out+"\\ref_"+n+".png")
# zooms: main hall front
im.crop((0,330,520,640)).resize((520*3,310*3),Image.LANCZOS).save(out+"\\zoom_front_hall.png")
im.crop((330,330,520,640)).resize((190*4,310*4),Image.LANCZOS).save(out+"\\zoom_tower.png")
im.crop((517,320,1035,640)).resize((518*2,320*2),Image.LANCZOS).save(out+"\\zoom_side.png")
im.crop((1035,300,1536,720)).resize((501*2,420*2),Image.LANCZOS).save(out+"\\zoom_top.png")
print("ok")
