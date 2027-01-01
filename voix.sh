pip install -q uv > /dev/null 2>&1
uv venv -q -p 3.12 /tmp/e; . /tmp/e/bin/activate
uv pip install -q torch --index-url https://download.pytorch.org/whl/cpu 2>&1 | tail -2
uv pip install -q pocket-tts soundfile numpy pyyaml 'tokenizers<0.23' pip 2>&1 | tail -2
uv pip install -q kokoro 2>&1 | tail -3
uv pip list 2>/dev/null | grep -i 'tokenizers\|pocket\|kokoro'
sudo apt-get install -yq ffmpeg espeak-ng > /dev/null 2>&1
python - <<'P'
import inspect,time,traceback,glob,os
import numpy as np, soundfile as sf, yaml, pocket_tts
from pocket_tts import TTSModel
d=os.path.dirname(pocket_tts.__file__)

print(inspect.signature(TTSModel.load_model))
P="Bonsoir, c'est Alma. C'est noté : golf avec Camille, demain à quatorze heures. Tu veux que je te prévienne avant de partir ?"
def essai(m,voix,nom):
    try:
        s=m.get_state_for_audio_prompt(voix); t=time.time(); w=m.generate_audio(s,P).numpy(); t=time.time()-t
        sf.write(nom+'.wav',w,m.sample_rate); print('OK',nom,round(len(w)/m.sample_rate,1),'s en',round(t,1))
    except Exception as e: print('KO',nom,type(e).__name__,str(e)[:300])
H='hf://kyutai/tts-voices/'
for lg in('french_24l','french'):
    try: m=TTSModel.load_model(language=lg)
    except Exception as e: print('KO modele',lg,str(e)[:300]); traceback.print_exc(); continue
    essai(m,'estelle',f'estelle-{lg}')
    if lg=='french_24l':
        for v in('cosette','fantine','eponine','azelma','anna','vera','alba'): essai(m,v,f'{v}-{lg}')
        essai(m,H+'unmute-prod-website/developpeuse-3.wav','dev-'+lg)
try:
    from kokoro import KPipeline
    p=KPipeline(lang_code='f'); a=np.concatenate([np.asarray(x[2]) for x in p(P,voice='ff_siwis')]); sf.write('siwis-kokoro.wav',a,24000); print('OK siwis')
except Exception as e: print('KO kokoro',str(e)[:300])
P
for f in *.wav; do ffmpeg -v error -y -i "$f" -af loudnorm=I=-18 -ar 44100 -b:a 160k "${f%.wav}.mp3"; rm "$f"; done
curl -sL 'https://huggingface.co/api/models/kyutai/pocket-tts-without-voice-cloning' | python3 -c "import sys,json;d=json.load(sys.stdin);print(d.get('gated'),d.get('cardData',{}).get('license'),[s['rfilename'] for s in d.get('siblings',[]) if 'fr' in s['rfilename'] or 'estelle' in s['rfilename']])"
