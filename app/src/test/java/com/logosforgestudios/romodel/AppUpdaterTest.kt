package com.logosforgestudios.romodel

import com.logosforgestudios.romodel.engine.update.AppUpdater
import com.logosforgestudios.romodel.ui.update.MdBlock
import com.logosforgestudios.romodel.ui.update.parseGitHubMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun compareVersions_handlesPrefixesSegmentsAndPrereleases() {
        assertTrue(AppUpdater.compareVersions("1.0.1", "1.0.0") > 0)
        assertTrue(AppUpdater.compareVersions("v1.2.0", "1.1.9") > 0)
        assertTrue(AppUpdater.compareVersions("2.0", "1.9.9") > 0)
        assertEquals(0, AppUpdater.compareVersions("v1.0.0", "1.0.0"))
        assertTrue(AppUpdater.compareVersions("1.0.0", "1.0.1") < 0)
        assertTrue(AppUpdater.compareVersions("1.0.0", "1.0.0-beta.1") > 0)
        assertTrue(AppUpdater.compareVersions("1.0.0-beta.2", "1.0.0-beta.1") > 0)
    }

    @Test
    fun parseSha256_matchesSidecarSumsAndBody() {
        val releaseHash = "a".repeat(64)
        val debugHash = "b".repeat(64)
        val sums = """
            # SHA256 checksums
            $debugHash  RoModel-1.0.0-debug.apk
            $releaseHash  RoModel-1.0.0-release.apk
        """.trimIndent()

        assertEquals(releaseHash, AppUpdater.parseSha256FromText(sums, "RoModel-1.0.0-release.apk"))
        assertEquals(debugHash, AppUpdater.parseSha256FromText(sums, "RoModel-1.0.0-debug.apk"))
        assertNull(AppUpdater.parseSha256FromText(sums, "missing.apk"))

        // Single-entry sidecar .sha256 file
        assertEquals(releaseHash, AppUpdater.parseSha256FromText("$releaseHash  RoModel-1.0.0-release.apk\n", "other.apk"))

        // Release notes body fallback
        val body = "Checksums:\nSHA-256: `${releaseHash.uppercase()}`"
        assertEquals(releaseHash, AppUpdater.parseSha256FromBody(body, null))
    }

    @Test
    fun parseGitHubMarkdown_parsesAllMajorBlocks() {
        val md = """
            # RoModel 1.0.0
            <!-- hidden comment -->
            Intro line one
            line two.

            > [!IMPORTANT]
            > Verify checksum before installing.

            - [x] Done task
            - [ ] Pending task
            - Plain bullet
              - Nested bullet

            1. First step
            2. Second step

            | File | Size |
            | --- | --- |
            | app.apk | 20 MB |

            ```bash
            sha256sum app.apk
            ```

            ---
        """.trimIndent()

        val blocks = parseGitHubMarkdown(md)
        assertTrue(blocks[0] is MdBlock.Heading && (blocks[0] as MdBlock.Heading).level == 1)
        assertTrue(blocks[1] is MdBlock.Paragraph && (blocks[1] as MdBlock.Paragraph).text == "Intro line one line two.")
        assertTrue(blocks[2] is MdBlock.BlockQuote && (blocks[2] as MdBlock.BlockQuote).alertType == "IMPORTANT")
        assertTrue(blocks[3] is MdBlock.BulletItem && (blocks[3] as MdBlock.BulletItem).checked == true)
        assertTrue(blocks[4] is MdBlock.BulletItem && (blocks[4] as MdBlock.BulletItem).checked == false)
        assertTrue(blocks[5] is MdBlock.BulletItem && (blocks[5] as MdBlock.BulletItem).checked == null)
        assertTrue(blocks[6] is MdBlock.BulletItem && (blocks[6] as MdBlock.BulletItem).indent == 1)
        assertTrue(blocks[7] is MdBlock.OrderedItem && (blocks[7] as MdBlock.OrderedItem).number == "1.")
        assertTrue(blocks[8] is MdBlock.OrderedItem && (blocks[8] as MdBlock.OrderedItem).number == "2.")
        assertTrue(blocks[9] is MdBlock.Table && (blocks[9] as MdBlock.Table).headers == listOf("File", "Size"))
        assertTrue(blocks[10] is MdBlock.CodeBlock && (blocks[10] as MdBlock.CodeBlock).language == "bash")
        assertTrue(blocks[11] is MdBlock.Rule)
    }
}
