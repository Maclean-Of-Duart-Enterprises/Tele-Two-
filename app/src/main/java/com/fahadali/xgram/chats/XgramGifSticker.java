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
package com.fahadali.xgram.chats;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import androidx.annotation.Nullable;

import com.fahadali.xgram.editor.XgramFrameSource;
import com.fahadali.xgram.editor.XgramStickerLayer;

import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.nio.ByteBuffer;

import me.vkryl.core.lambda.RunnableData;

/**
 * Send a GIF as a sticker: the GIF is made into a video sticker as Telegram wants one (WebM, VP9, 512 pixels on its
 * long side, at most 3 seconds and 30 frames a second, no sound, at most 256 KB), on the phone, then sent.
 */
public final class XgramGifSticker {
  private static final String MIME = MediaFormat.MIMETYPE_VIDEO_VP9;
  private static final int SIDE = 512;
  private static final long MAX_DURATION_MS = 3000, MIN_FRAME_MS = 33;
  private static final long MAX_BYTES = 256 * 1024;

  private XgramGifSticker () { }

  /** Whether this phone can encode VP9 (Android's own encoder is on almost every phone). */
  public static boolean isSupported () {
    if (supported == null) {
      boolean ok;
      try {
        final MediaFormat format = MediaFormat.createVideoFormat(MIME, SIDE, SIDE);
        ok = new MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format) != null;
      } catch (Throwable t) {
        ok = false;
      }
      supported = ok;
    }
    return supported;
  }

  private static Boolean supported;

  /** Makes the sticker of {@code gifPath} on a thread of its own; {@code after} gets its path on the main thread, or null. */
  public static void make (String gifPath, RunnableData<String> after) {
    new Thread(() -> {
      String result = null;
      try {
        result = convert(gifPath);
      } catch (Throwable t) {
        Log.e("XGram: GIF to sticker", t);
      }
      final String path = result;
      UI.post(() -> after.runWithData(path));
    }, "XgramGifSticker").start();
  }

  @Nullable
  private static String convert (String gifPath) throws Exception {
    final File out = new File(AppContext.get().getCacheDir(), "xgram_sticker_" + Math.abs(gifPath.hashCode()) + ".webm");
    int bitrate = 0;
    for (int attempt = 0; attempt < 4; attempt++) {
      final long duration = encode(gifPath, out, bitrate);
      if (duration <= 0) {
        return null;
      }
      if (out.length() <= MAX_BYTES) {
        return out.getPath();
      }
      // too big: again with a bitrate that fits, with some room
      final long used = bitrate > 0 ? bitrate : (long) (out.length() * 8L * 1000L / duration);
      bitrate = (int) Math.max(50_000, used * MAX_BYTES * 85 / 100 / out.length());
    }
    return null;
  }

  /** Encodes the sticker into {@code out}; its length in milliseconds, or -1. */
  private static long encode (String gifPath, File out, int bitrate) throws Exception {
    final XgramFrameSource source = XgramFrameSource.open(gifPath, XgramStickerLayer.FORMAT_VIDEO, 0);
    if (source == null) {
      return -1;
    }
    MediaCodec codec = null;
    MediaMuxer muxer = null;
    boolean muxerStarted = false;
    try {
      final int srcW = source.getWidth(), srcH = source.getHeight();
      final float scale = (float) SIDE / Math.max(srcW, srcH);
      final int width = even(Math.round(srcW * scale)), height = even(Math.round(srcH * scale));
      long loop = source.measureLoopDuration(MAX_DURATION_MS);
      final long duration = Math.max(MIN_FRAME_MS, Math.min(MAX_DURATION_MS, loop > 0 ? loop : MAX_DURATION_MS));
      if (bitrate <= 0) {
        bitrate = (int) Math.max(100_000, Math.min(1_500_000, MAX_BYTES * 8L * 1000L * 80 / 100 / duration));
      }

      final MediaFormat format = MediaFormat.createVideoFormat(MIME, width, height);
      format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
      format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
      format.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
      format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 10);
      final String name = new MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format);
      if (name == null) {
        return -1;
      }
      codec = MediaCodec.createByCodecName(name);
      codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
      codec.start();
      if (out.exists() && !out.delete()) {
        Log.w("XGram: GIF to sticker: old file stays");
      }
      muxer = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM);

      final Bitmap frame = Bitmap.createBitmap(srcW, srcH, Bitmap.Config.ARGB_8888);
      final Bitmap scaled = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
      final Canvas canvas = new Canvas(scaled);
      final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
      final Rect dst = new Rect(0, 0, width, height);
      final int[] argb = new int[width * height];
      final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

      int track = -1;
      long lastPts = -MIN_FRAME_MS;
      boolean inputDone = false, outputDone = false, firstFrame = true;
      while (!outputDone) {
        if (!inputDone) {
          final int index = codec.dequeueInputBuffer(10_000);
          if (index >= 0) {
            long time = -1;
            // the next frame at least 33 ms after the last one (30 fps at most), within the first 3 seconds
            while (true) {
              final long t = frame.isRecycled() ? -1 : source.readNextFrame(frame);
              if (t < 0 || (!firstFrame && source.isLoopStart()) || t >= duration) {
                break;
              }
              if (firstFrame || t - lastPts >= MIN_FRAME_MS) {
                time = t;
                break;
              }
            }
            if (time < 0) {
              codec.queueInputBuffer(index, 0, 0, Math.max(0, lastPts) * 1000L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
              inputDone = true;
            } else {
              firstFrame = false;
              lastPts = time;
              canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR);
              canvas.drawBitmap(frame, null, dst, paint);
              scaled.getPixels(argb, 0, width, 0, 0, width, height);
              final Image image = codec.getInputImage(index);
              if (image == null) {
                throw new IllegalStateException("No input image");
              }
              fill(image, argb, width, height);
              codec.queueInputBuffer(index, 0, width * height * 3 / 2, time * 1000L, 0);
            }
          }
        }
        final int outIndex = codec.dequeueOutputBuffer(info, 10_000);
        if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          track = muxer.addTrack(codec.getOutputFormat());
          muxer.start();
          muxerStarted = true;
        } else if (outIndex >= 0) {
          final ByteBuffer data = codec.getOutputBuffer(outIndex);
          if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
            info.size = 0;
          }
          if (info.size > 0 && muxerStarted && data != null) {
            data.position(info.offset);
            data.limit(info.offset + info.size);
            muxer.writeSampleData(track, data, info);
          }
          codec.releaseOutputBuffer(outIndex, false);
          if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
            outputDone = true;
          }
        }
      }
      frame.recycle();
      scaled.recycle();
      return muxerStarted ? duration : -1;
    } finally {
      source.release();
      if (codec != null) {
        try {
          codec.stop();
        } catch (Throwable ignored) { }
        codec.release();
      }
      if (muxer != null) {
        try {
          if (muxerStarted) {
            muxer.stop();
          }
        } catch (Throwable t) {
          Log.w("XGram: GIF to sticker: muxer", t);
        }
        muxer.release();
      }
    }
  }

  private static int even (int value) {
    return Math.max(2, value - (value & 1));
  }

  /** ARGB pixels into the encoder's YUV 4:2:0 image (BT.601, limited range), whatever its strides. */
  private static void fill (Image image, int[] argb, int width, int height) {
    final Image.Plane[] planes = image.getPlanes();
    final ByteBuffer y = planes[0].getBuffer(), u = planes[1].getBuffer(), v = planes[2].getBuffer();
    final int yRow = planes[0].getRowStride(), yPixel = planes[0].getPixelStride();
    final int uRow = planes[1].getRowStride(), uPixel = planes[1].getPixelStride();
    final int vRow = planes[2].getRowStride(), vPixel = planes[2].getPixelStride();
    for (int row = 0; row < height; row++) {
      for (int col = 0; col < width; col++) {
        final int c = argb[row * width + col];
        final int r = (c >> 16) & 0xff, g = (c >> 8) & 0xff, b = c & 0xff;
        y.put(row * yRow + col * yPixel, (byte) clamp(((66 * r + 129 * g + 25 * b + 128) >> 8) + 16));
        if ((row & 1) == 0 && (col & 1) == 0) {
          final int cu = ((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128;
          final int cv = ((112 * r - 94 * g - 18 * b + 128) >> 8) + 128;
          u.put((row >> 1) * uRow + (col >> 1) * uPixel, (byte) clamp(cu));
          v.put((row >> 1) * vRow + (col >> 1) * vPixel, (byte) clamp(cv));
        }
      }
    }
  }

  private static int clamp (int value) {
    return value < 0 ? 0 : Math.min(255, value);
  }
}
