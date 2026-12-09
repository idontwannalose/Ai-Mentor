package com.example.aimentor.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.example.aimentor.models.Answer
import com.example.aimentor.models.Gamification
import com.example.aimentor.models.ProgressTracker
import com.example.aimentor.models.Question
import com.example.aimentor.models.QuizQuestion
import com.example.aimentor.repositories.StudyRepository
import com.example.aimentor.repositories.UserRepository
import com.example.aimentor.utils.MathTextFormatter
import com.example.aimentor.utils.SecurityHelper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.sqrt

class AIEngine(context: Context) {

    private val appContext: Context = context.applicationContext
    var modelName: String = "Gemini 3.5 Flash"
        private set
    val apiProvider: String = "Google"
    var responseTime: Double = 0.0
        private set

    private val studyRepository = StudyRepository(context.applicationContext)
    private val userRepository = UserRepository(context.applicationContext)
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    data class GenerationOutcome(
        val savedQuestion: Question,
        val xpAwarded: Int,
        val leveledUp: Boolean,
        val newLevel: Int,
        val isFromCache: Boolean,
        val sourceLabel: String
    )

    // 1. Phuong thuc analyzeQuestion() theo Table 18
    fun analyzeQuestion(questionText: String, educationLevel: String): Pair<String, String> {
        val subject = Question.detectSubjectFromText(questionText)
        val difficulty = Question.detectDifficultyFromText(questionText, educationLevel)
        return Pair(subject, difficulty)
    }

    // 2. Phuong thuc generateAnswer() theo Table 18 (co Security Check, Local Cache 0 API Cost, Prompt theo Education Level)
    fun generateAnswer(
        userId: Int,
        rawQuestion: String,
        imageUrl: String = "",
        educationLevel: String = "High School",
        explanationStyle: String = "Step-by-step",
        geminiApiKey: String = "",
        onResult: (Result<GenerationOutcome>) -> Unit
    ) {
        val cleanedQuery = rawQuestion.trim()

        // Buoc 1: Security System Actor - Abuse Detection & Content Prevention
        val (isFlagged, securityMessage) = SecurityHelper.detectAbuseOrInappropriateContent(cleanedQuery)
        if (isFlagged) {
            mainHandler.post {
                onResult(Result.failure(IllegalArgumentException(securityMessage)))
            }
            return
        }

        executor.execute {
            val startNano = System.nanoTime()
            try {
                val (subject, difficulty) = analyzeQuestion(cleanedQuery, educationLevel)

                // Buoc 2: AI Cost Management - Kiem tra Local SQLite Cache truoc khi goi AI
                val cachedAnswer = studyRepository.findCachedAnswer(cleanedQuery, educationLevel)
                if (cachedAnswer != null) {
                    val elapsedMs = ((System.nanoTime() - startNano) / 1_000_000.0).coerceAtLeast(3.2)
                    responseTime = elapsedMs

                    val questionObj = Question(
                        userId = userId,
                        content = cleanedQuery,
                        imageURL = imageUrl,
                        subject = subject,
                        difficultyLevel = difficulty,
                        isBookmarked = false
                    )
                    val reusedAnswer = cachedAnswer.copy(
                        id = 0,
                        questionId = 0,
                        explanationStyleApplied = explanationStyle,
                        isFromCache = true,
                        responseTimeMs = elapsedMs
                    )
                    val savedQuestion = studyRepository.saveQuestionWithAnswer(questionObj, reusedAnswer)
                    val tracker = studyRepository.getProgressTracker(userId)
                    val (updatedUser, leveledUp) = userRepository.awardXP(
                        userId = userId,
                        points = Gamification.XP_ASK_QUESTION,
                        totalQuestions = tracker.totalQuestionsAsked,
                        quizAccuracy = tracker.quizAccuracyRate
                    )
                    val outcome = GenerationOutcome(
                        savedQuestion = savedQuestion,
                        xpAwarded = Gamification.XP_ASK_QUESTION,
                        leveledUp = leveledUp,
                        newLevel = updatedUser?.level ?: 1,
                        isFromCache = true,
                        sourceLabel = "Loaded from Local Cache (0 API Cost)"
                    )
                    mainHandler.post { onResult(Result.success(outcome)) }
                    return@execute
                }

                // Buoc 3: Goi Google Gemini API (neu nguoi dung cau hinh API Key) hoac Built-in Academic Mentor Engine
                var usedRemoteGemini = false
                var detectedSubject = subject
                var detectedDifficulty = difficulty

                val generatedAnswer: Answer = if (geminiApiKey.isNotBlank()) {
                    try {
                        val (remoteAns, remoteSubjDiff) = callGeminiApi(
                            apiKey = geminiApiKey,
                            questionText = cleanedQuery,
                            imageUrl = imageUrl,
                            fallbackSubject = subject,
                            fallbackDifficulty = difficulty,
                            educationLevel = educationLevel,
                            explanationStyle = explanationStyle
                        )
                        detectedSubject = remoteSubjDiff.first
                        detectedDifficulty = remoteSubjDiff.second
                        usedRemoteGemini = true
                        remoteAns
                    } catch (_: Exception) {
                        // Graceful fallback khi mat mang hoac API timeout (Risk Management trong Test Plan)
                        generateLocalAdaptiveAnswer(
                            questionText = cleanedQuery,
                            subject = subject,
                            difficulty = difficulty,
                            educationLevel = educationLevel,
                            explanationStyle = explanationStyle
                        )
                    }
                } else {
                    // Mo phong do tre xu ly ngan de UX tu nhien
                    Thread.sleep(280)
                    generateLocalAdaptiveAnswer(
                        questionText = cleanedQuery,
                        subject = subject,
                        difficulty = difficulty,
                        educationLevel = educationLevel,
                        explanationStyle = explanationStyle
                    )
                }

                val elapsedMs = ((System.nanoTime() - startNano) / 1_000_000.0).coerceAtLeast(18.0)
                responseTime = elapsedMs

                val questionObj = Question(
                    userId = userId,
                    content = cleanedQuery,
                    imageURL = imageUrl,
                    subject = detectedSubject,
                    difficultyLevel = detectedDifficulty,
                    isBookmarked = false
                )
                val finalAnswer = generatedAnswer.copy(
                    educationLevelApplied = educationLevel,
                    explanationStyleApplied = explanationStyle,
                    isFromCache = false,
                    responseTimeMs = elapsedMs
                )

                // Buoc 4: Luu Question + Answer (Composition 1-1) vao SQLite de xem Offline & lam Cache cho lan sau
                val savedQuestion = studyRepository.saveQuestionWithAnswer(questionObj, finalAnswer)

                // Buoc 5: Cong XP & cap nhat Gamification
                val tracker = studyRepository.getProgressTracker(userId)
                val (updatedUser, leveledUp) = userRepository.awardXP(
                    userId = userId,
                    points = Gamification.XP_ASK_QUESTION,
                    totalQuestions = tracker.totalQuestionsAsked,
                    quizAccuracy = tracker.quizAccuracyRate
                )

                val sourceText = if (usedRemoteGemini) {
                    "$apiProvider $modelName (Live API)"
                } else {
                    "$modelName Mentor Engine"
                }

                val outcome = GenerationOutcome(
                    savedQuestion = savedQuestion,
                    xpAwarded = Gamification.XP_ASK_QUESTION,
                    leveledUp = leveledUp,
                    newLevel = updatedUser?.level ?: 1,
                    isFromCache = false,
                    sourceLabel = sourceText
                )
                mainHandler.post { onResult(Result.success(outcome)) }
            } catch (e: Exception) {
                mainHandler.post { onResult(Result.failure(e)) }
            }
        }
    }

