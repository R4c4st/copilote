//! Pont JNI entre `fr.rc4st.voix.Natif` et le port Rust de Pocket TTS publié par Kyutai.
//! Les modules du modèle sont ceux d'origine, pris tels quels dans `amont/`.

#![allow(dead_code)]

#[path = "../amont/rust/src/config.rs"]
mod config;
#[path = "../amont/rust/src/defaults.rs"]
mod defaults;
#[path = "../amont/rust/src/model.rs"]
mod model;
#[path = "../amont/rust/src/rng.rs"]
mod rng;
#[path = "../amont/rust/src/text.rs"]
mod text;
#[path = "../amont/rust/src/weights.rs"]
mod weights;

mod audio;
mod download;
mod tokenizer;

use anyhow::{Result, anyhow};
use config::{Config, Origin};
use jni::JNIEnv;
use jni::objects::{JClass, JObject, JObjectArray, JString, JValue};
use jni::sys::{jboolean, jfloat, jint, jintArray, jlong, jobjectArray};
use model::{LoadOptions, TtsModel, VoiceState};
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc::sync_channel;

enum Moteur {
    F32(TtsModel<xn::Unquantized<f32, xn::CpuDevice>>, VoiceState<xn::Unquantized<f32, xn::CpuDevice>>),
    Int8(TtsModel<xn::quantized::Q80F32>, VoiceState<xn::quantized::Q80F32>),
}

struct Poignee {
    moteur: Moteur,
    arret: AtomicBool,
}

fn configuration() -> Result<Config> {
    let (config, _) = Config::load(Some("french"), None)?;
    Ok(config)
}

fn charger_en<Q: model::CpuBackend>(config: Config, voix: &str, temperature: f32) -> Result<(TtsModel<Q>, VoiceState<Q>)> {
    let modele = {
        let options = LoadOptions { temperature: Some(temperature), ..Default::default() };
        TtsModel::<Q>::load(config, Origin::Language("french".into()), &options)?
    };
    let etat = modele.get_state_for_audio_prompt(voix, false)?;
    Ok((modele, etat))
}

fn charger(poids: &str, jetons: &str, voix: &str, int8: bool, temperature: f32) -> Result<Poignee> {
    let mut config = configuration()?;
    config.weights_path = Some(poids.to_string());
    config.weights_path_without_voice_cloning = None;
    config.flow_lm.lookup_table.tokenizer_path = jetons.to_string();
    let moteur = if int8 {
        let (m, v) = charger_en(config, voix, temperature)?;
        Moteur::Int8(m, v)
    } else {
        let (m, v) = charger_en(config, voix, temperature)?;
        Moteur::F32(m, v)
    };
    Ok(Poignee { moteur, arret: AtomicBool::new(false) })
}

/// Génère `texte` et passe chaque morceau à `recevoir`, qui rend `false` pour arrêter.
fn dire(p: &Poignee, texte: &str, recevoir: &mut dyn FnMut(Vec<f32>) -> Result<bool>) -> Result<()> {
    let (envoi, reception) = sync_channel::<Vec<f32>>(64);
    std::thread::scope(|s| {
        // Le calcul se fait à côté : les morceaux sont remis sur le fil appelant, connu de Java.
        let calcul = s.spawn(move || {
            let mut sur_morceau = |pcm: &[f32]| {
                if envoi.send(pcm.to_vec()).is_err() {
                    p.arret.store(true, Ordering::Relaxed);
                }
                Ok(())
            };
            let max = defaults::MAX_TOKEN_PER_CHUNK;
            match &p.moteur {
                Moteur::F32(m, v) => m.generate_audio_stream(v, texte, max, None, &p.arret, &mut sur_morceau),
                Moteur::Int8(m, v) => m.generate_audio_stream(v, texte, max, None, &p.arret, &mut sur_morceau),
            }
        });
        let mut erreur = None;
        for morceau in reception.iter() {
            if p.arret.load(Ordering::Relaxed) {
                break;
            }
            match recevoir(morceau) {
                Ok(true) => {}
                Ok(false) => break,
                Err(e) => {
                    erreur = Some(e);
                    break;
                }
            }
        }
        p.arret.store(true, Ordering::Relaxed);
        drop(reception);
        let calcule = calcul.join().map_err(|_| anyhow!("le calcul a échoué"))?;
        match erreur {
            Some(e) => Err(e),
            None => calcule,
        }
    })
}

