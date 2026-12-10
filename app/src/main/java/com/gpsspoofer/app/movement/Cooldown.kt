package com.gpsspoofer.app.movement

/**
 * Suggested wait after a jump, so the next fix doesn't imply impossible travel. The table is a
 * conservative distance-to-minutes curve commonly used by location-based apps' anti-cheat.
 */
object Cooldown {
    private val table = listOf(
        1.0 to 0.5, 2.0 to 1.0, 4.0 to 2.0, 10.0 to 6.0, 15.0 to 8.0, 20.0 to 10.0,
        25.0 to 11.0, 30.0 to 14.0, 40.0 to 18.0, 65.0 to 22.0, 80.0 to 25.0, 100.0 to 35.0,
        250.0 to 45.0, 500.0 to 60.0, 750.0 to 75.0, 1000.0 to 90.0, 1500.0 to 120.0,
    )

    /** Minutes to wait after moving [km] kilometres. */
    fun minutesFor(km: Double): Double {
        if (km <= 0.0) return 0.0
        for ((limit, minutes) in table) if (km <= limit) return minutes
        return table.last().second
    }
}
