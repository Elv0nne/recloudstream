package com.lagradost.cloudstream3.ui.library

import android.view.View
import androidx.viewpager2.widget.ViewPager2
import com.lagradost.cloudstream3.R

class LibraryScrollTransformer : ViewPager2.PageTransformer {
    override fun transformPage(page: View, position: Float) {
        // Use GPU translationX instead of setPadding(), which triggered full GridLayoutManager
        // re-measure/re-layout of every poster in the library on every animation frame.
        val recycler = (page.getTag(R.id.page_recyclerview) as? View)
            ?: page.findViewById<View>(R.id.page_recyclerview)?.also {
                page.setTag(R.id.page_recyclerview, it)
            }
        recycler?.translationX = -position * page.width * 0.5f
    }
}

