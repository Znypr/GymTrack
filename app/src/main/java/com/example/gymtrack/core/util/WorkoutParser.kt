package com.example.gymtrack.core.util

import com.example.gymtrack.core.data.ExerciseFlag
import java.util.regex.Pattern
import kotlin.math.min

// DTO
data class ParsedSetDTO(
    val exerciseName: String,
    var weight: Float,
    val weightUnit: String = "KG",
    val reps: Int,
    val durationSeconds: Int? = null,
    val isUnilateral: Boolean,
    val modifier: String?,
    val brand: String?,
    val relativeTime: String?,
    val absoluteTime: String?,
    val workoutId: Long = 0L,
    val exerciseIdentity: ExerciseIdentity = ExerciseIdentity.unknown(exerciseName),
    /**
     * When this set row itself was logged, in seconds after the workout start (its own grey
     * time, not the exercise header's); null when the row has none. Rest inference uses it (#306).
     */
    val rowOffsetSeconds: Int? = null,
    val headerIndex: Int? = null,
    val headerAbsolute: String? = null,
    val headerRelative: String? = null,
    val measuredRestSeconds: Int? = null,
    val effort: Effort? = null,
    val firstRepSegment: Int? = null,
)

class WorkoutParser {

    companion object {

        private val weightRegex = Pattern.compile("(?i)(?:^|\\s)(\\d+(?:\\.\\d+)?)(?:\\s*(kg|kgs|lb|lbs))?(?![xX]|[':]|\\d)")
        private val repsRegex = Pattern.compile("(?i)(?:x\\s*([0-9+]+)|([0-9+]+)\\s*x|([0-9+]+)\\s*reps?)")
        private val repsCaptureRegex = Pattern.compile("([0-9+]+)\\s*x", Pattern.CASE_INSENSITIVE)
        private val timedSetRegex = Pattern.compile("(?i)^(\\d+)\\s*s(?:\\s+(\\d+(?:\\.\\d+)?)(?:\\s*(kg|kgs|lb|lbs))?)?$")
        private val metadataStartRegex = Regex("""\s*\(?\d+\s*['’":]\s*\d+""")
        private val plusNumberRegex = Regex("\\+\\d+")
        private val isolatedNumberRegex = Regex("""\b\d+\b""")
        private val parenNumberRegex = Regex("""\(\s*\d+\s*\)""")
        private val repsAfterXRegex = Pattern.compile("(?i)(?<![a-z])x\\s*([0-9+]+)")
        private val repsWordRegex = Pattern.compile("(?i)([0-9+]+)\\s*reps?\\b")
        private val bareNumberRegex = Regex("""\d+(?:\.\d+)?""")
        private val decimalCommaRegex = Regex("""(\d),(\d{1,2})(?![\dxX])""")

        // Compiled once instead of per line or per header (#303).
        private val setLineStartRegex = Regex("(?i)^[\\d+]+\\s*x.*")
        private val setLinePrefixRegex = Regex("(?i)^x\\s*[\\d+]+.*")
        private val digitsOnlyLineRegex = Regex("^\\d+$")
        private val setInterval = Regex("""\(\s*(\d+['’":]\d+(?:''|["”])?)\s*\)""")
        private val relativeTimeRegex = Regex("""\(\s*(\d+['’":]\d+)\s*["”]?\s*\)""")
        private val absoluteTimeRegex = Regex("""(\d+['’":]\d+)""")
        private val whitespaceRegex = Regex("\\s+")
        private val nameSeparatorRegex = Regex("[-/.,]")

        /** `62,5` -> `62.5`. A comma followed by a reps marker (`60,8x`) is left alone. */
        fun normalizeDecimalComma(text: String): String = text.replace(decimalCommaRegex, "$1.$2")

        fun normalizeWeightUnit(raw: String?): String = when (raw?.trim()?.lowercase()) {
            "lb", "lbs" -> "LB"
            "kg", "kgs" -> "KG"
            else -> "KG"
        }
    }

    // --- DICTIONARIES & LISTS ---

    private val BODYWEIGHT_EXERCISES = setOf(
        "pullup", "pull up", "chinup", "chin up", "dip", "situp", "sit up", "pushup", "push up", "crunch", "hanging leg raise",
        "leg raise", "air squat", "lunge", "hyperextension", "back extension", "muscle up",
        "burpee", "box jump",
    )

