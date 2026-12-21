# Kairo Launcher

Un launcher Android moderne et épuré, pensé pour les pliables (Galaxy Z Fold) : une disposition et une grille séparées
pour l'écran extérieur et l'écran intérieur.

Licence MIT, voir `LICENSE`. Aucune permission Internet : rien ne quitte le téléphone (voir la politique de
confidentialité dans l'appli).

## Installer

1. Ouvre l'onglet **Releases** du dépôt : une seule version y est publiée, `latest`, toujours la plus récente.
2. Télécharge `KairoLauncher.apk` et installe-le.
3. Appuie sur Accueil et choisis Kairo.

L'APK n'est pas signé avec une clé fixe : pour mettre à jour, fais une **sauvegarde** dans l'appli (Réglages →
Sauvegarde et restauration), désinstalle l'ancienne version, installe la nouvelle, puis restaure.

## Ce que fait Kairo

- **Pliables :** une disposition d'accueil, une grille et un dock par écran (extérieur et intérieur). Plier ou déplier ne
  mélange rien. Un bouton copie la disposition de l'autre écran. Un badge de couleur indique l'écran en cours de réglage.
- **Accueil :** pages, dock (en bas ou sur le côté), placement libre (case, demi-case, quart de case), dossiers en bulles
  avec images ou bulles générées (dégradé, verre, néon, mosaïque, perle), widgets avec sélecteur et aperçus.
- **Apparence :** formes d'icônes modifiables, packs d'icônes, couleurs, mode nuit, animations d'icônes, animation
  d'ouverture des applis, fond d'écran réglable. La plupart des réglages peuvent différer par écran.
- **Tiroir d'applis :** onglets, groupes, tri, recherche (applis, contacts, réglages, web), aperçu du meilleur résultat.
- **Page Radar :** à gauche de l'accueil, avec un titre modifiable, un résumé du jour (agenda, alarme, notifications) et des
  cartes au choix.
- **Gestes :** balayages, double appui, bouton Accueil, menu d'appui long.
- **Tout est réglable et désactivable.** Aucune fonction n'est imposée.
- **Langues :** français et anglais.

## Sauvegarde

Une sauvegarde est un fichier JSON : réglages, disposition d'accueil, dock, dossiers, groupes du tiroir, applis cachées,
et la disposition de l'écran intérieur si elle existe. Elle se modifie à la main : le format est décrit par
`docs/schema/kairo-backup-2.json`. Les widgets ne sont pas dans la sauvegarde.

## Compiler

Sans rien installer : l'onglet **Actions** compile l'APK à chaque envoi de code sur `main` et le publie dans la release
`latest`. Les tests unitaires tournent dans le même workflow.

En local (JDK 21 et Android SDK 36) :

```
./gradlew assembleDebug          # APK dans app/build/outputs/apk/debug/
./gradlew testDebugUnitTest      # tests unitaires
```

## Structure

```
app/src/main/java/com/n4ssd/kairolauncher/
  MainActivity.kt, SettingsUi.kt   écran d'accueil et réglages
  home/        accueil, dossiers, widgets, page Radar, animations
  drawer/      tiroir d'applis et recherche
  settings/    pages et fenêtres de réglages
  model/       données, réglages (Looks), sauvegardes, écrans
  icons/       affichage et formes des icônes
app/src/main/res/                  chaînes (values = anglais, values-fr = français), animations, icône
app/src/test/                      tests unitaires (réglages, schéma, sauvegarde, grille…)
app/src/androidTest/               vérifications sur appareil (Instrumentation, sans bibliothèque de test)
flows/                             scénarios d'interface (Maestro)
docs/schema/                       schéma JSON des sauvegardes
.github/workflows/build.yml        compilation, tests et publication de l'APK
```

## Ajouter un réglage

Un réglage est un `Choice` dans `model/Looks.kt`, classé dans `SECTIONS`. Chaque réglage a ses chaînes (anglais et
français), son entrée dans `docs/schema/kairo-backup-2.json` et, s'il change selon l'écran, sa clé dans `SCREEN_KEYS`
(`model/Screens.kt`). Les tests (`SchemaTest`, `LooksTest`, `StringsTest`) vérifient la cohérence.

## Versions

La version et le numéro de build sont affichés en bas de la page d'accueil des réglages. Ce qui change à chaque version est dans [CHANGELOG.md](CHANGELOG.md).
