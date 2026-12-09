package com.example.aimentor.adapter

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.aimentor.R
import com.example.aimentor.models.Question
import com.example.aimentor.utils.MathTextFormatter

class QuestionHistoryAdapter(
    private var items: List<Question>,
    private val onItemClick: (Question) -> Unit,
    private val onBookmarkToggle: (Question) -> Unit,
    private val onDeleteClick: (Question) -> Unit
) : RecyclerView.Adapter<QuestionHistoryAdapter.QuestionViewHolder>() {

    class QuestionViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvSubjectDiff: TextView = itemView.findViewById(R.id.tvItemSubjectDiff)
        val tvEduBadge: TextView = itemView.findViewById(R.id.tvItemEduBadge)
        val btnBookmark: TextView = itemView.findViewById(R.id.btnItemBookmark)
        val tvQuestion: TextView = itemView.findViewById(R.id.tvItemQuestion)
        val tvAnswerPreview: TextView = itemView.findViewById(R.id.tvItemAnswerPreview)
        val tvDate: TextView = itemView.findViewById(R.id.tvItemDate)
        val btnDelete: TextView = itemView.findViewById(R.id.btnItemDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QuestionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_question_history, parent, false)
        return QuestionViewHolder(view)
    }

    override fun onBindViewHolder(holder: QuestionViewHolder, position: Int) {
        val item = items[position]
        val ans = item.answer

        holder.tvSubjectDiff.text = "${item.subject} • ${item.difficultyLevel}"
        val eduText = ans?.educationLevelApplied ?: "High School"
        val cacheFlag = if (ans?.isFromCache == true) " • Cached" else ""
        holder.tvEduBadge.text = "$eduText$cacheFlag"

        val iconRes = if (item.isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_border
        holder.btnBookmark.setCompoundDrawablesWithIntrinsicBounds(iconRes, 0, 0, 0)
        holder.btnBookmark.text = if (item.isBookmarked) "Saved" else "Save"
        holder.btnBookmark.setTextColor(
            Color.parseColor(if (item.isBookmarked) "#1D4ED8" else "#0F172A")
        )
        holder.tvQuestion.text = MathTextFormatter.formatRich(item.content)
        holder.tvAnswerPreview.text = ans?.content?.let { MathTextFormatter.formatRich(it) } ?: "Tap to view explanation"
        holder.tvDate.text = "${item.createdAt} • Available offline"

        holder.itemView.setOnClickListener { onItemClick(item) }
        holder.btnBookmark.setOnClickListener { onBookmarkToggle(item) }
        holder.btnDelete.setOnClickListener { onDeleteClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun submitList(newItems: List<Question>) {
        items = newItems
        notifyDataSetChanged()
    }
}
