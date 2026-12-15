package com.fahadali.xgram.chats;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.sticker.StickerSmallView;
import org.thunderdog.challegram.component.sticker.TGStickerObj;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;

/**
 * XGram: as Telegram, an empty private chat shows one of Telegram's greeting stickers (GetGreetingStickers, picked
 * once per chat); tapping it sends it. The sticker view takes no touches of its own (no preview, no menu): its frame
 * is the button.
 */
public final class XgramGreetingSticker {
  public static final float SIZE = 120f;

  private XgramGreetingSticker () { }

  /** Whether {@code chatId} gets a greeting sticker while empty: a private chat with a person, not yourself, not a bot. */
  public static boolean applies (Tdlib tdlib, long chatId) {
    return chatId != 0 && tdlib.isUserChat(chatId) && !tdlib.isSelfChat(chatId) && !tdlib.isBotChat(chatId);
  }

  /** Loads the greeting stickers and hands one (at random) to {@code callback} on the UI thread; null when there are none. */
  public static void load (Tdlib tdlib, Callback callback) {
    tdlib.send(new TdApi.GetGreetingStickers(), (result, error) -> {
      TdApi.Sticker sticker = null;
      if (result != null && result.stickers.length > 0) {
        sticker = result.stickers[(int) (Math.random() * result.stickers.length)];
      }
      final TdApi.Sticker picked = sticker;
      UI.post(() -> callback.onGreetingSticker(picked != null ? new TGStickerObj(tdlib, picked, null, picked.fullType) : null));
    });
  }

  public interface Callback {
    void onGreetingSticker (@Nullable TGStickerObj sticker);
  }

  /** The tappable sticker, {@link #SIZE} dp. */
  public static final class StickerButton extends FrameLayout {
    private final StickerSmallView sticker;
    private @Nullable Runnable onSend;

    public StickerButton (Context context, Tdlib tdlib) {
      super(context);
      sticker = new StickerSmallView(context, 0);
      sticker.init(tdlib);
      sticker.setLayoutParams(new FrameLayout.LayoutParams(Screen.dp(SIZE), Screen.dp(SIZE), Gravity.CENTER));
      sticker.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      addView(sticker);
      setContentDescription(Lang.getString(R.string.XgramGreetingSend));
      setOnClickListener(v -> {
        if (onSend != null) {
          onSend.run();
        }
      });
    }

    @Override
    public boolean onInterceptTouchEvent (MotionEvent ev) {
      return true; // the frame is the button
    }

    public void bind (@Nullable TGStickerObj sticker, @Nullable Runnable onSend) {
      this.onSend = onSend;
      this.sticker.setSticker(sticker);
      setVisibility(sticker != null ? VISIBLE : GONE);
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      sticker.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      sticker.detach();
    }
  }
}
