package com.example.gogather

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Query("SELECT * FROM events ORDER BY startTime ASC")
    fun getAll(): Flow<List<Event>>

    @Insert
    suspend fun insert(event: Event): Long

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("UPDATE events SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Int, status: String)
}