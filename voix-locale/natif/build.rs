//! Embarque la configuration française du paquet, comme le `build.rs` d'origine.

fn main() {
    let dossier = std::path::PathBuf::from(std::env::var("CARGO_MANIFEST_DIR").unwrap());
    let config = dossier.join("amont/pocket_tts/config/french.yaml");
    println!("cargo:rerun-if-changed={}", config.display());
    let sortie = std::path::PathBuf::from(std::env::var("OUT_DIR").unwrap()).join("embedded.rs");
    std::fs::write(
        sortie,
        format!("pub const CONFIGS: &[(&str, &str)] = &[(\"french\", include_str!({config:?}))];\n"),
    )
    .unwrap();
}
