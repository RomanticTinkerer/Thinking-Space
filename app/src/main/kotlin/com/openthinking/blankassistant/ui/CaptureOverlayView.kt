package com.openthinking.blankassistant.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.RoundedCorner
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import com.dot.gallery.R as EditorR
import com.openthinking.blankassistant.R
import com.openthinking.blankassistant.asr.Transcriber
import com.openthinking.blankassistant.storage.AppSettings
import com.openthinking.blankassistant.text.TextAction
import java.util.Locale
import kotlin.math.abs

/**
 * Full-screen assistant overlay.
 *
 * When the screenshot arrives it is shown full-bleed (with a quick shutter flash), then morphs down
 * into a rounded thumbnail over a pure black backdrop, with crop handles on it (unless switched off
 * in settings). Below it sit a row of small option chips (Pin, Remind, Note, Share, Copy text) and
 * three separate tiles: Edit (filled), Record and Save (tonal). Colours follow the wallpaper on
 * Android 12+ (see [Palette]).
 *
 * It is a plain [View] tree with no AndroidX/Material dependency, because it lives in the
 * assistant session window rather than in an Activity.
 */
@SuppressLint("ViewConstructor")
class CaptureOverlayView(
    context: Context,
    private val listener: Listener,
) : FrameLayout(context) {

    interface Listener {
        fun onEdit()
        fun onRecordToggle()
        fun onRecordReset()
        fun onSave()
        fun onDismiss()
        /** The delete button: unlike [onDismiss], this also deletes a screenshot that was already saved. */
        fun onDiscard()
        fun onPin(pinned: Boolean)
        fun onShare()
        fun onCopyText()
        fun onCalendar()
        fun onEventRemind(on: Boolean)
        fun onTextAction(action: TextAction)
        fun onMoveReminder()
        /** The note field's mic: speak words into the text note (the keyboard's own mic can't work over this window). */
        fun onDictate()
    }

    /** DICTATING records like RECORDING, but for the text note, which stays open. */
    enum class NoteState { NONE, RECORDING, RECORDED, DICTATING }

    /** Whether the text in the screenshot has been read yet (it takes a moment after the capture). */
    enum class TextState { READING, READY, NONE, OFF }

    private val density = resources.displayMetrics.density
    private fun dp(value: Float): Float = value * density
    private val c = Palette(context)
    private val outerCorner = dp(DesignLanguages.default.heroCorner.value)

    private val screenBounds = context.getSystemService(WindowManager::class.java)
        .maximumWindowMetrics.bounds
    private val screenW = screenBounds.width()
    private val screenH = screenBounds.height()

    private var bottomInset = 0

    // --- Views -------------------------------------------------------------------------------

    private val scrim = View(context).apply {
        setBackgroundColor(Color.BLACK) // pure black: OLED pixels stay off
        alpha = 0f
        setOnClickListener { listener.onDismiss() }
    }

    private val imageView = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }

    private val cropView = CropView(context, c.primary.fill).apply { visibility = GONE }

    /** Holds the screenshot; this is the thing that morphs down. */
    private val frame = FrameLayout(context).apply {
        visibility = INVISIBLE
        // Swallow taps so touching the screenshot itself doesn't fall through to the dismiss scrim.
        isClickable = true
        addView(imageView, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(cropView, LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    private val flash = View(context).apply {
        setBackgroundColor(Color.WHITE)
        alpha = 0f
    }

    private val message = TextView(context).apply {
        flex(DesignLanguages.default.type.bodyLarge, 16f, lineHeight = 24f)
        setTextColor(c.onSurface)
        gravity = Gravity.CENTER
        visibility = GONE
        setPadding(dp(32f).toInt(), 0, dp(32f).toInt(), 0)
    }

    /** A small tonal chip above the buttons: recording time or "voice note attached". */
    private val statusText = TextView(context).apply {
        flex(DesignLanguages.default.type.labelLarge, 12.5f)
        setTextColor(c.secondary.content)
        gravity = Gravity.CENTER
        visibility = GONE
        background = GradientDrawable().apply {
            cornerRadius = dp(100f)
            setColor(c.secondary.fill)
        }
        setPadding(dp(14f).toInt(), dp(5f).toInt(), dp(14f).toInt(), dp(5f).toInt())
    }

    private var pinned = false

    private val pinChip = OptionChip().apply {
        setOnClickListener { pinned = !pinned; refreshChips(); listener.onPin(pinned) }
    }
    // Only there once a time has been found in the screenshot; it is the same alarm as the card's button.
    private val remindChip = OptionChip().apply {
        visibility = GONE
        setOnClickListener { toggleEventRemind() }
    }
    private val shareChip = OptionChip().apply {
        show(R.drawable.ic_share, context.getString(R.string.chip_share), false)
        setOnClickListener { listener.onShare() }
    }
    private val copyChip = OptionChip().apply { setOnClickListener { listener.onCopyText() } }

    /** A text note (the screenshot's caption). The chip opens the field above the chips. */
    private val noteChip = OptionChip().apply { setOnClickListener { toggleNote() } }
    private var noteOpen = false

    private val noteField = EditText(context).apply {
        flex(DesignLanguages.default.type.bodyLarge, 15f, lineHeight = 22f)
        setTextColor(c.onSurface)
        setHintTextColor(c.onSurface and 0x00FFFFFF or 0x99000000.toInt())
        setHint(R.string.hint_note)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        imeOptions = EditorInfo.IME_ACTION_DONE
        setRawInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) // Done key instead of a new line
        maxLines = 3
        background = GradientDrawable().apply {
            cornerRadius = dp(20f)
            setColor(c.surfaceHigh)
        }
        setPadding(dp(16f).toInt(), dp(10f).toInt(), dp(16f).toInt(), dp(10f).toInt())
        setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) { closeNote(); true } else false
        }
    }

    /** Speaks into the note. Shown only while speech to text is switched on. */
    private val dictateButton = ImageView(context).apply {
        setImageResource(R.drawable.ic_mic)
        imageTintList = ColorStateList.valueOf(c.onSurface)
        contentDescription = context.getString(R.string.action_dictate)
        val pad = dp(12f).toInt()
        setPadding(pad, pad, pad, pad)
        background = RippleDrawable(
            ColorStateList.valueOf(c.ripple),
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c.surfaceHigh) },
            null,
        )
        setOnClickListener { listener.onDictate() }
    }

    private val noteRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = GONE
        addView(noteField, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val size = dp(48f).toInt()
        addView(dictateButton, LinearLayout.LayoutParams(size, size).apply { marginStart = dp(8f).toInt() })
    }

    private fun toggleNote() = if (noteOpen) closeNote() else openNote()

    private fun openNote() {
        noteOpen = true
        noteRow.visibility = VISIBLE
        noteField.requestFocus()
        noteField.setSelection(noteField.length())
        context.getSystemService(InputMethodManager::class.java).showSoftInput(noteField, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun closeNote() {
        noteOpen = false
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(noteField.windowToken, 0)
        noteField.clearFocus()
        noteRow.visibility = GONE
        refreshChips()
    }

    private fun chipParams() = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
        marginStart = dp(3f).toInt()
        marginEnd = dp(3f).toInt()
    }

    private val chipRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        for (chip in listOf(pinChip, remindChip, noteChip, shareChip, copyChip)) addView(chip, chipParams())
    }

    /** Links, numbers, codes... found in the text: added after the fixed chips once the text has been read. */
    private val actionChips = mutableListOf<OptionChip>()

    /** Small pill-shaped options above the tiles. Scrolls sideways if a narrow screen cannot fit them all. */
    private val optionsRow = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        isFillViewport = true
        addView(chipRow, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private val editButton = ActionButton(R.drawable.ic_edit, R.string.action_edit, c.primary).apply {
        setOnClickListener { listener.onEdit() }
    }
    private val recordButton = ActionButton(R.drawable.ic_mic, R.string.action_record, c.secondary).apply {
        setOnClickListener { listener.onRecordToggle() }
    }
    private val saveButton = ActionButton(R.drawable.ic_save, R.string.action_save, c.tertiary).apply {
        setOnClickListener { listener.onSave() }
    }

    // While recording the group shows: [Stop] [Reset] [live level bars] instead of the three actions.
    private val stopButton = ActionButton(R.drawable.ic_stop, R.string.action_stop, c.error).apply {
        setOnClickListener { listener.onRecordToggle() }
    }
    private val resetButton = ActionButton(R.drawable.ic_refresh, R.string.action_reset, c.secondary).apply {
        setOnClickListener { listener.onRecordReset() }
    }
    private val visualizer = VisualizerView(context, c.primary.fill).apply {
        background = GradientDrawable().apply {
            cornerRadius = outerCorner
            setColor(c.surfaceHigh)
        }
    }
    private val recordingRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        visibility = GONE
        addView(stopButton, tile())
        addView(resetButton, tile())
        addView(visualizer, tile(1.3f))
    }

    private val pill = LinearLayout(context).apply {
        isClickable = true // gaps between the tiles must not dismiss
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        addView(editButton, tile())
        addView(recordButton, tile())
        addView(saveButton, tile())
        addView(recordingRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun tile(weight: Float = 1f) = LinearLayout.LayoutParams(0, MATCH_PARENT, weight).apply {
        marginStart = dp(4f).toInt()
        marginEnd = dp(4f).toInt()
    }

    /**
     * Throws the capture away (nothing is saved until Save/Edit). Sits on the framed screenshot's top-right
     * corner, or in the screen's top-right corner when the crop handles need that corner.
     */
    private val deleteButton = ImageView(context).apply {
        setImageResource(R.drawable.ic_delete)
        imageTintList = ColorStateList.valueOf(c.onSurface)
        contentDescription = context.getString(R.string.action_discard)
        val pad = dp(10f).toInt()
        setPadding(pad, pad, pad, pad)
        background = RippleDrawable(
            ColorStateList.valueOf(c.ripple),
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c.surfaceHigh) },
            null,
        )
        alpha = 0f
        visibility = INVISIBLE
        setOnClickListener { listener.onDiscard() }
    }

    private val controls = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        visibility = INVISIBLE
        alpha = 0f
        addView(
            statusText,
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { bottomMargin = dp(8f).toInt() },
        )
        val width = minOf(screenW - dp(32f).toInt(), dp(420f).toInt())
        addView(noteRow, LinearLayout.LayoutParams(width, WRAP_CONTENT).apply { bottomMargin = dp(8f).toInt() })
        addView(optionsRow, LinearLayout.LayoutParams(width, WRAP_CONTENT).apply { bottomMargin = dp(8f).toInt() })
        addView(pill, LinearLayout.LayoutParams(width, WRAP_CONTENT))
    }

    // --- The "event found" card that slides in from the top -----------------------------------

    private var topInset = 0
    private var eventRemindOn = false

    private val eventTitle = TextView(context).apply {
        flex(DesignLanguages.default.type.labelLarge, 15f)
        setTextColor(c.primary.content)
        oneLine()
    }
    private val eventWhen = TextView(context).apply {
        flex(DesignLanguages.default.type.bodyLarge, 12.5f)
        setTextColor(c.primary.content)
        alpha = 0.8f
        oneLine()
    }

    /** A round icon button. [fill] is the circle, [tint] the icon. */
    private fun eventButton(icon: Int, description: Int, fill: Int, tint: Int, onClick: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(tint)
        contentDescription = context.getString(description)
        val pad = dp(10f).toInt()
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fill) }
        setOnClickListener { onClick() }
        isClickable = true
    }

    private val eventCalendar = eventButton(R.drawable.ic_event, R.string.event_prompt_calendar, c.primary.content, c.primary.fill) {
        listener.onCalendar()
    }
    private val eventRemind = eventButton(R.drawable.ic_alarm, R.string.event_prompt_remind, c.primary.content, c.primary.fill) {
        toggleEventRemind()
    }

    private fun toggleEventRemind() {
        eventRemindOn = !eventRemindOn
        refreshEventRemind()
        listener.onEventRemind(eventRemindOn)
    }
    private val eventClose = eventButton(R.drawable.ic_close, R.string.event_prompt_close, Color.TRANSPARENT, c.primary.content) {
        hideEvent()
    }

    private val eventCard = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = GONE
        isClickable = true // taps on the card must not dismiss
        setPadding(dp(18f).toInt(), dp(10f).toInt(), dp(8f).toInt(), dp(10f).toInt())
        background = GradientDrawable().apply {
            cornerRadius = dp(28f)
            setColor(c.primary.fill)
        }
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(eventTitle)
                addView(eventWhen)
            },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
        )
        val size = dp(44f).toInt()
        addView(eventCalendar, LinearLayout.LayoutParams(size, size).apply { marginStart = dp(8f).toInt() })
        addView(eventRemind, LinearLayout.LayoutParams(size, size).apply { marginStart = dp(8f).toInt() })
        addView(eventClose, LinearLayout.LayoutParams(dp(36f).toInt(), dp(36f).toInt()).apply { marginStart = dp(4f).toInt() })
    }

    // Parts switched off in Settings, read again on each capture (see prepare).
    private var showCopy = true
    private var showRemind = true
    private var showEvent = true
    private var showEdit = true
    private var showRecord = true

    private var frameCornerRadius = 0f
    private var cropOn = false
    private var frameW = 0
    private var frameH = 0
    private var shown = false
    private var busy = false
    private var textReady = false

    // End state of the capture animation, and the animators that lead there.
    private var endScale = 1f
    private var endTranslationY = 0f
    private var endRadius = 0f
    private var waiting: Animator? = null
    private var running: Animator? = null
    private val settleRunnable = Runnable { settle() }

    init {
        addView(scrim, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(frame, LayoutParams(screenW, screenH, Gravity.CENTER))
        addView(flash, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(deleteButton, LayoutParams(dp(DELETE_DP).toInt(), dp(DELETE_DP).toInt(), Gravity.TOP or Gravity.START))
        addView(message, LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER))
        addView(
            eventCard,
            LayoutParams(minOf(screenW - dp(32f).toInt(), dp(420f).toInt()), WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                .apply { topMargin = dp(EVENT_TOP_DP).toInt() },
        )
        addView(
            controls,
            // MATCH_PARENT width: with WRAP_CONTENT the button group got squeezed to the status text's width.
            LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply {
                bottomMargin = dp(BOTTOM_DP).toInt()
            },
        )

        setOnApplyWindowInsetsListener { _, insets ->
            topInset = insets.getInsets(WindowInsets.Type.statusBars()).top
            (eventCard.layoutParams as LayoutParams).topMargin = dp(EVENT_TOP_DP).toInt() + topInset
            bottomInset = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            // The keyboard (typing a note) lifts the controls; the screenshot stays where it is.
            val ime = insets.getInsets(WindowInsets.Type.ime()).bottom
            (controls.layoutParams as LayoutParams).bottomMargin = dp(BOTTOM_DP).toInt() + maxOf(bottomInset, ime)
            controls.requestLayout()
            insets
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(screenH, MeasureSpec.EXACTLY))
    }

    // --- Public API --------------------------------------------------------------------------

    /** Resets to the empty "waiting for screenshot" state: just a gently dimmed screen. */
    fun prepare() {
        stopAnimations()
        shown = false
        flash.alpha = 0f
        frame.scaleX = 1f
        frame.scaleY = 1f
        frame.translationY = 0f
        controls.translationY = 0f
        frame.visibility = INVISIBLE
        controls.visibility = INVISIBLE
        controls.alpha = 0f
        deleteButton.alpha = 0f
        deleteButton.visibility = INVISIBLE
        message.visibility = GONE
        controls.scaleX = 1f
        controls.scaleY = 1f
        deleteButton.scaleX = 1f
        deleteButton.scaleY = 1f
        for (button in listOf(editButton, recordButton, saveButton)) {
            button.alpha = 1f
            button.scaleX = 1f
            button.scaleY = 1f
        }
        scrim.alpha = 0f
        cropView.visibility = GONE
        pinChip.visibility = if (AppSettings.capturePin(context)) VISIBLE else GONE
        noteChip.visibility = if (AppSettings.captureNote(context)) VISIBLE else GONE
        dictateButton.visibility = if (Transcriber.enabled(context)) VISIBLE else GONE
        shareChip.visibility = if (AppSettings.captureShare(context)) VISIBLE else GONE
        showCopy = AppSettings.captureCopy(context)
        showRemind = AppSettings.captureRemind(context)
        showEvent = AppSettings.captureEvent(context)
        showEdit = AppSettings.captureEdit(context)
        showRecord = AppSettings.captureRecord(context)
        setActions(emptyList())
        noteField.setText("")
        if (noteOpen) closeNote()
        setNoteState(NoteState.NONE)
        setBusy(false)
        pinned = false
        refreshChips()
        setTextState(TextState.READING)
        setEvent(null)
        if (ValueAnimator.areAnimatorsEnabled()) {
            waiting = ObjectAnimator.ofFloat(scrim, ALPHA, 0f, SCRIM_ALPHA_WAITING).setDuration(160).apply { start() }
        } else {
            scrim.alpha = SCRIM_ALPHA_WAITING
        }
    }

    /**
     * Plays the capture animation: full-bleed screenshot -> zooms out into the frame.
     * [crop] is where the crop handles start (fractions of the image); null shows none. [fromTop] is how far
     * below the top of the screen the image starts at first (the status bar that was cut off), so it doesn't jump.
     */
    fun showScreenshot(bitmap: Bitmap, crop: RectF?, fromTop: Int = 0) {
        if (shown) return
        shown = true
        message.visibility = GONE
        imageView.setImageBitmap(bitmap)

        // The frame takes the image's shape: an edited (cropped) screenshot is no longer screen-shaped.
        val aspect = bitmap.height / bitmap.width.toFloat()
        if (screenW * aspect <= screenH) {
            frameW = screenW
            frameH = (screenW * aspect).toInt()
        } else {
            frameW = (screenH / aspect).toInt()
            frameH = screenH
        }
        frame.layoutParams = LayoutParams(frameW, frameH, Gravity.CENTER)
        frame.pivotX = frameW / 2f
        frame.pivotY = frameH / 2f

        cropOn = crop != null
        val scale = targetScale()
        val translationY = targetTranslationY()
        frameCornerRadius = outerCorner / scale
        frame.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, frameCornerRadius)
            }
        }
        frame.clipToOutline = true

        // Centred, the frame's top sits at (screenH - frameH) / 2; move it to where the image really was.
        val startTranslationY = if (fromTop > 0) fromTop - (screenH - frameH) / 2f else 0f
        frame.scaleX = 1f
        frame.scaleY = 1f
        frame.translationY = startTranslationY
        frame.visibility = VISIBLE
        controls.visibility = VISIBLE

        if (cropOn) {
            // The crop handles own the frame's corners, so the delete button goes to the screen's top-right
            // corner, kept in from the edge: rounded screen corners and thick bezels hide the very edge.
            deleteButton.x = screenW - dp(DELETE_DP) - keepInPx()
            deleteButton.y = maxOf(topInset.toFloat(), keepInPx()) + dp(4f)
        } else {
            // Pinned to the top-right corner of the scaled-down frame.
            val shownW = frameW * scale
            val frameTop = screenH / 2f + translationY - frameH * scale / 2f
            deleteButton.x = (screenW + shownW) / 2f - dp(DELETE_DP) - dp(12f)
            deleteButton.y = frameTop + dp(12f)
        }
        deleteButton.visibility = VISIBLE

        if (crop != null) {
            cropView.rect.set(crop)
            cropView.scale = scale
            cropView.cornerRadius = frameCornerRadius
            cropView.alpha = 0f
            cropView.visibility = VISIBLE
        }

        endScale = scale
        endTranslationY = translationY
        endRadius = frameCornerRadius
        waiting?.cancel()
        waiting = null

        if (!ValueAnimator.areAnimatorsEnabled()) {
            settle()
            return
        }

        // One slow, smooth curve drives the whole morph, so the scale, position, corner radius and
        // backdrop move as a single thing instead of separate effects.
        val glide = PathInterpolator(0.2f, 0f, 0f, 1f)
        val fromRadius = cornerRadiusPx()
        val scrimFrom = scrim.alpha
        frameCornerRadius = fromRadius

        // The shutter flash and the backdrop are driven by this same animator (from its play time), so
        // they can never be left half-way if a separate animator stalls: the white flash used to stick.
        val morph = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = MORPH_MS
            interpolator = glide
            addUpdateListener {
                val t = it.animatedValue as Float
                val ms = it.currentPlayTime.toFloat()
                val s = 1f + (endScale - 1f) * t
                frame.scaleX = s
                frame.scaleY = s
                frame.translationY = startTranslationY + (endTranslationY - startTranslationY) * t
                // The screen's own rounded corners ease into the thumbnail's corners.
                frameCornerRadius = fromRadius + (endRadius - fromRadius) * t
                frame.invalidateOutline()
                flash.alpha = (0.5f * (1f - ms / SHUTTER_MS)).coerceIn(0f, 0.5f)
                // The backdrop goes fully opaque quickly: nothing of the real screen may show around the frame.
                scrim.alpha = scrimFrom + (SCRIM_ALPHA_FINAL - scrimFrom) * (ms / BACKDROP_MS).coerceIn(0f, 1f)
            }
        }

        // Everything else just appears once the frame has mostly settled: the buttons fade up and grow
        // a little, then pop in one after another.
        val appearAt = (MORPH_MS * 0.45f).toLong()
        val pop = OvershootInterpolator(1.6f)
        val actionsIn = AnimatorSet().apply {
            val pieces = mutableListOf<Animator>(
                ObjectAnimator.ofFloat(controls, ALPHA, 0f, 1f).setDuration(240),
                ObjectAnimator.ofFloat(controls, SCALE_X, 0.9f, 1f).setDuration(420),
                ObjectAnimator.ofFloat(controls, SCALE_Y, 0.9f, 1f).setDuration(420),
                ObjectAnimator.ofFloat(controls, TRANSLATION_Y, dp(24f), 0f).setDuration(420),
                ObjectAnimator.ofFloat(deleteButton, ALPHA, 0f, 1f).setDuration(240).apply { startDelay = 140 },
                ObjectAnimator.ofFloat(cropView, ALPHA, 0f, 1f).setDuration(300).apply { startDelay = 200 },
                ObjectAnimator.ofFloat(deleteButton, SCALE_X, 0.5f, 1f).setDuration(380).apply { startDelay = 140; interpolator = pop },
                ObjectAnimator.ofFloat(deleteButton, SCALE_Y, 0.5f, 1f).setDuration(380).apply { startDelay = 140; interpolator = pop },
            )
            listOf(editButton, recordButton, saveButton).forEachIndexed { i, button ->
                button.alpha = 0f
                button.scaleX = 0.5f
                button.scaleY = 0.5f
                val delay = 120L + i * 70L
                pieces += ObjectAnimator.ofFloat(button, ALPHA, 0f, 1f).setDuration(200).apply { startDelay = delay }
                pieces += ObjectAnimator.ofFloat(button, SCALE_X, 0.5f, 1f).setDuration(420).apply { startDelay = delay; interpolator = pop }
                pieces += ObjectAnimator.ofFloat(button, SCALE_Y, 0.5f, 1f).setDuration(420).apply { startDelay = delay; interpolator = pop }
            }
            // Pieces without their own curve (the pop-ins keep their overshoot) glide like the morph.
            pieces.forEach { p ->
                if (p is ValueAnimator && p.interpolator is AccelerateDecelerateInterpolator) p.interpolator = glide
            }
            playTogether(pieces)
            startDelay = appearAt
        }

        controls.scaleX = 0.9f
        controls.scaleY = 0.9f
        deleteButton.scaleX = 0.5f
        deleteButton.scaleY = 0.5f

        running = AnimatorSet().apply {
            playTogether(listOf<Animator>(morph, actionsIn))
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (running === animation) settle()
                }
            })
            start()
        }
        // Safety net: if the animators never get frames (window not drawing yet), jump to the end state anyway.
        removeCallbacks(settleRunnable)
        postDelayed(settleRunnable, MORPH_MS + appearAt + 1000)
    }

    /** Jumps to the finished layout. Idempotent; also what runs when animations are off. */
    private fun settle() {
        removeCallbacks(settleRunnable)
        running?.let { running = null; it.cancel() }
        if (!shown) return
        flash.alpha = 0f
        scrim.alpha = SCRIM_ALPHA_FINAL
        frame.scaleX = endScale
        frame.scaleY = endScale
        frame.translationY = endTranslationY
        frameCornerRadius = endRadius
        frame.invalidateOutline()
        controls.alpha = if (busy) 0.5f else 1f
        controls.scaleX = 1f
        controls.scaleY = 1f
        controls.translationY = 0f
        deleteButton.alpha = 1f
        deleteButton.scaleX = 1f
        deleteButton.scaleY = 1f
        cropView.alpha = 1f
        for (button in listOf(editButton, recordButton, saveButton)) {
            button.alpha = 1f
            button.scaleX = 1f
            button.scaleY = 1f
        }
        invalidate()
    }

    private fun stopAnimations() {
        removeCallbacks(settleRunnable)
        waiting?.cancel()
        waiting = null
        running?.let { running = null; it.cancel() }
    }

    override fun onDetachedFromWindow() {
        stopAnimations()
        removeCallbacks(hideEventRunnable)
        flash.alpha = 0f
        super.onDetachedFromWindow()
    }

    /** The phone's real screen corner radius when Android reports it (12+), otherwise a typical one. */
    private fun cornerRadiusPx(): Float {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val insets = rootWindowInsets
            val radii = listOf(
                RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT,
                RoundedCorner.POSITION_BOTTOM_LEFT, RoundedCorner.POSITION_BOTTOM_RIGHT,
            ).mapNotNull { insets?.getRoundedCorner(it)?.radius }
            if (radii.isNotEmpty()) return radii.average().toFloat()
        }
        return dp(28f)
    }

    /** No screenshot could be taken (setting off, secure screen...): explain, tap anywhere to close. */
    fun showUnavailable() {
        if (shown) return
        message.setText(R.string.msg_screenshot_unavailable)
        message.visibility = VISIBLE
        scrim.alpha = SCRIM_ALPHA_MESSAGE
    }

    fun setNoteState(state: NoteState, durationMs: Long = 0L) {
        val dictating = state == NoteState.DICTATING
        val recording = state == NoteState.RECORDING || dictating
        recordingRow.visibility = if (recording) VISIBLE else GONE
        optionsRow.visibility = if (recording) GONE else VISIBLE
        if (state == NoteState.RECORDING && noteOpen) closeNote()
        // Dictating keeps the note open but puts the keyboard away; the mic turns into its stop button.
        if (dictating) context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(noteField.windowToken, 0)
        dictateButton.setImageResource(if (dictating) R.drawable.ic_stop else R.drawable.ic_mic)
        dictateButton.contentDescription = context.getString(if (dictating) R.string.action_stop else R.string.action_dictate)
        editButton.visibility = if (recording || !showEdit) GONE else VISIBLE
        recordButton.visibility = if (recording || !showRecord) GONE else VISIBLE
        saveButton.visibility = if (recording) GONE else VISIBLE
        when (state) {
            NoteState.NONE -> {
                recordButton.set(R.drawable.ic_mic, R.string.action_record)
                statusText.visibility = GONE
            }
            NoteState.RECORDING, NoteState.DICTATING -> {
                visualizer.clear()
                statusText.text = context.getString(R.string.status_recording, formatDuration(durationMs))
                statusText.visibility = VISIBLE
            }
            NoteState.RECORDED -> {
                recordButton.set(R.drawable.ic_mic, R.string.action_rerecord)
                statusText.text = context.getString(R.string.status_note_attached, formatDuration(durationMs))
                statusText.visibility = VISIBLE
            }
        }
    }

    /** Pin and Note show what is set; the other chips never change. */
    private fun refreshChips() {
        val hasNote = noteField.text.isNotBlank()
        noteChip.show(R.drawable.ic_note, context.getString(if (hasNote) R.string.chip_note_added else R.string.chip_note), hasNote)
        pinChip.show(
            if (pinned) R.drawable.ic_star else R.drawable.ic_star_border,
            context.getString(if (pinned) R.string.chip_pinned else R.string.chip_pin),
            pinned,
        )
    }

    /** Copy text stays greyed out until the text has been read. */
    fun setTextState(state: TextState) {
        val label = when (state) {
            TextState.READING -> R.string.chip_reading
            TextState.READY -> R.string.chip_copy
            TextState.NONE, TextState.OFF -> R.string.chip_no_text
        }
        copyChip.show(R.drawable.ic_copy, context.getString(label), false)
        copyChip.visibility = if (state == TextState.OFF || !showCopy) GONE else VISIBLE // "Text in images" or the chip is off in Settings
        copyChip.isEnabled = state == TextState.READY && !busy
        textReady = state == TextState.READY
    }

    /** Pin as already set on a saved screenshot. */
    fun setPinned(pinned: Boolean) {
        this.pinned = pinned
        refreshChips()
    }

    /** The text note typed so far. */
    fun textNote(): String = noteField.text.toString().trim()

    fun setTextNote(text: String) {
        noteField.setText(text)
        refreshChips()
    }

    /** Dictated words go in at the cursor, with spaces so they don't run into the words around them. */
    fun addToNote(words: String) {
        val text = noteField.text
        val at = noteField.selectionStart.coerceIn(0, text.length)
        val before = if (at > 0 && !text[at - 1].isWhitespace()) " " else ""
        val after = if (at < text.length && !text[at].isWhitespace()) " " else ""
        text.insert(at, before + words + after)
        refreshChips()
        noteField.requestFocus()
        context.getSystemService(InputMethodManager::class.java).showSoftInput(noteField, InputMethodManager.SHOW_IMPLICIT)
    }

    /** The speech model couldn't be loaded: no mic for the rest of this capture. */
    fun dropDictation() {
        dictateButton.visibility = GONE
    }

    /** Dictated words are being written out: says so, with the controls held until they are in the note. */
    fun showWriting() {
        setBusy(true)
        statusText.setText(R.string.status_writing)
        statusText.visibility = VISIBLE
    }

    /** One chip per thing to act on in the text (open a link, call, pay, copy a code...). */
    fun setActions(actions: List<TextAction>) {
        actionChips.forEach(chipRow::removeView)
        actionChips.clear()
        for (action in actions) {
            val chip = OptionChip().apply {
                show(action.kind.icon, action.label, false)
                isEnabled = !busy
                setOnClickListener { listener.onTextAction(action) }
            }
            actionChips += chip
            chipRow.addView(chip, chipParams())
        }
    }

    /** "Move pickup to 4:30 PM": first in the row, gone once tapped. Call after [setActions], which clears it. */
    fun setMove(label: String) {
        val chip = OptionChip().apply {
            show(R.drawable.ic_alarm, label, false)
            isEnabled = !busy
        }
        chip.setOnClickListener {
            chipRow.removeView(chip)
            actionChips -= chip
            listener.onMoveReminder()
        }
        actionChips += chip
        chipRow.addView(chip, 0, chipParams())
    }

    /** Where the crop handles are, as fractions of the screenshot; null when they are not shown. */
    fun cropRect(): RectF? = if (cropView.visibility == VISIBLE) RectF(cropView.rect) else null

    /** Slides the "event found" card in from the top ([title] null hides it). */
    fun setEvent(title: String?, whenText: String = "", canRemind: Boolean = false) {
        eventCard.animate().cancel()
        removeCallbacks(hideEventRunnable)
        eventRemindOn = false
        refreshEventRemind()
        remindChip.visibility = if (title != null && canRemind && showRemind) VISIBLE else GONE
        if (title == null || !showEvent) {
            eventCard.visibility = GONE
            return
        }
        eventTitle.text = title
        eventWhen.text = whenText
        eventRemind.visibility = if (canRemind) VISIBLE else GONE
        eventCard.alpha = 0f
        eventCard.visibility = VISIBLE
        eventCard.post {
            eventCard.translationY = -(eventCard.height + dp(EVENT_TOP_DP) + topInset)
            eventCard.animate().translationY(0f).alpha(1f).setDuration(450).setInterpolator(OvershootInterpolator(0.9f)).start()
        }
        postDelayed(hideEventRunnable, EVENT_SHOWN_MS) // like a notification: it leaves by itself
    }

    private val hideEventRunnable = Runnable { hideEvent() }

    private fun hideEvent() {
        removeCallbacks(hideEventRunnable)
        eventCard.animate().translationY(-(eventCard.height + dp(EVENT_TOP_DP) + topInset)).alpha(0f).setDuration(250)
            .withEndAction { eventCard.visibility = GONE }.start()
    }

    private fun refreshEventRemind() {
        val tone = if (eventRemindOn) c.tertiary else Tone(c.primary.content, c.primary.fill)
        eventRemind.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(tone.fill) }
        eventRemind.imageTintList = ColorStateList.valueOf(tone.content)
        remindChip.show(
            R.drawable.ic_alarm,
            context.getString(if (eventRemindOn) R.string.chip_reminder_set else R.string.chip_remind),
            eventRemindOn,
        )
    }

    /** Live feedback while recording: timer text plus the level bars. */
    fun setRecordingProgress(durationMs: Long, amplitude: Int) {
        statusText.text = context.getString(R.string.status_recording, formatDuration(durationMs))
        visualizer.push((amplitude / MAX_AMPLITUDE).coerceIn(0f, 1f))
    }

    fun setBusy(busy: Boolean) {
        this.busy = busy
        controls.alpha = if (busy) 0.5f else if (controls.visibility == VISIBLE && shown) 1f else controls.alpha
        editButton.isEnabled = !busy
        recordButton.isEnabled = !busy
        saveButton.isEnabled = !busy
        for (chip in listOf(pinChip, remindChip, noteChip, shareChip) + actionChips) chip.isEnabled = !busy
        noteField.isEnabled = !busy
        dictateButton.isEnabled = !busy
        for (button in listOf(eventCalendar, eventRemind, eventClose)) button.isEnabled = !busy
        copyChip.isEnabled = textReady && !busy
        stopButton.isEnabled = !busy
        deleteButton.isEnabled = !busy
        resetButton.isEnabled = !busy
    }

    /**
     * Google Sans Flex with the design language's axes for this text style, at [size] sp. opsz follows the size
     * actually drawn (the style's own opsz is for its M3 size, which these views don't use). No font padding, the
     * same as Compose text: with it the pills' labels sat low and the pills came out taller than the app's.
     * [lineHeight] (sp) is for text that can wrap, so its lines are spaced like the app's.
     */
    private fun TextView.flex(face: Face, size: Float, lineHeight: Float = 0f) {
        typeface = resources.getFont(EditorR.font.google_sans_flex)
        textSize = size
        includeFontPadding = false
        fontVariationSettings = "'wght' ${face.weight}, 'wdth' ${face.width}, 'ROND' ${face.round}, 'opsz' $size"
        if (lineHeight > 0f) setLineHeight(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, lineHeight, resources.displayMetrics).toInt())
    }

    /** One line that ends in an ellipsis when it runs out of room, instead of being cut off mid-letter. */
    private fun TextView.oneLine() {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    // --- Geometry ----------------------------------------------------------------------------

    // The controls' text (status chip, option chips, tile labels) grows with the system font, so the space kept
    // for them grows too. Otherwise the taller chips and tiles would sit over the bottom of the screenshot.
    private fun controlsReservePx(): Float =
        dp(CONTROLS_RESERVE_DP + CONTROLS_TEXT_DP * (resources.configuration.fontScale - 1f).coerceAtLeast(0f)) + bottomInset

    /** With crop handles the delete button sits above the frame, so the frame starts below it. */
    private fun topMarginPx(): Float =
        if (cropOn) maxOf(topInset.toFloat(), keepInPx()) + dp(4f + DELETE_DP + 10f) else dp(TOP_MARGIN_DP)

    /** How far to stay from the screen's edge in a corner (about where a rounded corner's curve ends). */
    private fun keepInPx(): Float = maxOf(dp(16f), cornerRadiusPx() * 0.35f)

    /** Largest scale (capped) at which the framed screenshot still clears the action pill. */
    private fun targetScale(): Float {
        val available = screenH - controlsReservePx() - topMarginPx()
        return (available / frameH).coerceIn(0.4f, MAX_SCALE)
    }

    /** Vertical shift that centres the scaled frame in the space above the pill. */
    private fun targetTranslationY(): Float {
        val available = screenH - controlsReservePx() - topMarginPx()
        val centreY = topMarginPx() + available / 2f
        return centreY - screenH / 2f
    }

    private fun formatDuration(ms: Long): String {
        val totalSeconds = ms / 1000
        return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
    }

    // --- Parts -------------------------------------------------------------------------------

    /** Scrolling mic-level bars: newest level on the right. */
    private class VisualizerView(context: Context, barColor: Int) : View(context) {
        private val levels = FloatArray(BARS)
        private var head = 0
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = barColor
            strokeCap = Paint.Cap.ROUND
        }

        fun push(level: Float) {
            levels[head] = kotlin.math.sqrt(level) // sqrt: speech sits low on a linear scale
            head = (head + 1) % BARS
            invalidate()
        }

        fun clear() {
            levels.fill(0f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val slot = width / BARS.toFloat()
            paint.strokeWidth = slot * 0.5f
            val cy = height / 2f
            for (i in 0 until BARS) {
                val h = maxOf(levels[(head + i) % BARS] * height, paint.strokeWidth)
                val x = slot * (i + 0.5f)
                canvas.drawLine(x, cy - h / 2f + paint.strokeWidth / 2f, x, cy + h / 2f - paint.strokeWidth / 2f, paint)
            }
        }

        private companion object {
            const val BARS = 28
        }
    }

    /**
     * Crop handles over the framed screenshot, like Essential Space: drag a corner or an edge, or the
     * middle to move the whole box. It lives inside the scaled-down frame and works in the frame's own
     * pixels, so lines and touch targets are divided by [scale] to stay the same size on screen.
     */
    private class CropView(context: Context, accent: Int) : View(context) {
        val rect = RectF(0f, 0f, 1f, 1f) // fractions of the screenshot
        var scale = 1f
        var cornerRadius = 0f // the frame's, in frame pixels: the box follows the rounded corners

        private val d = context.resources.displayMetrics.density
        private val shade = Paint().apply { color = 0x99000000.toInt() }
        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE }
        private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeCap = Paint.Cap.ROUND
        }
        private val shadePath = Path().apply { fillType = Path.FillType.EVEN_ODD }
        private val box = RectF()
        private var grab = 0
        private var lastX = 0f
        private var lastY = 0f

        override fun onDraw(canvas: Canvas) {
            handle.strokeWidth = 4f * d / scale
            outline.strokeWidth = 1.5f * d / scale
            val inset = handle.strokeWidth / 2f // the frame clips at its edge; keep the lines inside it
            box.set(rect.left * width + inset, rect.top * height + inset, rect.right * width - inset, rect.bottom * height - inset)
            val r = minOf(cornerRadius, box.width() / 2f, box.height() / 2f)

            shadePath.rewind()
            shadePath.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
            shadePath.addRoundRect(box, r, r, Path.Direction.CW)
            canvas.drawPath(shadePath, shade)
            canvas.drawRoundRect(box, r, r, outline)

            // Four corner brackets that bend around the rounded corners.
            val arm = r + 18f * d / scale
            val (l, t, rt, b) = listOf(box.left, box.top, box.right, box.bottom)
            for ((x, y) in listOf(l to t, rt to t, rt to b, l to b)) {
                val sx = if (x == l) 1f else -1f
                val sy = if (y == t) 1f else -1f
                val start = when {
                    sx > 0 && sy > 0 -> 180f
                    sx < 0 && sy > 0 -> 270f
                    sx < 0 -> 0f
                    else -> 90f
                }
                val bracket = Path()
                bracket.moveTo(x, y + sy * arm)
                bracket.lineTo(x, y + sy * r)
                val ox = if (sx > 0) x else x - 2 * r
                val oy = if (sy > 0) y else y - 2 * r
                // Arc from the vertical arm to the horizontal one, clockwise or not depending on the corner.
                val clockwise = sx * sy > 0
                bracket.arcTo(RectF(ox, oy, ox + 2 * r, oy + 2 * r), if (clockwise) start else start + 90f, if (clockwise) 90f else -90f)
                bracket.lineTo(x + sx * arm, y)
                canvas.drawPath(bracket, handle)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val w = width.toFloat()
            val h = height.toFloat()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val reach = 28f * d / scale
                    val l = rect.left * w
                    val t = rect.top * h
                    val r = rect.right * w
                    val b = rect.bottom * h
                    val inX = e.x in (l - reach)..(r + reach)
                    val inY = e.y in (t - reach)..(b + reach)
                    grab = 0
                    if (inY && abs(e.x - l) < reach) grab = grab or LEFT else if (inY && abs(e.x - r) < reach) grab = grab or RIGHT
                    if (inX && abs(e.y - t) < reach) grab = grab or TOP else if (inX && abs(e.y - b) < reach) grab = grab or BOTTOM
                    if (grab == 0 && e.x in l..r && e.y in t..b) grab = MOVE
                    lastX = e.x
                    lastY = e.y
                    return grab != 0
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.x - lastX) / w
                    val dy = (e.y - lastY) / h
                    lastX = e.x
                    lastY = e.y
                    val minW = MIN_DP * d / scale / w
                    val minH = MIN_DP * d / scale / h
                    if (grab == MOVE) {
                        rect.offset(dx.coerceIn(-rect.left, 1f - rect.right), dy.coerceIn(-rect.top, 1f - rect.bottom))
                    } else {
                        if (grab and LEFT != 0) rect.left = (rect.left + dx).coerceIn(0f, rect.right - minW)
                        if (grab and RIGHT != 0) rect.right = (rect.right + dx).coerceIn(rect.left + minW, 1f)
                        if (grab and TOP != 0) rect.top = (rect.top + dy).coerceIn(0f, rect.bottom - minH)
                        if (grab and BOTTOM != 0) rect.bottom = (rect.bottom + dy).coerceIn(rect.top + minH, 1f)
                    }
                    invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> grab = 0
            }
            return true
        }

        private companion object {
            const val LEFT = 1
            const val TOP = 2
            const val RIGHT = 4
            const val BOTTOM = 8
            const val MOVE = 16
            const val MIN_DP = 64f
        }
    }

    /** Separate rounded tile: icon over a caption. */
    private inner class ActionButton(
        icon: Int,
        label: Int,
        private val tone: Tone,
    ) : LinearLayout(context) {

        private val iconView = ImageView(context)
        private val labelView = TextView(context)

        init {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            // A minimum, not a fixed height: with a big system font the tile grows instead of cutting the label.
            minimumHeight = dp(TILE_DP).toInt()
            val pad = dp(6f).toInt()
            setPadding(pad, pad, pad, pad)
            fun shape(color: Int) = GradientDrawable().apply {
                cornerRadius = outerCorner
                setColor(color)
            }
            background = RippleDrawable(ColorStateList.valueOf(tone.content and 0x00FFFFFF or 0x33000000), shape(tone.fill), shape(Color.WHITE))

            val iconSize = dp(22f).toInt()
            iconView.imageTintList = ColorStateList.valueOf(tone.content)
            addView(iconView, LayoutParams(iconSize, iconSize))

            labelView.flex(DesignLanguages.default.type.labelMedium, 12f)
            labelView.setTextColor(tone.content)
            labelView.gravity = Gravity.CENTER
            labelView.oneLine()
            addView(labelView, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(3f).toInt() })

            set(icon, label)
        }

        fun set(icon: Int, label: Int) {
            iconView.setImageResource(icon)
            labelView.setText(label)
            contentDescription = context.getString(label)
        }

        override fun setEnabled(enabled: Boolean) {
            super.setEnabled(enabled)
            alpha = if (enabled) 1f else 0.6f
        }
    }

    /** Small pill: icon and caption. Active ones (pinned, reminder set) take the primary colour. */
    private inner class OptionChip : LinearLayout(context) {
        private val iconView = ImageView(context)
        private val labelView = TextView(context)

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            // A minimum, not a fixed height: with a big system font the pill grows instead of cutting the label.
            minimumHeight = dp(CHIP_DP).toInt()
            setPadding(dp(11f).toInt(), dp(6f).toInt(), dp(13f).toInt(), dp(6f).toInt())
            addView(iconView, LayoutParams(dp(16f).toInt(), dp(16f).toInt()))
            labelView.flex(DesignLanguages.default.type.labelLarge, 12.5f)
            labelView.oneLine()
            addView(labelView, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(6f).toInt() })
        }

        fun show(icon: Int, text: String, active: Boolean) {
            val tone = if (active) c.primary else Tone(c.surfaceHigh, c.onSurface)
            fun shape(color: Int) = GradientDrawable().apply {
                cornerRadius = dp(100f)
                setColor(color)
            }
            iconView.setImageResource(icon)
            iconView.imageTintList = ColorStateList.valueOf(tone.content)
            labelView.text = text
            labelView.setTextColor(tone.content)
            background = RippleDrawable(ColorStateList.valueOf(c.ripple), shape(tone.fill), shape(Color.WHITE))
            contentDescription = text
        }

        override fun setEnabled(enabled: Boolean) {
            super.setEnabled(enabled)
            alpha = if (enabled) 1f else 0.5f
        }
    }

    private class Tone(val fill: Int, val content: Int)

    /** Dark Material 3 colours from the app's own theme ([appColorScheme]), so picked colours and named themes reach here too. */
    private class Palette(context: Context) {
        private val scheme = appColorScheme(context, dark = true)
        private fun pick(role: ColorScheme.() -> androidx.compose.ui.graphics.Color): Int = scheme.role().toArgb()

        val surfaceHigh = pick { surfaceContainerHigh }
        val onSurface = pick { onSurface }
        val ripple = onSurface and 0x00FFFFFF or 0x33000000
        val primary = Tone(pick { primary }, pick { onPrimary })
        val secondary = Tone(pick { secondaryContainer }, pick { onSecondaryContainer })
        val tertiary = Tone(pick { tertiaryContainer }, pick { onTertiaryContainer })
        val error = Tone(0xFFF2B8B5.toInt(), 0xFF601410.toInt()) // red stays red: it means "recording"
    }

    private companion object {
        const val DELETE_DP = 44f
        const val TILE_DP = 60f
        const val TOP_MARGIN_DP = 56f
        const val BOTTOM_DP = 16f
        const val CONTROLS_RESERVE_DP = 172f // tiles, status chip, option chips and margins
        const val CONTROLS_TEXT_DP = 48f // the three lines of text in the controls at the normal font size
        const val CHIP_DP = 34f
        const val EVENT_TOP_DP = 12f
        const val EVENT_SHOWN_MS = 7_000L
        const val MAX_SCALE = 0.76f
        const val SCRIM_ALPHA_WAITING = 0.25f
        const val SCRIM_ALPHA_FINAL = 1f // opaque: the real screen must not show behind the thumbnail
        const val SCRIM_ALPHA_MESSAGE = 0.72f
        const val MORPH_MS = 900L
        const val SHUTTER_MS = 140f
        const val BACKDROP_MS = 200f
        const val MAX_AMPLITUDE = 32767f
    }
}
