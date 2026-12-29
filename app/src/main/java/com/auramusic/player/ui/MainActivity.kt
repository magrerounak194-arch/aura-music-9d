package com.auramusic.player.ui

import android.Manifest
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.recyclerview.widget.LinearLayoutManager
import com.auramusic.player.AuraApp
import com.auramusic.player.R
import com.auramusic.player.audio.MusicPlaybackService
import com.auramusic.player.data.AlbumArtLoader
import com.auramusic.player.data.MusicRepository
import com.auramusic.player.databinding.ActivityMainBinding
import com.auramusic.player.model.AppTheme
import com.auramusic.player.model.AudioSettings
import com.auramusic.player.model.CollectionItem
import com.auramusic.player.model.DrawerSection
import com.auramusic.player.model.Playlist
import com.auramusic.player.model.Song
import com.auramusic.player.model.SortOrder
import com.auramusic.player.model.SpatialMode
import com.auramusic.player.ui.adapter.CollectionAdapter
import com.auramusic.player.ui.adapter.SongAdapter
import com.auramusic.player.ui.sheet.AudioStudioSheet
import com.auramusic.player.ui.sheet.SecondarySheets
import com.auramusic.player.ui.theme.ThemePalette
import com.auramusic.player.ui.theme.ThemePalettes
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.launch
import java.util.UUID

