package com.example.gymtrack.feature.editor

import com.example.gymtrack.core.util.ExerciseAttachment
import com.example.gymtrack.core.util.ExerciseAttachment.*
import com.example.gymtrack.core.util.ExerciseEquipment
import com.example.gymtrack.core.util.ExerciseIdentityResolver
import com.example.gymtrack.core.util.displayLabel

internal data class AttachmentOptions(
    val base: String,
    val current: ExerciseAttachment?,
    val choices: List<ExerciseAttachment>,
) {
    fun heading(choice: ExerciseAttachment): String = "$base ${choice.displayLabel()}"
}

// Only remove complete attachment tokens. Keep the gym's brand, grip and angle qualifiers.
private val attachmentWords = Regex(
    """(?i)\b(?:straight[ -]?bar|v[ -]?bar|ez[ -]?bar|rope|(?:d[ -]?)?handle|bar)\b"""
)

internal fun attachmentOptions(title: String): AttachmentOptions? {
    if (title.isBlank()) return null
    val id = ExerciseIdentityResolver.resolve(title)
    if (id.equipment !in listOf(ExerciseEquipment.CABLE, ExerciseEquipment.UNKNOWN)) return null
    val choices = when (id.canonicalName) {
        "Lat Pulldown" -> listOf(STRAIGHT_BAR, V_BAR, HANDLE, EZ_BAR, ROPE)
        "Triceps Pushdown" -> listOf(ROPE, STRAIGHT_BAR, V_BAR, HANDLE, EZ_BAR)
        "Face Pull" -> listOf(ROPE, HANDLE)
        "Overhead Triceps Extension" -> listOf(ROPE, EZ_BAR, STRAIGHT_BAR, HANDLE)
        "Row" -> if (id.equipment == ExerciseEquipment.CABLE) listOf(V_BAR, STRAIGHT_BAR, HANDLE, ROPE, EZ_BAR) else return null
        "Biceps Curl" -> listOf(EZ_BAR, STRAIGHT_BAR, ROPE, HANDLE)
        else -> return null
    }
    val stripped = title.replace(attachmentWords, " ").replace(Regex("""\s+"""), " ").trim()
    val base = if (id.equipment == ExerciseEquipment.UNKNOWN && id.canonicalName in
        listOf("Biceps Curl", "Overhead Triceps Extension")) "Cable $stripped" else stripped
    return AttachmentOptions(base, id.attachment, choices)
}
