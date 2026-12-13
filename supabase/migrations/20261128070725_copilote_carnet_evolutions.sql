-- migration recopiée depuis la base (appliquée le 28/11/2026), versionnée le 13/12/2026
create table if not exists public.copilote_evolutions (
  id bigint generated always as identity primary key,
  cree timestamptz not null default now(),
  demande text not null check (char_length(demande) between 5 and 600),
  contexte text check (contexte is null or char_length(contexte) <= 600),
  statut text not null default 'nouveau' check (statut in ('nouveau', 'prevu', 'fait', 'abandonne')),
  note_claude text check (note_claude is null or char_length(note_claude) <= 600)
);
alter table public.copilote_evolutions enable row level security;
comment on table public.copilote_evolutions is 'Nestor : carnet d''évolutions (ce qu''il ne sait pas encore faire), écrit par l''appli via copilote-web, lu par Claude en session de dev ; lisible du seul serveur';
