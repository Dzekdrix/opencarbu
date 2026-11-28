# OpenCarbu — notes pour l'assistant IA

Application Android (Kotlin, Jetpack Compose, MapLibre) qui affiche les prix des carburants en France sur une carte.
Licence AGPLv3, minSdk 29, package `fr.opencarbu`. Échanger avec le mainteneur **en français**.

## À lire avant de modifier
- `docs/ARCHITECTURE.md` (+ `.fr.md`) : conception détaillée, à lire pour toute fonction touchée.
- `CONTRIBUTING.md` : règles du projet (résumées ci-dessous).
- `CHANGELOG.md` / `CHANGELOG.fr.md` : ce qui a été fait récemment.

## Commandes
- Tests unitaires (JVM, sans appareil) : `./gradlew test`
- Installer en debug : `./gradlew installDebug` → paquet `fr.opencarbu.debug` (« OpenCarbu dev »), installé à côté de
  l'application publiée, avec ses propres données.
- Release minifiée signée avec la clé debug (test uniquement, ne jamais publier) :
  `./gradlew assembleRelease -PdebugSignRelease` → `app/build/outputs/apk/release/app-release.apk`
- Essais sur téléphone : utiliser le téléphone connecté (USB ou débogage sans fil, quelle que soit sa marque), visible
  par `adb devices` (`adb` du SDK Android utilisé par Android Studio). Lancer une tâche tout de suite avec
  `adb shell cmd jobscheduler run -f fr.opencarbu.debug <id>` (4201 actualisation quotidienne, 4202 alertes) ;
  lire les préférences avec `adb shell run-as fr.opencarbu.debug cat shared_prefs/settings.xml`. Les versions debug
  ont des boutons de test des alertes dans Paramètres > Données.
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
6. `FeedConfig.USER_AGENT` (`OpenCarbu/<versionName>`).
7. Tag git `v<versionName>` (F-Droid construit depuis les tags : `UpdateCheckMode: Tags`).

## Release de production (GitHub)
- `./gradlew assembleRelease` (depuis le commit tagué, arbre propre) → `app-release-unsigned.apk`, puis signer avec
  `apksigner` (build-tools) et la clé de release : elle est **hors du dépôt** (`*.jks` ignoré), le mainteneur indique
  où ; ne jamais la copier dans le dépôt ni afficher son mot de passe (le passer par variable d'environnement,
  `--ks-pass env:…`). Alias `opencarbu`.
- Vérifier avec `apksigner verify --print-certs` : certificat SHA-256
  `8bdea6f9778bc17f9332bece8341255ac95b93c39bbbb96c4ba03bea29fe1512` (sinon l'APK ne met pas à jour les installations).
- Publier `OpenCarbu-v<versionName>.apk` dans une release GitHub du tag, description en français : changements depuis
  la dernière release GitHub, puis le SHA256 de l'APK. `gh` n'est pas installé : release créée à la main sur le site.

## Pièges connus
## Façon de travailler
- Le mainteneur propose des fonctions ; poser des questions dès qu'un choix lui revient (comportement, apparence,
  réglages par défaut) plutôt que de deviner.
- Chaque fonction est essayée avec la version dev sur un téléphone connecté, s'il y en a un, avant d'être validée.
- Commit, tag et push seulement quand le mainteneur le demande (en général en même temps qu'une nouvelle version).

## Pièges connus
- **Le dépôt est dans un dossier Nextcloud.** La synchronisation de `.git/` peut le corrompre (objet manquant constaté
  et réparé le 16/11/2026). En cas de comportement bizarre de git (`bad object`, segfault), lancer `git fsck --full`.
  Il vaudrait mieux exclure `.git/` de la synchro Nextcloud, ou déplacer le dépôt hors de Nextcloud.
- Fins de ligne : LF dans le dépôt (`.gitattributes`, `core.autocrlf=input`) ; seuls les `.bat` sont en CRLF.
- Le texte des prix utilise la police « Noto Sans Bold » du style OpenFreeMap : si le style change, la vérifier.
- Le serveur OSRM public : 1 requête/s au plus, ~10 s par requête `table` ; respecter l'espacement de 1,1 s.

## En cours / prochaines étapes
<!-- À mettre à jour en fin de session : état, décisions prises, ce qui reste à faire. -->
- Dernière version : **0.23.0** (versionCode 57, alertes de prix), publiée sur GitHub avec APK signé. Releases
  GitHub : v0.21.4 puis v0.23.0 (la 0.22.0 n'a qu'un tag).
- Publication F-Droid en préparation : métadonnées fastlane et captures faites, recette dans `docs/fdroid/`,
  pas encore soumise à fdroiddata.
