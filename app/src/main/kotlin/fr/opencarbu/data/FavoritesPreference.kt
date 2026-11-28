package fr.opencarbu.data

import fr.opencarbu.domain.favorites.FavoriteRefuel

/**
 * How the favourite refuels are written to, and read back from, the app's saved settings: one text per favourite
 * ([FavoriteRefuel.toStored]) in a string set. The list is small (a few dozen at most), so the settings file suits
 * it; the order does not matter, the list is sorted by distance when shown.
 */
object FavoritesPreference {
    const val KEY = "favorite_refuels"

    /**
     * The favourites whose price alert is on, saved the same way under their own key (always a subset of the
     * favourites: removing a favourite removes its alert).
     */
    const val KEY_ALERTS = "favorite_alerts"

    /** Unreadable entries (e.g. a fuel removed in a later version) are dropped. */
    fun fromStored(texts: Set<String>?): Set<FavoriteRefuel> =
        texts.orEmpty().mapNotNullTo(LinkedHashSet()) { FavoriteRefuel.fromStored(it) }

    fun toStored(favorites: Set<FavoriteRefuel>): Set<String> = favorites.mapTo(HashSet()) { it.toStored() }
}
