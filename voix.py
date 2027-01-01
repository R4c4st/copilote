from supertonic import TTS
import soundfile as sf, numpy as np, time, inspect
print(inspect.signature(TTS.__init__), inspect.signature(TTS.synthesize))
t=TTS(auto_download=True)
P="Bonjour, c'est Alma. C'est noté : golf avec Yann, demain à quatorze heures. Tu veux que je te prévienne avant de partir ?"
for v in ["F1","F2","F3","F4","F5","M1","M2","M3","M4","M5"]:
    s=t.get_voice_style(voice_name=v); d=time.time(); w,du=t.synthesize(P,voice_style=s,lang="fr"); d=time.time()-d
    w=np.asarray(w).squeeze(); f=getattr(t,"sample_rate",44100); sf.write(v+".wav",w,f); print(v,"duree",round(len(w)/f,1),"s, calcul",round(d,2),"s, taux",f)
