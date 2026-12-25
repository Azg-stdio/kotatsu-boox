package org.koitharu.kotatsu.emptymanga.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Whether there was anything to read in a manga the last time it was looked at. */
@Entity(tableName = "chapter_checks")
data class ChapterCheckEntity(
	@PrimaryKey(autoGenerate = false)
	@ColumnInfo(name = "manga_id") val mangaId: Long,
	@ColumnInfo(name = "has_chapters") val hasChapters: Boolean,
	/** The languages it was looked for in, where that makes a difference, or empty. */
	@ColumnInfo(name = "languages") val languages: String,
	@ColumnInfo(name = "checked_at") val checkedAt: Long,
)
