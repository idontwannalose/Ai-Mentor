package com.example.aimentor.Fragment

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.example.aimentor.AccountManagementActivity
import com.example.aimentor.LoginActivity
import com.example.aimentor.R
import com.example.aimentor.models.Gamification
import com.example.aimentor.repositories.StudyRepository
import com.example.aimentor.repositories.UserRepository
import com.example.aimentor.services.NotificationHelper
import com.example.aimentor.utils.SessionManager

class SettingsFragment : Fragment() {

    private lateinit var sessionManager: SessionManager
    private lateinit var userRepository: UserRepository
    private lateinit var studyRepository: StudyRepository
    private lateinit var notificationHelper: NotificationHelper

    private lateinit var tvSettingsStudentName: TextView
    private lateinit var tvSettingsEmail: TextView
    private lateinit var btnManageAccount: Button
    private lateinit var tvSettingsLevelTheme: TextView
    private lateinit var layoutSettingsBadges: LinearLayout

    private lateinit var spnSettingsEduLevel: Spinner
    private lateinit var spnSettingsStyle: Spinner
    private lateinit var cbSetMath: CheckBox
    private lateinit var cbSetScience: CheckBox
    private lateinit var cbSetProg: CheckBox
    private lateinit var cbSetHistory: CheckBox
    private lateinit var cbSetLang: CheckBox
    private lateinit var btnSaveSettings: Button

    private lateinit var tv2FAStatus: TextView
    private lateinit var btnConfigure2FA: Button
    private lateinit var btnSendReminderNow: Button
    private lateinit var btnSchedule5sReminder: Button
    private lateinit var btnWeeklySummary: Button
    private lateinit var layoutNotificationsList: LinearLayout
    private lateinit var btnSettingsLogout: Button

    private val educationLevels = arrayOf("Middle School", "High School", "University")
    private val explanationStyles = arrayOf("Step-by-step", "Detailed", "Short")

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        dispatchStudyReminderNow()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        sessionManager = SessionManager(ctx)
        userRepository = UserRepository(ctx)
        studyRepository = StudyRepository(ctx)
        notificationHelper = NotificationHelper(ctx)

