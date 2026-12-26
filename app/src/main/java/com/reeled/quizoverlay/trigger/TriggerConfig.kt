package com.reeled.quizoverlay.trigger

object TriggerConfig {
    const val WARMUP_MS = 20 * 1000L                      // 20 seconds
    const val COOLDOWN_MS = 45 * 1000L                    // 45 seconds (Base/Wrong)
    const val INTERVAL_MS = 45 * 1000L                    // 45 seconds
    const val MAX_DAILY = 15
    const val POLLING_INTERVAL_MS = 30 * 1000L           // 30 seconds
    const val DISMISS_PENALTY_MS = 90 * 1000L            // +90s (2m 15s total if dismissed)
    const val CORRECT_ADDITIONAL_MS = 15 * 1000L         // +15s (60s total for correct answers)
    const val SESSION_BACKOFF_PER_QUIZ_MS = 10 * 1000L   // +10s per quiz shown today
    const val MIN_COOLDOWN_MS = 30 * 1000L               // 30 seconds
    
    val SUBJECTS = listOf(
        "math", "english", "science", "general", "animals", 
        "colors", "shapes", "food", "sounds", "counting", "sizes"
    )
    
    const val DIFFICULTY_EASY_UNTIL  = 2
    const val DIFFICULTY_MEDIUM_UNTIL = 4
}
