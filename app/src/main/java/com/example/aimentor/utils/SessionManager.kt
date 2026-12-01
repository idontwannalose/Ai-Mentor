package com.example.aimentor.utils

import android.content.Context
import android.content.SharedPreferences
import com.example.aimentor.BuildConfig
import com.example.aimentor.models.User

/**
 * Quan ly phien dang nhap cua Student (Session Management) va do thoi gian hoc tap (timeSpentLearning).
 */
class SessionManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREF_NAME = "ai_study_mentor_session"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "username"
        private const val KEY_EMAIL = "email"
        private const val KEY_EDU_LEVEL = "education_level"
        private const val KEY_PREF_STYLE = "preferred_style"
        private const val KEY_SESSION_START_MS = "session_start_ms"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_SUGGESTED_QUIZ_SUBJECT = "suggested_quiz_subject"
        private const val KEY_ONGOING_QUIZ_JSON = "ongoing_quiz_json"
        private const val KEY_2FA_ENABLED = "two_factor_enabled"
    }

    fun setTwoFactorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_2FA_ENABLED, enabled).apply()
    }

    fun isTwoFactorEnabled(): Boolean = prefs.getBoolean(KEY_2FA_ENABLED, false)

    fun saveOngoingQuizJson(json: String) {
        prefs.edit().putString(KEY_ONGOING_QUIZ_JSON, json).apply()
    }

    fun getOngoingQuizJson(): String =
        prefs.getString(KEY_ONGOING_QUIZ_JSON, "") ?: ""

    fun clearOngoingQuizJson() {
        prefs.edit().remove(KEY_ONGOING_QUIZ_JSON).apply()
    }

    fun setSuggestedQuizSubject(subject: String) {
        prefs.edit().putString(KEY_SUGGESTED_QUIZ_SUBJECT, subject).apply()
    }

    fun getSuggestedQuizSubject(): String =
        prefs.getString(KEY_SUGGESTED_QUIZ_SUBJECT, "") ?: ""

    fun saveGeminiApiKey(apiKey: String) {
        prefs.edit().putString(KEY_GEMINI_API_KEY, apiKey.trim()).apply()
    }

    fun getGeminiApiKey(): String {
        val customKey = prefs.getString(KEY_GEMINI_API_KEY, "")?.trim() ?: ""
        return if (customKey.isNotEmpty()) customKey else BuildConfig.GEMINI_API_KEY.trim()
    }

    fun saveUserSession(user: User) {
        prefs.edit().apply {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putInt(KEY_USER_ID, user.id)
            putString(KEY_USERNAME, user.username)
            putString(KEY_EMAIL, user.email)
            putString(KEY_EDU_LEVEL, user.educationLevel)
            putString(KEY_PREF_STYLE, user.preferredExplanationStyle)
            putLong(KEY_SESSION_START_MS, System.currentTimeMillis())
            apply()
        }
    }

    fun updateLearningPreferences(educationLevel: String, preferredStyle: String) {
        prefs.edit().apply {
            putString(KEY_EDU_LEVEL, educationLevel)
            putString(KEY_PREF_STYLE, preferredStyle)
            apply()
        }
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun getUserId(): Int = prefs.getInt(KEY_USER_ID, -1)

    fun getUsername(): String = prefs.getString(KEY_USERNAME, "Student") ?: "Student"

    fun getEmail(): String = prefs.getString(KEY_EMAIL, "") ?: ""

    fun getEducationLevel(): String =
        prefs.getString(KEY_EDU_LEVEL, "High School") ?: "High School"

    fun getPreferredStyle(): String =
        prefs.getString(KEY_PREF_STYLE, "Step-by-step") ?: "Step-by-step"

    fun consumeElapsedMinutes(): Double {
        val startMs = prefs.getLong(KEY_SESSION_START_MS, System.currentTimeMillis())
        val nowMs = System.currentTimeMillis()
        val elapsedMin = ((nowMs - startMs).coerceAtLeast(0L)).toDouble() / 60000.0
        prefs.edit().putLong(KEY_SESSION_START_MS, nowMs).apply()
        return elapsedMin
    }

    fun clearSession() {
        val keep2fa = isTwoFactorEnabled()
        val customApiKey = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        prefs.edit().clear().apply()
        prefs.edit().apply {
            putBoolean(KEY_2FA_ENABLED, keep2fa)
            if (customApiKey.isNotEmpty()) {
                putString(KEY_GEMINI_API_KEY, customApiKey)
            }
            apply()
        }
    }
}
