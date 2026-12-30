package com.example.gymtrack.feature.editor

import com.example.gymtrack.core.util.ExerciseAttachment
import com.example.gymtrack.core.util.ExerciseAttachment.*
import com.example.gymtrack.core.util.ExerciseEquipment
import com.example.gymtrack.core.util.ExerciseIdentityResolver
import com.example.gymtrack.core.util.displayLabel
import com.example.gymtrack.core.util.personalAttachments
import com.example.gymtrack.core.util.withoutGear

internal data class AttachmentOptions(
    val base: String,
    val current: ExerciseAttachment?,
    val choices: List<ExerciseAttachment>,
    val versa: Boolean,
    val allowVersa: Boolean,
    val nickname: String?,
    val original: String,
    val machineDrive: String?,
) {
    fun heading(choice: ExerciseAttachment, grips: Boolean = versa, name: String? = nickname): String {
        val movement = when {
            choice == (current ?: UNKNOWN) && choice !in personalAttachments -> original
            choice == UNKNOWN -> base
            choice in personalAttachments -> "$base [${choice.displayLabel()}]"
            else -> "$base ${choice.displayLabel()}"
        }
        return buildString {
            append(movement)
            if (machineDrive != null) append(" [$machineDrive]")
            if (grips) append(" [Versa Gripps]")
            if (!name.isNullOrBlank()) append(" [My: ${name.trim()}]")
        }
    }
}

// Only remove complete attachment tokens. Keep the gym's brand, grip and angle qualifiers.
private val attachmentWords = Regex(
    """(?i)\b(?:straight[ -]?bar|v[ -]?bar|ez[ -]?bar|rope|(?:d[ -]?)?handle|bar)\b"""
)

internal fun attachmentOptions(title: String): AttachmentOptions? {
    if (title.isBlank()) return null
    val id = ExerciseIdentityResolver.resolve(title)
    val original = title.withoutGear()
    val lower = original.lowercase()
    val cable = id.equipment == ExerciseEquipment.CABLE
    val canPull = id.canonicalName in listOf("Diagonal Row", "Row", "Lat Pulldown", "T-Bar Row", "Shrug", "Pull-Up", "Chin-Up") ||
        "deadlift" in lower || "pulldown" in lower
    val fixed = id.equipment !in listOf(ExerciseEquipment.CABLE, ExerciseEquipment.UNKNOWN)
    val choices = when {
        fixed && id.canonicalName == "Lat Pulldown" -> listOf(NARROW_NEUTRAL)
        fixed -> emptyList()
        id.canonicalName == "Lat Pulldown" -> listOf(NARROW_NEUTRAL, LAT_BAR, STRAIGHT_BAR, V_BAR, HANDLE, EZ_BAR, ROPE)
        id.canonicalName == "Triceps Pushdown" -> listOf(ROPE, LOOP_STRAP, STRAIGHT_BAR, V_BAR, HANDLE, WRIST_CUFF, EZ_BAR)
        id.canonicalName == "Face Pull" -> listOf(ROPE, LOOP_STRAP, HANDLE, WRIST_CUFF)
        id.canonicalName in listOf("Overhead Triceps Extension", "Triceps Extension") ->
            listOf(ROPE, LOOP_STRAP, EZ_BAR, STRAIGHT_BAR, HANDLE, WRIST_CUFF)
        id.canonicalName == "Row" && cable -> listOf(NARROW_NEUTRAL, V_BAR, STRAIGHT_BAR, HANDLE, ROPE, EZ_BAR, LAT_BAR)
        id.canonicalName == "Biceps Curl" || cable && ("curl" in lower && "leg" !in lower || "brachial" in lower) ->
            listOf(EZ_BAR, STRAIGHT_BAR, ROPE, LOOP_STRAP, HANDLE, WRIST_CUFF)
        id.canonicalName == "Lateral Raise" || cable && ("raise" in lower || "delt" in lower || "fly" in lower) ->
            listOf(WRIST_CUFF, HANDLE)
        id.canonicalName in listOf("Hip Abduction", "Hip Adduction") ||
            cable && listOf("glute kickback", "leg curl", "leg extension").any { it in lower } -> listOf(ANKLE_CUFF)
        "crunch" in lower -> listOf(ROPE, LOOP_STRAP)
        else -> emptyList()
    }
    if (choices.isEmpty() && !canPull) return null
    val stripped = if (choices.isEmpty()) original else
        original.replace(attachmentWords, " ").replace(Regex("""\s+"""), " ").trim()
    val base = if (!cable && choices.isNotEmpty() && id.canonicalName !in listOf("Lat Pulldown", "Face Pull"))
        "Cable $stripped" else stripped
    return AttachmentOptions(base, id.attachment, choices, id.versaGrips, canPull, id.personalName, original, id.machineDrive)
}
