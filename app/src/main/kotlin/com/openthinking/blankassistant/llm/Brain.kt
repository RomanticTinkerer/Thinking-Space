package com.openthinking.blankassistant.llm

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import timber.log.Timber
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Semaphore

enum class Action { REMINDER, TODO, EVENT, NOTE }

data class Intent(val action: Action, val title: String, val at: Long?)

/**
 * Offline local intent parser backed by Qwen2.5-0.5B-Instruct (q4f16 ONNX).
 * Lazily copies the bundled model to filesDir once, keeps one OrtSession alive, and serializes calls.
 */
object Brain {
    private const val DIR = "llm"
    private const val MODEL_FILE = "model_q4f16.onnx"
    private const val TOKENIZER_FILE = "tokenizer.json"
    private const val MAX_NEW_TOKENS = 48
    private const val NUM_LAYERS = 24
    private const val NUM_KV_HEADS = 2L
    private const val HEAD_DIM = 64L

    private val PROMPT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm (EEEE)", Locale.US)
    private val WHEN_FORMATS = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
    )

    // Single-permit lane like Processor's queues so the 0.5B session never runs concurrently.
    private val busy = Semaphore(1)

    private class Engine(
        val env: OrtEnvironment,
        val session: OrtSession,
        val tokenizer: BpeTokenizer,
        val stopIds: Set<Int>,
    )

    @Volatile
    private var engine: Engine? = null

    fun available(context: Context): Boolean = runCatching {
        if (engine != null) return true
        val files = context.assets.list(DIR)?.toSet() ?: return false
        MODEL_FILE in files && TOKENIZER_FILE in files
    }.getOrDefault(false)

    fun parse(context: Context, text: String, now: ZonedDateTime): Intent? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        busy.acquireUninterruptibly()
        return try {
            val eng = engine ?: open(context.applicationContext)?.also { engine = it } ?: return null
            val raw = generate(eng, buildPrompt(trimmed, now)) ?: return null
            parseResponse(raw, now.zone)
        } catch (t: Throwable) {
            Timber.e(t, "Brain parse failed")
            null
        } finally {
            busy.release()
        }
    }

    internal fun buildPrompt(text: String, now: ZonedDateTime): String = buildString {
        append("<|im_start|>system\n")
        append(
            "Classify the user's text into a JSON object with keys action, title, when.\n" +
                "action must be one of: REMINDER, TODO, EVENT, NOTE.\n" +
                "- REMINDER: user asks to be reminded at a specific time.\n" +
                "- EVENT: calendar meeting, call, or appointment with a time.\n" +
                "- TODO: task or errand with no specific time.\n" +
                "- NOTE: fact, reference, or thought with no action needed.\n" +
                "when must be \"YYYY-MM-DD HH:MM\" resolved relative to Current time, or null if no time is given.\n" +
                "Reply with one JSON object only.<|im_end|>\n",
        )
        append("<|im_start|>user\nCurrent time: 2026-04-02 14:00 (Thursday)\nText: buy milk and eggs<|im_end|>\n")
        append("<|im_start|>assistant\n{\"action\":\"TODO\",\"title\":\"Buy milk and eggs\",\"when\":null}<|im_end|>\n")
        append("<|im_start|>user\nCurrent time: 2026-05-10 09:00 (Sunday)\nText: remind me to call mom tomorrow at 6 pm<|im_end|>\n")
        append("<|im_start|>assistant\n{\"action\":\"REMINDER\",\"title\":\"Call mom\",\"when\":\"2026-05-11 18:00\"}<|im_end|>\n")
        append("<|im_start|>user\nCurrent time: 2026-07-19 16:00 (Sunday)\nText: gate code is 4821<|im_end|>\n")
        append("<|im_start|>assistant\n{\"action\":\"NOTE\",\"title\":\"Gate code is 4821\",\"when\":null}<|im_end|>\n")
        append("<|im_start|>user\nCurrent time: ")
        append(now.format(PROMPT_TIME))
        append("\nText: ")
        append(text)
        append("<|im_end|>\n<|im_start|>assistant\n")
    }

    internal fun parseResponse(raw: String, zone: ZoneId): Intent? {
        val obj = Json.extractObject(raw) ?: return null
        val actionRaw = (obj["action"] as? String)?.trim()?.uppercase(Locale.US)
            ?.replace("-", "")?.replace("_", "") ?: return null
        val action = Action.entries.firstOrNull { it.name == actionRaw } ?: return null
        val title = (obj["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val at = parseWhen(obj["when"], zone)
        return Intent(action = action, title = title, at = at)
    }

    private fun parseWhen(raw: Any?, zone: ZoneId): Long? {
        val s = (raw as? String)?.trim() ?: return null
        if (s.isEmpty() || s.equals("null", ignoreCase = true)) return null
        for (fmt in WHEN_FORMATS) {
            val dt = runCatching { LocalDateTime.parse(s, fmt) }.getOrNull() ?: continue
            return dt.atZone(zone).toInstant().toEpochMilli()
        }
        return null
    }

    private fun open(context: Context): Engine? = try {
        val modelFile = ensureModelFile(context) ?: return null
        val tokenizer = context.assets.open("$DIR/$TOKENIZER_FILE").use { BpeTokenizer.fromTokenizerJson(it) }
        val env = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(4) }
        val session = env.createSession(modelFile.absolutePath, options)
        val stopIds = listOfNotNull(
            tokenizer.tokenId("<|im_end|>"),
            tokenizer.tokenId("<|endoftext|>"),
        ).toSet()
        Engine(env, session, tokenizer, stopIds)
    } catch (t: Throwable) {
        Timber.e(t, "LLM failed to load")
        null
    }

    private fun ensureModelFile(context: Context): File? {
        val dir = File(context.filesDir, DIR)
        val dst = File(dir, MODEL_FILE)
        val expectedBytes = runCatching { context.assets.openFd("$DIR/$MODEL_FILE").use { it.length } }.getOrDefault(-1L)
        if (dst.isFile && (if (expectedBytes > 0) dst.length() == expectedBytes else dst.length() > 0)) return dst
        dir.mkdirs()
        val part = File(dir, "$MODEL_FILE.part")
        context.assets.open("$DIR/$MODEL_FILE").use { input ->
            part.outputStream().use { input.copyTo(it) }
        }
        if (dst.exists()) dst.delete()
        return if (part.renameTo(dst)) dst else null
    }

    private fun generate(eng: Engine, prompt: String): String? {
        val promptIds = eng.tokenizer.encode(prompt)
        if (promptIds.isEmpty()) return null
        return generate(eng.env, eng.session, eng.tokenizer, eng.stopIds, promptIds)
    }

    // Extracted so unit/smoke tests can exercise greedy KV-cache decoding directly with an OrtSession.
    internal fun generate(
        env: OrtEnvironment,
        session: OrtSession,
        tokenizer: BpeTokenizer,
        stopIds: Set<Int>,
        promptIds: IntArray,
        maxNewTokens: Int = MAX_NEW_TOKENS,
    ): String? {
        val generatedIds = IntArray(maxNewTokens)
        var generatedCount = 0
        var totalLen = 0L
        var prevResult: OrtSession.Result? = null
        var logitsArr: FloatArray? = null

        try {
            var stepIds = promptIds
            for (step in 0 until maxNewTokens) {
                val seqLen = stepIds.size.toLong()
                val newTotal = totalLen + seqLen
                val inputs = HashMap<String, OnnxTensor>(3 + NUM_LAYERS * 2)
                val owned = ArrayList<OnnxTensor>(3 + NUM_LAYERS * 2)
                try {
                    val idTensor = longTensor(env, stepIds.map { it.toLong() }.toLongArray(), longArrayOf(1, seqLen))
                    val maskTensor = longTensor(env, LongArray(newTotal.toInt()) { 1L }, longArrayOf(1, newTotal))
                    val posTensor = longTensor(env, LongArray(seqLen.toInt()) { totalLen + it }, longArrayOf(1, seqLen))
                    owned.add(idTensor); owned.add(maskTensor); owned.add(posTensor)
                    inputs["input_ids"] = idTensor
                    inputs["attention_mask"] = maskTensor
                    inputs["position_ids"] = posTensor

                    val prev = prevResult
                    if (prev == null) {
                        for (i in 0 until NUM_LAYERS) {
                            val k = emptyKvTensor(env)
                            val v = emptyKvTensor(env)
                            owned.add(k); owned.add(v)
                            inputs["past_key_values.$i.key"] = k
                            inputs["past_key_values.$i.value"] = v
                        }
                    } else {
                        for (i in 0 until NUM_LAYERS) {
                            inputs["past_key_values.$i.key"] = prev.get("present.$i.key").get() as OnnxTensor
                            inputs["past_key_values.$i.value"] = prev.get("present.$i.value").get() as OnnxTensor
                        }
                    }

                    val nextResult = session.run(inputs)
                    prev?.close()
                    prevResult = nextResult
                } finally {
                    owned.forEach { runCatching { it.close() } }
                }

                val logitsTensor = prevResult!!.get("logits").get() as OnnxTensor
                val shape = logitsTensor.info.shape
                val vocabSize = shape[2].toInt()
                val buf = logitsTensor.floatBuffer
                val arr = logitsArr?.takeIf { it.size == vocabSize } ?: FloatArray(vocabSize).also { logitsArr = it }
                buf.position((seqLen.toInt() - 1) * vocabSize)
                buf.get(arr)

                val nextToken = argmax(arr)
                if (nextToken in stopIds) break
                generatedIds[generatedCount++] = nextToken

                val textSoFar = tokenizer.decode(generatedIds.copyOf(generatedCount))
                if (hasClosedJsonObject(textSoFar)) return textSoFar

                totalLen = newTotal
                stepIds = intArrayOf(nextToken)
            }
            return if (generatedCount == 0) null else tokenizer.decode(generatedIds.copyOf(generatedCount))
        } finally {
            runCatching { prevResult?.close() }
        }
    }

    private fun hasClosedJsonObject(s: String): Boolean {
        val start = s.indexOf('{')
        if (start < 0) return false
        var depth = 0
        var inString = false
        var escape = false
        for (i in start until s.length) {
            val c = s[i]
            if (escape) {
                escape = false
            } else if (c == '\\' && inString) {
                escape = true
            } else if (c == '"') {
                inString = !inString
            } else if (!inString) {
                if (c == '{') depth++
                else if (c == '}' && --depth == 0) return true
            }
        }
        return false
    }

    private fun argmax(values: FloatArray): Int {
        var bestIdx = 0
        var bestVal = values[0]
        for (i in 1 until values.size) {
            val v = values[i]
            if (v > bestVal) {
                bestVal = v
                bestIdx = i
            }
        }
        return bestIdx
    }

    private fun longTensor(env: OrtEnvironment, data: LongArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(env, LongBuffer.wrap(data), shape)

    private fun emptyKvTensor(env: OrtEnvironment): OnnxTensor =
        OnnxTensor.createTensor(env, FloatBuffer.allocate(0), longArrayOf(1, NUM_KV_HEADS, 0, HEAD_DIM))
}
