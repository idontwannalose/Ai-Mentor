package com.example.aimentor.Fragment

import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.example.aimentor.R
import com.example.aimentor.models.Gamification
import com.example.aimentor.models.Question
import com.example.aimentor.repositories.StudyRepository
import com.example.aimentor.repositories.UserRepository
import com.example.aimentor.services.AIEngine
import com.example.aimentor.utils.MathTextFormatter
import com.example.aimentor.utils.SessionManager
import java.io.File
import java.io.FileOutputStream

class HomeFragment : Fragment() {

    private lateinit var sessionManager: SessionManager
    private lateinit var userRepository: UserRepository
    private lateinit var studyRepository: StudyRepository
    private lateinit var aiEngine: AIEngine

    // Dashboard Views
    private lateinit var scrollHome: ScrollView
    private lateinit var tvWelcomeStudent: TextView
    private lateinit var tvActiveContext: TextView
    private lateinit var tvLevelBadge: TextView
    private lateinit var progressXp: ProgressBar
    private lateinit var tvAvatarReward: TextView
    private lateinit var tvMetricQuestions: TextView
    private lateinit var tvMetricAccuracy: TextView
    private lateinit var tvMetricTopSubject: TextView
    private lateinit var tvMetricTimeSpent: TextView
    private lateinit var tvInsightsTitle: TextView
    private lateinit var tvInsightsBody: TextView

    // Ask AI Views
    private lateinit var spnHomeEduLevel: Spinner
    private lateinit var spnHomeStyle: Spinner
    private lateinit var edtQuestionInput: EditText
    private lateinit var layoutImagePreview: LinearLayout
    private lateinit var imgSelectedHomework: ImageView
    private lateinit var tvImageStatus: TextView
    private lateinit var btnRemoveImage: Button
    private lateinit var btnUploadImage: ImageButton
    private lateinit var btnAskAi: ImageButton
    private lateinit var progressAiLoading: ProgressBar

    // Answer Card Views
    private lateinit var layoutAnswerCard: LinearLayout
    private lateinit var tvAnsSubjectDiff: TextView
    private lateinit var btnBookmarkAnswer: Button
    private lateinit var tvAnsSourcePerformance: TextView
    private lateinit var tvAnsFinalContent: TextView
    private lateinit var tvAnsSteps: TextView
    private lateinit var tvAnsKeyConcepts: TextView
    private lateinit var tvAnsCommonMistakes: TextView
    private lateinit var btnSimplifyExplanation: Button
    private lateinit var btnAlternativeSolution: Button
    private lateinit var tvExtraSupportBox: TextView
    private lateinit var layoutFollowUpSection: LinearLayout
    private lateinit var layoutFollowUpChips: LinearLayout

    private val educationLevels = arrayOf("Middle School", "High School", "University")
    private val explanationStyles = arrayOf("Step-by-step", "Detailed", "Short")

    private var isInitializingSpinners = true
    private var attachedImageUri: String = ""
    private var currentDisplayedQuestion: Question? = null
    private var rewardedSimplifyForCurrent = false

