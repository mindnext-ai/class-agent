package com.classagent.app.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class QuizOption(
    val key: String, // "A", "B", "C", "D"
    val label: String,
)

@Immutable
data class QuizQuestion(
    val id: String,
    val index: Int,
    val prompt: String,
    val options: List<QuizOption>,
    val correctKey: String,
    val explanation: String,
)

@Immutable
data class WrongQuestionItem(
    val id: String,
    val quizTitle: String,
    val prompt: String,
    val options: List<QuizOption>,
    val correctKey: String,
    val explanation: String,
    val nextReviewDays: Int = 1, // 1 -> 3 -> 7 spaced repetition
)

@Immutable
data class QuizGradingRow(
    val index: Int,
    val userKey: String,
    val correctKey: String,
    val isCorrect: Boolean,
)

@Immutable
data class QuizExplanation(
    val index: Int,
    val prompt: String,
    val userKey: String,
    val correctKey: String,
    val correctLabel: String,
    val detail: String,
)
