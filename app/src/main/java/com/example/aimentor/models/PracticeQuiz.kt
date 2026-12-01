package com.example.aimentor.models

/**
 * Lop PracticeQuiz (Table 19 & Table 20) va QuizQuestion (Table 21 & Table 22)
 */
data class QuizQuestion(
    val id: Int = 0,
    val quizId: Int = 0,
    val questionText: String,
    val questionType: String = "Multiple Choice", // Multiple Choice, Fill-in-the-blank
    val options: List<String> = emptyList(),
    val correctAnswer: String,
    var userAnswer: String = "",
    val explanation: String = ""
) {
    val quizQuestionID: String
        get() = "QQ-$id"

    // Kiem tra dap an cho ca Multiple Choice, Fill-in-the-blank va Short Answer
    fun checkAnswer(candidate: String = userAnswer): Boolean {
        val cleanCandidate = candidate.trim()
        val cleanCorrect = correctAnswer.trim()
        if (cleanCandidate.isEmpty()) return false
        if (cleanCandidate.equals(cleanCorrect, ignoreCase = true)) return true

        // Cho phep Short Answer linh hoat khi chua day du tu khoa chinh cua dap an
        if (questionType.equals("Short Answer", ignoreCase = true)) {
            val candLower = cleanCandidate.lowercase()
            val corrLower = cleanCorrect.lowercase()
            if (candLower.contains(corrLower) || (candLower.length >= 4 && corrLower.contains(candLower))) {
                return true
            }
            val keyTokens = corrLower.split(Regex("[^a-z0-9à-ỹ]+")).filter { it.length >= 4 }
            if (keyTokens.isNotEmpty() && keyTokens.all { candLower.contains(it) }) {
                return true
            }
        }
        return false
    }
}

data class PracticeQuiz(
    val id: Int = 0,
    val userId: Int,
    val subject: String,
    val difficultyLevel: String,
    var score: Int = 0,
    val totalQuestions: Int = 0,
    var accuracyRate: Double = 0.0,
    val createdAt: String = "",
    val questions: List<QuizQuestion> = emptyList()
) {
    val quizID: String
        get() = "QUIZ-$id"

    // Phuong thuc generateQuiz() theo Table 20
    fun generateQuiz(): List<QuizQuestion> = questions

    // Phuong thuc evaluateAnswer() theo Table 20
    fun evaluateAnswer(): Int {
        if (questions.isEmpty()) return 0
        val correctCount = questions.count { it.checkAnswer() }
        score = correctCount
        accuracyRate = (correctCount.toDouble() / questions.size.toDouble()) * 100.0
        return correctCount
    }

    // Phuong thuc provideFeedback() theo Table 20
    fun provideFeedback(): String {
        val total = if (questions.isNotEmpty()) questions.size else totalQuestions
        val pct = String.format("%.0f", accuracyRate)
        return when {
            accuracyRate >= 80.0 -> "Excellent work! You scored $score/$total ($pct%) in $subject."
            accuracyRate >= 50.0 -> "Good effort! You scored $score/$total ($pct%). Review the missed concepts in $subject."
            else -> "You scored $score/$total ($pct%). Don't worry—ask AI Study Mentor for a step-by-step review on $subject!"
        }
    }
}
