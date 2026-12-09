package com.example.aimentor.Fragment

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.aimentor.R
import com.example.aimentor.models.Gamification
import com.example.aimentor.models.PracticeQuiz
import com.example.aimentor.models.Question
import com.example.aimentor.models.QuizQuestion
import com.example.aimentor.repositories.StudyRepository
import com.example.aimentor.repositories.UserRepository
import com.example.aimentor.services.AIEngine
import com.example.aimentor.utils.MathTextFormatter
import com.example.aimentor.utils.SessionManager
import org.json.JSONArray
import org.json.JSONObject

class QuizFragment : Fragment() {

    private lateinit var sessionManager: SessionManager
    private lateinit var userRepository: UserRepository
    private lateinit var studyRepository: StudyRepository
    private lateinit var aiEngine: AIEngine

    private lateinit var scrollQuiz: ScrollView
    private lateinit var tvQuizXpHeader: TextView
    private lateinit var spnQuizSubject: Spinner
    private lateinit var spnQuizDifficulty: Spinner
    private lateinit var btnStartQuiz: Button
    private lateinit var progressQuizLoading: ProgressBar

    private lateinit var layoutActiveQuiz: LinearLayout
    private lateinit var tvActiveQuizHeader: TextView
    private lateinit var layoutQuestionsContainer: LinearLayout
    private lateinit var btnSubmitQuiz: Button

    private lateinit var layoutQuizResult: LinearLayout
    private lateinit var tvQuizResultScore: TextView
    private lateinit var tvQuizResultXp: TextView
    private lateinit var tvQuizResultFeedback: TextView
    private lateinit var tvQuizDetailedReview: TextView
    private lateinit var layoutLeaderboardRows: LinearLayout

    private val difficulties = arrayOf("Easy", "Medium", "Hard")
    private var activeQuiz: PracticeQuiz? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_quiz, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        sessionManager = SessionManager(ctx)
        userRepository = UserRepository(ctx)
        studyRepository = StudyRepository(ctx)
        aiEngine = AIEngine(ctx)

