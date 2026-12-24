package com.helltar.aibot.database

import com.helltar.aibot.BotConfig
import com.helltar.aibot.database.Migrations.migrate
import com.helltar.aibot.database.tables.*
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.jdbc.Database as ExposedDatabase

object Database {

    // a small bot needs only a few, and most of the time none
    private const val MAX_CONNECTIONS = 5
    private const val MIN_IDLE_CONNECTIONS = 1

    // how long a command waits for a connection when the database is unreachable
    private const val CONNECTION_TIMEOUT_MILLIS = 10_000L

    private var pool: HikariDataSource? = null

    fun init(config: BotConfig, toggleableCommands: List<String>) {
        val url = "jdbc:postgresql://${config.postgresqlHost}:${config.postgresqlPort}/${config.databaseName}"
        init(url, config.databaseUser, config.databasePassword, config.creatorId, toggleableCommands)
    }

    // takes the url itself, so the tests can point it at a database of their own
    internal fun init(url: String, user: String, password: String, creatorId: Long, toggleableCommands: List<String>): ExposedDatabase {
        val pool =
            HikariDataSource(
                HikariConfig().apply {
                    jdbcUrl = url
                    username = user
                    this.password = password
                    maximumPoolSize = MAX_CONNECTIONS
                    minimumIdle = MIN_IDLE_CONNECTIONS
                    connectionTimeout = CONNECTION_TIMEOUT_MILLIS
                }
            )

        this.pool = pool
        val database = ExposedDatabase.connect(pool)

        // the migrations and their versions are committed together, by the first `SchemaUtils.create` after them:
        // a failed one leaves the tables as they were, postgres rolls ddl back too
        transaction(database) {
            migrate()
            createTables()
            adoptMessagesWithoutChat()
            createSudoUser(creatorId)
            initializeCommands(toggleableCommands)
        }

        return database
    }

    fun close() {
        pool?.close()
    }

    suspend fun <T> dbTransaction(block: JdbcTransaction.() -> T): T =
        withContext(Dispatchers.IO) {
            transaction { block() }
        }

    private fun createTables() {
        SchemaUtils.create(
            AdminsTable, AllowedChatsTable, BannedUsersTable, ChatMessagesTable,
            CommandStatesTable, SettingsTable, SlowmodeUsageTable
        )
    }

    // written by a 1.2.0 the owner went back to for a while; to the private chat, like the older ones in the migration
    private fun adoptMessagesWithoutChat() {
        ChatMessagesTable.update({ ChatMessagesTable.chatId eq 0L }) { it[chatId] = userId }
    }

    private fun createSudoUser(creatorId: Long) {
        AdminsTable
            .insertIgnore {
                it[userId] = creatorId
                it[username] = "Owner"
            }
    }

    // ignore: a command already known keeps the state an admin gave it
    private fun initializeCommands(toggleableCommands: List<String>) {
        CommandStatesTable.batchInsert(toggleableCommands, ignore = true, shouldReturnGeneratedValues = false) {
            this[CommandStatesTable.commandName] = it
            this[CommandStatesTable.isDisabled] = false
        }
    }
}
