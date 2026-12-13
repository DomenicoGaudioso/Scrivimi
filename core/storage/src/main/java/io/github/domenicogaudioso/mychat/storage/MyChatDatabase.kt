package io.github.domenicogaudioso.mychat.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.domenicogaudioso.mychat.storage.dao.AccountDao
import io.github.domenicogaudioso.mychat.storage.dao.AttachmentDao
import io.github.domenicogaudioso.mychat.storage.dao.ContactDao
import io.github.domenicogaudioso.mychat.storage.dao.ConversationDao
import io.github.domenicogaudioso.mychat.storage.dao.GroupOperationDao
import io.github.domenicogaudioso.mychat.storage.dao.MessageDao
import io.github.domenicogaudioso.mychat.storage.dao.OutboxDao
import io.github.domenicogaudioso.mychat.storage.entity.AccountEntity
import io.github.domenicogaudioso.mychat.storage.entity.AttachmentEntity
import io.github.domenicogaudioso.mychat.storage.entity.ContactEntity
import io.github.domenicogaudioso.mychat.storage.entity.ConversationEntity
import io.github.domenicogaudioso.mychat.storage.entity.GroupOperationEntity
import io.github.domenicogaudioso.mychat.storage.entity.MessageEntity
import io.github.domenicogaudioso.mychat.storage.entity.OutboxEntity
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        AccountEntity::class,
        ContactEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        AttachmentEntity::class,
        OutboxEntity::class,
        GroupOperationEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class MyChatDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun contactDao(): ContactDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun outboxDao(): OutboxDao
    abstract fun groupOperationDao(): GroupOperationDao

    companion object {
        init {
            System.loadLibrary("sqlcipher")
        }

        fun create(context: Context, keyProvider: DatabaseKeyProvider, name: String = "mychat.db"): MyChatDatabase =
            Room.databaseBuilder(context.applicationContext, MyChatDatabase::class.java, name)
                .openHelperFactory(SupportOpenHelperFactory(keyProvider.getOrCreate()))
                .addMigrations(MIGRATION_1_2)
                .build()

        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_messages_conversationId_senderDeviceId_senderSequence`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_messages_conversationId_senderDeviceId_senderSequence` " +
                        "ON `messages` (`conversationId`, `senderDeviceId`, `senderSequence`)",
                )
            }
        }
    }
}
