package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.stcTextFieldColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Capitalizes the first character of each word (at index 0 or right after whitespace)
 * while preserving the rest of the user's casing (e.g., codes like SB-01 or BLOCK 04-A).
 */
fun capitalizeWordStarts(input: String): String {
    if (input.isEmpty()) return input
    val sb = StringBuilder(input.length)
    for (i in input.indices) {
        val ch = input[i]
        val isWordStart = i == 0 || input[i - 1].isWhitespace()
        sb.append(if (isWordStart && ch.isLowerCase()) ch.uppercaseChar() else ch)
    }
    return sb.toString()
}

/**
 * Formats YYYY-MM-DD input automatically inserting '-' after the 4-digit year (e.g. "2026-")
 * and after the 2-digit month (e.g. "2026-12-"), while allowing smooth Backspace across hyphens.
 */
fun formatAutoDate(previous: String, rawNew: String): String {
    val isDeleting = rawNew.length < previous.length
    val digits = rawNew.filter { it.isDigit() }.take(8)

    if (isDeleting) {
        // User pressed backspace right on a trailing hyphen -> remove one extra digit or leave digits cleanly
        if (previous.endsWith("-") && rawNew == previous.dropLast(1)) {
            return when {
                digits.length <= 4 -> digits
                digits.length <= 6 -> "${digits.substring(0, 4)}-${digits.substring(4)}"
                else -> "${digits.substring(0, 4)}-${digits.substring(4, 6)}-${digits.substring(6)}"
            }
        }
        return when {
            digits.length <= 4 -> digits
            digits.length <= 6 -> "${digits.substring(0, 4)}-${digits.substring(4)}"
            else -> "${digits.substring(0, 4)}-${digits.substring(4, 6)}-${digits.substring(6)}"
        }
    }

    return when {
        digits.length < 4 -> digits
        digits.length == 4 -> "$digits-"
        digits.length == 5 -> "${digits.substring(0, 4)}-${digits.substring(4)}"
        digits.length == 6 -> "${digits.substring(0, 4)}-${digits.substring(4, 6)}-"
        else -> "${digits.substring(0, 4)}-${digits.substring(4, 6)}-${digits.substring(6)}"
    }
}

/**
 * Filters a raw string to allow free decimal typing (digits and at most one decimal dot).
 */
fun sanitizeDecimalText(raw: String): String {
    val sb = StringBuilder(raw.length)
    var hasDot = false
    for (ch in raw) {
        if (ch.isDigit()) {
            sb.append(ch)
        } else if (ch == '.' && !hasDot) {
            sb.append('.')
            hasDot = true
        }
    }
    return sb.toString()
}

/**
 * Attaches BringIntoView + delayed re-scroll after soft keyboard opens/resizes so the focused
 * input field and its label/cursor stay clearly visible above the keyboard and floating HUD.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bringVisibleOnFocus(
    bringRequester: BringIntoViewRequester,
    extraBottomDp: Int = 72,
    onFocusChange: ((Boolean) -> Unit)? = null
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val extraPx = with(density) { extraBottomDp.dp.toPx() }

    this
        .bringIntoViewRequester(bringRequester)
        .onSizeChanged { boxSize = it }
        .onFocusChanged { focusState ->
            val hasFocus = focusState.hasFocus
            onFocusChange?.invoke(hasFocus)
            if (hasFocus) {
                scope.launch {
                    val targetRect = if (boxSize.width > 0 && boxSize.height > 0) {
                        Rect(
                            left = 0f,
                            top = 0f,
                            right = boxSize.width.toFloat(),
                            bottom = boxSize.height.toFloat() + extraPx
                        )
                    } else null
                    // Run immediately, then retry after keyboard & collapsible header settle
                    runCatching { bringRequester.bringIntoView(targetRect) }
                    delay(170L)
                    runCatching { bringRequester.bringIntoView(targetRect) }
                    delay(180L)
                    runCatching { bringRequester.bringIntoView(targetRect) }
                }
            }
        }
}

/**
 * Intercepts physical/hardware Enter or NumPadEnter in addition to soft IME actions
 * and advances focus to [nextFocus] or runs [onEnterAction].
 */
fun Modifier.onEnterAdvance(
    nextFocus: FocusRequester? = null,
    focusManager: FocusManager? = null,
    onEnterAction: (() -> Unit)? = null
): Modifier = this.onPreviewKeyEvent { keyEvent ->
    if (keyEvent.type == KeyEventType.KeyDown &&
        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
    ) {
        when {
            onEnterAction != null -> onEnterAction()
            nextFocus != null -> runCatching { nextFocus.requestFocus() }
            focusManager != null -> focusManager.moveFocus(FocusDirection.Down)
        }
        true
    } else {
        false
    }
}

