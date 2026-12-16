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

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.N;
import org.thunderdog.challegram.helper.Recorder;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Voice typing (Telegram Premium), like official Telegram: what is said becomes text while it is said. The microphone
 * is recorded in pieces that end at the pauses (Opus files, as voice messages); each piece goes to Telegram's speech
 * recognition (TDLib recognizeSpeechInFile) as soon as it ends, its text arriving as it is recognized
 * (updateSpeechRecognitionInFile), and the pieces' texts are joined in order. One dictation at a time.
 */
public final class XgramDictation {
  private XgramDictation () { }

  public interface Listener {
    /** All the text so far; [isFinal] once everything said is recognized. */
    void onText (String text, boolean isFinal);
    /** The voice's loudness while listening, 0..1. */
    void onLevel (float level);
    /** Listening ended; the last pieces are still being recognized. */
    void onRecognizing ();
    /** Over: after the final text, or canceled, or nothing was said, or it failed ([error] set). */
    void onDone (@Nullable String error);
  }

  private static final int SAMPLE_RATE = 48000;
  private static final int FRAME_BYTES = 1920; // 20 ms of 48 kHz 16-bit mono
  private static final int PAUSE_FRAMES = 25; // a 0.5 s pause ends a piece...
  private static final int MIN_PIECE_FRAMES = 50; // ...of at least 1 s
  private static final int MAX_PIECE_FRAMES = 350; // pieces are cut at 7 s (Telegram refuses long ones: MSG_VOICE_TOO_LONG)
  /** A dictation stops listening by itself after this. */
  public static final long MAX_DURATION_MS = 5 * 60_000;

  private static final AtomicLong nextId = new AtomicLong(SystemClock.elapsedRealtime());

  @Nullable private static Session session;

  private static final class Piece {
    final long recognitionId = nextId.incrementAndGet();
    final File file;
    String text = "";
    boolean done;

    Piece (File file) {
      this.file = file;
    }
  }

  private static final class Session {
    final Tdlib tdlib;
    final Listener listener;
    final File dir;
    final List<Piece> pieces = new ArrayList<>(); // UI thread
    volatile boolean stop, canceled;
    boolean listeningEnded, finished;
    @Nullable String lastError;

    Session (Tdlib tdlib, Listener listener, File dir) {
      this.tdlib = tdlib;
      this.listener = listener;
      this.dir = dir;
    }

    String text () {
      StringBuilder b = new StringBuilder();
      for (Piece piece : pieces) {
        String t = piece.text.trim();
        if (!t.isEmpty()) {
          if (b.length() > 0) {
            b.append(' ');
          }
          b.append(t);
        }
      }
      return b.toString();
    }
  }

  public static boolean isActive () {
    return session != null;
  }

  public static boolean isListening () {
    Session s = session;
    return s != null && !s.stop;
  }

  /** Starts listening; false when it can't (another dictation or a voice message is being recorded). */
  @UiThread
  public static boolean start (Tdlib tdlib, Listener listener) {
    if (session != null || Recorder.instance().isRecording()) {
      return false;
    }
    File dir = new File(AppContext.get().getCacheDir(), "xgram_dictation");
    if (!dir.exists() && !dir.mkdirs()) {
      return false;
    }
    Session s = new Session(tdlib, listener, dir);
    session = s;
    new Thread(() -> record(s), "XgramDictation").start();
    UI.post(() -> {
      if (session == s) {
        stop(); // the longest a dictation listens
      }
    }, MAX_DURATION_MS);
    return true;
  }

  /** Stops listening; the text of what was said follows (onText final, then onDone). */
  @UiThread
  public static void stop () {
    Session s = session;
    if (s != null) {
      s.stop = true;
    }
  }

  /** Stops without any text. */
  @UiThread
  public static void cancel () {
    Session s = session;
    if (s != null) {
      s.canceled = true;
      s.stop = true;
      session = null;
      s.finished = true;
      for (Piece piece : s.pieces) {
        piece.file.delete();
      }
      s.listener.onDone(null);
    }
  }

  private static File newPieceFile (Session s) {
    return new File(s.dir, "piece_" + nextId.incrementAndGet() + ".ogg");
  }

