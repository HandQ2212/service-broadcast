package com.app.testservice.shimeji

import com.app.testservice.R

data class CharacterAssets(
    val idle: Int,
    val walk: Int,
    val fall: Int,
    val climb: Int
)

data class ShimejiCharacter(
    val id: String,
    val name: String,
    val assets: CharacterAssets,
    val previewResId: Int // Ảnh dùng làm thumbnail (ví dụ: ảnh idle cắt sẵn)
)

object CharacterRegistry {
    val characters = listOf(
        ShimejiCharacter(
            id = "dog",
            name = "Chó (Dog)",
            assets = CharacterAssets(
                idle = R.drawable.dog_idle,
                walk = R.drawable.dog_walk,
                fall = R.drawable.dog_fall,
                climb = R.drawable.dog_climb
            ),
            previewResId = R.drawable.dog_idle
        ),
        ShimejiCharacter(
            id = "cat",
            name = "Mèo (Cat)",
            assets = CharacterAssets(
                idle = R.drawable.cat_idle,
                walk = R.drawable.cat_walk,
                fall = R.drawable.cat_fall,
                climb = R.drawable.cat_climb
            ),
            previewResId = R.drawable.cat_idle
        ),
        ShimejiCharacter(
            id = "duck",
            name = "Vịt Vàng (Duck)",
            assets = CharacterAssets(
                idle = R.drawable.duck_idle,
                walk = R.drawable.duck_walk,
                fall = R.drawable.duck_fall,
                climb = R.drawable.duck_climb
            ),
            previewResId = R.drawable.duck_idle
        ),
        ShimejiCharacter(
            id = "shark",
            name = "Cá Mập (Shark)",
            assets = CharacterAssets(
                idle = R.drawable.shark_idle,
                walk = R.drawable.shark_walk,
                fall = R.drawable.shark_fall,
                climb = R.drawable.shark_climb
            ),
            previewResId = R.drawable.shark_idle
        )
    )

    fun getCharacter(id: String): ShimejiCharacter {
        return characters.find { it.id == id } ?: characters.first()
    }
}
