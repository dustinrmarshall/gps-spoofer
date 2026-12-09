package com.gpsspoofer.app.ui

import com.gpsspoofer.app.movement.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinatesTest {
    @Test fun parsesCommaAndSpaceSeparated() {
        assertEquals(LatLng(40.7, -74.0), MainViewModel.parseCoordinates("40.7, -74.0"))
        assertEquals(LatLng(-33.86, 151.21), MainViewModel.parseCoordinates("-33.86 151.21"))
    }

    @Test fun rejectsOutOfRangeAndText() {
        assertNull(MainViewModel.parseCoordinates("91, 0"))
        assertNull(MainViewModel.parseCoordinates("Times Square"))
    }
}
