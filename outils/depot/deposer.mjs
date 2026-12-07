#!/usr/bin/env node
// Dépôt d'une synthèse pour Nestor : chiffre avec la clé publique du téléphone et écrit la requête SQL d'insertion.
// Usage : node deposer.mjs <cle.jwk.json> <synthese.json> [--rev N]
// synthese.json : { "subject": "golf-fly18", "sujet", "statut", "date", "espace", "resume", "resultat", "suite", "liens": [] }
// Sans --rev ni "rev" dans le fichier : la minute courante (toujours croissante, aucune mémoire à tenir).
import { readFileSync } from 'node:fs';
import { seal, loadPublicKey } from './encrypt.mjs';

const [cle, fic, ...rest] = process.argv.slice(2);
if (!cle || !fic) { console.error('usage: deposer.mjs <cle.jwk.json> <synthese.json> [--rev N]'); process.exit(2); }
const rec = JSON.parse(readFileSync(fic, 'utf8'));
const i = rest.indexOf('--rev');
if (i >= 0) rec.rev = Number(rest[i + 1]);
if (rec.rev == null) rec.rev = Math.floor(Date.now() / 60000);
if (!/^[A-Za-z0-9._-]{1,80}$/.test(rec.subject || '')) { console.error('subject : lettres, chiffres, . _ - (80 au plus)'); process.exit(2); }
const env = seal(rec, loadPublicKey(readFileSync(cle, 'utf8')));
const q = (s) => "'" + String(s).replace(/'/g, "''") + "'";
process.stdout.write(`insert into public.copilote_depot (id, kid, subject, rev, env) values (${q(env.id)}, ${q(env.kid)}, ${q(env.subject)}, ${env.rev}, ${q(JSON.stringify(env))});\n`);
