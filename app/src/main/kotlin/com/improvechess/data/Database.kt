package com.improvechess.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Insert
    suspend fun insert(game: GameEntity): Long

    @Update
    suspend fun update(game: GameEntity)

    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun get(id: Long): GameEntity?

    @Query("SELECT * FROM games WHERE id = :id")
    fun observe(id: Long): Flow<GameEntity?>

    @Query("SELECT * FROM games WHERE finished = 1 ORDER BY startedAt DESC")
    fun observeFinished(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE finished = 1 ORDER BY startedAt ASC")
    suspend fun finishedChronological(): List<GameEntity>

    @Query("SELECT * FROM games WHERE finished = 0 ORDER BY startedAt DESC LIMIT 1")
    fun observeUnfinished(): Flow<GameEntity?>

    @Query("SELECT * FROM games WHERE finished = 1 AND analysisState != 'DONE'")
    suspend fun needingAnalysis(): List<GameEntity>

    @Query("UPDATE games SET analysisState = 'PENDING' WHERE finished = 1")
    suspend fun markAllForReanalysis()

    @Query("UPDATE games SET analysisState = :state WHERE id = :id")
    suspend fun setAnalysisState(id: Long, state: AnalysisState)

    @Query("DELETE FROM games WHERE finished = 0 AND id != :keepId")
    suspend fun deleteOtherUnfinished(keepId: Long)

    @Query("DELETE FROM games WHERE id = :id")
    suspend fun delete(id: Long)

    /** Every game, finished or not; their analysis goes with them (foreign key). */
    @Query("DELETE FROM games")
    suspend fun deleteAll()
}

@Dao
interface AnalysisDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<MoveAnalysisEntity>)

    @Query("DELETE FROM move_analysis WHERE gameId = :gameId")
    suspend fun deleteForGame(gameId: Long)

    @Query("SELECT * FROM move_analysis WHERE gameId = :gameId ORDER BY ply")
    fun observeForGame(gameId: Long): Flow<List<MoveAnalysisEntity>>

    @Query("SELECT * FROM move_analysis WHERE isUser = 1")
    fun observeAllUserMoves(): Flow<List<MoveAnalysisEntity>>

    /** Centipawn losses of the user's most recent analysed moves, newest first. */
    @Query(
        "SELECT m.cpLoss FROM move_analysis m JOIN games g ON g.id = m.gameId " +
            "WHERE m.isUser = 1 " +
            // Leave out moves made once the game was decided (MoveClassifier.isDecided).
            "AND NOT (m.evalBefore <= -600 OR (m.evalBefore >= 600 AND m.evalAfter >= 600)) " +
            "ORDER BY g.startedAt DESC, m.ply DESC LIMIT :limit"
    )
    suspend fun recentUserLosses(limit: Int): List<Int>

    /** The bot's accuracy per analysed game, over moves made before the game was decided. */
    @Query(
        "SELECT gameId, AVG(accuracy) AS accuracy FROM move_analysis WHERE isUser = 0 " +
            "AND NOT (evalBefore <= -600 OR (evalBefore >= 600 AND evalAfter >= 600)) GROUP BY gameId"
    )
    fun observeBotAccuracy(): Flow<List<GameAccuracy>>

    @Transaction
    suspend fun replace(gameId: Long, rows: List<MoveAnalysisEntity>) {
        deleteForGame(gameId)
        insertAll(rows)
    }
}

@Dao
interface PuzzleDao {
    @Query("SELECT * FROM puzzle_progress")
    fun observeAll(): Flow<List<PuzzleProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(progress: PuzzleProgressEntity)
}

data class GameAccuracy(val gameId: Long, val accuracy: Double)

@Database(entities = [GameEntity::class, MoveAnalysisEntity::class, PuzzleProgressEntity::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun games(): GameDao
    abstract fun analysis(): AnalysisDao
    abstract fun puzzles(): PuzzleDao

    companion object {
        /** Version 2 adds the Autolearn progress. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(
                "CREATE TABLE IF NOT EXISTS `puzzle_progress` (`gameId` INTEGER NOT NULL, `ply` INTEGER NOT NULL, " +
                    "`streak` INTEGER NOT NULL, `dueAt` INTEGER NOT NULL, PRIMARY KEY(`gameId`, `ply`), " +
                    "FOREIGN KEY(`gameId`) REFERENCES `games`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "improvechess.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
