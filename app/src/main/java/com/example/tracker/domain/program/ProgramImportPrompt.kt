package com.example.tracker.domain.program

import com.example.tracker.domain.model.ExerciseConfig
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.MuscleGroup
import java.time.DayOfWeek

/**
 * The prompt the user copies into any AI chat (Gemini, ChatGPT, Claude…). It makes the chat
 * interview them, let them pick a training system, and answer with a program in the format
 * [ProgramJson] reads. The prompt is in English, which models follow most reliably, and asks
 * the chat to talk to the user in their own language.
 */
object ProgramImportPrompt {

    /** A program in the import format; part of the prompt, and must always parse. */
    val EXAMPLE_JSON: String = """
        {
          "version": ${ProgramJson.VERSION},
          "name": "Upper / Lower",
          "days": [
            {
              "name": "Upper A",
              "weekday": "MONDAY",
              "exercises": [
                { "name": "Bench Press", "type": "WEIGHT_REPS", "muscleGroup": "CHEST", "sets": 4, "reps": 6, "weightKg": 60 },
                { "name": "Barbell Row", "type": "WEIGHT_REPS", "muscleGroup": "BACK", "sets": 4, "reps": 8, "weightKg": null }
              ]
            },
            {
              "name": "Lower A",
              "weekday": "TUESDAY",
              "exercises": [
                { "name": "Back Squat", "type": "WEIGHT_REPS", "muscleGroup": "LEGS", "sets": 4, "reps": 6, "weightKg": 80 },
                { "name": "Plank", "type": "DURATION", "muscleGroup": "CORE", "sets": 3, "durationSeconds": 45 }
              ]
            },
            {
              "name": "Conditioning",
              "weekday": null,
              "exercises": [
                { "name": "Farmer's Carry", "type": "DURATION", "muscleGroup": "ARMS", "sets": 3, "durationSeconds": 40 }
              ]
            }
          ]
        }
    """.trimIndent()

    /** The prompt, asking the chat to talk in [languageName] (an English name, e.g. "Arabic"). */
    fun build(languageName: String): String = """
        You are an experienced strength and conditioning coach. Help me build a personalised gym training program that I will import into my workout tracking app. Talk to me in $languageName, but keep the JSON keys and the enum values below exactly as written.

        STEP 1 — INTERVIEW ME
        Ask me short questions, a few at a time, and wait for my answers before moving on. Cover:
        - My main goal (e.g. muscle gain, strength, fat loss, general fitness, sport performance).
        - My experience level and how long I have been training consistently.
        - How many days per week I can train, which weekdays, and how long each session can be.
        - The equipment I have (full gym, home gym, dumbbells only, bodyweight only…).
        - Injuries, pain or exercises I want to avoid, and exercises I love.
        - Optionally my age, sex, body weight and current working weights, so you can suggest starting weights.
        Then ask me to choose a training system. Offer the ones that fit my answers, for example: Full Body, Upper/Lower, Push/Pull/Legs, Arnold split, Bro split (one muscle group per day), PHUL, PHAT, 5/3/1-style strength, GZCLP, or a custom split. Briefly explain each option and recommend one, but let me decide.

        STEP 2 — PROPOSE
        Summarise the plan in a few lines (days, focus of each day, sets and reps scheme) and ask if I want changes.

        STEP 3 — OUTPUT THE PROGRAM AS JSON
        When I confirm, reply with ONE JSON code block containing the whole program and nothing else inside the block. Follow this format exactly:
        - "version": always ${ProgramJson.VERSION}.
        - "name": the program's name.
        - "days": 1 to ${ProgramJson.MAX_DAYS} training days, in the order I should do them. Each day has:
          - "name": a short name, e.g. "Push" or "Upper A".
          - "weekday": one of ${DayOfWeek.entries.joinToString { "\"${it.name}\"" }}, or null for a day without a fixed weekday. Never use the same weekday twice. Rest days are simply not listed.
          - "exercises": 1 to ${ProgramJson.MAX_EXERCISES_PER_DAY} exercises in the order to do them. Each exercise has:
            - "name": a clear, common exercise name. Use exactly the same name every time the same exercise appears.
            - "type": "${ExerciseType.WEIGHT_REPS.name}" for exercises done for reps (with or without weight), or "${ExerciseType.DURATION.name}" for holds and timed work such as planks or carries.
            - "muscleGroup": the main body part, one of ${MuscleGroup.entries.joinToString { "\"${it.name}\"" }}, or null.
            - "sets": a whole number from 1 to ${ExerciseConfig.MAX_TARGET_SETS}.
            - For "${ExerciseType.WEIGHT_REPS.name}": "reps", one whole number (for a rep range use its top, e.g. 12 for 8-12), and "weightKg", a number in kilograms (convert from pounds if needed) or null when you don't know a good starting weight or the exercise is bodyweight.
            - For "${ExerciseType.DURATION.name}": "durationSeconds", a whole number of seconds per set.
        Use plain JSON numbers (not strings), no comments, and no trailing commas. Put rep ranges, rest times, tempo and progression advice in your message outside the JSON, not inside it.

        Example of the format:
        ```json
        $EXAMPLE_PLACEHOLDER
        ```

        After the JSON, tell me to copy it and paste it into the app's "Import with AI" screen. If I ask for changes later, reply with the complete updated JSON again.

        Start now with your first questions.
    """.trimIndent().replace(EXAMPLE_PLACEHOLDER, EXAMPLE_JSON)

    // Spliced in after trimIndent(), which a multi-line value inside the template would defeat.
    private const val EXAMPLE_PLACEHOLDER = "<example-json>"
}
