package com.loveconnect.core.network.storage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class GoogleDriveVaultStoreTest {
    @Test
    fun `shareFolderWithPartner payload includes default role writer and type user`() {
        val store = GoogleDriveVaultStore()
        val payload = store.encodeSharePermissionJson("partner@gmail.com")
        val obj = Json.parseToJsonElement(payload).jsonObject
        assertEquals("writer", obj["role"]?.jsonPrimitive?.content)
        assertEquals("user", obj["type"]?.jsonPrimitive?.content)
        assertEquals("partner@gmail.com", obj["emailAddress"]?.jsonPrimitive?.content)
    }
}
