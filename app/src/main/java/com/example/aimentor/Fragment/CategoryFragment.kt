package com.example.aimentor.Fragment

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.aimentor.MainActivity
import com.example.aimentor.R
import com.example.aimentor.adapter.QuestionHistoryAdapter
import com.example.aimentor.models.Gamification
import com.example.aimentor.models.Question
import com.example.aimentor.repositories.StudyRepository
import com.example.aimentor.repositories.UserRepository
import com.example.aimentor.utils.MathTextFormatter
import com.example.aimentor.utils.SessionManager

class CategoryFragment : Fragment() {

    private lateinit var sessionManager: SessionManager
    private lateinit var studyRepository: StudyRepository
    private lateinit var userRepository: UserRepository
    private lateinit var historyAdapter: QuestionHistoryAdapter

    private lateinit var tvLibrarySubtitle: TextView
    private lateinit var layoutReviewSuggestion: LinearLayout
    private lateinit var tvReviewSuggestionBody: TextView
    private lateinit var btnGoToPracticeQuiz: Button
    private lateinit var edtSearchHistory: EditText
    private lateinit var btnFilterBookmarkOnly: Button
    private lateinit var layoutSubjectChips: LinearLayout
    private lateinit var rvQuestionHistory: RecyclerView
    private lateinit var layoutEmptyHistory: LinearLayout
    private lateinit var tvEmptyHistoryTitle: TextView
    private lateinit var tvEmptyHistoryDesc: TextView
    private lateinit var btnGoAskQuestion: Button

    private var selectedSubject: String = "All"
    private var onlyBookmarked: Boolean = false
    private var searchKeyword: String = ""
    private var topStudiedSubject: String = "Mathematics"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_category, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        sessionManager = SessionManager(ctx)
        studyRepository = StudyRepository(ctx)
        userRepository = UserRepository(ctx)

