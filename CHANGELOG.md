# Changelog

Newest first. Version numbers follow `versionName`; each F-Droid changelog is in
`fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`.

## 0.23.0 (versionCode 57)
- Price alerts: a bell next to the heart of a favourite refuel (station sheet and favourites list) switches on an
  Android notification for a shortage, a return after a shortage or a price change, with the station, city, fuel and
  new price ("Shortage" for a shortage). Checked with each download of the prices; an optional dedicated job
  (Settings > Data) also checks every few hours within chosen hours, downloading only the alerted stations.
- Development builds: test buttons to bring up each kind of alert notification.

## 0.22.0 (versionCode 56)
- Favourite refuels: a heart next to each fuel on the station sheet saves that fuel of that station; a new heart button
  on the map lists them by distance, like the nearest stations, with "Unavailable" when the fuel has no price any more.
- Price history curve: tapping anywhere in the plot (or sliding sideways) shows the price of the step under the finger
  and when it was in force.
- Background refresh: skipped when the prices were already downloaded the same day (or less than 12 h ago); Settings
  says whether the last run downloaded or found the prices already up to date.
- Info > Sources: the bird flight-speed study (Alerstam et al. 2007) and the Material Symbols icons.
- Development builds (`installDebug`) install next to the published app as "OpenCarbu dev", with their own data.

## 0.21.4 (versionCode 55)
- Nearest stations: road distances are requested in groups of 50 stations (one request for up to 50 stations, one more
  per further 50), nearest first. The public routing server takes about 10 s per request whatever its size.

## 0.21.3 (54)
- Test build: one station per routing request.

## 0.21.2 (53)
- Routing client shared between requests (connection kept alive, IPv4 addresses first).
- Info > Performance: duration of the last request to the routing server.

## 0.21.1 (52)
- Icon source credited in Info; nearest stations page behaviour for road distances.

## Before 0.21.1
Price history (opt-in, CSV export/import), background refresh, performance section, edge-to-edge display, renaming to
OpenCarbu, nearest stations with fill-up and trip cost, optional road distance, address search, station brand and name.
