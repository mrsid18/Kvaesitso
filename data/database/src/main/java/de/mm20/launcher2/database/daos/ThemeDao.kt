package de.mm20.launcher2.database.daos

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import de.mm20.launcher2.database.entities.ColorsEntity
import de.mm20.launcher2.database.entities.ShapesEntity
import de.mm20.launcher2.database.entities.TransparenciesEntity
import de.mm20.launcher2.database.entities.TypographyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ThemeDao {
    @Query("SELECT * FROM Theme")
    fun getAllColors(): Flow<List<ColorsEntity>>

    @Query("SELECT * FROM Shapes")
    fun getAllShapes(): Flow<List<ShapesEntity>>

    @Query("SELECT * FROM Transparencies")
    fun getAllTransparencies(): Flow<List<TransparenciesEntity>>

    @Query("SELECT * FROM Typography")
    fun getAllTypographies(): Flow<List<TypographyEntity>>

    @Query("DELETE FROM Theme")
    suspend fun deleteAllColors()

    @Query("DELETE FROM Shapes")
    suspend fun deleteAllShapes()

    @Query("DELETE FROM Transparencies")
    suspend fun deleteAllTransparencies()

    @Query("DELETE FROM Typography")
    suspend fun deleteAllTypographies()

    @Insert
    fun insertAllColors(colors: List<ColorsEntity>)
    
    @Insert
    fun insertAllShapes(shapes: List<ShapesEntity>)

    @Insert
    fun insertAllTransparencies(transparencies: List<TransparenciesEntity>)

    @Insert
    fun insertAllTypographies(typography: List<TypographyEntity>)
}