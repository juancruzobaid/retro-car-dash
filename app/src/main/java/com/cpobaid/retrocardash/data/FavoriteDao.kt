package com.cpobaid.retrocardash.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY name ASC")
    fun getAllFlow(): Flow<List<Favorite>>

    @Insert
    fun insert(favorite: Favorite): Long

    @Update
    fun update(favorite: Favorite): Int

    @Delete
    fun delete(favorite: Favorite): Int

    @Query("DELETE FROM favorites WHERE id = :id")
    fun deleteById(id: Long): Int
}
