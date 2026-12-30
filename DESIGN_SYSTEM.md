# Voix — Design System

Application Android native de dictée locale (TinyASR). Documenté avant implémentation, conformément aux règles permanentes d'Illyes (`~/memory/topics/ui-ux-design-system.md`).

Phrase produit (skill design-taste) : « On apporte sa voix, on appuie sur un bouton, et on repart avec un texte propre — sans que l'audio quitte le téléphone. »

## Références étudiées

1. **Apple HIG** (prioritaire) : clarté, déférence au contenu, profondeur mesurée ; cibles tactiles ≥ 44 pt ; typographie lisible et hiérarchisée ; feedback immédiat à chaque action ; ne jamais faire deviner l'état du système.
2. **Material Design 3** : composants natifs Android (chips, boutons, bottom sheet, FAB étendu), rôles de couleur tonals, états interactifs (pressed/focused/disabled), navigation simple.
3. **IBM Carbon** : rigueur des tokens, grille 2x, espacements systématiques, accessibilité AA, sobriété fonctionnelle.

Synthèse : la sobriété et la clarté d'Apple, les composants et rôles M3 pour Android, la discipline de tokens de Carbon. Aucun effet décoratif gratuit.

## Tokens

### Espacement (échelle unique, base 8, subdivisions 4)

`space.1=4 · space.2=8 · space.3=12 · space.4=16 · space.5=24 · space.6=32 · space.7=48 · space.8=64` (dp)
Marges d'écran : 16 dp mobile, 24 dp ≥ 600 dp. Gouttières : 16 dp.

### Grille responsive

4 colonnes mobile (< 600 dp), 8 tablette (600–839 dp), 12 desktop/large (≥ 840 dp). Contenu texte max 640 dp centré sur grand écran.

### Couleurs (rôles M3, contraste AA vérifié)