        bindViews(view)
        setupSpinners()
        setupListeners()
        refreshProfileAndNotifications()
    }

    override fun onResume() {
        super.onResume()
        if (::sessionManager.isInitialized) {
            refreshProfileAndNotifications()
        }
    }

    private fun bindViews(view: View) {
        tvSettingsStudentName = view.findViewById(R.id.tvSettingsStudentName)
        tvSettingsEmail = view.findViewById(R.id.tvSettingsEmail)
        btnManageAccount = view.findViewById(R.id.btnManageAccount)
        tvSettingsLevelTheme = view.findViewById(R.id.tvSettingsLevelTheme)
        layoutSettingsBadges = view.findViewById(R.id.layoutSettingsBadges)

        spnSettingsEduLevel = view.findViewById(R.id.spnSettingsEduLevel)
        spnSettingsStyle = view.findViewById(R.id.spnSettingsStyle)
        cbSetMath = view.findViewById(R.id.cbSetMath)
        cbSetScience = view.findViewById(R.id.cbSetScience)
        cbSetProg = view.findViewById(R.id.cbSetProg)
        cbSetHistory = view.findViewById(R.id.cbSetHistory)
        cbSetLang = view.findViewById(R.id.cbSetLang)
        btnSaveSettings = view.findViewById(R.id.btnSaveSettings)

        tv2FAStatus = view.findViewById(R.id.tv2FAStatus)
        btnConfigure2FA = view.findViewById(R.id.btnConfigure2FA)
        btnSendReminderNow = view.findViewById(R.id.btnSendReminderNow)
        btnSchedule5sReminder = view.findViewById(R.id.btnSchedule5sReminder)
        btnWeeklySummary = view.findViewById(R.id.btnWeeklySummary)
        layoutNotificationsList = view.findViewById(R.id.layoutNotificationsList)
        btnSettingsLogout = view.findViewById(R.id.btnSettingsLogout)
    }

    private fun setupSpinners() {
        val ctx = requireContext()
        spnSettingsEduLevel.adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            educationLevels
        )
        spnSettingsStyle.adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            explanationStyles
        )
    }

    private fun setupListeners() {
        btnManageAccount.setOnClickListener {
            startActivity(Intent(requireContext(), AccountManagementActivity::class.java))
        }

        btnSaveSettings.setOnClickListener {
            val uid = sessionManager.getUserId()
            val newLevel = spnSettingsEduLevel.selectedItem.toString()
            val newStyle = spnSettingsStyle.selectedItem.toString()

            val selectedSubjects = mutableListOf<String>()
            if (cbSetMath.isChecked) selectedSubjects.add("Mathematics")
            if (cbSetScience.isChecked) selectedSubjects.add("Science")
            if (cbSetProg.isChecked) selectedSubjects.add("Programming")
            if (cbSetHistory.isChecked) selectedSubjects.add("History")
            if (cbSetLang.isChecked) selectedSubjects.add("Languages")

            if (selectedSubjects.isEmpty()) {
                Toast.makeText(requireContext(), "Please keep at least one subject selected", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            sessionManager.updateLearningPreferences(newLevel, newStyle)
            if (uid != -1) {
                userRepository.updateLearningPreferences(
                    userId = uid,
                    educationLevel = newLevel,
                    preferredStyle = newStyle,
                    subjectsOfInterest = selectedSubjects.joinToString(", ")
                )
            }
            refreshProfileAndNotifications()
            Toast.makeText(
                requireContext(),
                "Preferences saved ($newLevel • $newStyle)",
                Toast.LENGTH_SHORT
            ).show()
        }

        btnConfigure2FA.setOnClickListener {
            showConfigure2FADialog()
        }

        btnSendReminderNow.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !notificationHelper.hasNotificationPermission()
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                dispatchStudyReminderNow()
            }
        }

        btnSchedule5sReminder.setOnClickListener {
            val uid = sessionManager.getUserId()
            val tracker = studyRepository.getProgressTracker(uid)
            val msg = if (tracker.bookmarkedCount > 0) {
                "Study Reminder: Review your ${tracker.bookmarkedCount} bookmarked explanation(s) in ${tracker.mostStudiedSubject}!"
            } else {
                "Study Reminder: Ask a question today to keep your learning streak growing!"
            }
            Toast.makeText(
                requireContext(),
                "Study reminder scheduled!",
                Toast.LENGTH_SHORT
            ).show()
            notificationHelper.scheduleReminder(
                userId = uid,
                delaySeconds = 5L,
                title = "AI Study Mentor Reminder",
                message = msg,
                type = "Reminder",
                targetTab = 1
            ) {
                if (isAdded) {
                    refreshProfileAndNotifications()
                }
            }
        }

        btnWeeklySummary.setOnClickListener {
            val uid = sessionManager.getUserId()
            val tracker = studyRepository.getProgressTracker(uid)
            val summaryMsg =
                "Weekly Recap: ${tracker.totalQuestionsAsked} questions asked, ${tracker.totalQuizzesTaken} quizzes completed (${String.format("%.0f%%", tracker.quizAccuracyRate)} accuracy), top subject: ${tracker.mostStudiedSubject}."
            notificationHelper.sendNotification(
                userId = uid,
                title = "Weekly Learning Summary",
                message = summaryMsg,
                type = "Summary",
                targetTab = 0
            )
            refreshProfileAndNotifications()
            Toast.makeText(requireContext(), "Weekly learning recap generated!", Toast.LENGTH_SHORT).show()
        }

        btnSettingsLogout.setOnClickListener {
            sessionManager.clearSession()
            Toast.makeText(requireContext(), "Signed out", Toast.LENGTH_SHORT).show()
            val intent = Intent(requireContext(), LoginActivity::class.java)
            startActivity(intent)
            activity?.finish()
        }
    }

    private fun showConfigure2FADialog() {
        val uid = sessionManager.getUserId()
        if (uid == -1) return
        val user = userRepository.getUserById(uid) ?: return

        if (user.hasTwoFactorEnabled) {
            AlertDialog.Builder(requireContext())
                .setTitle("Two-Factor Verification")
                .setMessage("Two-Factor PIN protection is currently active on your account. Would you like to change or disable it?")
                .setPositiveButton("Change PIN") { _, _ -> promptNewPinDialog(uid) }
                .setNeutralButton("Disable 2FA") { _, _ ->
                    userRepository.updateTwoFactorPin(uid, "")
                    refreshProfileAndNotifications()
                    Toast.makeText(requireContext(), "Two-Factor Verification disabled", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        } else {
            promptNewPinDialog(uid)
        }
    }

    private fun promptNewPinDialog(uid: Int) {
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val edtPin = EditText(requireContext()).apply {
            hint = "Enter 4 to 6 digit Security PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setPadding(pad, pad, pad, pad)
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Set Security PIN (2FA)")
            .setMessage("Choose a 4–6 digit PIN required whenever signing in to your account:")
            .setView(edtPin)
            .setPositiveButton("Save PIN") { _, _ ->
                val pin = edtPin.text.toString().trim()
                if (pin.length !in 4..6 || !pin.all { it.isDigit() }) {
                    Toast.makeText(requireContext(), "PIN must be 4 to 6 digits", Toast.LENGTH_SHORT).show()
                } else {
                    userRepository.updateTwoFactorPin(uid, pin)
                    refreshProfileAndNotifications()
                    Toast.makeText(requireContext(), "Two-Factor Verification enabled!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun dispatchStudyReminderNow() {
        val uid = sessionManager.getUserId()
        val tracker = studyRepository.getProgressTracker(uid)
        val msg = if (tracker.bookmarkedCount > 0) {
            "You have ${tracker.bookmarkedCount} bookmarked answer(s). Tap to review them now!"
        } else {
            "Stay sharp! Review your ${tracker.mostStudiedSubject} notes or try a quick practice quiz."
        }
        val pushedToOs = notificationHelper.sendNotification(
            userId = uid,
            title = "AI Study Mentor • Review Reminder",
            message = msg,
            type = "Reminder",
            targetTab = 1
        )
        refreshProfileAndNotifications()
        val toastText = if (pushedToOs) {
            "Study reminder sent!"
        } else {
            "Reminder saved to your notifications list."
        }
        Toast.makeText(requireContext(), toastText, Toast.LENGTH_SHORT).show()
    }

    private fun refreshProfileAndNotifications() {
        val uid = sessionManager.getUserId()
        if (uid == -1) return

        val user = userRepository.getUserById(uid)
        val username = user?.username ?: sessionManager.getUsername()
        val email = user?.email ?: sessionManager.getEmail()
        val eduLevel = user?.educationLevel ?: sessionManager.getEducationLevel()
        val style = user?.preferredExplanationStyle ?: sessionManager.getPreferredStyle()
        val interests = user?.interestSubjectList() ?: listOf("Mathematics", "Science")
        val xp = user?.xp ?: 0
        val level = user?.level ?: 1
        val badges = user?.badgeList() ?: listOf("Newcomer")
        val gamification = Gamification(xpEarned = xp, level = level, badges = badges.toMutableList())

        tvSettingsStudentName.text = username
        tvSettingsEmail.text = email
        tvSettingsLevelTheme.text = "Level $level • $xp XP • ${gamification.getAvatarTitle()}"

        val eduIdx = educationLevels.indexOf(eduLevel).coerceAtLeast(0)
        val styleIdx = explanationStyles.indexOf(style).coerceAtLeast(0)
        spnSettingsEduLevel.setSelection(eduIdx)
        spnSettingsStyle.setSelection(styleIdx)

        cbSetMath.isChecked = interests.any { it.equals("Mathematics", ignoreCase = true) }
        cbSetScience.isChecked = interests.any { it.equals("Science", ignoreCase = true) }
        cbSetProg.isChecked = interests.any { it.equals("Programming", ignoreCase = true) }
        cbSetHistory.isChecked = interests.any { it.equals("History", ignoreCase = true) }
        cbSetLang.isChecked = interests.any { it.equals("Languages", ignoreCase = true) }

        if (user?.hasTwoFactorEnabled == true) {
            tv2FAStatus.text = "Enabled • Sign-in protected with your Security PIN"
            btnConfigure2FA.text = "Manage PIN"
        } else {
            tv2FAStatus.text = "Disabled • Protect sign-in with a personal PIN"
            btnConfigure2FA.text = "Enable PIN"
        }

        renderBadges(badges)
        renderNotifications(uid)
    }

    private fun renderBadges(badges: List<String>) {
        layoutSettingsBadges.removeAllViews()
        val ctx = requireContext()
        val density = resources.displayMetrics.density

        badges.forEach { badge ->
            val pill = TextView(ctx).apply {
                text = badge
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                setBackgroundResource(R.drawable.bg_badge_purple)
                setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_workspace_premium, 0, 0, 0)
                compoundDrawablePadding = (6 * density).toInt()
                val hPad = (10 * density).toInt()
                val vPad = (6 * density).toInt()
                setPadding(hPad, vPad, hPad, vPad)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.marginEnd = (8 * density).toInt()
                layoutParams = lp
            }
            layoutSettingsBadges.addView(pill)
        }
    }

    private fun renderNotifications(userId: Int) {
        layoutNotificationsList.removeAllViews()
        val notifications = studyRepository.getNotificationsForUser(userId).take(8)
        val ctx = requireContext()
        val density = resources.displayMetrics.density
        val pad = (9 * density).toInt()

        if (notifications.isEmpty()) {
            val emptyTv = TextView(ctx).apply {
                text = "No recent notifications."
                textSize = 12f
                setTextColor(Color.parseColor("#78909C"))
            }
            layoutNotificationsList.addView(emptyTv)
            return
        }

        notifications.forEach { notif ->
            val isWarning = notif.type.equals("Warning", ignoreCase = true)
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(if (isWarning) R.drawable.bg_card_amber else R.drawable.bg_card_blue)
                val startPad = if (isWarning) (14 * density).toInt() else pad
                setPadding(startPad, pad, pad, pad)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = (6 * density).toInt()
                layoutParams = lp
            }

            val tvBody = TextView(ctx).apply {
                text = "[${notif.type}] ${notif.message}"
                textSize = 12f
                setTextColor(Color.parseColor("#263238"))
            }
            val tvTime = TextView(ctx).apply {
                text = notif.createdAt
                textSize = 10.5f
                setTextColor(Color.parseColor("#78909C"))
            }

            card.addView(tvBody)
            card.addView(tvTime)
            layoutNotificationsList.addView(card)
        }
    }
}
