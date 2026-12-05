package com.eshok.appmanager.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RemoteApiTest {
    @Test
    fun acceptsPublicHttpsServerUrl() {
        assertEquals("https://admin.example.ts.net", RemoteApi.validateUrl("https://admin.example.ts.net/"))
    }

    @Test
    fun rejectsInsecureOrCredentialBearingUrls() {
        assertThrows(IllegalArgumentException::class.java) {
            RemoteApi.validateUrl("http://admin.example.ts.net")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteApi.validateUrl("https://user:password@admin.example.ts.net")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteApi.validateUrl("https://admin.example.ts.net/path")
        }
    }
}