/**
 * Capitalizing single-line text field with automatic bring-into-view above IME and Enter chaining.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StcCapitalizedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    nextFocus: FocusRequester? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDoneOrNext: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bringRequester = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }

    // Use TextFieldValue locally so word-start capitalization preserves cursor position reliably
    var tfv by remember {
        val cap = capitalizeWordStarts(value)
        mutableStateOf(TextFieldValue(cap, TextRange(cap.length)))
    }
    LaunchedEffect(value) {
        if (value != tfv.text) {
            val cap = capitalizeWordStarts(value)
            val sel = tfv.selection.start.coerceIn(0, cap.length)
            tfv = TextFieldValue(cap, TextRange(sel))
        }
    }

    fun triggerNext() {
        when {
            onDoneOrNext != null -> onDoneOrNext()
            nextFocus != null -> runCatching { nextFocus.requestFocus() }
            imeAction == ImeAction.Done -> focusManager.clearFocus()
            else -> focusManager.moveFocus(FocusDirection.Down)
        }
    }

    OutlinedTextField(
        value = tfv,
        onValueChange = { incoming ->
            val cap = capitalizeWordStarts(incoming.text)
            val clampedSel = TextRange(
                incoming.selection.start.coerceIn(0, cap.length),
                incoming.selection.end.coerceIn(0, cap.length)
            )
            tfv = incoming.copy(text = cap, selection = clampedSel)
            if (cap != value) {
                onValueChange(cap)
            }
        },
        enabled = enabled,
        label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(placeholder) }
        } else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            keyboardType = KeyboardType.Text,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(
            onNext = { triggerNext() },
            onDone = { triggerNext() }
        ),
        colors = stcTextFieldColors(),
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .bringVisibleOnFocus(bringRequester) { isFocused = it }
            .onEnterAdvance(nextFocus = nextFocus, focusManager = focusManager) { triggerNext() }
    )
}

/**
 * Numeric-keypad Date input that automatically inserts '-' after YYYY and MM (e.g. "2026-12-07")
 * and jumps the cursor past the inserted hyphen.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StcAutoDateField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Date",
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    nextFocus: FocusRequester? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDoneOrNext: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bringRequester = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current

    var tfv by remember {
        mutableStateOf(TextFieldValue(value, TextRange(value.length)))
    }
    LaunchedEffect(value) {
        if (value != tfv.text) {
            tfv = TextFieldValue(value, TextRange(value.length))
        }
    }

    fun triggerNext() {
        when {
            onDoneOrNext != null -> onDoneOrNext()
            nextFocus != null -> runCatching { nextFocus.requestFocus() }
            imeAction == ImeAction.Done -> focusManager.clearFocus()
            else -> focusManager.moveFocus(FocusDirection.Down)
        }
    }

    OutlinedTextField(
        value = tfv,
        onValueChange = { incoming ->
            val formatted = formatAutoDate(tfv.text, incoming.text)
            // Keep caret after newly added hyphen or follow user edit cleanly
            val caret = if (formatted.length > tfv.text.length && formatted.endsWith("-")) {
                formatted.length
            } else if (formatted.length != incoming.text.length) {
                formatted.length
            } else {
                incoming.selection.end.coerceIn(0, formatted.length)
            }
            tfv = TextFieldValue(formatted, TextRange(caret))
            if (formatted != value) {
                onValueChange(formatted)
            }
        },
        enabled = enabled,
        label = { Text(label) },
        placeholder = { Text("YYYY-MM-DD") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(
            onNext = { triggerNext() },
            onDone = { triggerNext() }
        ),
        colors = stcTextFieldColors(),
        textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFontFamily),
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .bringVisibleOnFocus(bringRequester)
            .onEnterAdvance(nextFocus = nextFocus, focusManager = focusManager) { triggerNext() }
    )
}

/**
 * Decimal field allowing free intermediate decimal typing ("12.", "12.0", ".5", empty)
 * without resetting text mid-edit.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StcFreeDecimalField(
    value: Double,
    onValue: (Double) -> Unit,
    label: String,
    showZeroAsEmpty: Boolean = false,
    boldText: Boolean = false,
    focusRequester: FocusRequester? = null,
    nextFocus: FocusRequester? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDoneOrNext: (() -> Unit)? = null,
    onFocusLost: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bringRequester = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }

    fun formatValue(v: Double): String {
        if (showZeroAsEmpty && v == 0.0) return ""
        return if (v % 1.0 == 0.0 && showZeroAsEmpty) v.toInt().toString() else v.toString()
    }

    var text by remember { mutableStateOf(formatValue(value)) }

    // Only sync from model when unfocused so intermediate typing like "12." or "12.0" is never clobbered
    LaunchedEffect(value, isFocused) {
        if (!isFocused) {
            val currentParsed = text.toDoubleOrNull() ?: 0.0
            if (text.isEmpty() && !(showZeroAsEmpty && value == 0.0)) {
                text = formatValue(value)
            } else if (currentParsed != value) {
                text = formatValue(value)
            }
        }
    }

    fun triggerNext() {
        when {
            onDoneOrNext != null -> onDoneOrNext()
            nextFocus != null -> runCatching { nextFocus.requestFocus() }
            imeAction == ImeAction.Done -> focusManager.clearFocus()
            else -> focusManager.moveFocus(FocusDirection.Down)
        }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val sanitized = sanitizeDecimalText(raw)
            text = sanitized
            if (sanitized.isEmpty()) {
                onValue(0.0)
            } else {
                sanitized.toDoubleOrNull()?.let { parsed ->
                    onValue(parsed)
                }
            }
        },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        colors = stcTextFieldColors(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(
            onNext = { triggerNext() },
            onDone = { triggerNext() }
        ),
        textStyle = LocalTextStyle.current.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = if (boldText) FontWeight.Bold else FontWeight.Normal
        ),
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .bringVisibleOnFocus(bringRequester) { focused ->
                val wasFocused = isFocused
                isFocused = focused
                if (wasFocused && !focused) {
                    onFocusLost?.invoke()
                }
            }
            .onEnterAdvance(nextFocus = nextFocus, focusManager = focusManager) { triggerNext() }
    )
}
