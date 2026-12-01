package com.example.aimentor.models

/**
 * Lop ProgressTracker (Table 23 & Table 24) va Gamification (Table 25 & Table 26)
 */
data class ProgressTracker(
    val userId: Int,
    var totalQuestionsAsked: Int = 0,
    var quizAccuracyRate: Double = 0.0,
    var timeSpentLearning: Double = 0.0,
    var mostStudiedSubject: String = "N/A",
    val subjectCounts: Map<String, Int> = emptyMap(),
    val totalQuizzesTaken: Int = 0,
    val bookmarkedCount: Int = 0
) {
    val trackerID: String
        get() = "TRK-$userId"

    // Phuong thuc updateProgress() theo Table 24
    fun updateProgress(newQuestionsCount: Int, newAccuracy: Double, additionalMinutes: Double) {
        totalQuestionsAsked = newQuestionsCount
        quizAccuracyRate = newAccuracy
        timeSpentLearning += additionalMinutes
    }

    // Phuong thuc calculateAccuracy() theo Table 24
    fun calculateAccuracy(accuracies: List<Double>): Double {
        if (accuracies.isEmpty()) return 0.0
        quizAccuracyRate = accuracies.average()
        return quizAccuracyRate
    }

    // Phuong thuc generateStatistics() theo Table 24
    fun generateStatistics(): String {
        if (totalQuestionsAsked == 0 && totalQuizzesTaken == 0) {
            return "Welcome to AI Study Mentor! Ask your first academic question or take a practice quiz to unlock personalized AI learning insights."
        }
        val accText = String.format("%.1f%%", quizAccuracyRate)
        val insight1 = if (mostStudiedSubject != "N/A") {
            "• You frequently ask questions about $mostStudiedSubject."
        } else {
            "• Explore different subjects to discover your strengths."
        }
        val insight2 = when {
            totalQuizzesTaken == 0 -> "• Take a short practice quiz to measure your retention accuracy!"
            quizAccuracyRate >= 75.0 -> "• Your accuracy in practice quizzes ($accText) is strong! Ready for harder challenges."
            else -> "• Your current quiz accuracy is $accText. Review your bookmarked step-by-step explanations to boost your score."
        }
        return "$insight1\n$insight2"
    }
}

data class Gamification(
    var xpEarned: Int = 0,
    var level: Int = 1,
    val badges: MutableList<String> = mutableListOf("Newcomer")
) {
    companion object {
        const val XP_PER_LEVEL = 100
        const val XP_ASK_QUESTION = 15
        const val XP_REVIEW_SIMPLIFY = 5
        const val XP_BOOKMARK = 5
        const val XP_COMPLETE_QUIZ_BASE = 20
        const val XP_PER_CORRECT_ANSWER = 10
    }

    // Phuong thuc addXP() theo Table 26 - tra ve true neu len cap (Level Up)
    fun addXP(points: Int): Boolean {
        val oldLevel = level
        xpEarned += points
        levelUp()
        unlockRewards()
        return level > oldLevel
    }

    // Phuong thuc levelUp() theo Table 26
    fun levelUp(): Int {
        level = (xpEarned / XP_PER_LEVEL) + 1
        return level
    }

    // Phuong thuc unlockRewards() theo Table 26
    fun unlockRewards(totalQuestions: Int = 0, quizAccuracy: Double = 0.0): List<String> {
        if (!badges.contains("Newcomer")) badges.add("Newcomer")
        if (xpEarned >= 15 || totalQuestions >= 1) {
            if (!badges.contains("Curious Mind")) badges.add("Curious Mind")
        }
        if (xpEarned >= 100 || level >= 2) {
            if (!badges.contains("Rising Scholar (Lv.2)")) badges.add("Rising Scholar (Lv.2)")
        }
        if (xpEarned >= 250 || level >= 3) {
            if (!badges.contains("AI Master (Lv.3)")) badges.add("AI Master (Lv.3)")
        }
        if (quizAccuracy >= 80.0) {
            if (!badges.contains("Quiz Champion")) badges.add("Quiz Champion")
        }
        return badges
    }

    fun getAvatarTitle(): String {
        return when {
            level >= 5 -> "Grand AI Scholar (Golden Theme Unlocked)"
            level >= 3 -> "Senior Mentor Apprentice (Ocean Theme Unlocked)"
            level >= 2 -> "Active Explorer (Emerald Avatar Unlocked)"
            else -> "Novice Student (Default Theme)"
        }
    }

    fun xpProgressInCurrentLevel(): Int = xpEarned % XP_PER_LEVEL
}
