package com.example.aimentor.sqlitedb

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
    companion object {
        // ten CSDL
        private const val DB_NAME = "ai_mentor"
        private const val DB_VERSION = 3

        // 2 cot thoi gian dung chung cho moi bang
        const val COL_CREATED_AT = "created_at"
        const val COL_UPDATED_AT = "updated_at"

        // 1. Bang "users"
        const val TABLE_USER = "users"
        const val COL_ID_USER = "id"
        const val COL_USERNAME_USER = "username"
        const val COL_PASSWORD_USER = "password"
        const val COL_EMAIL_USER = "email"
        const val COL_PHONE_USER = "phone"
        const val COL_ROLE_USER = "role"
        const val COL_STATUS_USER = "status_user"
        const val COL_EDUCATION_LEVEL = "education_level"
        const val COL_PREFERRED_STYLE = "preferred_style"
        const val COL_SUBJECTS_INTEREST = "subjects_of_interest"
        const val COL_TWO_FACTOR_PIN = "two_factor_pin_hash"
        const val COL_XP_USER = "xp"
        const val COL_LEVEL_USER = "level"
        const val COL_BADGES_USER = "badges"
        const val COL_TIME_SPENT_USER = "time_spent_minutes"

        // 2. Bang "questions" (Question class trong Class Diagram)
        const val TABLE_QUESTION = "questions"
        const val COL_ID_QUESTION = "id"
        const val COL_USER_ID_QUESTION = "user_id"
        const val COL_CONTENT_QUESTION = "content"
        const val COL_IMAGE_URL_QUESTION = "image_url"
        const val COL_SUBJECT_QUESTION = "subject"
        const val COL_DIFFICULTY_QUESTION = "difficulty_level"
        const val COL_IS_BOOKMARKED = "is_bookmarked"

        // 3. Bang "answers" (Answer class - quan he 1-1 Composition voi Question)
        const val TABLE_ANSWER = "answers"
        const val COL_ID_ANSWER = "id"
        const val COL_QUESTION_ID_ANSWER = "question_id"
        const val COL_CONTENT_ANSWER = "content"
        const val COL_STEP_BY_STEP_ANSWER = "step_by_step_explanation"
        const val COL_KEY_CONCEPT_ANSWER = "key_concept_summary"
        const val COL_SIMPLIFIED_ANSWER = "simplified_explanation"
        const val COL_ALTERNATIVE_ANSWER = "alternative_solution"
        const val COL_COMMON_MISTAKES_ANSWER = "common_mistakes_warning"
        const val COL_FOLLOW_UP_ANSWER = "follow_up_questions"
        const val COL_EDU_LEVEL_APPLIED = "education_level_applied"
        const val COL_STYLE_APPLIED = "explanation_style_applied"
        const val COL_IS_FROM_CACHE = "is_from_cache"
        const val COL_RESPONSE_TIME_MS = "response_time_ms"

        // 4. Bang "practice_quizzes" (PracticeQuiz class trong Class Diagram)
        const val TABLE_QUIZ = "practice_quizzes"
        const val COL_ID_QUIZ = "id"
        const val COL_USER_ID_QUIZ = "user_id"
        const val COL_SUBJECT_QUIZ = "subject"
        const val COL_DIFFICULTY_QUIZ = "difficulty_level"
        const val COL_SCORE_QUIZ = "score"
        const val COL_TOTAL_QUESTIONS_QUIZ = "total_questions"
        const val COL_ACCURACY_QUIZ = "accuracy_rate"

        // 5. Bang "quiz_questions" (QuizQuestion class - 1..* Composition voi PracticeQuiz)
        const val TABLE_QUIZ_QUESTION = "quiz_questions"
        const val COL_ID_QUIZ_QUESTION = "id"
        const val COL_QUIZ_ID_FK = "quiz_id"
        const val COL_QUESTION_TEXT_QQ = "question_text"
        const val COL_QUESTION_TYPE_QQ = "question_type" // Multiple Choice, Fill-in-the-blank
        const val COL_OPTIONS_QQ = "options_text"
        const val COL_CORRECT_ANSWER_QQ = "correct_answer"
        const val COL_USER_ANSWER_QQ = "user_answer"
        const val COL_EXPLANATION_QQ = "explanation"

        // 6. Bang "notifications" (Notification class trong Class Diagram)
        const val TABLE_NOTIFICATION = "notifications"
        const val COL_ID_NOTIFICATION = "id"
        const val COL_USER_ID_NOTIFICATION = "user_id"
        const val COL_MESSAGE_NOTIFICATION = "message"
        const val COL_TYPE_NOTIFICATION = "type" // Reminder, Motivation, Warning, Summary
        const val COL_IS_READ_NOTIFICATION = "is_read"
    }

    override fun onConfigure(db: SQLiteDatabase?) {
        super.onConfigure(db)
        db?.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase?) {
        // 1. Tao bang "users"
        val tableUserQuery = ("CREATE TABLE $TABLE_USER ( " +
                "$COL_ID_USER INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "$COL_USERNAME_USER VARCHAR(30) UNIQUE NOT NULL, " +
                "$COL_PASSWORD_USER VARCHAR(250) NOT NULL, " +
                "$COL_EMAIL_USER VARCHAR(60) UNIQUE NOT NULL, " +
                "$COL_ROLE_USER TINYINT DEFAULT(1), " +
                "$COL_PHONE_USER VARCHAR(20), " +
                "$COL_STATUS_USER TINYINT DEFAULT(1), " +
                "$COL_EDUCATION_LEVEL VARCHAR(30) DEFAULT('High School'), " +
                "$COL_PREFERRED_STYLE VARCHAR(30) DEFAULT('Step-by-step'), " +
                "$COL_SUBJECTS_INTEREST TEXT DEFAULT('Mathematics, Science'), " +
                "$COL_TWO_FACTOR_PIN VARCHAR(128) DEFAULT(''), " +
                "$COL_XP_USER INTEGER DEFAULT(0), " +
                "$COL_LEVEL_USER INTEGER DEFAULT(1), " +
                "$COL_BADGES_USER TEXT DEFAULT('Newcomer'), " +
                "$COL_TIME_SPENT_USER REAL DEFAULT(0.0), " +
                "$COL_CREATED_AT DATETIME, " +
                "$COL_UPDATED_AT DATETIME )")

        // 2. Tao bang "questions"
        val tableQuestionQuery = ("CREATE TABLE $TABLE_QUESTION ( " +
                "$COL_ID_QUESTION INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "$COL_USER_ID_QUESTION INTEGER NOT NULL, " +
                "$COL_CONTENT_QUESTION TEXT NOT NULL, " +
                "$COL_IMAGE_URL_QUESTION TEXT, " +
                "$COL_SUBJECT_QUESTION VARCHAR(50) NOT NULL, " +
                "$COL_DIFFICULTY_QUESTION VARCHAR(30) NOT NULL, " +
                "$COL_IS_BOOKMARKED INTEGER DEFAULT(0), " +
                "$COL_CREATED_AT DATETIME, " +
                "FOREIGN KEY($COL_USER_ID_QUESTION) REFERENCES $TABLE_USER($COL_ID_USER) ON DELETE CASCADE )")

        // 3. Tao bang "answers"
        val tableAnswerQuery = ("CREATE TABLE $TABLE_ANSWER ( " +
                "$COL_ID_ANSWER INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "$COL_QUESTION_ID_ANSWER INTEGER UNIQUE NOT NULL, " +
                "$COL_CONTENT_ANSWER TEXT NOT NULL, " +
                "$COL_STEP_BY_STEP_ANSWER TEXT NOT NULL, " +
                "$COL_KEY_CONCEPT_ANSWER TEXT NOT NULL, " +
                "$COL_SIMPLIFIED_ANSWER TEXT, " +
                "$COL_ALTERNATIVE_ANSWER TEXT, " +
                "$COL_COMMON_MISTAKES_ANSWER TEXT, " +
                "$COL_FOLLOW_UP_ANSWER TEXT, " +
                "$COL_EDU_LEVEL_APPLIED VARCHAR(30), " +
                "$COL_STYLE_APPLIED VARCHAR(30), " +
                "$COL_IS_FROM_CACHE INTEGER DEFAULT(0), " +
                "$COL_RESPONSE_TIME_MS REAL DEFAULT(0.0), " +
                "$COL_CREATED_AT DATETIME, " +
                "FOREIGN KEY($COL_QUESTION_ID_ANSWER) REFERENCES $TABLE_QUESTION($COL_ID_QUESTION) ON DELETE CASCADE )")

        // 4. Tao bang "practice_quizzes"
        val tableQuizQuery = ("CREATE TABLE $TABLE_QUIZ ( " +
                "$COL_ID_QUIZ INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "$COL_USER_ID_QUIZ INTEGER NOT NULL, " +
                "$COL_SUBJECT_QUIZ VARCHAR(50) NOT NULL, " +
                "$COL_DIFFICULTY_QUIZ VARCHAR(30) NOT NULL, " +
                "$COL_SCORE_QUIZ INTEGER DEFAULT(0), " +
                "$COL_TOTAL_QUESTIONS_QUIZ INTEGER DEFAULT(0), " +
                "$COL_ACCURACY_QUIZ REAL DEFAULT(0.0), " +
                "$COL_CREATED_AT DATETIME, " +
                "FOREIGN KEY($COL_USER_ID_QUIZ) REFERENCES $TABLE_USER($COL_ID_USER) ON DELETE CASCADE )")

        // 5. Tao bang "quiz_questions"
        val tableQuizQuestionQuery = ("CREATE TABLE $TABLE_QUIZ_QUESTION ( " +
                "$COL_ID_QUIZ_QUESTION INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "$COL_QUIZ_ID_FK INTEGER NOT NULL, " +
                "$COL_QUESTION_TEXT_QQ TEXT NOT NULL, " +
                "$COL_QUESTION_TYPE_QQ VARCHAR(30) NOT NULL, " +
                "$COL_OPTIONS_QQ TEXT, " +
                "$COL_CORRECT_ANSWER_QQ TEXT NOT NULL, " +
                "$COL_USER_ANSWER_QQ TEXT, " +
                "$COL_EXPLANATION_QQ TEXT, " +
                "FOREIGN KEY($COL_QUIZ_ID_FK) REFERENCES $TABLE_QUIZ($COL_ID_QUIZ) ON DELETE CASCADE )")

        // 6. Tao bang "notifications"
        val tableNotificationQuery = ("CREATE TABLE $TABLE_NOTIFICATION ( " +
                "$COL_ID_NOTIFICATION INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "$COL_USER_ID_NOTIFICATION INTEGER NOT NULL, " +
                "$COL_MESSAGE_NOTIFICATION TEXT NOT NULL, " +
                "$COL_TYPE_NOTIFICATION VARCHAR(30) NOT NULL, " +
                "$COL_IS_READ_NOTIFICATION INTEGER DEFAULT(0), " +
                "$COL_CREATED_AT DATETIME, " +
                "FOREIGN KEY($COL_USER_ID_NOTIFICATION) REFERENCES $TABLE_USER($COL_ID_USER) ON DELETE CASCADE )")

        db?.execSQL(tableUserQuery)
        db?.execSQL(tableQuestionQuery)
        db?.execSQL(tableAnswerQuery)
        db?.execSQL(tableQuizQuery)
        db?.execSQL(tableQuizQuestionQuery)
        db?.execSQL(tableNotificationQuery)
    }

    override fun onUpgrade(
        db: SQLiteDatabase?,
        oldVersion: Int,
        newVersion: Int
    ) {
        if (oldVersion != newVersion) {
            db?.execSQL("DROP TABLE IF EXISTS $TABLE_NOTIFICATION")
            db?.execSQL("DROP TABLE IF EXISTS $TABLE_QUIZ_QUESTION")
            db?.execSQL("DROP TABLE IF EXISTS $TABLE_QUIZ")
            db?.execSQL("DROP TABLE IF EXISTS $TABLE_ANSWER")
            db?.execSQL("DROP TABLE IF EXISTS $TABLE_QUESTION")
            db?.execSQL("DROP TABLE IF EXISTS $TABLE_USER")
            onCreate(db)
        }
    }
}