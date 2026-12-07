/* Réglages de la page TV de Nestor (brief-tv.html et test-tv.html). À copier avec les pages dans /config/www/nestor/.
   ES5 seulement (navigateur de la TV ancien). Voir LISEZMOI.md. */
window.NESTOR_TV = {
  entite: "sensor.nestor_brief",   // l'entité que le téléphone met à jour
  // Recommandé : laisser vide et se connecter UNE fois à Home Assistant dans le navigateur de la TV avec l'utilisateur « tv ».
  // Sinon, un jeton de l'utilisateur « tv » (non administrateur). ATTENTION : ce fichier est servi SANS mot de passe
  // à tout appareil du réseau local qui connaît l'adresse /local/nestor/nestor-tv-config.js.
  jeton: "",
  tts_moteur: "",                  // ex. "tts.google_translate_fr_fr" : la voix du brief fabriquée par Home Assistant (vide = voix du navigateur si elle existe)
  fond: "",                        // ex. "fond.jpg" (copie d'un fond de Nestor, voir LISEZMOI) ; vide = ciel seul
  points: 60,                      // particules du ciel (baisser à 30 si ça saccade)
  images_par_seconde: 24,
  animation: true,
  rafraichir_s: 60,
  parler_a_l_ouverture: true,
  debug: false
};