    private val CARDIO_EXERCISES = setOf(
        "cycling", "cycle", "bike", "spinning",
        "stairmaster", "stair master", "stairs",
        "treadmill", "running", "jogging", "run",
        "elliptical", "rowing machine", "ergometer", "rowing",
    )

    private val GYM_TERMS = setOf(
        "press", "push", "pull", "row", "raise", "curl", "extension", "dip",
        "squat", "leg", "arm", "chest", "back", "shoulder", "delt", "bicep", "biceps", "tricep", "triceps",
        "dumbbell", "bar", "barbell", "kettlebell", "cable", "machine", "smith", "rope",
        "bench", "incline", "decline", "fly", "butterfly", "crunch", "situp",
        "adductor", "abductor", "calf", "calve", "glute", "hamstring", "quad",
        "deadlift", "romanian", "stiff", "lunge", "step", "stairmaster", "lat",
        "hack", "seated", "lying", "standing", "assisted", "hanging", "hyperextension",
        "pushdown", "pulldown", "tbar", "diagonal", "diag",
    ) + BODYWEIGHT_EXERCISES + CARDIO_EXERCISES

    private val BRAND_ALIASES = mapOf(
        "hs" to "Hammer Strength", "hammerstrength" to "Hammer Strength",
        "cy" to "Cybex", "cybex" to "Cybex",
        "syg" to "Gym80", "sygnum" to "Gym80",
        "g80" to "Gym80", "gym80" to "Gym80",
        "lf" to "Life Fitness", "lifefitness" to "Life Fitness",
        "at" to "Atlantis", "atl" to "Atlantis", "atlantis" to "Atlantis",
        "prime" to "Prime", "technogym" to "Technogym",
        "matrix" to "Matrix", "precor" to "Precor", "nautilus" to "Nautilus",
        "panatta" to "Panatta", "watson" to "Watson", "rogers" to "Rogers",
        "bb" to "BootyBuilder", "bootybuilder" to "BootyBuilder",
    )

    private val MODIFIER_ALIASES = mapOf(
        "db" to "Dumbbell", "dbs" to "Dumbbell", "dumbell" to "Dumbbell",
        "straightbar" to "Straight Bar", "vbar" to "V-Bar", "ezbar" to "EZ-Bar",
        "oh" to "Overgrip",
        "ug" to "Undergrip", "og" to "Overgrip",
    )

    private val KNOWN_MODIFIERS = setOf(
        "wide", "narrow", "medium", "close", "neutral",
        "undergrip", "overgrip", "ug", "og", "n", "oh",
        "single", "arm", "alternating", "standing",
        "high", "low", "iso", "spt",
        "rope", "cable", "smith", "incline", "decline", "dumbbell", "db", "dbs", "barbell", "supported",
    )

    private val CORE_MAPPINGS = mapOf(
        "bench" to "bench press",
        "latpull" to "lat pulldown",
        "lat pull" to "lat pulldown",
        "latpulldown" to "lat pulldown",
        "rowing" to "row",
        "diag rowing" to "diagonal row",
        "diagonal rowing" to "diagonal row",
        "pendulum" to "pendulum squat",
        "side" to "lateral",
        "rear" to "posterior",
        "medial" to "lateral",
        "pull up" to "pullup", "pullup" to "pullup",
        "stair master" to "stairmaster",
        "hacksquat" to "hack squat",
        "reverse hacksquat" to "reverse hack squat",
        "legraise" to "leg raise",
        "ad abductor" to "adductor",
        "buttferfli" to "butterfly",
        "cycle" to "cycling", "bike" to "cycling",
        "tricep pushdown" to "triceps pushdown",
        "tricep extension" to "triceps extension",
        "bicep curl" to "biceps curl",
        "tbar row" to "t bar row",
        "tbar rowing" to "t bar row",
    )

    private val NOISE_WORDS = setOf("uni", "ss", "u", "b", "l", "r", "rl", "with", "on", "no", "v")
    private val VOCABULARY = GYM_TERMS + BRAND_ALIASES.keys + BRAND_ALIASES.values + MODIFIER_ALIASES.keys + MODIFIER_ALIASES.values + KNOWN_MODIFIERS

    private fun calculateReps(raw: String?): Int {
        if (raw == null) return 0
        return raw.split("+").sumOf { it.trim().toIntOrNull() ?: 0 }
    }

