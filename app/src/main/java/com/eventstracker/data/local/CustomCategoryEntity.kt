package com.eventstracker.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.eventstracker.domain.model.CustomCategory

@Entity(tableName = "custom_categories")
data class CustomCategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val icon: String,
    val colorHex: String
) {
    fun toDomain(): CustomCategory = CustomCategory(
        id = id,
        name = name,
        icon = icon,
        colorHex = colorHex
    )

    companion object {
        fun fromDomain(category: CustomCategory): CustomCategoryEntity = CustomCategoryEntity(
            id = category.id,
            name = category.name,
            icon = category.icon,
            colorHex = category.colorHex
        )
    }
}
