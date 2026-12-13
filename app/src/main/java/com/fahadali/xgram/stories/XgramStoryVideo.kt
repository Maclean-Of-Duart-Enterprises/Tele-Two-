/*
 * This file is a part of XGram, a fork of Telegram X
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.fahadali.xgram.stories

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import java.io.FileOutputStream

/**
 * A story video the way Telegram wants it: 720x1280 (fitted, black bars where it doesn't fill), H.265 with a key frame
 * every second (H.264 when the phone can't), at most 60 seconds. Runs on the main thread's looper; [onDone] gets the
 * file, its length in seconds and a preview frame, or nulls when it failed.
 */
object XgramStoryVideo {
  private const val MAX_MS = 60_000L

  fun interface Done {
    fun onDone(videoPath: String?, durationSeconds: Double, previewPath: String?)
  }

  @OptIn(UnstableApi::class)
  @JvmStatic
  fun convert(context: Context, uri: Uri, onDone: Done) {
    val dir = File(context.filesDir, "xgram_story").apply { mkdirs() }
    val stamp = System.currentTimeMillis()
    val out = File(dir, "story_$stamp.mp4")
    val preview = previewFrame(context, uri, File(dir, "story_$stamp.jpg"))
    try {
      val item = MediaItem.Builder()
        .setUri(uri)
        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(MAX_MS).build())
        .build()
      val edited = EditedMediaItem.Builder(item)
        .setEffects(Effects(emptyList(), listOf(Presentation.createForWidthAndHeight(720, 1280, Presentation.LAYOUT_SCALE_TO_FIT))))
        .build()
      val encoders = DefaultEncoderFactory.Builder(context.applicationContext)
        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setiFrameIntervalSeconds(1f).setBitrate(2_500_000).build())
        .setEnableFallback(true)
        .build()
      val transformer = Transformer.Builder(context.applicationContext)
        .setVideoMimeType(MimeTypes.VIDEO_H265)
        .setAudioMimeType(MimeTypes.AUDIO_AAC)
        .setEncoderFactory(encoders)
        .addListener(object : Transformer.Listener {
          override fun onCompleted(composition: Composition, exportResult: ExportResult) {
            val seconds = if (exportResult.durationMs > 0) exportResult.durationMs / 1000.0 else 0.0
            onDone.onDone(out.absolutePath, seconds.coerceAtMost(60.0), preview)
          }

          override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
            out.delete()
            onDone.onDone(null, 0.0, null)
          }
        })
        .build()
      transformer.start(edited, out.absolutePath)
    } catch (t: Throwable) {
      onDone.onDone(null, 0.0, null)
    }
  }

  /** The first frame in a 9:16 frame for the New story page, or null. */
  private fun previewFrame(context: Context, uri: Uri, file: File): String? {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val frame = retriever.getFrameAtTime(0) ?: return null
      val w = 540
      val h = 960
      val canvasBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = android.graphics.Canvas(canvasBitmap)
      canvas.drawColor(0xff000000.toInt())
      val fit = minOf(w / frame.width.toFloat(), h / frame.height.toFloat())
      val fw = frame.width * fit
      val fh = frame.height * fit
      canvas.drawBitmap(frame, null, android.graphics.RectF((w - fw) / 2f, (h - fh) / 2f, (w + fw) / 2f, (h + fh) / 2f), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
      FileOutputStream(file).use { canvasBitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
      file.absolutePath
    } catch (t: Throwable) {
      null
    } finally {
      try { retriever.release() } catch (_: Throwable) { }
    }
  }
}
