package dev.w9.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import dev.w9.world.Cities
import dev.w9.world.City
import dev.w9.world.WorldClocks
import life.furrer.nine.core.ui.Dimens
import life.furrer.nine.core.ui.MenuItem
import life.furrer.nine.core.ui.Palette
import life.furrer.nine.core.ui.SearchField
import life.furrer.nine.core.ui.dp
import life.furrer.nine.core.util.Async
import java.time.ZonedDateTime

/** Adding a city to the world clock: type its name or its country (the keyboard's T9), OK adds
 *  the selected one. Up/Down, OK and `*` never reach the search field, as on O9's and TG9's lists. */
class AddCityActivity : ListScreen() {

    private lateinit var searchField: SearchField
    private var cities: List<City> = emptyList()
    private var results: List<City> = emptyList()

    override val screenTitle = "Add a city"

    override fun createHeader(): View {
        searchField = SearchField(this).apply {
            onQueryChanged = { search() }
            onDeactivated = { search() }
            editText.apply {
                hint = "Type a city or a country"
                textSize = 16f
                setTextColor(Palette.WHITE)
                setHintTextColor(Palette.GRAY_FAINT)
                setPadding(dp(Dimens.SIDE_PADDING_DP), dp(10), dp(Dimens.SIDE_PADDING_DP), dp(6))
            }
        }
        return searchField.editText
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        Async.run({ Cities.all() }) { all ->
            cities = all
            search()
        }
    }

    private fun search() {
        results = Cities.search(searchField.query, cities)
        refresh()
        rowList.setSelectedIndex(0)
    }

    override fun buildRows(): List<Row> {
        val home = ZonedDateTime.now()
        return results.mapIndexed { index, city ->
            Row(city.name + "   " + WorldClockActivity.time(this, city, home), WorldClockActivity.detail(city, home), key = index)
        }
    }

    override fun emptyText(): String = if (cities.isEmpty()) "Reading the cities…" else "No city matches"

    override fun hint(row: Row?): String = if (searchField.query.isEmpty()) "2-9 search · ok add · ‹ back" else "ok add · ‹ clear"

    override fun menuItems(row: Row?): List<MenuItem> = listOfNotNull(row?.let { MenuItem("Add") { onOpen(it) } })

    override fun onOpen(row: Row) {
        val city = results.getOrNull(row.key as? Int ?: return) ?: return
        WorldClocks.add(this, city)
        Toast.makeText(this, "${city.name} added", Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) searchField.onWindowFocusGained()
    }

    override fun onPause() {
        super.onPause()
        searchField.onPause()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (menuSheet.isShowing || event.keyCode == KeyEvent.KEYCODE_STAR) return super.dispatchKeyEvent(event)
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (searchField.handleBack(event) { superDispatch(it) }) return true
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (searchField.query.isNotEmpty()) searchField.clear() else finish()
            }
            return true
        }
        if (searchField.handleKeyEvent(event, RESERVED_KEYS)) {
            if (event.keyCode in RESERVED_KEYS) return super.dispatchKeyEvent(event)
            return true
        }
        // Typing goes to the field (and the keyboard), not to the list's own digit keys.
        return superDispatch(event)
    }

    private fun superDispatch(event: KeyEvent): Boolean = window.superDispatchKeyEvent(event)

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        if (keyCode == KeyEvent.KEYCODE_BACK) false else super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (keyCode == KeyEvent.KEYCODE_BACK) true else super.onKeyUp(keyCode, event)

    companion object {
        private val RESERVED_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_POUND,
        )

        fun intent(context: Context): Intent = Intent(context, AddCityActivity::class.java)
    }
}