    // 3. Phuong thuc generatePracticeQuestions() theo Table 18
    fun generatePracticeQuestions(
        subject: String,
        difficultyLevel: String = "Medium",
        educationLevel: String = "High School"
    ): List<QuizQuestion> {
        val bank = when (subject) {
            "Mathematics" -> listOf(
                QuizQuestion(
                    questionText = "Solve for x: 2x + 6 = 14",
                    questionType = "Multiple Choice",
                    options = listOf("x = 2", "x = 4", "x = 5", "x = 8"),
                    correctAnswer = "x = 4",
                    explanation = "Subtract 6 from both sides (2x = 8), then divide by 2 to get x = 4."
                ),
                QuizQuestion(
                    questionText = "What are the roots of the quadratic equation x² - 5x + 6 = 0?",
                    questionType = "Multiple Choice",
                    options = listOf("x = 1 and x = 6", "x = 2 and x = 3", "x = -2 and x = -3", "x = 0 and x = 5"),
                    correctAnswer = "x = 2 and x = 3",
                    explanation = "Factoring gives (x - 2)(x - 3) = 0, so x = 2 or x = 3."
                ),
                QuizQuestion(
                    questionText = "In a right triangle with legs a = 3 and b = 4, what is the hypotenuse c?",
                    questionType = "Fill-in-the-blank",
                    correctAnswer = "5",
                    explanation = "By the Pythagorean theorem: c = √(3² + 4²) = √(9 + 16) = √25 = 5."
                ),
                QuizQuestion(
                    questionText = "State the formula for the discriminant (Δ) of ax² + bx + c = 0.",
                    questionType = "Short Answer",
                    correctAnswer = "b^2 - 4ac",
                    explanation = "The discriminant is Δ = b² - 4ac, which determines the number of real roots."
                )
            )

            "Programming" -> listOf(
                QuizQuestion(
                    questionText = "Which OOP principle allows a subclass to provide a specific implementation of a superclass method?",
                    questionType = "Multiple Choice",
                    options = listOf("Encapsulation", "Polymorphism", "Abstraction", "Composition"),
                    correctAnswer = "Polymorphism",
                    explanation = "Runtime polymorphism (method overriding) lets subclasses redefine inherited methods."
                ),
                QuizQuestion(
                    questionText = "In Kotlin, which keyword declares an immutable (read-only) variable?",
                    questionType = "Fill-in-the-blank",
                    correctAnswer = "val",
                    explanation = "'val' creates a read-only reference, whereas 'var' creates a mutable variable."
                ),
                QuizQuestion(
                    questionText = "What is the time complexity of Binary Search on a sorted array of n elements?",
                    questionType = "Multiple Choice",
                    options = listOf("O(1)", "O(log n)", "O(n)", "O(n²)"),
                    correctAnswer = "O(log n)",
                    explanation = "Binary search halves the remaining search space on every comparison, yielding O(log n)."
                ),
                QuizQuestion(
                    questionText = "Briefly name the OOP concept of hiding internal fields behind private access modifiers.",
                    questionType = "Short Answer",
                    correctAnswer = "Encapsulation",
                    explanation = "Encapsulation bundles data and methods while restricting direct access to internal state."
                )
            )

            "Science" -> listOf(
                QuizQuestion(
                    questionText = "According to Newton's Second Law, what is the formula relating Force (F), mass (m), and acceleration (a)?",
                    questionType = "Multiple Choice",
                    options = listOf("F = m / a", "F = m * a", "F = m + a", "F = a / m"),
                    correctAnswer = "F = m * a",
                    explanation = "Newton's Second Law states that net force equals mass multiplied by acceleration (F = ma)."
                ),
                QuizQuestion(
                    questionText = "What gas do plants primarily absorb from the atmosphere during photosynthesis?",
                    questionType = "Fill-in-the-blank",
                    correctAnswer = "CO2",
                    explanation = "Plants take in Carbon Dioxide (CO2) and water using sunlight to produce glucose and oxygen."
                ),
                QuizQuestion(
                    questionText = "Which organelle is known as the powerhouse of the eukaryotic cell?",
                    questionType = "Multiple Choice",
                    options = listOf("Nucleus", "Ribosome", "Mitochondria", "Golgi apparatus"),
                    correctAnswer = "Mitochondria",
                    explanation = "Mitochondria generate most of the cell's ATP energy through cellular respiration."
                ),
                QuizQuestion(
                    questionText = "What is the chemical formula for water?",
                    questionType = "Multiple Choice",
                    options = listOf("H2O", "CO2", "NaCl", "O2"),
                    correctAnswer = "H2O",
                    explanation = "Each water molecule consists of two hydrogen atoms covalently bonded to one oxygen atom."
                )
            )

            "History" -> listOf(
                QuizQuestion(
                    questionText = "In which year did World War II end?",
                    questionType = "Fill-in-the-blank",
                    correctAnswer = "1945",
                    explanation = "World War II ended in 1945 following the surrenders of Germany (May) and Japan (September)."
                ),
                QuizQuestion(
                    questionText = "Which invention by James Watt significantly accelerated the First Industrial Revolution?",
                    questionType = "Multiple Choice",
                    options = listOf("Printing Press", "Steam Engine", "Telegraph", "Airplane"),
                    correctAnswer = "Steam Engine",
                    explanation = "James Watt's improved steam engine powered factories, trains, and steamships."
                ),
                QuizQuestion(
                    questionText = "Where did the Renaissance cultural movement originate in the 14th century?",
                    questionType = "Multiple Choice",
                    options = listOf("France", "England", "Italy", "Spain"),
                    correctAnswer = "Italy",
                    explanation = "The Renaissance began in Florence, Italy, before spreading across Europe."
                )
            )

            else -> listOf( // Languages
                QuizQuestion(
                    questionText = "Choose the correct verb form: 'She ___ to the library every Saturday.'",
                    questionType = "Multiple Choice",
                    options = listOf("go", "goes", "going", "gone"),
                    correctAnswer = "goes",
                    explanation = "Present Simple with third-person singular subject ('She') requires adding '-es'."
                ),
                QuizQuestion(
                    questionText = "Which tense describes an action completed at an unspecified time in the past with present relevance?",
                    questionType = "Multiple Choice",
                    options = listOf("Past Simple", "Present Perfect", "Future Simple", "Past Continuous"),
                    correctAnswer = "Present Perfect",
                    explanation = "Present Perfect (have/has + V3) connects past experiences or completed actions to the present."
                ),
                QuizQuestion(
                    questionText = "Fill in the past participle of the verb 'write': 'I have ___ the report.'",
                    questionType = "Fill-in-the-blank",
                    correctAnswer = "written",
                    explanation = "The three principal forms are write -> wrote -> written."
                )
            )
        }

        // Dieu chinh so luong cau hoi theo difficultyLevel
        return when (difficultyLevel) {
            "Easy" -> bank.take(3)
            "Hard" -> bank
            else -> bank.take(4)
        }
    }

