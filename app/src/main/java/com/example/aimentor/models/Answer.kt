package com.example.aimentor.models

data class Answer(
    val id: Int = 0,
    val questionId: Int,
    val content: String,
    val stepByStepExplanation: String,
    val keyConceptSummary: String,
    val simplifiedExplanation: String = "",
    val alternativeSolution: String = "",
    val commonMistakesWarning: String = "",
    val followUpQuestions: List<String> = emptyList(),
    val educationLevelApplied: String = "High School",
    val explanationStyleApplied: String = "Step-by-step",
    val isFromCache: Boolean = false,
    val responseTimeMs: Double = 0.0,
    val createdAt: String = ""
) {
    val answerID: String
        get() = "ANS-$id"

    fun generateAnswer(): String = content

    fun simplifyExplanation(): String {
        return if (simplifiedExplanation.isNotBlank()) {
            simplifiedExplanation
        } else {
            "Simplified ($educationLevelApplied): $content\nKey idea: $keyConceptSummary"
        }
    }

    fun provideAlternativeSolution(): String {
        return if (alternativeSolution.isNotBlank()) {
            alternativeSolution
        } else {
            "Alternative Approach:\n1. Verify the problem constraints using the core formula in Key Concepts.\n2. Work backwards from the final result to cross-check each intermediate step."
        }
    }
}
