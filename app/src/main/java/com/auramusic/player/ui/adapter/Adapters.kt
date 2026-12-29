package com.auramusic.player.ui.adapter

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.auramusic.player.R
import com.auramusic.player.data.AlbumArtLoader
import com.auramusic.player.databinding.ItemCollectionBinding
import com.auramusic.player.databinding.ItemSongBinding
import com.auramusic.player.model.AppTheme
import com.auramusic.player.model.CollectionItem
import com.auramusic.player.model.Song
import com.auramusic.player.ui.theme.ThemePalette
import com.auramusic.player.ui.theme.ThemePalettes
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.ShapeAppearanceModel

class CollectionAdapter(
    private val onClick: (CollectionItem) -> Unit
) : ListAdapter<CollectionItem, CollectionAdapter.VH>(DIFF) {

    private var palette: ThemePalette = ThemePalettes.forTheme(AppTheme.GLASS_FROST)

    fun applyTheme(p: ThemePalette) {
        palette = p
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemCollectionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val ctx = holder.itemView.context
        val radius = if (palette.isCircularArt) 50f else 20f

        holder.b.ivCollectionCover.shapeAppearanceModel = ShapeAppearanceModel.builder()
            .setAllCorners(CornerFamily.ROUNDED, radius * ctx.resources.displayMetrics.density)
            .build()
        holder.b.collectionFrame.background = ThemePalettes.makeRoundedSurface(
            palette,
            radiusDp = if (palette.isCircularArt) 54f else 24f,
            context = ctx,
            color = palette.surfaceAlt,
            stroke = true
        )

        AlbumArtLoader.loadCollectionCover(holder.b.ivCollectionCover, item.coverKey)
        holder.b.tvCollectionTitle.text = item.title
        holder.b.tvCollectionTitle.setTextColor(palette.textPrimary)
        holder.b.tvCollectionSub.text = item.subtitle
        holder.b.tvCollectionSub.setTextColor(palette.textSecondary)

        holder.itemView.setOnClickListener { onClick(item) }
    }

    class VH(val b: ItemCollectionBinding) : RecyclerView.ViewHolder(b.root)

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<CollectionItem>() {
            override fun areItemsTheSame(a: CollectionItem, b: CollectionItem) = a.key == b.key
            override fun areContentsTheSame(a: CollectionItem, b: CollectionItem) = a == b
        }
    }
}

class SongAdapter(
    private val onPlaySong: (Song) -> Unit,
    private val onToggleFav: (Song) -> Unit,
    private val onMoreOptions: (Song) -> Unit
) : ListAdapter<Song, SongAdapter.VH>(DIFF) {

    private var palette: ThemePalette = ThemePalettes.forTheme(AppTheme.GLASS_FROST)
    private var activeSongId: Long = -1L
    private var isPlaying: Boolean = false
    private var favorites: Set<Long> = emptySet()

    fun applyTheme(p: ThemePalette) {
        palette = p
        notifyDataSetChanged()
    }

    fun updatePlayback(songId: Long, playing: Boolean) {
        if (activeSongId != songId || isPlaying != playing) {
            activeSongId = songId
            isPlaying = playing
            notifyDataSetChanged()
        }
    }

    fun updateFavorites(favs: Set<Long>) {
        favorites = favs
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemSongBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val song = getItem(position)
        val ctx = holder.itemView.context
        val isCurrent = song.id == activeSongId
        val isFav = favorites.contains(song.id)
        val d = ctx.resources.displayMetrics.density

        holder.b.songRowRoot.background = ThemePalettes.makeRoundedSurface(
            palette,
            radiusDp = 18f,
            context = ctx,
            color = if (isCurrent) palette.surfaceAlt else palette.surface,
            stroke = isCurrent
        )

        val artCorner = if (palette.isCircularArt) 24f * d else 14f * d
        holder.b.ivSongArt.shapeAppearanceModel = ShapeAppearanceModel.builder()
            .setAllCorners(CornerFamily.ROUNDED, artCorner)
            .build()
        AlbumArtLoader.loadInto(holder.b.ivSongArt, song, 144)

        holder.b.tvSongTitle.text = song.title
        holder.b.tvSongTitle.setTextColor(if (isCurrent) palette.accent else palette.textPrimary)
        holder.b.tvSongArtist.text = "${song.artist} • ${formatTime(song.durationMs)}"
        holder.b.tvSongArtist.setTextColor(palette.textSecondary)

        holder.b.btnSongFav.setImageResource(
            if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
        )
        holder.b.btnSongFav.imageTintList = ColorStateList.valueOf(
            if (isFav) palette.accent else palette.textSecondary
        )

        // Signature circular play button (white circle with coral triangle in Glass Frost!)
        val playBg = if (isCurrent) palette.accent else palette.controlBg
        val playIconTint = if (isCurrent) Color.WHITE else if (palette.isGlassMode) palette.accent else palette.controlIcon
        holder.b.btnSongPlay.background = ThemePalettes.makeCircleButton(
            fillColor = playBg,
            strokeColor = palette.glassStroke,
            strokeWidthDp = 1f,
            context = ctx,
            shadowColor = palette.shadowDark
        )
        holder.b.btnSongPlay.setImageResource(
            if (isCurrent && isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        )
        holder.b.btnSongPlay.imageTintList = ColorStateList.valueOf(playIconTint)

        holder.b.btnSongMore.imageTintList = ColorStateList.valueOf(palette.textSecondary)

        holder.itemView.setOnClickListener { onPlaySong(song) }
        holder.b.btnSongPlay.setOnClickListener { onPlaySong(song) }
        holder.b.btnSongFav.setOnClickListener { onToggleFav(song) }
        holder.b.btnSongMore.setOnClickListener { onMoreOptions(song) }
    }

    class VH(val b: ItemSongBinding) : RecyclerView.ViewHolder(b.root)

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Song>() {
            override fun areItemsTheSame(a: Song, b: Song) = a.id == b.id
            override fun areContentsTheSame(a: Song, b: Song) = a == b
        }

        fun formatTime(ms: Long): String {
            val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
            val m = totalSec / 60
            val s = totalSec % 60
            return String.format("%d:%02d", m, s)
        }
    }
}
