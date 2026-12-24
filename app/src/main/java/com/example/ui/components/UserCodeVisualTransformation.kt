// app/src/main/java/com/example/ui/components/UserCodeVisualTransformation.kt
package com.example.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.core.model.UserCode

/**
 * Formats normalized 6-character user codes as XXX-XXX while keeping legacy 5-character codes
 * unchanged and leaving underlying field state unhyphenated.
 */
class UserCodeVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.length != UserCode.LENGTH) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val formatted = "${raw.substring(0, 3)}-${raw.substring(3, 6)}"
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, UserCode.LENGTH)
                return if (clamped <= 3) clamped else clamped + 1
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, UserCode.LENGTH + 1)
                return if (clamped <= 3) clamped else clamped - 1
            }
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}
