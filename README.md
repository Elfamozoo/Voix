# Voix

Une application Android de dictée 100 % locale, propulsée par [TinyASR](https://github.com/dkaraush/tinyasr). Appuie sur le micro, parle, relâche — le texte apparaît. **Aucun compte, aucun cloud, l'audio ne quitte jamais le téléphone.**

![Voix](media/screenshot.png)

🎬 [Vidéo de présentation](media/voix-pub.mp4) (18 s)

## Installer (télécharger)

Fonctionne sur **Android 8.0+ (arm64)** — testé sur POCO F6.

1. Va sur la page **Releases** et télécharge le dernier **`Voix-<version>.apk`**.
2. Ouvre le fichier sur ton téléphone et autorise l'installation depuis cette source si Android le demande.
3. Au premier lancement, l'app prépare les modèles intégrés (quelques secondes), puis autorise le micro au premier appui sur « Dicter ».

> L'APK est signé avec une clé locale et n'est pas sur le Play Store : Android peut afficher un avertissement « application inconnue », c'est normal pour une installation directe. Choisis « Plus de détails » → « Installer quand même ».

## Fonctionnalités

- **Français et anglais intégrés**, hors ligne dès l'installation (allemand, russe et ukrainien aussi présents via leurs packs).
- **35 autres packs de langues téléchargeables** dans l'app, supprimables pour libérer l'espace — l'APK de base reste léger.
- **Dictée en direct** : texte partiel en italique, waveform animée au niveau de la voix, minuteur, ponctuation et paragraphes automatiques.
- **Transcription de fichiers** audio/vidéo (mp3, m4a, mp4…) en local, avec progression et annulation.
- **Clavier Voix** : maintenir pour dicter directement au curseur dans n'importe quelle app.
- **Bulle flottante** : maintenir pour dicter par-dessus les autres apps, texte copié dans le presse-papiers.
- **Vocabulaire personnel** : tes termes (noms, jargon) en indices de reconnaissance.
- **Historique local** avec recherche, export Markdown, et export **sous-titres SRT** (horodatages par mot) en appui long.
- **Partage entrant** : envoie un audio depuis WhatsApp/Fichiers vers Voix, il est transcrit directement.
- **Widget écran d'accueil** : un appui pour dicter.
- **Commandes de ponctuation** (« point », « virgule », « à la ligne »…) et nettoyage automatique (euh, répétitions, majuscules).
- **Réglages** : thème clair/sombre/système, taille du texte, statistiques locales, vérification des mises à jour GitHub.
- Interface papier/encre/vermillon, thèmes clair et sombre, accessibilité TalkBack, cibles tactiles 48 dp.

## Confidentialité

L'audio est transcrit sur l'appareil par TinyASR. Internet sert **uniquement** à télécharger les packs de langues optionnels. Aucune télémétrie, aucun compte.

## Compiler depuis les sources

Chaîne : JDK 17, Android SDK 35, NDK r27d, Rust (cible `aarch64-linux-android`). Le moteur TinyASR (commit épinglé, Apache-2.0) est compilé en bibliothèque statique, pont JNI dans `android/jni/`. L'APK est assemblé sans Gradle par `android/build.sh` (aapt2 → javac → d8 → zipalign → apksigner).

Les packs de modèles embarqués ne sont pas versionnés : les télécharger depuis le repo TinyASR dans `android/assets/models/` (`fr-de.tzf.gz`, `en-ru-uk.tzf.gz`, `silero_vad.onnx.gz`, `tinypar.tpar.gz`).

## Structure

- `android/` — code source Android natif (Java + JNI), ressources, script de build
- `media/` — vidéo de présentation et capture
- `DESIGN_SYSTEM.md` — design system documenté
- `AUDIT.md` — audits qualité/accessibilité par version

## Licence

Code de l'application : MIT. Moteur et modèles TinyASR : Apache-2.0 (voir `android/assets/TINYASR-LICENSE.txt`).
