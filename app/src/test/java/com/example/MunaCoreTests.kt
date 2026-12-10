package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioUtils
import com.example.tools.MunaToolExecutor
import com.example.utils.ConnectivityObserver
import com.google.firebase.ai.type.FunctionCallPart
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MunaCoreTests {

    private fun createExecutor(): MunaToolExecutor {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return MunaToolExecutor(context, ConnectivityObserver(context))
    }

    @Test
    fun `calculate evaluates arithmetic and functions safely`() = runTest {
        val executor = createExecutor()
        val call = FunctionCallPart(
            name = "calculate",
            args = mapOf("expression" to JsonPrimitive("(125 * 4) + sqrt(144)")),
            id = "calc-1"
        )
        val result = executor.execute(call)
        assertTrue(result.response["success"]?.jsonPrimitive?.booleanOrNull == true)
        assertEquals("512", result.response["result"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun `calculate rejects division by zero`() = runTest {
        val executor = createExecutor()
        val call = FunctionCallPart(
            name = "calculate",
            args = mapOf("expression" to JsonPrimitive("10 / 0")),
            id = "calc-2"
        )
        val result = executor.execute(call)
        assertFalse(result.response["success"]?.jsonPrimitive?.booleanOrNull == true)
    }

    @Test
    fun `openWebsite blocks unsafe schemes`() = runTest {
        val executor = createExecutor()
        val call = FunctionCallPart(
            name = "openWebsite",
            args = mapOf("url" to JsonPrimitive("javascript:alert(1)")),
            id = "web-1"
        )
        val result = executor.execute(call)
        assertFalse(result.response["success"]?.jsonPrimitive?.booleanOrNull == true)
    }

    @Test
    fun `getCurrentTime returns local time fields`() = runTest {
        val executor = createExecutor()
        val call = FunctionCallPart(
            name = "getCurrentTime",
            args = emptyMap(),
            id = "time-1"
        )
        val result = executor.execute(call)
        assertTrue(result.response["success"]?.jsonPrimitive?.booleanOrNull == true)
        assertTrue(!result.response["localTime"]?.jsonPrimitive?.contentOrNull.isNullOrBlank())
    }

    @Test
    fun `audio utils computes rms and bounded waveform bands`() {
        val silence = ByteArray(640)
        assertEquals(0f, AudioUtils.calculateNormalizedRms(silence), 0.0001f)

        val bands = AudioUtils.buildWaveformBands(barCount = 31, amplitude = 0.8f, phase = 1.2f)
        assertEquals(31, bands.size)
        assertTrue(bands.all { it in 0.06f..1.0f })
    }
}
