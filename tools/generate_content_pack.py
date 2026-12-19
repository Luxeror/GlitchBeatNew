#!/usr/bin/env python3
"""Generate the original offline GlitchBeat Studio overlay library."""
from pathlib import Path
import argparse, json
import numpy as np
from PIL import Image

SIZE = 2048
SPECS = [
 ("01_film_grain.png","Зерно плёнки",(170,170,170),"grain"),
 ("02_35mm_dust.png","Пыль 35мм",(225,214,188),"dust"),
 ("03_film_scratches.png","Царапины",(238,230,210),"scratches"),
 ("04_vertical_scratches.png","Вертикальные царапины",(220,232,240),"vertical"),
 ("05_amber_leak.png","Тёплый засвет",(255,116,35),"amber"),
 ("06_cyan_leak.png","Холодный засвет",(25,210,230),"cyan"),
 ("07_film_burn.png","Горение плёнки",(255,72,20),"burn"),
 ("08_golden_bokeh.png","Золотое боке",(255,190,80),"gold"),
 ("09_blue_bokeh.png","Синее боке",(80,175,255),"blue"),
 ("10_rain.png","Дождь",(180,214,235),"rain"),
 ("11_snow.png","Снег",(238,246,255),"snow"),
 ("12_embers.png","Угли",(255,90,12),"embers"),
 ("13_sparks.png","Искры",(255,196,74),"sparks"),
 ("14_neon_haze.png","Неоновая дымка",(228,45,255),"neon"),
 ("15_vhs_tracking.png","VHS помехи",(175,235,205),"tracking"),
 ("16_scanlines.png","Сканлайны",(190,210,220),"scan"),
 ("17_rgb_glitch.png","RGB разрыв",(230,55,80),"glitch"),
 ("18_prism.png","Призма",(110,190,255),"prism"),
 ("19_smoke.png","Дым",(160,165,175),"smoke"),
 ("20_lens_flare.png","Блик объектива",(255,225,165),"flare"),
 ("21_halftone.png","Растр",(210,205,195),"halftone"),
 ("22_analog_frame.png","Кинокадр",(215,185,140),"frame"),
 ("23_magnetic_noise.png","Магнитный шум",(115,200,190),"magnetic"),
 ("24_chromatic_dust.png","Цветная пыль",(240,95,190),"chromatic"),
]

