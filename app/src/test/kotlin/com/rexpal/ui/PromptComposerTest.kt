package com.rexpal.ui

import com.rexpal.core.PaneInfo
import com.rexpal.core.ProgramActivity
import com.rexpal.core.ProgramStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptComposerTest {
    @Test
    fun detectsAgentFromProcessNameOrOscProgramStatus() {
        assertTrue(isCodingAgentPane(PaneInfo(blockId = "1", processName = "claude")))
        assertTrue(isCodingAgentPane(PaneInfo(blockId = "2", processName = "/opt/homebrew/bin/codex")))
        assertTrue(isCodingAgentPane(PaneInfo(blockId = "3", processName = "antigravity")))
        assertTrue(isCodingAgentPane(PaneInfo(blockId = "4", processName = "gemini.mjs")))
        assertTrue(
            isCodingAgentPane(
                PaneInfo(
                    blockId = "5",
                    processName = "bash",
                    status = ProgramStatus(activity = ProgramActivity.WORKING, program = "claude"),
                ),
            ),
        )
    }

    @Test
    fun detectsAgentBehindRuntimeOrVersionedBinaryUsingTitle() {
        assertTrue(isCodingAgentPane(PaneInfo(blockId = "1", processName = "node", title = "✳ Claude Code")))
        assertTrue(isCodingAgentPane(PaneInfo(blockId = "2", processName = "2.1.45", title = "Claude Code")))
        assertTrue(isCodingAgentPane(PaneInfo(blockId = "3", processName = "python3", title = "aider ~/repo")))
        assertFalse(isCodingAgentPane(PaneInfo(blockId = "4", processName = "node", title = "vite dev server")))
    }

    @Test
    fun neverTriggersInPlainShellsOrEditorsEvenWithAgentInTitle() {
        assertFalse(isCodingAgentPane(PaneInfo(blockId = "1", processName = "-zsh", title = "~/coding/claude-test")))
        assertFalse(isCodingAgentPane(PaneInfo(blockId = "2", processName = "nvim", title = "codex.kt")))
        assertFalse(isCodingAgentPane(PaneInfo(blockId = "3", processName = "ssh", title = "devbox")))
        assertFalse(isCodingAgentPane(null))
    }

    @Test
    fun manualFlipSticksUntilAutodetectChanges() {
        assertTrue(resolvePromptComposerEnabled(autoDetected = true, flippedAt = null))
        assertFalse(resolvePromptComposerEnabled(autoDetected = false, flippedAt = null))

        // Disabled on an agent pane stays off while detected, then follows autodetect (false) back in a shell.
        assertFalse(resolvePromptComposerEnabled(autoDetected = true, flippedAt = true))
        assertFalse(resolvePromptComposerEnabled(autoDetected = false, flippedAt = true))

        // Enabled manually on an ssh/unknown pane stays on while undetected, then follows autodetect (true) when an agent appears.
        assertTrue(resolvePromptComposerEnabled(autoDetected = false, flippedAt = false))
        assertTrue(resolvePromptComposerEnabled(autoDetected = true, flippedAt = false))
    }
}
