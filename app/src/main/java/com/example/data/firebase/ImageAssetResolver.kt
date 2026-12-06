package com.example.data.firebase

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import com.example.R
import java.io.File
import java.util.UUID

object ImageAssetKeys {
    const val HERO_MARKETPLACE = "preset:hero_marketplace"
    const val KIRANA_BANNER = "preset:kirana_banner"
    const val FRESH_BANNER = "preset:fresh_banner"
    const val WELCOME_MART = "preset:welcome_mart"

    val PRESET_OPTIONS = listOf(
        KIRANA_BANNER to "Kirana Store Shelves",
        FRESH_BANNER to "Fresh Produce & Dairy",
        HERO_MARKETPLACE to "Marketplace Basket",
        WELCOME_MART to "Mart Delivery Bag"
    )

    fun resolveDrawableRes(key: String?): Int? = when (key) {
        HERO_MARKETPLACE -> R.drawable.img_hero_marketplace
        KIRANA_BANNER -> R.drawable.img_store_kirana
        FRESH_BANNER -> R.drawable.img_store_fresh
        WELCOME_MART -> R.drawable.img_welcome_mart
        else -> null
    }
}

fun persistPickedPhotoLocally(context: Context, sourceUri: Uri): String? {
    return try {
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val destFile = File(mediaDir, "img_${UUID.randomUUID()}.jpg")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return null
        Uri.fromFile(destFile).toString()
    } catch (_: Exception) {
        null
    }
}

@Composable
fun MarketplaceImage(
    imageKeyOrUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackRes: Int = R.drawable.img_store_kirana
) {
    val drawableRes = ImageAssetKeys.resolveDrawableRes(imageKeyOrUrl)
    when {
        drawableRes != null -> {
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        !imageKeyOrUrl.isNullOrBlank() &&
            (imageKeyOrUrl.startsWith("http://") ||
                imageKeyOrUrl.startsWith("https://") ||
                imageKeyOrUrl.startsWith("file://") ||
                imageKeyOrUrl.startsWith("content://")) -> {
            AsyncImage(
                model = imageKeyOrUrl,
                contentDescription = contentDescription,
                modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = contentScale,
                placeholder = painterResource(id = fallbackRes),
                error = painterResource(id = fallbackRes)
            )
        }
        else -> {
            Box(modifier = modifier) {
                Image(
                    painter = painterResource(id = fallbackRes),
                    contentDescription = contentDescription,
                    modifier = Modifier.matchParentSize(),
                    contentScale = contentScale
                )
            }
        }
    }
}
