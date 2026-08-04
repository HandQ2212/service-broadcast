package com.app.testservice.shimeji

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.app.testservice.R

class CharacterAdapter(
    private val characters: List<ShimejiCharacter>,
    private var selectedPosition: Int = 0,
    private val onCharacterSelected: (ShimejiCharacter) -> Unit
) : RecyclerView.Adapter<CharacterAdapter.CharacterViewHolder>() {

    private val frameCache = mutableMapOf<String, Bitmap>()

    fun getSelectedCharacter(): ShimejiCharacter = characters[selectedPosition]

    inner class CharacterViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivPreview: ImageView = view.findViewById(R.id.ivPreview)
        val tvName: TextView = view.findViewById(R.id.tvName)
        val rbSelect: RadioButton = view.findViewById(R.id.rbSelect)

        init {
            view.setOnClickListener {
                val oldPosition = selectedPosition
                selectedPosition = bindingAdapterPosition
                if (oldPosition != selectedPosition) {
                    notifyItemChanged(oldPosition)
                    notifyItemChanged(selectedPosition)
                    onCharacterSelected(characters[selectedPosition])
                }
            }
            rbSelect.setOnClickListener {
                view.performClick()
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CharacterViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_character, parent, false)
        return CharacterViewHolder(view)
    }

    override fun onBindViewHolder(holder: CharacterViewHolder, position: Int) {
        val character = characters[position]
        holder.tvName.text = character.name
        
        // Trích xuất frame đầu tiên của spritesheet (12 cột, 1 hàng)
        val cachedBitmap = frameCache[character.id]
        if (cachedBitmap != null) {
            holder.ivPreview.setImageBitmap(cachedBitmap)
        } else {
            val fullBitmap = BitmapFactory.decodeResource(holder.itemView.context.resources, character.previewResId)
            if (fullBitmap != null) {
                val frameWidth = fullBitmap.width / 12
                val frameHeight = fullBitmap.height // Giờ chỉ còn 1 hàng
                val frame1 = Bitmap.createBitmap(fullBitmap, 0, 0, frameWidth, frameHeight)
                frameCache[character.id] = frame1
                holder.ivPreview.setImageBitmap(frame1)
            } else {
                holder.ivPreview.setImageResource(character.previewResId) // Fallback
            }
        }
        
        holder.rbSelect.isChecked = position == selectedPosition
    }

    override fun getItemCount() = characters.size
}
