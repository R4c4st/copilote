set -x
git clone -q --depth 1 https://github.com/gradium-ai/xn-ptts /tmp/xn 2>&1 | tail -2
cat /tmp/xn/README.md | head -260
ls /tmp/xn /tmp/xn/*/ | head -80; head -20 /tmp/xn/LICENSE*
for r in phonon-40m-fr phonon-40m-multilingual; do curl -sL https://huggingface.co/api/models/gradium/$r | python3 -c "
import sys,json
d=json.load(sys.stdin); print(d.get('id'),d.get('sha'),d.get('gated'),d.get('cardData')); print([s['rfilename'] for s in d.get('siblings',[])])"; curl -sL https://huggingface.co/gradium/$r/raw/main/README.md | head -150; done
pip download -q --no-deps pocket-tts -d /tmp/p; python3 - <<'P'
import zipfile,glob
z=zipfile.ZipFile(glob.glob('/tmp/p/*.whl')[0]); print([n for n in z.namelist() if 'config' in n or 'yaml' in n][:60])
P