        bindViews(view)
        setupSpinners()
        setupActions()
        restoreCachedQuizIfAny()
        refreshHeaderAndLeaderboard()
    }

    override fun onResume() {
        super.onResume()
        if (::sessionManager.isInitialized) {
            applySuggestedSubjectIfAny()
            refreshHeaderAndLeaderboard()
        }
    }

    private fun bindViews(view: View) {
        scrollQuiz = view.findViewById(R.id.scrollQuiz)
        tvQuizXpHeader = view.findViewById(R.id.tvQuizXpHeader)
        spnQuizSubject = view.findViewById(R.id.spnQuizSubject)
        spnQuizDifficulty = view.findViewById(R.id.spnQuizDifficulty)
        btnStartQuiz = view.findViewById(R.id.btnStartQuiz)
        progressQuizLoading = view.findViewById(R.id.progressQuizLoading)

        layoutActiveQuiz = view.findViewById(R.id.layoutActiveQuiz)
        tvActiveQuizHeader = view.findViewById(R.id.tvActiveQuizHeader)
        layoutQuestionsContainer = view.findViewById(R.id.layoutQuestionsContainer)
        btnSubmitQuiz = view.findViewById(R.id.btnSubmitQuiz)

        layoutQuizResult = view.findViewById(R.id.layoutQuizResult)
        tvQuizResultScore = view.findViewById(R.id.tvQuizResultScore)
        tvQuizResultXp = view.findViewById(R.id.tvQuizResultXp)
        tvQuizResultFeedback = view.findViewById(R.id.tvQuizResultFeedback)
        tvQuizDetailedReview = view.findViewById(R.id.tvQuizDetailedReview)
        layoutLeaderboardRows = view.findViewById(R.id.layoutLeaderboardRows)
    }

    private fun setupSpinners() {
        val ctx = requireContext()
        spnQuizSubject.adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            Question.SUBJECT_LIST
        )
        spnQuizDifficulty.adapter = ArrayAdapter(
            ctx,
            android.R.layout.simple_spinner_dropdown_item,
            difficulties
        )
        spnQuizDifficulty.setSelection(1) // Default: Medium
        applySuggestedSubjectIfAny()
    }

    private fun applySuggestedSubjectIfAny() {
        val suggested = sessionManager.getSuggestedQuizSubject()
        if (suggested.isNotBlank()) {
            val idx = Question.SUBJECT_LIST.indexOfFirst { it.equals(suggested, ignoreCase = true) }
            if (idx >= 0) {
                spnQuizSubject.setSelection(idx)
            }
            sessionManager.setSuggestedQuizSubject("")
            return
        }
        val uid = sessionManager.getUserId()
        if (uid != -1) {
            val firstInterest = userRepository.getUserById(uid)?.interestSubjectList()?.firstOrNull()
            if (firstInterest != null) {
                val idx = Question.SUBJECT_LIST.indexOfFirst { it.equals(firstInterest, ignoreCase = true) }
                if (idx >= 0) spnQuizSubject.setSelection(idx)
            }
        }
    }

    private fun setupActions() {
        btnStartQuiz.setOnClickListener {
            startNewPracticeQuiz()
        }
        btnSubmitQuiz.setOnClickListener {
            submitCurrentQuiz()
        }
    }

    private fun startNewPracticeQuiz() {
        val uid = sessionManager.getUserId()
        if (uid == -1) return

        val subject = spnQuizSubject.selectedItem.toString()
        val difficulty = spnQuizDifficulty.selectedItem.toString()
        val eduLevel = sessionManager.getEducationLevel()
        val apiKey = sessionManager.getGeminiApiKey()

        btnStartQuiz.isEnabled = false
        progressQuizLoading.visibility = View.VISIBLE
        layoutQuizResult.visibility = View.GONE

        aiEngine.generatePracticeQuizAsync(
            userId = uid,
            subject = subject,
            difficultyLevel = difficulty,
            educationLevel = eduLevel,
            geminiApiKey = apiKey
        ) { questions, isLiveGemini ->
            if (!isAdded) return@generatePracticeQuizAsync
            btnStartQuiz.isEnabled = true
            progressQuizLoading.visibility = View.GONE

            val quiz = PracticeQuiz(
                userId = uid,
                subject = subject,
                difficultyLevel = difficulty,
                totalQuestions = questions.size,
                questions = questions
            )
            activeQuiz = quiz
            cacheOngoingQuiz(quiz)

            val srcLabel = if (isLiveGemini) "Gemini AI Generated ($eduLevel)" else "Offline Question Bank"
            renderActiveQuiz(quiz, "$subject • $difficulty • $srcLabel")
        }
    }

    private fun renderActiveQuiz(quiz: PracticeQuiz, headerLabel: String) {
        layoutActiveQuiz.visibility = View.VISIBLE
        tvActiveQuizHeader.text = headerLabel
        layoutQuestionsContainer.removeAllViews()

        val ctx = requireContext()
        val density = resources.displayMetrics.density
        val pad = (10 * density).toInt()

        quiz.questions.forEachIndexed { index, qq ->
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card_blue)
                setPadding(pad, pad, pad, pad)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = (10 * density).toInt()
                layoutParams = lp
            }

            val tvTitle = TextView(ctx).apply {
                text = MathTextFormatter.formatRich("${index + 1}. ${qq.questionText} (${qq.questionType})")
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
            }
            card.addView(tvTitle)

            if (qq.questionType.equals("Multiple Choice", ignoreCase = true) && qq.options.isNotEmpty()) {
                val radioGroup = RadioGroup(ctx).apply {
                    orientation = RadioGroup.VERTICAL
                }
                qq.options.forEach { opt ->
                    val rb = RadioButton(ctx).apply {
                        tag = opt
                        text = MathTextFormatter.formatRich(opt)
                        textSize = 13f
                        setTextColor(Color.parseColor("#263238"))
                        isChecked = qq.userAnswer.equals(opt, ignoreCase = true)
                    }
                    radioGroup.addView(rb)
                }
                radioGroup.setOnCheckedChangeListener { group, checkedId ->
                    val selectedRb = group.findViewById<RadioButton>(checkedId)
                    if (selectedRb != null) {
                        qq.userAnswer = (selectedRb.tag as? String) ?: selectedRb.text.toString()
                        cacheOngoingQuiz(quiz)
                    }
                }
                card.addView(radioGroup)
            } else {
                val placeholder = if (qq.questionType.equals("Short Answer", ignoreCase = true)) {
                    "Write your concise short answer..."
                } else {
                    "Fill in the blank..."
                }
                val edtBlank = EditText(ctx).apply {
                    hint = placeholder
                    setText(qq.userAnswer)
                    textSize = 13.5f
                    setBackgroundResource(R.drawable.bg_card_white)
                    setPadding(pad, pad / 2, pad, pad / 2)
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    lp.topMargin = (6 * density).toInt()
                    layoutParams = lp
                }
                edtBlank.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        qq.userAnswer = s?.toString()?.trim() ?: ""
                        cacheOngoingQuiz(quiz)
                    }
                    override fun afterTextChanged(s: Editable?) {}
                })
                card.addView(edtBlank)
            }

            layoutQuestionsContainer.addView(card)
        }
    }

    // Grade submitted PracticeQuiz and update XP & ProgressTracker
    private fun submitCurrentQuiz() {
        val quiz = activeQuiz ?: return

        // Validate that no question is left unanswered
        val hasUnanswered = quiz.questions.any { it.userAnswer.isBlank() }
        if (hasUnanswered) {
            AlertDialog.Builder(requireContext())
                .setTitle("Incomplete Quiz")
                .setMessage("Please complete all questions before submitting.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val uid = sessionManager.getUserId()
        if (uid == -1) return

        val correctCount = quiz.evaluateAnswer()
        studyRepository.savePracticeQuizResult(quiz)
        sessionManager.clearOngoingQuizJson()

        val xpEarned = Gamification.XP_COMPLETE_QUIZ_BASE + (correctCount * Gamification.XP_PER_CORRECT_ANSWER)
        val tracker = studyRepository.getProgressTracker(uid)
        val (updatedUser, leveledUp) = userRepository.awardXP(
            userId = uid,
            points = xpEarned,
            totalQuestions = tracker.totalQuestionsAsked,
            quizAccuracy = tracker.quizAccuracyRate
        )

        // Repeated Mistake Alert notification when accuracy < 60%
        if (quiz.accuracyRate < 60.0) {
            studyRepository.addNotification(
                userId = uid,
                message = "Repeated mistake alert in ${quiz.subject} (${String.format("%.0f%%", quiz.accuracyRate)}). Review your saved step-by-step answers!",
                type = "Warning"
            )
        }

        layoutActiveQuiz.visibility = View.GONE
        layoutQuizResult.visibility = View.VISIBLE

        val total = quiz.questions.size
        tvQuizResultScore.text = "Score: $correctCount / $total (${String.format("%.0f%%", quiz.accuracyRate)})"
        tvQuizResultXp.text = if (leveledUp) {
            "+$xpEarned XP • Level ${updatedUser?.level ?: 1}"
        } else {
            "+$xpEarned XP"
        }
        tvQuizResultFeedback.text = quiz.provideFeedback()

        val reviewBuilder = StringBuilder()
        quiz.questions.forEachIndexed { idx, qq ->
            val ok = qq.checkAnswer()
            val mark = if (ok) "[Correct]" else "[Incorrect]"
            reviewBuilder.append("${idx + 1}. $mark Your answer: \"${qq.userAnswer}\"\n")
            if (!ok) {
                reviewBuilder.append("   Correct answer: \"${qq.correctAnswer}\"\n")
            }
            if (qq.explanation.isNotBlank()) {
                reviewBuilder.append("   Explanation: ${qq.explanation}\n")
            }
            if (idx < quiz.questions.lastIndex) reviewBuilder.append("\n")
        }
        tvQuizDetailedReview.text = MathTextFormatter.formatRich(reviewBuilder.toString())

        activeQuiz = null
        refreshHeaderAndLeaderboard()
        Toast.makeText(requireContext(), "Quiz graded! +$xpEarned XP", Toast.LENGTH_SHORT).show()

        scrollQuiz.post {
            scrollQuiz.smoothScrollTo(0, layoutQuizResult.top)
        }
    }

    // Persist and restore ongoing quiz progress locally
    private fun cacheOngoingQuiz(quiz: PracticeQuiz) {
        try {
            val root = JSONObject().apply {
                put("userId", quiz.userId)
                put("subject", quiz.subject)
                put("difficultyLevel", quiz.difficultyLevel)
                put("questions", JSONArray().apply {
                    quiz.questions.forEach { qq ->
                        put(JSONObject().apply {
                            put("questionText", qq.questionText)
                            put("questionType", qq.questionType)
                            put("options", JSONArray(qq.options))
                            put("correctAnswer", qq.correctAnswer)
                            put("userAnswer", qq.userAnswer)
                            put("explanation", qq.explanation)
                        })
                    }
                })
            }
            sessionManager.saveOngoingQuizJson(root.toString())
        } catch (_: Exception) {
        }
    }

    private fun restoreCachedQuizIfAny() {
        val raw = sessionManager.getOngoingQuizJson()
        if (raw.isBlank()) return
        val uid = sessionManager.getUserId()
        try {
            val root = JSONObject(raw)
            if (root.optInt("userId", -1) != uid) return
            val subject = root.getString("subject")
            val difficulty = root.getString("difficultyLevel")
            val qArr = root.getJSONArray("questions")
            val list = mutableListOf<QuizQuestion>()
            for (i in 0 until qArr.length()) {
                val obj = qArr.getJSONObject(i)
                val optsArr = obj.optJSONArray("options")
                val opts = mutableListOf<String>()
                if (optsArr != null) {
                    for (j in 0 until optsArr.length()) opts.add(optsArr.getString(j))
                }
                list.add(
                    QuizQuestion(
                        questionText = obj.getString("questionText"),
                        questionType = obj.getString("questionType"),
                        options = opts,
                        correctAnswer = obj.getString("correctAnswer"),
                        userAnswer = obj.optString("userAnswer", ""),
                        explanation = obj.optString("explanation", "")
                    )
                )
            }
            if (list.isNotEmpty()) {
                val restored = PracticeQuiz(
                    userId = uid,
                    subject = subject,
                    difficultyLevel = difficulty,
                    totalQuestions = list.size,
                    questions = list
                )
                activeQuiz = restored
                renderActiveQuiz(restored, "$subject • $difficulty (Restored Cached Progress)")
            }
        } catch (_: Exception) {
            sessionManager.clearOngoingQuizJson()
        }
    }

    private fun refreshHeaderAndLeaderboard() {
        val uid = sessionManager.getUserId()
        if (uid == -1) return
        val currentUser = userRepository.getUserById(uid)
        tvQuizXpHeader.text = "Lv. ${currentUser?.level ?: 1} • ${currentUser?.xp ?: 0} XP"

        layoutLeaderboardRows.removeAllViews()
        val leaders = userRepository.getLeaderboard()
        val ctx = requireContext()
        val density = resources.displayMetrics.density
        val pad = (9 * density).toInt()

        leaders.forEachIndexed { index, student ->
            val isMe = student.id == uid || student.username.equals(currentUser?.username, ignoreCase = true)
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(pad, pad, pad, pad)
                setBackgroundResource(if (isMe) R.drawable.bg_badge_purple else R.drawable.bg_card_blue)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = (6 * density).toInt()
                layoutParams = lp
            }

            val tvRankBadge = TextView(ctx).apply {
                text = "${index + 1}"
                textSize = 12f
                gravity = android.view.Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (index < 3) "#1D4ED8" else "#475569"))
                setBackgroundResource(R.drawable.bg_card_white)
                val size = (26 * density).toInt()
                val rLp = LinearLayout.LayoutParams(size, size)
                rLp.marginEnd = (10 * density).toInt()
                layoutParams = rLp
            }

            val tvRankAndName = TextView(ctx).apply {
                val meSuffix = if (isMe) " (You)" else ""
                text = "${student.username}$meSuffix\n${student.educationLevel} • Level ${student.level}"
                textSize = 12.5f
                setTypeface(null, if (isMe) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor("#0F172A"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvXp = TextView(ctx).apply {
                text = "${student.xp} XP"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1D4ED8"))
            }

            row.addView(tvRankBadge)
            row.addView(tvRankAndName)
            row.addView(tvXp)
            layoutLeaderboardRows.addView(row)
        }
    }
}
