package com.lagradost.cloudstream3.ui.search

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.core.view.isVisible
import androidx.palette.graphics.Palette
import androidx.preference.PreferenceManager
import com.lagradost.cloudstream3.AnimeSearchResponse
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.LiveSearchResponse
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.SearchQuality
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.isMovieType
import com.lagradost.cloudstream3.syncproviders.SyncAPI
import com.lagradost.cloudstream3.ui.settings.Globals.TV
import com.lagradost.cloudstream3.ui.settings.Globals.isLayout
import com.lagradost.cloudstream3.utils.AppContextUtils.getNameFull
import com.lagradost.cloudstream3.utils.AppContextUtils.getShortSeasonText
import com.lagradost.cloudstream3.utils.AppContextUtils.isLowRamDevice
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.DataStoreHelper.fixVisual
import com.lagradost.cloudstream3.utils.ImageLoader.loadImage
import com.lagradost.cloudstream3.utils.SubtitleHelper
import com.lagradost.cloudstream3.utils.UIHelper.colorFromAttribute
import com.lagradost.cloudstream3.utils.getImageFromDrawable

object SearchResultBuilder {
    private const val TV_FOCUS_SCALE = 1.05f
    private const val TV_FOCUS_DURATION_MS = 140L
    private val tvFocusInterpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)

    private val showCache: MutableMap<String, Boolean> = mutableMapOf()
    private var showSubCached: Boolean = false
    private var showDubCached: Boolean = false
    private var showTitleCached: Boolean = false
    private var showEpisodeTextCached: Boolean = false
    private var showHdCached: Boolean = false
    private var showRatingViewCached: Boolean = false
    private var cachedDubTintColor: Int = 0
    private var cachedDubTintList: ColorStateList? = null
    private var cachedDubbedText: String? = null
    private var cachedSubbedText: String? = null
    private var cachedEpisodeFormat: String? = null

    fun resetTvFocusScale(view: View) {
        view.animate().cancel()
        if (view.scaleX != 1f) view.scaleX = 1f
        if (view.scaleY != 1f) view.scaleY = 1f
        if (view.translationZ != 0f) view.translationZ = 0f
    }

    private class CardViewRefs(itemView: View) {
        val cardView: ImageView = itemView.findViewById(R.id.imageView)
        val cardText: TextView? = itemView.findViewById(R.id.imageText)
        val textIsDub: TextView? = itemView.findViewById(R.id.text_is_dub)
        val textIsSub: TextView? = itemView.findViewById(R.id.text_is_sub)
        val textFlag: TextView? = itemView.findViewById(R.id.text_flag)
        val rating: TextView? = itemView.findViewById(R.id.text_rating)
        val textQuality: TextView? = itemView.findViewById(R.id.text_quality)
        val shadow: View? = itemView.findViewById(R.id.title_shadow)
        val bg: CardView = itemView.findViewById(R.id.background_card)
        val bar: ProgressBar? = itemView.findViewById(R.id.watchProgress)
        val playImg: ImageView? = itemView.findViewById(R.id.search_item_download_play)
        val episodeText: TextView? = itemView.findViewById(R.id.episode_text)
        var tvConfigured: Boolean = false
        var boundCallback: ((SearchClickCallback) -> Unit)? = null
        var boundCard: SearchResponse? = null
        var boundPosition: Int = 0
        var dubBgRes: Int = 0
        var subBgRes: Int = 0
        var ratingBgRes: Int = 0
    }

    fun updateCache(context: Context?) {
        if (context == null) return
        val settingsManager = PreferenceManager.getDefaultSharedPreferences(context)

        for (k in context.resources.getStringArray(R.array.poster_ui_options_values)) {
            showCache[k] = settingsManager.getBoolean(k, showCache[k] ?: true)
        }
        showSubCached = showCache[context.getString(R.string.show_sub_key)] ?: false
        showDubCached = showCache[context.getString(R.string.show_dub_key)] ?: false
        showTitleCached = showCache[context.getString(R.string.show_title_key)] ?: false
        showEpisodeTextCached = showCache[context.getString(R.string.show_episode_text_key)] ?: false
        showHdCached = showCache[context.getString(R.string.show_hd_key)] ?: false
        showRatingViewCached = showCache[context.getString(R.string.show_rating_key)] ?: false
        cachedDubbedText = context.getString(R.string.app_dubbed_text)
        cachedSubbedText = context.getString(R.string.app_subbed_text)
        cachedEpisodeFormat = context.getString(R.string.app_dub_sub_episode_text_format)
    }

    @SuppressLint("StringFormatInvalid")
    fun bind(
        clickCallback: (SearchClickCallback) -> Unit,
        card: SearchResponse,
        position: Int,
        itemView: View,
        nextFocusUp: Int? = null,
        nextFocusDown: Int? = null,
        colorCallback: ((Palette) -> Unit)? = null
    ) {
        val refs = (itemView.getTag(R.id.background_card) as? CardViewRefs)
            ?: CardViewRefs(itemView).also { itemView.setTag(R.id.background_card, it) }

        val cardView = refs.cardView
        val cardText = refs.cardText
        val textIsDub = refs.textIsDub
        val textIsSub = refs.textIsSub
        val textFlag = refs.textFlag
        val rating = refs.rating
        val textQuality = refs.textQuality
        val shadow = refs.shadow
        val bg = refs.bg
        val bar = refs.bar
        val playImg = refs.playImg
        val episodeText = refs.episodeText

        // On TV, eliminate 10dp dynamic CardView drop shadows & ripple overdraw, and attach listeners once per ViewHolder.
        if (!refs.tvConfigured) {
            refs.tvConfigured = true
            bg.isFocusable = false
            bg.isFocusableInTouchMode = false
            val onClick = View.OnClickListener { view ->
                val boundCard = refs.boundCard ?: return@OnClickListener
                refs.boundCallback?.invoke(
                    SearchClickCallback(
                        if (boundCard is DataStoreHelper.ResumeWatchingResult) SEARCH_ACTION_PLAY_FILE else SEARCH_ACTION_LOAD,
                        view,
                        refs.boundPosition,
                        boundCard
                    )
                )
            }
            val onLongClick = View.OnLongClickListener { view ->
                val boundCard = refs.boundCard ?: return@OnLongClickListener true
                refs.boundCallback?.invoke(
                    SearchClickCallback(
                        SEARCH_ACTION_SHOW_METADATA,
                        view,
                        refs.boundPosition,
                        boundCard
                    )
                )
                true
            }
            if (isLayout(TV)) {
                bg.cardElevation = 0f
                bg.elevation = 0f
                cardView.foreground = null
                itemView.isFocusableInTouchMode = true
                itemView.isFocusable = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    // Transparent shadow colors let translationZ raise the focused card above
                    // neighbors during 1.05x scale without triggering GPU shadow rendering.
                    itemView.outlineAmbientShadowColor = Color.TRANSPARENT
                    itemView.outlineSpotShadowColor = Color.TRANSPARENT
                }
            } else {
                bg.setOnClickListener(onClick)
                bg.setOnLongClickListener(onLongClick)
            }
            itemView.setOnClickListener(onClick)
            itemView.setOnLongClickListener(onLongClick)
            itemView.setOnFocusChangeListener { view, hasFocus ->
                if (isLayout(TV)) {
                    view.animate().cancel()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        view.translationZ = if (hasFocus) 1f else 0f
                    }
                    val targetScale = if (hasFocus) TV_FOCUS_SCALE else 1.0f
                    view.animate()
                        .scaleX(targetScale)
                        .scaleY(targetScale)
                        .setDuration(TV_FOCUS_DURATION_MS)
                        .setInterpolator(tvFocusInterpolator)
                        .start()
                }
                if (hasFocus) {
                    val boundCard = refs.boundCard ?: return@setOnFocusChangeListener
                    refs.boundCallback?.invoke(
                        SearchClickCallback(
                            SEARCH_ACTION_FOCUSED,
                            view,
                            refs.boundPosition,
                            boundCard
                        )
                    )
                }
            }
        }

        refs.boundCallback = clickCallback
        refs.boundCard = card
        refs.boundPosition = position
        if (isLayout(TV) && !itemView.isFocused) {
            resetTvFocusScale(itemView)
        }

        // Do logic

        bar?.isVisible = false
        playImg?.isVisible = false
        textIsDub?.isVisible = false
        textIsSub?.isVisible = false
        textFlag?.isVisible = false
        rating?.isVisible = false
        episodeText?.isVisible = false

        val showSub = showSubCached
        val showDub = showDubCached
        val showTitle = showTitleCached
        val showEpisodeText = showEpisodeTextCached
        val showHd = showHdCached
        val showRatingView = showRatingViewCached
        if (card is SyncAPI.LibraryItem) {
            val ratingText = card.personalRating?.toStringNull(0.1, 10, 1)
            val showRating = !ratingText.isNullOrBlank()
            rating?.isVisible = showRating
            if (showRating) {
                rating?.text = ratingText
            }
        } else if (showRatingView) {
            val ratingText = card.score?.toStringNull(0.1, 10, 1)
            val showRating = !ratingText.isNullOrBlank()
            rating?.isVisible = showRating
            if (showRating) {
                rating?.text = ratingText
            }
        }

        shadow?.isVisible = showTitle

        when (card.quality) {
            SearchQuality.BlueRay -> R.string.quality_blueray
            SearchQuality.Cam -> R.string.quality_cam
            SearchQuality.CamRip -> R.string.quality_cam_rip
            SearchQuality.DVD -> R.string.quality_dvd
            SearchQuality.HD -> R.string.quality_hd
            SearchQuality.HQ -> R.string.quality_hq
            SearchQuality.HdCam -> R.string.quality_cam_hd
            SearchQuality.Telecine -> R.string.quality_tc
            SearchQuality.Telesync -> R.string.quality_ts
            SearchQuality.WorkPrint -> R.string.quality_workprint
            SearchQuality.SD -> R.string.quality_sd
            SearchQuality.FourK -> R.string.quality_4k
            SearchQuality.UHD -> R.string.quality_uhd
            SearchQuality.SDR -> R.string.quality_sdr
            SearchQuality.HDR -> R.string.quality_hdr
            SearchQuality.WebRip -> R.string.quality_webrip
            null -> null
        }?.let { textRes ->
            textQuality?.setText(textRes)
            textQuality?.isVisible = showHd
        } ?: run {
            textQuality?.isVisible = false
        }

        cardText?.text = card.name
        cardText?.isVisible = showTitle
        cardView.isVisible = true
        if (!card.posterUrl.isNullOrEmpty()) {
            cardView.loadImage(card.posterUrl, card.posterHeaders) {
                if (isLayout(TV)) {
                    // On 1-2 GB 32-bit TVs, 320x480 is still >1.3x supersampled over the 228x360px
                    // 1080p card size while 2.25x faster to decode and holding 2.25x more posters in cache.
                    if (itemView.context.isLowRamDevice()) {
                        size(320, 480)
                    } else {
                        size(480, 720)
                    }
                }
                error { getImageFromDrawable(itemView.context, R.drawable.default_cover) }
            }
        } else cardView.loadImage(R.drawable.default_cover)

        if (nextFocusUp != null) {
            itemView.nextFocusUpId = nextFocusUp
        }

        if (nextFocusDown != null) {
            itemView.nextFocusDownId = nextFocusDown
        }

        when (card) {
            is LiveSearchResponse -> {
                SubtitleHelper.getFlagFromIso(card.lang)?.let { flagEmoji ->
                    textFlag?.apply {
                        isVisible = true
                        text = flagEmoji
                    }
                }
            }

            is DataStoreHelper.ResumeWatchingResult -> {
                val pos = card.watchPos?.fixVisual()
                if (pos != null) {
                    bar?.max = (pos.duration / 1000).toInt()
                    bar?.progress = (pos.position / 1000).toInt()
                    bar?.visibility = View.VISIBLE
                }
                playImg?.visibility = View.VISIBLE
                if (card.type?.isMovieType() == false && showEpisodeText) {
                    episodeText?.context?.getShortSeasonText(card.episode, card.season)?.let {text->
                        episodeText.text = text
                        episodeText.isVisible = true
                    }
                }
            }

            is AnimeSearchResponse -> {
                val dubStatus = card.dubStatus
                if (!dubStatus.isNullOrEmpty()) {
                    if (dubStatus.contains(DubStatus.Dubbed)) {
                        textIsDub?.isVisible = showDub
                    }
                    if (dubStatus.contains(DubStatus.Subbed)) {
                        textIsSub?.isVisible = showSub
                    }
                }

                if (textIsDub != null && textIsDub.isVisible) {
                    val dubEpisodes = card.episodes[DubStatus.Dubbed]
                    val dubText = cachedDubbedText
                        ?: textIsDub.context.getString(R.string.app_dubbed_text).also { cachedDubbedText = it }
                    textIsDub.text = if (dubEpisodes != null && dubEpisodes > 0) {
                        val fmt = cachedEpisodeFormat
                            ?: textIsDub.context.getString(R.string.app_dub_sub_episode_text_format)
                                .also { cachedEpisodeFormat = it }
                        fmt.format(dubText, dubEpisodes)
                    } else {
                        dubText
                    }
                }

                if (textIsSub != null && textIsSub.isVisible) {
                    val subEpisodes = card.episodes[DubStatus.Subbed]
                    val subText = cachedSubbedText
                        ?: textIsSub.context.getString(R.string.app_subbed_text).also { cachedSubbedText = it }
                    textIsSub.text = if (subEpisodes != null && subEpisodes > 0) {
                        val fmt = cachedEpisodeFormat
                            ?: textIsSub.context.getString(R.string.app_dub_sub_episode_text_format)
                                .also { cachedEpisodeFormat = it }
                        fmt.format(subText, subEpisodes)
                    } else {
                        subText
                    }
                }
            }
        }

        // Zero-allocation rounded-corner assignment for the up to 3 stacked badges
        // (ordering matches XML: textIsDub -> textIsSub -> rating).
        val firstBox = when {
            textIsDub?.isVisible == true -> textIsDub
            textIsSub?.isVisible == true -> textIsSub
            rating?.isVisible == true -> rating
            else -> null
        }
        val lastBox = when {
            rating?.isVisible == true -> rating
            textIsSub?.isVisible == true -> textIsSub
            textIsDub?.isVisible == true -> textIsDub
            else -> null
        }
        if (firstBox != null && lastBox != null) {
            fun setBadgeBg(target: TextView, resId: Int) {
                when {
                    target === textIsDub && refs.dubBgRes != resId -> {
                        refs.dubBgRes = resId
                        target.setBackgroundResource(resId)
                    }
                    target === textIsSub && refs.subBgRes != resId -> {
                        refs.subBgRes = resId
                        target.setBackgroundResource(resId)
                    }
                    target === rating && refs.ratingBgRes != resId -> {
                        refs.ratingBgRes = resId
                        target.setBackgroundResource(resId)
                    }
                }
            }
            if (firstBox === lastBox) {
                setBadgeBg(firstBox, R.drawable.bg_color_both)
            } else {
                setBadgeBg(firstBox, R.drawable.bg_color_top)
                if (textIsSub?.isVisible == true && textIsSub !== firstBox && textIsSub !== lastBox) {
                    setBadgeBg(textIsSub, R.drawable.bg_color_center)
                }
                setBadgeBg(lastBox, R.drawable.bg_color_bottom)
            }
        }
        if (textIsDub != null && textIsDub.isVisible) {
            val color = textIsDub.context.colorFromAttribute(R.attr.textColor)
            val tintList = if (cachedDubTintList != null && cachedDubTintColor == color) {
                cachedDubTintList
            } else {
                ColorStateList.valueOf(color).also {
                    cachedDubTintColor = color
                    cachedDubTintList = it
                }
            }
            textIsDub.backgroundTintList = tintList
        }
    }
}
