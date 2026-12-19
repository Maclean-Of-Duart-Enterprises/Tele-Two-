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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * XGram: stories, like official Telegram where Telegram X has none: a ring around the photo of a chat with active
 * stories (coloured while there is one you haven't seen), and its stories in the story viewer
 * ({@link com.fahadali.xgram.stories.XgramStoryViewer}), which marks each as seen once it's shown, unless ghost mode
 * hides it.
 */
public final class XgramStories {
  private XgramStories () { }

  public static boolean hasStories (Tdlib tdlib, long chatId) {
    if (!com.fahadali.xgram.XgramSettings.instance().showStories()) {
      return false; // Show stories off: no ring, the photo opens the chat, no profile item
    }
    final TdApi.ChatActiveStories stories = tdlib.chatActiveStories(chatId);
    return stories != null && stories.stories != null && stories.stories.length > 0;
  }

  public static boolean hasUnseen (Tdlib tdlib, long chatId) {
    final TdApi.ChatActiveStories stories = tdlib.chatActiveStories(chatId);
    if (stories == null || stories.stories == null) {
      return false;
    }
    for (TdApi.StoryInfo info : stories.stories) {
      if (info.storyId > stories.maxReadStoryId) {
        return true;
      }
    }
    return false;
  }

  /** Opens the chat's active stories in the story viewer, starting at the first one not seen yet. */
  public static void open (ViewController<?> c, long chatId) {
    open(c, chatId, null);
  }

  /**
   * Opens the chat's active stories in the story viewer, starting at the first one not seen yet; a sideways swipe goes
   * through the other chats of {@code chatOrder} (the stories row's order), each loaded when it's reached.
   */
  public static void open (ViewController<?> c, long chatId, @Nullable long[] chatOrder) {
    fetch(c.tdlib(), chatId, (active, stories) -> {
      if (c.isDestroyed()) {
        return;
      }
      if (stories.length == 0) {
        UI.showToast(R.string.XgramStoriesNone, android.widget.Toast.LENGTH_SHORT);
        return;
      }
      com.fahadali.xgram.stories.XgramStoryViewer.open(c, chatOrder, chatId, active, stories);
    });
  }

  /** Stories of a chat, as loaded: called on the UI thread; {@code stories} is empty when there are none. */
  public interface StoriesCallback {
    void onStories (@Nullable TdApi.ChatActiveStories active, @NonNull TdApi.Story[] stories);
  }

  /** Loads the chat's active stories (each one's content, GetStory), in their order. */
  public static void fetch (Tdlib tdlib, long chatId, StoriesCallback callback) {
    final TdApi.ChatActiveStories known = tdlib.chatActiveStories(chatId);
    if (known != null && known.stories != null && known.stories.length > 0) {
      fetchStories(tdlib, chatId, known, callback);
      return;
    }
    tdlib.send(new TdApi.GetChatActiveStories(chatId), (stories, error) -> {
      if (stories != null && stories.stories != null && stories.stories.length > 0) {
        fetchStories(tdlib, chatId, stories, callback);
      } else {
        UI.post(() -> callback.onStories(stories, new TdApi.Story[0]));
      }
    });
  }

  private static void fetchStories (Tdlib tdlib, long chatId, TdApi.ChatActiveStories active, StoriesCallback callback) {
    final int count = active.stories.length;
    final TdApi.Story[] stories = new TdApi.Story[count];
    final AtomicInteger left = new AtomicInteger(count);
    for (int i = 0; i < count; i++) {
      final int index = i;
      tdlib.send(new TdApi.GetStory(chatId, active.stories[i].storyId, false), (story, error) -> {
        stories[index] = story;
        if (left.decrementAndGet() == 0) {
          final TdApi.Story[] shown = compact(stories);
          UI.post(() -> callback.onStories(active, shown));
        }
      });
    }
  }

  /** The stories there is something to show of. */
  private static TdApi.Story[] compact (TdApi.Story[] stories) {
    int count = 0;
    for (TdApi.Story story : stories) {
      if (story != null && story.content != null) {
        count++;
      }
    }
    final TdApi.Story[] result = new TdApi.Story[count];
    int i = 0;
    for (TdApi.Story story : stories) {
      if (story != null && story.content != null) {
        result[i++] = story;
      }
    }
    return result;
  }

  // XGram: story stealth mode (Telegram Premium): the account's story views stay hidden, from a few minutes back until a
  // while ahead (Telegram's periods), then it rests for a while before it can be turned on again

  /** Turns stealth mode on (or finds it on) and opens the chat's stories. */
  public static void openStealth (ViewController<?> c, long chatId) {
    activateStealth(c.tdlib(), () -> c.runOnUiThreadOptional(() -> open(c, chatId)));
  }

  /** Turns stealth mode on; {@code after} runs once it's on (also when it already was). During the rest, says when. */
  public static void activateStealth (Tdlib tdlib, @Nullable Runnable after) {
    final int now = (int) tdlib.currentTime(java.util.concurrent.TimeUnit.SECONDS);
    final int activeUntil = tdlib.storyStealthModeActiveUntilDate();
    if (activeUntil > now) {
      UI.showToast(Lang.getString(R.string.XgramStealthOnUntil, Lang.time(activeUntil, java.util.concurrent.TimeUnit.SECONDS)), android.widget.Toast.LENGTH_SHORT);
      if (after != null) {
        after.run();
      }
      return;
    }
    final int cooldownUntil = tdlib.storyStealthModeCooldownUntilDate();
    if (cooldownUntil > now) {
      UI.showToast(Lang.getString(R.string.XgramStealthCooldown, Lang.time(cooldownUntil, java.util.concurrent.TimeUnit.SECONDS)), android.widget.Toast.LENGTH_SHORT);
      return;
    }
    tdlib.send(new TdApi.ActivateStoryStealthMode(), (ok, error) -> UI.post(() -> {
      if (error != null) {
        UI.showError(error);
        return;
      }
      final int until = tdlib.storyStealthModeActiveUntilDate();
      if (until > (int) tdlib.currentTime(java.util.concurrent.TimeUnit.SECONDS)) {
        UI.showToast(Lang.getString(R.string.XgramStealthOnUntil, Lang.time(until, java.util.concurrent.TimeUnit.SECONDS)), android.widget.Toast.LENGTH_SHORT);
      } else {
        UI.showToast(R.string.XgramStealthOn, android.widget.Toast.LENGTH_SHORT);
      }
      if (after != null) {
        after.run();
      }
    }));
  }

  /**
   * Who viewed your story (and how they reacted), newest first, in {@code c}. Picking one opens their chat from
   * {@code openFrom} (or {@code c}), after {@code beforeOpen} (the story viewer closes there).
   */
  public static void showViewers (ViewController<?> c, TdApi.Story story, @Nullable ViewController<?> openFrom, @Nullable Runnable beforeOpen) {
    c.tdlib().send(new TdApi.GetStoryInteractions(story.id, "", false, false, true, "", 100), (result, error) -> UI.post(() -> {
      if (error != null) {
        UI.showError(error);
        return;
      }
      if (result == null || result.interactions == null || result.interactions.length == 0) {
        UI.showToast(R.string.XgramStoryNoViewers, android.widget.Toast.LENGTH_SHORT);
        return;
      }
      final int count = result.interactions.length;
      final int[] ids = new int[count];
      final String[] names = new String[count];
      final TdApi.MessageSender[] senders = new TdApi.MessageSender[count];
      for (int i = 0; i < count; i++) {
        TdApi.StoryInteraction interaction = result.interactions[i];
        ids[i] = i + 1;
        senders[i] = interaction.actorId;
        String name = c.tdlib().senderName(interaction.actorId);
        if (interaction.type instanceof TdApi.StoryInteractionTypeView && ((TdApi.StoryInteractionTypeView) interaction.type).chosenReactionType instanceof TdApi.ReactionTypeEmoji) {
          name = ((TdApi.ReactionTypeEmoji) ((TdApi.StoryInteractionTypeView) interaction.type).chosenReactionType).emoji + " " + name;
        }
        names[i] = name;
      }
      c.showOptions(Lang.getString(R.string.XgramStoryViewersTitle, result.totalCount), ids, names, null, null, (v, id) -> {
        if (id >= 1 && id <= count && senders[id - 1] != null) {
          final ViewController<?> from = openFrom != null && !openFrom.isDestroyed() ? openFrom : c;
          if (beforeOpen != null) {
            beforeOpen.run();
          }
          from.tdlib().ui().openChat(from, senders[id - 1], null);
        }
        return true;
      });
    }));
  }

  /** A t.me/username/s/id link: that one story, in the story viewer. */
  public static void openLink (ViewController<?> c, String username, int storyId) {
    final Tdlib tdlib = c.tdlib();
    tdlib.send(new TdApi.SearchPublicChat(username), (chat, error) -> {
      if (error != null) {
        UI.showError(error);
        return;
      }
      tdlib.send(new TdApi.GetStory(chat.id, storyId, false), (story, storyError) -> {
        if (storyError != null) {
          UI.showError(storyError);
          return;
        }
        c.runOnUiThreadOptional(() -> {
          if (story == null || story.content == null) {
            UI.showToast(R.string.XgramStoriesNone, android.widget.Toast.LENGTH_SHORT);
            return;
          }
          // Ghost mode's "Ask before viewing stories" is asked in the viewer, once the story is on screen
          com.fahadali.xgram.stories.XgramStoryViewer.open(c, null, chat.id, null, new TdApi.Story[] {story});
        });
      });
    });
  }
}
