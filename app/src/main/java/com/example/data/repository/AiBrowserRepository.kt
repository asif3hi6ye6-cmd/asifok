package com.example.data.repository

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

class AiBrowserRepository {
    private val model by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    fun streamAiMode(
        query: String,
        pageTitle: String? = null,
        pageUrl: String? = null,
        pageExcerpt: String? = null
    ): Flow<String> = flow {
        val contextBlock = buildString {
            if (!pageUrl.isNullOrBlank() && pageUrl != "nexta://home") {
                appendLine("Current browser page:")
                if (!pageTitle.isNullOrBlank()) appendLine("Title: $pageTitle")
                appendLine("URL: $pageUrl")
                if (!pageExcerpt.isNullOrBlank()) {
                    appendLine("Excerpt:\n${pageExcerpt.take(4000)}")
                }
                appendLine()
            }
        }
        val prompt = """
            You are NEXTA AI Mode, a helpful, concise, accurate mobile web browsing assistant inside NEXTA Browser.
            $contextBlock
            User request: $query
            
            Provide a clear, well-structured answer with bullet points where helpful.
        """.trimIndent()

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                model.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("AI Mode returned an empty response.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Mode timed out", e)
            throw IllegalStateException("AI Mode timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Mode failed", e)
            throw e
        }
    }

    fun streamTranslatePage(
        title: String,
        content: String,
        targetLanguage: String
    ): Flow<String> = flow {
        val prompt = """
            Translate the following webpage title and content accurately into $targetLanguage.
            Preserve paragraph breaks and clear headings. Do not add commentary.
            
            Title: $title
            
            Content:
            ${content.take(8000)}
        """.trimIndent()

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                model.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("Translation returned an empty response.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Translation timed out", e)
            throw IllegalStateException("Translation timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Translation failed", e)
            throw e
        }
    }

    fun streamReadingSummary(title: String, articleText: String): Flow<String> = flow {
        val prompt = """
            Provide 3-5 concise key takeaway bullet points summarizing this article:
            Title: $title
            
            ${articleText.take(8000)}
        """.trimIndent()

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                model.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("Summary returned an empty response.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Summary timed out", e)
            throw IllegalStateException("Summary timed out.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Summary failed", e)
            throw e
        }
    }

    private companion object {
        const val TAG = "AiBrowserRepo"
    }
}