/// Exécute `acte` ; une erreur ou une panique devient une `IllegalStateException` Java.
fn garde<T>(env: &mut JNIEnv, defaut: T, acte: impl FnOnce(&mut JNIEnv) -> Result<T>) -> T {
    let message = match catch_unwind(AssertUnwindSafe(|| acte(env))) {
        Ok(Ok(v)) => return v,
        Ok(Err(e)) => format!("{e:#}"),
        Err(_) => "erreur interne de la voix".to_string(),
    };
    // Une exception Java déjà levée (par le rappel) est laissée telle quelle.
    if !env.exception_check().unwrap_or(false) {
        let _ = env.throw_new("java/lang/IllegalStateException", message);
    }
    defaut
}

fn chaine(env: &mut JNIEnv, s: &JString) -> Result<String> {
    Ok(env.get_string(s)?.into())
}

/// # Safety
/// `p` vient de `charger` et n'a pas été fermée (garanti par `MoteurVoix`).
unsafe fn poignee<'a>(p: jlong) -> &'a Poignee {
    unsafe { &*(p as *const Poignee) }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_fr_rc4st_voix_Natif_charger(
    mut env: JNIEnv,
    _: JClass,
    poids: JString,
    jetons: JString,
    voix: JString,
    int8: jboolean,
    fils: jint,
    temperature: jfloat,
) -> jlong {
    garde(&mut env, 0, |env| {
        // Sans effet après le premier chargement : le groupe de fils est fixé une fois.
        xn::set_num_threads(fils.max(1) as usize);
        let p = charger(&chaine(env, &poids)?, &chaine(env, &jetons)?, &chaine(env, &voix)?, int8 != 0, temperature)?;
        Ok(Box::into_raw(Box::new(p)) as jlong)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_fr_rc4st_voix_Natif_dire(
    mut env: JNIEnv,
    _: JClass,
    p: jlong,
    texte: JString,
    rappel: JObject,
) {
    garde(&mut env, (), |env| {
        let p = unsafe { poignee(p) };
        let texte = chaine(env, &texte)?;
        dire(p, &texte, &mut |pcm| {
            let tableau = env.new_float_array(pcm.len() as i32)?;
            env.set_float_array_region(&tableau, 0, &pcm)?;
            let suite = env.call_method(&rappel, "morceau", "([F)Z", &[JValue::Object(&tableau)])?.z()?;
            env.delete_local_ref(tableau)?;
            Ok(suite)
        })
    })
}

/// Remet le drapeau d'arrêt à zéro avant une nouvelle phrase, ou le lève.
#[unsafe(no_mangle)]
pub extern "system" fn Java_fr_rc4st_voix_Natif_arret(_: JNIEnv, _: JClass, p: jlong, arret: jboolean) {
    unsafe { poignee(p) }.arret.store(arret != 0, Ordering::Relaxed);
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_fr_rc4st_voix_Natif_fermer(_: JNIEnv, _: JClass, p: jlong) {
    drop(unsafe { Box::from_raw(p as *mut Poignee) });
}

/// Les jetons de `texte` (sans préparation), pour les tests.
#[unsafe(no_mangle)]
pub extern "system" fn Java_fr_rc4st_voix_Natif_jetons(
    mut env: JNIEnv,
    _: JClass,
    chemin: JString,
    texte: JString,
) -> jintArray {
    garde(&mut env, std::ptr::null_mut(), |env| {
        let t = tokenizer::Tokenizer::load(4000, &chaine(env, &chemin)?, "tokenizers")?;
        let ids: Vec<i32> = t.encode(&chaine(env, &texte)?)?.iter().map(|&i| i as i32).collect();
        let tableau = env.new_int_array(ids.len() as i32)?;
        env.set_int_array_region(&tableau, 0, &ids)?;
        Ok(tableau.into_raw())
    })
}

/// Les textes que le modèle dira, préparés et découpés comme la référence.
#[unsafe(no_mangle)]
pub extern "system" fn Java_fr_rc4st_voix_Natif_morceaux(
    mut env: JNIEnv,
    _: JClass,
    chemin: JString,
    texte: JString,
) -> jobjectArray {
    garde(&mut env, std::ptr::null_mut(), |env| {
        let t = tokenizer::Tokenizer::load(4000, &chaine(env, &chemin)?, "tokenizers")?;
        let options = text::TextOptions::from_config(&configuration()?);
        let texte = chaine(env, &texte)?;
        let mut morceaux = Vec::new();
        for m in text::split_into_best_sentences(&t, &texte, defaults::MAX_TOKEN_PER_CHUNK, &options)? {
            morceaux.push(text::prepare_text_prompt(&m, &options)?.0);
        }
        let tableau: JObjectArray =
            env.new_object_array(morceaux.len() as i32, "java/lang/String", JObject::null())?;
        for (i, m) in morceaux.iter().enumerate() {
            let s = env.new_string(m)?;
            env.set_object_array_element(&tableau, i as i32, s)?;
        }
        Ok(tableau.into_raw())
    })
}
