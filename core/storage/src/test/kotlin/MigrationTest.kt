package io.github.domenicogaudioso.mychat.storage

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Un database creato dalla versione 2 dello schema deve aprirsi con la 3 senza perdere messaggi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    private fun schema(version: Int): JSONObject {
        val path = "io.github.domenicogaudioso.mychat.storage.MyChatDatabase/$version.json"
        val text = javaClass.classLoader!!.getResource(path).readText()
        return JSONObject(text).getJSONObject("database")
    }

    @Test
    fun version2OpensAsVersion3KeepingMessages() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = context.getDatabasePath("migration-test.db").apply { parentFile?.mkdirs(); delete() }
        val v2 = schema(2)
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = v2.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = v2.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.insert(
                "messages",
                null,
                ContentValues().apply {
                    put("conversationId", "c1")
                    put("messageId", "m1")
                    put("senderDeviceId", "d1")
                    put("senderSequence", 1L)
                    put("lamport", 1L)
                    put("declaredTimestamp", 1000L)
                    put("contentType", "TEXT")
                    put("body", "ciao")
                    put("ciphertext", ByteArray(0))
                },
            )
            db.version = 2
        }

        val room = Room.databaseBuilder(context, MyChatDatabase::class.java, file.name)
            .addMigrations(*MyChatMigrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            val message = runBlocking { room.messageDao().find("c1", "m1") }!!
            assertEquals("ciao", message.body)
            assertNull(message.replyToId)
            runBlocking {
                room.messageDao().insert(
                    message.copy(localId = 0, messageId = "m2", body = "risposta", replyToId = "m1", replyToSender = "d1", replyPreview = "ciao"),
                )
            }
            assertEquals("m1", runBlocking { room.messageDao().find("c1", "m2") }!!.replyToId)
            assertEquals(3, room.openHelper.readableDatabase.version)
        } finally {
            room.close()
        }
    }
}
