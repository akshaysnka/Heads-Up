package com.headsup.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.headsup.app.core.Item
import com.headsup.app.core.SourceId
import com.headsup.app.core.SourceState
import com.headsup.app.core.Update
import kotlinx.coroutines.flow.Flow

/** A request that has succeeded at least once. Its first success is silent. */
@Entity(tableName = "scopes", primaryKeys = ["source", "scope"])
data class KnownScope(val source: SourceId, val scope: String)

/** A reminder that has already sounded or been skipped. */
@Entity(tableName = "fired")
data class Fired(@PrimaryKey val key: String, val dueAt: Long)

@Dao
interface AppDao {
    @Query("SELECT * FROM items") fun itemsFlow(): Flow<List<Item>>
    @Query("SELECT * FROM items") suspend fun items(): List<Item>
    @Query("SELECT * FROM items WHERE source = :source") suspend fun items(source: SourceId): List<Item>
    @Query("SELECT * FROM items WHERE id = :id") suspend fun item(id: String): Item?
    @Upsert suspend fun upsertItems(items: List<Item>)
    @Query("UPDATE items SET doneAt = :doneAt WHERE id IN (:ids)") suspend fun setDone(ids: List<String>, doneAt: Long?)
    @Query("UPDATE items SET dueSetAt = :now WHERE id IN (:ids)") suspend fun restartReminders(ids: List<String>, now: Long)
    @Query("DELETE FROM items WHERE id = :id") suspend fun deleteItem(id: String)
    @Query("DELETE FROM items WHERE source = :source") suspend fun deleteItems(source: SourceId)

    @Query("SELECT * FROM updates ORDER BY CASE type WHEN 'ANNOUNCEMENT' THEN at ELSE foundAt END DESC, id DESC LIMIT 1000")
    fun updatesFlow(): Flow<List<Update>>
    @Query("SELECT COUNT(*) FROM updates WHERE read = 0") fun unreadFlow(): Flow<Int>
    @Query("SELECT * FROM updates WHERE notified = 0 ORDER BY foundAt, id") suspend fun waitingUpdates(): List<Update>
    @Query("SELECT * FROM updates WHERE dedupeKey LIKE 'news|%'") suspend fun news(): List<Update>
    @Upsert suspend fun saveUpdates(updates: List<Update>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addUpdates(updates: List<Update>)
    @Query("UPDATE updates SET notified = 1 WHERE id IN (:ids)") suspend fun setNotified(ids: List<Long>)
    @Query("UPDATE updates SET read = 1 WHERE id = :id") suspend fun setRead(id: Long)
    @Query("UPDATE updates SET read = 1") suspend fun setAllRead()

    @Query("SELECT * FROM source_state") fun statesFlow(): Flow<List<SourceState>>
    @Query("SELECT * FROM source_state") suspend fun states(): List<SourceState>
    @Query("SELECT * FROM source_state WHERE source = :source") suspend fun state(source: SourceId): SourceState?
    @Upsert suspend fun setState(state: SourceState)

    @Query("SELECT scope FROM scopes WHERE source = :source") suspend fun scopes(source: SourceId): List<String>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addScopes(scopes: List<KnownScope>)
    @Query("DELETE FROM scopes WHERE source = :source") suspend fun deleteScopes(source: SourceId)

    @Query("SELECT `key` FROM fired") suspend fun fired(): List<String>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addFired(fired: List<Fired>)
    @Query("DELETE FROM fired WHERE dueAt < :before") suspend fun pruneFired(before: Long)
}

@Database(
    entities = [Item::class, Update::class, SourceState::class, KnownScope::class, Fired::class],
    version = 2,
    // 2 added what an announcement said before it was edited.
    autoMigrations = [AutoMigration(1, 2)],
)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        fun open(context: Context) = Room.databaseBuilder(context, AppDb::class.java, "headsup.db").build()
    }
}
