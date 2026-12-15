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

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.annotation.WorkerThread;

import org.thunderdog.challegram.Log;

import java.io.File;
import java.nio.ByteBuffer;

/**
 * Cuts a recorded voice note (Ogg Opus) to [start, end) without re-encoding: the Opus packets in that span are copied
 * into a new Ogg file (MediaExtractor → MediaMuxer, Android 10+).
 */
public final class XgramVoiceTrim {
  private XgramVoiceTrim () { }

  /** The cut file, or null when it can't be made (the caller sends the whole recording then). */
  @WorkerThread
  @Nullable
  public static File trim (String sourcePath, long startUs, long endUs) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || sourcePath == null) {
      return null;
    }
    return trimImpl(sourcePath, startUs, endUs);
  }

  @RequiresApi(Build.VERSION_CODES.Q)
  @Nullable
  private static File trimImpl (String sourcePath, long startUs, long endUs) {
    final File source = new File(sourcePath);
    final File out = new File(source.getParentFile(), "trim_" + System.currentTimeMillis() + "_" + source.getName());
    MediaExtractor extractor = new MediaExtractor();
    MediaMuxer muxer = null;
    boolean ok = false;
    try {
      extractor.setDataSource(sourcePath);
      int track = -1;
      for (int i = 0; i < extractor.getTrackCount(); i++) {
        String mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
        if (mime != null && mime.startsWith("audio/")) {
          track = i;
          break;
        }
      }
      if (track == -1) {
        return null;
      }
      extractor.selectTrack(track);
      MediaFormat format = extractor.getTrackFormat(track);
      muxer = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG);
      final int outTrack = muxer.addTrack(format);
      muxer.start();
      extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
      final ByteBuffer buffer = ByteBuffer.allocate(256 * 1024);
      final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      int written = 0;
      while (true) {
        final int size = extractor.readSampleData(buffer, 0);
        if (size < 0) {
          break;
        }
        final long time = extractor.getSampleTime();
        if (time >= endUs) {
          break;
        }
        if (time >= startUs) {
          info.set(0, size, time - startUs, extractor.getSampleFlags() & MediaCodec.BUFFER_FLAG_KEY_FRAME);
          muxer.writeSampleData(outTrack, buffer, info);
          written++;
        }
        extractor.advance();
      }
      muxer.stop();
      ok = written > 0;
      return ok ? out : null;
    } catch (Throwable t) {
      Log.e("XGram: voice trim failed", t);
      return null;
    } finally {
      try {
        extractor.release();
      } catch (Throwable ignored) { }
      if (muxer != null) {
        try {
          muxer.release();
        } catch (Throwable ignored) { }
      }
      if (!ok) {
        //noinspection ResultOfMethodCallIgnored
        out.delete();
      }
    }
  }
}
