# Voix — audit avant livraison (2026-12-30)

Conformément aux règles permanentes d'Illyes : cohérence visuelle, responsive, accessibilité, espacements, typographie, états interactifs, régressions.

## Cohérence visuelle / espacements / typographie
- Design system documenté avant le code (`DESIGN_SYSTEM.md`) : tokens couleur clair/sombre, échelle d'espacement unique base 8 dp (subdivisions 4), grille 4 colonnes mobile (8/12 sur écrans larges via marges et contenu fluide), rayons 8/16/28, typographie M3 en sp (respecte la taille système).
- Vérification automatique du layout : aucun espacement codé en dur hors tokens (seuls des `0dp` de pondération).
- Composants réutilisés : chips de langue, boutons d'action 48 dp, bouton d'enregistrement pilule 64 dp, carte de transcription.

## Accessibilité (WCAG AA)
Contrastes mesurés (script) : texte clair 15,84:1 · secondaire 8,90:1 · blanc/primary 6,39:1 · blanc/error 6,54:1 · chip sélectionnée 12,57:1 · sombre texte 15,32:1 · secondaire 11,32:1 · onPrimary/primary 7,50:1 · onError/error 7,66:1. Tous ≥ 4,5:1.
- Cibles tactiles ≥ 48 dp partout ; bouton principal 64 dp.
- TalkBack : descriptions sur chips, bouton dicter/arrêter, niveau micro ; statut en `accessibilityLiveRegion` ; l'enregistrement est signalé par texte + minuteur + couleur (jamais la couleur seule).
- Texte redimensionnable (sp), thème sombre automatique.

## États interactifs
Repos / pressé / désactivé définis pour le bouton principal ; chips sélectionnée avec coche + description ; téléchargement avec progression % et état d'erreur ; permission micro refusée expliquée ; modèle en chargement, aucune parole détectée, historique vide : chaque état a un message clair.

## Régressions / fonctionnel
- Moteur testé sur hôte avec les vrais modèles embarqués et de la parole synthétisée :
  - FR : « Bonjour, ceci est un test de dictée locale en français. Texte doit apparaître sans connexion Internet. » (1 mot perdu : « Le »)
  - EN : « Hello, this is a test of local dictation in English. The text should appear without an internet connection. » (exact)
- APK vérifié : signature v2/v3 valide, zipalign OK, package `com.illyes.voix`, minSdk 26, targetSdk 35, arm64-v8a, permissions limitées à RECORD_AUDIO + INTERNET (packs uniquement).
- Assets embarqués vérifiés dans l'APK : fr-de (32,3 Mo), en-ru-uk (33,4 Mo), VAD, tinypar, catalogue, licence Apache-2.0.
- URL de téléchargement d'un pack vérifiée en HEAD : HTTP 200, taille conforme au catalogue (32 201 841 octets). Taille et SHA-256 (quand connu) vérifiés avant installation du pack.
- Catalogue : 37 packs, français et anglais intégrés (allemand, russe et ukrainien aussi présents via leurs packs), 35 packs téléchargeables/supprimables.

## Limites connues
- Pas d'émulateur dans la VM : l'interface n'a pas été capturée en image ; audit visuel fait sur les tokens, le layout et les contrastes mesurés. À confirmer sur le POCO F6.
- arm64 uniquement (le POCO F6 est arm64).
- Signature avec une clé locale conservée dans `android/build/` : garder ce fichier pour pouvoir mettre à jour l'app sans la désinstaller.
- Transcription de fichiers audio : pas dans cette v1 (dictée micro + historique + packs).

## v1.1 — transcription de fichiers (2026-12-30)
- Bouton « Fichier » (48 dp, description TalkBack), sélecteur système audio/vidéo, progression en %, bouton principal transformé en « Annuler » pendant la transcription, texte ajouté à la suite avec séparation de paragraphe, sauvegarde historique, erreurs explicites (pas de piste audio, format illisible).
- Décodage MediaExtractor/MediaCodec (mp3, m4a, wav, ogg, mp4… selon les codecs du téléphone), mixage mono, rééchantillonnage 16 kHz en flux (mémoire bornée, les longs fichiers ne sont pas chargés en RAM).
- Tests : API fichier TinyASR sur hôte avec le modèle français embarqué — transcription complète et ponctuée ; rééchantillonneur vérifié 48 kHz→16 kHz et 44,1 kHz→16 kHz (16 000 échantillons/s exacts) ; APK v1.1 (versionCode 2) signé v2/v3, 14 fonctions JNI exportées.
- Limite : décodage Android non testable sans émulateur ; à valider sur le POCO F6 avec un vrai fichier.