@UnstableApi
class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var repo: MusicRepository
    private lateinit var palette: ThemePalette
    private lateinit var songAdapter: SongAdapter
    private lateinit var collectionAdapter: CollectionAdapter

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private var allSongs: List<Song> = emptyList()
    private var displayedSongs: List<Song> = emptyList()
    private var activeQueue: List<Song> = emptyList()
    private var currentSong: Song? = null
    private var currentSection: DrawerSection = DrawerSection.SONGS
    private var audioSettings: AudioSettings = AudioSettings()
    private var lastAncStatus: String = "Standby (Enable with headphones)"

    private var isDrawerOpen = false
    private var isNowPlayingOpen = false
    private val spatialChipViews = mutableMapOf<SpatialMode, TextView>()
    private val uiHandler = Handler(Looper.getMainLooper())

    private val progressTicker = object : Runnable {
        override fun run() {
            updateProgressUi()
            uiHandler.postDelayed(this, 250L)
        }
    }

    private val audioPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        updatePermissionBanner()
        loadLibrary()
    }

    private val micPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val status = applySettingsAndPersist(audioSettings.copy(ancEnabled = true))
            Toast.makeText(this, status, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Mic permission needed only for Headphone ANC", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        repo = MusicRepository(this)
        val prefs = AuraApp.instance.prefs
        audioSettings = prefs.loadAudioSettings()
        palette = ThemePalettes.forTheme(prefs.theme)

        setupInsets()
        setupRecyclerViews()
        setupDrawerItems()
        setupSpatialStrip()
        setupListeners()
        applyTheme(prefs.theme, animate = false)
        updatePermissionBanner()
        connectMediaService()
        loadLibrary()
        handleBackNavigation()
        handleExternalAudioIntent(intent)

        // Subtle live vinyl/disc breath on Now Playing artwork
        b.tvMiniTitle.isSelected = true
        b.tvNowTitle.isSelected = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExternalAudioIntent(intent)
    }

    private fun setupInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(b.rootContainer) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val d = resources.displayMetrics.density
            b.libraryScreen.setPadding(0, sys.top + (4 * d).toInt(), 0, 0)
            b.nowPlayingScreen.setPadding(
                (20 * d).toInt(),
                sys.top + (4 * d).toInt(),
                (20 * d).toInt(),
                sys.bottom + (14 * d).toInt()
            )
            b.drawerPanel.setPadding(
                (22 * d).toInt(),
                sys.top + (14 * d).toInt(),
                (18 * d).toInt(),
                sys.bottom + (16 * d).toInt()
            )
            (b.miniPlayer.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.bottomMargin = sys.bottom + (10 * d).toInt()
                b.miniPlayer.layoutParams = lp
            }
            insets
        }
    }

    private fun setupRecyclerViews() {
        collectionAdapter = CollectionAdapter { col ->
            if (col.songs.isEmpty()) {
                Toast.makeText(this, "No tracks in ${col.title} yet", Toast.LENGTH_SHORT).show()
            } else {
                displayedSongs = col.songs
                b.tvSongsHeader.text = col.title
                b.tvSongCount.text = "${col.songs.size} tracks"
                songAdapter.submitList(displayedSongs)
            }
        }
        b.rvCollections.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        b.rvCollections.adapter = collectionAdapter
        b.rvCollections.setHasFixedSize(true)

        songAdapter = SongAdapter(
            onPlaySong = { song -> playSongFromList(song, displayedSongs.ifEmpty { allSongs }) },
            onToggleFav = { song -> toggleFavorite(song) },
            onMoreOptions = { song -> openSongOptions(song) }
        )
        b.rvSongs.layoutManager = LinearLayoutManager(this)
        b.rvSongs.adapter = songAdapter
        b.rvSongs.itemAnimator = null // Zero RecyclerView lag during rapid song updates!
    }

    private fun setupDrawerItems() {
        b.drawerItemsContainer.removeAllViews()
        val icons = mapOf(
            DrawerSection.SONGS to R.drawable.ic_music,
            DrawerSection.ARTISTS to R.drawable.ic_artist,
            DrawerSection.ALBUMS to R.drawable.ic_album,
            DrawerSection.FAVOURITES to R.drawable.ic_heart_filled,
            DrawerSection.RECENT to R.drawable.ic_history,
            DrawerSection.PLAYLISTS to R.drawable.ic_playlist,
            DrawerSection.FOLDERS to R.drawable.ic_folder,
            DrawerSection.AUDIO_FX to R.drawable.ic_eq,
            DrawerSection.THEMES to R.drawable.ic_palette,
            DrawerSection.SETTINGS to R.drawable.ic_settings
        )
        val d = resources.displayMetrics.density
        for (section in DrawerSection.values()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((4 * d).toInt(), (9 * d).toInt(), (8 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (4 * d).toInt() }
                setOnClickListener {
                    setDrawerOpen(false)
                    handleDrawerSection(section)
                }
            }
            val icon = ImageView(this).apply {
                setImageResource(icons[section] ?: R.drawable.ic_music)
                setPadding((9 * d).toInt(), (9 * d).toInt(), (9 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
                tag = "drawer_icon"
            }
            val label = TextView(this).apply {
                text = section.label
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setPadding((12 * d).toInt(), 0, 0, 0)
                tag = "drawer_label"
            }
            row.addView(icon)
            row.addView(label)
            b.drawerItemsContainer.addView(row)
        }
    }

    private fun setupSpatialStrip() {
        b.spatialChipsStrip.removeAllViews()
        spatialChipViews.clear()
        val d = resources.displayMetrics.density
        for (mode in SpatialMode.values()) {
            val tv = TextView(this).apply {
                text = mode.label
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding((13 * d).toInt(), (6 * d).toInt(), (13 * d).toInt(), (6 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (30 * d).toInt()
                ).apply { marginEnd = (7 * d).toInt() }
                setOnClickListener {
                    val msg = applySettingsAndPersist(audioSettings.copy(spatialMode = mode))
                    Toast.makeText(this@MainActivity, "${mode.title} • ${mode.description}", Toast.LENGTH_SHORT).show()
                    refreshSpatialChips()
                    updateNowPlayingBadge()
                    if (msg.isNotBlank() && mode == SpatialMode.D8 || mode == SpatialMode.D9) {
                        // Gentle cue that headphones amplify 8D/9D
                    }
                }
            }
            spatialChipViews[mode] = tv
            b.spatialChipsStrip.addView(tv)
        }
    }

    private fun setupListeners() {
        b.btnOpenDrawer.setOnClickListener { setDrawerOpen(!isDrawerOpen) }
        b.btnCloseDrawer.setOnClickListener { setDrawerOpen(false) }

        b.dotThemeFrost.setOnClickListener { applyTheme(AppTheme.GLASS_FROST, true) }
        b.dotThemeMint.setOnClickListener { applyTheme(AppTheme.MINT_NEO, true) }
        b.dotThemeViolet.setOnClickListener { applyTheme(AppTheme.ELECTRIC_VIOLET, true) }

        b.chipThemeFrost.setOnClickListener { applyTheme(AppTheme.GLASS_FROST, true) }
        b.chipThemeMint.setOnClickListener { applyTheme(AppTheme.MINT_NEO, true) }
        b.chipThemeViolet.setOnClickListener { applyTheme(AppTheme.ELECTRIC_VIOLET, true) }
        b.chipQuickFx.setOnClickListener { openAudioStudio() }

        b.btnSearchToggle.setOnClickListener {
            val showing = b.searchBarContainer.visibility == View.VISIBLE
            b.searchBarContainer.visibility = if (showing) View.GONE else View.VISIBLE
            if (showing) {
                b.etSearch.setText("")
                filterSongs("")
            } else {
                b.etSearch.requestFocus()
            }
        }
        b.btnSearchClear.setOnClickListener {
            b.etSearch.setText("")
            filterSongs("")
            b.searchBarContainer.visibility = View.GONE
        }
        b.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                filterSongs(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        b.btnRescanLib.setOnClickListener {
            loadLibrary()
            Toast.makeText(this, "Music library rescanned", Toast.LENGTH_SHORT).show()
        }
        b.btnSortSongs.setOnClickListener { showSortDialog() }
        b.btnGrantPermission.setOnClickListener { requestAudioPermissions() }

        // Mini-player -> open full Now Playing
        b.miniPlayer.setOnClickListener { setNowPlayingOpen(true) }
        b.tvMiniLyricsHint.setOnClickListener { setNowPlayingOpen(true) }
        b.btnMiniPlay.setOnClickListener { togglePlayPause() }
        b.btnMiniPrev.setOnClickListener { mediaController?.seekToPreviousMediaItem() }
        b.btnMiniNext.setOnClickListener { mediaController?.seekToNextMediaItem() }
        b.miniProgress.onSeekListener = { f -> seekToFraction(f) }

        // Now Playing controls
        b.btnNowBack.setOnClickListener { setNowPlayingOpen(false) }
        b.btnNowMore.setOnClickListener { currentSong?.let { openSongOptions(it) } }
        b.btnNowFavorite.setOnClickListener { currentSong?.let { toggleFavorite(it) } }
        b.btnNowQueue.setOnClickListener { openQueueSheet() }
        b.btnNowFx.setOnClickListener { openAudioStudio() }
        b.btnNowLyrics.setOnClickListener { openLyricsSheet() }
        b.btnNowTimer.setOnClickListener { openSleepTimerSheet() }
        b.btnNowTheme.setOnClickListener { cycleTheme() }

        b.btnNowPlay.setOnClickListener { togglePlayPause() }
        b.btnNowPrev.setOnClickListener { mediaController?.seekToPreviousMediaItem() }
        b.btnNowNext.setOnClickListener { mediaController?.seekToNextMediaItem() }
        b.btnNowShuffle.setOnClickListener { toggleShuffle() }
        b.btnNowRepeat.setOnClickListener { cycleRepeat() }

        b.nowVisualizer.onSeekListener = { f -> seekToFraction(f) }
    }

    private fun cycleTheme() {
        val next = when (AuraApp.instance.prefs.theme) {
            AppTheme.GLASS_FROST -> AppTheme.MINT_NEO
            AppTheme.MINT_NEO -> AppTheme.ELECTRIC_VIOLET
            AppTheme.ELECTRIC_VIOLET -> AppTheme.GLASS_FROST
        }
        applyTheme(next, true)
        Toast.makeText(this, "Theme: ${next.displayName}", Toast.LENGTH_SHORT).show()
    }

    /**
     * Dynamically applies Glass Frost (Photo 1), Mint Neo (Photo 2), or Electric Violet (Photo 3)
     * across every view, button, shadow, halo, visualizer, and status bar icon instantly!
     */
    private fun applyTheme(theme: AppTheme, animate: Boolean) {
        AuraApp.instance.prefs.theme = theme
        palette = ThemePalettes.forTheme(theme)
        val p = palette
        val d = resources.displayMetrics.density

        // Status/Nav bar icon tint matching theme lightness
        val insetsCtrl = WindowInsetsControllerCompat(window, window.decorView)
        insetsCtrl.isAppearanceLightStatusBars = !p.statusBarLightIcons
        insetsCtrl.isAppearanceLightNavigationBars = !p.statusBarLightIcons

        b.ambientBackdrop.applyTheme(p)
        b.ambientBackdrop.setAnimationConfig(
            AuraApp.instance.prefs.liveBackgroundEffects,
            AuraApp.instance.prefs.performanceMode.frameDelayMs
        )
        b.albumHalo.applyTheme(p)
        b.albumHalo.setFrameDelay(AuraApp.instance.prefs.performanceMode.frameDelayMs)
        b.nowVisualizer.applyTheme(p)
        b.nowVisualizer.setFrameDelay(AuraApp.instance.prefs.performanceMode.frameDelayMs)
        b.miniProgress.applyTheme(p)

        // Drawer styling
        b.tvDrawerUser.text = AuraApp.instance.prefs.userName
        b.tvDrawerUser.setTextColor(p.textPrimary)
        b.tvDrawerBadge.setTextColor(p.textSecondary)
        b.tvDrawerThemeLabel.setTextColor(p.textSecondary)
        b.btnCloseDrawer.background = ThemePalettes.makeCircleButton(p.surfaceAlt, p.glassStroke, 1f, this, p.shadowDark, p.shadowLight)
        b.btnCloseDrawer.imageTintList = ColorStateList.valueOf(p.textPrimary)
        for (i in 0 until b.drawerItemsContainer.childCount) {
            val row = b.drawerItemsContainer.getChildAt(i) as? LinearLayout ?: continue
            for (j in 0 until row.childCount) {
                val child = row.getChildAt(j)
                if (child.tag == "drawer_icon" && child is ImageView) {
                    child.background = ThemePalettes.makeCircleButton(p.surfaceAlt, p.glassStroke, 1f, this, p.shadowDark, p.shadowLight)
                    child.imageTintList = ColorStateList.valueOf(p.textPrimary)
                } else if (child.tag == "drawer_label" && child is TextView) {
                    child.setTextColor(p.textPrimary)
                }
            }
        }

        // Theme dots in drawer
        b.dotThemeFrost.background = ThemePalettes.makeCircleButton(Color.parseColor("#9B93F0"), Color.WHITE, if (theme == AppTheme.GLASS_FROST) 3f else 1f, this)
        b.dotThemeMint.background = ThemePalettes.makeCircleButton(Color.parseColor("#8CE3BA"), Color.WHITE, if (theme == AppTheme.MINT_NEO) 3f else 1f, this)
        b.dotThemeViolet.background = ThemePalettes.makeCircleButton(Color.parseColor("#6A42F4"), Color.WHITE, if (theme == AppTheme.ELECTRIC_VIOLET) 3f else 1f, this)

        // Top Bar Buttons
        val topBtnBg = { ThemePalettes.makeCircleButton(p.surfaceAlt, p.glassStroke, 1f, this, p.shadowDark, p.shadowLight) }
        b.btnOpenDrawer.background = topBtnBg()
        b.btnOpenDrawer.imageTintList = ColorStateList.valueOf(p.textPrimary)
        b.btnSearchToggle.background = topBtnBg()
        b.btnSearchToggle.imageTintList = ColorStateList.valueOf(p.textPrimary)
        b.btnNowBack.background = topBtnBg()
        b.btnNowBack.imageTintList = ColorStateList.valueOf(p.textPrimary)
        b.btnNowMore.background = topBtnBg()
        b.btnNowMore.imageTintList = ColorStateList.valueOf(p.textPrimary)

        // Library Text & Search Bar
        b.tvLibraryTitle.setTextColor(p.textPrimary)
        b.tvCollectionsHeader.setTextColor(p.textPrimary)
        b.btnRescanLib.setTextColor(p.textSecondary)
        b.tvSongsHeader.setTextColor(p.textPrimary)
        b.tvSongCount.setTextColor(p.textSecondary)
        b.btnSortSongs.setTextColor(p.chipInactiveText)
        b.btnSortSongs.background = ThemePalettes.makeRoundedSurface(p, 14f, this, p.chipInactiveBg, true)

        b.searchBarContainer.background = ThemePalettes.makeRoundedSurface(p, 22f, this, p.surfaceAlt, true)
        b.etSearch.setTextColor(p.textPrimary)
        b.etSearch.setHintTextColor(p.textSecondary)
        b.ivSearchIcon.imageTintList = ColorStateList.valueOf(p.textSecondary)
        b.btnSearchClear.imageTintList = ColorStateList.valueOf(p.textSecondary)

        b.permissionBanner.background = ThemePalettes.makeRoundedSurface(p, 18f, this, p.surfaceAlt, true)
        b.tvPermissionMsg.setTextColor(p.textPrimary)
        b.btnGrantPermission.background = ThemePalettes.makeRoundedSurface(p, 14f, this, p.accent, false)

        // Theme quick chips
        styleChip(b.chipThemeFrost, theme == AppTheme.GLASS_FROST)
        styleChip(b.chipThemeMint, theme == AppTheme.MINT_NEO)
        styleChip(b.chipThemeViolet, theme == AppTheme.ELECTRIC_VIOLET)
        styleChip(b.chipQuickFx, false)

        // Mini-Player Sheet
        b.miniPlayer.background = ThemePalettes.makeGlassCard(p, 26f, this, fillAlphaOverride = if (p.isGlassMode) 96 else null)
        b.tvMiniLyricsHint.setTextColor(p.textSecondary)
        b.tvMiniTitle.setTextColor(p.textPrimary)
        b.tvMiniArtist.setTextColor(p.textSecondary)
        val miniCorner = if (p.isCircularArt) 22f * d else 12f * d
        b.ivMiniArt.shapeAppearanceModel = ShapeAppearanceModel.builder()
            .setAllCorners(CornerFamily.ROUNDED, miniCorner).build()

        b.btnMiniPrev.background = ThemePalettes.makeCircleButton(p.controlBg, p.glassStroke, 1f, this, p.shadowDark)
        b.btnMiniPrev.imageTintList = ColorStateList.valueOf(p.controlIcon)
        b.btnMiniNext.background = ThemePalettes.makeCircleButton(p.controlBg, p.glassStroke, 1f, this, p.shadowDark)
        b.btnMiniNext.imageTintList = ColorStateList.valueOf(p.controlIcon)
        b.btnMiniPlay.background = ThemePalettes.makeCircleButton(p.accent, Color.WHITE, 1.5f, this, p.accentGlow)
        b.btnMiniPlay.imageTintList = ColorStateList.valueOf(Color.WHITE)

        // Now Playing Screen
        b.tvNowHeader.setTextColor(p.textPrimary)
        b.tvNowBadge.setTextColor(p.accent)
        b.tvNowTitle.setTextColor(p.textPrimary)
        b.tvNowArtist.setTextColor(p.textSecondary)
        b.tvTimeCurrent.setTextColor(p.textSecondary)
        b.tvTimeTotal.setTextColor(p.textSecondary)

        val nowArtCorner = if (p.isCircularArt) 120f * d else 30f * d
        b.ivNowArt.shapeAppearanceModel = ShapeAppearanceModel.builder()
            .setAllCorners(CornerFamily.ROUNDED, nowArtCorner).build()

        val smallNowBtns = listOf(b.btnNowQueue, b.btnNowFx, b.btnNowLyrics, b.btnNowTimer, b.btnNowTheme)
        smallNowBtns.forEach {
            it.background = ThemePalettes.makeCircleButton(p.surfaceAlt, p.glassStroke, 1f, this, p.shadowDark, p.shadowLight)
            it.imageTintList = ColorStateList.valueOf(p.textPrimary)
        }

        b.btnNowPrev.background = ThemePalettes.makeCircleButton(p.controlBg, p.glassStroke, 1f, this, p.shadowDark, p.shadowLight)
        b.btnNowPrev.imageTintList = ColorStateList.valueOf(p.controlIcon)
        b.btnNowNext.background = ThemePalettes.makeCircleButton(p.controlBg, p.glassStroke, 1f, this, p.shadowDark, p.shadowLight)
        b.btnNowNext.imageTintList = ColorStateList.valueOf(p.controlIcon)
        b.btnNowPlay.background = ThemePalettes.makeCircleButton(p.accent, Color.WHITE, 2f, this, p.accentGlow, p.shadowLight)
        b.btnNowPlay.imageTintList = ColorStateList.valueOf(Color.WHITE)

        refreshTransportIcons()
        refreshSpatialChips()
        updateFavoriteUi()
        updateNowPlayingBadge()

        collectionAdapter.applyTheme(p)
        songAdapter.applyTheme(p)

        if (isNowPlayingOpen) {
            b.nowPlayingScreen.background = ThemePalettes.makeGradientBg(p)
        } else {
            b.nowPlayingScreen.background = null
        }

        if (animate) {
            b.mainCard.animate().alpha(0.88f).setDuration(90).withEndAction {
                b.mainCard.animate().alpha(1f).setDuration(180).start()
            }.start()
        }
    }

    private fun styleChip(tv: TextView, active: Boolean) {
        tv.setTextColor(if (active) palette.chipActiveText else palette.chipInactiveText)
        tv.background = ThemePalettes.makeRoundedSurface(
            palette, 16f, this,
            if (active) palette.chipActiveBg else palette.chipInactiveBg,
            stroke = true
        )
    }

    private fun refreshSpatialChips() {
        for ((mode, tv) in spatialChipViews) {
            styleChip(tv, mode == audioSettings.spatialMode)
        }
        b.albumHalo.setSpatialMode(audioSettings.spatialMode)
        b.nowVisualizer.setSpatialMode(audioSettings.spatialMode)
    }

    private fun updateNowPlayingBadge() {
        val nr = if (audioSettings.noiseReduction.id == "off") "NR OFF" else "NR ${audioSettings.noiseReduction.label.uppercase()}"
        val anc = if (audioSettings.ancEnabled) " • ANC" else ""
        b.tvNowBadge.text = "${audioSettings.spatialMode.label} • DOLBY ${audioSettings.dolbyMode.label.uppercase()} • $nr$anc"
    }

    /**
     * Smooth 3D Tilted Side Drawer animation matching Photos 2 & 3!
     */
    private fun setDrawerOpen(open: Boolean) {
        if (isDrawerOpen == open) return
        isDrawerOpen = open
        val d = resources.displayMetrics.density
        b.mainCard.cameraDistance = 6000f * d

        if (open) {
            b.drawerPanel.visibility = View.VISIBLE
            b.drawerPanel.alpha = 0f
            b.drawerPanel.animate().alpha(1f).setDuration(260).start()
            b.mainCard.background = ThemePalettes.makeRoundedSurface(palette, 32f, this, palette.bgMid, true)
            b.mainCard.animate()
                .translationX(resources.displayMetrics.widthPixels * 0.62f)
                .scaleX(0.78f)
                .scaleY(0.78f)
                .rotationY(-14f)
                .setInterpolator(DecelerateInterpolator())
                .setDuration(300)
                .start()
            b.mainCard.elevation = 20f * d
        } else {
            b.drawerPanel.animate().alpha(0f).setDuration(200).withEndAction {
                if (!isDrawerOpen) b.drawerPanel.visibility = View.INVISIBLE
            }.start()
            b.mainCard.animate()
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .rotationY(0f)
                .setInterpolator(DecelerateInterpolator())
                .setDuration(260)
                .withEndAction {
                    if (!isDrawerOpen) b.mainCard.background = null
                }
                .start()
            b.mainCard.elevation = 0f
        }
    }

    private fun setNowPlayingOpen(open: Boolean) {
        if (isNowPlayingOpen == open) return
        isNowPlayingOpen = open
        if (open) {
            if (isDrawerOpen) setDrawerOpen(false)
            b.nowPlayingScreen.background = ThemePalettes.makeGradientBg(palette)
            b.nowPlayingScreen.visibility = View.VISIBLE
            b.nowPlayingScreen.alpha = 0f
            b.nowPlayingScreen.translationY = 120f
            b.nowPlayingScreen.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(260)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            b.nowPlayingScreen.animate()
                .alpha(0f)
                .translationY(120f)
                .setDuration(220)
                .withEndAction {
                    b.nowPlayingScreen.visibility = View.GONE
                    b.nowPlayingScreen.background = null
                }
                .start()
        }
    }

    private fun handleDrawerSection(section: DrawerSection) {
        currentSection = section
        when (section) {
            DrawerSection.SONGS -> {
                displayedSongs = allSongs
                b.tvLibraryTitle.text = "Aura Music"
                b.tvSongsHeader.text = "All Tracks"
                refreshDisplayedList()
            }
            DrawerSection.FAVOURITES -> {
                val favs = AuraApp.instance.prefs.getFavorites()
                displayedSongs = allSongs.filter { favs.contains(it.id) }
                b.tvLibraryTitle.text = "Favourites"
                b.tvSongsHeader.text = "Loved Songs"
                refreshDisplayedList()
            }
            DrawerSection.RECENT -> {
                val map = allSongs.associateBy { it.id }
                displayedSongs = AuraApp.instance.prefs.getRecentHistory().mapNotNull { map[it] }
                b.tvLibraryTitle.text = "Recent History"
                b.tvSongsHeader.text = "Recently Played"
                refreshDisplayedList()
            }
            DrawerSection.ARTISTS -> showGroupPicker("Artists", allSongs.groupBy { it.artist })
            DrawerSection.ALBUMS -> showGroupPicker("Albums", allSongs.groupBy { it.album })
            DrawerSection.FOLDERS -> showGroupPicker("Folders", allSongs.groupBy { it.folderName })
            DrawerSection.PLAYLISTS -> showPlaylistsDialog()
            DrawerSection.AUDIO_FX -> openAudioStudio()
            DrawerSection.THEMES, DrawerSection.SETTINGS -> openSettingsSheet()
        }
    }

    private fun showGroupPicker(title: String, groups: Map<String, List<Song>>) {
        if (groups.isEmpty()) {
            Toast.makeText(this, "No $title found", Toast.LENGTH_SHORT).show()
            return
        }
        val keys = groups.keys.sorted()
        val labels = keys.map { "$it (${groups[it]?.size ?: 0})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels) { _, idx ->
                val name = keys[idx]
                displayedSongs = groups[name] ?: emptyList()
                b.tvLibraryTitle.text = name
                b.tvSongsHeader.text = name
                refreshDisplayedList()
            }
            .show()
    }

    private fun showPlaylistsDialog() {
        val playlists = AuraApp.instance.prefs.getPlaylists()
        val labels = (playlists.map { "${it.name} (${it.songIds.size} tracks)" } + "+ Create New Playlist").toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Playlists")
            .setItems(labels) { _, idx ->
                if (idx == playlists.size) {
                    val edit = android.widget.EditText(this).apply { hint = "Playlist name…" }
                    AlertDialog.Builder(this)
                        .setTitle("New Playlist")
                        .setView(edit)
                        .setPositiveButton("Create") { _, _ ->
                            val n = edit.text.toString().trim()
                            if (n.isNotEmpty()) {
                                playlists.add(Playlist(UUID.randomUUID().toString(), n))
                                AuraApp.instance.prefs.savePlaylists(playlists)
                                Toast.makeText(this, "Created '$n'", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                } else {
                    val p = playlists[idx]
                    val map = allSongs.associateBy { it.id }
                    displayedSongs = p.songIds.mapNotNull { map[it] }
                    b.tvLibraryTitle.text = p.name
                    b.tvSongsHeader.text = p.name
                    refreshDisplayedList()
                }
            }
            .show()
    }

    private fun showSortDialog() {
        val orders = SortOrder.values()
        AlertDialog.Builder(this)
            .setTitle("Sort Songs By")
            .setItems(orders.map { it.label }.toTypedArray()) { _, idx ->
                AuraApp.instance.prefs.sortOrder = orders[idx]
                loadLibrary()
            }
            .show()
    }

    private fun filterSongs(query: String) {
        val q = query.trim().lowercase()
        displayedSongs = if (q.isEmpty()) {
            allSongs
        } else {
            allSongs.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
        refreshDisplayedList()
    }

    private fun refreshDisplayedList() {
        b.tvSongCount.text = "${displayedSongs.size} tracks"
        songAdapter.submitList(displayedSongs.toList())
        songAdapter.updateFavorites(AuraApp.instance.prefs.getFavorites())
    }

    private fun loadLibrary() {
        lifecycleScope.launch {
            val loaded = repo.loadAllSongs(AuraApp.instance.prefs.sortOrder)
            allSongs = loaded
            displayedSongs = loaded
            refreshDisplayedList()
            collectionAdapter.submitList(repo.buildCollections(loaded))
            if (currentSong == null && loaded.isNotEmpty()) {
                val lastId = AuraApp.instance.prefs.lastSongId
                val initial = loaded.firstOrNull { it.id == lastId } ?: loaded.first()
                updateCurrentSongUi(initial)
            }
        }
    }

    private fun updatePermissionBanner() {
        val needed = neededAudioPermission()
        val granted = ContextCompat.checkSelfPermission(this, needed) == PackageManager.PERMISSION_GRANTED
        b.permissionBanner.visibility = if (granted) View.GONE else View.VISIBLE
    }

    private fun neededAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun requestAudioPermissions() {
        val perms = mutableListOf(neededAudioPermission())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        audioPermLauncher.launch(perms.toTypedArray())
    }

    private fun connectMediaService() {
        val token = SessionToken(this, ComponentName(this, MusicPlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture?.addListener({
            try {
                val ctrl = controllerFuture?.get() ?: return@addListener
                mediaController = ctrl
                ctrl.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        refreshPlayButtons(isPlaying)
                        b.albumHalo.setPlaying(isPlaying)
                        songAdapter.updatePlayback(currentSong?.id ?: -1L, isPlaying)
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val id = mediaItem?.mediaId?.toLongOrNull() ?: return
                        val match = activeQueue.firstOrNull { it.id == id }
                            ?: allSongs.firstOrNull { it.id == id }
                        if (match != null) updateCurrentSongUi(match)
                    }

                    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                        refreshTransportIcons()
                    }

                    override fun onRepeatModeChanged(repeatMode: Int) {
                        refreshTransportIcons()
                    }
                })
                refreshPlayButtons(ctrl.isPlaying)
                refreshTransportIcons()
            } catch (_: Throwable) {
                // Safe fallback
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun playSongFromList(song: Song, list: List<Song>) {
        val ctrl = mediaController
        if (ctrl == null) {
            connectMediaService()
            Toast.makeText(this, "Audio engine warming up… tap again", Toast.LENGTH_SHORT).show()
            return
        }
        val queue = list.ifEmpty { listOf(song) }
        activeQueue = queue
        val items = queue.map { s ->
            MediaItem.Builder()
                .setMediaId(s.id.toString())
                .setUri(s.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(s.title)
                        .setArtist(s.artist)
                        .setAlbumTitle(s.album)
                        .build()
                )
                .build()
        }
        val startIndex = queue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        ctrl.setMediaItems(items, startIndex, 0L)
        ctrl.prepare()
        ctrl.play()
        MusicPlaybackService.activeInstance?.applyAudioSettings(audioSettings)
        updateCurrentSongUi(song)
        refreshPlayButtons(true)
        b.albumHalo.setPlaying(true)
    }

    private fun handleExternalAudioIntent(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (intent.action != Intent.ACTION_VIEW) return
        val externalSong = Song(
            id = data.toString().hashCode().toLong(),
            title = data.lastPathSegment?.substringAfterLast('/') ?: "Audio Track",
            artist = "External File",
            album = "Opened",
            durationMs = 0L,
            uriString = data.toString()
        )
        lifecycleScope.launch {
            kotlinx.coroutines.delay(350)
            playSongFromList(externalSong, listOf(externalSong))
            setNowPlayingOpen(true)
        }
    }

    private fun togglePlayPause() {
        val ctrl = mediaController
        if (ctrl == null) {
            currentSong?.let { playSongFromList(it, displayedSongs.ifEmpty { allSongs }) }
            return
        }
        if (ctrl.mediaItemCount == 0 && allSongs.isNotEmpty()) {
            playSongFromList(currentSong ?: allSongs.first(), displayedSongs.ifEmpty { allSongs })
            return
        }
        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
    }

    private fun toggleShuffle() {
        val ctrl = mediaController ?: return
        val next = !ctrl.shuffleModeEnabled
        ctrl.shuffleModeEnabled = next
        AuraApp.instance.prefs.shuffleEnabled = next
        refreshTransportIcons()
        Toast.makeText(this, if (next) "Shuffle On" else "Shuffle Off", Toast.LENGTH_SHORT).show()
    }

    private fun cycleRepeat() {
        val ctrl = mediaController ?: return
        val next = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        ctrl.repeatMode = next
        AuraApp.instance.prefs.repeatMode = when (next) {
            Player.REPEAT_MODE_ALL -> 1
            Player.REPEAT_MODE_ONE -> 2
            else -> 0
        }
        refreshTransportIcons()
        val label = when (next) {
            Player.REPEAT_MODE_ALL -> "Repeat All"
            Player.REPEAT_MODE_ONE -> "Repeat One"
            else -> "Repeat Off"
        }
        Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
    }

    private fun refreshPlayButtons(playing: Boolean) {
        val res = if (playing) R.drawable.ic_pause else R.drawable.ic_play
        b.btnMiniPlay.setImageResource(res)
        b.btnNowPlay.setImageResource(res)
    }

    private fun refreshTransportIcons() {
        val shuffle = mediaController?.shuffleModeEnabled ?: AuraApp.instance.prefs.shuffleEnabled
        val repeat = mediaController?.repeatMode ?: when (AuraApp.instance.prefs.repeatMode) {
            1 -> Player.REPEAT_MODE_ALL; 2 -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF
        }
        b.btnNowShuffle.background = ThemePalettes.makeCircleButton(
            if (shuffle) palette.accent else palette.surfaceAlt, palette.glassStroke, 1f, this, palette.shadowDark
        )
        b.btnNowShuffle.imageTintList = ColorStateList.valueOf(if (shuffle) Color.WHITE else palette.textPrimary)

        b.btnNowRepeat.setImageResource(if (repeat == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat)
        val repOn = repeat != Player.REPEAT_MODE_OFF
        b.btnNowRepeat.background = ThemePalettes.makeCircleButton(
            if (repOn) palette.accent else palette.surfaceAlt, palette.glassStroke, 1f, this, palette.shadowDark
        )
        b.btnNowRepeat.imageTintList = ColorStateList.valueOf(if (repOn) Color.WHITE else palette.textPrimary)
    }

    private fun updateCurrentSongUi(song: Song) {
        currentSong = song
        b.tvMiniTitle.text = song.title
        b.tvMiniArtist.text = song.artist
        b.tvNowTitle.text = song.title
        b.tvNowArtist.text = "${song.artist} • ${song.album}"
        AlbumArtLoader.loadInto(b.ivMiniArt, song, 144)
        AlbumArtLoader.loadInto(b.ivNowArt, song, 600)
        songAdapter.updatePlayback(song.id, mediaController?.isPlaying == true)
        updateFavoriteUi()
    }

    private fun toggleFavorite(song: Song) {
        val added = AuraApp.instance.prefs.toggleFavorite(song.id)
        songAdapter.updateFavorites(AuraApp.instance.prefs.getFavorites())
        collectionAdapter.submitList(repo.buildCollections(allSongs))
        updateFavoriteUi()
        Toast.makeText(this, if (added) "Added to Favourites" else "Removed from Favourites", Toast.LENGTH_SHORT).show()
    }

    private fun updateFavoriteUi() {
        val fav = currentSong?.let { AuraApp.instance.prefs.getFavorites().contains(it.id) } ?: false
        b.btnNowFavorite.background = ThemePalettes.makeCircleButton(
            if (fav) palette.accent else palette.surfaceAlt,
            Color.WHITE, 1.4f, this, palette.shadowDark
        )
        b.btnNowFavorite.setImageResource(if (fav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline)
        b.btnNowFavorite.imageTintList = ColorStateList.valueOf(if (fav) Color.WHITE else palette.accent)
    }

    private fun seekToFraction(fraction: Float) {
        val ctrl = mediaController ?: return
        val dur = ctrl.duration
        if (dur > 0L) {
            ctrl.seekTo((dur * fraction.coerceIn(0f, 1f)).toLong())
        }
    }

    private fun updateProgressUi() {
        val ctrl = mediaController ?: return
        val dur = ctrl.duration.coerceAtLeast(1L)
        val pos = ctrl.currentPosition.coerceIn(0L, dur)
        val frac = pos.toFloat() / dur.toFloat()
        b.miniProgress.setProgressFraction(frac)
        b.nowVisualizer.setPlaybackState(ctrl.isPlaying, frac)
        b.tvTimeCurrent.text = SongAdapter.formatTime(pos)
        b.tvTimeTotal.text = SongAdapter.formatTime(ctrl.duration.coerceAtLeast(0L))
        if (ctrl.isPlaying) {
            AuraApp.instance.prefs.lastPositionMs = pos
        }
    }

    private fun applySettingsAndPersist(next: AudioSettings): String {
        audioSettings = next
        AuraApp.instance.prefs.saveAudioSettings(next)
        val svc = MusicPlaybackService.activeInstance
        val status = svc?.applyAudioSettings(next) ?: "Ready"
        lastAncStatus = status
        updateNowPlayingBadge()
        refreshSpatialChips()
        return status
    }

    private fun openAudioStudio() {
        AudioStudioSheet.show(
            context = this,
            palette = palette,
            initial = audioSettings,
            ancStatusText = lastAncStatus,
            onRequestMicPermission = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            onChanged = { updated -> applySettingsAndPersist(updated) }
        )
    }

    private fun openLyricsSheet() {
        val song = currentSong ?: return
        lifecycleScope.launch {
            val lines = repo.loadLyricsForSong(song)
            SecondarySheets.showLyrics(
                context = this@MainActivity,
                palette = palette,
                song = song,
                lines = lines,
                currentPosMs = mediaController?.currentPosition ?: 0L,
                onSaveLyrics = { raw ->
                    AuraApp.instance.prefs.saveCustomLyrics(song.id, raw)
                    Toast.makeText(this@MainActivity, "Lyrics saved!", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    private fun openQueueSheet() {
        val queue = activeQueue.ifEmpty { displayedSongs.ifEmpty { allSongs } }
        SecondarySheets.showQueue(
            context = this,
            palette = palette,
            queue = queue,
            activeSongId = currentSong?.id ?: -1L,
            onJump = { idx ->
                val target = queue.getOrNull(idx) ?: return@showQueue
                playSongFromList(target, queue)
            }
        )
    }

    private fun openSleepTimerSheet() {
        val svc = MusicPlaybackService.activeInstance
        SecondarySheets.showSleepTimer(
            context = this,
            palette = palette,
            remainingMs = svc?.getSleepRemainingMs() ?: 0L,
            endOfTrack = svc?.sleepAfterTrack == true,
            onPickMinutes = { mins ->
                svc?.setSleepTimerMinutes(mins)
                val msg = if (mins > 0) "Sleep timer set for $mins min" else "Sleep timer cancelled"
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            },
            onEndOfTrack = {
                svc?.setSleepEndOfTrack(true)
                Toast.makeText(this, "Will pause after current song", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun openSettingsSheet() {
        SecondarySheets.showThemeAndSettings(
            context = this,
            palette = palette,
            onSelectTheme = { applyTheme(it, true) },
            onPerfChanged = { pm ->
                AuraApp.instance.prefs.performanceMode = pm
                b.ambientBackdrop.setAnimationConfig(AuraApp.instance.prefs.liveBackgroundEffects, pm.frameDelayMs)
                b.albumHalo.setFrameDelay(pm.frameDelayMs)
                b.nowVisualizer.setFrameDelay(pm.frameDelayMs)
                Toast.makeText(this, "Performance: ${pm.label}", Toast.LENGTH_SHORT).show()
            },
            onLiveBgToggled = { enabled ->
                AuraApp.instance.prefs.liveBackgroundEffects = enabled
                b.ambientBackdrop.setAnimationConfig(enabled, AuraApp.instance.prefs.performanceMode.frameDelayMs)
            },
            onShowDemoToggled = { show ->
                AuraApp.instance.prefs.showDemoTracks = show
                loadLibrary()
            },
            onRescan = { loadLibrary() }
        )
    }

    private fun openSongOptions(song: Song) {
        val isFav = AuraApp.instance.prefs.getFavorites().contains(song.id)
        SecondarySheets.showSongOptions(
            context = this,
            palette = palette,
            song = song,
            isFav = isFav,
            onToggleFav = { toggleFavorite(song) },
            onAddToPlaylist = { pl ->
                val list = AuraApp.instance.prefs.getPlaylists()
                val target = list.firstOrNull { it.id == pl.id }
                if (target != null && !target.songIds.contains(song.id)) {
                    target.songIds.add(song.id)
                    AuraApp.instance.prefs.savePlaylists(list)
                }
                Toast.makeText(this, "Added to ${pl.name}", Toast.LENGTH_SHORT).show()
            },
            onCreatePlaylistWithSong = { name ->
                val list = AuraApp.instance.prefs.getPlaylists()
                list.add(Playlist(UUID.randomUUID().toString(), name, mutableListOf(song.id)))
                AuraApp.instance.prefs.savePlaylists(list)
                Toast.makeText(this, "Created '$name' & added song", Toast.LENGTH_SHORT).show()
            },
            onShare = {
                try {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = if (song.isDemo) "text/plain" else "audio/*"
                        if (song.isDemo) {
                            putExtra(Intent.EXTRA_TEXT, "Listening to ${song.title} by ${song.artist} on Aura Music 9D")
                        } else {
                            putExtra(Intent.EXTRA_STREAM, song.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    }
                    startActivity(Intent.createChooser(share, "Share ${song.title}"))
                } catch (_: Throwable) {
                    Toast.makeText(this, "Unable to share this track", Toast.LENGTH_SHORT).show()
                }
            },
            onShowInfo = {
                val kb = song.sizeBytes / 1024L
                AlertDialog.Builder(this)
                    .setTitle(song.title)
                    .setMessage(
                        "Artist: ${song.artist}\n" +
                            "Album: ${song.album}\n" +
                            "Duration: ${SongAdapter.formatTime(song.durationMs)}\n" +
                            "Folder: ${song.folderName}\n" +
                            "Size: ${if (kb > 1024) String.format("%.1f MB", kb / 1024f) else "$kb KB"}\n" +
                            "Engine: PCM 16-bit • ${audioSettings.spatialMode.title}"
                    )
                    .setPositiveButton("OK", null)
                    .show()
            }
        )
    }

    private fun handleBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    isDrawerOpen -> setDrawerOpen(false)
                    isNowPlayingOpen -> setNowPlayingOpen(false)
                    b.searchBarContainer.visibility == View.VISIBLE -> {
                        b.etSearch.setText("")
                        b.searchBarContainer.visibility = View.GONE
                    }
                    else -> moveTaskToBack(true) // Keep music playing seamlessly in background!
                }
            }
        })
    }

    override fun onStart() {
        super.onStart()
        uiHandler.post(progressTicker)
    }

    override fun onStop() {
        uiHandler.removeCallbacks(progressTicker)
        super.onStop()
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
        super.onDestroy()
    }
}