        bindViews(view)
        setupRecyclerView()
        setupListeners()
        reloadLibrary()
    }

    override fun onResume() {
        super.onResume()
        if (::studyRepository.isInitialized) {
            reloadLibrary()
        }
    }

    private fun bindViews(view: View) {
        tvLibrarySubtitle = view.findViewById(R.id.tvLibrarySubtitle)
        layoutReviewSuggestion = view.findViewById(R.id.layoutReviewSuggestion)
        tvReviewSuggestionBody = view.findViewById(R.id.tvReviewSuggestionBody)
        btnGoToPracticeQuiz = view.findViewById(R.id.btnGoToPracticeQuiz)
        edtSearchHistory = view.findViewById(R.id.edtSearchHistory)
        btnFilterBookmarkOnly = view.findViewById(R.id.btnFilterBookmarkOnly)
        layoutSubjectChips = view.findViewById(R.id.layoutSubjectChips)
        rvQuestionHistory = view.findViewById(R.id.rvQuestionHistory)
        layoutEmptyHistory = view.findViewById(R.id.layoutEmptyHistory)
        tvEmptyHistoryTitle = view.findViewById(R.id.tvEmptyHistoryTitle)
        tvEmptyHistoryDesc = view.findViewById(R.id.tvEmptyHistoryDesc)
        btnGoAskQuestion = view.findViewById(R.id.btnGoAskQuestion)
    }

    private fun setupRecyclerView() {
        historyAdapter = QuestionHistoryAdapter(
            items = emptyList(),
            onItemClick = { question -> showOfflineAnswerDetailDialog(question) },
            onBookmarkToggle = { question -> toggleBookmark(question) },
            onDeleteClick = { question -> confirmDeleteQuestion(question) }
        )
        rvQuestionHistory.layoutManager = LinearLayoutManager(requireContext())
        rvQuestionHistory.adapter = historyAdapter
    }

    private fun setupListeners() {
        edtSearchHistory.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchKeyword = s?.toString()?.trim() ?: ""
                reloadLibrary()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnFilterBookmarkOnly.setOnClickListener {
            onlyBookmarked = !onlyBookmarked
            updateBookmarkFilterStyle()
            reloadLibrary()
        }

        btnGoToPracticeQuiz.setOnClickListener {
            sessionManager.setSuggestedQuizSubject(topStudiedSubject)
            (activity as? MainActivity)?.switchToTab(2)
        }

        btnGoAskQuestion.setOnClickListener {
            (activity as? MainActivity)?.switchToTab(0)
        }
    }

    private fun updateBookmarkFilterStyle() {
        if (onlyBookmarked) {
            btnFilterBookmarkOnly.text = "Saved"
            btnFilterBookmarkOnly.setCompoundDrawablesWithIntrinsicBounds(
                R.drawable.ic_bookmark_filled_white, 0, 0, 0
            )
            btnFilterBookmarkOnly.setBackgroundResource(R.drawable.bg_btn_primary)
            btnFilterBookmarkOnly.setTextColor(Color.WHITE)
        } else {
            btnFilterBookmarkOnly.text = "Saved"
            btnFilterBookmarkOnly.setCompoundDrawablesWithIntrinsicBounds(
                R.drawable.ic_bookmark_border, 0, 0, 0
            )
            btnFilterBookmarkOnly.setBackgroundResource(R.drawable.bg_btn_secondary)
            btnFilterBookmarkOnly.setTextColor(Color.parseColor("#0F172A"))
        }
    }

    private fun reloadLibrary() {
        val uid = sessionManager.getUserId()
        if (uid == -1) return

        val allQuestions = studyRepository.getQuestionsForUser(uid)
        val bookmarkedTotal = allQuestions.count { it.isBookmarked }
        tvLibrarySubtitle.text =
            "${allQuestions.size} saved answers • $bookmarkedTotal bookmarked (Offline Accessible)"

        // Functional Req: Recognize frequently asked topics and suggest review
        if (allQuestions.isNotEmpty()) {
            val countsBySubject = allQuestions.groupingBy { it.subject }.eachCount()
            val topEntry = countsBySubject.maxByOrNull { it.value }
            if (topEntry != null) {
                topStudiedSubject = topEntry.key
                layoutReviewSuggestion.visibility = View.VISIBLE
                tvReviewSuggestionBody.text =
                    "You asked ${topEntry.value} question(s) in $topStudiedSubject ($bookmarkedTotal bookmarked). Take a practice quiz to test retention!"
            }
        } else {
            layoutReviewSuggestion.visibility = View.GONE
        }

        renderSubjectFilterChips(allQuestions)

        val filtered = studyRepository.getQuestionsForUser(
            userId = uid,
            subjectFilter = selectedSubject,
            onlyBookmarked = onlyBookmarked,
            searchKeyword = searchKeyword
        )

        historyAdapter.submitList(filtered)
        if (filtered.isEmpty()) {
            rvQuestionHistory.visibility = View.GONE
            layoutEmptyHistory.visibility = View.VISIBLE
            if (allQuestions.isEmpty()) {
                tvEmptyHistoryTitle.text = "Your Personal Library is Empty"
                tvEmptyHistoryDesc.text =
                    "Ask your first question on the Home tab—every AI explanation will be saved here for instant offline study."
                btnGoAskQuestion.visibility = View.VISIBLE
            } else {
                tvEmptyHistoryTitle.text = "No Matching Questions"
                tvEmptyHistoryDesc.text =
                    "Try clearing your search keyword or switching subject/bookmark filters."
                btnGoAskQuestion.visibility = View.GONE
            }
        } else {
            rvQuestionHistory.visibility = View.VISIBLE
            layoutEmptyHistory.visibility = View.GONE
        }
    }

    private fun renderSubjectFilterChips(allQuestions: List<Question>) {
        layoutSubjectChips.removeAllViews()
        val counts = allQuestions.groupingBy { it.subject }.eachCount()
        val subjects = listOf("All") + Question.SUBJECT_LIST
        val density = resources.displayMetrics.density

        for (subj in subjects) {
            val count = if (subj == "All") allQuestions.size else (counts[subj] ?: 0)
            val chip = TextView(requireContext()).apply {
                text = "$subj ($count)"
                textSize = 12f
                val hPad = (12 * density).toInt()
                val vPad = (7 * density).toInt()
                setPadding(hPad, vPad, hPad, vPad)

                val isSelected = selectedSubject.equals(subj, ignoreCase = true)
                if (isSelected) {
                    setBackgroundResource(R.drawable.bg_btn_primary)
                    setTextColor(Color.WHITE)
                } else {
                    setBackgroundResource(R.drawable.bg_btn_secondary)
                    setTextColor(Color.parseColor("#475569"))
                }

                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                params.marginEnd = (8 * density).toInt()
                layoutParams = params

                setOnClickListener {
                    selectedSubject = subj
                    reloadLibrary()
                }
            }
            layoutSubjectChips.addView(chip)
        }
    }

    private fun toggleBookmark(question: Question) {
        val newStatus = !question.isBookmarked
        if (studyRepository.setBookmarkStatus(question.id, newStatus)) {
            if (newStatus) {
                val uid = sessionManager.getUserId()
                if (uid != -1) {
                    userRepository.awardXP(uid, Gamification.XP_BOOKMARK)
                }
                Toast.makeText(requireContext(), "Bookmarked (+5 XP)", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Removed from Bookmarks", Toast.LENGTH_SHORT).show()
            }
            reloadLibrary()
        }
    }

    private fun confirmDeleteQuestion(question: Question) {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete Question?")
            .setMessage("This will remove the question and its linked AI explanation from local SQLite storage.")
            .setPositiveButton("Delete") { _, _ ->
                if (studyRepository.deleteQuestion(question.id)) {
                    Toast.makeText(requireContext(), "Deleted from library", Toast.LENGTH_SHORT).show()
                    reloadLibrary()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // Offline Access: View complete saved AI explanation without internet
    private fun showOfflineAnswerDetailDialog(question: Question) {
        val ans = question.answer
        val detailText = buildString {
            append("**Subject:** ${question.subject} (${question.difficultyLevel})\n")
            if (ans != null) {
                append("**Tailored Context:** ${ans.educationLevelApplied} • ${ans.explanationStyleApplied}\n")
            }
            append("**Saved At:** ${question.createdAt}\n\n")
            append("**QUESTION:**\n${question.content}\n\n")
            if (ans != null) {
                append("**FINAL ANSWER:**\n${ans.content}\n\n")
                append("**STEP-BY-STEP EXPLANATION:**\n${ans.stepByStepExplanation}\n\n")
                append("**KEY CONCEPTS SUMMARY:**\n${ans.keyConceptSummary}\n\n")
                append("**SIMPLIFIED VIEW:**\n${ans.simplifyExplanation()}\n\n")
                append("**ALTERNATIVE SOLUTION:**\n${ans.provideAlternativeSolution()}")
                if (ans.commonMistakesWarning.isNotBlank()) {
                    append("\n\n**COMMON MISTAKES TO AVOID:**\n${ans.commonMistakesWarning}")
                }
            }
        }

        val density = resources.displayMetrics.density
        val pad = (18 * density).toInt()
        val tvContent = TextView(requireContext()).apply {
            text = MathTextFormatter.formatRich(detailText)
            textSize = 13.5f
            setTextColor(Color.parseColor("#263238"))
            setLineSpacing(0f, 1.2f)
            setPadding(pad, pad / 2, pad, pad)
        }
        val scroll = ScrollView(requireContext()).apply {
            addView(tvContent)
        }

        val bookmarkLabel = if (question.isBookmarked) "Remove Saved" else "Save Answer"
        AlertDialog.Builder(requireContext())
            .setTitle("Offline Study Review")
            .setView(scroll)
            .setPositiveButton("Close", null)
            .setNeutralButton(bookmarkLabel) { _, _ ->
                toggleBookmark(question)
            }
            .show()
    }
}
