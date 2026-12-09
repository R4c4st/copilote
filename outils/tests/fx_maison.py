# données fictives pour la maquette (aucune donnée réelle)
import json, time, random
random.seed(7)
def jour(d=0): return time.strftime("%Y-%m-%d", time.localtime(time.time()+86400*d))
T=jour(0); now=int(time.time()*1000)
rid=lambda: "%08x-%04x" % (random.getrandbits(32), random.getrandbits(16))
H=time.localtime().tm_hour
pro=[
 {"id":rid(),"title":"Réunion d'agence","cat":"rdv","u":2,"due":T,"time":"14:00","done":False},
 {"id":rid(),"title":"Envoyer le devis de la barrière","cat":"pro","u":3,"due":T,"time":"16:30","done":False},
 {"id":rid(),"title":"Commander les badges","cat":"pro","u":2,"due":T,"done":False},
 {"id":rid(),"title":"Relancer le client pour le PV","cat":"pro","u":2,"due":jour(1),"time":"09:30","done":False},
 {"id":rid(),"title":"Préparer la visite technique","cat":"pro","u":1,"due":jour(3),"done":False},
]+[{"id":rid(),"title":"Tâche faite","cat":"pro","u":random.choice([2,2,3]),"due":jour(-1),"done":True,"doneAt":now-i*3*3600*1000} for i in range(26)]
perso=[
 {"id":rid(),"title":"Rappeler ma sœur","cat":"perso","u":2,"due":T,"time":"18:30","done":False},
 {"id":rid(),"title":"Prendre rendez-vous chez le garagiste","cat":"perso","u":2,"done":False},
 {"id":rid(),"title":"Anniversaire de ma fille","cat":"perso","u":2,"due":jour(2),"done":False},
]+[{"id":rid(),"title":"Fait perso","cat":"perso","u":2,"due":jour(-1),"done":True,"doneAt":now-i*4*3600*1000} for i in range(18)]
met={"at":now,"pk":"0","d":{"time":[jour(0),jour(1),jour(2)],"temperature_2m_min":[1,2,0],"temperature_2m_max":[6,7,5],"precipitation_probability_max":[60,20,10],"weather_code":[61,3,0]},
     "h":{"time":[T+"T%02d:00"%h for h in range(24)],"temperature_2m":[3]*24,"precipitation_probability":[50]*24,"wind_speed_10m":[10]*24}}
def init(maison=True, extra=""):
    j=json.dumps
    s="localStorage.setItem('zap_state', %s); localStorage.setItem('zap_state_perso', %s); localStorage.setItem('zap_space','\"perso\"'); localStorage.setItem('tempo_ritcfg', JSON.stringify({on:false})); localStorage.setItem('copilote_meteo', %s);" % (j(j({"items":pro,"doneDays":[]})), j(j({"items":perso,"doneDays":[]})), j(j(met)))
    if maison: s+="localStorage.setItem('copilote_maison','\"on\"');"
    return s+extra
