package br.com.parkingscheduler

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildIdentityTest {
    @Test fun retainsApplicationIdentityAndUsesTheDemoVersionBaseline() {
        assertTrue(BuildConfig.VERSION_NAME.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")))
        when (BuildConfig.FLAVOR) {
            "demo" -> {
                val suffix = if (BuildConfig.BUILD_TYPE == "dev") ".dev" else ""
                assertEquals("br.com.parkingscheduler.demo$suffix", BuildConfig.APPLICATION_ID)
                assertTrue(BuildConfig.VERSION_CODE > 3)
            }
            "bookker" -> assertEquals("br.com.parkingscheduler", BuildConfig.APPLICATION_ID)
            else -> error("Unexpected build variant: ${BuildConfig.FLAVOR}")
        }
    }

    @Test fun buildProvenanceHasACommitAndUtcTimestamp() {
        assertTrue(BuildConfig.BUILD_COMMIT == "local" || BuildConfig.BUILD_COMMIT.matches(Regex("[0-9a-f]{40}")))
        assertEquals(BuildConfig.BUILD_DATE_UTC, Instant.parse(BuildConfig.BUILD_DATE_UTC).toString())
    }
}
