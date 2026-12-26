package com.proxdash

import com.proxdash.data.TileSize
import com.proxdash.data.decodeTileSizes
import org.junit.Assert.assertEquals
import org.junit.Test

class TileSizeTest {
    @Test fun ignoresMalformedPreferencesWithoutLosingValidTiles() {
        assertEquals(mapOf("cpu" to TileSize.SMALL, "network" to TileSize.WIDE),
            decodeTileSizes("cpu=SMALL;bad key=SQUARE;network=WIDE;ram=BOGUS"))
    }
}
