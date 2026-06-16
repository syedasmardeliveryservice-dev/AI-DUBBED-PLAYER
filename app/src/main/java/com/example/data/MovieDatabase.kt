package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "movies")
data class Movie(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val description: String,
    val videoUrl: String,
    val imageUrl: String,
    val genre: String,
    val duration: String,
    val srtContent: String,
    val isCustom: Boolean = false
)

@Dao
interface MovieDao {
    @Query("SELECT * FROM movies ORDER BY isCustom DESC, id ASC")
    fun getAllMoviesFlow(): Flow<List<Movie>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMovie(movie: Movie): Long

    @Delete
    suspend fun deleteMovie(movie: Movie)

    @Query("SELECT * FROM movies WHERE id = :id")
    suspend fun getMovieById(id: Int): Movie?
}

@Database(entities = [Movie::class], version = 1, exportSchema = false)
abstract class MovieDatabase : RoomDatabase() {
    abstract val movieDao: MovieDao

    companion object {
        @Volatile
        private var INSTANCE: MovieDatabase? = null

        fun getDatabase(context: Context): MovieDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MovieDatabase::class.java,
                    "movie_database"
                )
                .addCallback(DatabaseInitializerCallback(context))
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

// Callback to prepopulate database with standard open-source movies upon creation
class DatabaseInitializerCallback(private val context: Context) : RoomDatabase.Callback() {
    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        super.onCreate(db)
        // Since database is prepopulated asynchronously in a coroutine, 
        // we'll handle initial loading when the app view model starts or in a thread safe manner.
    }
}
