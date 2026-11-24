package com.example.tracker.domain.program

import com.example.tracker.domain.model.ExerciseConfig
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.MuscleGroup
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.TUESDAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramJsonTest {

    @Test
    fun theExampleInThePromptIsAValidProgram() {
        val draft = valid(ProgramImportPrompt.EXAMPLE_JSON)

        assertEquals("Upper / Lower", draft.name)
        assertEquals(listOf("Upper A", "Lower A", "Conditioning"), draft.days.map { it.name })
        assertEquals(listOf(MONDAY, TUESDAY, null), draft.days.map { it.dayOfWeek })
        assertEquals(5, draft.exerciseCount)
    }

    @Test
    fun thePromptContainsTheExampleUnindented() {
        val prompt = ProgramImportPrompt.build("Arabic")

        assertTrue(prompt.contains(ProgramImportPrompt.EXAMPLE_JSON))
        assertTrue(prompt.contains("Talk to me in Arabic"))
        assertTrue(prompt.lines().first().startsWith("You are"))
    }

    @Test
    fun readsExercisesWithTheirTargets() {
        val draft = valid(program(exercises = """
            { "name": "Bench Press", "type": "WEIGHT_REPS", "muscleGroup": "CHEST", "sets": 4, "reps": 8, "weightKg": 62.5 },
            { "name": "Plank", "type": "DURATION", "muscleGroup": "core", "sets": 3, "durationSeconds": 45 }
        """))

        val (bench, plank) = draft.days.single().exercises
        assertEquals(
            ExerciseDraft("Bench Press", ExerciseType.WEIGHT_REPS, MuscleGroup.CHEST, ExerciseConfig(4, 8, 62.5, null)),
            bench,
        )
        assertEquals(
            ExerciseDraft("Plank", ExerciseType.DURATION, MuscleGroup.CORE, ExerciseConfig(3, null, null, 45)),
            plank,
        )
    }

    @Test
    fun toleratesWhatChatsTypicallyAddAroundAndInsideTheJson() {
        val text = """
            Here is your program:
            ```json
            { "name": "PPL", "comment": "ignored", "days": [ { "name": "Push", "weekday": "mon",
              "exercises": [ { "name": "Dips", "sets": "3", "reps": "10" } ] } ] }
            ```
            Copy it into the app!
        """.trimIndent()

        val draft = valid(text)

        val day = draft.days.single()
        assertEquals(MONDAY, day.dayOfWeek)
        assertEquals(ExerciseConfig(3, 10), day.exercises.single().config)
        assertEquals(ExerciseType.WEIGHT_REPS, day.exercises.single().type)
    }

    @Test
    fun fillsInDefaultsAndDropsTargetsThatDontFitTheType() {
        val draft = valid(program(exercises = """
            { "name": "Wall Sit", "durationSeconds": 60, "muscleGroup": "QUADS" },
            { "name": "Side Plank", "type": "DURATION", "reps": 10, "durationSeconds": 30 }
        """))

        val (wallSit, sidePlank) = draft.days.single().exercises
        assertEquals(ExerciseType.DURATION, wallSit.type)
        assertEquals(ExerciseConfig.DEFAULT_TARGET_SETS, wallSit.config.targetSets)
        assertNull(wallSit.muscleGroup)
        assertEquals(ExerciseConfig(targetDurationSeconds = 30), sidePlank.config)
    }

    @Test
    fun anyDayWeekdaysAreUnscheduled() {
        val draft = valid(program(weekday = "\"ANY\""))

        assertNull(draft.days.single().dayOfWeek)
    }

    @Test
    fun rejectsTextThatIsNotAProgram() {
        listOf("", "   ", "no json here", "{ \"name\": ", "[1, 2]", "{ \"days\": 5 }").forEach { text ->
            assertEquals(text, listOf(ProgramImportError.NotJson), errors(text))
        }
    }

    @Test
    fun rejectsNewerFormatVersions() {
        assertEquals(listOf(ProgramImportError.UnsupportedVersion(2)), errors("""{ "version": 2, "name": "X" }"""))
    }

    @Test
    fun reportsEveryProblemAtOnce() {
        val text = """
            { "name": " ", "days": [
              { "name": "Push", "weekday": "MONDAY", "exercises": [
                { "name": "", "sets": 3 },
                { "name": "Fly", "type": "CARDIO", "sets": 0, "reps": 0, "weightKg": -5 },
                { "name": "Hold", "type": "DURATION", "durationSeconds": 0 }
              ] },
              { "weekday": "Funday", "exercises": [ { "name": "Row" } ] },
              { "name": "Legs", "weekday": "monday", "exercises": [] }
            ] }
        """.trimIndent()

        assertEquals(
            listOf(
                ProgramImportError.MissingProgramName,
                ProgramImportError.MissingExerciseName("Push", 1),
                ProgramImportError.UnknownExerciseType("Fly", "CARDIO"),
                ProgramImportError.InvalidSets("Fly", ExerciseConfig.MAX_TARGET_SETS),
                ProgramImportError.InvalidReps("Fly"),
                ProgramImportError.InvalidWeight("Fly"),
                ProgramImportError.InvalidDuration("Hold"),
                ProgramImportError.MissingDayName(2),
                ProgramImportError.UnknownWeekday("#2", "Funday"),
                ProgramImportError.NoExercises("Legs"),
                ProgramImportError.DuplicateWeekday(MONDAY),
            ),
            errors(text),
        )
    }

    @Test
    fun rejectsProgramsWithoutDaysOrWithTooMany() {
        assertEquals(listOf(ProgramImportError.NoDays), errors("""{ "name": "Empty", "days": [] }"""))

        val day = """{ "name": "D", "exercises": [ { "name": "Squat" } ] }"""
        val tooMany = """{ "name": "Big", "days": [ ${List(ProgramJson.MAX_DAYS + 1) { day }.joinToString()} ] }"""
        assertEquals(listOf(ProgramImportError.TooManyDays(ProgramJson.MAX_DAYS)), errors(tooMany))
    }

    @Test
    fun rejectsDaysWithTooManyExercises() {
        val exercises = List(ProgramJson.MAX_EXERCISES_PER_DAY + 1) { """{ "name": "E$it" }""" }.joinToString()

        assertEquals(
            listOf(ProgramImportError.TooManyExercises("Push", ProgramJson.MAX_EXERCISES_PER_DAY)),
            errors(program(exercises = exercises)),
        )
    }

    private fun program(
        exercises: String = """{ "name": "Squat", "sets": 3, "reps": 5 }""",
        weekday: String = "\"MONDAY\"",
    ) = """{ "name": "Test", "days": [ { "name": "Push", "weekday": $weekday, "exercises": [ $exercises ] } ] }"""

    private fun valid(text: String): ProgramDraft {
        val result = ProgramJson.parse(text)
        check(result is ProgramJsonResult.Valid) { "Expected a valid program but got $result" }
        return result.draft
    }

    private fun errors(text: String): List<ProgramImportError> {
        val result = ProgramJson.parse(text)
        check(result is ProgramJsonResult.Invalid) { "Expected errors but got $result" }
        return result.errors
    }
}
