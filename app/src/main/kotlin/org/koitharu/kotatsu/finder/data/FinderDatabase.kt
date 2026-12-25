package org.koitharu.kotatsu.finder.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** On its own so as not to get in the way of the migrations of upstream. Everything in it can be found out again. */
@Database(entities = [FinderMatchEntity::class], version = 1)
abstract class FinderDatabase : RoomDatabase() {

	abstract fun getMatchesDao(): FinderMatchesDao
}

@Dao
interface FinderMatchesDao {

	@Query("SELECT * FROM finder_matches WHERE title_id IN (:ids) AND languages = :languages")
	suspend fun find(ids: Collection<Long>, languages: String): List<FinderMatchEntity>

	@Query("SELECT source, COUNT(*) AS titles FROM finder_matches WHERE source IS NOT NULL GROUP BY source")
	suspend fun countBySource(): List<SourceCount>

	@Upsert
	suspend fun upsert(entity: FinderMatchEntity)

	@Query("DELETE FROM finder_matches WHERE checked_at < :time")
	suspend fun deleteOlderThan(time: Long)
}

/** How many titles were found in a source. */
data class SourceCount(val source: String, val titles: Int)

@Module
@InstallIn(SingletonComponent::class)
object FinderModule {

	@Provides
	@Singleton
	fun provideFinderDatabase(
		@ApplicationContext context: Context,
	): FinderDatabase = Room
		.databaseBuilder(context, FinderDatabase::class.java, "finder-db")
		.fallbackToDestructiveMigration(dropAllTables = true)
		.build()
}
