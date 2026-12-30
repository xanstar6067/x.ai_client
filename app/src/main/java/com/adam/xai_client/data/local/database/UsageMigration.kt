package com.adam.xai_client.data.local.database

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import com.adam.xai_client.domain.model.UsagePeriod
import java.time.LocalDate
import java.time.ZoneId

internal fun SupportSQLiteDatabase.createUsageHistory() {
    execSQL(
        """
        CREATE TABLE usage_entries (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            createdAt INTEGER NOT NULL,
            modelId TEXT,
            totalTokens INTEGER,
            costInUsdTicks INTEGER,
            estimated INTEGER NOT NULL,
            historical INTEGER NOT NULL
        )
        """.trimIndent()
    )
    val zone = ZoneId.systemDefault()
    val start = UsagePeriod(LocalDate.now(zone), zone).starts.first()
    val converters = RoomConverters()
    // Copies retain each message's timestamp and have a newer chat creation timestamp.
    val textReplies = """
        SELECT m.createdAt, c.selectedModelId, m.usage
        FROM messages m JOIN chats c ON c.id = m.chatId
        WHERE m.createdAt >= ? AND m.createdAt >= c.createdAt AND m.role = 'ASSISTANT'
          AND (m.tokenCount > 0 OR m.usage IS NOT NULL)
    """.trimIndent()
    compileStatement(
        """
        INSERT INTO usage_entries (createdAt, modelId, totalTokens, costInUsdTicks, estimated, historical)
        VALUES (?, NULLIF(?, ''), ?, ?, ?, 1)
        """.trimIndent()
    ).use { insert ->
        query(SimpleSQLiteQuery(textReplies, arrayOf(start))).use { rows ->
            while (rows.moveToNext()) {
                val usage = runCatching { converters.stringToUsage(rows.getString(2)) }.getOrNull()
                val cost = usage?.costInUsdTicks ?: usage?.estimatedCostMicros?.times(10_000)
                insert.bindLong(1, rows.getLong(0))
                if (rows.isNull(1)) insert.bindNull(2) else insert.bindString(2, rows.getString(1))
                if (usage == null) insert.bindNull(3) else insert.bindLong(3, usage.totalTokens.toLong())
                if (cost == null) insert.bindNull(4) else insert.bindLong(4, cost)
                insert.bindLong(5, if (cost != null && usage?.costInUsdTicks == null) 1 else 0)
                insert.executeInsert()
            }
        }
    }
    execSQL(
        """
        INSERT INTO usage_entries (createdAt, modelId, costInUsdTicks, estimated, historical)
        SELECT m.createdAt, NULLIF(c.selectedModelId, ''), m.costInUsdTicks, 0, 1
        FROM image_messages m JOIN image_chats c ON c.id = m.chatId
        WHERE m.createdAt >= ? AND m.createdAt >= c.createdAt AND m.role = 'ASSISTANT'
          AND (m.imageFilePath IS NOT NULL OR m.imageBytes IS NOT NULL)
        UNION ALL
        SELECT m.createdAt, NULLIF(c.selectedModelId, ''), m.costInUsdTicks, 0, 1
        FROM video_messages m JOIN video_chats c ON c.id = m.chatId
        WHERE m.createdAt >= ? AND m.createdAt >= c.createdAt AND m.role = 'ASSISTANT'
          AND m.videoFilePath IS NOT NULL
        """.trimIndent(),
        arrayOf(start, start)
    )
    execSQL("CREATE INDEX index_usage_entries_createdAt ON usage_entries (createdAt)")
}
