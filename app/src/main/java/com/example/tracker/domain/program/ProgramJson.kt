package com.example.tracker.domain.program

import com.example.tracker.domain.model.ExerciseConfig
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.MuscleGroup
import java.time.DayOfWeek
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Reads a program from the JSON format [ProgramImportPrompt] asks an AI chat to write:
 *
 * ```
 * { "version": 1, "name": "…", "days": [
 *     { "name": "…", "weekday": "MONDAY" | null, "exercises": [
 *         { "name": "…", "type": "WEIGHT_REPS" | "DURATION", "muscleGroup": "CHEST" | … | null,
 *           "sets": 3, "reps": 8, "weightKg": 60.0, "durationSeconds": 45 } ] } ] }
 * ```
 *
 * It is forgiving where chats tend to slip (text or a code fence around the JSON, unknown
 * keys, numbers in quotes, lower-case names) and strict about anything that would make a
 * wrong program. Every problem found is reported, not just the first.
 */
object ProgramJson {
    const val VERSION = 1
    const val MAX_DAYS = 14
    const val MAX_EXERCISES_PER_DAY = 30

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(text: String): ProgramJsonResult {
        if (text.isBlank()) return ProgramJsonResult.Invalid(listOf(ProgramImportError.NotJson))
        val dto = try {
            json.decodeFromString(ProgramDto.serializer(), extractObject(text))
        } catch (_: SerializationException) {
            return ProgramJsonResult.Invalid(listOf(ProgramImportError.NotJson))
        } catch (_: IllegalArgumentException) {
            return ProgramJsonResult.Invalid(listOf(ProgramImportError.NotJson))
        }
        return DraftReader().read(dto)
    }

    /** The outermost `{…}`, dropping whatever a chat wrapped around it. */
    private fun extractObject(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start in 0 until end) text.substring(start, end + 1) else text
    }
}

sealed interface ProgramJsonResult {
    data class Valid(val draft: ProgramDraft) : ProgramJsonResult

    /** Never empty. */
    data class Invalid(val errors: List<ProgramImportError>) : ProgramJsonResult
}

/**
 * Why pasted JSON can't become a program. Days and exercises are named as the JSON names
 * them, or by their 1-based number when it doesn't.
 */
sealed interface ProgramImportError {
    /** Not JSON, or not shaped like a program at all. */
    data object NotJson : ProgramImportError
    data class UnsupportedVersion(val version: Int) : ProgramImportError
    data object MissingProgramName : ProgramImportError
    data object NoDays : ProgramImportError
    data class TooManyDays(val max: Int) : ProgramImportError
    data class MissingDayName(val dayNumber: Int) : ProgramImportError
    data class UnknownWeekday(val day: String, val value: String) : ProgramImportError
    data class DuplicateWeekday(val weekday: DayOfWeek) : ProgramImportError
    data class NoExercises(val day: String) : ProgramImportError
    data class TooManyExercises(val day: String, val max: Int) : ProgramImportError
    data class MissingExerciseName(val day: String, val exerciseNumber: Int) : ProgramImportError
    data class UnknownExerciseType(val exercise: String, val value: String) : ProgramImportError
    data class InvalidSets(val exercise: String, val max: Int) : ProgramImportError
    data class InvalidReps(val exercise: String) : ProgramImportError
    data class InvalidWeight(val exercise: String) : ProgramImportError
    data class InvalidDuration(val exercise: String) : ProgramImportError
}

/** Turns the decoded JSON into a [ProgramDraft], collecting every problem on the way. */
private class DraftReader {
    private val errors = mutableListOf<ProgramImportError>()

    fun read(dto: ProgramDto): ProgramJsonResult {
        if (dto.version != null && dto.version > ProgramJson.VERSION) {
            return ProgramJsonResult.Invalid(listOf(ProgramImportError.UnsupportedVersion(dto.version)))
        }
        val name = dto.name?.trim().orEmpty()
        if (name.isEmpty()) errors += ProgramImportError.MissingProgramName
        val dayDtos = dto.days.orEmpty()
        when {
            dayDtos.isEmpty() -> errors += ProgramImportError.NoDays
            dayDtos.size > ProgramJson.MAX_DAYS -> errors += ProgramImportError.TooManyDays(ProgramJson.MAX_DAYS)
        }
        val days = dayDtos.mapIndexed { index, day -> readDay(day, dayNumber = index + 1) }
        days.mapNotNull { it.dayOfWeek }
            .groupingBy { it }.eachCount()
            .filterValues { it > 1 }.keys.sorted()
            .forEach { errors += ProgramImportError.DuplicateWeekday(it) }
        return if (errors.isEmpty()) {
            ProgramJsonResult.Valid(ProgramDraft(name, days))
        } else {
            ProgramJsonResult.Invalid(errors.toList())
        }
    }