    private val cameraCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            handleCapturedCameraBitmap(bitmap)
        }
    }

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            handlePickedHomeworkImage(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        sessionManager = SessionManager(ctx)
        userRepository = UserRepository(ctx)
        studyRepository = StudyRepository(ctx)
        aiEngine = AIEngine(ctx)

        bindViews(view)
        setupPreferenceSpinners()
        setupSampleChips(view)
        setupActionListeners()
        refreshDashboard()
    }

    override fun onResume() {
        super.onResume()
        if (::sessionManager.isInitialized) {
            syncSpinnersFromSession()
            refreshDashboard()
        }
    }

    private fun bindViews(view: View) {
        scrollHome = view.findViewById(R.id.scrollHome)
        tvWelcomeStudent = view.findViewById(R.id.tvWelcomeStudent)
        tvActiveContext = view.findViewById(R.id.tvActiveContext)
        tvLevelBadge = view.findViewById(R.id.tvLevelBadge)
        progressXp = view.findViewById(R.id.progressXp)
        tvAvatarReward = view.findViewById(R.id.tvAvatarReward)
        tvMetricQuestions = view.findViewById(R.id.tvMetricQuestions)
        tvMetricAccuracy = view.findViewById(R.id.tvMetricAccuracy)
        tvMetricTopSubject = view.findViewById(R.id.tvMetricTopSubject)
        tvMetricTimeSpent = view.findViewById(R.id.tvMetricTimeSpent)
        tvInsightsTitle = view.findViewById(R.id.tvInsightsTitle)
        tvInsightsBody = view.findViewById(R.id.tvInsightsBody)

        spnHomeEduLevel = view.findViewById(R.id.spnHomeEduLevel)
        spnHomeStyle = view.findViewById(R.id.spnHomeStyle)
        edtQuestionInput = view.findViewById(R.id.edtQuestionInput)
        layoutImagePreview = view.findViewById(R.id.layoutImagePreview)
        imgSelectedHomework = view.findViewById(R.id.imgSelectedHomework)
        tvImageStatus = view.findViewById(R.id.tvImageStatus)
        btnRemoveImage = view.findViewById(R.id.btnRemoveImage)
        btnUploadImage = view.findViewById(R.id.btnUploadImage)
        btnAskAi = view.findViewById(R.id.btnAskAi)
        progressAiLoading = view.findViewById(R.id.progressAiLoading)

        layoutAnswerCard = view.findViewById(R.id.layoutAnswerCard)
        tvAnsSubjectDiff = view.findViewById(R.id.tvAnsSubjectDiff)
        btnBookmarkAnswer = view.findViewById(R.id.btnBookmarkAnswer)
        tvAnsSourcePerformance = view.findViewById(R.id.tvAnsSourcePerformance)
        tvAnsFinalContent = view.findViewById(R.id.tvAnsFinalContent)
        tvAnsSteps = view.findViewById(R.id.tvAnsSteps)
        tvAnsKeyConcepts = view.findViewById(R.id.tvAnsKeyConcepts)
        tvAnsCommonMistakes = view.findViewById(R.id.tvAnsCommonMistakes)
        btnSimplifyExplanation = view.findViewById(R.id.btnSimplifyExplanation)
        btnAlternativeSolution = view.findViewById(R.id.btnAlternativeSolution)
        tvExtraSupportBox = view.findViewById(R.id.tvExtraSupportBox)
        layoutFollowUpSection = view.findViewById(R.id.layoutFollowUpSection)
        layoutFollowUpChips = view.findViewById(R.id.layoutFollowUpChips)
    }

    private fun setupPreferenceSpinners() {
        val ctx = requireContext()
        spnHomeEduLevel.adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            educationLevels
        )
        spnHomeStyle.adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            explanationStyles
        )
        syncSpinnersFromSession()

        val listener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (isInitializingSpinners) return
                val newLevel = spnHomeEduLevel.selectedItem.toString()
                val newStyle = spnHomeStyle.selectedItem.toString()
                val uid = sessionManager.getUserId()
                sessionManager.updateLearningPreferences(newLevel, newStyle)
                if (uid != -1) {
                    userRepository.updateLearningPreferences(uid, newLevel, newStyle)
                }
                tvActiveContext.text = "$newLevel • $newStyle Mode"
                Toast.makeText(
                    requireContext(),
                    "AI prompt updated: $newLevel ($newStyle)",
                    Toast.LENGTH_SHORT
                ).show()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spnHomeEduLevel.onItemSelectedListener = listener
        spnHomeStyle.onItemSelectedListener = listener
    }

    private fun syncSpinnersFromSession() {
        isInitializingSpinners = true
        val levelIdx = educationLevels.indexOf(sessionManager.getEducationLevel()).coerceAtLeast(0)
        val styleIdx = explanationStyles.indexOf(sessionManager.getPreferredStyle()).coerceAtLeast(0)
        spnHomeEduLevel.setSelection(levelIdx, false)
        spnHomeStyle.setSelection(styleIdx, false)
        spnHomeEduLevel.post { isInitializingSpinners = false }
    }

    private fun setupSampleChips(view: View) {
        view.findViewById<TextView>(R.id.chipSampleMath).setOnClickListener {
            edtQuestionInput.setText("Solve 2x + 6 = 14")
        }
        view.findViewById<TextView>(R.id.chipSampleQuad).setOnClickListener {
            edtQuestionInput.setText("Solve quadratic equation: x² - 5x + 6 = 0")
        }
        view.findViewById<TextView>(R.id.chipSamplePhysics).setOnClickListener {
            edtQuestionInput.setText("Explain Newton's 2nd Law of Motion")
        }
        view.findViewById<TextView>(R.id.chipSampleOop).setOnClickListener {
            edtQuestionInput.setText("What is OOP Polymorphism in Kotlin?")
        }
        view.findViewById<TextView>(R.id.chipSampleEnglish).setOnClickListener {
            edtQuestionInput.setText("Compare Past Simple vs Present Perfect tense")
        }
    }

    private fun setupActionListeners() {
        btnUploadImage.setOnClickListener {
            showHomeworkScanDialog()
        }

        btnRemoveImage.setOnClickListener {
            attachedImageUri = ""
            layoutImagePreview.visibility = View.GONE
        }

        btnAskAi.setOnClickListener {
            submitQuestionToAi()
        }

        btnBookmarkAnswer.setOnClickListener {
            val q = currentDisplayedQuestion ?: return@setOnClickListener
            val newStatus = !q.isBookmarked
            if (studyRepository.setBookmarkStatus(q.id, newStatus)) {
                currentDisplayedQuestion = q.copy(isBookmarked = newStatus)
                updateBookmarkButton(newStatus)
                if (newStatus) {
                    val uid = sessionManager.getUserId()
                    if (uid != -1) {
                        userRepository.awardXP(uid, Gamification.XP_BOOKMARK)
                        refreshDashboard()
                    }
                    Toast.makeText(
                        requireContext(),
                        "Answer bookmarked for offline review (+${Gamification.XP_BOOKMARK} XP)!",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(requireContext(), "Bookmark removed", Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnSimplifyExplanation.setOnClickListener {
            val ans = currentDisplayedQuestion?.answer ?: return@setOnClickListener
            tvExtraSupportBox.visibility = View.VISIBLE
            tvExtraSupportBox.text = MathTextFormatter.formatRich("**Simplified Explanation:**\n${ans.simplifyExplanation()}")
            if (!rewardedSimplifyForCurrent) {
                rewardedSimplifyForCurrent = true
                val uid = sessionManager.getUserId()
                if (uid != -1) {
                    userRepository.awardXP(uid, Gamification.XP_REVIEW_SIMPLIFY)
                    refreshDashboard()
                }
                Toast.makeText(
                    requireContext(),
                    "Reviewed simplified explanation (+${Gamification.XP_REVIEW_SIMPLIFY} XP)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        btnAlternativeSolution.setOnClickListener {
            val ans = currentDisplayedQuestion?.answer ?: return@setOnClickListener
            tvExtraSupportBox.visibility = View.VISIBLE
            tvExtraSupportBox.text = MathTextFormatter.formatRich("**Alternative Solution:**\n${ans.provideAlternativeSolution()}")
        }
    }

    private fun showHomeworkScanDialog() {
        val options = arrayOf(
            "Take Photo with Camera",
            "Choose Photo from Gallery"
        )
        AlertDialog.Builder(requireContext())
            .setTitle("Attach Homework Photo")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> cameraCaptureLauncher.launch(null)
                    1 -> imagePickerLauncher.launch("image/*")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun handleCapturedCameraBitmap(bitmap: Bitmap) {
        if (bitmap.width < 50 || bitmap.height < 50) {
            AlertDialog.Builder(requireContext())
                .setTitle("Unreadable Photo")
                .setMessage("Image unrecognizable. Please retake the photo.")
                .setPositiveButton("Retake", null)
                .show()
            return
        }
        try {
            val dir = File(requireContext().filesDir, "homework_uploads")
            if (!dir.exists()) dir.mkdirs()
            val photoFile = File(dir, "hw_${System.currentTimeMillis()}.jpg")
            FileOutputStream(photoFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            attachedImageUri = Uri.fromFile(photoFile).toString()
            imgSelectedHomework.setImageBitmap(bitmap)
            tvImageStatus.text = "Homework photo captured (${bitmap.width}x${bitmap.height}px)"
            layoutImagePreview.visibility = View.VISIBLE
            if (edtQuestionInput.text.toString().trim().isEmpty()) {
                edtQuestionInput.setText("Solve and explain the problem shown in this image.")
            }
        } catch (_: Exception) {
            Toast.makeText(requireContext(), "Could not save captured photo.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handlePickedHomeworkImage(uri: Uri) {
        try {
            val inputStream = requireContext().contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            if (bitmap == null || bitmap.width < 50 || bitmap.height < 50) {
                AlertDialog.Builder(requireContext())
                    .setTitle("Unreadable Photo")
                    .setMessage("Image unrecognizable. Please retake the photo.")
                    .setPositiveButton("OK", null)
                    .show()
                return
            }
            attachedImageUri = uri.toString()
            imgSelectedHomework.setImageBitmap(bitmap)
            tvImageStatus.text = "Homework photo attached (${bitmap.width}x${bitmap.height}px)"
            layoutImagePreview.visibility = View.VISIBLE
            if (edtQuestionInput.text.toString().trim().isEmpty()) {
                edtQuestionInput.setText("Solve and explain the problem shown in this image.")
            }
        } catch (_: Exception) {
            Toast.makeText(
                requireContext(),
                "Image unrecognizable. Please retake the photo.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun submitQuestionToAi() {
        val questionText = edtQuestionInput.text.toString().trim()
        if (questionText.isEmpty()) {
            edtQuestionInput.error = "Please type a question or scan a homework photo"
            edtQuestionInput.requestFocus()
            return
        }

        val uid = sessionManager.getUserId()
        if (uid == -1) {
            Toast.makeText(requireContext(), "Session expired. Please login again.", Toast.LENGTH_SHORT).show()
            return
        }

        val eduLevel = spnHomeEduLevel.selectedItem.toString()
        val style = spnHomeStyle.selectedItem.toString()
        val apiKey = sessionManager.getGeminiApiKey()

        btnAskAi.isEnabled = false
        progressAiLoading.visibility = View.VISIBLE

        aiEngine.generateAnswer(
            userId = uid,
            rawQuestion = questionText,
            imageUrl = attachedImageUri,
            educationLevel = eduLevel,
            explanationStyle = style,
            geminiApiKey = apiKey
        ) { result ->
            if (!isAdded) return@generateAnswer
            btnAskAi.isEnabled = true
            progressAiLoading.visibility = View.GONE

            result.onSuccess { outcome ->
                currentDisplayedQuestion = outcome.savedQuestion
                rewardedSimplifyForCurrent = false
                renderAnswerCard(outcome)
                refreshDashboard()

                // Xoa anh dinh kem sau khi da gui xong
                attachedImageUri = ""
                layoutImagePreview.visibility = View.GONE

                val msg = if (outcome.leveledUp) {
                    "Level Up! Reached Level ${outcome.newLevel} (+${outcome.xpAwarded} XP)"
                } else {
                    "Saved to History (+${outcome.xpAwarded} XP)"
                }
                Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()

                scrollHome.post {
                    scrollHome.smoothScrollTo(0, layoutAnswerCard.top)
                }
            }.onFailure { err ->
                AlertDialog.Builder(requireContext())
                    .setTitle("Submission Blocked / Error")
                    .setMessage(err.message ?: "Unable to process your question right now.")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    private fun renderAnswerCard(outcome: AIEngine.GenerationOutcome) {
        val q = outcome.savedQuestion
        val ans = q.answer ?: return

        layoutAnswerCard.visibility = View.VISIBLE
        tvExtraSupportBox.visibility = View.GONE

        tvAnsSubjectDiff.text = "${q.subject} • ${q.difficultyLevel}"
        updateBookmarkButton(q.isBookmarked)

        val latencyFmt = String.format("%.1f", ans.responseTimeMs)
        tvAnsSourcePerformance.text =
            "${outcome.sourceLabel} • $latencyFmt ms\nContext: ${ans.educationLevelApplied} (${ans.explanationStyleApplied})"

        if (outcome.isFromCache) {
            tvAnsSourcePerformance.setBackgroundResource(R.drawable.bg_badge_green)
            tvAnsSourcePerformance.setTextColor(Color.parseColor("#15803D"))
        } else {
            tvAnsSourcePerformance.setBackgroundResource(R.drawable.bg_badge_purple)
            tvAnsSourcePerformance.setTextColor(Color.parseColor("#1D4ED8"))
        }

        tvAnsFinalContent.text = MathTextFormatter.formatRich(ans.content)
        tvAnsSteps.text = MathTextFormatter.formatRich(ans.stepByStepExplanation)
        tvAnsKeyConcepts.text = MathTextFormatter.formatRich(ans.keyConceptSummary)
        tvAnsCommonMistakes.text = MathTextFormatter.formatRich(
            ans.commonMistakesWarning.ifBlank {
                "Double-check signs, units, and all given constraints."
            }
        )

        // Render Suggested Follow-up Questions for Practice
        val followUps = ans.followUpQuestions.ifEmpty {
            listOf(
                "Give me a practice problem similar to this ${q.subject} question",
                "Explain the key intuition behind this ${q.subject} concept"
            )
        }
        layoutFollowUpSection.visibility = View.VISIBLE
        layoutFollowUpChips.removeAllViews()
        val density = resources.displayMetrics.density
        val padH = (12 * density).toInt()
        val padV = (8 * density).toInt()

        followUps.forEach { followUp ->
            val cleanFollowUp = MathTextFormatter.toCleanMathString(followUp)
            val chip = TextView(requireContext()).apply {
                text = MathTextFormatter.formatRich(cleanFollowUp)
                textSize = 13f
                setTextColor(Color.parseColor("#0F172A"))
                setBackgroundResource(R.drawable.bg_btn_secondary)
                setPadding(padH, padV, padH, padV)
                setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_arrow_forward, 0)
                compoundDrawablePadding = (8 * density).toInt()
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = (6 * density).toInt()
                layoutParams = lp
                setOnClickListener {
                    edtQuestionInput.setText(cleanFollowUp)
                    submitQuestionToAi()
                }
            }
            layoutFollowUpChips.addView(chip)
        }
    }

    private fun updateBookmarkButton(isBookmarked: Boolean) {
        val iconRes = if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_border
        btnBookmarkAnswer.setCompoundDrawablesWithIntrinsicBounds(iconRes, 0, 0, 0)
        btnBookmarkAnswer.text = if (isBookmarked) "Saved" else "Save"
        btnBookmarkAnswer.setTextColor(
            Color.parseColor(if (isBookmarked) "#1D4ED8" else "#0F172A")
        )
    }

    private fun refreshDashboard() {
        val uid = sessionManager.getUserId()
        if (uid == -1) return

        val user = userRepository.getUserById(uid)
        val tracker = studyRepository.getProgressTracker(uid)

        val username = user?.username ?: sessionManager.getUsername()
        val eduLevel = user?.educationLevel ?: sessionManager.getEducationLevel()
        val style = user?.preferredExplanationStyle ?: sessionManager.getPreferredStyle()
        val xp = user?.xp ?: 0
        val level = user?.level ?: 1
        val badges = user?.badgeList() ?: listOf("Newcomer")

        val gamification = Gamification(xpEarned = xp, level = level, badges = badges.toMutableList())

        tvWelcomeStudent.text = "Hi, $username!"
        tvActiveContext.text = "$eduLevel • $style Mode"
        tvLevelBadge.text = "Lv. $level • $xp XP"
        progressXp.progress = gamification.xpProgressInCurrentLevel()
        tvAvatarReward.text = "${gamification.getAvatarTitle()} • Badges: ${badges.size}"

        tvMetricQuestions.text = tracker.totalQuestionsAsked.toString()
        tvMetricAccuracy.text = String.format("%.0f%%", tracker.quizAccuracyRate)
        tvMetricTopSubject.text = tracker.mostStudiedSubject
        tvMetricTimeSpent.text = String.format("%.0f min", tracker.timeSpentLearning.coerceAtLeast(1.0))

        if (tracker.totalQuestionsAsked == 0 && tracker.totalQuizzesTaken == 0) {
            val interests = user?.subjectsOfInterest ?: "Mathematics, Science"
            tvInsightsTitle.text = "Ready to Start Learning"
            tvInsightsBody.text =
                "Your AI Study Mentor is personalized for $eduLevel ($interests). Ask a question or snap a homework photo below to begin!"
        } else {
            tvInsightsTitle.text = "AI Learning Insights"
            tvInsightsBody.text = aiEngine.generateLearningInsights(tracker, eduLevel)
        }
    }
}
