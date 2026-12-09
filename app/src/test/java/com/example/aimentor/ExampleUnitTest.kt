package com.example.aimentor

import com.example.aimentor.models.Gamification
import com.example.aimentor.models.PracticeQuiz
import com.example.aimentor.models.ProgressTracker
import com.example.aimentor.models.Question
import com.example.aimentor.models.QuizQuestion
import com.example.aimentor.utils.MathTextFormatter
import com.example.aimentor.utils.SecurityHelper
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun aesEncryption_roundTripsPlainTextAccurately() {
        val secret = "0912345678 - Quadratic Formula Step-by-Step"
        val encrypted = SecurityHelper.encryptData(secret)
        assertTrue(encrypted.startsWith("ENC:"))
        assertNotEquals(secret, encrypted)
        assertEquals(secret, SecurityHelper.decryptData(encrypted))
    }

    @Test
    fun shortAnswerQuizGrading_acceptsConciseConceptAnswers() {
        val shortQ = QuizQuestion(
            questionText = "Name the OOP principle of hiding internal fields.",
            questionType = "Short Answer",
            correctAnswer = "Encapsulation",
            userAnswer = "It is encapsulation"
        )
        assertTrue(shortQ.checkAnswer())
    }

    @Test
    fun passwordStrengthValidation_worksCorrectly() {
        assertFalse(SecurityHelper.validatePasswordStrength("12345").first)
        assertFalse(SecurityHelper.validatePasswordStrength("abcdef").first)
        assertTrue(SecurityHelper.validatePasswordStrength("abc123").first)
    }

    @Test
    fun passwordHash_isDeterministicSha256() {
        val hash1 = SecurityHelper.hashPassword("Student123")
        val hash2 = SecurityHelper.hashPassword("Student123")
        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
        assertNotEquals("Student123", hash1)
    }

    @Test
    fun abuseDetection_blocksSpamAndRestrictedKeywords() {
        assertTrue(SecurityHelper.detectAbuseOrInappropriateContent("aaaaaaaaaaaaaaaaaa").first)
        assertTrue(SecurityHelper.detectAbuseOrInappropriateContent("how to cheat exam fast").first)
        assertFalse(SecurityHelper.detectAbuseOrInappropriateContent("Solve 2x + 6 = 14").first)
    }

    @Test
    fun question_detectsSubjectAndDifficulty() {
        val mathQ = Question(userId = 1, content = "Solve quadratic equation x^2 - 5x + 6 = 0")
        assertEquals("Mathematics", mathQ.detectSubject())

        val codeQ = Question(userId = 1, content = "Explain OOP polymorphism in Kotlin")
        assertEquals("Programming", codeQ.detectSubject())
    }

    @Test
    fun practiceQuiz_evaluatesScoreAndAccuracy() {
        val q1 = QuizQuestion(questionText = "2 + 2?", correctAnswer = "4", userAnswer = "4")
        val q2 = QuizQuestion(questionText = "Keyword for read-only in Kotlin?", questionType = "Fill-in-the-blank", correctAnswer = "val", userAnswer = "VAL")
        val q3 = QuizQuestion(questionText = "3 * 3?", correctAnswer = "9", userAnswer = "6")
        val quiz = PracticeQuiz(
            userId = 1,
            subject = "Programming",
            difficultyLevel = "Medium",
            questions = listOf(q1, q2, q3)
        )
        val correct = quiz.evaluateAnswer()
        assertEquals(2, correct)
        assertEquals(66.66, quiz.accuracyRate, 0.5)
    }

    @Test
    fun gamification_levelsUpAndUnlocksBadges() {
        val gam = Gamification(xpEarned = 90, level = 1)
        val leveledUp = gam.addXP(25)
        assertTrue(leveledUp)
        assertEquals(2, gam.level)
        assertTrue(gam.badges.contains("Rising Scholar (Lv.2)"))
    }

    @Test
    fun progressTracker_handlesEmptyStateAndInsights() {
        val emptyTracker = ProgressTracker(userId = 1)
        assertTrue(emptyTracker.generateStatistics().contains("Welcome to AI Study Mentor"))

        val activeTracker = ProgressTracker(
            userId = 1,
            totalQuestionsAsked = 5,
            quizAccuracyRate = 85.0,
            mostStudiedSubject = "Mathematics",
            totalQuizzesTaken = 2
        )
        assertTrue(activeTracker.generateStatistics().contains("Mathematics"))
    }

    @Test
    fun mathTextFormatter_convertsLatexExponentsSubscriptsAndFractionsCleanly() {
        val raw = """Solve ${'$'}x^2 - 5x + 6 = 0${'$'} using \Delta = b^2 - 4ac: x_1 = \frac{5 - \sqrt{1}}{2} = 2, H_2SO_4, and keep `user_id` intact."""
        val formatted = MathTextFormatter.toCleanMathString(raw)
        assertTrue(formatted.contains("x² - 5x + 6 = 0"))
        assertTrue(formatted.contains("Δ = b² - 4ac"))
        assertTrue(formatted.contains("x₁ = (5 - √1) / 2 = 2"))
        assertTrue(formatted.contains("H₂SO₄"))
        assertTrue(formatted.contains("`user_id`"))
        assertFalse(formatted.contains("$"))
        assertFalse(formatted.contains("\\frac"))
    }

    @Test
    fun mathTextFormatter_sanitizesUnescapedLatexInsideJsonStrings() {
        val rawJson = """{"step":"Compute \Delta = b^2 \times 4 and \frac{a}{b} \neq 0\nStep 2: Done"}"""
        val safeJson = MathTextFormatter.sanitizeJsonLatexEscapes(rawJson)
        assertTrue(safeJson.contains("\\\\Delta"))
        assertTrue(safeJson.contains("\\\\times"))
        assertTrue(safeJson.contains("\\\\frac"))
        assertTrue(safeJson.contains("\\\\neq"))
        assertTrue(safeJson.contains("\\nStep 2"))
    }
}