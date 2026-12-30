package com.adam.xai_client.data.local.database

import androidx.room.Database
import androidx.room.migration.Migration
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.adam.xai_client.data.local.dao.AiModelDao
import com.adam.xai_client.data.local.dao.ChatDao
import com.adam.xai_client.data.local.dao.ChatCompactionDao
import com.adam.xai_client.data.local.dao.CharacterDao
import com.adam.xai_client.data.local.dao.CompactionPromptDao
import com.adam.xai_client.data.local.dao.ChatModelSettingsDao
import com.adam.xai_client.data.local.dao.ImageChatDao
import com.adam.xai_client.data.local.dao.ImageMessageDao
import com.adam.xai_client.data.local.dao.MessageDao
import com.adam.xai_client.data.local.dao.ModelRoleDao
import com.adam.xai_client.data.local.dao.UsageDao
import com.adam.xai_client.data.local.dao.VideoChatDao
import com.adam.xai_client.data.local.dao.VideoMessageDao
import com.adam.xai_client.data.local.entity.AiModelEntity
import com.adam.xai_client.data.local.entity.ChatModelSettingsEntity
import com.adam.xai_client.data.local.entity.ChatEntity
import com.adam.xai_client.data.local.entity.ChatCompactionEntity
import com.adam.xai_client.data.local.entity.CharacterCardEntity
import com.adam.xai_client.data.local.entity.ChatCharacterEntity
import com.adam.xai_client.data.local.entity.CompactionPromptEntity
import com.adam.xai_client.data.local.entity.ImageChatEntity
import com.adam.xai_client.data.local.entity.ImageMessageEntity
import com.adam.xai_client.data.local.entity.MessageEntity
import com.adam.xai_client.data.local.entity.ModelRoleEntity
import com.adam.xai_client.data.local.entity.UsageEntryEntity
import com.adam.xai_client.data.local.entity.VideoChatEntity
import com.adam.xai_client.data.local.entity.VideoMessageEntity

