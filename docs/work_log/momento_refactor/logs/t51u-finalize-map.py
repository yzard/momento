from pathlib import Path
from PIL import Image
import shutil
p=Path('/home/zyin/dev/momento/docs/work_log/momento_refactor/period_locate')
arch=p.parent/'logs'/'t51u-map-fixture'
for phase in ('before','after'):
    for which in ['dark_map_locate','light_map_locate','map_locate_denied']:
        source=p/(phase+'-marker_android_'+which+'.png')
        with Image.open(source) as image:
            image.verify()
for phase in ('before','after'):
    for which in ['dark_map_locate','light_map_locate','map_locate_denied']:
        tag='android_'+which
        original=p/(phase+'_'+tag+'.png')
        original.rename(p/(phase+'_'+tag+'_world.png'))
        (p/(phase+'-marker_'+tag+'.png')).rename(original)
    for src in p.glob(phase+'-marker_*'):
        src.rename(arch/src.name)
