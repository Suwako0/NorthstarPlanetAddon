from PIL import Image
base = r"C:\Users\55632\.dsh\attachments\v1\objects\ea\ea7a5c7452cb4d8384791ae3f384c3ac93b2c3d3d9d4add69ca65bd61d32d73e"
ref = Image.open(base).convert("RGB")
W = 640
def fit(im, w):
    h = round(im.height * w / im.width)
    return im.resize((w, h), Image.LANCZOS)
# 参考：正立面（左栏）、山面（中栏）
ref_front = fit(ref.crop((0, 320, 517, 640)), W)
ref_side  = fit(ref.crop((517, 320, 1035, 640)), W)
mine_front = fit(Image.open(r".research/moonsleep/final_front.png").convert("RGB"), W)
mine_side  = fit(Image.open(r".research/moonsleep/final_gable.png").convert("RGB"), W)
row1 = Image.new("RGB", (W*2+12, max(ref_front.height, ref_side.height)), (232,232,236))
row1.paste(ref_front, (0,0)); row1.paste(ref_side, (W+12,0))
row2 = Image.new("RGB", (W*2+12, max(mine_front.height, mine_side.height)), (232,232,236))
row2.paste(mine_front, (0,0)); row2.paste(mine_side, (W+12,0))
sheet = Image.new("RGB", (row1.width, row1.height + row2.height + 16), (232,232,236))
sheet.paste(row1, (0,0)); sheet.paste(row2, (0, row1.height+16))
sheet.save(r".research/moonsleep/compare_sheet.png")
print(sheet.size)
