package org.koitharu.kotatsu.emptymanga.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface ChapterChecksDao {

	@Query("SELECT * FROM chapter_checks WHERE manga_id IN (:ids)")
	suspend fun find(ids: Collection<Long>): List<ChapterCheckEntity>

	@Upsert
	suspend fun upsert(entity: ChapterCheckEntity)

	@Query("DELETE FROM chapter_checks WHERE checked_at < :time")
	suspend fun deleteOlderThan(time: Long)
}
