package com.aichat.app.domain.usecase

import com.aichat.app.domain.model.ChatAttachment
import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.MessageRole
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentPromptTest {

    private fun message(
        content: String,
        role: MessageRole = MessageRole.USER,
        attachment: ChatAttachment? = null,
    ) = ChatMessage(
        id = "m1",
        threadId = "t1",
        role = role,
        content = content,
        attachment = attachment,
    )

    private val attachment = ChatAttachment(
        name = "brief.txt",
        mimeType = "text/plain",
        sizeBytes = 2_048,
        text = "Quarterly revenue grew 12%.",
    )

    @Test
    fun `document text is appended to the typed prompt`() {
        val prepared = message("Summarise this", attachment = attachment).withDocumentText()

        assertTrue(prepared.content.startsWith("Summarise this"))
        assertTrue(prepared.content.contains("Attached document: brief.txt"))
        assertTrue(prepared.content.contains("Quarterly revenue grew 12%."))
        assertTrue(prepared.content.contains("--- End of document ---"))
    }

    @Test
    fun `an attachment without typed text still produces a prompt`() {
        val prepared = message("", attachment = attachment).withDocumentText()

        assertTrue(prepared.content.startsWith("--- Attached document: brief.txt"))
        assertTrue(prepared.content.contains("Quarterly revenue grew 12%."))
        assertFalse(prepared.content.startsWith("\n"))
    }

    @Test
    fun `truncated documents are labelled`() {
        val prepared = message(
            "Read this",
            attachment = attachment.copy(truncated = true),
        ).withDocumentText()

        assertTrue(prepared.content.contains("truncated to its first"))
    }

    @Test
    fun `assistant messages are never augmented`() {
        val original = message("Answer", role = MessageRole.ASSISTANT, attachment = attachment)

        assertFalse(original.withDocumentText().content.contains("Attached document"))
    }

    @Test
    fun `messages without attachments are unchanged`() {
        val original = message("Hello")

        assertTrue(original.withDocumentText().content == "Hello")
    }
}
