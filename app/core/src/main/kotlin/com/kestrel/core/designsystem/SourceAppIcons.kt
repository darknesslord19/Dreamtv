// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import com.kestrel.core.R

/** App icons for source ecosystems, looked up by ecosystem name. */
object SourceAppIcons {
    fun forName(name: String): Int? = when (name.lowercase()) {
        "aidoku" -> R.drawable.src_aidoku
        "aniyomi" -> R.drawable.src_aniyomi
        "cloudstream" -> R.drawable.src_cloudstream
        "echo" -> R.drawable.src_echo
        "ireader" -> R.drawable.src_ireader
        "kotatsu" -> R.drawable.src_kotatsu
        "lnreader" -> R.drawable.src_lnreader
        "mihon" -> R.drawable.src_mihon
        "mirutime" -> R.drawable.src_mirutime
        "nuvio" -> R.drawable.src_nuvio
        "paperback" -> R.drawable.src_paperback
        "sora" -> R.drawable.src_sora
        "stremio" -> R.drawable.src_stremio
        "suwatte" -> R.drawable.src_suwatte
        "tsundoku" -> R.drawable.src_tsundoku
        "vega" -> R.drawable.src_vega
        "zangetsu" -> R.drawable.src_zangetsu
        "anymex" -> R.drawable.src_sora
        else -> null
    }
}

@Composable
fun SourceAppIcon(resId: Int, size: Dp, modifier: Modifier = Modifier) {
    Image(
        bitmap = ImageBitmap.imageResource(resId),
        filterQuality = FilterQuality.High,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
    )
}
