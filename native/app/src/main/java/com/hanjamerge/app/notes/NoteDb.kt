package com.hanjamerge.app.notes

import android.content.Context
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
import com.hanjamerge.app.srs.SrsCard

/** 단어장 (웹 S.notes 한 칸). cs 는 '|'로 이은 글자들(순서 그대로) */
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val name: String,
    val cs: String,
    val newDay: Int?,      // 하루 새 글자: null 기본(20) · 0 제한 없음
    val created: Long,
)

/** 글자별 학습 기록 (웹 S.srs[글자][f|w]) */
@Entity(tableName = "srs", primaryKeys = ["c", "m"])
data class SrsEntity(
    val c: String, val m: String,
    val q: Int, val s: Int, val e: Double, val i: Int, val d: Long, val l: Int, val n: Int, val t: Long, val li: Int?,
) {
    fun card() = SrsCard(q, s, e, i, d, l, n, t, li)

    companion object {
        fun of(c: String, m: String, o: SrsCard) = SrsEntity(c, m, o.q, o.s, o.e, o.i, o.d, o.l, o.n, o.t, o.li)
    }
}

/** 하루 새 글자 사용량 (웹 S.srsNew): key = 단어장 id + 공부 방식 */
@Entity(tableName = "srs_new")
data class NewUseEntity(@PrimaryKey val key: String, val day: Long, val count: Int)

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY created")
    suspend fun notes(): List<NoteEntity>

    @Upsert
    suspend fun putNote(n: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: String)

    @Query("SELECT * FROM srs")
    suspend fun srs(): List<SrsEntity>

    @Upsert
    suspend fun putSrs(e: SrsEntity)

    @Query("SELECT * FROM srs_new")
    suspend fun newUse(): List<NewUseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putNewUse(e: NewUseEntity)
}

@Database(entities = [NoteEntity::class, SrsEntity::class, NewUseEntity::class], version = 1, exportSchema = false)
abstract class NoteDb : RoomDatabase() {
    abstract fun dao(): NoteDao

    companion object {
        fun create(ctx: Context): NoteDb = Room.databaseBuilder(ctx, NoteDb::class.java, "hanja.db").build()
    }
}
