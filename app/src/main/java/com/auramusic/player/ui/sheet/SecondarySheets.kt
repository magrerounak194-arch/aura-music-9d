package com.auramusic.player.ui.sheet

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.auramusic.player.AuraApp
import com.auramusic.player.model.AppTheme
import com.auramusic.player.model.LyricLine
import com.auramusic.player.model.PerformanceMode
import com.auramusic.player.model.Playlist
import com.auramusic.player.model.Song
import com.auramusic.player.ui.adapter.SongAdapter
import com.auramusic.player.ui.theme.ThemePalette
import com.auramusic.player.ui.theme.ThemePalettes
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.util.UUID
import kotlin.math.roundToInt

object SecondarySheets {

    private fun makeBaseSheet(context: Context, palette: ThemePalette, titleText: String): Triple<BottomSheetDialog, LinearLayout, LinearLayout> {
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()
        val dialog = BottomSheetDialog(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemePalettes.makeSheetDrawable(palette, 28f, context)
            setPadding(dp(20f), dp(14f), dp(20f), dp(24f))
        }
        root.addView(View(context).apply {
            background = ThemePalettes.makeRoundedSurface(palette, 3f, context, palette.divider, false)
            layoutParams = LinearLayout.LayoutParams(dp(44f), dp(5f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12f)
            }
        })
        root.addView(TextView(context).apply {
            text = titleText
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(0, 0, 0, dp(10f))
        })
        val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content)
        dialog.setContentView(root)
        dialog.window?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundColor(Color.TRANSPARENT)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        return Triple(dialog, root, content)
    }

    fun showLyrics(
        context: Context,
        palette: ThemePalette,
        song: Song,
        lines: List<LyricLine>,
        currentPosMs: Long,
        onSaveLyrics: (String) -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()
        val (dialog, _, content) = makeBaseSheet(context, palette, "Lyrics • ${song.title}")

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.48f).toInt()
            )
        }
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        if (lines.isEmpty()) {
            box.addView(TextView(context).apply {
                text = "No synced lyrics found for this track yet.\nPlace a .lrc file next to your MP3 or tap Edit Lyrics below to paste custom lyrics!"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(palette.textSecondary)
                setPadding(dp(12f), dp(28f), dp(12f), dp(28f))
            })
        } else {
            val activeIdx = lines.indexOfLast { it.timeMs <= currentPosMs }.coerceAtLeast(0)
            lines.forEachIndexed { idx, line ->
                val isCurrent = idx == activeIdx
                box.addView(TextView(context).apply {
                    text = line.text
                    textSize = if (isCurrent) 18f else 15f
                    setTypeface(null, if (isCurrent) Typeface.BOLD else Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    setTextColor(if (isCurrent) palette.accent else palette.textPrimary)
                    alpha = if (isCurrent) 1f else 0.72f
                    setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
                })
            }
        }
        scroll.addView(box)
        content.addView(scroll)

        val btnEdit = TextView(context).apply {
            text = "✎ Add / Edit Lyrics"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = ThemePalettes.makeRoundedSurface(palette, 18f, context, palette.accent, false)
            setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12f) }
            setOnClickListener {
                dialog.dismiss()
                val edit = EditText(context).apply {
                    hint = "Paste lyrics or [00:12.00] LRC lines here…"
                    minLines = 5
                    setText(AuraApp.instance.prefs.getCustomLyrics(song.id) ?: "")
                }
                AlertDialog.Builder(context)
                    .setTitle("Edit Lyrics")
                    .setView(edit)
                    .setPositiveButton("Save") { _, _ -> onSaveLyrics(edit.text.toString()) }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
        content.addView(btnEdit)
        dialog.show()
    }

    fun showQueue(
        context: Context,
        palette: ThemePalette,
        queue: List<Song>,
        activeSongId: Long,
        onJump: (Int) -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()
        val (dialog, _, content) = makeBaseSheet(context, palette, "Playing Queue (${queue.size})")

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.55f).toInt()
            )
        }
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        queue.forEachIndexed { idx, s ->
            val current = s.id == activeSongId
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = ThemePalettes.makeRoundedSurface(
                    palette, 14f, context,
                    if (current) palette.surfaceAlt else palette.surface,
                    stroke = current
                )
                setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6f) }
                setOnClickListener {
                    onJump(idx)
                    dialog.dismiss()
                }
            }
            val tvNum = TextView(context).apply {
                text = if (current) "▶" else "${idx + 1}"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (current) palette.accent else palette.textSecondary)
                layoutParams = LinearLayout.LayoutParams(dp(28f), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val meta = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            meta.addView(TextView(context).apply {
                text = s.title
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (current) palette.accent else palette.textPrimary)
                maxLines = 1
            })
            meta.addView(TextView(context).apply {
                text = "${s.artist} • ${SongAdapter.formatTime(s.durationMs)}"
                textSize = 11.5f
                setTextColor(palette.textSecondary)
                maxLines = 1
            })
            row.addView(tvNum)
            row.addView(meta)
            list.addView(row)
        }
        scroll.addView(list)
        content.addView(scroll)
        dialog.show()
    }

    fun showSleepTimer(
        context: Context,
        palette: ThemePalette,
        remainingMs: Long,
        endOfTrack: Boolean,
        onPickMinutes: (Int) -> Unit,
        onEndOfTrack: () -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()
        val subtitle = when {
            endOfTrack -> " (End of track)"
            remainingMs > 0 -> " (${SongAdapter.formatTime(remainingMs)} left)"
            else -> ""
        }
        val (dialog, _, content) = makeBaseSheet(context, palette, "Sleep Timer$subtitle")
        val options = listOf(
            "Off (Cancel Timer)" to { onPickMinutes(0) },
            "5 minutes" to { onPickMinutes(5) },
            "15 minutes" to { onPickMinutes(15) },
            "30 minutes" to { onPickMinutes(30) },
            "45 minutes" to { onPickMinutes(45) },
            "60 minutes" to { onPickMinutes(60) },
            "Stop after current track" to { onEndOfTrack() }
        )
        for ((label, action) in options) {
            content.addView(TextView(context).apply {
                text = label
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(palette.textPrimary)
                background = ThemePalettes.makeRoundedSurface(palette, 14f, context, palette.surfaceAlt, true)
                setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8f) }
                setOnClickListener {
                    action()
                    dialog.dismiss()
                }
            })
        }
        dialog.show()
    }

    fun showThemeAndSettings(
        context: Context,
        palette: ThemePalette,
        onSelectTheme: (AppTheme) -> Unit,
        onPerfChanged: (PerformanceMode) -> Unit,
        onLiveBgToggled: (Boolean) -> Unit,
        onShowDemoToggled: (Boolean) -> Unit,
        onRescan: () -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()
        val prefs = AuraApp.instance.prefs
        val (dialog, _, content) = makeBaseSheet(context, palette, "Themes & Performance")

        content.addView(TextView(context).apply {
            text = "Choose App Theme"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, dp(8f))
        })

        for (t in AppTheme.values()) {
            val active = t == prefs.theme
            content.addView(TextView(context).apply {
                text = "${if (active) "✓ " else ""}${t.displayName} — ${t.subtitle}"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (active) Color.WHITE else palette.textPrimary)
                background = ThemePalettes.makeRoundedSurface(
                    palette, 16f, context,
                    if (active) palette.accent else palette.surfaceAlt,
                    stroke = true
                )
                setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8f) }
                setOnClickListener {
                    onSelectTheme(t)
                    dialog.dismiss()
                }
            })
        }

        content.addView(TextView(context).apply {
            text = "Lag Fix / Animation Frame Rate"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textSecondary)
            setPadding(0, dp(10f), 0, dp(6f))
        })
        val pRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (pm in PerformanceMode.values()) {
            val sel = pm == prefs.performanceMode
            pRow.addView(TextView(context).apply {
                text = pm.label
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(if (sel) Color.WHITE else palette.textPrimary)
                background = ThemePalettes.makeRoundedSurface(
                    palette, 14f, context,
                    if (sel) palette.accent else palette.surfaceAlt, true
                )
                setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6f)
                }
                setOnClickListener {
                    onPerfChanged(pm)
                    dialog.dismiss()
                }
            })
        }
        content.addView(pRow)

        content.addView(Switch(context).apply {
            text = "Live Animated Backdrop Effects"
            isChecked = prefs.liveBackgroundEffects
            setTextColor(palette.textPrimary)
            thumbTintList = ColorStateList.valueOf(palette.accent)
            setPadding(0, dp(14f), 0, dp(4f))
            setOnCheckedChangeListener { _, checked -> onLiveBgToggled(checked) }
        })
        content.addView(Switch(context).apply {
            text = "Include Built-in Demo Studio Tracks"
            isChecked = prefs.showDemoTracks
            setTextColor(palette.textPrimary)
            thumbTintList = ColorStateList.valueOf(palette.accent)
            setPadding(0, dp(6f), 0, dp(12f))
            setOnCheckedChangeListener { _, checked -> onShowDemoToggled(checked) }
        })

        content.addView(TextView(context).apply {
            text = "↻ Rescan Device Music Library"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = ThemePalettes.makeRoundedSurface(palette, 16f, context, palette.accent, false)
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            setOnClickListener {
                onRescan()
                dialog.dismiss()
            }
        })
        dialog.show()
    }

    fun showSongOptions(
        context: Context,
        palette: ThemePalette,
        song: Song,
        isFav: Boolean,
        onToggleFav: () -> Unit,
        onAddToPlaylist: (Playlist) -> Unit,
        onCreatePlaylistWithSong: (String) -> Unit,
        onShare: () -> Unit,
        onShowInfo: () -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).roundToInt()
        val (dialog, _, content) = makeBaseSheet(context, palette, song.title)

        fun addBtn(label: String, action: () -> Unit) {
            content.addView(TextView(context).apply {
                text = label
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(palette.textPrimary)
                background = ThemePalettes.makeRoundedSurface(palette, 14f, context, palette.surfaceAlt, true)
                setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8f) }
                setOnClickListener {
                    dialog.dismiss()
                    action()
                }
            })
        }

        addBtn(if (isFav) "♥ Remove from Favourites" else "♡ Add to Favourites", onToggleFav)
        addBtn("+ Add to Playlist") {
            val playlists = AuraApp.instance.prefs.getPlaylists()
            val names = (playlists.map { "${it.name} (${it.songIds.size})" } + "+ Create New Playlist").toTypedArray()
            AlertDialog.Builder(context)
                .setTitle("Add to Playlist")
                .setItems(names) { _, which ->
                    if (which == playlists.size) {
                        val edit = EditText(context).apply { hint = "Playlist name (e.g. Workout)" }
                        AlertDialog.Builder(context)
                            .setTitle("New Playlist")
                            .setView(edit)
                            .setPositiveButton("Create") { _, _ ->
                                val n = edit.text.toString().trim()
                                if (n.isNotEmpty()) onCreatePlaylistWithSong(n)
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    } else {
                        onAddToPlaylist(playlists[which])
                    }
                }
                .show()
        }
        addBtn("↗ Share Track", onShare)
        addBtn("ℹ Track Details", onShowInfo)
        dialog.show()
    }
}
