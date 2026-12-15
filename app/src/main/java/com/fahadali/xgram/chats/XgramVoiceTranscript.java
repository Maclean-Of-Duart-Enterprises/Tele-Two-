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

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;

/**
 * As Telegram's voice-to-text while recording (VoiceLive), in XGram's voice preview: "Transcribe" reads the recording on
 * the phone (XgramLocalSpeech), the words showing as they are recognized; then "Edit" puts them in the message box
 * instead of the voice, "Send as text" sends them instead.
 */
public final class XgramVoiceTranscript extends LinearLayout {
  public interface Host {
    @Nullable Tdlib tdlib ();
    int recordFileId ();
    void useText (String text, boolean send);
  }

  private final Host host;
  private final TextView chip, text, edit, sendText;
  private final LinearLayout actions;
  private String result = "";
  private boolean running;
  private int generation;

  public XgramVoiceTranscript (Context context, Host host) {
    super(context);
    this.host = host;
    setOrientation(VERTICAL);
    setGravity(Gravity.CENTER_HORIZONTAL);
    final boolean m3 = XgramExpressive.isEnabled();
    final int card = m3 ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.fillingColor();
    final int onCard = m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.textAccentColor();
    final int accent = m3 ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.textLink);

    text = new TextView(context);
    text.setTextColor(onCard);
    text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
    text.setMaxLines(8);
    text.setPadding(Screen.dp(16f), Screen.dp(12f), Screen.dp(16f), Screen.dp(6f));
    actions = new LinearLayout(context);
    actions.setOrientation(HORIZONTAL);
    actions.setGravity(Gravity.END);
    edit = action(context, R.string.XgramVoiceTextEdit, accent);
    sendText = action(context, R.string.XgramVoiceTextSend, accent);
    actions.addView(edit);
    actions.addView(sendText);
    LinearLayout cardView = new LinearLayout(context);
    cardView.setOrientation(VERTICAL);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(card);
    bg.setCornerRadius(Screen.dp(m3 ? 20f : 12f));
    cardView.setBackground(bg);
    cardView.setElevation(Screen.dp(3f));
    cardView.addView(text);
    cardView.addView(actions);
    cardView.setVisibility(GONE);
    LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    cardParams.leftMargin = cardParams.rightMargin = Screen.dp(12f);
    cardParams.bottomMargin = Screen.dp(8f);
    addView(cardView, cardParams);

    chip = new TextView(context);
    chip.setText(Lang.getString(R.string.XgramVoiceTranscribe));
    chip.setTextColor(onCard);
    chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
    chip.setTypeface(Fonts.getRobotoMedium());
    chip.setGravity(Gravity.CENTER);
    chip.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
    GradientDrawable chipBg = new GradientDrawable();
    chipBg.setColor(card);
    chipBg.setCornerRadius(Screen.dp(18f));
    chip.setBackground(chipBg);
    chip.setElevation(Screen.dp(2f));
    chip.setOnClickListener(v -> start());
    addView(chip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(36f)));

    edit.setOnClickListener(v -> host.useText(result, false));
    sendText.setOnClickListener(v -> host.useText(result, true));
  }

  private static TextView action (Context context, int res, int color) {
    TextView view = new TextView(context);
    view.setText(Lang.getString(res));
    view.setTextColor(color);
    view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
    view.setTypeface(Fonts.getRobotoMedium());
    view.setGravity(Gravity.CENTER);
    view.setPadding(Screen.dp(14f), 0, Screen.dp(14f), 0);
    view.setBackgroundResource(R.drawable.bg_btn_header);
    view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(44f)));
    return view;
  }

  public static boolean isSupported () {
    return XgramLocalSpeech.isSupported();
  }

  /** Back to the chip (a new recording, or the preview closed). */
  public void reset () {
    generation++;
    running = false;
    result = "";
    getChildAt(0).setVisibility(GONE);
    chip.setVisibility(VISIBLE);
    chip.setText(Lang.getString(R.string.XgramVoiceTranscribe));
  }

  private void start () {
    final Tdlib tdlib = host.tdlib();
    final int fileId = host.recordFileId();
    if (running || tdlib == null || fileId == 0) {
      return;
    }
    running = true;
    final int gen = ++generation;
    chip.setText(Lang.getString(R.string.XgramVoiceTranscribing));
    tdlib.send(new TdApi.GetFile(fileId), (file, error) -> UI.post(() -> {
      if (gen != generation) {
        return;
      }
      if (file == null) {
        fail(Lang.getString(R.string.XgramVoiceTextFailed));
        return;
      }
      XgramLocalSpeech.transcribe(tdlib, file, new XgramLocalSpeech.Listener() {
        @Override
        public void onText (String found, boolean done) {
          if (gen != generation) {
            return;
          }
          result = found != null ? found.trim() : "";
          getChildAt(0).setVisibility(VISIBLE);
          text.setText(result.isEmpty() ? Lang.getString(R.string.XgramVoiceTranscribing) : result);
          actions.setVisibility(done && !result.isEmpty() ? VISIBLE : GONE);
          if (done) {
            running = false;
            chip.setVisibility(GONE);
            if (result.isEmpty()) {
              fail(Lang.getString(R.string.XgramVoiceTextNone));
            }
          }
        }

        @Override
        public void onError (String message) {
          if (gen == generation) {
            fail(message);
          }
        }
      });
    }));
  }

  private void fail (String message) {
    running = false;
    getChildAt(0).setVisibility(GONE);
    chip.setVisibility(VISIBLE);
    chip.setText(message);
  }

  public static FrameLayout.LayoutParams layoutParams () {
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
    params.bottomMargin = Screen.dp(49f + 10f);
    return params;
  }

  @SuppressWarnings("unused")
  private View card () {
    return getChildAt(0);
  }
}
