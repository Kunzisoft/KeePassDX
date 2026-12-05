package com.kunzisoft.keepass.view

import android.content.Context
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.text.method.SingleLineTransformationMethod
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.widget.EditText
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.textfield.TextInputLayout
import com.kunzisoft.keepass.R
import com.kunzisoft.keepass.database.element.template.TemplateBuilder
import com.kunzisoft.keepass.model.EntryInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TextEditFieldViewTest {

    private lateinit var themedContext: Context

    @Before
    fun setUp() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        themedContext = ContextThemeWrapper(baseContext, R.style.KeepassDXStyle_Light)
    }

    private fun extractEditText(fieldView: TextEditFieldView): EditText {
        val textInputLayout = fieldView.children.filterIsInstance<TextInputLayout>().first()
        return textInputLayout.editText!!
    }

    @Test
    fun secureNoteTemplateNotesFieldSupportsLineBreaks() {
        val templateEditView = TemplateEditView(themedContext)
        val notesTemplate = TemplateBuilder().notes
        val entryInfo = EntryInfo().apply {
            template = notesTemplate
        }
        templateEditView.setEntryInfo(entryInfo)

        val notesFieldView = templateEditView.findViewWithTag<TextEditFieldView>(
            TemplateAbstractView.FIELD_NOTES_TAG
        )
        val editText = extractEditText(notesFieldView)

        assertTrue(editText.maxLines > 1)
        assertNotEquals(0, editText.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        assertNull(editText.transformationMethod)

        editText.setText("First line")
        editText.setSelection(editText.text.length)
        editText.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        editText.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        editText.append("Second line")

        val expected = "First line\nSecond line"
        assertEquals(expected, editText.text.toString())
        val rendered = editText.transformationMethod?.getTransformation(editText.text, editText)
            ?: editText.text
        assertEquals(expected, rendered.toString())
    }

    @Test
    fun singleLineFieldKeepsSingleLineTransformation() {
        val fieldView = TextEditFieldView(themedContext).apply {
            setProtection(
                isProtected = false,
                isRevealedByDefault = true,
                needUserVerificationToReveal = true
            )
            setMaxLines(1)
        }
        val editText = extractEditText(fieldView)

        assertEquals(1, editText.maxLines)
        assertEquals(0, editText.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        assertTrue(editText.transformationMethod is SingleLineTransformationMethod)
    }

    @Test
    fun protectedMultiLineFieldPreservesLineBreaksWhenRevealed() {
        val fieldView = TextEditFieldView(themedContext).apply {
            setProtection(
                isProtected = true,
                isRevealedByDefault = false,
                needUserVerificationToReveal = false
            )
            setMaxLines(20)
        }
        val editText = extractEditText(fieldView)

        assertTrue(editText.transformationMethod is PasswordTransformationMethod)
        fieldView.reveal()
        assertFalse(editText.transformationMethod is SingleLineTransformationMethod)
        assertNull(editText.transformationMethod)

        editText.setText("alpha\nbeta")
        val rendered = editText.transformationMethod?.getTransformation(editText.text, editText)
            ?: editText.text
        assertEquals("alpha\nbeta", rendered.toString())
    }
}
