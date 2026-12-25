package org.koitharu.kotatsu.emptymanga.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Separate from the main database for the same reason as the community one: a table of our own in there would get in
 * the way of every migration that comes from upstream. Everything in it can be found out again.
 */
@Database(entities = [ChapterCheckEntity::class], version = 1)
abstract class ChapterChecksDatabase : RoomDatabase() {

	abstract fun getChapterChecksDao(): ChapterChecksDao
}

@Module
@InstallIn(SingletonComponent::class)
object ChapterChecksModule {

	@Provides
	@Singleton
	fun provideChapterChecksDatabase(
		@ApplicationContext context: Context,
	): ChapterChecksDatabase = Room
		.databaseBuilder(context, ChapterChecksDatabase::class.java, "chapter-checks-db")
		.fallbackToDestructiveMigration(dropAllTables = true)
		.build()
}
