package com.example.gymtrack.core.data

import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class AssistantFileTest {
    @Test fun `one line per exercise with distinct best sets per unit and no private fields`() {
        val row = AssistantRow(0, 90000, "Push", 0, "Bench\nPress", 6, 50.0, "KG", null)
        val result = assistantText(listOf(row, row.copy(weight = 30.0), row.copy(weight = 95.0, unit = "LB")), ZoneId.of("UTC"))
        assertTrue(result.contains("1970-01-01T00:00:00Z"))
        assertTrue(result.contains("Bench Press | 3 sets | 6 x 50 kg | 6 x 95 lb"))
        assertFalse(result.contains("30 kg"))
    }
}