    private fun levenshtein(lhs: CharSequence, rhs: CharSequence): Int {
        val lhsLen = lhs.length
        val rhsLen = rhs.length
        var costs = IntArray(rhsLen + 1) { it }
        var newCosts = IntArray(rhsLen + 1)
        for (i in 0 until lhsLen) {
            newCosts[0] = i + 1
            for (j in 0 until rhsLen) {
                val cost = if (lhs[i] == rhs[j]) 0 else 1
                newCosts[j + 1] = min(newCosts[j] + 1, min(costs[j + 1] + 1, costs[j] + cost))
            }
            val temp = costs
            costs = newCosts
            newCosts = temp
        }
        return costs[rhsLen]
    }

    /**
     * Real exercise words, body parts and gym terms that are not correction targets but must never
     * be "corrected" into a vocabulary word (#300: hip -> dip, rack -> back, side -> wide,
     * chin -> chinup, cheat -> chest, pulley -> pullup).
     */
    private val PROTECTED_WORDS = setOf(
        "hip", "hips", "rack", "thrust", "chin", "side", "rear", "front", "face", "sumo", "good", "morning",
        "pec", "deck", "split", "sissy", "goblet", "hammer", "preacher", "shrug", "upright", "bent", "over",
        "plank", "bridge", "kickback", "crossover", "pullover", "wrist", "farmer", "walk", "sled", "nordic",
        "donkey", "toe", "skull", "crusher", "arnold", "military", "overhead", "reverse", "landmine", "trap",
        "traps", "hex", "belt", "cossack", "spider", "drag", "zottman", "pendlay", "seal", "meadows", "ab",
        "abs", "wheel", "russian", "twist", "cheat", "pulley", "abduction", "adduction", "flat", "grip",
        "chest", "neck", "core", "oblique", "forearm", "upper", "lower", "inner", "outer", "front", "mid",
        "middle", "pause", "paused", "tempo", "deficit", "block", "pin", "board", "floor", "box", "jump",
        "squeeze", "lateral", "posterior", "anterior", "frontal", "glutes", "calves", "quads", "hamstrings",
        "lats", "delts", "pecs", "triceps", "biceps", "y", "w", "jm", "zercher", "jefferson", "hack",
        "pendulum", "belt", "lever", "plate", "loaded", "free", "weight", "bodyweight", "weighted", "band",
        "banded", "chain", "chains", "ring", "rings", "trx", "inverted", "renegade", "pallof", "woodchopper",
        "chopper", "curtsy", "goodmorning", "kneeling", "prone", "supine", "flexion", "rotation", "torso",
        "stair",
    )

    private val KNOWN_WORDS = VOCABULARY + PROTECTED_WORDS

    /** Tokens shorter than this are never spell-corrected: short real words sit one edit apart. */
    private val MIN_AUTOCORRECT_LENGTH = 5
    private val AUTOCORRECT_CACHE_SIZE = 512

