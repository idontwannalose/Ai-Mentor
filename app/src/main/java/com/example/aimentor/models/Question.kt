package com.example.aimentor.models

/**
 * Domain model representing an academic question submitted by a student (text or photo).
 */
data class Question(
    val id: Int = 0,
    val userId: Int,
    val content: String,
    val imageURL: String = "",
    val subject: String = detectSubjectFromText(content),
    val difficultyLevel: String = detectDifficultyFromText(content),
    val isBookmarked: Boolean = false,
    val createdAt: String = "",
    val answer: Answer? = null
) {
    val questionID: String
        get() = "Q-$id"

    // Phuong thuc detectSubject() theo Table 14
    fun detectSubject(): String = detectSubjectFromText(content)

    // Phuong thuc detectDifficulty() theo Table 14
    fun detectDifficulty(): String = detectDifficultyFromText(content)

    companion object {
        val SUBJECT_LIST = listOf(
            "Mathematics",
            "Science",
            "Programming",
            "History",
            "Languages"
        )

        fun detectSubjectFromText(text: String): String {
            val lower = text.lowercase()
            return when {
                listOf(
                    "math", "equation", "algebra", "calculus", "geometry", "integral",
                    "derivative", "matrix", "triangle", "quadratic", "toán", "phương trình",
                    "đạo hàm", "tích phân", "hình học", "x =", "f(x)", "+", "sin(", "cos("
                ).any { lower.contains(it) } -> "Mathematics"

                listOf(
                    "code", "kotlin", "java", "python", "algorithm", "function", "class",
                    "array", "loop", "sql", "sqlite", "android", "programming", "bug",
                    "lập trình", "thuật toán", "biến", "hàm", "mảng"
                ).any { lower.contains(it) } -> "Programming"

                listOf(
                    "physics", "chemistry", "biology", "atom", "force", "gravity", "energy",
                    "cell", "molecule", "newton", "reaction", "velocity", "vật lý", "hóa học",
                    "sinh học", "định luật", "nguyên tử", "năng lượng", "tế bào"
                ).any { lower.contains(it) } -> "Science"

                listOf(
                    "history", "war", "century", "dynasty", "revolution", "empire", "ancient",
                    "president", "king", "world war", "lịch sử", "chiến tranh", "triều đại",
                    "cách mạng", "thế kỷ"
                ).any { lower.contains(it) } -> "History"

                listOf(
                    "grammar", "english", "vocabulary", "tense", "sentence", "translate",
                    "essay", "verb", "noun", "adjective", "tiếng anh", "ngữ pháp", "từ vựng",
                    "dịch", "thì hiện tại", "thì quá khứ"
                ).any { lower.contains(it) } -> "Languages"

                else -> "Science"
            }
        }

        fun detectDifficultyFromText(text: String, educationLevel: String = "High School"): String {
            val lower = text.lowercase()
            val hasAdvancedTerms = listOf(
                "integral", "derivative", "quantum", "polymorphism", "dynamic programming",
                "thermodynamics", "tích phân", "đạo hàm", "đa hình", "quy hoạch động", "phức tạp"
            ).any { lower.contains(it) }

            return when {
                hasAdvancedTerms || educationLevel.equals("University", ignoreCase = true) && text.length > 90 -> "Hard"
                text.length < 35 && educationLevel.equals("Middle School", ignoreCase = true) -> "Easy"
                text.length > 120 -> "Hard"
                text.length < 40 -> "Easy"
                else -> "Medium"
            }
        }
    }
}