  @SuppressLint("MissingPermission") // checked by the caller
  private static void record (Session s) {
    AudioRecord recorder = null;
    boolean writing = false;
    File file = null;
    try {
      int minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
      if (minBuffer <= 0) {
        minBuffer = 1280;
      }
      recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuffer * 4, FRAME_BYTES * 8));
      recorder.startRecording();
      ByteBuffer frame = ByteBuffer.allocateDirect(FRAME_BYTES).order(ByteOrder.nativeOrder());
      short[] samples = new short[FRAME_BYTES / 2];
      float noise = 0f; // the quiet room's level, followed slowly
      int pieceFrames = 0, pauseFrames = 0;
      boolean hadSpeech = false;
      long lastLevel = 0;
      while (!s.stop) {
        frame.clear();
        int read = 0;
        while (read < FRAME_BYTES && !s.stop) {
          int n = recorder.read(frame, FRAME_BYTES - read);
          if (n <= 0) {
            throw new IllegalStateException("microphone read " + n);
          }
          read += n;
          frame.position(read);
        }
        if (read < FRAME_BYTES) {
          break;
        }
        frame.rewind();
        frame.asShortBuffer().get(samples);
        double sum = 0;
        for (short sample : samples) {
          sum += (double) sample * sample;
        }
        float rms = (float) Math.sqrt(sum / samples.length);
        noise = noise == 0f ? rms : rms < noise ? noise * .9f + rms * .1f : noise * .998f + rms * .002f;
        boolean speech = rms > Math.max(noise * 2.5f, 350f);

        if (!writing) {
          file = newPieceFile(s);
          if (N.startRecord(file.getPath(), SAMPLE_RATE) == 0) {
            throw new IllegalStateException("startRecord");
          }
          writing = true;
          pieceFrames = 0;
          pauseFrames = 0;
          hadSpeech = false;
        }
        frame.rewind();
        N.writeFrame(frame, FRAME_BYTES);
        pieceFrames++;
        if (speech) {
          hadSpeech = true;
          pauseFrames = 0;
        } else {
          pauseFrames++;
        }

        long now = SystemClock.elapsedRealtime();
        if (now - lastLevel >= 50) {
          lastLevel = now;
          final float level = Math.min(1f, Math.max(0f, (rms - noise) / 4000f));
          UI.post(() -> {
            if (session == s && !s.stop) {
              s.listener.onLevel(level);
            }
          });
        }

        boolean endPiece = (hadSpeech && pauseFrames >= PAUSE_FRAMES && pieceFrames >= MIN_PIECE_FRAMES) || pieceFrames >= MAX_PIECE_FRAMES;
        if (!hadSpeech && pieceFrames >= MAX_PIECE_FRAMES / 2) {
          endPiece = true; // a long silence: start over, nothing to send
        }
        if (endPiece) {
          N.stopRecord(false);
          writing = false;
          finishPiece(s, file, hadSpeech);
          file = null;
        }
      }
    } catch (Throwable t) {
      final String error = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
      UI.post(() -> s.lastError = error);
    } finally {
      if (writing) {
        try {
          N.stopRecord(false);
        } catch (Throwable ignored) { }
      }
      if (recorder != null) {
        try {
          recorder.stop();
        } catch (Throwable ignored) { }
        recorder.release();
      }
    }
    if (file != null) {
      finishPiece(s, file, true); // what was being said when listening stopped
    }
    UI.post(() -> {
      s.listeningEnded = true;
      if (session == s) {
        s.listener.onRecognizing();
        checkDone(s);
        // A piece Telegram is slow to recognize (a busy upload in a big group) kept "Finishing…" up for ever, and the
        // box locked: after a while what arrived so far (pieces' partial texts too) goes in as it is
        UI.post(() -> finishNow(s), FINISH_TIMEOUT_MS);
      }
    });
  }

  /** The longest "Finishing…" waits for the last pieces once listening ended, in ms. */
  private static final long FINISH_TIMEOUT_MS = 8000;

  @UiThread
  private static void finishNow (Session s) {
    if (s.finished || session != s) {
      return;
    }
    for (Piece piece : s.pieces) {
      if (!piece.done) {
        piece.done = true; // its late answer is ignored (the session is over by then); its file goes with it
      }
    }
    checkDone(s);
  }

  private static void finishPiece (Session s, File file, boolean hadSpeech) {
    if (!hadSpeech || s.canceled || file.length() == 0) {
      file.delete();
      return;
    }
    UI.post(() -> {
      if (session != s) {
        file.delete();
        return;
      }
      Piece piece = new Piece(file);
      s.pieces.add(piece);
      s.tdlib.send(new TdApi.RecognizeSpeechInFile(new TdApi.InputFileLocal(file.getPath()), piece.recognitionId), (result, error) -> UI.post(() -> {
        piece.done = true;
        file.delete();
        if (session != s) {
          return;
        }
        if (result != null && result.text != null) {
          piece.text = result.text;
        } else if (error != null) {
          s.lastError = "MSG_VOICE_TOO_LONG".equals(error.message) ? org.thunderdog.challegram.core.Lang.getString(org.thunderdog.challegram.R.string.XgramDictateTooLong) : error.message;
        }
        s.listener.onText(s.text(), false);
        checkDone(s);
      }));
    });
  }

  @UiThread
  private static void checkDone (Session s) {
    if (s.finished || !s.listeningEnded || session != s) {
      return;
    }
    for (Piece piece : s.pieces) {
      if (!piece.done) {
        return;
      }
    }
    s.finished = true;
    session = null;
    String text = s.text();
    if (!text.isEmpty()) {
      s.listener.onText(text, true);
      s.listener.onDone(null);
    } else {
      s.listener.onDone(s.lastError);
    }
  }

  /** TDLib thread: partially recognized text of a piece. */
  public static void onPartialText (TdApi.UpdateSpeechRecognitionInFile update) {
    UI.post(() -> {
      Session s = session;
      if (s == null || update.partialText == null) {
        return;
      }
      for (Piece piece : s.pieces) {
        if (piece.recognitionId == update.recognitionId && !piece.done) {
          piece.text = update.partialText;
          s.listener.onText(s.text(), false);
          return;
        }
      }
    });
  }
}
