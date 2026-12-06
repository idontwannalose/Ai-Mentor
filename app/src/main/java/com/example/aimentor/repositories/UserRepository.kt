package com.example.aimentor.repositories

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import com.example.aimentor.models.Gamification
import com.example.aimentor.models.User
import com.example.aimentor.sqlitedb.DatabaseHelper
import com.example.aimentor.utils.SecurityHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class UserRepository(context: Context) {
    private val dbHelper = DatabaseHelper(context)

    // viet phuong thuc lay ra ngay thang hien tai
    private fun getCurrentDateTime(): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return dateFormat.format(Date())
    }

    fun addUser(
        username: String,
        password: String,
        email: String,
        phone: String,
        educationLevel: String = "High School",
        preferredStyle: String = "Step-by-step",
        subjectsOfInterest: String = "Mathematics, Science"
    ): Boolean {
        val db = dbHelper.writableDatabase
        val currentDate = getCurrentDateTime()
        val hashedPassword = SecurityHelper.hashPassword(password)
        val encryptedPhone = SecurityHelper.encryptData(phone)
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_USERNAME_USER, username)
            put(DatabaseHelper.COL_PASSWORD_USER, hashedPassword)
            put(DatabaseHelper.COL_EMAIL_USER, email)
            put(DatabaseHelper.COL_PHONE_USER, encryptedPhone)
            put(DatabaseHelper.COL_ROLE_USER, 1)
            put(DatabaseHelper.COL_STATUS_USER, 1)
            put(DatabaseHelper.COL_EDUCATION_LEVEL, educationLevel)
            put(DatabaseHelper.COL_PREFERRED_STYLE, preferredStyle)
            put(DatabaseHelper.COL_SUBJECTS_INTEREST, subjectsOfInterest)
            put(DatabaseHelper.COL_TWO_FACTOR_PIN, "")
            put(DatabaseHelper.COL_XP_USER, 0)
            put(DatabaseHelper.COL_LEVEL_USER, 1)
            put(DatabaseHelper.COL_BADGES_USER, "Newcomer")
            put(DatabaseHelper.COL_TIME_SPENT_USER, 1.0)
            put(DatabaseHelper.COL_CREATED_AT, currentDate)
        }
        val insertId = db.insert(DatabaseHelper.TABLE_USER, null, values)
        if (insertId != -1L) {
            val notifValues = ContentValues().apply {
                put(DatabaseHelper.COL_USER_ID_NOTIFICATION, insertId.toInt())
                put(
                    DatabaseHelper.COL_MESSAGE_NOTIFICATION,
                    "Welcome $username! Your study mentor is personalized for $educationLevel ($preferredStyle) in $subjectsOfInterest."
                )
                put(DatabaseHelper.COL_TYPE_NOTIFICATION, "Motivation")
                put(DatabaseHelper.COL_IS_READ_NOTIFICATION, 0)
                put(DatabaseHelper.COL_CREATED_AT, currentDate)
            }
            db.insert(DatabaseHelper.TABLE_NOTIFICATION, null, notifValues)
        }
        db.close()
        return insertId != -1L
    }

    // viet phuong thuc kiem tra Username da ton tai chua?
    fun checkUserExist(username: String): Boolean {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_USER,
            arrayOf(DatabaseHelper.COL_ID_USER),
            "${DatabaseHelper.COL_USERNAME_USER} = ?",
            arrayOf(username),
            null, null, null
        )
        val exists = cursor.count > 0
        cursor.close()
        db.close()
        return exists
    }

    // kiem tra email da ton tai trong DB hay chua ?
    fun checkEmailExist(email: String): Boolean {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_USER,
            arrayOf(DatabaseHelper.COL_ID_USER),
            "${DatabaseHelper.COL_EMAIL_USER} = ?",
            arrayOf(email),
            null, null, null
        )
        val exists = cursor.count > 0
        cursor.close()
        db.close()
        return exists
    }

    // viet phuong thuc kiem tra dang nhap (ho tro ca passwordHash SHA-256 va plain password cu)
    fun checkLogin(username: String, password: String): User? {
        val db = dbHelper.readableDatabase
        val hashedPassword = SecurityHelper.hashPassword(password)
        val cursor = db.query(
            DatabaseHelper.TABLE_USER,
            null,
            "${DatabaseHelper.COL_USERNAME_USER} = ? AND (${DatabaseHelper.COL_PASSWORD_USER} = ? OR ${DatabaseHelper.COL_PASSWORD_USER} = ?)",
            arrayOf(username, hashedPassword, password),
            null, null, null
        )
        var user: User? = null
        if (cursor.moveToFirst()) {
            user = mapCursorToUser(cursor)
        }
        cursor.close()
        db.close()
        return user
    }

    fun getUserById(userId: Int): User? {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_USER,
            null,
            "${DatabaseHelper.COL_ID_USER} = ?",
            arrayOf(userId.toString()),
            null, null, null
        )
        var user: User? = null
        if (cursor.moveToFirst()) {
            user = mapCursorToUser(cursor)
        }
        cursor.close()
        db.close()
        return user
    }

    fun updateLearningPreferences(
        userId: Int,
        educationLevel: String,
        preferredStyle: String,
        subjectsOfInterest: String? = null
    ): Boolean {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_EDUCATION_LEVEL, educationLevel)
            put(DatabaseHelper.COL_PREFERRED_STYLE, preferredStyle)
            if (subjectsOfInterest != null) {
                put(DatabaseHelper.COL_SUBJECTS_INTEREST, subjectsOfInterest)
            }
            put(DatabaseHelper.COL_UPDATED_AT, getCurrentDateTime())
        }
        val rows = db.update(
            DatabaseHelper.TABLE_USER,
            values,
            "${DatabaseHelper.COL_ID_USER} = ?",
            arrayOf(userId.toString())
        )
        db.close()
        return rows > 0
    }

    fun updateTwoFactorPin(userId: Int, rawPinOrEmpty: String): Boolean {
        val pinHash = if (rawPinOrEmpty.isBlank()) "" else SecurityHelper.hashPassword(rawPinOrEmpty.trim())
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_TWO_FACTOR_PIN, pinHash)
            put(DatabaseHelper.COL_UPDATED_AT, getCurrentDateTime())
        }
        val rows = db.update(
            DatabaseHelper.TABLE_USER,
            values,
            "${DatabaseHelper.COL_ID_USER} = ?",
            arrayOf(userId.toString())
        )
        db.close()
        return rows > 0
    }

    fun verifyTwoFactorPin(user: User, enteredPin: String): Boolean {
        if (!user.hasTwoFactorEnabled) return true
        return SecurityHelper.hashPassword(enteredPin.trim()) == user.twoFactorPinHash
    }

    fun verifyCurrentPassword(userId: Int, currentPassword: String): Boolean {
        val user = getUserById(userId) ?: return false
        val hashed = SecurityHelper.hashPassword(currentPassword.trim())
        return user.password == hashed || user.password == currentPassword.trim()
    }

    fun changePassword(userId: Int, newPassword: String): Boolean {
        val hashedNew = SecurityHelper.hashPassword(newPassword.trim())
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_PASSWORD_USER, hashedNew)
            put(DatabaseHelper.COL_UPDATED_AT, getCurrentDateTime())
        }
        val rows = db.update(
            DatabaseHelper.TABLE_USER,
            values,
            "${DatabaseHelper.COL_ID_USER} = ?",
            arrayOf(userId.toString())
        )
        db.close()
        return rows > 0
    }

    // Cong XP, cap nhat Level va Badges theo lop Gamification (Table 25 & 26)
    fun awardXP(
        userId: Int,
        points: Int,
        totalQuestions: Int = 0,
        quizAccuracy: Double = 0.0
    ): Pair<User?, Boolean> {
        val currentUser = getUserById(userId) ?: return Pair(null, false)
        val gamification = Gamification(
            xpEarned = currentUser.xp,
            level = currentUser.level,
            badges = currentUser.badgeList().toMutableList()
        )
        val leveledUp = gamification.addXP(points)
        gamification.unlockRewards(totalQuestions, quizAccuracy)
        val badgesStr = gamification.badges.joinToString(", ")

        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_XP_USER, gamification.xpEarned)
            put(DatabaseHelper.COL_LEVEL_USER, gamification.level)
            put(DatabaseHelper.COL_BADGES_USER, badgesStr)
            put(DatabaseHelper.COL_UPDATED_AT, getCurrentDateTime())
        }
        db.update(
            DatabaseHelper.TABLE_USER,
            values,
            "${DatabaseHelper.COL_ID_USER} = ?",
            arrayOf(userId.toString())
        )

        if (leveledUp) {
            val notifValues = ContentValues().apply {
                put(DatabaseHelper.COL_USER_ID_NOTIFICATION, userId)
                put(
                    DatabaseHelper.COL_MESSAGE_NOTIFICATION,
                    "Level Up! Congratulations ${currentUser.username}, you reached Level ${gamification.level} (${gamification.getAvatarTitle()})!"
                )
                put(DatabaseHelper.COL_TYPE_NOTIFICATION, "Motivation")
                put(DatabaseHelper.COL_IS_READ_NOTIFICATION, 0)
                put(DatabaseHelper.COL_CREATED_AT, getCurrentDateTime())
            }
            db.insert(DatabaseHelper.TABLE_NOTIFICATION, null, notifValues)
        }
        db.close()
        return Pair(getUserById(userId), leveledUp)
    }

    fun addStudyTimeMinutes(userId: Int, minutesToAdd: Double) {
        if (minutesToAdd <= 0.0) return
        val currentUser = getUserById(userId) ?: return
        val updatedTime = currentUser.timeSpentMinutes + minutesToAdd
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_TIME_SPENT_USER, updatedTime)
            put(DatabaseHelper.COL_UPDATED_AT, getCurrentDateTime())
        }
        db.update(
            DatabaseHelper.TABLE_USER,
            values,
            "${DatabaseHelper.COL_ID_USER} = ?",
            arrayOf(userId.toString())
        )
        db.close()
    }

    // Lay bang xep hang Leaderboard theo XP (Use Case: View Leaderboard)
    fun getLeaderboard(): List<User> {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<User>()
        val cursor = db.query(
            DatabaseHelper.TABLE_USER,
            null,
            null,
            null,
            null,
            null,
            "${DatabaseHelper.COL_XP_USER} DESC"
        )
        while (cursor.moveToNext()) {
            list.add(mapCursorToUser(cursor))
        }
        cursor.close()
        db.close()

        val peers = listOf(
            User(
                id = 901,
                username = "Minh Anh",
                password = "",
                email = "minhanh@studymentor.app",
                phone = "",
                educationLevel = "University",
                preferredExplanationStyle = "Step-by-step",
                xp = 240,
                level = 3,
                badges = "Newcomer, Curious Mind, Rising Scholar (Lv.2), AI Master (Lv.3)"
            ),
            User(
                id = 902,
                username = "Hoang Nam",
                password = "",
                email = "hoangnam@studymentor.app",
                phone = "",
                educationLevel = "High School",
                preferredExplanationStyle = "Detailed",
                xp = 135,
                level = 2,
                badges = "Newcomer, Curious Mind, Rising Scholar (Lv.2)"
            ),
            User(
                id = 903,
                username = "Thao Vy",
                password = "",
                email = "thaovy@studymentor.app",
                phone = "",
                educationLevel = "Middle School",
                preferredExplanationStyle = "Short",
                xp = 75,
                level = 1,
                badges = "Newcomer, Curious Mind"
            )
        )

        val existingNames = list.map { it.username.lowercase() }.toSet()
        for (peer in peers) {
            if (!existingNames.contains(peer.username.lowercase())) {
                list.add(peer)
            }
        }
        return list.sortedByDescending { it.xp }
    }

    private fun mapCursorToUser(cursor: Cursor): User {
        val eduIdx = cursor.getColumnIndex(DatabaseHelper.COL_EDUCATION_LEVEL)
        val styleIdx = cursor.getColumnIndex(DatabaseHelper.COL_PREFERRED_STYLE)
        val subjIdx = cursor.getColumnIndex(DatabaseHelper.COL_SUBJECTS_INTEREST)
        val pinIdx = cursor.getColumnIndex(DatabaseHelper.COL_TWO_FACTOR_PIN)
        val xpIdx = cursor.getColumnIndex(DatabaseHelper.COL_XP_USER)
        val lvlIdx = cursor.getColumnIndex(DatabaseHelper.COL_LEVEL_USER)
        val badgesIdx = cursor.getColumnIndex(DatabaseHelper.COL_BADGES_USER)
        val timeIdx = cursor.getColumnIndex(DatabaseHelper.COL_TIME_SPENT_USER)

        val rawPhone = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_PHONE_USER)) ?: ""

        return User(
            id = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_ID_USER)),
            username = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USERNAME_USER)),
            password = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_PASSWORD_USER)),
            email = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_EMAIL_USER)),
            phone = SecurityHelper.decryptData(rawPhone),
            role = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_ROLE_USER)),
            statusUser = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_STATUS_USER)),
            educationLevel = if (eduIdx != -1) cursor.getString(eduIdx) ?: "High School" else "High School",
            preferredExplanationStyle = if (styleIdx != -1) cursor.getString(styleIdx) ?: "Step-by-step" else "Step-by-step",
            subjectsOfInterest = if (subjIdx != -1) cursor.getString(subjIdx) ?: "Mathematics, Science" else "Mathematics, Science",
            twoFactorPinHash = if (pinIdx != -1) cursor.getString(pinIdx) ?: "" else "",
            xp = if (xpIdx != -1) cursor.getInt(xpIdx) else 0,
            level = if (lvlIdx != -1) cursor.getInt(lvlIdx).coerceAtLeast(1) else 1,
            badges = if (badgesIdx != -1) cursor.getString(badgesIdx) ?: "Newcomer" else "Newcomer",
            timeSpentMinutes = if (timeIdx != -1) cursor.getDouble(timeIdx) else 0.0,
            createdAt = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_CREATED_AT)) ?: "",
            updatedAt = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_UPDATED_AT)) ?: ""
        )
    }
}
