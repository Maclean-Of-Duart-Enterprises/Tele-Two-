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
import android.content.Context;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.sticker.TGStickerObj;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.loader.gif.GifFile;
import org.thunderdog.challegram.loader.gif.GifReceiver;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Keyboard;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;
import java.util.List;

/**
 * As Telegram's sticker and GIF tabs: a search field of their own (above the message box, the keyboard below, as the
 * emoji search), with a row of mood chips (Telegram's emoji categories: love, laugh, sad…) for one-tap searches. The
 * matching stickers or GIFs show in a grid; a tap sends one.
 */
public final class XgramMediaSearch extends LinearLayout {
  public interface Host {
    void onStickerPicked (View view, TGStickerObj sticker);
    void onGifPicked (View view, TdApi.Animation animation);
    void onSearchClose ();
    long chatId ();
  }

  private static final float FIELD_DP = 44f, CELL_DP = 84f;

  private final Tdlib tdlib;
  private final Host host;
  private final boolean gifs;
  private final EditText field;
  private final RecyclerView results;
  private final TextView empty;
  private final Adapter adapter = new Adapter();
  private final Handler handler = new Handler(Looper.getMainLooper());
  private String query = "";
  private int requestId;
  private long gifBotUserId;

  public XgramMediaSearch (Context context, Tdlib tdlib, boolean gifs, Host host) {
    super(context);
    this.tdlib = tdlib;
    this.host = host;
    this.gifs = gifs;
    setOrientation(VERTICAL);
    final boolean m3 = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    final int surface = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SURFACE) : Theme.getColor(ColorId.filling);
    final int fieldFill = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.getColor(ColorId.background);
    final int onSurface = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE) : Theme.getColor(ColorId.text);
    final int onSurfaceVariant = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.textPlaceholder);
    final int chipFill = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER) : Theme.getColor(ColorId.background);
    setBackgroundColor(surface);
    setPadding(0, Screen.dp(6f), 0, Screen.dp(4f));

    LinearLayout row = new LinearLayout(context);
    row.setOrientation(HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
    pill.setColor(fieldFill);
    pill.setCornerRadius(Screen.dp(FIELD_DP / 2f));
    row.setBackground(pill);
    LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(FIELD_DP));
    rowParams.leftMargin = rowParams.rightMargin = Screen.dp(12f);
    row.setLayoutParams(rowParams);
    ImageView back = newIcon(context, R.drawable.baseline_arrow_back_24, onSurfaceVariant);
    back.setContentDescription(Lang.getString(R.string.XgramEmojiSearchBack));
    back.setOnClickListener(v -> host.onSearchClose());
    row.addView(back);
    field = new EditText(context);
    field.setBackground(null);
    field.setSingleLine(true);
    field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    field.setTypeface(Fonts.getRobotoRegular());
    field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f);
    field.setTextColor(onSurface);
    field.setHintTextColor(onSurfaceVariant);
    field.setHint(gifs ? R.string.XgramSearchGifs : R.string.XgramSearchStickers);
    field.setPadding(0, 0, 0, 0);
    field.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
    row.addView(field);
    ImageView clear = newIcon(context, R.drawable.baseline_close_24, onSurfaceVariant);
    clear.setContentDescription(Lang.getString(R.string.Clear));
    clear.setVisibility(View.INVISIBLE);
    clear.setOnClickListener(v -> field.setText(""));
    row.addView(clear);
    addView(row);

    // Mood chips (Telegram's categories)
    HorizontalScrollView chipsScroll = new HorizontalScrollView(context);
    chipsScroll.setHorizontalScrollBarEnabled(false);
    chipsScroll.setOverScrollMode(OVER_SCROLL_NEVER);
    LinearLayout chips = new LinearLayout(context);
    chips.setOrientation(HORIZONTAL);
    chips.setPadding(Screen.dp(8f), Screen.dp(6f), Screen.dp(8f), Screen.dp(2f));
    chipsScroll.addView(chips);
    addView(chipsScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    tdlib.send(new TdApi.GetEmojiCategories(gifs ? new TdApi.EmojiCategoryTypeDefault() : new TdApi.EmojiCategoryTypeRegularStickers()), (categories, error) -> UI.post(() -> {
      if (categories == null) {
        return;
      }
      for (TdApi.EmojiCategory category : categories.categories) {
        if (category.isGreeting || !(category.source instanceof TdApi.EmojiCategorySourceSearch)) {
          continue;
        }
        final String[] emojis = ((TdApi.EmojiCategorySourceSearch) category.source).emojis;
        TextView chip = new TextView(context);
        chip.setText(category.name);
        chip.setTextColor(onSurface);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(Screen.dp(14f), 0, Screen.dp(14f), 0);
        android.graphics.drawable.GradientDrawable chipBg = new android.graphics.drawable.GradientDrawable();
        chipBg.setColor(chipFill);
        chipBg.setCornerRadius(Screen.dp(16f));
        chip.setBackground(chipBg);
        chip.setOnClickListener(v -> {
          field.setText(category.name);
          field.setSelection(field.length());
          searchCategory(category.name, emojis);
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(32f));
        params.rightMargin = Screen.dp(6f);
        chips.addView(chip, params);
      }
    }));

    FrameLayout resultsWrap = new FrameLayout(context);
    resultsWrap.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(CELL_DP) * 2 + Screen.dp(8f)));
    results = new RecyclerView(context);
    results.setItemAnimator(null);
    results.setOverScrollMode(OVER_SCROLL_NEVER);
    results.setPadding(Screen.dp(6f), Screen.dp(4f), Screen.dp(6f), Screen.dp(4f));
    results.setClipToPadding(false);
    final GridLayoutManager grid = new GridLayoutManager(context, 4);
    results.setLayoutManager(grid);
    results.setAdapter(adapter);
    results.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
      int columns = Math.max(3, (r - l - v.getPaddingLeft() - v.getPaddingRight()) / Screen.dp(CELL_DP));
      if (grid.getSpanCount() != columns) {
        grid.setSpanCount(columns);
      }
    });
    resultsWrap.addView(results, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    empty = new TextView(context);
    empty.setText(R.string.XgramEmojiSearchNone);
    empty.setTextColor(onSurfaceVariant);
    empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
    empty.setGravity(Gravity.CENTER);
    empty.setVisibility(View.GONE);
    resultsWrap.addView(empty, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    addView(resultsWrap);

    field.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged (CharSequence s, int start, int count, int after) { }

      @Override
      public void onTextChanged (CharSequence s, int start, int before, int count) { }

      @Override
      public void afterTextChanged (Editable s) {
        clear.setVisibility(s.length() > 0 ? View.VISIBLE : View.INVISIBLE);
        search(s.toString().trim());
      }
    });
    field.setOnEditorActionListener((v, actionId, event) -> {
      if (actionId == EditorInfo.IME_ACTION_SEARCH) {
        Keyboard.hide(field);
        return true;
      }
      return false;
    });
    if (gifs) {
      tdlib.send(new TdApi.SearchPublicChat(tdlib.getAnimationSearchBotUsername()), (chat, error) -> UI.post(() -> {
        if (chat != null && chat.type instanceof TdApi.ChatTypePrivate) {
          gifBotUserId = ((TdApi.ChatTypePrivate) chat.type).userId;
          search(query, true); // the trending GIFs before anything is typed
        }
      }));
    }
  }

  private static ImageView newIcon (Context context, int res, int color) {
    ImageView view = new ImageView(context);
    view.setScaleType(ImageView.ScaleType.CENTER);
    view.setImageResource(res);
    view.setColorFilter(color);
    view.setLayoutParams(new LinearLayout.LayoutParams(Screen.dp(FIELD_DP), Screen.dp(FIELD_DP)));
    view.setBackgroundResource(R.drawable.bg_btn_header);
    return view;
  }

  public boolean isGifs () {
    return gifs;
  }

  public void focus () {
    field.requestFocus();
    Keyboard.show(field);
  }

  public void hideKeyboard () {
    Keyboard.hide(field);
  }

  private void search (String text) {
    search(text, false);
  }

  private void search (String text, boolean force) {
    if (text.equals(query) && !force) {
      return;
    }
    query = text;
    handler.removeCallbacksAndMessages(null);
    final int id = ++requestId;
    handler.postDelayed(() -> run(id, text, null), force ? 0 : 300);
  }

  private void searchCategory (String name, String[] emojis) {
    query = name;
    handler.removeCallbacksAndMessages(null);
    final int id = ++requestId;
    run(id, name, emojis);
  }

  private void run (int id, String text, @Nullable String[] emojis) {
    if (gifs) {
      if (gifBotUserId == 0) {
        return;
      }
      tdlib.send(new TdApi.GetInlineQueryResults(gifBotUserId, host.chatId(), null, text, ""), (found, error) -> UI.post(() -> {
        if (id != requestId) {
          return;
        }
        List<Object> items = new ArrayList<>();
        if (found != null) {
          for (TdApi.InlineQueryResult result : found.results) {
            if (result instanceof TdApi.InlineQueryResultAnimation) {
              items.add(((TdApi.InlineQueryResultAnimation) result).animation);
            }
          }
        }
        setResults(items, !text.isEmpty());
      }));
    } else {
      if (text.isEmpty() && emojis == null) {
        setResults(new ArrayList<>(), false);
        return;
      }
      final String emojiQuery = emojis != null ? android.text.TextUtils.join("", emojis) : "";
      tdlib.send(new TdApi.SearchStickers(new TdApi.StickerTypeRegular(), emojiQuery, emojis != null ? "" : text, U.getInputLanguages(), 0, 100), (stickers, error) -> UI.post(() -> {
        if (id != requestId) {
          return;
        }
        List<Object> items = new ArrayList<>();
        if (stickers != null) {
          for (TdApi.Sticker sticker : stickers.stickers) {
            items.add(sticker);
          }
        }
        setResults(items, true);
      }));
    }
  }

  private void setResults (List<Object> items, boolean final_) {
    adapter.items.clear();
    adapter.items.addAll(items);
    adapter.notifyDataSetChanged();
    results.scrollToPosition(0);
    empty.setVisibility(items.isEmpty() && final_ ? View.VISIBLE : View.GONE);
  }

  private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    final ArrayList<Object> items = new ArrayList<>();

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
      Cell cell = new Cell(parent.getContext());
      cell.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(CELL_DP)));
      RecyclerView.ViewHolder holder = new RecyclerView.ViewHolder(cell) { };
      cell.setOnClickListener(v -> {
        final int position = holder.getBindingAdapterPosition();
        if (position == RecyclerView.NO_POSITION) {
          return;
        }
        Object item = items.get(position);
        if (item instanceof TdApi.Sticker) {
          TdApi.Sticker sticker = (TdApi.Sticker) item;
          host.onStickerPicked(v, new TGStickerObj(tdlib, sticker, null, sticker.fullType));
        } else if (item instanceof TdApi.Animation) {
          host.onGifPicked(v, (TdApi.Animation) item);
        }
      });
      return holder;
    }

    @Override
    public void onBindViewHolder (@NonNull RecyclerView.ViewHolder holder, int position) {
      ((Cell) holder.itemView).set(tdlib, items.get(position));
    }

    @Override
    public int getItemCount () {
      return items.size();
    }
  }

  /** A sticker (its picture, still) or a GIF (playing over its thumbnail). */
  @SuppressLint("ViewConstructor")
  private static final class Cell extends View {
    private final ImageReceiver preview;
    private final GifReceiver gif;

    Cell (Context context) {
      super(context);
      preview = new ImageReceiver(this, Screen.dp(6f));
      gif = new GifReceiver(this);
      setBackgroundResource(R.drawable.bg_btn_header);
    }

    void set (Tdlib tdlib, Object item) {
      if (item instanceof TdApi.Sticker) {
        TdApi.Sticker sticker = (TdApi.Sticker) item;
        TGStickerObj obj = new TGStickerObj(tdlib, sticker, null, sticker.fullType);
        preview.requestFile(obj.getImage());
        gif.requestFile(obj.getPreviewAnimation());
      } else if (item instanceof TdApi.Animation) {
        TdApi.Animation animation = (TdApi.Animation) item;
        ImageFile thumb = animation.thumbnail != null ? TD.toImageFile(tdlib, animation.thumbnail) : null;
        if (thumb != null) {
          thumb.setScaleType(ImageFile.CENTER_CROP);
        }
        preview.requestFile(thumb);
        GifFile file = new GifFile(tdlib, animation);
        file.setScaleType(ImageFile.CENTER_CROP);
        gif.requestFile(file);
      }
      invalidate();
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      preview.attach();
      gif.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      preview.detach();
      gif.detach();
    }

    @Override
    protected void onDraw (Canvas c) {
      final int pad = Screen.dp(3f);
      preview.setBounds(pad, pad, getWidth() - pad, getHeight() - pad);
      gif.setBounds(pad, pad, getWidth() - pad, getHeight() - pad);
      if (gif.needPlaceholder()) {
        preview.draw(c);
      }
      gif.draw(c);
    }
  }
}
