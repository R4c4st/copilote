//! Remplace le module d'origine : la bibliothèque native ne va jamais sur le réseau.
//! Les fichiers sont téléchargés et vérifiés côté Kotlin (`Modele`).

use anyhow::{Result, bail};
use std::path::PathBuf;

pub fn download_if_necessary(chemin: &str) -> Result<PathBuf> {
    if chemin.contains("://") {
        bail!("fichier local attendu : {chemin}")
    }
    Ok(PathBuf::from(chemin))
}