    // Sinh Practice Quiz dong bang Google Gemini API (co fallback ve ngan hang cau hoi Offline khi mat mang)
    fun generatePracticeQuizAsync(
        userId: Int,
        subject: String,
        difficultyLevel: String,
        educationLevel: String,
        geminiApiKey: String,
        onResult: (List<QuizQuestion>, Boolean) -> Unit
    ) {
        executor.execute {
            if (geminiApiKey.isNotBlank()) {
                try {
                    val recentQuestions = studyRepository
                        .getQuestionsForUser(userId, subjectFilter = subject)
                        .take(3)
                        .map { it.content }
                    val recentContext = if (recentQuestions.isNotEmpty()) {
                        "Base the practice questions around these recent topics asked by the student: ${recentQuestions.joinToString(" | ")}."
                    } else {
                        "Cover core concepts in $subject appropriate for $educationLevel."
                    }

                    val count = if (difficultyLevel == "Easy") 3 else 4
                    val prompt = """
                        You are AI Study Mentor creating a practice quiz.
                        Subject: $subject
                        Difficulty: $difficultyLevel
                        Student Education Level: $educationLevel
                        $recentContext

                        Create exactly $count questions mixing these formats:
                        - "Multiple Choice" (must have 4 distinct options where correctAnswer matches one option verbatim)
                        - "Fill-in-the-blank" (options is [], correctAnswer is a single word or number)
                        - "Short Answer" (options is [], correctAnswer is a concise 1-3 word key term or formula)

                        MATH FORMATTING RULE: Output will be displayed in a native mobile TextView (NOT a LaTeX compiler). Do NOT wrap expressions in $...$ or $$...$$ and do NOT use raw LaTeX commands like \frac or \sqrt. Use clean Unicode math directly (e.g., x² - 5x + 6 = 0, x₁ = 2, Δ = b² - 4ac, √25, ±, ≤, ≥, ≠, →).

                        Return ONLY a valid JSON object in this exact schema:
                        {
                          "questions": [
                            {
                              "questionText": "...",
                              "questionType": "Multiple Choice",
                              "options": ["Option A", "Option B", "Option C", "Option D"],
                              "correctAnswer": "Option B",
                              "explanation": "Brief clear reason why Option B is right"
                            }
                          ]
                        }
                    """.trimIndent()

                    val payload = JSONObject().apply {
                        put("contents", JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "user")
                                put("parts", JSONArray().apply {
                                    put(JSONObject().put("text", prompt))
                                })
                            })
                        })
                        put("generationConfig", JSONObject().apply {
                            put("responseMimeType", "application/json")
                            put("temperature", 0.4)
                        })
                    }

