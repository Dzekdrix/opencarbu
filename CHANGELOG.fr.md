# Journal des modifications

Les plus récentes d'abord. Les numéros suivent `versionName` ; chaque journal F-Droid est dans
`fastlane/metadata/android/<langue>/changelogs/<versionCode>.txt`.

## 0.23.0 (versionCode 57)
- Alertes de prix : une cloche à côté du cœur d'un ravitaillement en favori (fiche station et liste des favoris) active
  une notification Android en cas de pénurie, de retour après une pénurie ou de changement de prix, avec la station, la
  ville, le carburant et le nouveau prix (« Pénurie » en cas de pénurie). Vérifiées à chaque téléchargement des prix ;
  une tâche dédiée facultative (Paramètres > Données) vérifie aussi toutes les quelques heures dans une plage horaire
  choisie, en ne téléchargeant que les stations sous alerte.
- Versions de développement : boutons de test pour faire apparaître chaque type de notification d'alerte.

## 0.22.0 (versionCode 56)
- Ravitaillements en favoris : un cœur à côté de chaque carburant de la fiche station enregistre ce carburant de cette
  station ; un nouveau bouton cœur sur la carte les liste par distance, comme les stations les plus proches, avec
  « Indisponible » quand le carburant n'a plus de prix.
- Courbe de l'historique des prix : un appui n'importe où dans le graphique (ou un glissement de côté) affiche le prix du
  palier sous le doigt et la période où il était en vigueur.
- Actualisation en arrière-plan : ignorée si les prix ont déjà été téléchargés le jour même (ou depuis moins de 12 h) ;
  les Paramètres indiquent si la dernière exécution a téléchargé ou trouvé les prix déjà à jour.
- Infos > Sources : l'étude sur la vitesse de vol des oiseaux (Alerstam et al. 2007) et les icônes Material Symbols.
- Les versions de développement (`installDebug`) s'installent à côté de l'application publiée, sous le nom
  « OpenCarbu dev », avec leurs propres données.

## 0.21.4 (versionCode 55)
- Stations les plus proches : les distances par la route sont demandées par groupes de 50 stations (une requête pour
  jusqu'à 50 stations, une de plus par tranche de 50), les plus proches d'abord. Le serveur public met environ 10 s par
  requête quelle que soit sa taille.

## 0.21.3 (54)
- Version de test : une station par requête d'itinéraire.

## 0.21.2 (53)
- Client d'itinéraires partagé entre les requêtes (connexion gardée, adresses IPv4 d'abord).
- Info > Performances : durée de la dernière requête au serveur d'itinéraires.

## 0.21.1 (52)
- Source de l'icône créditée dans Info ; comportement des distances par la route de la page des stations proches.

## Avant 0.21.1
Historique des prix (facultatif, export/import CSV), actualisation en arrière-plan, section Performances, affichage bord à
bord, renommage en OpenCarbu, stations proches avec coût du plein et du trajet, distance par la route facultative,
recherche d'adresse, enseigne et nom des stations.
