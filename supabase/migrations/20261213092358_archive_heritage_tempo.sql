-- Héritage de Tempo que Nestor n'utilise plus : mis de côté (non supprimé) avant suppression définitive.
-- tempo_rate, tempo_voice_keys, tempo_voice_usage et la fonction tempo_hit servent encore à Nestor : ils restent.
create schema if not exists archive_tempo;
revoke all on schema archive_tempo from public, anon, authenticated;
comment on schema archive_tempo is 'Tables de Tempo non utilisées par Nestor, mises de côté le 13/12/2026 avant suppression définitive';
alter table public.tempo_config set schema archive_tempo;
alter table public.tempo_inbox set schema archive_tempo;
alter table public.tempo_inbox_keys set schema archive_tempo;
alter table public.tempo_push_subs set schema archive_tempo;
alter table public.tempo_reminders set schema archive_tempo;
alter table public.tempo_transfer set schema archive_tempo;