                    val candidateModels = listOf(
                        "gemini-flash-lite-latest",
                        "gemini-3.1-flash-lite",
                        "gemini-3.8-flash"
                    )
                    for (model in candidateModels) {
                        try {
                            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
                            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                                requestMethod = "POST"
                                connectTimeout = 9000
                                readTimeout = 15000
                                doOutput = true
                                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                                setRequestProperty("x-goog-api-key", geminiApiKey.trim())
                            }
                            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                                it.write(payload.toString())
                            }
                            if (conn.responseCode in 200..299) {
                                val resp = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                                    it.readText()
                                }
                                conn.disconnect()
                                val rawText = JSONObject(resp)
                                    .getJSONArray("candidates")
                                    .getJSONObject(0)
                                    .getJSONObject("content")
                                    .getJSONArray("parts")
                                    .getJSONObject(0)
                                    .getString("text")
                                    .trim()
                                    .removePrefix("```json")
                                    .removePrefix("```")
                                    .removeSuffix("```")
                                    .trim()
                                val sanitizedQuizJson = MathTextFormatter.sanitizeJsonLatexEscapes(rawText)
                                val qArr = JSONObject(sanitizedQuizJson).getJSONArray("questions")
                                val parsed = mutableListOf<QuizQuestion>()
                                for (i in 0 until qArr.length()) {
                                    val obj = qArr.getJSONObject(i)
                                    val optsJson = obj.optJSONArray("options")
                                    val opts = mutableListOf<String>()
                                    if (optsJson != null) {
                                        for (j in 0 until optsJson.length()) {
                                            opts.add(MathTextFormatter.toCleanMathString(optsJson.getString(j)))
                                        }
                                    }
                                    val rawType = obj.optString("questionType", "Multiple Choice")
                                    val qType = when {
                                        opts.size >= 2 -> "Multiple Choice"
                                        rawType.equals("Short Answer", ignoreCase = true) -> "Short Answer"
                                        else -> "Fill-in-the-blank"
                                    }
                                    parsed.add(
                                        QuizQuestion(
                                            questionText = MathTextFormatter.toCleanMathString(obj.getString("questionText")),
                                            questionType = qType,
                                            options = opts,
                                            correctAnswer = MathTextFormatter.toCleanMathString(obj.getString("correctAnswer")),
                                            explanation = MathTextFormatter.toCleanMathString(obj.optString("explanation", ""))
                                        )
                                    )
                                }
                                if (parsed.isNotEmpty()) {
                                    mainHandler.post { onResult(parsed, true) }
                                    return@execute
                                }
                            } else {
                                conn.disconnect()
                            }
                        } catch (_: Exception) {
                            // Try next candidate model
                        }
                    }
                } catch (_: Exception) {
                    // Fallback to local question bank
                }
            }

            val fallback = generatePracticeQuestions(subject, difficultyLevel, educationLevel)
            mainHandler.post { onResult(fallback, false) }
        }
    }

    // 4. Phuong thuc generateLearningInsights() theo Table 18
    fun generateLearningInsights(tracker: ProgressTracker, educationLevel: String): String {
        val baseStats = tracker.generateStatistics()
        val levelTip = when (educationLevel) {
            "Middle School" -> "• Tip (Middle School): Try bookmarking tricky questions and tapping 'Simplify Explanation' to lock in the core intuition."
            "University" -> "• Tip (University): Use 'Alternative Solution' to compare formal derivations and edge cases before exams."
            else -> "• Tip (High School): Practice 1 short quiz after every 2–3 questions to maximize formula recall."
        }
        return if (tracker.totalQuestionsAsked == 0 && tracker.totalQuizzesTaken == 0) {
            baseStats
        } else {
            "$baseStats\n$levelTip"
        }
    }

    // --- Xay dung Prompt co ngu canh Education Level & Style + Multimodal Vision cho Google Gemini API ---
    private fun callGeminiApi(
        apiKey: String,
        questionText: String,
        imageUrl: String,
        fallbackSubject: String,
        fallbackDifficulty: String,
        educationLevel: String,
        explanationStyle: String
    ): Pair<Answer, Pair<String, String>> {
        val levelDirective = when (educationLevel) {
            "Middle School" -> "Target audience: Middle School student (ages 11-14). Use friendly everyday analogies, simple vocabulary, and avoid university jargon."
            "University" -> "Target audience: University undergraduate student. Use rigorous academic terminology, formal mathematical/theoretical notation, and discuss edge cases."
            else -> "Target audience: High School student (ages 15-18). Use standard high school curriculum formulas, clear algebraic/logical steps, and exam-ready explanations."
        }
        val styleDirective = when (explanationStyle) {
            "Short" -> "Keep the explanation concise, clear, and direct to the point."
            "Detailed" -> "Provide rich background reasoning and thorough justification for every concept."
            else -> "Structure the explanation clearly as numbered Step 1, Step 2, Step 3..."
        }

        val prompt = """
            You are AI Study Mentor, an intelligent academic tutor for students.
            $levelDirective
            $styleDirective
            IMPORTANT: Reply in the SAME language used in the student's question (if Vietnamese, write all explanations in Vietnamese; if English, write in English).
            MATH & SYMBOL FORMATTING RULE: Output is rendered directly in a native Android TextView (NOT a LaTeX engine). NEVER wrap variables or formulas in $...$ or $$...$$, NEVER split a single inline formula onto fragmented lines, and NEVER use raw LaTeX commands like \frac, \sqrt, \cdot, or \pm. Instead, write cohesive, clean Unicode mathematical notation directly (for example: x² - 5x + 6 = 0, x₁ = 2, x₂ = 3, Δ = b² - 4ac, x = (-b ± √Δ) / (2a), H₂SO₄, ≤, ≥, ≠, ×, ÷, →, ⇒, π).
            If an image of homework is attached, read the problem from the image carefully and solve it.
            Student question: "$questionText"

            Return a valid JSON object with these exact keys:
            {
              "subject": "One of: Mathematics, Science, Programming, History, Languages",
              "difficultyLevel": "One of: Easy, Medium, Hard",
              "content": "Clear final answer",
              "stepByStepExplanation": "Explanation tailored to $educationLevel and $explanationStyle style",
              "keyConceptSummary": "Core formulas, rules, or concepts used",
              "simplifiedExplanation": "Even simpler 2-sentence intuitive explanation",
              "alternativeSolution": "An alternative method to solve or verify the problem",
              "commonMistakesWarning": "Common mistakes students make on this topic",
              "followUpQuestions": ["Suggested follow-up practice question 1", "Suggested follow-up question 2"]
            }
        """.trimIndent()

        val partsArray = JSONArray().apply {
            encodeImageUriToBase64(imageUrl)?.let { base64Jpeg ->
                put(JSONObject().apply {
                    put("inline_data", JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", base64Jpeg)
                    })
                })
            }
            put(JSONObject().put("text", prompt))
        }

        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", partsArray)
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.3)
            })
        }

        val candidateModels = listOf(
            "gemini-flash-lite-latest",
            "gemini-3.1-flash-lite",
            "gemini-3.8-flash"
        )

        var lastError: Exception? = null
        for (candidateModel in candidateModels) {
            try {
                val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$candidateModel:generateContent"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10000
                    readTimeout = 18000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", apiKey.trim())
                }

                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                    it.write(payload.toString())
                }

                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    throw RuntimeException("Gemini API HTTP $code on $candidateModel")
                }

                val responseText = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                    it.readText()
                }
                conn.disconnect()

                val root = JSONObject(responseText)
                modelName = root.optString("modelVersion", candidateModel)
                val rawText = root
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .trim()
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()

                val sanitizedJsonText = MathTextFormatter.sanitizeJsonLatexEscapes(rawText)
                val json = JSONObject(sanitizedJsonText)
                val validSubjects = Question.SUBJECT_LIST
                val rawSubj = json.optString("subject", fallbackSubject)
                val cleanSubj = validSubjects.firstOrNull { it.equals(rawSubj, ignoreCase = true) } ?: fallbackSubject
                val rawDiff = json.optString("difficultyLevel", fallbackDifficulty)
                val cleanDiff = listOf("Easy", "Medium", "Hard")
                    .firstOrNull { it.equals(rawDiff, ignoreCase = true) } ?: fallbackDifficulty

                val followUpArr = json.optJSONArray("followUpQuestions")
                val followUps = mutableListOf<String>()
                if (followUpArr != null) {
                    for (k in 0 until followUpArr.length()) {
                        val item = MathTextFormatter.toCleanMathString(followUpArr.optString(k, "").trim())
                        if (item.isNotEmpty()) followUps.add(item)
                    }
                }

                val answer = Answer(
                    questionId = 0,
                    content = MathTextFormatter.toCleanMathString(json.optString("content", rawText)),
                    stepByStepExplanation = MathTextFormatter.toCleanMathString(json.optString("stepByStepExplanation", rawText)),
                    keyConceptSummary = MathTextFormatter.toCleanMathString(json.optString("keyConceptSummary", "Core concept in $cleanSubj")),
                    simplifiedExplanation = MathTextFormatter.toCleanMathString(json.optString("simplifiedExplanation", "")),
                    alternativeSolution = MathTextFormatter.toCleanMathString(json.optString("alternativeSolution", "")),
                    commonMistakesWarning = MathTextFormatter.toCleanMathString(json.optString("commonMistakesWarning", "Double-check units, signs, and edge cases.")),
                    followUpQuestions = followUps
                )
                return Pair(answer, Pair(cleanSubj, cleanDiff))
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: RuntimeException("All Gemini models unavailable")
    }

    private fun encodeImageUriToBase64(imageUrl: String): String? {
        if (imageUrl.isBlank()) return null
        return try {
            val uri = Uri.parse(imageUrl)
            val original = if (uri.scheme == "file" && uri.path != null) {
                BitmapFactory.decodeFile(uri.path)
            } else {
                val input = appContext.contentResolver.openInputStream(uri) ?: return null
                val bmp = BitmapFactory.decodeStream(input)
                input.close()
                bmp
            } ?: return null

            val maxDim = 800
            val ratio = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1.0f)
            val scaled = if (ratio < 1.0f) {
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * ratio).toInt().coerceAtLeast(1),
                    (original.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                original
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    // --- Built-in Adaptive Academic Mentor Solver (Hoat dong 100% ca khi Offline / chua co API Key) ---
    private fun generateLocalAdaptiveAnswer(
        questionText: String,
        subject: String,
        difficulty: String,
        educationLevel: String,
        explanationStyle: String
    ): Answer {
        val lower = questionText.lowercase()

        // 1. Kiem tra giai phuong trinh bac 1 thuc te: dang ax + b = c (vd: "2x + 6 = 14", "3x - 5 = 10")
        trySolveLinearEquation(questionText, educationLevel, explanationStyle)?.let { return it }

        // 2. Kiem tra giai phuong trinh bac 2 thuc te: dang ax^2 + bx + c = 0 (vd: "x^2 - 5x + 6 = 0")
        trySolveQuadraticEquation(questionText, educationLevel, explanationStyle)?.let { return it }

        // 3. Kiem tra phep tinh so hoc don gian (vd: "15 * 4 + 10")
        trySolveSimpleArithmetic(questionText, educationLevel, explanationStyle)?.let { return it }

        // 4. Tra loi chuyen sau theo tung chu de & thay doi theo Education Level + Style
        return when {
            lower.contains("newton") || lower.contains("force") || lower.contains("f = ma") || lower.contains("lực") ->
                buildNewtonLawAnswer(educationLevel, explanationStyle)

            lower.contains("polymorphism") || lower.contains("oop") || lower.contains("đa hình") || lower.contains("inheritance") ->
                buildOopAnswer(educationLevel, explanationStyle)

            lower.contains("present perfect") || lower.contains("past simple") || lower.contains("tense") || lower.contains("thì") ->
                buildEnglishTenseAnswer(educationLevel, explanationStyle)

            lower.contains("photosynthesis") || lower.contains("quang hợp") ->
                buildPhotosynthesisAnswer(educationLevel, explanationStyle)

            lower.contains("gravity") || lower.contains("vạn vật hấp dẫn") || lower.contains("trọng lực") ->
                buildGravityAnswer(educationLevel, explanationStyle)

            lower.contains("sqlite") || lower.contains("sql") || lower.contains("database") ->
                buildSqliteAnswer(educationLevel, explanationStyle)

            lower.contains("world war") || lower.contains("industrial revolution") || lower.contains("lịch sử") || lower.contains("chiến tranh") ->
                buildHistoryAnswer(questionText, educationLevel, explanationStyle)

            else -> buildAdaptiveGenericAnswer(questionText, subject, difficulty, educationLevel, explanationStyle)
        }
    }

    private fun trySolveLinearEquation(
        text: String,
        educationLevel: String,
        style: String
    ): Answer? {
        val regex = Regex("""([+-]?\s*\d*\.?\d*)\s*x\s*([+-]\s*\d+\.?\d*)?\s*=\s*([+-]?\s*\d+\.?\d*)""", RegexOption.IGNORE_CASE)
        val match = regex.find(text.replace(" ", "")) ?: return null
        if (text.contains("^2") || text.contains("²")) return null

        val aStr = match.groupValues[1]
        val bStr = match.groupValues[2]
        val cStr = match.groupValues[3]

        val a = when (aStr) {
            "", "+" -> 1.0
            "-" -> -1.0
            else -> aStr.toDoubleOrNull() ?: return null
        }
        if (a == 0.0) return null
        val b = if (bStr.isEmpty()) 0.0 else (bStr.toDoubleOrNull() ?: return null)
        val c = cStr.toDoubleOrNull() ?: return null

        val rhs = c - b
        val x = rhs / a
        val xFmt = formatNum(x)
        val aFmt = formatNum(a)
        val bFmt = formatNum(abs(b))
        val cFmt = formatNum(c)
        val rhsFmt = formatNum(rhs)
        val opSign = if (b >= 0) "+" else "-"
        val invOp = if (b >= 0) "subtract $bFmt from" else "add $bFmt to"

        val finalAns = "x = $xFmt"
        val steps = when (educationLevel) {
            "Middle School" -> when (style) {
                "Short" -> "Move $bFmt to the right side to get ${aFmt}x = $rhsFmt, then divide by $aFmt -> x = $xFmt."
                else -> "Think of the equation like a balanced seesaw:\n" +
                        "Step 1: Start with ${aFmt}x $opSign $bFmt = $cFmt.\n" +
                        "Step 2: To get x alone, $invOp both sides so the seesaw stays balanced:\n" +
                        "        ${aFmt}x = $cFmt ${if (b >= 0) "-" else "+"} $bFmt = $rhsFmt.\n" +
                        "Step 3: Divide both sides into $aFmt equal parts: x = $rhsFmt / $aFmt = $xFmt."
            }
            "University" -> when (style) {
                "Short" -> "Linear affine equation f(x) = ${aFmt}x $opSign $bFmt = $cFmt over ℝ (a ≠ 0) yields unique solution x = ($cFmt - (${formatNum(b)})) / $aFmt = $xFmt."
                else -> "Step 1 (Model): Recognize the 1D linear equation a·x + b = c in field ℝ with a = $aFmt ≠ 0, b = ${formatNum(b)}, c = $cFmt.\n" +
                        "Step 2 (Additive Inverse): Apply (-b) to both sides -> ${aFmt}x = $rhsFmt.\n" +
                        "Step 3 (Multiplicative Inverse): Since a ≠ 0, multiply by a⁻¹ = 1/$aFmt -> x = $rhsFmt / $aFmt = $xFmt.\n" +
                        "Step 4 (Verification): Substitute x = $xFmt back: $aFmt($xFmt) $opSign $bFmt = $cFmt (Identity verified)."
            }
            else -> when (style) {
                "Short" -> "Isolate x: ${aFmt}x = $rhsFmt => x = $rhsFmt / $aFmt = $xFmt."
                else -> "Step 1: Write the linear equation: ${aFmt}x $opSign $bFmt = $cFmt.\n" +
                        "Step 2: Isolate the x-term by moving the constant ($invOp both sides):\n" +
                        "        ${aFmt}x = $rhsFmt.\n" +
                        "Step 3: Divide both sides by the coefficient of x ($aFmt):\n" +
                        "        x = $rhsFmt / $aFmt = $xFmt.\n" +
                        "Step 4: Check your answer: $aFmt × ($xFmt) $opSign $bFmt = $cFmt ✓"
            }
        }

        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = steps,
            keyConceptSummary = "Linear Equation in One Variable (ax + b = c): Perform inverse operations in reverse order of PEMDAS—undo addition/subtraction first, then multiplication/division.",
            simplifiedExplanation = "Undo the $opSign $bFmt first to get ${aFmt}x = $rhsFmt, then divide by $aFmt to discover x = $xFmt.",
            alternativeSolution = "Graphical Method: Plot y = ${aFmt}x $opSign $bFmt and the horizontal line y = $cFmt. Their intersection point occurs at ($xFmt, $cFmt), confirming x = $xFmt.",
            commonMistakesWarning = "Avoid forgetting to flip the sign when moving $bFmt across the '=' sign, and never divide only one term instead of the entire right-hand side."
        )
    }

    private fun trySolveQuadraticEquation(
        text: String,
        educationLevel: String,
        style: String
    ): Answer? {
        val normalized = text.replace(" ", "").replace("²", "^2")
        val regex = Regex("""([+-]?\d*\.?\d*)x\^2([+-]\d*\.?\d*x)?([+-]\d+\.?\d*)?=0""", RegexOption.IGNORE_CASE)
        val match = regex.find(normalized) ?: return null

        val aStr = match.groupValues[1]
        val bRaw = match.groupValues[2].replace("x", "", ignoreCase = true)
        val cStr = match.groupValues[3]

        val a = when (aStr) {
            "", "+" -> 1.0
            "-" -> -1.0
            else -> aStr.toDoubleOrNull() ?: return null
        }
        if (a == 0.0) return null
        val b = when (bRaw) {
            "" -> 0.0
            "+" -> 1.0
            "-" -> -1.0
            else -> bRaw.toDoubleOrNull() ?: return null
        }
        val c = if (cStr.isEmpty()) 0.0 else (cStr.toDoubleOrNull() ?: return null)

        val delta = b * b - 4 * a * c
        val aF = formatNum(a)
        val bF = formatNum(b)
        val cF = formatNum(c)
        val dF = formatNum(delta)

        val finalAns: String
        val rootStep: String
        if (delta > 0) {
            val x1 = (-b + sqrt(delta)) / (2 * a)
            val x2 = (-b - sqrt(delta)) / (2 * a)
            finalAns = "x₁ = ${formatNum(x1)} and x₂ = ${formatNum(x2)}"
            rootStep = "Since Δ = $dF > 0, there are 2 distinct real roots:\n" +
                    "  x₁ = (-($bF) + √$dF) / (2·$aF) = ${formatNum(x1)}\n" +
                    "  x₂ = (-($bF) - √$dF) / (2·$aF) = ${formatNum(x2)}"
        } else if (delta == 0.0) {
            val x = -b / (2 * a)
            finalAns = "Double root: x = ${formatNum(x)}"
            rootStep = "Since Δ = 0, there is one repeated real root: x = -($bF) / (2·$aF) = ${formatNum(x)}"
        } else {
            val realPart = formatNum(-b / (2 * a))
            val imagPart = formatNum(sqrt(-delta) / (2 * a))
            finalAns = if (educationLevel == "University") {
                "Complex conjugate roots: x = $realPart ± ${imagPart}i"
            } else {
                "No real roots (Δ = $dF < 0)"
            }
            rootStep = "Since Δ = $dF < 0, √Δ is not a real number. " +
                    if (educationLevel == "University") "In ℂ, the roots are x = $realPart ± ${imagPart}i."
                    else "Therefore, the equation has no real solution."
        }

        val steps = if (style == "Short") {
            "a = $aF, b = $bF, c = $cF -> Δ = b² - 4ac = $dF -> $finalAns."
        } else {
            "Step 1 (Identify coefficients): a = $aF, b = $bF, c = $cF.\n" +
                    "Step 2 (Compute Discriminant Δ): Δ = b² - 4ac = ($bF)² - 4($aF)($cF) = $dF.\n" +
                    "Step 3 (Solve for x): $rootStep"
        }

        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = steps,
            keyConceptSummary = "Quadratic Formula: x = (-b ± √(b² - 4ac)) / (2a), where Δ = b² - 4ac determines the nature of the roots.",
            simplifiedExplanation = "Plug a=$aF, b=$bF, c=$cF into Δ = b² - 4ac to get $dF, then take the square root to find $finalAns.",
            alternativeSolution = "Factoring / Vieta's Formulas: Find two numbers whose sum is -b/a = ${formatNum(-b / a)} and product is c/a = ${formatNum(c / a)}.",
            commonMistakesWarning = "Watch out for the minus sign in -b and remember to divide the ENTIRE numerator by 2a (not just the square root)."
        )
    }

    private fun trySolveSimpleArithmetic(
        text: String,
        educationLevel: String,
        style: String
    ): Answer? {
        val regex = Regex("""^\s*(\d+\.?\d*)\s*([+\-*/x×])\s*(\d+\.?\d*)\s*\??\s*$""", RegexOption.IGNORE_CASE)
        val match = regex.find(text.trim()) ?: return null
        val left = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2].lowercase()
        val right = match.groupValues[3].toDoubleOrNull() ?: return null

        val result = when (op) {
            "+" -> left + right
            "-" -> left - right
            "*", "x", "×" -> left * right
            "/" -> if (right != 0.0) left / right else return null
            else -> return null
        }
        val resFmt = formatNum(result)
        return Answer(
            questionId = 0,
            content = "${formatNum(left)} $op ${formatNum(right)} = $resFmt",
            stepByStepExplanation = if (style == "Short") {
                "Evaluating ${formatNum(left)} $op ${formatNum(right)} directly gives $resFmt."
            } else {
                "Step 1 ($educationLevel): Identify the operands (${formatNum(left)} and ${formatNum(right)}) and operator ('$op').\n" +
                        "Step 2: Apply the arithmetic operation to obtain $resFmt."
            },
            keyConceptSummary = "Basic Arithmetic Operations & Order of Operations (PEMDAS).",
            simplifiedExplanation = "Combining ${formatNum(left)} and ${formatNum(right)} using '$op' equals $resFmt.",
            alternativeSolution = "Verify by applying the inverse operation to $resFmt to recover ${formatNum(left)}.",
            commonMistakesWarning = "Always double-check decimal alignment and order of operations when multiple operators appear."
        )
    }

    private fun buildNewtonLawAnswer(level: String, style: String): Answer {
        val finalAns = "Newton's Second Law: F = m × a (Net Force equals Mass times Acceleration)."
        val explanation = when (level) {
            "Middle School" -> "Imagine pushing an empty shopping cart vs. a full shopping cart:\n" +
                    "Step 1: Pushing harder (bigger Force F) makes the cart speed up faster (bigger acceleration a).\n" +
                    "Step 2: A heavier cart (bigger mass m) is harder to push, so it speeds up more slowly.\n" +
                    "Step 3: Putting it together gives F = m × a!"
            "University" -> "Step 1 (Formal Statement): In an inertial reference frame, the net external force equals the time rate of change of linear momentum: ΣF = dp/dt = d(mv)/dt.\n" +
                    "Step 2 (Constant Mass): For systems with constant mass m, ΣF = m(dv/dt) = m·a (a vector differential equation in ℝ³).\n" +
                    "Step 3 (Variable Mass Note): For rockets/propulsion systems where dm/dt ≠ 0, the Tsiolkovsky/momentum flux form must be applied."
            else -> "Step 1: Identify all forces acting on the object using a Free-Body Diagram (FBD).\n" +
                    "Step 2: Sum the force vectors along each axis: ΣF_x = m·a_x and ΣF_y = m·a_y.\n" +
                    "Step 3: Use SI units: Force in Newtons (N), mass in kilograms (kg), acceleration in m/s²."
        }
        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = if (style == "Short") "F = m × a (N = kg·m/s²). Acceleration is directly proportional to net force and inversely proportional to mass." else explanation,
            keyConceptSummary = "F = m·a | 1 Newton = 1 kg·m/s² | Acceleration always points in the direction of the Net Force.",
            simplifiedExplanation = "More force = faster speedup; more mass = harder to speed up. Formula: F = m × a.",
            alternativeSolution = "Impulse-Momentum Theorem: F·Δt = Δp = m·Δv, useful when collision duration Δt and velocity change are given instead of acceleration.",
            commonMistakesWarning = "Never forget to convert grams to kilograms (÷ 1000) and always use the NET force (subtract friction/drag), not just the applied push."
        )
    }

    private fun buildOopAnswer(level: String, style: String): Answer {
        val finalAns = "Polymorphism means 'many forms'—a single interface or superclass reference can invoke different behaviors depending on the actual subclass object."
        val explanation = when (level) {
            "Middle School" -> "Think of a TV remote's 'Play' button:\n" +
                    "Step 1: You press the exact same 'Play' button.\n" +
                    "Step 2: On a music app it plays a song; on a video app it plays a movie.\n" +
                    "Step 3: In coding, Polymorphism lets one command work differently depending on the object!"
            "University" -> "Step 1 (Compile-time / Static Polymorphism): Achieved via method overloading and generics/parametric polymorphism.\n" +
                    "Step 2 (Runtime / Dynamic Dispatch): Achieved via subtype inheritance and method overriding (vtable lookup in JVM/Kotlin).\n" +
                    "Step 3 (Architecture Benefit): Enforces the Open-Closed Principle (OCP) and Dependency Inversion—allowing modules like AIEngine to swap LLM providers without altering caller code."
            else -> "Step 1 (Superclass): Define a base class/interface (e.g., open class Shape { open fun area() }).\n" +
                    "Step 2 (Subclasses): Override area() differently in Circle and Rectangle.\n" +
                    "Step 3 (Usage): Store both in a List<Shape> and call shape.area()—Kotlin automatically runs each object's own formula!"
        }
        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = if (style == "Short") "Polymorphism lets subclasses override superclass methods so one interface triggers specialized behavior at runtime." else explanation,
            keyConceptSummary = "4 Pillars of OOP: Encapsulation, Inheritance, Polymorphism (Overloading + Overriding), Abstraction.",
            simplifiedExplanation = "One button name ('draw()'), different actions for Circle vs. Square—that is Polymorphism.",
            alternativeSolution = "Composition over Inheritance: Instead of deep inheritance trees, pass strategy interfaces into classes (Strategy Pattern) to achieve flexible polymorphic behavior.",
            commonMistakesWarning = "In Kotlin, classes and methods are 'final' by default—remember to add the 'open' keyword before overriding a superclass method."
        )
    }

    private fun buildEnglishTenseAnswer(level: String, style: String): Answer {
        val finalAns = "Use Past Simple (V2) for finished actions at a specific past time; use Present Perfect (have/has + V3) when the time is unspecified or the result affects the present."
        val explanation = when (level) {
            "Middle School" -> "Step 1: Ask yourself: 'Does the sentence say WHEN it happened?' (yesterday, last year, in 2020).\n" +
                    "Step 2: If YES -> Past Simple! Example: 'I finished my homework yesterday.'\n" +
                    "Step 3: If NO (or it connects to NOW) -> Present Perfect! Example: 'I have already finished my homework (so I can play now).'"
            "University" -> "Step 1 (Aspectual Contrast): Past Simple encodes bounded, completed events anchored to a definite past reference time (R < S).\n" +
                    "Step 2 (Present Perfect): Encodes anteriority with current relevance (E < R = S), used for experiential, resultative, and continuative contexts.\n" +
                    "Step 3 (Academic Writing): Use Past Simple for reporting specific study methods/results; use Present Perfect in literature reviews to summarize ongoing consensus."
            else -> "Step 1 (Form): Past Simple = S + V2/ed (did + V1 in negatives/questions). Present Perfect = S + have/has + V3.\n" +
                    "Step 2 (Time Markers): Past Simple uses 'yesterday, ago, last week, in 2022'. Present Perfect uses 'since, for, yet, already, just, ever'.\n" +
                    "Step 3 (Compare): 'I lost my key yesterday' (closed past) vs 'I have lost my key' (still missing now)."
        }
        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = if (style == "Short") "Specific finished time -> Past Simple (V2). Unspecified time / present result -> Present Perfect (have/has + V3)." else explanation,
            keyConceptSummary = "Past Simple: S + V2 (yesterday, ago) | Present Perfect: S + have/has + V3 (since, for, already, yet).",
            simplifiedExplanation = "Mentioned an exact past time? Use Past Simple. Care about the result right now? Use Present Perfect.",
            alternativeSolution = "Timeline Test: Draw a dot strictly in the past (Past Simple) vs. an arrow stretching from the past up to 'NOW' (Present Perfect).",
            commonMistakesWarning = "Never combine Present Perfect with a finished past time marker—say 'I saw him yesterday', NOT 'I have seen him yesterday'."
        )
    }

    private fun buildPhotosynthesisAnswer(level: String, style: String): Answer {
        val finalAns = "6CO₂ + 6H₂O + Light Energy → C₆H₁₂O₆ (Glucose) + 6O₂"
        val explanation = when (level) {
            "Middle School" -> "Step 1: Plant leaves act like tiny solar-powered kitchens.\n" +
                    "Step 2: They take in sunlight, water (from roots), and carbon dioxide (from air).\n" +
                    "Step 3: They cook sugar (food for the plant) and release oxygen for us to breathe!"
            "University" -> "Step 1 (Light-Dependent Reactions - Thylakoid): Photosystems II & I drive electron transport, photolysis of H₂O (releasing O₂), and synthesis of ATP & NADPH.\n" +
                    "Step 2 (Calvin Cycle - Stroma): RuBisCO catalyzes CO₂ fixation into 3-PGA, reduced via ATP/NADPH into G3P to synthesize glucose."
            else -> "Step 1 (Inputs): Plants absorb CO₂ through stomata, H₂O through roots, and light via chlorophyll in chloroplasts.\n" +
                    "Step 2 (Conversion): Light energy splits water molecules and converts CO₂ into glucose (C₆H₁₂O₆).\n" +
                    "Step 3 (Outputs): Glucose stores chemical energy, while O₂ is released as a byproduct."
        }
        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = if (style == "Short") "Chloroplasts convert CO₂ + H₂O + sunlight into glucose (C₆H₁₂O₆) and O₂." else explanation,
            keyConceptSummary = "Equation: 6CO₂ + 6H₂O + Light -> C₆H₁₂O₆ + 6O₂ | Site: Chloroplasts (Chlorophyll).",
            simplifiedExplanation = "Plants mix sunlight, water, and air (CO₂) inside green leaves to make sugar and fresh oxygen.",
            alternativeSolution = "Compare with Cellular Respiration: Respiration is the exact reverse chemical equation, breaking glucose + O₂ back into CO₂ + H₂O + ATP.",
            commonMistakesWarning = "Remember to balance the equation with 6 molecules of CO₂, H₂O, and O₂—and note that plants ALSO perform cellular respiration at night."
        )
    }

    private fun buildGravityAnswer(level: String, style: String): Answer {
        val finalAns = "Newton's Law of Universal Gravitation: F = G × (m₁ × m₂) / r²"
        val explanation = when (level) {
            "Middle School" -> "Step 1: Every object with mass pulls on every other object—that invisible pull is gravity.\n" +
                    "Step 2: Bigger masses pull stronger (that's why Earth pulls us down so strongly!).\n" +
                    "Step 3: The farther apart two objects are, the weaker the pull gets."
            "University" -> "Step 1 (Vector Form): F₁₂ = -G(m₁m₂ / |r|²)·r̂, with G ≈ 6.674×10⁻¹¹ N·m²/kg².\n" +
                    "Step 2 (Inverse-Square Field): Defines a conservative gravitational potential U(r) = -Gm₁m₂/r and leads directly to Kepler's laws.\n" +
                    "Step 3 (Relativistic Limit): For extreme masses/velocities, Einstein's General Relativity generalizes gravity as spacetime curvature."
            else -> "Step 1: Identify masses m₁, m₂ (in kg) and center-to-center distance r (in meters).\n" +
                    "Step 2: Substitute into F = G·m₁·m₂ / r² where G = 6.674 × 10⁻¹¹ N·m²/kg².\n" +
                    "Step 3: Notice the inverse-square law: doubling distance r reduces gravitational force to 1/4."
        }
        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = if (style == "Short") "F = G·m₁m₂/r². Gravity increases with mass and drops with the square of distance." else explanation,
            keyConceptSummary = "F = G(m₁m₂)/r² | G = 6.674×10⁻¹¹ N·m²/kg² | Near Earth's surface: g ≈ 9.81 m/s².",
            simplifiedExplanation = "Heavier objects pull harder, and moving twice as far away makes gravity 4 times weaker.",
            alternativeSolution = "Near Earth's surface, simplify F = G·M_earth·m / R_earth² into Weight W = m·g (where g = 9.81 m/s²).",
            commonMistakesWarning = "Always square the distance r (r²), and measure r from the CENTER of the planets—not from the surface!"
        )
    }

    private fun buildSqliteAnswer(level: String, style: String): Answer {
        val finalAns = "SQLite is a lightweight, embedded relational database built directly into Android that stores all tables in a single local file for fast, offline-first data persistence."
        val explanation = when (level) {
            "Middle School" -> "Step 1: Think of SQLite as a neat notebook stored directly inside your phone app.\n" +
                    "Step 2: Each page is a table (like Users, Questions, Quizzes) with rows and columns.\n" +
                    "Step 3: Because it lives inside the app, you can read your saved answers even without Wi-Fi!"
            "University" -> "Step 1 (Architecture): Serverless, ACID-compliant RDBMS accessed via Android's SQLiteOpenHelper/Cursor API.\n" +
                    "Step 2 (Schema & Integrity): Enforces relational normalization and referential integrity (FOREIGN KEY ... ON DELETE CASCADE).\n" +
                    "Step 3 (Cost & Offline Synergy): Acts as a local cache layer in AI Study Mentor, eliminating redundant LLM API calls while ensuring zero-latency offline reads."
            else -> "Step 1 (DatabaseHelper): Extends SQLiteOpenHelper to define CREATE TABLE statements in onCreate() and schema migrations in onUpgrade().\n" +
                    "Step 2 (Repository): Uses writableDatabase (insert/update/delete) and readableDatabase (query with Cursor).\n" +
                    "Step 3 (Security): Parameterized '?' placeholders prevent SQL Injection attacks."
        }
        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = if (style == "Short") "SQLite runs locally inside Android via SQLiteOpenHelper, enabling structured SQL queries and offline storage." else explanation,
            keyConceptSummary = "SQLiteOpenHelper (onCreate, onUpgrade) + ContentValues + Parameterized Queries ('?').",
            simplifiedExplanation = "SQLite is a built-in local database file inside Android so apps work fast even offline.",
            alternativeSolution = "For larger enterprise Android apps, Jetpack Room provides an abstraction layer over SQLite with compile-time SQL verification.",
            commonMistakesWarning = "Always close your Cursor and check 'insert() != -1L' (not != 1L!) to accurately detect database write failures."
        )
    }

    private fun buildHistoryAnswer(questionText: String, level: String, style: String): Answer {
        val finalAns = "Historical Analysis ($level): Examine the political, economic, and social causes, key turning points, and lasting global consequences."
        val explanation = when (level) {
            "Middle School" -> "Step 1 (Who & When): Identify the main people, countries, and time period in: \"$questionText\".\n" +
                    "Step 2 (Why it happened): Look for the big trigger event that started the change.\n" +
                    "Step 3 (What changed): Summarize how everyday life looked different afterward."
            "University" -> "Step 1 (Historiographical Context): Situate \"$questionText\" within structural socioeconomic forces and primary-source evidence.\n" +
                    "Step 2 (Causal Multiplicity): Distinguish long-term systemic pressures from immediate proximate catalysts.\n" +
                    "Step 3 (Critical Synthesis): Evaluate competing scholarly interpretations and long-run institutional legacies."
            else -> "Step 1 (Context): Outline the background conditions leading up to the event in \"$questionText\".\n" +
                    "Step 2 (Key Turning Points): List 2–3 pivotal dates, treaties, or innovations.\n" +
                    "Step 3 (Impact): Connect short-term outcomes to long-term historical significance (great for essay conclusions)."
        }
        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = if (style == "Short") "Break the event into 3 pillars: Root Causes -> Turning Point -> Long-term Impact." else explanation,
            keyConceptSummary = "Historical Framework: Context -> Cause -> Turning Point -> Consequence (C-C-T-C).",
            simplifiedExplanation = "Every history question becomes clear when you ask: What started it? What happened? What changed afterward?",
            alternativeSolution = "Timeline Mapping: Draw a chronological 3-box timeline (Before -> Event -> After) to memorize cause-and-effect relationships effortlessly.",
            commonMistakesWarning = "Avoid listing only dates without explaining WHY each event mattered or how it caused the next development."
        )
    }

    private fun buildAdaptiveGenericAnswer(
        questionText: String,
        subject: String,
        difficulty: String,
        level: String,
        style: String
    ): Answer {
        val finalAns = "Structured $subject Solution ($difficulty • Tailored for $level): Break \"$questionText\" down into given inputs, core $subject principles, and verified output."
        val explanation = when (level) {
            "Middle School" -> when (style) {
                "Short" -> "Core takeaway ($subject): Identify what is given in \"$questionText\", apply the main rule step by step, and double-check your final result."
                else -> "Step 1 (Understand the Prompt): Read \"$questionText\" carefully and underline the main keywords.\n" +
                        "Step 2 (Connect to $subject Basics): Match the keywords to the foundational rule or formula you learned in class.\n" +
                        "Step 3 (Solve Simply): Work through one small piece at a time using clear, everyday logic.\n" +
                        "Step 4 (Quick Check): Ask yourself if the final answer makes intuitive sense!"
            }
            "University" -> when (style) {
                "Short" -> "Analytical Summary ($subject): Formalize the constraints of \"$questionText\", apply domain theorems, and verify boundary conditions."
                else -> "Step 1 (Formal Problem Formulation): Abstract \"$questionText\" into precise $subject definitions, variables, and assumptions.\n" +
                        "Step 2 (Theoretical Application): Apply relevant principles/theorems in $subject and justify each logical transition.\n" +
                        "Step 3 (Edge-Case & Complexity Evaluation): Inspect boundary conditions, constraints, and potential counterexamples.\n" +
                        "Step 4 (Synthesis): Consolidate into a concise, defensible conclusion."
            }
            else -> when (style) {
                "Short" -> "Summary ($subject - High School): Extract key data from \"$questionText\", apply the standard curriculum formula/rule, and verify units/logic."
                else -> "Step 1 (Extract Knowns & Unknowns): List the key information provided in \"$questionText\" and what needs to be found.\n" +
                        "Step 2 (Select $subject Method): Choose the core formula, concept, or theorem taught in the High School $subject curriculum.\n" +
                        "Step 3 (Execute Step-by-Step): Substitute values or construct logical arguments clearly without skipping intermediate steps.\n" +
                        "Step 4 (Verify): Re-read the question to ensure every part is fully answered."
            }
        }
        return Answer(
            questionId = 0,
            content = finalAns,
            stepByStepExplanation = explanation,
            keyConceptSummary = "$subject Core Strategy ($difficulty): Identify givens -> Select domain principle -> Execute logically -> Verify constraints.",
            simplifiedExplanation = "In simple terms for $level: focus on the key clues in \"$questionText\", apply the main $subject rule one step at a time, then verify your answer.",
            alternativeSolution = "Reverse Verification Method: Start from an estimated answer and work backwards to see if it satisfies every condition in \"$questionText\".",
            commonMistakesWarning = "Rushing into calculations or conclusions without first listing all given conditions and checking units or definitions.",
            followUpQuestions = listOf(
                "Can you give me a practice problem similar to: $questionText?",
                "What are the most common exam traps in $subject?"
            )
        )
    }

    private fun formatNum(value: Double): String {
        return if (value == value.toLong().toDouble()) {
            value.toLong().toString()
        } else {
            String.format("%.2f", value)
        }
    }
}
