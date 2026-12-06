package com.example.ui.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Launches Android's native system Share Sheet for single or batch compressed photos
 * using MediaStore or FileProvider content URIs with read permission grants.
 */
object ShareHelper {

  fun shareSingleImage(
    context: Context,
    uri: Uri,
    mimeType: String,
    title: String = "Share compressed photo",
  ): Boolean {
    return runCatching {
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType.ifBlank { "image/*" }
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      val chooser = Intent.createChooser(intent, title).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(chooser)
    }.isSuccess
  }

  fun shareMultipleImages(
    context: Context,
    uris: List<Uri>,
    title: String = "Share compressed photos",
  ): Boolean {
    if (uris.isEmpty()) return false
    if (uris.size == 1) {
      return shareSingleImage(context, uris.first(), "image/*", title)
    }
    return runCatching {
      val arrayList = ArrayList(uris)
      val clip = ClipData.newRawUri(title, arrayList.first()).apply {
        for (i in 1 until arrayList.size) {
          addItem(ClipData.Item(arrayList[i]))
        }
      }
      val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayList)
        clipData = clip
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      val chooser = Intent.createChooser(intent, title).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(chooser)
    }.isSuccess
  }
}