def create(path, label, color, kind, seed):
    rng = np.random.default_rng(seed)
    noise = rng.integers(0, 256, (SIZE, SIZE, 3), dtype=np.uint8).astype(np.int16)
    base = np.asarray(color, dtype=np.int16).reshape((1, 1, 3))
    rgb = np.clip(base + (noise - 128) * 0.28, 0, 255).astype(np.uint8)
    alpha = rng.integers(3, 18, (SIZE, SIZE), dtype=np.uint8)
    yy, xx = np.mgrid[0:SIZE, 0:SIZE]
    x, y = xx / (SIZE - 1), yy / (SIZE - 1)
    if kind == "grain":
        alpha = rng.integers(18, 82, (SIZE, SIZE), dtype=np.uint8)
    elif kind in ("dust", "chromatic"):
        n = 12000
        alpha[rng.integers(0,SIZE,n), rng.integers(0,SIZE,n)] = rng.integers(110,255,n,dtype=np.uint8)
    elif kind in ("scratches", "vertical"):
        for _ in range(650):
            sx, sy = int(rng.integers(0,SIZE)), int(rng.integers(0,SIZE))
            length, width = int(rng.integers(70,1200)), int(rng.integers(1,4))
            alpha[sy:min(SIZE,sy+length),max(0,sx-width):min(SIZE,sx+width+1)] = rng.integers(85,230)
    elif kind in ("amber","cyan","burn","neon","flare"):
        if kind == "amber": mask=np.exp(-(((x+0.12)**2)/0.055+((y-0.35)**2)/0.42)*3)
        elif kind == "cyan": mask=np.exp(-(((x-1.10)**2)/0.06+((y-0.62)**2)/0.55)*3)
        elif kind == "burn": mask=np.clip((0.22-np.minimum.reduce([x,1-x,y,1-y]))*5,0,1)**1.5
        elif kind == "neon": mask=np.exp(-((y-(0.22+0.56*x))**2)/0.012)*(0.25+0.75*np.sin(x*13)**2)
        else: mask=np.exp(-((y-0.5)**2)/0.006)*np.exp(-((x-0.5)**2)/0.25)
        alpha=np.clip(alpha.astype(np.float32)+mask*190,0,255).astype(np.uint8)
    elif kind in ("gold","blue"):
        for _ in range(75):
            cx,cy=rng.random(2); rad=float(rng.uniform(0.008,0.055))
            d=np.sqrt((x-cx)**2+(y-cy)**2)
            alpha=np.clip(alpha.astype(np.float32)+np.exp(-((d-rad)**2)/(rad*rad*0.018))*110+
                          np.exp(-(d*d)/(rad*rad*0.08))*65,0,255).astype(np.uint8)
    elif kind == "rain":
        for _ in range(1300):
            sx,sy=int(rng.integers(0,SIZE)),int(rng.integers(0,SIZE))
            length=int(rng.integers(30,170))
            for k in range(length):
                yy0=sy+k; xx0=sx+int(k*0.12)
                if yy0<SIZE and xx0<SIZE: alpha[yy0,xx0]=rng.integers(70,185)
    elif kind in ("snow","embers","sparks"):
        n=20000 if kind=="snow" else 11000
        alpha[rng.integers(0,SIZE,n),rng.integers(0,SIZE,n)]=rng.integers(100,255,n,dtype=np.uint8)
    elif kind == "tracking":
        for _ in range(34):
            sy=int(rng.integers(0,SIZE)); h=int(rng.integers(2,34))
            alpha[sy:min(SIZE,sy+h),:]=rng.integers(45,170)
    elif kind == "scan":
        alpha=np.clip(alpha.astype(np.float32)+(np.sin(y*SIZE*np.pi*0.72)>0.83)*75,0,255).astype(np.uint8)
    elif kind == "glitch":
        for _ in range(110):
            sy=int(rng.integers(0,SIZE)); h=int(rng.integers(2,44)); sx=int(rng.integers(0,SIZE-1))
            alpha[sy:min(SIZE,sy+h),sx:]=rng.integers(70,200)
    elif kind == "prism":
        alpha=np.clip(alpha.astype(np.float32)+(0.5+0.5*np.sin((x*1.6+y*0.75)*14*np.pi))*100,0,255).astype(np.uint8)
    elif kind == "smoke":
        field=np.sin(x*12+np.sin(y*9))*np.cos(y*13+np.sin(x*8))
        alpha=np.clip(alpha.astype(np.float32)+np.clip((field+0.5)*75,0,100),0,255).astype(np.uint8)
    elif kind == "halftone":
        dots=(np.cos(x*SIZE/16*np.pi)*np.cos(y*SIZE/16*np.pi)>0.55)
        alpha=np.clip(alpha.astype(np.float32)+dots*115,0,255).astype(np.uint8)
    elif kind == "frame":
        edge=np.minimum.reduce([x,1-x,y,1-y])
        alpha=np.clip(alpha.astype(np.float32)+(edge<0.035)*130+(edge<0.055)*18,0,255).astype(np.uint8)
    elif kind == "magnetic":
        wave=np.sin(y*SIZE*0.07+np.sin(x*19)*8)
        alpha=np.clip(alpha.astype(np.float32)+(wave>0.72)*150,0,255).astype(np.uint8)
    rgba=np.dstack((rgb,alpha))
    Image.fromarray(rgba, "RGBA").save(path, format="PNG", optimize=False, compress_level=0)
    return path.stat().st_size

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--output",type=Path,required=True)
    parser.add_argument("--count",type=int,default=len(SPECS))
    args=parser.parse_args()
    args.output.mkdir(parents=True,exist_ok=True)
    items=[]; total=0
    for i,(filename,label,color,kind) in enumerate(SPECS[:args.count]):
        size=create(args.output/filename,label,color,kind,20261219+i*97)
        total+=size
        items.append({"file":filename,"name":label,"kind":kind,"width":SIZE,"height":SIZE,"bytes":size})
        print(f"{filename}: {size/1_000_000:.1f} MB",flush=True)
    (args.output/"catalog.json").write_text(json.dumps({"name":"GlitchBeat Studio Overlays","version":1,"items":items},ensure_ascii=False,indent=2),encoding="utf-8")
    print(f"OVERLAY PACK: {total/1_000_000:.1f} MB ({total/1_048_576:.1f} MiB)",flush=True)

if __name__=="__main__":
    main()
