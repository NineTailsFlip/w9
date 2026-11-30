package dev.w9.ui

import android.content.Context
import android.content.Intent
import dev.w9.world.City
import dev.w9.world.WorldClocks
import life.furrer.nine.core.ui.MenuItem
import java.time.ZoneId
import java.time.ZonedDateTime

/** The time in the cities the user chose, against the phone's own. */
class WorldClockActivity : ListScreen() {

    override val screenTitle = "World clock"
    override val tickMs = 1_000L

    override fun buildRows(): List<Row> {
        val home = ZonedDateTime.now()
        return listOf(Row("Add a city", "search by name or country", key = ADD)) + WorldClocks.all(this).mapIndexed { index, city ->
            Row(city.name + "   " + time(this, city, home), detail(city, home), key = index)
        }
    }

    override fun hint(row: Row?): String = if (row?.key == ADD) "ok add a city · * menu" else "clear remove · * menu: move"

    override fun onOpen(row: Row) {
        if (row.key == ADD) startActivity(AddCityActivity.intent(this))
    }

    override fun onClear(row: Row?) {
        val index = row?.key as? Int ?: return
        val city = WorldClocks.all(this).getOrNull(index) ?: return
        menuSheet.confirm("Remove ${city.name} from the world clock?", "Remove") {
            WorldClocks.remove(this, index)
            refresh()
        }
    }

    override fun menuItems(row: Row?): List<MenuItem> {
        val items = mutableListOf(MenuItem("Add a city") { startActivity(AddCityActivity.intent(this)) })
        val index = row?.key as? Int ?: return items
        val count = WorldClocks.all(this).size
        items += MenuItem("Move up", enabled = index > 0) { move(index, -1) }
        items += MenuItem("Move down", enabled = index < count - 1) { move(index, 1) }
        items += MenuItem("Remove") { onClear(row) }
        return items
    }

    private fun move(index: Int, direction: Int) {
        WorldClocks.move(this, index, direction)
        refresh()
        select(index + direction)
    }

    companion object {
        private const val ADD = "add"

        fun intent(context: Context): Intent = Intent(context, WorldClockActivity::class.java)

        fun time(context: Context, city: City, home: ZonedDateTime): String {
            val there = home.withZoneSameInstant(ZoneId.of(city.zoneId))
            return Format.timeOfDay(context, there.hour, there.minute)
        }

        /** "Japan · +6 h · tomorrow". */
        fun detail(city: City, home: ZonedDateTime): String {
            val there = home.withZoneSameInstant(ZoneId.of(city.zoneId))
            val dayDiff = there.toLocalDate().toEpochDay() - home.toLocalDate().toEpochDay()
            val day = when {
                dayDiff > 0 -> "tomorrow"
                dayDiff < 0 -> "yesterday"
                else -> ""
            }
            return listOf(city.country, Format.offsetFrom(home, there), day).filter { it.isNotEmpty() }.joinToString(" · ")
        }
    }
}