@Database(
    entities = [
        ChatEntity::class,
        MessageEntity::class,
        AiModelEntity::class,
        ModelRoleEntity::class,
        ChatModelSettingsEntity::class,
        ImageChatEntity::class,
        ImageMessageEntity::class,
        VideoChatEntity::class,
        VideoMessageEntity::class,
        CharacterCardEntity::class,
        ChatCharacterEntity::class,
        CompactionPromptEntity::class,
        ChatCompactionEntity::class,
        UsageEntryEntity::class
    ],
    version = 21,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun characterDao(): CharacterDao
    abstract fun compactionPromptDao(): CompactionPromptDao
    abstract fun chatCompactionDao(): ChatCompactionDao
    abstract fun messageDao(): MessageDao
    abstract fun aiModelDao(): AiModelDao
    abstract fun modelRoleDao(): ModelRoleDao
    abstract fun chatModelSettingsDao(): ChatModelSettingsDao
    abstract fun imageChatDao(): ImageChatDao
    abstract fun imageMessageDao(): ImageMessageDao
    abstract fun videoChatDao(): VideoChatDao
    abstract fun videoMessageDao(): VideoMessageDao
    abstract fun usageDao(): UsageDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN reasoningContent TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_model_settings (
                        chatId INTEGER NOT NULL,
                        maxTokens INTEGER,
                        temperature REAL,
                        topP REAL,
                        frequencyPenalty REAL,
                        presencePenalty REAL,
                        reasoningEffort TEXT,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(chatId),
                        FOREIGN KEY(chatId) REFERENCES chats(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN tokenCount INTEGER")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS image_chats (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        selectedModelId TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS image_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        chatId INTEGER NOT NULL,
                        role TEXT NOT NULL,
                        content TEXT NOT NULL,
                        imageBytes BLOB,
                        imageMimeType TEXT,
                        sourceMessageId INTEGER,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(chatId) REFERENCES image_chats(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_image_messages_chatId ON image_messages(chatId)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_model_settings ADD COLUMN contextMessageLimit INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN parentMessageId INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN activeChildMessageId INTEGER")
                db.execSQL("ALTER TABLE image_messages ADD COLUMN parentMessageId INTEGER")
                db.execSQL("ALTER TABLE image_messages ADD COLUMN activeChildMessageId INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_messages_parentMessageId ON messages(parentMessageId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_image_messages_parentMessageId ON image_messages(parentMessageId)")
                linkLinearHistory(db, "messages")
                linkLinearHistory(db, "image_messages")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_model_settings ADD COLUMN webSearchEnabled INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ai_models ADD COLUMN aliases TEXT")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN fingerprint TEXT")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN version TEXT")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN inputModalities TEXT")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN outputModalities TEXT")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN maxPromptLength INTEGER")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN promptTextTokenPrice INTEGER")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN cachedPromptTextTokenPrice INTEGER")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN completionTextTokenPrice INTEGER")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN promptImageTokenPrice INTEGER")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN searchPrice INTEGER")
                db.execSQL("ALTER TABLE ai_models ADD COLUMN imagePrice INTEGER")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!db.hasColumn("ai_models", "imagePrice")) {
                    db.execSQL("ALTER TABLE ai_models ADD COLUMN imagePrice INTEGER")
                }
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS video_chats (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        selectedModelId TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS video_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        chatId INTEGER NOT NULL,
                        role TEXT NOT NULL,
                        content TEXT NOT NULL,
                        sourceImageUrl TEXT,
                        videoFilePath TEXT,
                        videoMimeType TEXT,
                        videoDurationSeconds INTEGER,
                        videoRespectModeration INTEGER,
                        requestId TEXT,
                        aspectRatio TEXT,
                        resolution TEXT,
                        parentMessageId INTEGER,
                        activeChildMessageId INTEGER,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(chatId) REFERENCES video_chats(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_messages_chatId ON video_messages(chatId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_messages_parentMessageId ON video_messages(parentMessageId)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE image_messages ADD COLUMN imageFilePath TEXT")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN attachments TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chats ADD COLUMN cachedTokenCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chats ADD COLUMN lastPromptTokenCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN lastCompletionTokenCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN lastCachedTokenCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN lastReasoningTokenCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN responseId TEXT")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chats ADD COLUMN totalPromptTokenCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN totalCompletionTokenCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN totalImageTokenCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN totalReasoningTokenCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN accumulatedCostMicros INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chats ADD COLUMN lastRequestCostMicros INTEGER NOT NULL DEFAULT 0")
            }
        }

        private fun linkLinearHistory(db: SupportSQLiteDatabase, tableName: String) {
            db.query("SELECT id, chatId FROM $tableName ORDER BY chatId ASC, createdAt ASC, id ASC").use { cursor ->
                var currentChatId: Long? = null
                var previousMessageId: Long? = null
                while (cursor.moveToNext()) {
                    val messageId = cursor.getLong(0)
                    val chatId = cursor.getLong(1)
                    if (currentChatId != chatId) {
                        currentChatId = chatId
                        previousMessageId = null
                    }
                    previousMessageId?.let { parentId ->
                        db.execSQL(
                            "UPDATE $tableName SET parentMessageId = ? WHERE id = ?",
                            arrayOf(parentId, messageId)
                        )
                        db.execSQL(
                            "UPDATE $tableName SET activeChildMessageId = ? WHERE id = ?",
                            arrayOf(messageId, parentId)
                        )
                    }
                    previousMessageId = messageId
                }
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE image_messages ADD COLUMN costInUsdTicks INTEGER")
                db.execSQL("ALTER TABLE video_messages ADD COLUMN costInUsdTicks INTEGER")
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN usage TEXT")
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE character_cards (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        avatar BLOB
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE chat_characters (
                        chatId INTEGER NOT NULL,
                        characterId INTEGER NOT NULL,
                        enabled INTEGER NOT NULL,
                        PRIMARY KEY(chatId, characterId),
                        FOREIGN KEY(chatId) REFERENCES chats(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(characterId) REFERENCES character_cards(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX index_chat_characters_characterId ON chat_characters(characterId)")
                db.execSQL(
                    """
                    CREATE TABLE compaction_prompts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        text TEXT NOT NULL,
                        active INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE chat_compactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        chatId INTEGER NOT NULL,
                        boundaryMessageId INTEGER NOT NULL,
                        text TEXT NOT NULL,
                        tokenCount INTEGER NOT NULL,
                        FOREIGN KEY(chatId) REFERENCES chats(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(boundaryMessageId) REFERENCES messages(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX index_chat_compactions_chatId ON chat_compactions(chatId)")
                db.execSQL("CREATE INDEX index_chat_compactions_boundaryMessageId ON chat_compactions(boundaryMessageId)")
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) = db.createUsageHistory()
        }

        private fun SupportSQLiteDatabase.hasColumn(tableName: String, columnName: String): Boolean {
            query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIndex) == columnName) return true
                }
            }
            return false
        }
    }
}
