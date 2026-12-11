from pathlib import Path
from PIL import Image,ImageDraw,ImageFont,ImageChops,ImageOps
import json
p=Path('/home/zyin/dev/momento/docs/work_log/momento_refactor/period_locate')
font=ImageFont.load_default(size=19)
for phase in ['before','after']:
    stills=sorted(p.glob(phase+'-stills_android_*'))
    if not stills:
        continue
    assert len(stills)>=8, (phase,len(stills))
    for src in stills:
        src.replace(src.with_name(src.name.replace('-stills_','_')))
def titleimg(entries,file,title,cols=2):
    w=max(im.width for _,im in entries)+16
    h=max(im.height for _,im in entries)+43
    sheet=Image.new('RGB',(w*cols,48+((len(entries)+cols-1)//cols)*h),'#f5f5f5');d=ImageDraw.Draw(sheet)
    d.text((8,10),title,font=font,fill='black')
    for i,(name,im) in enumerate(entries):
        x=i%cols*w+8;y=48+i//cols*h
        d.text((x,y),name,font=font,fill='black')
        sheet.paste(im,(x,y+30))
    sheet.save(p/file)
parts=[]; maps=[]
for period in ['day','year']:
    for phase in ['before','after']:
        im=Image.open(p/f'{phase}_android_dark_period_{period}.png').convert('RGB')
        w,h=im.size
        # Locate the label rows in the native screenshot. Preserve physical screenshot pixels.
        group=(w-4*137)//2 - (11 if phase=='before' else 0)
        ys=[y for y in range(h-500,h-40) if sum(min(im.getpixel((x,y)))>228 for x in range(385,695))>3]
        assert ys
        cy=(min(ys)+max(ys))//2
        edge=group if period=='day' else w-group
        crop=im.crop((edge-9 if period=='day' else edge-83,cy-77,edge+83 if period=='day' else edge+9,cy+77))
        enlarged=crop.resize((crop.width*4,crop.height*4),Image.Resampling.NEAREST)
        enlarged.save(p/f'{phase}_android_period_{period}_crop.png')
        row=im.crop((0,cy-90,w,cy+90))
        parts.append((phase.capitalize()+'   '+period.capitalize(),ImageOps.contain(row,(635,140))))
for mode,label in [('dark_map_locate','Map, dark'),('map_locate_denied','Location denied'),('light_map_locate','Map, light')]:
    for phase in ['before','after']:
        im=Image.open(p/f'{phase}_android_{mode}.png').convert('RGB');w,h=im.size
        maps.append((phase.capitalize()+'   '+label,ImageOps.contain(im.crop((0,h-650,w,h)),(635,382))))
titleimg(parts,'comparison_android_period.png','Android period selector')
titleimg(maps,'comparison_android_map.png','Android map controls')
for theme in ['dark','light']:
    a,b=[Image.open(p/f'{ph}_android_{theme}_period_day.png').convert('RGB') for ph in ['before','after']]
    region=(12,350,a.width-12,a.height-420)
    print(theme,'grid interior difference',ImageChops.difference(a.crop(region),b.crop(region)).getbbox())
