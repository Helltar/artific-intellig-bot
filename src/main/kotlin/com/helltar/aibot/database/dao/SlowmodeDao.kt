package com.helltar.aibot.database.dao

import com.helltar.aibot.database.Database.dbTransaction
import com.helltar.aibot.database.tables.SlowmodeUsageTable
import com.helltar.aibot.database.utcNow
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import java.time.Duration
import java.time.OffsetDateTime

class SlowmodeDao {

    private companion object {
        val WINDOW: Duration = Duration.ofHours(1)
    }

    /**
     * Counts one more request of the user, [limit] of them an hour from the first one.
     *
     * Returns null when the request may go on, or how long to wait for the next hour to start.
     */
    suspend fun take(userId: Long, limit: Int, now: OffsetDateTime = utcNow()): Duration? = dbTransaction {
        SlowmodeUsageTable.insertIgnore {
            it[this.userId] = userId
            it[usageCount] = 0
            it[windowStart] = now
        }

        // locked until the end of the transaction, so two commands at once cannot both take the last request
        val usage =
            SlowmodeUsageTable
                .selectAll()
                .where { SlowmodeUsageTable.userId eq userId }
                .forUpdate()
                .single()

        val windowEnd = usage[SlowmodeUsageTable.windowStart] + WINDOW
        val isOver = !now.isBefore(windowEnd) // not `>=`: that one also tells equal instants of different offsets apart
        val count = if (isOver) 0 else usage[SlowmodeUsageTable.usageCount]

        if (count >= limit) return@dbTransaction Duration.between(now, windowEnd)

        SlowmodeUsageTable.update({ SlowmodeUsageTable.userId eq userId }) {
            it[usageCount] = count + 1
            if (isOver) it[windowStart] = now
        }

        null
    }
}

val slowmodeDao = SlowmodeDao()
