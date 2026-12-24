package com.helltar.aibot.database.dao

import com.helltar.aibot.database.CachedSet
import com.helltar.aibot.database.Database.dbTransaction
import com.helltar.aibot.database.fit
import com.helltar.aibot.database.models.BanlistData
import com.helltar.aibot.database.tables.BannedUsersTable
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll

class BanlistDao {

    // checked on every command
    private val bannedIds = CachedSet { dbTransaction { BannedUsersTable.select(BannedUsersTable.userId).map { it[BannedUsersTable.userId] } } }

    // the row exists after an insert or an ignored duplicate alike, so the cache follows either way
    suspend fun ban(userId: Long, username: String?, firstName: String, reason: String?): Boolean =
        dbTransaction {
            BannedUsersTable
                .insertIgnore {
                    it[this.userId] = userId
                    it[this.username] = username?.let(this.username::fit)
                    it[this.firstName] = this.firstName.fit(firstName)
                    it[this.reason] = reason?.let(this.reason::fit)
                }
                .insertedCount > 0
        }.also { bannedIds.add(userId) }

    suspend fun unban(userId: Long): Boolean =
        dbTransaction {
            BannedUsersTable
                .deleteWhere { BannedUsersTable.userId eq userId } > 0
        }.also { bannedIds.remove(userId) }

    suspend fun isBanned(userId: Long): Boolean =
        bannedIds.contains(userId)

    suspend fun reason(userId: Long): String? = dbTransaction {
        BannedUsersTable
            .select(BannedUsersTable.reason)
            .where { BannedUsersTable.userId eq userId }
            .singleOrNull()?.getOrNull(BannedUsersTable.reason)
    }

    suspend fun list(): List<BanlistData> = dbTransaction {
        BannedUsersTable
            .selectAll()
            .map {
                BanlistData(
                    it[BannedUsersTable.userId],
                    it[BannedUsersTable.username],
                    it[BannedUsersTable.firstName],
                    it[BannedUsersTable.reason],
                    it[BannedUsersTable.bannedAt].toInstant()
                )
            }
    }
}

val banlistDao = BanlistDao()
