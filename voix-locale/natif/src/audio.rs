//! Remplace le module d'origine : il ne sert qu'au clonage de voix, absent ici.

use anyhow::{Result, bail};
use std::path::Path;

pub fn audio_read(_chemin: &Path) -> Result<(Vec<f32>, u32)> {
    bail!("le clonage de voix n'est pas pris en charge")
}

pub fn end_on_pause(audio: &[f32], _frequence: usize) -> Vec<f32> {
    audio.to_vec()
}
