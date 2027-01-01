//! Le `tokenizer.json` de Kyutai, lu par la même bibliothèque `tokenizers` que la référence
//! (le module d'origine sait aussi lire SentencePiece, inutile ici).

use anyhow::{Result, anyhow, bail};
use std::path::Path;
use std::sync::Arc;

pub struct Tokenizer(tokenizers::Tokenizer);

impl Tokenizer {
    pub fn load(n_bins: usize, chemin: &str, _genre: &str) -> Result<Self> {
        let t = tokenizers::Tokenizer::from_file(Path::new(chemin)).map_err(|e| anyhow!("{e}"))?;
        let taille = t.get_vocab_size(true);
        if taille != n_bins {
            bail!("vocabulaire de {taille} jetons, {n_bins} attendus")
        }
        Ok(Self(t))
    }

    pub fn encode(&self, texte: &str) -> Result<Vec<u32>> {
        let e = self.0.encode(texte, true).map_err(|e| anyhow!("{e}"))?;
        Ok(e.get_ids().to_vec())
    }

    pub fn decode(&self, jetons: &[u32]) -> Result<String> {
        self.0.decode(jetons, true).map_err(|e| anyhow!("{e}"))
    }
}

pub struct SharedTokenizer(pub Arc<Tokenizer>);

impl ptts::Tokenizer for SharedTokenizer {
    fn encode(&self, texte: &str) -> xn::Result<Vec<u32>> {
        self.0.encode(texte).map_err(|e| xn::Error::msg(format!("{e:#}")))
    }

    fn decode(&self, jetons: &[u32]) -> xn::Result<String> {
        self.0.decode(jetons).map_err(|e| xn::Error::msg(format!("{e:#}")))
    }
}
