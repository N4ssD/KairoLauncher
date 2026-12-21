# Kairo Launcher

Un launcher Android complet, pensé pour les pliants (Galaxy Z Fold).

Licence MIT, voir `LICENSE`.

## Pliants : un écran, une disposition

Kairo reconnaît sur quel écran il est affiché (petit côté de l'écran en dp : moins de 600 = couverture ou téléphone,
600 ou plus = écran intérieur) et garde **une disposition d'accueil par écran**.

- Pages, icônes, dossiers et dock sont enregistrés séparément pour la couverture et pour l'intérieur.
- Les réglages de grille sont séparés aussi : colonnes, lignes, taille des icônes, marges, taille des textes, colonnes
  et pages du dock. Les autres réglages (couleurs, gestes, tiroir, recherche) sont communs.
- Au premier dépliage, l'écran intérieur démarre avec une copie de la disposition de la couverture (sans les widgets, qui
  appartiennent à un seul écran) et une grille plus grande : 8 colonnes, 7 lignes, dock de 7. Ensuite, chaque écran évolue
  seul.
- Plier ou déplier ne mélange plus rien : chaque écran retrouve sa disposition.
- Les réglages de l'accueil indiquent l'écran en cours de réglage, et un bouton copie la disposition de l'autre écran (icônes et dossiers, ajustés à la grille ; les widgets restent en place).
- Les réglages se font depuis l'écran concerné : pour changer la grille de l'intérieur, ouvre les réglages dépliée.

### Sauvegardes

Une sauvegarde contient **une seule disposition** : celle de la couverture (ou du téléphone). La disposition de l'écran
intérieur n'y est pas. Restaurer une sauvegarde efface la disposition intérieure, qui repart d'une copie de celle
restaurée.

## Compiler sans rien installer

L'onglet **Actions** compile l'APK automatiquement à chaque envoi de code sur `main`.
Récupère `KairoLauncher.apk` dans **Releases** (tag `latest`), installe-le, puis appuie sur Accueil et choisis Kairo.
