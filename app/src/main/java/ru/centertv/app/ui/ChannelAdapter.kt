package ru.centertv.app.ui

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import ru.centertv.app.R
import ru.centertv.app.data.Channel
import ru.centertv.app.databinding.ItemChannelBinding
import kotlin.math.roundToInt

class ChannelAdapter(
    private val channels: List<Channel>,
    private val tileHeight: Int,
    private val my3: Boolean = false,
    private val onClick: (Channel, View) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.ChannelHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelHolder {
        val binding = ItemChannelBinding.inflate(
            android.view.LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ChannelHolder(binding)
    }

    override fun onBindViewHolder(holder: ChannelHolder, position: Int) {
        holder.bind(channels[position])
    }

    override fun getItemCount(): Int = channels.size

    inner class ChannelHolder(
        private val binding: ItemChannelBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private val density = binding.root.resources.displayMetrics.density
        private val secondaryColor =
            ContextCompat.getColor(binding.root.context, R.color.text_secondary)

        fun bind(channel: Channel) {
            binding.shortName.text = channel.shortName
            binding.channelName.text = channel.name

            binding.tile.layoutParams = binding.tile.layoutParams.apply {
                height = tileHeight
            }

            binding.tile.background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(channel.colorStart, channel.colorEnd)
            ).apply {
                cornerRadius = (if (my3) 30f else 18f) * density
            }

            applyFocus(false)

            binding.root.onFocusChangeListener = View.OnFocusChangeListener { view, focused ->
                view.animate()
                    .scaleX(if (focused) (if (my3) 1.04f else 1.06f) else 1f)
                    .scaleY(if (focused) (if (my3) 1.04f else 1.06f) else 1f)
                    .setDuration(140L)
                    .start()

                view.elevation = if (focused) 18f * density else 0f
                applyFocus(focused)
            }

            binding.root.setOnClickListener {
                onClick(channel, binding.tile)
            }
        }

        private fun applyFocus(focused: Boolean) {
            val strokeWidth = when {
                focused -> ((if (my3) 4f else 3f) * density).roundToInt()
                my3 -> (1f * density).roundToInt()
                else -> 0
            }
            val strokeColor = if (my3) 0x33FFFFFF else Color.WHITE

            (binding.tile.background as? GradientDrawable)?.setStroke(strokeWidth, strokeColor)
            binding.channelName.setTextColor(if (focused) Color.WHITE else secondaryColor)
        }
    }
}