    private val autocorrectCache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > AUTOCORRECT_CACHE_SIZE
    }

    /** True for known words and plurals that [singularize] turns back into a known word. */
    private fun isKnownWord(word: String): Boolean =
        word in KNOWN_WORDS ||
            (word.endsWith("ies") && word.dropLast(3) + "y" in KNOWN_WORDS) ||
            (word.endsWith("s") && word.dropLast(1) in KNOWN_WORDS)

    /** Same word up to a trailing plural `s`/`es` (tricep/triceps, crunches/crunch). */
    private fun sameStem(a: String, b: String): Boolean {
        fun stem(w: String) = w.removeSuffix("s").removeSuffix("e")
        return stem(a) == stem(b)
    }

    /** True when [replacement] only removes a plural ending from [original]; not a spelling fix. */
    internal fun isPluralNormalisation(original: String, replacement: String): Boolean =
        original != replacement && sameStem(original, replacement) && original.startsWith(replacement)

    /**
     * Spelling fix for one exercise-name token. Rules (#300):
     * - known words (vocabulary, protected real words, and their plurals) are kept;
     * - tokens under [MIN_AUTOCORRECT_LENGTH] letters or containing digits are kept;
     * - the correction must keep the first letter (first-letter swaps make different real words);
     * - the closest candidate must be unique; ties are left alone.
     * Results are memoized in a small LRU cache.
     */
    internal fun autocorrect(word: String): String {
        synchronized(autocorrectCache) { autocorrectCache[word]?.let { return it } }
        val corrected = computeAutocorrect(word)
        synchronized(autocorrectCache) { autocorrectCache[word] = corrected }
        return corrected
    }

    private fun computeAutocorrect(word: String): String {
        if (word.length < MIN_AUTOCORRECT_LENGTH || word.any { it.isDigit() } || isKnownWord(word)) return word
        var bestMatch = word
        var lowestDistance = Int.MAX_VALUE
        var tie = false
        for (term in VOCABULARY) {
            if (term.isEmpty() || term[0] != word[0]) continue
            val distance = levenshtein(word, term)
            val threshold = if (term.length > 5) 2 else 1
            if (distance > threshold) continue
            when {
                distance < lowestDistance -> {
                    lowestDistance = distance
                    bestMatch = term
                    tie = false
                }
                // tricep vs triceps is not a real tie: keep the first, as before #300.
                distance == lowestDistance && !sameStem(term, bestMatch) -> tie = true
            }
        }
        return if (tie) word else bestMatch
    }

    private fun singularize(text: String): String {
        val words = text.split(" ")
        return words.joinToString(" ") { word ->
            when {
                word in setOf("biceps", "triceps") -> word
                word.endsWith("ies") -> word.dropLast(3) + "y"
                word.endsWith("ss") -> word
                word.endsWith("s") -> word.dropLast(1)
                else -> word
            }
        }
    }

    private fun extractDetails(
        rawLine: String,
        rawMetadata: String,
        onAutocorrect: (original: String, replacement: String) -> Unit = { _, _ -> },
    ): Triple<String, String?, String?> {
        val rawLower = rawLine.trim().lowercase()
        val usesBarbellPrefix = rawLower.startsWith("bar ") &&
            !rawLower.contains("pushdown") &&
            !rawLower.contains("cable")

        var cleanedLine = rawLower
            .replace(parenNumberRegex, "")
            .replace(isolatedNumberRegex, "")
            .replace(plusNumberRegex, "")
            .trim()

        var tokens = cleanedLine.split(whitespaceRegex).toMutableList()
        val correctedTokens = tokens.map { token ->
            autocorrect(token).also {
                if (it != token && !isPluralNormalisation(token, it)) onAutocorrect(token, it)
            }
        }.toMutableList()
        tokens = correctedTokens

        val foundBrands = mutableSetOf<String>()
        val remainingTokensStep2 = mutableListOf<String>()
        for (token in tokens) {
            if (BRAND_ALIASES.containsKey(token)) {
                foundBrands.add(BRAND_ALIASES[token]!!)
            } else if (BRAND_ALIASES.values.any { it.equals(token, true) }) {
                foundBrands.add(BRAND_ALIASES.entries.first { it.value.equals(token, true) }.value)
            } else {
                remainingTokensStep2.add(token)
            }
        }
        tokens = remainingTokensStep2

        val foundModifiers = mutableSetOf<String>()
        val remainingTokensStep3 = mutableListOf<String>()
        for ((tokenIndex, token) in tokens.withIndex()) {
            when {
                token == "bar" && tokenIndex == 0 && usesBarbellPrefix -> foundModifiers.add("Barbell")
                token == "bar" -> foundModifiers.add("Straight Bar")
                MODIFIER_ALIASES.containsKey(token) -> foundModifiers.add(MODIFIER_ALIASES[token]!!)
                KNOWN_MODIFIERS.contains(token) -> {
                    val standardized = token.replaceFirstChar { it.titlecase() }
                    foundModifiers.add(standardized)
                }
                else -> remainingTokensStep3.add(token)
            }
        }
        tokens = remainingTokensStep3

        var coreName = tokens.joinToString(" ")
            .replace(nameSeparatorRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()

        coreName = singularize(coreName)

        if (CORE_MAPPINGS.containsKey(coreName)) {
            coreName = CORE_MAPPINGS[coreName]!!
        }

        val finalTokens = coreName.split(" ").filter { !NOISE_WORDS.contains(it) }
        coreName = finalTokens.joinToString(" ").replaceFirstChar { it.titlecase() }

        val brandStr = if (foundBrands.isNotEmpty()) foundBrands.joinToString(", ") else null
        val modStr = if (foundModifiers.isNotEmpty()) foundModifiers.joinToString(", ") else null

        return Triple(coreName, modStr, brandStr)
    }

    private fun extractTimes(rawMetadata: String): Pair<String?, String?> {
        if (rawMetadata.isBlank()) return Pair(null, null)
        val relMatch = relativeTimeRegex.find(rawMetadata)
        val relativeTime = relMatch?.groupValues?.get(1)
        var remaining = rawMetadata
        if (relMatch != null) remaining = remaining.replace(relMatch.value, "")
        val absMatch = absoluteTimeRegex.find(remaining)
        val absoluteTime = absMatch?.groupValues?.get(1)
        return Pair(relativeTime, absoluteTime)
    }

    private fun mergeMetadata(visibleMetadata: String, absoluteTime: String): String = when {
        visibleMetadata.isBlank() -> absoluteTime
        absoluteTime.isBlank() -> visibleMetadata
        else -> "$visibleMetadata $absoluteTime"
    }

    /** Parses [rawText] and returns only the sets. See [parse] for the diagnostics. */
    fun parseWorkout(
        rawText: String,
        defaultWeightUnit: String = "KG",
        rowMetadata: String? = null,
    ): List<ParsedSetDTO> = parse(rawText, defaultWeightUnit, rowMetadata).sets

    /**
     * Parses a workout note into typed sets. Every line that looks like a set either becomes a
     * set or a [ParseDiagnostic] explaining why it was not saved; every autocorrected name word
     * is reported too (#300, #301). The raw text is never changed.
     */
    fun parse(
        rawText: String,
        defaultWeightUnit: String = "KG",
        rowMetadata: String? = null,
    ): WorkoutParseResult {
        val results = mutableListOf<ParsedSetDTO>()
        val diagnostics = mutableListOf<ParseDiagnostic>()
        val fallbackWeightUnit = normalizeWeightUnit(defaultWeightUnit)

        var currentExerciseName = "Unknown"
        var currentRawExerciseName = "Unknown"
        var currentModifier: String? = null
        var currentBrand: String? = null
        var headerIndex: Int? = null
        var currentRelTime: String? = null
        var currentAbsTime: String? = null
        var currentWeight = 0f
        var currentWeightUnit = fallbackWeightUnit

        val metadata = parseNoteRowMetadata(rowMetadata?.takeIf(String::isNotBlank))
        val (lines, absoluteTimes, flags) = parseNoteTextWithMetadata(rawText, metadata)

        for ((index, line) in lines.withIndex()) {
            if (line.isBlank()) continue

            fun report(reason: ParseDiagnosticReason, original: String? = null, replacement: String? = null) {
                diagnostics += ParseDiagnostic(index, line, reason, original, replacement)
            }

            val matchResult = metadataStartRegex.find(line)
            val rawNamePart = if (matchResult != null) line.substring(0, matchResult.range.first) else line
            val visibleMetadataPart = if (matchResult != null) line.substring(matchResult.range.first) else ""
            val rawMetadataPart = mergeMetadata(visibleMetadataPart, absoluteTimes.getOrNull(index).orEmpty())
            val rowFlag = flags.getOrNull(index) ?: ExerciseFlag.BILATERAL

            val cleanLine = rawNamePart.trim()
            val lineContent = normalizeDecimalComma(cleanLine)

            val looksLikeSet = setLineStartRegex.matches(cleanLine) ||
                setLinePrefixRegex.matches(cleanLine) ||
                repsRegex.matcher(cleanLine).find() ||
                timedSetRegex.matcher(lineContent).matches() ||
                digitsOnlyLineRegex.matches(cleanLine) ||
                line.startsWith("    ")

            if (!looksLikeSet) {
                currentWeight = 0f
                currentWeightUnit = fallbackWeightUnit

                val (rel, abs) = extractTimes(rawMetadataPart)
                headerIndex = index
                currentRelTime = rel
                currentAbsTime = abs

                val (name, mod, brand) = extractDetails(cleanLine.withoutGear(), rawMetadataPart) { original, replacement ->
                    report(ParseDiagnosticReason.NAME_AUTOCORRECTED, original, replacement)
                }
                currentRawExerciseName = cleanLine
                currentExerciseName = name
                currentModifier = mod
                currentBrand = brand
            } else {
                val isCardio = CARDIO_EXERCISES.contains(currentExerciseName.lowercase())
                val isBodyweight = BODYWEIGHT_EXERCISES.contains(currentExerciseName.lowercase())

                var weight = 0f
                var weightUnit = fallbackWeightUnit
                var reps = 0
                var durationSeconds: Int? = null
                var firstSegment: Int? = null
                var rejection: ParseDiagnosticReason? = null

                val timedMatcher = timedSetRegex.matcher(lineContent)

                if (timedMatcher.matches()) {
                    durationSeconds = timedMatcher.group(1)?.toIntOrNull()?.takeIf { it > 0 }
                    if (durationSeconds == null) rejection = ParseDiagnosticReason.ZERO_DURATION
                    weight = timedMatcher.group(2)?.toFloatOrNull() ?: 0f
                    weightUnit = timedMatcher.group(3)?.let(::normalizeWeightUnit) ?: fallbackWeightUnit
                } else if (bareNumberRegex.matches(lineContent)) {
                    // A lone number counts as reps for cardio only (docs/EDITOR_BEHAVIOUR.md 4.5).
                    val wholeNumber = lineContent.toIntOrNull()
                    if (isCardio && wholeNumber != null && wholeNumber > 0) {
                        reps = wholeNumber
                    } else {
                        rejection = ParseDiagnosticReason.AMBIGUOUS_NUMBER
                    }
                } else {
                    var remainder = lineContent
                    val repsMatch = findReps(lineContent)
                    if (repsMatch != null) {
                        reps = calculateReps(repsMatch.first)
                        if ('+' in repsMatch.first) firstSegment = repsMatch.first.substringBefore('+').toIntOrNull()
                        remainder = lineContent.replaceFirst(repsMatch.second, "").trim()
                    }

                    if (reps > 0) {
                        val weightMatcher = weightRegex.matcher(remainder)
                        if (weightMatcher.find()) {
                            val found = weightMatcher.group(1)?.toFloatOrNull()
                            val explicitUnit = weightMatcher.group(2)
                            if (found != null) {
                                weight = found
                                weightUnit = explicitUnit?.let(::normalizeWeightUnit) ?: fallbackWeightUnit
                            }
                        }
                    } else {
                        rejection = ParseDiagnosticReason.UNRECOGNISED_SET
                    }
                }

                if (rejection == null && durationSeconds == null && weight > 0f) {
                    currentWeight = weight
                    currentWeightUnit = weightUnit
                }

                val finalWeight = when {
                    durationSeconds != null -> weight
                    isBodyweight && weight == 0f -> 0f
                    else -> currentWeight
                }
                val finalWeightUnit = when {
                    finalWeight <= 0f -> fallbackWeightUnit
                    durationSeconds != null -> weightUnit
                    else -> currentWeightUnit
                }
                val isUnilateralSet = rowFlag == ExerciseFlag.UNILATERAL || line.lowercase().contains("uni")

                if (rejection == null && durationSeconds == null && !isBodyweight && !isCardio && finalWeight <= 0f) {
                    rejection = ParseDiagnosticReason.MISSING_WEIGHT
                }

                if (rejection != null) {
                    report(rejection)
                } else {
                    val exerciseIdentity = ExerciseIdentityResolver.resolve(
                        rawName = currentRawExerciseName,
                        parsedName = currentExerciseName,
                        modifier = currentModifier,
                        brand = currentBrand,
                        isUnilateral = isUnilateralSet,
                    )

                    results.add(
                        ParsedSetDTO(
                            exerciseName = currentExerciseName,
                            weight = finalWeight,
                            weightUnit = finalWeightUnit,
                            reps = reps,
                            durationSeconds = durationSeconds,
                            isUnilateral = isUnilateralSet,
                            modifier = currentModifier,
                            brand = currentBrand,
                            relativeTime = setInterval.find(visibleMetadataPart)?.groupValues?.get(1),
                            absoluteTime = absoluteTimes.getOrNull(index)?.takeIf(String::isNotBlank),
                            headerIndex = headerIndex,
                            effort = metadata.getOrNull(index)?.effort,
                            firstRepSegment = firstSegment,
                            headerRelative = currentRelTime,
                            headerAbsolute = currentAbsTime,
                            measuredRestSeconds = metadata.getOrNull(index)?.timing?.restMillis?.let { (it / 1000).toInt() },
                            exerciseIdentity = exerciseIdentity,
                            rowOffsetSeconds = absoluteTimes.getOrNull(index)
                                ?.takeIf(String::isNotBlank)
                                ?.let(::parseDurationSeconds),
                        ),
                    )
                }
            }
        }
        return WorkoutParseResult(results, diagnostics)
    }

    /**
     * Finds the reps part of a set line and returns (raw reps, matched text). Reps-first `10x`
     * wins (the editor grammar); then `x10` (`x10 50`, `100kg x5`); then `10 reps`.
     */
    private fun findReps(line: String): Pair<String, String>? {
        for (pattern in listOf(repsCaptureRegex, repsAfterXRegex, repsWordRegex)) {
            val matcher = pattern.matcher(line)
            if (matcher.find()) return matcher.group(1) to matcher.group(0)
        }
        return null
    }
}
