package dev.w9.world

import android.icu.text.TimeZoneNames
import android.icu.util.TimeZone
import android.icu.util.ULocale
import life.furrer.nine.core.util.StringMatch
import java.util.Locale

/** A city to show the time of: its name, its country, the time zone it keeps. */
data class City(val name: String, val country: String, val zoneId: String, val otherName: String = "")

/** Every city Android's time zone data names (one per zone: Moscow, Tokyo, New York, …), with
 *  the English name and, to search by, the name in the phone's language; plus big cities that
 *  share a zone with another and so have no zone of their own. */
object Cities {

    /** Big cities without a zone of their own, and the zone they keep. */
    private val EXTRA = listOf(
        "Saint Petersburg" to "Europe/Moscow", "Kazan" to "Europe/Moscow", "Nizhny Novgorod" to "Europe/Moscow",
        "Sochi" to "Europe/Moscow", "Rostov-on-Don" to "Europe/Moscow", "Voronezh" to "Europe/Moscow",
        "Krasnodar" to "Europe/Moscow", "Ufa" to "Asia/Yekaterinburg", "Perm" to "Asia/Yekaterinburg",
        "Chelyabinsk" to "Asia/Yekaterinburg", "Tyumen" to "Asia/Yekaterinburg", "Beijing" to "Asia/Shanghai",
        "Shenzhen" to "Asia/Shanghai", "Guangzhou" to "Asia/Shanghai", "Washington" to "America/New_York",
        "Boston" to "America/New_York", "Miami" to "America/New_York", "Atlanta" to "America/New_York",
        "Philadelphia" to "America/New_York", "San Francisco" to "America/Los_Angeles",
        "Seattle" to "America/Los_Angeles", "San Diego" to "America/Los_Angeles", "Las Vegas" to "America/Los_Angeles",
        "Dallas" to "America/Chicago", "Houston" to "America/Chicago", "Austin" to "America/Chicago",
        "Montreal" to "America/Toronto", "Ottawa" to "America/Toronto", "Rio de Janeiro" to "America/Sao_Paulo",
        "Delhi" to "Asia/Kolkata", "New Delhi" to "Asia/Kolkata", "Mumbai" to "Asia/Kolkata",
        "Bangalore" to "Asia/Kolkata", "Osaka" to "Asia/Tokyo", "Kyoto" to "Asia/Tokyo", "Munich" to "Europe/Berlin",
        "Hamburg" to "Europe/Berlin", "Frankfurt" to "Europe/Berlin", "Milan" to "Europe/Rome",
        "Florence" to "Europe/Rome", "Venice" to "Europe/Rome", "Barcelona" to "Europe/Madrid",
        "Krakow" to "Europe/Warsaw", "Abu Dhabi" to "Asia/Dubai", "Tel Aviv" to "Asia/Jerusalem",
        "Cape Town" to "Africa/Johannesburg", "Canberra" to "Australia/Sydney", "Geneva" to "Europe/Zurich",
        "Saint Petersburg (Florida)" to "America/New_York", "Batumi" to "Asia/Tbilisi", "Antalya" to "Europe/Istanbul",
        "Ankara" to "Europe/Istanbul", "Phuket" to "Asia/Bangkok", "Bali" to "Asia/Makassar",
    )

    @Volatile private var cache: List<City>? = null

    fun all(): List<City> = cache ?: build().also { cache = it }

    private fun build(): List<City> {
        val english = TimeZoneNames.getInstance(ULocale.ENGLISH)
        val local = TimeZoneNames.getInstance(ULocale.getDefault())
        val zones = TimeZone.getAvailableIDs(TimeZone.SystemTimeZoneType.CANONICAL_LOCATION, null, null)
        val cities = zones.mapNotNull { id ->
            val name = english.getExemplarLocationName(id) ?: return@mapNotNull null
            val otherName = local.getExemplarLocationName(id).orEmpty().takeIf { it != name }.orEmpty()
            City(name, country(id), id, otherName)
        }
        val extra = EXTRA.map { (name, zone) -> City(name, country(zone), zone) }
        return (cities + extra).distinctBy { it.name to it.zoneId }.sortedBy { it.name }
    }

    private fun country(zoneId: String): String {
        val region = TimeZone.getRegion(zoneId)
        if (region.isNullOrEmpty() || region == "001") return ""
        return Locale("", region).getDisplayCountry(Locale.ENGLISH)
    }

    /** Cities whose name (in English or the phone's language) or country has a word starting
     *  with [query]; names before countries. */
    fun search(query: String, cities: List<City> = all()): List<City> {
        val q = query.trim()
        if (q.isEmpty()) return cities
        val byName = cities.filter { StringMatch.matchesName(it.name, q) || StringMatch.matchesName(it.otherName, q) }
        val byCountry = cities.filter { it !in byName && StringMatch.matchesName(it.country, q) }
        return byName + byCountry
    }
}
