# OpenCarbu — notes pour l'assistant IA

Application Android (Kotlin, Jetpack Compose, MapLibre) qui affiche les prix des carburants en France sur une carte.
Licence AGPLv3, minSdk 29, package `fr.opencarbu`. Échanger avec le mainteneur **en français**.

## À lire avant de modifier
- `docs/ARCHITECTURE.md` (+ `.fr.md`) : conception détaillée, à lire pour toute fonction touchée.
- `CONTRIBUTING.md` : règles du projet (résumées ci-dessous).
- `CHANGELOG.md` / `CHANGELOG.fr.md` : ce qui a été fait récemment.

## Commandes
- Tests unitaires (JVM, sans appareil) : `./gradlew test`
- Installer en debug : `./gradlew installDebug`
- Release minifiée signée avec la clé debug (test uniquement, ne jamais publier) :
  `./gradlew assembleRelease -PdebugSignRelease` → `app/build/outputs/apk/release/app-release.apk`
- Liste des oiseaux : `tools/birds/build_birds.py` (requêtes Wikidata `birds*.sparql`) → `app/src/main/assets/birds.tsv`

## Règles
- Commentaires du code en anglais ; KDoc sur chaque classe/fonction publique, commentaires « pourquoi ».
- Tout texte visible : `res/values/strings.xml` **et** `res/values-fr/strings.xml`, mêmes clés.
- Documentation (README, docs/) modifiée en anglais ET en français ensemble.
- Logique pure dans `domain/` (aucun import Android), avec un test unitaire à chaque changement.
- Pas de nouvel appel réseau, travail en arrière-plan ou permission sans en discuter d'abord. Compatible F-Droid :
  pas de Google Play Services ni de bibliothèque propriétaire.
- Ne jamais réordonner l'énumération `FuelType` (son ordinal est stocké dans la base d'historique).

## Nouvelle version : fichiers à mettre à jour
1. `app/build.gradle.kts` : `versionCode` + `versionName`.
2. `CHANGELOG.md` et `CHANGELOG.fr.md`.
3. `fastlane/metadata/android/{en-US,fr-FR}/changelogs/<versionCode>.txt` (500 caractères max).
4. Version citée dans `README.md` et `README.fr.md` (ligne « État / Status »).
5. `docs/fdroid/fr.opencarbu.yml` (brouillon de recette F-Droid : bloc `Builds`, `CurrentVersion*`).
6. Tag git `v<versionName>` (F-Droid construit depuis les tags : `UpdateCheckMode: Tags`).

## Pièges connus
- **Le dépôt est dans un dossier Nextcloud.** La synchronisation de `.git/` peut le corrompre (objet manquant constaté
  et réparé le 16/11/2026). En cas de comportement bizarre de git (`bad object`, segfault), lancer `git fsck --full`.
  Il vaudrait mieux exclure `.git/` de la synchro Nextcloud, ou déplacer le dépôt hors de Nextcloud.
- Fins de ligne : LF dans le dépôt (`.gitattributes`, `core.autocrlf=input`) ; seuls les `.bat` sont en CRLF.
- Le texte des prix utilise la police « Noto Sans Bold » du style OpenFreeMap : si le style change, la vérifier.
- Le serveur OSRM public : 1 requête/s au plus, ~10 s par requête `table` ; respecter l'espacement de 1,1 s.

## En cours / prochaines étapes
<!-- À mettre à jour en fin de session : état, décisions prises, ce qui reste à faire. -->
- Publication F-Droid en préparation : métadonnées fastlane et captures faites, recette dans `docs/fdroid/`,
  pas encore soumise à fdroiddata. Pas encore de clé de signature de release.
