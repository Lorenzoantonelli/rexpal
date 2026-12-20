package com.rexpal.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged
import com.rexpal.core.PaneInfo

private val SHELL_OR_EDITOR_PROCESSES = setOf(
    "sh", "bash", "zsh", "fish", "nu", "dash", "ksh", "csh", "tcsh", "pwsh", "login",
    "vi", "vim", "nvim", "nano", "emacs", "hx", "helix", "micro",
    "less", "more", "man", "top", "htop", "btop", "lazygit", "tig", "git",
)

private val CODING_AGENT_TOKENS = setOf(
    "claude", "claude-code", "codex", "opencode", "gemini", "aider",
    "antigravity", "agy", "amp", "goose", "cline", "copilot", "kiro",
    "kilo", "droid", "roo", "qwen", "pi", "cursor-agent",
)

private val RUNTIME_WRAPPER_PROCESSES = setOf(
    "node", "bun", "deno", "python", "python3", "uv", "ruby", "npx", "tsx",
)

private val SEMVER_PROCESS = Regex("""^\d+\.\d+\.\d+.*$""")

private val TITLE_AGENT_REGEX = Regex(
    """(?i)(?:^|[^a-z0-9])(claude(?:\s+code)?|codex|opencode|gemini|aider|antigravity|goose|cline|copilot|cursor\s+agent|kilo\s+code|kiro|roo\s+code)(?:[^a-z0-9]|$)""",
)

private val SCRIPT_EXTENSION = Regex("""\.(?:m?js|cjs|ts|py|sh)$""")

private fun normalizeToken(raw: String?): String? =
    raw?.trim()?.substringAfterLast('/')?.lowercase()?.removePrefix("-")
        ?.substringBefore(' ')?.substringBefore(':')
        ?.replace(SCRIPT_EXTENSION, "")
        ?.takeIf { it.isNotEmpty() }

internal fun isCodingAgentPane(pane: PaneInfo?): Boolean {
    if (pane == null) return false
    if (normalizeToken(pane.status?.program) in CODING_AGENT_TOKENS) return true

    val proc = normalizeToken(pane.processName)
    if (proc in SHELL_OR_EDITOR_PROCESSES) return false
    if (proc in CODING_AGENT_TOKENS) return true

    val title = pane.title?.trim().orEmpty()
    return title.isNotEmpty() &&
        (proc == null || proc in RUNTIME_WRAPPER_PROCESSES || SEMVER_PROCESS.matches(proc)) &&
        TITLE_AGENT_REGEX.containsMatchIn(title)
}

internal fun resolvePromptComposerEnabled(autoDetected: Boolean, flippedAt: Boolean?): Boolean =
    if (flippedAt == autoDetected) !autoDetected else autoDetected

@Volatile
private var cachedComposerTypeface: Typeface? = null

private fun composerTypeface(context: Context): Typeface =
    cachedComposerTypeface ?: runCatching {
        Typeface.createFromAsset(context.applicationContext.assets, "fonts/SchibstedGrotesk-Variable.ttf")
    }.getOrDefault(Typeface.SANS_SERIF).also { cachedComposerTypeface = it }

internal fun EditText.focusAndShowKeyboard() {
    requestFocus()
    setSelection(text?.length ?: 0)
    post {
        if (isAttachedToWindow) {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(this, 0)
        }
    }
}

@Composable
internal fun PromptComposerBar(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: (submit: Boolean) -> Unit,
    onEditTextAttached: (EditText?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = MaterialTheme.colorScheme
    val canSend = draft.isNotBlank()
    val latestOnDraftChange by rememberUpdatedState(onDraftChange)

    val sendBg by animateColorAsState(
        targetValue = if (canSend) chrome.primary else chrome.surfaceContainerHighest,
        label = "composer_send_bg",
    )
    val sendFg by animateColorAsState(
        targetValue = if (canSend) chrome.onPrimary else chrome.onSurfaceVariant.copy(alpha = 0.45f),
        label = "composer_send_fg",
    )

    DisposableEffect(Unit) {
        onDispose { onEditTextAttached(null) }
    }

    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = modifier
            .fillMaxWidth()
            .background(chrome.surfaceContainer)
            .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = chrome.surfaceContainerHigh,
            modifier = Modifier.weight(1f),
        ) {
            // Native EditText gives Android SpellChecker underlines, tap-to-fix suggestions, and autocorrect.
            AndroidView(
                factory = { ctx ->
                    EditText(ctx).apply {
                        background = null
                        setPadding(0, 0, 0, 0)
                        gravity = Gravity.TOP or Gravity.START
                        maxLines = 4
                        isVerticalScrollBarEnabled = true
                        hint = "Prompt…"
                        contentDescription = "Prompt input"
                        typeface = composerTypeface(ctx)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        inputType = InputType.TYPE_CLASS_TEXT or
                            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                            InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or
                            InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN
                        doAfterTextChanged { if (tag != true) latestOnDraftChange(it?.toString().orEmpty()) }
                    }
                },
                update = { editText ->
                    editText.setTextColor(chrome.onSurface.toArgb())
                    editText.setHintTextColor(chrome.onSurfaceVariant.toArgb())
                    editText.highlightColor = chrome.primary.copy(alpha = 0.25f).toArgb()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        editText.textCursorDrawable?.mutate()?.setTint(chrome.primary.toArgb())
                    }
                    if (editText.text.toString() != draft) {
                        editText.tag = true
                        editText.setText(draft)
                        editText.setSelection(draft.length)
                        editText.tag = false
                    }
                    onEditTextAttached(editText)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }

        Spacer(Modifier.width(4.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .semantics { contentDescription = "Send prompt" }
                .combinedClickable(
                    enabled = canSend,
                    role = Role.Button,
                    onClickLabel = "Send prompt",
                    onLongClickLabel = "Insert prompt without submitting",
                    onClick = { onSend(true) },
                    onLongClick = { onSend(false) },
                ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(sendBg),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = null,
                    tint = sendFg,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
