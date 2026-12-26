package com.lagradost.cloudstream3.ui.home

import android.view.View
import androidx.viewpager2.widget.ViewPager2
import com.lagradost.cloudstream3.R

class HomeScrollTransformer : ViewPager2.PageTransformer {
    override fun transformPage(page: View, position: Float) {
        // Use GPU translationX on the preview image instead of page.setPadding(),
        // which forced a full measure/layout + PercentageCropImageView matrix rebuild every frame.
        val preview = (page.getTag(R.id.home_scroll_preview) as? View)
            ?: page.findViewById<View>(R.id.home_scroll_preview)?.also {
                page.setTag(R.id.home_scroll_preview, it)
            }
        preview?.translationX = -position * page.width * 0.5f
    }
}