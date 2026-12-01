package com.example.aimentor.repositories

import android.content.ContentValues
import android.content.Context
import com.example.aimentor.models.Answer
import com.example.aimentor.models.AppNotification
import com.example.aimentor.models.PracticeQuiz
import com.example.aimentor.models.ProgressTracker
import com.example.aimentor.models.Question
import com.example.aimentor.models.QuizQuestion
import com.example.aimentor.sqlitedb.DatabaseHelper
import com.example.aimentor.utils.SecurityHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Repository quan ly cac bang:
 * - questions & answers (Question History, Personal Library, Local Cache)
 * - practice_quizzes & quiz_questions (Practice Quiz & Grading)
 * - notifications (Study Reminders & Alerts)
 * - ProgressTracker statistics (Learning Dashboard)
 */
class StudyRepository(context: Context) {
    private val dbHelper = DatabaseHelper(context)
    private val userRepository = UserRepository(context)

    private fun getCurrentDateTime(): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return dateFormat.format(Date())
    }

    // 1. AI Cost Management: Tim cau hoi tuong tu trong SQLite Cache de tai su dung cau tra loi (0 API Cost)
    fun findCachedAnswer(rawQuestion: String, educationLevel: String): Answer? {
        val normalizedQuery = rawQuestion.trim()
        if (normalizedQuery.isEmpty()) return null
        val db = dbHelper.readableDatabase
        val sql = """
            SELECT a.* FROM ${DatabaseHelper.TABLE_ANSWER} a
            INNER JOIN ${DatabaseHelper.TABLE_QUESTION} q
            ON a.${DatabaseHelper.COL_QUESTION_ID_ANSWER} = q.${DatabaseHelper.COL_ID_QUESTION}
            WHERE LOWER(TRIM(q.${DatabaseHelper.COL_CONTENT_QUESTION})) = LOWER(?)
            AND LOWER(IFNULL(a.${DatabaseHelper.COL_EDU_LEVEL_APPLIED}, '')) = LOWER(?)
            ORDER BY a.${DatabaseHelper.COL_ID_ANSWER} DESC LIMIT 1
        """.trimIndent()
        val cursor = db.rawQuery(sql, arrayOf(normalizedQuery, educationLevel.trim()))
        var cached: Answer? = null
        if (cursor.moveToFirst()) {
            val followUpsIdx = cursor.getColumnIndex(DatabaseHelper.COL_FOLLOW_UP_ANSWER)
            val followUpsRaw = if (followUpsIdx != -1) cursor.getString(followUpsIdx) ?: "" else ""
            cached = Answer(
                id = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_ID_ANSWER)),
                questionId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_QUESTION_ID_ANSWER)),
                content = SecurityHelper.decryptData(cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_CONTENT_ANSWER))),
                stepByStepExplanation = SecurityHelper.decryptData(cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_STEP_BY_STEP_ANSWER))),
                keyConceptSummary = SecurityHelper.decryptData(cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_KEY_CONCEPT_ANSWER))),
                simplifiedExplanation = SecurityHelper.decryptData(cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_SIMPLIFIED_ANSWER)) ?: ""),
                alternativeSolution = SecurityHelper.decryptData(cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_ALTERNATIVE_ANSWER)) ?: ""),
                commonMistakesWarning = SecurityHelper.decryptData(cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_COMMON_MISTAKES_ANSWER)) ?: ""),
                followUpQuestions = followUpsRaw.split("||").map { it.trim() }.filter { it.isNotEmpty() },
                educationLevelApplied = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_EDU_LEVEL_APPLIED)) ?: educationLevel,
                explanationStyleApplied = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_STYLE_APPLIED)) ?: "Step-by-step",
                isFromCache = true,
                responseTimeMs = 4.5,
                createdAt = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_CREATED_AT)) ?: ""
            )
        }
        cursor.close()
        db.close()
        return cached
    }

    // 2. Luu Question & Answer (Composition 1-1) co ma hoa AES vao SQLite
    fun saveQuestionWithAnswer(question: Question, answer: Answer): Question {
        val db = dbHelper.writableDatabase
        val now = getCurrentDateTime()

        val qValues = ContentValues().apply {
            put(DatabaseHelper.COL_USER_ID_QUESTION, question.userId)
            put(DatabaseHelper.COL_CONTENT_QUESTION, question.content)
            put(DatabaseHelper.COL_IMAGE_URL_QUESTION, SecurityHelper.encryptData(question.imageURL))
            put(DatabaseHelper.COL_SUBJECT_QUESTION, question.subject)
            put(DatabaseHelper.COL_DIFFICULTY_QUESTION, question.difficultyLevel)
            put(DatabaseHelper.COL_IS_BOOKMARKED, if (question.isBookmarked) 1 else 0)
            put(DatabaseHelper.COL_CREATED_AT, now)
        }
        val questionId = db.insert(DatabaseHelper.TABLE_QUESTION, null, qValues).toInt()

        val aValues = ContentValues().apply {
            put(DatabaseHelper.COL_QUESTION_ID_ANSWER, questionId)
            put(DatabaseHelper.COL_CONTENT_ANSWER, SecurityHelper.encryptData(answer.content))
            put(DatabaseHelper.COL_STEP_BY_STEP_ANSWER, SecurityHelper.encryptData(answer.stepByStepExplanation))
            put(DatabaseHelper.COL_KEY_CONCEPT_ANSWER, SecurityHelper.encryptData(answer.keyConceptSummary))
            put(DatabaseHelper.COL_SIMPLIFIED_ANSWER, SecurityHelper.encryptData(answer.simplifiedExplanation))
            put(DatabaseHelper.COL_ALTERNATIVE_ANSWER, SecurityHelper.encryptData(answer.alternativeSolution))
            put(DatabaseHelper.COL_COMMON_MISTAKES_ANSWER, SecurityHelper.encryptData(answer.commonMistakesWarning))
            put(DatabaseHelper.COL_FOLLOW_UP_ANSWER, answer.followUpQuestions.joinToString("||"))
            put(DatabaseHelper.COL_EDU_LEVEL_APPLIED, answer.educationLevelApplied)
            put(DatabaseHelper.COL_STYLE_APPLIED, answer.explanationStyleApplied)
            put(DatabaseHelper.COL_IS_FROM_CACHE, if (answer.isFromCache) 1 else 0)
            put(DatabaseHelper.COL_RESPONSE_TIME_MS, answer.responseTimeMs)
            put(DatabaseHelper.COL_CREATED_AT, now)
        }
        val answerId = db.insert(DatabaseHelper.TABLE_ANSWER, null, aValues).toInt()
        db.close()

        val savedAnswer = answer.copy(id = answerId, questionId = questionId, createdAt = now)
        return question.copy(id = questionId, createdAt = now, answer = savedAnswer)
    }

    // 3. Lay danh sach Question History (ho tro loc theo Subject, Bookmark va tu khoa Search)
    fun getQuestionsForUser(
        userId: Int,
        subjectFilter: String = "All",
        onlyBookmarked: Boolean = false,
        searchKeyword: String = ""
    ): List<Question> {
        val db = dbHelper.readableDatabase
        val selectionParts = mutableListOf("${DatabaseHelper.COL_USER_ID_QUESTION} = ?")
        val selectionArgs = mutableListOf(userId.toString())

        if (subjectFilter.isNotBlank() && !subjectFilter.equals("All", ignoreCase = true)) {
            selectionParts.add("${DatabaseHelper.COL_SUBJECT_QUESTION} = ?")
            selectionArgs.add(subjectFilter)
        }
        if (onlyBookmarked) {
            selectionParts.add("${DatabaseHelper.COL_IS_BOOKMARKED} = 1")
        }
        if (searchKeyword.isNotBlank()) {
            selectionParts.add("(${DatabaseHelper.COL_CONTENT_QUESTION} LIKE ? OR ${DatabaseHelper.COL_SUBJECT_QUESTION} LIKE ?)")
            selectionArgs.add("%${searchKeyword.trim()}%")
            selectionArgs.add("%${searchKeyword.trim()}%")
        }

        val cursor = db.query(
            DatabaseHelper.TABLE_QUESTION,
            null,
            selectionParts.joinToString(" AND "),
            selectionArgs.toTypedArray(),
            null,
            null,
            "${DatabaseHelper.COL_ID_QUESTION} DESC"
        )

        val rawQuestions = mutableListOf<Question>()
        while (cursor.moveToNext()) {
            val qId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_ID_QUESTION))
            val rawImg = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_IMAGE_URL_QUESTION)) ?: ""
            rawQuestions.add(
                Question(
                    id = qId,
                    userId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_ID_QUESTION)),
                    content = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_CONTENT_QUESTION)),
                    imageURL = SecurityHelper.decryptData(rawImg),
                    subject = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_SUBJECT_QUESTION)),
                    difficultyLevel = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_DIFFICULTY_QUESTION)),
                    isBookmarked = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_IS_BOOKMARKED)) == 1,
                    createdAt = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_CREATED_AT)) ?: ""
                )
            )
        }
        cursor.close()

        val completeQuestions = rawQuestions.map { q ->
            val ansCursor = db.query(
                DatabaseHelper.TABLE_ANSWER,
                null,
                "${DatabaseHelper.COL_QUESTION_ID_ANSWER} = ?",
                arrayOf(q.id.toString()),
                null, null, null
            )
            var answer: Answer? = null
            if (ansCursor.moveToFirst()) {
                val followUpsIdx = ansCursor.getColumnIndex(DatabaseHelper.COL_FOLLOW_UP_ANSWER)
                val followUpsRaw = if (followUpsIdx != -1) ansCursor.getString(followUpsIdx) ?: "" else ""
                answer = Answer(
                    id = ansCursor.getInt(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_ID_ANSWER)),
                    questionId = q.id,
                    content = SecurityHelper.decryptData(ansCursor.getString(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_CONTENT_ANSWER))),
                    stepByStepExplanation = SecurityHelper.decryptData(ansCursor.getString(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_STEP_BY_STEP_ANSWER))),
                    keyConceptSummary = SecurityHelper.decryptData(ansCursor.getString(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_KEY_CONCEPT_ANSWER))),
                    simplifiedExplanation = SecurityHelper.decryptData(ansCursor.getString(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_SIMPLIFIED_ANSWER)) ?: ""),
                    alternativeSolution = SecurityHelper.decryptData(ansCursor.getString(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_ALTERNATIVE_ANSWER)) ?: ""),
                    commonMistakesWarning = SecurityHelper.decryptData(ansCursor.getString(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_COMMON_MISTAKES_ANSWER)) ?: ""),
                    followUpQuestions = followUpsRaw.split("||").map { it.trim() }.filter { it.isNotEmpty() },
                    educationLevelApplied = ansCursor.getString(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_EDU_LEVEL_APPLIED)) ?: "High School",
                    explanationStyleApplied = ansCursor.getString(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_STYLE_APPLIED)) ?: "Step-by-step",
                    isFromCache = ansCursor.getInt(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_IS_FROM_CACHE)) == 1,
                    responseTimeMs = ansCursor.getDouble(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_RESPONSE_TIME_MS)),
                    createdAt = ansCursor.getString(ansCursor.getColumnIndexOrThrow(DatabaseHelper.COL_CREATED_AT)) ?: ""
                )
            }
            ansCursor.close()
            q.copy(answer = answer)
        }

        db.close()
        return completeQuestions
    }

    // 4. Danh dau / Bo danh dau Bookmark cau hoi (Student.bookmarkAnswer())
    fun setBookmarkStatus(questionId: Int, isBookmarked: Boolean): Boolean {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_IS_BOOKMARKED, if (isBookmarked) 1 else 0)
        }
        val rows = db.update(
            DatabaseHelper.TABLE_QUESTION,
            values,
            "${DatabaseHelper.COL_ID_QUESTION} = ?",
            arrayOf(questionId.toString())
        )
        db.close()
        return rows > 0
    }

    // 5. Xoa Question (do co ON DELETE CASCADE nen Answer cung tu dong xoa theo Composition 1-1)
    fun deleteQuestion(questionId: Int): Boolean {
        val db = dbHelper.writableDatabase
        val rows = db.delete(
            DatabaseHelper.TABLE_QUESTION,
            "${DatabaseHelper.COL_ID_QUESTION} = ?",
            arrayOf(questionId.toString())
        )
        db.close()
        return rows > 0
    }

    // 6. Save completed PracticeQuiz and its QuizQuestions to SQLite
    fun savePracticeQuizResult(quiz: PracticeQuiz): Long {
        val db = dbHelper.writableDatabase
        val now = getCurrentDateTime()
        val quizValues = ContentValues().apply {
            put(DatabaseHelper.COL_USER_ID_QUIZ, quiz.userId)
            put(DatabaseHelper.COL_SUBJECT_QUIZ, quiz.subject)
            put(DatabaseHelper.COL_DIFFICULTY_QUIZ, quiz.difficultyLevel)
            put(DatabaseHelper.COL_SCORE_QUIZ, quiz.score)
            put(DatabaseHelper.COL_TOTAL_QUESTIONS_QUIZ, quiz.questions.size)
            put(DatabaseHelper.COL_ACCURACY_QUIZ, quiz.accuracyRate)
            put(DatabaseHelper.COL_CREATED_AT, now)
        }
        val quizId = db.insert(DatabaseHelper.TABLE_QUIZ, null, quizValues)
        if (quizId != -1L) {
            for (qq in quiz.questions) {
                val qqValues = ContentValues().apply {
                    put(DatabaseHelper.COL_QUIZ_ID_FK, quizId.toInt())
                    put(DatabaseHelper.COL_QUESTION_TEXT_QQ, qq.questionText)
                    put(DatabaseHelper.COL_QUESTION_TYPE_QQ, qq.questionType)
                    put(DatabaseHelper.COL_OPTIONS_QQ, qq.options.joinToString("||"))
                    put(DatabaseHelper.COL_CORRECT_ANSWER_QQ, qq.correctAnswer)
                    put(DatabaseHelper.COL_USER_ANSWER_QQ, qq.userAnswer)
                    put(DatabaseHelper.COL_EXPLANATION_QQ, qq.explanation)
                }
                db.insert(DatabaseHelper.TABLE_QUIZ_QUESTION, null, qqValues)
            }
        }
        db.close()
        return quizId
    }

    // 7. Compute ProgressTracker metrics for the Learning Dashboard
    fun getProgressTracker(userId: Int): ProgressTracker {
        val user = userRepository.getUserById(userId)
        val allQuestions = getQuestionsForUser(userId)
        val totalAsked = allQuestions.size
        val bookmarkedCount = allQuestions.count { it.isBookmarked }

        val subjectCounts = allQuestions.groupingBy { it.subject }.eachCount()
        val mostStudied = subjectCounts.maxByOrNull { it.value }?.key ?: "N/A"

        val db = dbHelper.readableDatabase
        val quizCursor = db.query(
            DatabaseHelper.TABLE_QUIZ,
            arrayOf(DatabaseHelper.COL_ACCURACY_QUIZ),
            "${DatabaseHelper.COL_USER_ID_QUIZ} = ?",
            arrayOf(userId.toString()),
            null, null, null
        )
        val accuracies = mutableListOf<Double>()
        while (quizCursor.moveToNext()) {
            accuracies.add(quizCursor.getDouble(0))
        }
        quizCursor.close()
        db.close()

        val avgAccuracy = if (accuracies.isNotEmpty()) accuracies.average() else 0.0
        val baseTime = user?.timeSpentMinutes ?: 0.0
        val estimatedStudyTime = baseTime + (totalAsked * 2.5) + (accuracies.size * 4.0)

        return ProgressTracker(
            userId = userId,
            totalQuestionsAsked = totalAsked,
            quizAccuracyRate = avgAccuracy,
            timeSpentLearning = estimatedStudyTime,
            mostStudiedSubject = mostStudied,
            subjectCounts = subjectCounts,
            totalQuizzesTaken = accuracies.size,
            bookmarkedCount = bookmarkedCount
        )
    }

    // 8. Manage study notifications and reminders
    fun addNotification(userId: Int, message: String, type: String = "Reminder"): Long {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_USER_ID_NOTIFICATION, userId)
            put(DatabaseHelper.COL_MESSAGE_NOTIFICATION, message)
            put(DatabaseHelper.COL_TYPE_NOTIFICATION, type)
            put(DatabaseHelper.COL_IS_READ_NOTIFICATION, 0)
            put(DatabaseHelper.COL_CREATED_AT, getCurrentDateTime())
        }
        val id = db.insert(DatabaseHelper.TABLE_NOTIFICATION, null, values)
        db.close()
        return id
    }

    fun getNotificationsForUser(userId: Int): List<AppNotification> {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_NOTIFICATION,
            null,
            "${DatabaseHelper.COL_USER_ID_NOTIFICATION} = ?",
            arrayOf(userId.toString()),
            null,
            null,
            "${DatabaseHelper.COL_ID_NOTIFICATION} DESC"
        )
        val list = mutableListOf<AppNotification>()
        while (cursor.moveToNext()) {
            list.add(
                AppNotification(
                    id = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_ID_NOTIFICATION)),
                    userId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_ID_NOTIFICATION)),
                    message = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_MESSAGE_NOTIFICATION)),
                    type = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_TYPE_NOTIFICATION)),
                    isRead = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_IS_READ_NOTIFICATION)) == 1,
                    createdAt = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_CREATED_AT)) ?: ""
                )
            )
        }
        cursor.close()
        db.close()
        return list
    }
}
