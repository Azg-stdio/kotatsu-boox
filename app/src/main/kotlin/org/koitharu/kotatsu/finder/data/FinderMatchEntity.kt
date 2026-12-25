package org.koitharu.kotatsu.finder.data

import androidx.room.ColumnInfo
import androidx.room.Entity

/** Where a title of the catalogue was found the last time it was looked for, or that it was not. */
@Entity(tableName = "finder_matches", primaryKeys = ["title_id", "languages"])
data class FinderMatchEntity(
	@ColumnInfo(name = "title_id") val titleId: Long,
	/** The languages it was looked for in, in their order, as another order can lead to another source. */
	@ColumnInfo(name = "languages") val languages: String,
	/** Null if no source has it, and then the rest does not matter. */
	@ColumnInfo(name = "source") val source: String?,
	@ColumnInfo(name = "manga_id") val mangaId: Long,
	@ColumnInfo(name = "title") val title: String,
	@ColumnInfo(name = "url") val url: String,
	@ColumnInfo(name = "public_url") val publicUrl: String,
	@ColumnInfo(name = "cover_url") val coverUrl: String?,
	/** The one the chapters are in, if there is telling. */
	@ColumnInfo(name = "language") val language: String?,
	@ColumnInfo(name = "chapters") val chapters: Int,
	/** Stands for all the sources there were to look in. With others, what was not found may be. */
	@ColumnInfo(name = "sources") val sources: Int,
	@ColumnInfo(name = "checked_at") val checkedAt: Long,
)