    private fun readDay(dto: DayDto, dayNumber: Int): DayDraft {
        val name = dto.name?.trim().orEmpty()
        if (name.isEmpty()) errors += ProgramImportError.MissingDayName(dayNumber)
        val label = name.ifEmpty { dayNumber.toString() }
        val exerciseDtos = dto.exercises.orEmpty()
        when {
            exerciseDtos.isEmpty() -> errors += ProgramImportError.NoExercises(label)
            exerciseDtos.size > ProgramJson.MAX_EXERCISES_PER_DAY ->
                errors += ProgramImportError.TooManyExercises(label, ProgramJson.MAX_EXERCISES_PER_DAY)
        }
        return DayDraft(
            name = name,
            dayOfWeek = readWeekday(dto.weekday, label),
            exercises = exerciseDtos.mapIndexed { index, exercise -> readExercise(exercise, label, index + 1) },
        )
    }

    private fun readWeekday(value: String?, day: String): DayOfWeek? {
        val key = value?.trim()?.uppercase().orEmpty()
        if (key.isEmpty() || key in ANY_DAY) return null
        val weekday = DayOfWeek.entries.firstOrNull { it.name == key || it.name.take(WEEKDAY_ABBREVIATION) == key }
        if (weekday == null) errors += ProgramImportError.UnknownWeekday(day, value.orEmpty())
        return weekday
    }

    private fun readExercise(dto: ExerciseDto, day: String, exerciseNumber: Int): ExerciseDraft {
        val name = dto.name?.trim().orEmpty()
        if (name.isEmpty()) errors += ProgramImportError.MissingExerciseName(day, exerciseNumber)
        val label = name.ifEmpty { "$day #$exerciseNumber" }
        val type = readType(dto, label)
        val sets = dto.sets ?: ExerciseConfig.DEFAULT_TARGET_SETS
        if (sets !in 1..ExerciseConfig.MAX_TARGET_SETS) {
            errors += ProgramImportError.InvalidSets(label, ExerciseConfig.MAX_TARGET_SETS)
        }
        if (dto.reps != null && dto.reps < 1) errors += ProgramImportError.InvalidReps(label)
        if (dto.weightKg != null && (dto.weightKg < 0.0 || !dto.weightKg.isFinite())) {
            errors += ProgramImportError.InvalidWeight(label)
        }
        if (dto.durationSeconds != null && dto.durationSeconds < 1) errors += ProgramImportError.InvalidDuration(label)
        val config = ExerciseConfig(
            targetSets = sets,
            targetReps = dto.reps,
            targetWeightKg = dto.weightKg,
            targetDurationSeconds = dto.durationSeconds,
        ).forType(type)
        return ExerciseDraft(name, type, readMuscleGroup(dto.muscleGroup), config)
    }

    /** A missing type is a hold when only a duration is given, otherwise weight × reps. */
    private fun readType(dto: ExerciseDto, exercise: String): ExerciseType {
        val key = dto.type?.trim()?.uppercase().orEmpty()
        if (key.isEmpty()) {
            val isHold = dto.durationSeconds != null && dto.reps == null
            return if (isHold) ExerciseType.DURATION else ExerciseType.WEIGHT_REPS
        }
        return ExerciseType.entries.firstOrNull { it.name == key } ?: ExerciseType.WEIGHT_REPS.also {
            errors += ProgramImportError.UnknownExerciseType(exercise, dto.type.orEmpty())
        }
    }

    /** Optional, so a group the app doesn't know is left for the user to set. */
    private fun readMuscleGroup(value: String?): MuscleGroup? {
        val key = value?.trim()?.uppercase() ?: return null
        return MuscleGroup.entries.firstOrNull { it.name == key }
    }

    private companion object {
        val ANY_DAY = setOf("ANY", "NONE", "NULL", "FLEXIBLE")
        const val WEEKDAY_ABBREVIATION = 3
    }
}

@Serializable
private class ProgramDto(
    val version: Int? = null,
    val name: String? = null,
    val days: List<DayDto>? = null,
)

@Serializable
private class DayDto(
    val name: String? = null,
    val weekday: String? = null,
    val exercises: List<ExerciseDto>? = null,
)

@Serializable
private class ExerciseDto(
    val name: String? = null,
    val type: String? = null,
    val muscleGroup: String? = null,
    val sets: Int? = null,
    val reps: Int? = null,
    val weightKg: Double? = null,
    val durationSeconds: Int? = null,
)
