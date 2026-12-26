package org.koitharu.kotatsu.privatespace.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

/** A title that belongs to the private space. Never derived: only the reader puts one in or takes it out. */
@Entity(tableName = "private_manga")
data class PrivateMangaEntity(
	@PrimaryKey @ColumnInfo(name = "manga_id") val mangaId: Long,
	@ColumnInfo(name = "added_at") val addedAt: Long,
)

@Dao
interface PrivateMangaDao {

	@Query("SELECT manga_id FROM private_manga")
	fun observeIds(): Flow<List<Long>>

	/** For the sync, which runs on a thread of its own and cannot wait for a coroutine. */
	@Query("SELECT manga_id FROM private_manga")
	fun findIdsBlocking(): List<Long>

	@Upsert
	suspend fun upsert(entity: PrivateMangaEntity)

	@Query("DELETE FROM private_manga WHERE manga_id = :mangaId")
	suspend fun delete(mangaId: Long)
}

/**
 * Separate from the main database, like the other databases of the fork, so that upstream's migrations are not in the
 * way. Unlike them, nothing in it can be found out again, so it is never dropped to make a new version fit.
 */
@Database(entities = [PrivateMangaEntity::class], version = 1)
abstract class PrivateSpaceDatabase : RoomDatabase() {

	abstract fun getPrivateMangaDao(): PrivateMangaDao
}

@Module
@InstallIn(SingletonComponent::class)
object PrivateSpaceModule {

	@Provides
	@Singleton
	fun providePrivateSpaceDatabase(
		@ApplicationContext context: Context,
	): PrivateSpaceDatabase = Room
		.databaseBuilder(context, PrivateSpaceDatabase::class.java, "private-space-db")
		.build()
}
