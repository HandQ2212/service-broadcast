package com.app.testservice.lock

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.app.testservice.databinding.ItemAppBinding

class AppAdapter(
    private val appList: List<AppInfo>,
    private val lockedApps: Set<String>,
    private val onAppToggled: (String, Boolean) -> Unit
) : RecyclerView.Adapter<AppAdapter.AppViewHolder>() {

    class AppViewHolder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AppViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val app = appList[position]
        holder.binding.tvAppName.text = app.name
        holder.binding.ivAppIcon.setImageDrawable(app.icon)

        holder.binding.switchLock.setOnCheckedChangeListener(null)
        holder.binding.switchLock.isChecked = lockedApps.contains(app.packageName)
        
        holder.binding.switchLock.setOnCheckedChangeListener { _, isChecked ->
            onAppToggled(app.packageName, isChecked)
        }
    }

    override fun getItemCount() = appList.size
}