## v1.2 — correctif crash + équivalents TinyDictate (2026-12-30)
- **Crash au clic sur « Dicter » (signalé par Illyes sur POCO F6)** : `libvoix.so` dépendait de `libc++_shared.so`, absente de l'APK → échec de chargement natif au premier usage du moteur. Corrigé par liaison statique (`-static-libstdc++`) ; vérifié : DT_NEEDED ne contient plus que des bibliothèques système. Chargement du moteur aussi testé dès l'ouverture avec message d'erreur au lieu d'un crash, et erreurs natives attrapées (`Throwable`) dans les tâches de fond.
- Équivalents Android des fonctionnalités TinyDictate (macOS) : bulle flottante maintenir-pour-dicter (équivalent touche Option), insertion au curseur via accessibilité avec repli presse-papiers, vocabulaire personnel en indices de reconnaissance (context biasing TinyASR, 32 termes), sons début/fin, guide de première utilisation, copier la dernière transcription, historique, choix de langue + packs.
- Non repris : moteur Apple Speech (macOS uniquement), apprentissage automatique des corrections et hooks d'agents de code (spécifiques macOS/terminal), mises à jour automatiques.

## v1.3 — Play Protect (2026-12-30)
- Play Protect a bloqué l'installation de la v1.2 sur le POCO F6 (« Appli bloquée pour protéger votre appareil ») : les apps installées hors Play Store qui déclarent un service d'accessibilité sont bloquées sans option d'installation.
- Correctif : service d'accessibilité retiré entièrement. L'insertion au curseur passe par un **clavier Voix** (InputMethodService, maintenir-pour-dicter, commitText) ; la bulle copie dans le presse-papiers. Appui long sur « Bulle » → réglages clavier.

## v2.0 — refonte visuelle complète (2026-12-30)
- Déclencheur : Illyes, après test v1.3 fonctionnelle : « l'application est vraiment moche, tout est moche, y a rien à sauver ». Swarm de 3 spécialistes (direction design, technique Android native, motion/accessibilité), rapports dans swarm/.
- Diagnostic partagé : tokens corrects mais jamais branchés sur le rendu Android — boutons système par défaut, zéro icône, zéro élévation, aucun ripple sur l'action principale, ProgressBar invisible, emoji comme icônes.
- Refonte : palette indigo→violet, header logo dégradé + boutons icône circulaires, badge « 100 % local », chips pilules dégradées, carte transcription rayon 24 élevée avec copier/effacer en en-tête, waveform custom 28 barres RMS, bouton micro circulaire 88dp dégradé avec pulse et feedback presse, actions icône+label en pastilles, 13 icônes vectorielles maison, ripples masqués, thème complet (dialogues rayon 24, inputs, boutons), clavier et bulle assortis, icône d'app dégradée.
- Audit : contrastes mesurés AA clair+sombre (texte 16,6/17,4:1, blanc sur dégradé 6,3/5,7:1, rouge 4,8:1), cibles ≥48dp, descriptions TalkBack préservées, reduced-motion respecté, aucune fonctionnalité retirée, APK signé v2/v3.
- Limite : rendu non capturable sans émulateur ; validation visuelle par Illyes sur POCO F6.

## v3.0 — skills UI/UX GitHub + corrections captures (2026-12-30)
- Illyes a rejeté la v2.0 sur captures : bords haut/bas dégueulasses (contenu sous la barre de statut et la navigation), menus moches, icône micro décentrée en haut du cercle, noms de packs bruts/RTL cassé dans le dialogue Langues.
- Skills cherchés sur GitHub, audités puis installés à sa demande : **ui-ux-pro-max** (nextlevelbuilder, MIT, base design locale + pro-rules safe areas) et **frontend-design** (anthropics/skills, Apache-2.0, anti-défauts génériques). Audit : scripts stdlib locaux, aucun réseau/secret.
- Leçon frontend-design appliquée : le dégradé violet + cartes SaaS + eyebrows en capitales = signature IA générique. V3 : papier chaud, encre vert-noir, vermillon unique, aucun dégradé, page ouverte sans carte, waveform en héros, dock encre en bas avec micro centré.
- Corrections concrètes : safe-area insets (statut/navigation), micro en ImageButton centré, noms de langues complétés (km, fa…), packs tronqués à 3 noms + variantes, texte LTR forcé dans les menus, boutons de dialogue en casse normale, waveform visible au repos.
