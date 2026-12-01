package com.panda.kit.core

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PandaKitResultTest {

    @Test
    fun `safePandaCatching returns Success on normal execution`() {
        val result = safePandaCatching { 42 }

        assertTrue(result.isSuccess)
        assertEquals(42, result.getOrNull())
    }

    @Test
    fun `safePandaCatching wraps regular exceptions into Failure with code`() {
        val result = safePandaCatching(PandaKitError.Code.INVALID_JSON) {
            throw IllegalArgumentException("Malformed JSON")
        }

        assertTrue(result.isFailure)
        assertEquals(PandaKitError.Code.INVALID_JSON, result.errorOrNull()?.code)
        assertEquals("Malformed JSON", result.errorOrNull()?.message)
    }

    @Test(expected = CancellationException::class)
    fun `safePandaCatching rethrows CancellationException to preserve structured concurrency`() {
        safePandaCatching {
            throw CancellationException("Cancelled")
        }
    }
}
