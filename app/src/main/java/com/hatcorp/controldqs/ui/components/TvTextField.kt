package com.hatcorp.controldqs.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.hatcorp.controldqs.ui.theme.ErrorRed
import com.hatcorp.controldqs.ui.theme.Mist
import com.hatcorp.controldqs.ui.theme.Navy700
import com.hatcorp.controldqs.ui.theme.Navy800
import com.hatcorp.controldqs.ui.theme.Outline
import com.hatcorp.controldqs.ui.theme.Violet300
import com.hatcorp.controldqs.ui.theme.Violet500

/**
 * A text field that behaves well with a TV remote.
 *
 * A plain BasicTextField pops up the on-screen keyboard as soon as the D-pad moves focus onto it,
 * which hides the rest of the form. Here the field is a focusable card first. Pressing OK on the
 * remote switches it into edit mode and opens the keyboard. The keyboard's action key
 * (Next/Done) returns focus to the card and calls [onImeAction].
 */
@Composable
fun TvTextField(
    state: TextFieldState,
    label: String,
    placeholder: String,
    leadingIcon: Painter,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
    keyboardType: KeyboardType = KeyboardType.Ascii,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    inputTransformation: InputTransformation? = null,
    /** Masks the text (for PINs). */
    secure: Boolean = false,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onImeAction: () -> Unit = {},
) {
    var editing by remember { mutableStateOf(false) }
    // onFocusChanged also fires with "not focused" when the field first appears, so only
    // leave edit mode after the field has actually held focus.
    var fieldHadFocus by remember { mutableStateOf(false) }
    val cardFocus = focusRequester
    val fieldFocus = remember { FocusRequester() }

    LaunchedEffect(editing) {
        if (editing) fieldFocus.requestFocus()
    }

    val keyboardOptions = KeyboardOptions(
        capitalization = capitalization,
        autoCorrectEnabled = false,
        keyboardType = keyboardType,
        imeAction = imeAction,
    )
    val keyboardAction = KeyboardActionHandler {
        fieldHadFocus = false
        editing = false
        cardFocus.requestFocus()
        onImeAction()
    }
    val fieldModifier = Modifier
        .fillMaxWidth()
        .focusRequester(fieldFocus)
        .onFocusChanged {
            if (it.isFocused) {
                fieldHadFocus = true
            } else if (fieldHadFocus) {
                fieldHadFocus = false
                editing = false
            }
        }

    val borderColor = when {
        isError -> ErrorRed
        editing -> Violet500
        else -> Outline
    }

    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = Mist,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Surface(
            onClick = { editing = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .focusRequester(cardFocus),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Navy800,
                focusedContainerColor = Navy700,
                pressedContainerColor = Navy700,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, borderColor)),
                focusedBorder = Border(BorderStroke(2.dp, if (isError) ErrorRed else Violet300)),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    painter = leadingIcon,
                    contentDescription = null,
                    tint = Mist,
                    modifier = Modifier.size(24.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (editing && secure) {
                        BasicSecureTextField(
                            state = state,
                            inputTransformation = inputTransformation,
                            textStyle = MaterialTheme.typography.titleLarge.copy(color = Color.White),
                            cursorBrush = SolidColor(Violet300),
                            keyboardOptions = keyboardOptions,
                            onKeyboardAction = keyboardAction,
                            modifier = fieldModifier,
                        )
                    } else if (editing) {
                        BasicTextField(
                            state = state,
                            inputTransformation = inputTransformation,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = MaterialTheme.typography.titleLarge.copy(color = Color.White),
                            cursorBrush = SolidColor(Violet300),
                            keyboardOptions = keyboardOptions,
                            onKeyboardAction = keyboardAction,
                            modifier = fieldModifier,
                        )
                    } else {
                        val raw = state.text.toString()
                        val value = if (secure) "•".repeat(raw.length) else raw
                        Text(
                            text = value.ifEmpty { placeholder },
                            style = MaterialTheme.typography.titleLarge,
                            color = if (value.isEmpty()) Mist.copy(alpha = 0.55f) else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (supportingText != null) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) ErrorRed else Mist.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 4.dp, top = 6.dp),
            )
        }
    }
}
