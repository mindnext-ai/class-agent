package com.classagent.app.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Native Android ImageDecoder + AnimatedImageDrawable player for true multi-frame GIF/WebP
 * animations (API 28+). Place raw `.gif` files in `res/raw/` (e.g. `avatar_idle.gif`) or
 * `res/drawable/` and pass their resource IDs to play natively with zero extra dependencies.
 */
@Composable
fun NativeAnimatedAvatar(
    resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                this.contentDescription = contentDescription
            }
        },
        update = { imageView ->
            val currentTag = imageView.tag as? Int
            if (currentTag != resId) {
                imageView.tag = resId
                imageView.contentDescription = contentDescription
                runCatching {
                    val source = ImageDecoder.createSource(imageView.resources, resId)
                    val drawable = ImageDecoder.decodeDrawable(source)
                    imageView.setImageDrawable(drawable)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        drawable.start()
                    }
                }.onFailure {
                    imageView.setImageResource(resId)
                }
            }
        },
    )
}
