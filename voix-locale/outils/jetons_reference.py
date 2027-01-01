"""Ce que la référence fait des 30 phrases : jetons, puis morceaux préparés. Une ligne par phrase."""
import sys
import tokenizers
from pocket_tts.models.text_chunking import prepare_text_prompt, split_into_best_sentences
from pocket_tts.utils.config import CONFIGS_DIR, load_config

config = load_config(CONFIGS_DIR / "french.yaml")
jetons = tokenizers.Tokenizer.from_file(sys.argv[2])


class Jetons:
    """L'interface qu'attend le découpage de la référence."""

    def __call__(self, texte):
        import torch
        return torch.tensor(jetons.encode(texte).ids)[None, :]

    def decode(self, ids):
        return jetons.decode(ids)


options = dict(
    remove_semicolons=config.remove_semicolons,
    append_terminal_punctuation=config.append_terminal_punctuation,
    capitalize_first_letter=config.capitalize_first_letter,
    replace_characters=config.replace_characters,
)
with open(sys.argv[3], "w", encoding="utf-8") as sortie:
    for phrase in open(sys.argv[1], encoding="utf-8").read().splitlines():
        morceaux = [
            prepare_text_prompt(m, config.pad_with_spaces_for_short_inputs, **options)[0]
            for m in split_into_best_sentences(Jetons(), phrase, 50, config.pad_with_spaces_for_short_inputs, **options)
        ]
        ids = ",".join(map(str, jetons.encode(phrase).ids))
        sortie.write("\t".join([phrase, ids, "¦".join(morceaux)]) + "\n")
