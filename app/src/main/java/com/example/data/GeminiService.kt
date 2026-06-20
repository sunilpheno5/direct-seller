package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object GeminiService {
    private const val TAG = "GeminiService"
    private const val MODEL_NAME = "gemini-3.5-flash"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_NAME:generateContent"

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * Sends a direct REST request to Gemini 3.5 Flash to generate advice based on current direct seller stats.
     */
    suspend fun generateCoachAdvice(
        currentUserRole: String,
        activeMemberCount: Int,
        inactiveMemberCount: Int,
        prospectsCount: Int,
        todayCompletedTasks: Int,
        todayTotalTasks: Int,
        supportRequiredCount: Int,
        customPrompt: String? = null
    ): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            Log.e(TAG, "Gemini API Key is empty or placeholder. Falling back to expert heuristics dashboard.")
            return@withContext getLocalExpertAdvice(currentUserRole, activeMemberCount, inactiveMemberCount, supportRequiredCount, todayCompletedTasks, todayTotalTasks)
        }

        val systemInstruction = """
            You are 'Direct Seller Support AI Coach', an expert mentor in multi-level network marketing, sales duplication, and corporate team-management. 
            The user is logged in as: '$currentUserRole'.
            Current team vitals: Active members: $activeMemberCount, Inactive members: $inactiveMemberCount, Total prospects under follow-up: $prospectsCount, Daily active follow-ups: $todayCompletedTasks/$todayTotalTasks, Team support requests awaiting action: $supportRequiredCount.
            Provide brief, laser-targeted, high-octane actionable advice (max 3-4 bullet points) in Hinglish/Hindi-English mixed style which direct sellers in India highly relate to. 
            Highlight exactly who they should call first, how to motivate inactive downlines, and how to utilize upline support to close hot deals today. Keep it direct and empowering!
        """.trimIndent()

        val prompt = customPrompt ?: "Review my business metrics for today and guide me on my next three steps for maximum sales volume and healthy duplication."

        try {
            // Build direct REST JSON payload using Android's native robust org.json
            val jsonBody = JSONObject().apply {
                // systemInstruction is set as a sibling to contents in some versions, or inside config. 
                // To be robust across Gemini REST API specifications, we'll embed the core instruction in the contents sequence
                val contentsArray = JSONArray().apply {
                    // System instructions context
                    put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply { put("text", "System Guidelines:\n$systemInstruction\n\nUser request:\n$prompt") })
                        })
                    })
                }
                put("contents", contentsArray)

                // Optional configuration
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.7)
                    put("topP", 0.95)
                })
            }

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = jsonBody.toString().toRequestBody(mediaType)

            val urlWithKey = "$BASE_URL?key=$apiKey"
            val request = Request.Builder()
                .url(urlWithKey)
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                val responseString = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    Log.e(TAG, "API call failed with code: ${response.code}, message: $responseString")
                    return@withContext "Response Fail (${response.code}): " + getLocalExpertAdvice(currentUserRole, activeMemberCount, inactiveMemberCount, supportRequiredCount, todayCompletedTasks, todayTotalTasks)
                }

                val jsonResponse = JSONObject(responseString)
                val candidates = jsonResponse.optJSONArray("candidates")
                if (candidates != null && candidates.length() > 0) {
                    val candidate = candidates.getJSONObject(0)
                    val content = candidate.optJSONObject("content")
                    val parts = content?.optJSONArray("parts")
                    if (parts != null && parts.length() > 0) {
                        return@withContext parts.getJSONObject(0).optString("text", "No response text found.")
                    }
                }
                return@withContext "No coherent advice. Ensure your key is valid and try again."
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during call to Gemini API: ${e.message}", e)
            return@withContext "Network Error: ${e.localizedMessage ?: "Unknown"}\n\n" + getLocalExpertAdvice(currentUserRole, activeMemberCount, inactiveMemberCount, supportRequiredCount, todayCompletedTasks, todayTotalTasks)
        }
    }

    /**
     * Local expert fallback engine when network fails or API Key is missing.
     */
    fun getLocalExpertAdvice(
        userRole: String,
        active: Int,
        inactive: Int,
        supportRequired: Int,
        todayDone: Int,
        todayTotal: Int
    ): String {
        val sb = StringBuilder()
        sb.append("🤖 *LOCAL EXPERT AI ADVICE (Offline fallback mode)*\n\n")
        sb.append("Aapka role: *$userRole*\n")
        
        if (supportRequired > 0) {
            sb.append("🔥 *Priority 1:* Team alert! Upline support alerts under 'Action Center' are active. 1-on-1 calls align downline success. Assist them immediately to lock in double-PV sales volume.\n")
        } else {
            sb.append("✅ *Priority 1:* Team alignments look great. Focus on cold contacts. Feed your list with 2 new entries today to maintain momentum.\n")
        }

        if (inactive > 0) {
            sb.append("🎯 *Priority 2:* Total $inactive downlines inactive to identify and resurrect. Send a personal appreciation voice note with key product updates. Focus on relationships over sales pitches!\n")
        }

        val completionPercent = if (todayTotal > 0) (todayDone * 100) / todayTotal else 0
        if (completionPercent < 50) {
            sb.append("⚡ *Priority 3:* Your Daily Discipline sits at $completionPercent% today. Complete at least 2 Presentations and check off your self-education training list before sunset to avoid carrying a heavy carry-forward load tomorrow!\n")
        } else {
            sb.append("⭐ *Priority 3:* Outstanding consistency! Log those new follow-up appointment details in your CRM calendar list immediately so that no prospects slip past their touchpoint dates.\n")
        }

        sb.append("\n*Duplication Mantra:* Just do 2-2-2 daily, teach your core 4 to do 2-2-2 daily, and watch your volume grow exponentially!")
        return sb.toString()
    }
}