Thème clair :
- primary `#0B57D0` (actions, bouton d'enregistrement au repos) — sur blanc : 5.9:1 ✓
- onPrimary `#FFFFFF`
- primaryContainer `#D3E3FD`, onPrimaryContainer `#041E49`
- surface `#FFFFFF`, surfaceVariant `#F0F4F9`, background `#F8FAFD`
- onSurface `#1B1F24` (15.8:1), onSurfaceVariant `#44474E` (8.9:1)
- outline `#74777F`, outlineVariant `#C4C7C5`
- error/recording `#B3261E` (sur blanc 6.5:1), errorContainer `#F9DEDC`
- success `#146C2E`

Thème sombre :
- primary `#A8C7FA`, onPrimary `#062E6F`
- primaryContainer `#0842A0`, onPrimaryContainer `#D3E3FD`
- surface `#131418`, surfaceVariant `#23262D`, background `#0E0F12`
- onSurface `#E3E6EB` (13.9:1), onSurfaceVariant `#C4C7CE` (10.4:1)
- outline `#8E9099`, error `#F2B8B5`, onError `#601410`

La couleur ne porte jamais seule une information : l'enregistrement est aussi signalé par le libellé « Enregistrement… », le minuteur et l'icône stop.

### Typographie (échelle M3, police système Roboto)

- headlineSmall 24/32 semibold — titre d'écran
- titleMedium 16/24 semibold — en-têtes de section
- bodyLarge 16/24 — transcription (taille minimale du contenu principal)
- bodyMedium 14/20 — texte secondaire
- labelLarge 14/20 semibold — boutons, chips
- labelSmall 12/16 — métadonnées (jamais < 12 sp)
Respecte le réglage de taille de police du système (sp partout).

### Formes et élévation

Rayons : 8 (petits éléments), 16 (cartes), 28 (bottom sheet, bouton principal pilule). Élévation : 0 par défaut, 1 pour la barre d'action, 3 pour la sheet. Pas d'ombres décoratives.

### Cibles tactiles et états

Minimum 48 dp (M3) — au-dessus des 44 pt HIG. Chaque élément interactif définit : repos, pressé (ripple + assombrissement), focalisé (anneau 2 dp primary), désactivé (38 % d'opacité + libellé explicite), chargement (indicateur + texte, jamais un spinner seul).

### Motion

Transitions 200–300 ms, courbes standard M3 (emphasized decelerate). Le niveau audio est une barre qui suit la voix (feedback fonctionnel, pas décoratif). Respecter « réduire les animations » du système : pas d'animation non essentielle.

## Composants

- **LanguageChip** : pilule sélectionnable (Français / English / langue téléchargée), coche quand active, 48 dp de haut.
- **RecordButton** : bouton circulaire 72 dp, micro au repos (primary), stop pendant l'enregistrement (error), libellé texte sous le bouton (« Appuyer pour dicter » / « Appuyer pour arrêter »).
- **TranscriptCard** : surfaceVariant, rayon 16, texte bodyLarge ; le partiel en cours en onSurfaceVariant italique, le final en onSurface.
- **LevelMeter** : barre horizontale 4 dp, remplissage primary→error selon le niveau, avec description d'accessibilité.
- **PackRow** : nom de langue, taille, état (installé / télécharger / progression / supprimer), bouton 48 dp.
- **HistoryItem** : date, langue, aperçu 2 lignes, actions copier/partager/supprimer.

## Architecture des packs (décision d'Illyes, 2026-12-30)

**Français et anglais sont présents de base** dans l'APK (packs fr-de et en-ru-uk embarqués, dictée FR/EN 100 % hors ligne dès l'installation). Tous les autres packs se téléchargent à la demande depuis l'app, avec taille affichée avant téléchargement, progression, reprise et suppression pour libérer l'espace — c'est ce qui évite d'alourdir l'application de base avec les 38 langues (~1,3 Go). Les petits fichiers communs (détection de voix, paragraphes) sont embarqués avec les packs de base.

## Écrans

1. **Dictée** (écran unique principal) : titre, chips de langue, carte de transcription, niveau + minuteur, bouton d'enregistrement, actions copier/partager/fichier/effacer, accès historique et langues. Pendant une transcription de fichier, le bouton principal devient « Annuler » et la barre de niveau affiche la progression.
2. **Langues** (bottom sheet) : packs installés + catalogue téléchargeable avec tailles et progression.
3. **Historique** (bottom sheet ou écran) : dictées sauvegardées localement.

## Accessibilité (WCAG AA + HIG)

- Contrastes ≥ 4.5:1 texte, ≥ 3:1 éléments graphiques.
- TalkBack : libellés sur toutes les icônes, annonce des changements d'état (début/fin d'enregistrement, modèle prêt, téléchargement terminé).
- Ordre de focus logique, aucun piège au clavier/switch access.
- Texte redimensionnable jusqu'à 200 % sans perte de fonction.
- Aucune information portée par la couleur seule.

## Audit avant livraison

Cohérence visuelle (tokens uniquement, aucun espacement hors échelle), responsive 4/8/12 colonnes, accessibilité (contrastes, cibles, TalkBack), typographie, états interactifs complets, régressions fonctionnelles (dictée FR/EN, téléchargement de pack, historique, permissions refusées).

## v2 — refonte visuelle (2026-12-30, swarm design/Android/motion)
Direction « studio de poche, sobre et vivant » : accent indigo→violet (#4F46E5→#7C3AED) réservé au bouton micro, logo et waveform ; fond clair #F6F7FB, texte #111827 ; sombre #0B0F19, primary #A5B4FC ; rouge enregistrement #DC2626. Header logo dégradé + titre 32/700 + boutons icône circulaires + badge « 100 % local ». Carte transcription rayon 24, élévation, sans stroke. Waveform custom 28 barres (RMS, lissage attaque 0.6/relâche 0.25, min 4dp). Bouton micro circulaire 88dp dégradé, anneau pulsant 1200ms (coupé si animations réduites), libellé d'état dessous. Actions icône+label en pastilles. Icônes vectorielles maison trait cohérent, zéro emoji. Ripples masqués partout, élévations, typo medium/tabulaire. Motion Premium 120/240/400ms, easing M3, aucun rebond. Rapports: swarm/design-direction.md, swarm/android-ui-techniques.md, swarm/motion-a11y.md.
