/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 10/09/2015 at 16:42
 */
package org.thunderdog.challegram.component.chat;

import android.content.res.Configuration;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;
import androidx.collection.LongSparseArray;
import androidx.core.os.CancellationSignal;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.drinkless.tdlib.Client;
import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.BuildConfig;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.data.TGMessageBotInfo;
import org.thunderdog.challegram.data.TGMessageVideo;
import org.thunderdog.challegram.data.ThreadInfo;
import org.thunderdog.challegram.mediaview.data.MediaItem;
import org.thunderdog.challegram.mediaview.data.MediaStack;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.player.TGPlayerController;
import org.thunderdog.challegram.telegram.ListManager;
import org.thunderdog.challegram.telegram.MessageEditListener;
import org.thunderdog.challegram.telegram.MessageListManager;
import org.thunderdog.challegram.telegram.MessageListener;
import org.thunderdog.challegram.telegram.MessageThreadListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibCache;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.telegram.TdlibMessageViewer;
import org.thunderdog.challegram.telegram.TdlibSettingsManager;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.PropertyId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.FeatureToggles;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.ui.SettingHolder;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.unsorted.Size;
import org.thunderdog.challegram.util.CancellableResultHandler;
import org.thunderdog.challegram.util.ScrollJumpCompensator;
import org.thunderdog.challegram.v.MessagesRecyclerView;
import org.thunderdog.challegram.widget.ForceTouchView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import me.vkryl.core.ArrayUtils;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.FutureBool;
import me.vkryl.core.lambda.RunnableData;
import tgx.td.ChatId;
import tgx.td.MessageId;
import tgx.td.Td;

public class MessagesManager implements Client.ResultHandler, MessagesSearchManager.Delegate,
  MessageListener, MessageEditListener, MessageThreadListener, Comparator<TGMessage>, TGPlayerController.PlayListBuilder, BaseActivity.PasscodeListener, TdlibCache.ChatMemberStatusChangeListener, TdlibSettingsManager.DismissMessageListener {
  private final MessagesController controller;
  private final Tdlib tdlib;
  private MessagesAdapter adapter;
  private LinearLayoutManager manager;
  private final RecyclerView.OnScrollListener listener;
  private final MessagesSearchManagerMiddleware searchMiddleware;

  private final MessagesLoader loader;
  private final MessageResize<TGMessage> messageResize =
    new MessageResize<>(new MessageResize.Messages<TGMessage>() {
    @Override
    public int getMessageTop (TGMessage message) {
      return MessagesManager.this.getMessageTop(message);
    }

    @Override
    public boolean setMessageTop (TGMessage message, int top) {
      return MessagesManager.this.setMessageTop(message, top);
    }

    @Override
    public boolean measureResize (TGMessage message, int finalHeight, MessageResizeRules rules) {
      return MessagesManager.this.measureResize(message, finalHeight, rules);
    }

    @Override
    public boolean findVisiblePart (TGMessage message, int[] range) {
      return MessagesManager.this.findVisiblePart(message, range);
    }

    @Override
    public ViewTreeObserver getViewTreeObserver () {
      return controller.getMessagesView().getViewTreeObserver();
    }

    @Override
    public String getLogName (TGMessage message) {
      return String.valueOf(message.getId());
    }

    @Override
    public String getLogEdges (TGMessage message) {
      final int top = getMessageTop(message);
      final boolean useBubbles = message.useBubbles();
      final int bubbleTop = top + (useBubbles ? message.getTopContentEdge() : 0);
      final int bottomEdge =
        useBubbles ? message.getBottomContentEdge() : message.getHeight();
      return bubbleTop + " " + (top + bottomEdge) + " view " + top + " " + message.getHeight();
    }
  });

  private String eventLogQuery;
  private long[] eventLogUserIds;
  private TdApi.ChatEventLogFilters eventLogFilters;

  private LongSparseArray<TdApi.ChatAdministrator> chatAdmins;

  private static final int TOP_PRELOAD_COUNT = 10;
  private static final int BOTTOM_PRELOAD_COUNT = 7;

  private boolean isScrolling;
  private boolean wasScrollByUser;
  private int userScrollActionsCount;

  public MessagesManager (final MessagesController controller) {
    this.controller = controller;
    controller.context().addPasscodeListener(this);
    this.tdlib = controller.tdlib();
    this.searchMiddleware = new MessagesSearchManagerMiddleware(tdlib);
    this.loader = new MessagesLoader(this, searchMiddleware);
    this.listener = new RecyclerView.OnScrollListener() {
      @Override
      public void onScrollStateChanged (RecyclerView recyclerView, int newState) {
        if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
          messageResize.setListDragged(true);
          controller.collapsePinnedMessagesBar(true);
          if (Settings.instance().needHideChatKeyboardOnScroll()) {
            controller.hideAllKeyboards();
          }
          userScrollActionsCount++;
          wasScrollByUser = true;
        }
        boolean isScrolling = newState != RecyclerView.SCROLL_STATE_IDLE;
        if (MessagesManager.this.isScrolling != isScrolling) {
          MessagesManager.this.isScrolling = isScrolling;
          if (!isScrolling) {
            viewMessages(true);
          }
        }
        if (newState == RecyclerView.SCROLL_STATE_IDLE) {
          messageResize.setListDragged(false);
          saveScrollPosition();
        }
        ((MessagesRecyclerView) recyclerView).setIsScrolling(newState != RecyclerView.SCROLL_STATE_IDLE);
      }

      @Override
      public void onScrolled (RecyclerView recyclerView, int dx, int dy) {
        viewMessages(true);
        if (dy != 0) {
          messageResize.onListScrolled(dy);
        }
        if (dy == 0) {
          saveScrollPositionOnLayout();
          ((MessagesRecyclerView) recyclerView).showDateForcely();
        }
        if (dy != 0 && !hasScrolled && loader.getChatId() != 0) {
          hasScrolled = true;
          controller.onInteractedWithContent();
          controller.onFirstChatScroll();
        }
        controller.context().reactionsOverlayManager().addOffset(0, -dy);
      }
    };

    this.useReactionBubblesValue = checkReactionBubbles();
    this.usedTranslateStyleMode = checkTranslateStyleMode();
  }

  public int getUserScrollActionsCount () {
    return userScrollActionsCount;
  }

  public int getKnownTotalMessageCount () {
    return loader.getKnownTotalMessageCount();
  }

  @Override
  public void onChatMemberStatusChange (long chatId, TdApi.ChatMember member) {
    tdlib.ui().post(() -> xgramRunAfterSlide(() -> { // XGram, frame drops: after the slide, in order with the admin list
      if (loader.getChatId() == chatId && chatAdmins != null && member.memberId.getConstructor() == TdApi.MessageSenderUser.CONSTRUCTOR) {
        final long userId = ((TdApi.MessageSenderUser) member.memberId).userId;
        int existingIndex = chatAdmins.indexOfKey(userId);
        TdApi.ChatAdministrator existingAdmin = existingIndex >= 0 ? chatAdmins.valueAt(existingIndex) : null;
        boolean changed = false;
        if (TD.isAdmin(member.status)) {
          if (existingIndex >= 0) {
            // Just update the title, if needed
            if (!StringUtils.equalsOrBothEmpty(existingAdmin.customTitle, member.tag)) {
              existingAdmin.customTitle = member.tag;
              changed = true;
            }
          } else {
            // Add admin
            boolean canBeEdited = member.status.getConstructor() == TdApi.ChatMemberStatusAdministrator.CONSTRUCTOR && ((TdApi.ChatMemberStatusAdministrator) member.status).canBeEdited;
            chatAdmins.put(userId, new TdApi.ChatAdministrator(userId, member.tag, TD.isCreator(member.status), canBeEdited));
            changed = true;
          }
        } else {
          if (existingIndex >= 0) {
            // Remove admin
            chatAdmins.removeAt(existingIndex);
            changed = true;
          }
        }
        if (changed) {
          updateAdministratorSigns();
        }
      }
    }));
  }

  public void setChatAdmins (TdApi.ChatAdministrators administrators) {
    LongSparseArray<TdApi.ChatAdministrator> chatAdmins = new LongSparseArray<>(administrators.administrators.length);
    for (TdApi.ChatAdministrator admin : administrators.administrators) {
      chatAdmins.put(admin.userId, admin);
    }
    this.chatAdmins = chatAdmins; // XGram: messages parsed from now on take the signs at once,
    xgramRunAfterSlide(this::updateAdministratorSigns); // the ones in the list once the chat has stopped sliding in (frame drops)
  }

  private void updateAdministratorSigns () {
    long adminUserId = 0;
    TdApi.ChatAdministrator administrator = null;
    for (int i = 0; i < adapter.getMessageCount(); i++) {
      TGMessage msg = adapter.getMessage(i);
      if (msg == null) {
        continue;
      }
      long userId = Td.getSenderUserId(msg.getMessage());
      if (adminUserId != userId) {
        administrator = chatAdmins != null ? chatAdmins.get(adminUserId = userId) : null;
      }
      msg.setAdministratorSign(administrator);
    }
  }

  // Utils used by TGMessage

  public final boolean isMessageSelected (long chatId, long messageId, TGMessage container) {
    return controller.isMessageSelected(chatId, messageId, container);
  }

  public float getSelectableFactor () {
    return controller.getSelectableFactor();
  }

  // Implementation

  public LongSparseArray<TdApi.ChatAdministrator> getChatAdmins () {
    return chatAdmins;
  }

  private int firstVisibleProtectedPosition = -1, lastVisibleProtectedPosition = -1;

  private void checkVisibleContentProtection (int first, int last) {
    switch (loader.getSpecialMode()) {
      case MessagesLoader.SPECIAL_MODE_NONE:
      case MessagesLoader.SPECIAL_MODE_SEARCH:
      case MessagesLoader.SPECIAL_MODE_SCHEDULED:
        break;
      case MessagesLoader.SPECIAL_MODE_EVENT_LOG:
      case MessagesLoader.SPECIAL_MODE_RESTRICTED:
        return;
    }

    if (firstVisibleProtectedPosition == first && lastVisibleProtectedPosition == last) {
      return;
    }

    firstVisibleProtectedPosition = first;
    lastVisibleProtectedPosition = last;

    boolean hasVisibleProtectedContent = false;

    for (int i = first; i <= last; i++) {
      View view = manager.findViewByPosition(i);
      if (view instanceof MessageProvider) {
        TGMessage message = ((MessageProvider) view).getMessage();
        if (message != null && !message.canBeSaved() && !message.isSponsoredMessage()) {
          hasVisibleProtectedContent = true;
          break;
        }
      }
    }

    setHasVisibleProtectedContent(hasVisibleProtectedContent);
  }

  public void viewMessages (boolean byScroll) {
    if (!byScroll && messageViewer != null) {
      messageViewer.run();
    }
    if (manager != null) {
      int first = manager.findFirstVisibleItemPosition();
      int last = manager.findLastVisibleItemPosition();

      if (first != -1 && last != -1) {
        boolean checkedMessages = viewDisplayedMessages(first, last);
        if (checkedMessages) {
          firstVisibleProtectedPosition = lastVisibleProtectedPosition = -1;
        } else {
          checkVisibleContentProtection(first, last);
        }
        if (isFocused && !(first - BOTTOM_PRELOAD_COUNT <= 0 && loader.loadMore(false)) && last + TOP_PRELOAD_COUNT >= adapter.getItemCount()) {
          loader.loadMore(true);
        }
        checkMessageThreadUnreadCounter(first);
      }
      checkScrollButton(first, last);
      checkMessageThreadHeaderPreview(last);

      controller.checkRoundVideo(first, last, true);
      com.fahadali.xgram.chats.XgramInlineVideo.onMessagesShown(controller); // XGram: Play videos in chat
    }
  }

  public void onViewportMeasure () {
    viewMessages(false);
    saveScrollPositionOnLayout();
  }

  private void saveScrollPositionOnLayout () {
    // A message whose height animates requests layout on each of its frames, so the position is
    // saved once, on the layout after its last frame
    if (!hasAnimatingHeight()) {
      saveScrollPosition();
    }
  }

  private boolean hasAnimatingHeight () {
    for (int i = 0; manager != null && i < manager.getChildCount(); i++) {
      final MessageView messageView = MessagesHolder.findMessageView(manager.getChildAt(i));
      final TGMessage message = messageView != null ? messageView.getMessage() : null;
      if (message != null && message.isAnimatingHeight()) {
        return true;
      }
    }
    return false;
  }

  private long lastViewedMentionMessageId;

  private boolean viewDisplayedMessages (int first, int last) {
    if (first == -1 || last == -1) {
      return false;
    }

    boolean headerVisible = false;
    boolean hasProtectedContent = false;

    for (int viewIndex = first; viewIndex <= last; viewIndex++) {
      View view = manager.findViewByPosition(viewIndex);
      TGMessage msg = view instanceof MessageProvider ? ((MessageProvider) view).getMessage() : null;
      if (msg != null && msg.getChatId() == loader.getChatId()) {
        if (!msg.canBeSaved() && !msg.isSponsoredMessage()) {
          hasProtectedContent = true;
        }
        if (isHeaderMessage(msg)) {
          headerVisible = true;
        }
      }
    }

    setHasVisibleProtectedContent(hasProtectedContent);
    setHeaderVisible(headerVisible);

    return true;
  }

  public interface MessageProvider extends TdlibUi.MessageProvider {
    TGMessage getMessage ();


    // MessageProvider

    @Override
    default boolean isSponsoredMessage () {
      TGMessage msg = getMessage();
      return msg != null && !msg.isFakeMessage() && msg.isSponsoredMessage();
    }

    @Override
    default TdApi.SponsoredMessage getVisibleSponsoredMessage () {
      TGMessage msg = getMessage();
      return msg != null && !msg.isFakeMessage() ? msg.getSponsoredMessage() : null;
    }

    @Override
    default boolean isMediaGroup () {
      TGMessage msg = getMessage();
      return msg != null && !msg.isFakeMessage() && msg.getCombinedMessageCount() > 1;
    }

    @Override
    default List<TdApi.Message> getVisibleMediaGroup () {
      TGMessage msg = getMessage();
      if (msg != null && !msg.isFakeMessage()) {
        return Arrays.asList(msg.getAllMessages());
      }
      return null;
    }

    @Override
    default TdApi.Message getVisibleMessage () {
      TGMessage msg = getMessage();
      return msg != null && !msg.isFakeMessage() ? msg.getMessage() : null;
    }

    @Override
    default long getVisibleChatId () {
      TGMessage msg = getMessage();
      return msg != null && !msg.isFakeMessage() ? msg.getChatId() : 0;
    }

    @Override
    default int getVisibleMessageFlags () {
      TGMessage msg = getMessage();
      if (msg != null && !msg.isFakeMessage()) {
        int flags;
        if (msg.isHot()) {
          flags = TdlibMessageViewer.Flags.NO_SCREENSHOT_NOTIFICATION;
        } else {
          flags = TdlibMessageViewer.Flags.NO_SENSITIVE_SCREENSHOT_NOTIFICATION;
        }
        if (msg.needRefreshViewCount()) {
          flags |= TdlibMessageViewer.Flags.REFRESH_INTERACTION_INFO;
        }
        return flags;
      }
      return 0;
    }
  }

  private boolean lastScrollToBottomVisible;

  private boolean isLastMessageSponsored () {
    TGMessage msg = adapter.getBottomMessage();
    return msg != null && msg.isSponsoredMessage();
  }

  private void checkScrollButton (int first, int last) {
    if (controller().inWallpaperPreviewMode())
      return;
    boolean hasMessages = getActiveMessageCount() > 0;
    boolean isVisible = hasMessages && first != -1 && last != -1 && first >= (isLastMessageSponsored() ? 1 : 0) && last < adapter.getMessageCount();
    if (isVisible) {
      isVisible = first >= 2;
      if (!isVisible) {
        int recyclerHeight = getRecyclerHeight();
        int checkHeight = recyclerHeight / 2;

        long sumHeight = 0;
        for (int i = 0; i < first; i++) {
          TGMessage msg = adapter.getMessage(i);
          if (msg != null && !msg.isSponsoredMessage()) {
            sumHeight += msg.getHeight();
            if (sumHeight >= checkHeight) {
              break;
            }
          }
        }
        View view = manager.findViewByPosition(first);
        if (view != null) {
          sumHeight += view.getBottom() - recyclerHeight;
        }
        isVisible = sumHeight >= checkHeight;
      }
    }
    lastScrollToBottomVisible = isVisible;
    checkScrollToBottomButton();
  }

  public void checkScrollToBottomButton () {
    controller.setScrollToBottomVisible(getActiveMessageCount() > 0 && (lastScrollToBottomVisible || loader.canLoadBottom() || hasReturnMessage()), isReturnAbove());
  }

  public void checkMessageThreadHeaderPreview (int last) {
    if (last == -1)
      return;
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread == null || !shouldShowThreadHeaderPreview())
      return;
    if (getActiveMessageCount() == 0) {
      controller.showHidePinnedMessage(false, null);
      return;
    }
    int messagePreviewHeight = SettingHolder.measureHeightForType(ListItem.TYPE_MESSAGE_PREVIEW);
    View view = manager.findViewByPosition(last);
    if (view == null || view.getTop() > messagePreviewHeight) {
      controller.showHidePinnedMessage(false, null);
      return;
    }
    TGMessage msg = view instanceof MessageProvider ? ((MessageProvider) view).getMessage() : null;
    int headerBottom = isHeaderMessage(msg) ? view.getBottom() : Integer.MIN_VALUE;
    boolean showHeaderPreview = headerBottom <= messagePreviewHeight;
    controller.showHidePinnedMessage(showHeaderPreview, messageThread.getOldestMessage());
  }

  /** XGram: newer messages exist below what is loaded (so this isn't the bottom of the chat). */
  public boolean xgramCanLoadBottom () {
    return loader.canLoadBottom();
  }

  public boolean shouldShowThreadHeaderPreview () {
    return loader.getMessageThread() != null && !inSpecialMode();
  }

  public void onCanLoadMoreBottomChanged () {
    checkScrollToBottomButton();
  }

  public void release () {
    controller.context().removePasscodeListener(this);
  }

  public void dismissPinnedMessage () {
    if (tdlib.isSelfChat(loader.getChatId()))
      return;
    long maxMessageId = maxPinnedMessageId();
    if (maxMessageId != 0) {
      tdlib.settings().dismissMessage(loader.getChatId(), maxMessageId);
      setPinnedMessagesAvailable(false);
    }
  }

  public long maxPinnedMessageId () {
    return pinnedMessages != null ? pinnedMessages.getMaxMessageId() : 0;
  }

  public int getPinnedMessageCount () {
    return pinnedMessages != null ? pinnedMessages.getTotalCount() : ListManager.COUNT_UNKNOWN;
  }

  private void checkPinnedMessages () {
    long chatId = loader.getChatId();
    setPinnedMessagesAvailable(pinnedMessages != null && pinnedMessages.isAvailable() &&
      !(tdlib.settings().isMessageDismissed(chatId, pinnedMessages.getMaxMessageId()) || tdlib.chatRestricted(chatId))
    );
  }

  @Override
  public void onPinnedMessageDismissed (long chatId, long messageId) {
    if (loader.getChatId() == chatId) {
      checkPinnedMessages();
    }
  }

  @Override
  public void onPinnedMessageRestored (long chatId) {
    if (loader.getChatId() == chatId) {
      checkPinnedMessages();
    }
  }

  public void restorePinnedMessage () {
    tdlib.settings().restorePinnedMessages(loader.getChatId());
    setPinnedMessagesAvailable(pinnedMessages != null && pinnedMessages.isAvailable());
  }

  public boolean canRestorePinnedMessage () {
    return pinnedMessages != null && pinnedMessages.isAvailable() && !pinnedMessagesAvailable;
  }

  public void destroy (ViewController<?> context) {
    com.fahadali.xgram.chats.XgramAutoTranslate.forget(this); // XGram: the chat's messages leave the auto-translate queue
    xgramResetSlide(); // XGram, frame drops: what waited for this chat's slide goes with the chat
    resetScroll();
    returnToMessageIds = null;
    returnToStates = null;
    returnState = null;
    highlightMode = 0;
    tdlib.settings().removePinnedMessageDismissListener(this);
    highlightMessageId = null;
    hasScrolled = false;
    lastViewedMentionMessageId = 0;
    lastViewedReactionMessageId = 0;
    chatAdmins = null;
    if (pinnedMessages != null) {
      if (xgramPinnedChatId != 0) {
        xgramWritePinnedCache(pinnedMessages, xgramPinnedChatId, xgramPinnedTopicKey); // XGram: the bar as it was, for the next open
      }
      pinnedMessages.performDestroy();
      pinnedMessages = null;
    }
    xgramPinnedChatId = 0; // XGram
    xgramPinnedSeeded = false; // XGram
    pinnedMessagesAvailable = false;
    hasVisibleProtectedContent = false;
    unsubscribeFromUpdates();
    mentionsHandler = null;
    reactionsHandler = null;
    closestMentions = null;
    closestUnreadReactions = null;
    final long chatId = loader.getChatId();
    if (chatId != 0) {
      if (Log.isEnabled(Log.TAG_MESSAGES_LOADER)) {
        Log.i(Log.TAG_MESSAGES_LOADER, "[DESTROY] chatId:%d", chatId);
      }
      tdlib.closeChat(chatId, context, true);
    }
    loader.destroy();
    resetSponsoredContext();
    messageViewer = null;
    adapter.clear(true);
    clearHeaderMessage();
    awaitingForPinnedMessages = false;
    wasScrollByUser = false;
  }

  public void checkItemAnimatorEnabled () {
    controller.getMessagesView().setMessageAnimatorEnabled(adapter.getMessageCount() > 0);
  }

  public MessagesAdapter getAdapter () {
    return adapter;
  }

  /** XGram: a message of the page the loader is parsing right now, before the adapter has it (null if none). */
  public @Nullable TdApi.Message xgramFindParsing (long chatId, long messageId) {
    return loader.xgramFindParsing(chatId, messageId);
  }

  public LinearLayoutManager getLayoutManager () {
    return manager;
  }

  public boolean isTotallyEmpty () {
    return !loader.canLoadBottom() && !loader.canLoadTop() && !loader.isLoading() && (adapter.getMessageCount() == 0); // FIXME bot startMessage
  }

  private boolean hasScrolled;

  public boolean hasScrolledSinceOpen () {
    return hasScrolled;
  }

  // Search

  public void openSearch (TdApi.Chat chat, String query, TdApi.MessageSender sender, TdApi.SearchMessagesFilter filter) {
    openSearch(chat, null, query, sender, filter);
  }

  // XGram: topicId narrows the search to one topic (Saved Messages by chat).
  public void openSearch (TdApi.Chat chat, @Nullable TdApi.MessageTopic topicId, String query, TdApi.MessageSender sender, TdApi.SearchMessagesFilter filter) {
    xgramResetSlide(); // XGram, frame drops: changes held for the chat shown before don't belong to the found messages
    loader.setChat(chat, null, topicId, MessagesLoader.SPECIAL_MODE_SEARCH, filter);
    loader.setSearchParameters(query, sender, filter);
    adapter.setChatType(chat.type);
    if (filter != null && Td.isPinnedFilter(filter)) {
      initPinned(chat.id, null, 1, 1);
    }
    if (highlightMessageId != null) {
      loadFromMessage(highlightMessageId, highlightMode, true);
    } else {
      loadFromStart();
    }
    subscribeForUpdates();
  }

  private boolean inSpecialMode () {
    return loader.getSpecialMode() != MessagesLoader.SPECIAL_MODE_NONE;
  }

  // Event log loader

  public boolean isEventLog () {
    return loader.getSpecialMode() == MessagesLoader.SPECIAL_MODE_EVENT_LOG;
  }

  public boolean isSearchPreview () {
    return loader.getSpecialMode() == MessagesLoader.SPECIAL_MODE_SEARCH;
  }

  public void openEventLog (TdApi.Chat chat) {
    xgramResetSlide(); // XGram, frame drops
    loader.setChat(chat, null, null, MessagesLoader.SPECIAL_MODE_EVENT_LOG, null);
    adapter.setChatType(chat.type);
    loadFromStart();
  }

  public void applyEventLogFilters (TdApi.ChatEventLogFilters filters, long[] userIds) {
    applyEventLogFilters(filters, eventLogQuery, userIds);
  }

  public void applyEventLogFilters (TdApi.ChatEventLogFilters filters, String query, long[] userIds) {
    if (!StringUtils.equalsOrBothEmpty(eventLogQuery, query) || !Td.equalsTo(eventLogFilters, filters) || !ArrayUtils.equalsSorted(this.eventLogUserIds, userIds)) {
      this.eventLogQuery = query;
      this.eventLogFilters = filters;
      this.eventLogUserIds = userIds;
      controller.checkEventLogSubtitle(!StringUtils.isEmpty(eventLogQuery) || userIds != null || !TD.isAll(filters));
      loadFromStart();
    }
  }

  public String getEventLogQuery () {
    return eventLogQuery;
  }

  public long[] getEventLogUserIds () {
    return eventLogUserIds;
  }

  public TdApi.ChatEventLogFilters getEventLogFilters () {
    return eventLogFilters;
  }

  // Chat messages loader

  private MessageListManager pinnedMessages;
  private final MessageListManager.MaxMessageIdListener pinnedMessageAvailabilityChangeListener = new MessageListManager.MaxMessageIdListener() {
    @Override
    public void onMaxMessageIdChanged (ListManager<TdApi.Message> list, long maxMessageId) {
      if (maxMessageId != 0) {
        long chatId = loader.getChatId();
        setPinnedMessagesAvailable(!(tdlib.settings().isMessageDismissed(chatId, maxMessageId) || tdlib.chatRestricted(chatId)));
      } else if (!list.isAvailable()) {
        setPinnedMessagesAvailable(false);
      }
    }
  };
  private final MessageListManager.ChangeListener pinnedMessageListener = new MessageListManager.ChangeListener() {
    @Override
    public void onAvailabilityChanged (ListManager<TdApi.Message> list, boolean isAvailable) {
      long chatId = loader.getChatId();
      if (!isAvailable || !(tdlib.settings().hasDismissedMessages(chatId) || tdlib.chatRestricted(chatId))) {
        // Either list became unavailable,
        // or it has no dismissed pinned messages
        setPinnedMessagesAvailable(isAvailable);
      }
    }
  };

  private boolean pinnedMessagesAvailable;

  private void setPinnedMessagesAvailable (boolean areAvailable) {
    if (this.pinnedMessagesAvailable != areAvailable) {
      this.pinnedMessagesAvailable = areAvailable;
      controller.showHidePinnedMessages(areAvailable, pinnedMessages);
    }
  }

  // XGram: the pinned bar of a chat or forum topic comes from XgramPinnedCache: shown at once while the chat is set up,
  // before it slides in (laid out in the still frame, part of the screen's layer, no pop-in mid-slide), and loaded again
  // once the chat has focus (xgramOnFocusPinned), where only what changed moves. The live list writes the cache whenever
  // it changes and before it goes (destroy). Not used for a restricted chat, nor when its newest message is dismissed.
  private long xgramPinnedChatId, xgramPinnedTopicKey; // what the current list writes to (chat 0: nothing)
  private boolean xgramPinnedSeeded; // the current list came from the cache and has not loaded again yet

  private void xgramUseCachedPinned (long chatId, @Nullable TdApi.MessageTopic topicId) {
    final MessageListManager list = this.pinnedMessages;
    if (list == null || chatId == 0) {
      return;
    }
    final long topicKey = com.fahadali.xgram.chats.XgramPinnedCache.topicKey(topicId);
    this.xgramPinnedChatId = chatId;
    this.xgramPinnedTopicKey = topicKey;
    list.addChangeListener(new MessageListManager.ChangeListener() {
      @Override
      public void onListChanged (ListManager<TdApi.Message> changedList) {
        xgramWritePinnedCache(list, chatId, topicKey);
      }

      @Override
      public void onTotalCountChanged (ListManager<TdApi.Message> changedList, int totalCount) {
        xgramWritePinnedCache(list, chatId, topicKey);
      }
    });
    com.fahadali.xgram.chats.XgramPinnedCache.Entry entry = com.fahadali.xgram.chats.XgramPinnedCache.get(tdlib, chatId, topicKey);
    if (entry == null || tdlib.chatRestricted(chatId) || tdlib.settings().isMessageDismissed(chatId, entry.newestMessageId())) {
      return;
    }
    if (!list.xgramSeedFrom(com.fahadali.xgram.chats.XgramPinnedCache.messagesOf(entry), entry.totalCount)) {
      return;
    }
    this.pinnedMessagesAvailable = true;
    controller.showHidePinnedMessages(true, list, true);
    if (controller.isFocused()) {
      list.xgramRevalidate(); // nothing slides in (a forum tab switch): load again now
    } else {
      xgramPinnedSeeded = true;
    }
  }

  private void xgramWritePinnedCache (MessageListManager list, long chatId, long topicKey) {
    if (pinnedMessages == list && list.hasReceivedInitialChunk()) {
      com.fahadali.xgram.chats.XgramPinnedCache.put(tdlib, chatId, topicKey, list);
    }
  }

  /** XGram: the chat got focus (its slide is over): a pinned list from the cache loads again and takes the changes. */
  public void xgramOnFocusPinned () {
    if (xgramPinnedSeeded) {
      xgramPinnedSeeded = false;
      if (pinnedMessages != null) {
        pinnedMessages.xgramRevalidate();
      }
    }
  }

  /** XGram: the pinned list the bar should show (null when there is none). */
  public @Nullable MessageListManager xgramPinnedList () {
    return pinnedMessages;
  }

  private void initPinned (long chatId, @Nullable TdApi.MessageTopic topicId, int initialLoadCount, int loadCount) {
    xgramPinnedChatId = 0; // XGram: a new list writes the cache only when xgramUseCachedPinned says so
    xgramPinnedSeeded = false; // XGram
    // XGram: inside a forum topic, only the topic's pinned messages.
    this.pinnedMessages = new MessageListManager(tdlib, initialLoadCount, loadCount, pinnedMessageListener, chatId, 0, topicId instanceof TdApi.MessageTopicForum ? topicId : null, null, null, new TdApi.SearchMessagesFilterPinned());
    this.pinnedMessages.addMaxMessageIdListener(pinnedMessageAvailabilityChangeListener);
    this.pinnedMessages.addChangeListener(new MessageListManager.ChangeListener() {
      @Override
      public void onInitialChunkLoaded (ListManager<TdApi.Message> list) {
        tdlib.ui().post(() -> {
          if (pinnedMessages == list && awaitingForPinnedMessages) {
            awaitingForPinnedMessages = false;
            controller.executeScheduledAnimation();
          }
        });
      }
    });
    tdlib.settings().addPinnedMessageDismissListener(this);
  }

  public void openChat (TdApi.Chat chat, @Nullable ThreadInfo messageThread, @Nullable TdApi.MessageTopic topicId, TdApi.SearchMessagesFilter filter, MessagesController context, boolean areScheduled, boolean needPinnedMessages) {
    xgramResetSlide(); // XGram, frame drops: what waited for the previous chat's slide goes with it
    if (!controller.isFocused()) {
      xgramArmSlide(); // XGram: this chat is set up to slide in (a forum tab switch happens in a focused chat: no slide)
    }
    if (chat.id != 0) {
      if (Log.isEnabled(Log.TAG_MESSAGES_LOADER)) {
        Log.i(Log.TAG_MESSAGES_LOADER, "[CREATE] chatId:%d", chat.id);
      }
      tdlib.openChat(chat.id, context);
      // readOneShot = true;
    }
    if (chat.id != 0 && messageThread == null && !areScheduled && needPinnedMessages) {
      initPinned(chat.id, topicId, com.fahadali.xgram.chats.XgramPinnedCache.MAX_MESSAGES /*10*/, 50);
      xgramUseCachedPinned(chat.id, topicId); // XGram: the pinned bar from the cache, at once
    } else {
      this.pinnedMessages = null;
    }
    if (!areScheduled && tdlib.chatRestricted(chat)) {
      loader.setChat(chat, messageThread, topicId, MessagesLoader.SPECIAL_MODE_RESTRICTED, null);
      clearHeaderMessage();
      adapter.setChatType(chat.type);
      loadFromStart();
    } else {
      loader.setChat(chat, messageThread, topicId, areScheduled ? MessagesLoader.SPECIAL_MODE_SCHEDULED : MessagesLoader.SPECIAL_MODE_NONE, filter);
      clearHeaderMessage();
      adapter.setChatType(chat.type);
      if (highlightMessageId != null) {
        loadFromMessage(highlightMessageId, highlightMode, true);
      } else {
        loadFromStart();
      }
    }
    messageViewer = tdlib.ui().attachViewportToRecyclerView(loader.viewport(), controller.getMessagesView(), new TdlibUi.MessageViewCallback() {
      @Override
      public void onSponsoredMessageViewed (TdlibMessageViewer.Viewport viewport, View view, TdApi.SponsoredMessage sponsoredMessage, long flags, long viewId, boolean allowRequest) {
        MessageProvider provider = (MessageProvider) view;
        provider.getMessage().markAsViewed();
      }

      @Override
      public boolean isMessageContentVisible (TdlibMessageViewer.Viewport viewport, View view) {
        if (inSpecialMode()) {
          return true;
        }
        MessageProvider provider = (MessageProvider) view;
        if ((Config.TEST_MULTI_SPONSORED_MESSAGES || BuildConfig.DEBUG) && provider.isSponsoredMessage()) {
          return false;
        }
        ViewGroup parent = (ViewGroup) view.getParent();
        int bottomEdge = parent.getMeasuredHeight() - parent.getPaddingBottom() - getExtraScrollSpacing();
        int top = view.getTop() + provider.getMessage().getTopContentEdge();
        int visibleHeight = bottomEdge - top;
        return visibleHeight > 0 && (!provider.isSponsoredMessage() || visibleHeight >= Screen.dp(12f));
      }

      @Override
      public boolean onMessageViewed (TdlibMessageViewer.Viewport viewport, View view, TdApi.Message message, long flags, long viewId, boolean allowRequest) {
        if (inSpecialMode() || !allowRequest)
          return false;
        if (!controller.isInForceTouchMode() && com.fahadali.xgram.ghost.XgramGhost.dontReadMessages(tdlib, message.chatId)) {
          // XGram: ghost mode, the chat looks read on this device only.
          com.fahadali.xgram.ghost.XgramLocalRead.onMessageViewed(tdlib, message);
        }
        MessageProvider provider = (MessageProvider) view;
        TGMessage msg = provider.getMessage();
        if (msg.markAsViewed() || msg.containsUnreadReactions()) {
          long messageId = msg.getBiggestId();
          if (msg.containsUnreadMention() && messageId > lastViewedMentionMessageId) {
            lastViewedMentionMessageId = messageId;
          }
          if (msg.containsUnreadReactions() && messageId > lastViewedReactionMessageId) {
            lastViewedReactionMessageId = messageId;
          }
          return true;
        }
        return false;
      }

      @Override
      public boolean needForceRead (TdlibMessageViewer.Viewport viewport) {
        return canRead();
      }

      @Override
      public boolean allowViewRequest (TdlibMessageViewer.Viewport viewport) {
        return isFocused;
      }
    });
    subscribeForUpdates();
    this.useReactionBubblesValue = checkReactionBubbles();
    this.xgramAutoTranslate = com.fahadali.xgram.chats.XgramAutoTranslate.appliesTo(controller, chat.id); // XGram
    this.xgramAutoTranslateTarget = com.fahadali.xgram.chats.XgramAutoTranslate.targetLanguage();
    this.usedTranslateStyleMode = checkTranslateStyleMode();
    this.wasScrollByUser = false;
  }

  public void loadPreview () {
    loadPreviewMessages();
  }

  public void resetByMessage (MessageId highlightMessageId, int highlightMode) {
    clearHeaderMessage();
    this.highlightMessageId = highlightMessageId;
    this.highlightMode = highlightMode;
    loadFromMessage(highlightMessageId, highlightMode, false);
  }

  public void loadFromStart () {
    loadFromStart(new MessageId(loader.getChatId(), 0), null);
  }

  public boolean hasReturnMessage () {
    return highlightMessageId != null && returnToMessageIds != null && returnToMessageIds.length > 0;
  }

  private void revokeReturnMessages () {
    if (hasReturnMessage()) {
      returnToMessageIds = null;
      returnToStates = null;
      saveScrollPosition();
    }
  }

  private boolean isReturnAbove () {
    if (!hasReturnMessage())
      return false;
    long messageId = returnToMessageIds[returnToMessageIds.length - 1];
    int index = adapter.indexOfMessageContainer(messageId);
    if (index == -1) {
      TGMessage message = findTopMessage();
      return message != null && message.getSmallestId() > messageId;
    }

    TGMessage scrollMessage = adapter.getMessage(index);

    final int width = getRecyclerWidth();
    int height = getTargetHeight();

    xgramLayoutForScroll(scrollMessage, width);
    int fullHeight = scrollMessage.getHeight();

    /*if (fullHeight > height - offset) {
      height -= offset;
    }*/

    final Settings.MessageState state = Settings.MessageState.find(returnToStates, messageId);
    int actualOffset = state != null ? state.offsetPixels - scrollMessage.getExtraPadding() :
      height / 2 - fullHeight / 2 + scrollMessage.findTopEdge();

    int scrollBy = calculateScrollBy(index, actualOffset);

    return scrollBy < 0;
  }

  public void scrollToStart (boolean force) {
    if (inSpecialMode()) {
      stopScroll();
      scrollToBottom(false);
      return;
    }
    if (hasReturnMessage() && !force) {
      returnState = Settings.MessageState.find(
        returnToStates,
        returnToMessageIds[returnToMessageIds.length - 1]
      );
      highlightMessage(new MessageId(highlightMessageId.getChatId(), returnToMessageIds[returnToMessageIds.length - 1]),
        HIGHLIGHT_MODE_NORMAL,
        returnToMessageIds.length == 1 ? null : ArrayUtils.removeElement(returnToMessageIds, returnToMessageIds.length - 1),
        true
      );
      return;
    }
    if (force) {
      revokeReturnMessages();
    }

    stopScroll();
    if (loader.canLoadBottom()) {
      loadFromStart();
    } else {
      scrollToBottom(true);
    }
    wasScrollByUser = false;
  }

  public TGMessage findTopMessage () {
    int i = manager.findLastVisibleItemPosition();
    if (i != -1) {
      return adapter.getMessage(i);
    }
    return null;
  }

  public TGMessage findBottomMessage () {
    int i = manager.findFirstCompletelyVisibleItemPosition();
    if (i == -1) {
      i = manager.findFirstVisibleItemPosition();
    }
    if (i != -1) {
      return adapter.getMessage(i);
    }
    return null;
  }

  // XGram M3E: the "New messages" divider fades out a moment after the chat is read, once it has been seen
  private static final long XGRAM_UNREAD_FADE_DELAY_MS = 2000L;
  private final Runnable xgramFadeUnreadDivider = () -> {
    if (adapter == null) {
      return;
    }
    int index = indexOfFirstUnreadMessage();
    TGMessage message = index != -1 ? adapter.getMessage(index) : null;
    if (message != null) {
      message.xgramFadeOutUnreadBadge();
    }
  };

  /** XGram: the chat (not a thread or a forum topic, which keep their own counts) has no unread messages left. Main thread. */
  public void xgramOnChatRead () {
    if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled() || loader.xgramTopicKey() != null || controller.isInForceTouchMode()) {
      return;
    }
    UI.removePendingRunnable(xgramFadeUnreadDivider);
    UI.post(xgramFadeUnreadDivider, XGRAM_UNREAD_FADE_DELAY_MS);
  }

  public int indexOfFirstUnreadMessage () {
    if (adapter.getMessageCount() > 0) {
      for (int i = 0; i < adapter.getMessageCount(); i++) {
        TGMessage message = adapter.getMessage(i);
        if (message.hasUnreadBadge()) {
          return i;
        }
      }
    }
    return -1;
  }

  public void resetScroll () {
    scrollToPositionWithOffsetImpl(0, 0);
    stopScroll();
  }

  public long calculateScrollingDistance () {
    int firstVisibleItemPosition = manager.findFirstVisibleItemPosition();
    long totalScrollBottom = 0;
    View view = manager.findViewByPosition(firstVisibleItemPosition);
    if (view != null) {
      totalScrollBottom = view.getBottom() - manager.getHeight();
    }

    int i = 0;
    while (i < firstVisibleItemPosition) {
      TGMessage msg = adapter.getMessage(i);
      if (msg != null) {
        int messageHeight = msg.getHeight();
        totalScrollBottom += messageHeight;
      }
      i++;
    }
    return totalScrollBottom;
  }

  private void scrollToBottom (boolean smooth) {
    stopScroll();
    if (!Config.SMOOTH_SCROLL_TO_BOTTOM_ENABLED || !smooth) {
      if (adapter.getBottomMessage() != null && adapter.getBottomMessage().isSponsoredMessage()) {
        controller.setScrollToBottomVisible(false, false, false);
        if (controller.canWriteMessages()) {
          scrollToPositionImpl(1);
        } else {
          scrollToPositionWithOffsetImpl(1, getExtraScrollSpacing());
        }
      } else {
        scrollToPositionWithOffsetImpl(0, 0);
      }
    } else {
      boolean needScrollBy = false;
      if (adapter.getMessage(0) != null) {
        TGMessage msg = adapter.getMessage(0);
        xgramLayoutForScroll(msg, getRecyclerWidth());
        needScrollBy = msg.getHeight() > getRecyclerHeight(); // FIXME this is needed, because smoothScrollToPosition does not take to the bottom of the last message.
      }
      if (needScrollBy) {
        // scrollToPositionWithOffset(0, 0, true);
        scrollToPositionWithOffsetImpl(0, 0);
      } else {
        controller.getMessagesView().smoothScrollToPosition(0);
      }
    }
  }

  public MessagesController controller () {
    return controller;
  }

  private boolean isDemoGroupChat;
  private LongSparseArray<TdApi.User> demoParticipants;

  public void setDemoParticipants (LongSparseArray<TdApi.User> participants, boolean isGroupChat) {
    this.demoParticipants = participants;
    this.isDemoGroupChat = isGroupChat;
  }

  public TdApi.User demoParticipant (long userId) {
    return demoParticipants != null ? demoParticipants.get(userId) : null;
  }

  public boolean isDemoGroupChat () {
    return isDemoGroupChat;
  }

  public boolean useBubbles () {
    TdlibSettingsManager settings = controller().tdlib().settings();
    return (loader.isChannel() ? !settings.forcePlainModeInChannels() : settings.useBubbles()) || controller.inWallpaperMode();
  }

  private boolean useReactionBubblesValue;
  private boolean checkReactionBubbles () {
    if (tdlib.isUserChat(loader.getChatId())) {
      return false;
    }

    if (loader.isChannel() && Settings.instance().getBigReactionsInChannels()) {
      return true;
    }

    if (!loader.isChannel() && Settings.instance().getBigReactionsInChats()) {
      return true;
    }

    return false;
  }

  public boolean useReactionBubbles () {
    return useReactionBubblesValue;
  }

  private int usedTranslateStyleMode;
  private int checkTranslateStyleMode () {
    // XGram: a chat set to auto-translate shows translations Inline, whatever the translation style
    return xgramAutoTranslate ? Settings.TRANSLATE_MODE_INLINE : Settings.instance().getChatTranslateMode();
  }

  public int getUsedTranslateStyleMode () {
    return usedTranslateStyleMode;
  }

  private boolean xgramAutoTranslate;

  /** XGram: incoming messages of this chat are translated as they show up. */
  public boolean xgramAutoTranslate () {
    return xgramAutoTranslate;
  }

  /** XGram: after the chat's auto-translate was turned on or off, or "Translate to" changed. Returns whether it changed here. */
  public boolean xgramCheckAutoTranslate () {
    long chatId = loader.getChatId();
    boolean autoTranslate = chatId != 0 && com.fahadali.xgram.chats.XgramAutoTranslate.appliesTo(controller, chatId);
    String target = com.fahadali.xgram.chats.XgramAutoTranslate.targetLanguage();
    boolean targetChanged = autoTranslate && xgramAutoTranslate && !StringUtils.equalsOrBothEmpty(target, xgramAutoTranslateTarget);
    xgramAutoTranslateTarget = target;
    if (autoTranslate == xgramAutoTranslate && !targetChanged) {
      return false;
    }
    if (targetChanged) {
      // the messages translated to the old language, and those skipped for being in it, are translated again
      com.fahadali.xgram.chats.XgramAutoTranslate.onChatChanged(adapter.getItems(), false);
    }
    xgramAutoTranslate = autoTranslate;
    usedTranslateStyleMode = checkTranslateStyleMode();
    com.fahadali.xgram.chats.XgramAutoTranslate.onChatChanged(adapter.getItems(), autoTranslate);
    rebuildLayouts();
    return true;
  }

  private String xgramAutoTranslateTarget;

  @Nullable
  @Override
  public TGPlayerController.PlayList buildPlayList (TdApi.Message fromMessage) {
    if (loader.getChatId() != fromMessage.chatId) {
      return null;
    }

    int position = adapter.indexOfMessageContainer(fromMessage.id);
    if (position == -1) {
      return null;
    }
    TGMessage mainContainer = adapter.getMessage(position);

    @TdApi.MessageContent.Constructors final int contentType = fromMessage.content.getConstructor();
    ArrayList<TdApi.Message> out = new ArrayList<>();

    final int count = adapter.getMessageCount();

    RunnableData<TdApi.Message> messageCallback = message -> {
      if (filterMedia(message, contentType)) {
        out.add(message);
      }
    };

    // Grab all previous songs
    for (int i = count - 1; i > position; i--) {
      TGMessage container = adapter.getMessage(i);
      if (container != null) {
        container.iterate(messageCallback, false);
      }
    }

    // Grab current songs
    AtomicInteger originIndex = new AtomicInteger(-1);
    mainContainer.iterate(message -> {
      if (message.id == fromMessage.id) {
        originIndex.set(out.size());
      }
      messageCallback.runWithData(message);
    }, false);
    if (originIndex.get() == -1)
      throw new IllegalStateException();

    // Grab all next songs

    for (int i = position - 1; i >= 0; i--) {
      TGMessage container = adapter.getMessage(i);
      if (container != null) {
        container.iterate(messageCallback, false);
      }
    }

    if (out.size() == 1) {
      return null;
    }

    return new TGPlayerController.PlayList(out, originIndex.get());
  }

  @Override
  public boolean wouldReusePlayList (TdApi.Message fromMessage, boolean isReverse, boolean hasAltered, List<TdApi.Message> trackList, long playListChatId) {
    return playListChatId != 0 && playListChatId == fromMessage.chatId && !isReverse;
  }

  private boolean filterMedia (TdApi.Message message, int contentType) {
    return !TD.isSelfDestructTypeImmediately(message) && !tdlib.messageSending(message) && contentType == message.content.getConstructor();
  }

  @Override
  public void onResult (final TdApi.Object object) {
    if (object.getConstructor() != TdApi.Ok.CONSTRUCTOR) {
      tdlib.ui().post(() -> {
        if (UI.getCurrentStackItem() == controller) {
          UI.showToast("open/close chat failed " + object.toString(), Toast.LENGTH_LONG);
        }
      });
    }
  }

  // Private Loaders

  private void loadFromStart (MessageId fromId, TGMessage startMessage) {
    adapter.reset(startMessage);
    scrollToPositionWithOffsetImpl(0, 0);
    loader.loadFromStart(fromId);
    viewMessages(false);
  }

  private void loadFromMessage (MessageId messageId, int highlightMode, boolean force) {
    if (force) {
      adapter.reset(null);
    }
    loader.loadFromMessage(messageId, highlightMode, force);
    viewMessages(false);
  }

  private void loadPreviewMessages () {
    loader.loadPreviewMessages();
  }

  // Displays

  public void onNetworkRequestSent () {
    onChatAwaitFinish();
  }

  public void ensureContentHeight () {
    if (isSlideRunning()) {
      xgramEnsureHeightPostponed = true; // XGram, frame drops: checked again (and more history asked for) once the chat has focus
      return;
    }
    final int count = adapter.getMessageCount();
    if (count > 0 && (loader.canLoadTop() || loader.canLoadBottom())) {
      long messagesHeight = 0;
      for (int i = 0; i < count; i++) {
        messagesHeight += adapter.getMessage(i).getHeight();
      }
      if (messagesHeight < getRecyclerHeight()) {
        loader.loadMoreInAnyDirection();
      }
    }
  }

  private List<TdApi.Message> sentMessages;

  public void setSentMessages (List<TdApi.Message> sentMessages) {
    this.sentMessages = sentMessages;
  }

  @UiThread
  public void addSentMessages (List<TGMessage> messages) {
    if (messages != null) {
      for (TGMessage msg : messages) {
        if (msg != null)
          updateNewMessage(msg);
      }
    }
  }

  @WorkerThread
  private int indexOfSentMessage (long chatId, long messageId) {
    if (sentMessages != null && !sentMessages.isEmpty()) {
      int i = 0;
      for (TdApi.Message message : sentMessages) {
        if (message.chatId == chatId && message.id == messageId)
          return i;
        i++;
      }
    }
    return -1;
  }

  private boolean awaitingForPinnedMessages;

  private void onChatAwaitFinish () {
    // FIXME once TDLib will have onlyLocal flag in SearchChatMessages query
    boolean pinnedReceived = true; // pinnedMessages == null || pinnedMessages.hasReceivedInitialChunk();
    if (pinnedReceived) {
      controller.executeScheduledAnimation();
    } else {
      awaitingForPinnedMessages = true;
    }
  }

  // XGram, frame drops: while a chat slides in, its screen is a hardware layer, and anything that changes the list
  // re-renders the whole layer on every frame (stutter at 120 Hz). The slide runs from the moment the open's scheduled
  // animation is released (the first page is in, or the open's timeout passed; also a navigation that didn't wait)
  // until the chat gets focus (MessagesController#onFocus). Meanwhile what would change the chat (new messages, edits,
  // deletions, reactions, read state, more history, admin signs, the bot info header) waits in xgramSlideQueue in the
  // order it came, and is applied in one batch in the frame after the chat got focus (xgramOnSlideEnd, or earlier when
  // another change comes first); history asked for meanwhile is asked for then. Only the first page the open waits for
  // (MessagesLoader.MODE_INITIAL) is never held. The queue goes
  // with the chat: destroy, or another chat, topic or search opened in this screen.
  private boolean xgramSlideStarted; // the open's slide was released, and the chat hasn't had focus since
  private int xgramSlideSerial; // which open the animation-ready listener belongs to
  private final ArrayList<Runnable> xgramSlideQueue = new ArrayList<>();
  private final ArrayList<TGMessage> xgramSlideQueuedMessages = new ArrayList<>(); // new messages waiting in the queue, never shown
  private boolean xgramLoadPostponed, xgramLoadPostponedTop, xgramLoadPostponedLocal;
  private int xgramLoadPostponedCount;
  private boolean xgramEnsureHeightPostponed;

  /** XGram: the chat is set up to slide in; the gate opens when the navigation releases the slide (executeAnimationReadyListeners). */
  private void xgramArmSlide () {
    final int serial = ++xgramSlideSerial;
    controller.postOnAnimationReady(() -> {
      if (serial == xgramSlideSerial && !controller.isFocused() && !controller.isDestroyed()) {
        xgramSlideStarted = true;
      }
    });
  }

  /**
   * XGram, frame drops: the chat slides in right now (between the release of its open's slide and its focus), so its
   * content must not change. Also false once the navigation stopped animating without a focus, and off the UI thread.
   * Not attached to the navigation yet counts as sliding: that is the moment between the release and the attach.
   */
  public boolean isSlideRunning () {
    if (!xgramSlideStarted || !UI.inUiThread() || controller.isFocused() || controller.isDestroyed()) {
      return false;
    }
    org.thunderdog.challegram.navigation.NavigationController navigation = controller.navigationController();
    return navigation == null || navigation.isAnimating();
  }

  /**
   * XGram, frame drops: {@code change} waits for the end of the slide when it runs (true: the caller stops there).
   * Otherwise what still waits is applied first, so nothing is reordered, and the caller goes on (false).
   */
  public boolean xgramDeferWhileSliding (Runnable change) {
    if (isSlideRunning()) {
      xgramSlideQueue.add(change);
      return true;
    }
    if (xgramSlideStarted && UI.inUiThread()) {
      // the slide is over before xgramOnSlideEnd was called (it ended without a focus, or the chat has focus and the
      // frame that calls it hasn't come yet): what waited goes first
      xgramOnSlideEnd();
    }
    return false;
  }

  /** XGram: runs {@code change} now, or after the slide when it runs (see {@link #xgramDeferWhileSliding}). */
  public void xgramRunAfterSlide (Runnable change) {
    if (!xgramDeferWhileSliding(change)) {
      change.run();
    }
  }

  /** XGram: called by MessagesLoader instead of loading more history while the chat slides in (the first postponed request is kept). */
  void xgramPostponeLoad (boolean fromTop, int count, boolean onlyLocal) {
    if (!xgramLoadPostponed) {
      xgramLoadPostponed = true;
      xgramLoadPostponedTop = fromTop;
      xgramLoadPostponedCount = count;
      xgramLoadPostponedLocal = onlyLocal;
    }
  }

  private void xgramFlushSlideQueue () {
    xgramSlideQueuedMessages.clear(); // from here on they belong to the list (or are destroyed by updateNewMessage)
    if (xgramSlideQueue.isEmpty()) {
      return;
    }
    final ArrayList<Runnable> queue = new ArrayList<>(xgramSlideQueue);
    xgramSlideQueue.clear();
    for (Runnable change : queue) {
      change.run();
    }
  }

  /** XGram: the chat got focus (MessagesController#xgramOnFocusSettled, the next frame): what waited for the end of its slide, in order, in one batch. */
  public void xgramOnSlideEnd () {
    xgramSlideStarted = false;
    xgramSlideSerial++; // an animation-ready listener of this open that never ran stays off (e.g. a later swipe back to this chat)
    xgramFlushSlideQueue();
    if (xgramLoadPostponed) {
      xgramLoadPostponed = false;
      loader.xgramLoadPostponed(xgramLoadPostponedTop, xgramLoadPostponedCount, xgramLoadPostponedLocal);
    }
    if (xgramEnsureHeightPostponed) {
      xgramEnsureHeightPostponed = false;
      ensureContentHeight();
    }
  }

  /** XGram: drops what waited for a slide (the chat goes, or another one is opened here); the new messages in it are destroyed. */
  private void xgramResetSlide () {
    xgramSlideStarted = false;
    xgramSlideSerial++;
    xgramSlideQueue.clear();
    for (TGMessage message : xgramSlideQueuedMessages) {
      message.onDestroy();
    }
    xgramSlideQueuedMessages.clear();
    xgramLoadPostponed = false;
    xgramEnsureHeightPostponed = false;
  }

  public void updateAlbum (List<TdApi.Message> prevItems, Tdlib.Album album) {
    TdApi.Message prevNewestMessage = prevItems.get(0);
    if (loader.getChatId() != prevNewestMessage.chatId) {
      return;
    }
    TdApi.Message prevOldestMessage = prevItems.get(prevItems.size() - 1);
    int containerIndex = adapter.indexOfMessageContainer(prevNewestMessage.id);
    if (containerIndex != -1) {
      TGMessage targetAlbum = adapter.getMessage(containerIndex);
      int newerCount = 0;
      int olderCount = 0;
      for (TdApi.Message message : album.messages) {
        if (message.id > prevNewestMessage.id) {
          newerCount++;
        } else if (message.id < prevOldestMessage.id) {
          olderCount++;
        }
      }
      for (int i = newerCount - 1; i >= 0; i--) {
        targetAlbum.combineWith(album.messages.get(i), true);
      }
      for (int i = album.messages.size() - olderCount; i < album.messages.size(); i++) {
        targetAlbum.combineWith(album.messages.get(i), false);
      }
      targetAlbum.invalidateContent(targetAlbum);
    }
  }

  public void displayMessages (ArrayList<TGMessage> items, int mode, int scrollPosition, TGMessage scrollMessage, MessageId scrollMessageId, int highlightMode, boolean willRepeat, boolean canLoadTop) {
    int size = items.size();
    if (size == 0 && mode != MessagesLoader.MODE_INITIAL && mode != MessagesLoader.MODE_REPEAT_INITIAL) {
      if (!willRepeat) {
        onChatAwaitFinish();
      }
      return;
    }
    LongSparseArray<TdApi.ChatAdministrator> chatAdmins = this.chatAdmins;
    if (chatAdmins != null) {
      long adminUserId = 0;
      TdApi.ChatAdministrator administrator = null;
      for (TGMessage message : items) {
        if (message.getAdministrator() != null)
          continue;
        long userId = message.getSender().getUserId();
        if (adminUserId != userId) {
          adminUserId = userId;
          administrator = chatAdmins.get(adminUserId);
        }
        message.setAdministratorSign(administrator);
      }
    }
    switch (mode) {
      case MessagesLoader.MODE_INITIAL:
      case MessagesLoader.MODE_REPEAT_INITIAL: {
        restoreChanges(items);
        if (mode == MessagesLoader.MODE_REPEAT_INITIAL) {
          adapter.resetMessages(items);
        } else {
          insertExtraSponsoredMessages(items, true);
          adapter.addMessages(items, true);
        }
        checkTopEndReached(items, willRepeat, canLoadTop);
        if (scrollMessage == null) {
          if (scrollMessageId != null && scrollMessageId.isHistoryStart() && !items.isEmpty()) {
            scrollToHistoryStart();
          } else if (scrollMessageId != null && isHeaderMessage(scrollMessageId) && !adapter.isEmpty()) {
            scrollToMessage(adapter.getItemCount() - 1, adapter.getTopMessage(), highlightMode == HIGHLIGHT_MODE_NONE ? HIGHLIGHT_MODE_START : highlightMode, false, false);
          } else if (scrollPosition == 0) {
            scrollToPositionWithOffsetImpl(0, 0);
          } else {
            manager.scrollToPosition(scrollPosition);
          }
        } else {
          scrollToMessage(scrollPosition, scrollMessage, highlightMode == HIGHLIGHT_MODE_NONE ? HIGHLIGHT_MODE_START : highlightMode, false, false);
        }
        if (!willRepeat) {
          onChatAwaitFinish();
        }
        viewMessages(false);
        break;
      }
      case MessagesLoader.MODE_MORE_TOP: {
        insertExtraSponsoredMessages(items, true);
        adapter.addMessages(items, true);
        onChatAwaitFinish();
        break;
      }
      case MessagesLoader.MODE_MORE_BOTTOM: {
        int firstIndex = manager.findFirstVisibleItemPosition();
        View view = manager.findViewByPosition(firstIndex);
        int currentOffset = view == null ? 0 : calculateOffsetInPixels(view, 0);
        insertExtraSponsoredMessages(items, false);
        adapter.addMessages(items, false);
        manager.scrollToPositionWithOffset(firstIndex + items.size(), currentOffset);
        break;
      }
    }
  }

  // Bot info

  private TGMessage headerMessage;
  private boolean insertMessageOnLoad;

  private boolean shouldInsertHeaderMessage () {
    TGMessage topMessage = adapter.getTopMessage();
    if (loader.getMessageThread() != null) {
      return topMessage == null || !topMessage.isThreadHeader();
    }
    if (headerMessage != null) {
      return topMessage == null || topMessage != headerMessage;
    }
    return false;
  }

  private boolean isHeaderMessage (MessageId messageId) {
    TGMessage topMessage = adapter.getTopMessage();
    return isHeaderMessage(topMessage) &&
      topMessage.getChatId() == messageId.getChatId() &&
      topMessage.isDescendantOrSelf(messageId.getMessageId());
  }

  private boolean isHeaderMessage (@Nullable TGMessage message) {
    return message != null && (headerMessage == message || message.isThreadHeader());
  }

  public void clearHeaderMessage () {
    if (this.headerMessage != null) {
      this.headerMessage.onDestroy();
    }
    this.headerMessage = null;
    this.insertMessageOnLoad = false;
  }

  public void setHeaderMessage (TGMessage headerMessage) {
    if (xgramDeferWhileSliding(() -> setHeaderMessage(headerMessage))) {
      return; // XGram, frame drops: the bot info goes in once the chat has focus (the first page inserts it then, if later)
    }
    this.headerMessage = headerMessage;
    if (insertMessageOnLoad && shouldInsertHeaderMessage()) {
      if (headerMessage instanceof TGMessageBotInfo) {
        ((TGMessageBotInfo) headerMessage).setBoundAdapter(adapter);
      }
      adapter.addMessage(this.headerMessage, true, false);
      checkBotStart();
    }
  }

  public void onTopEndLoaded () {
    insertHeaderMessageIfNeeded();
    checkBotStart();
    onChatAwaitFinish();
    ensureContentHeight();
    saveScrollPosition();
    checkMessageThreadReplyCounter();
  }

  public void onBottomEndLoaded () {
    onChatAwaitFinish();
    onCanLoadMoreBottomChanged();
    checkMessageThreadReplyCounter();
    checkMessageThreadUnreadCounter();
    if (isFocused) {
      checkSponsoredMessages();
    }
  }

  public void onBottomEndChecked () {
  }

  private void checkTopEndReached (List<TGMessage> items, boolean willRepeat, boolean canLoadTop) {
    if (shouldInsertHeaderMessage()) {
      boolean topEndReached;
      if (!canLoadTop) {
        topEndReached = true;
      } else if (!items.isEmpty()) {
        final int accountId = tdlib.id();
        Settings.SavedMessageId messageId = Settings.instance().getScrollMessageId(accountId, loader.getChatId(), loader.xgramTopicKey()); // XGram: per forum topic
        if (messageId != null && messageId.topEndMessageId != 0) {
          TGMessage topMessage = items.get(items.size() - 1);
          topEndReached = topMessage.isDescendantOrSelf(messageId.topEndMessageId);
        } else {
          topEndReached = false;
        }
      } else {
        topEndReached = !willRepeat;
      }
      if (topEndReached) {
        insertHeaderMessageIfNeeded();
      }
    }
  }

  private void insertHeaderMessageIfNeeded () {
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null && shouldInsertHeaderMessage()) {
      TGMessage threadHeaderMessage = messageThread.buildHeaderMessage(this);
      if (threadHeaderMessage != null) {
        adapter.addMessage(threadHeaderMessage, true, false);
      }
    } else if (headerMessage != null && shouldInsertHeaderMessage()) {
      if (headerMessage instanceof TGMessageBotInfo) {
        ((TGMessageBotInfo) headerMessage).setBoundAdapter(adapter);
      }
      adapter.addMessage(headerMessage, true, false);
    } else {
      insertMessageOnLoad = true;
    }
  }

  public boolean maintainScrollPositionAndOffset (FutureBool modifier) {
    int firstIndex = manager.findFirstVisibleItemPosition();
    if (firstIndex == RecyclerView.NO_POSITION) {
      return modifier.getBoolValue();
    }
    View view = manager.findViewByPosition(firstIndex);
    TGMessage message = adapter.getMessage(firstIndex);
    int currentOffset = view == null ? 0 : calculateOffsetInPixels(view, message != null ? message.getExtraPadding() : 0);
    if (modifier.getBoolValue()) {
      int newIndex = message != null ? adapter.indexOfMessageContainer(message.getId()) : firstIndex;
      if (newIndex == -1) {
        newIndex = firstIndex;
      }
      final int extraPadding = message != null ? message.getExtraPadding() : 0;
      manager.scrollToPositionWithOffset(newIndex, currentOffset - extraPadding);
      return true;
    }
    return false;
  }

  private void scrollToPositionWithOffsetImpl (int position, int offset) {
    // Moving messages go with the list; scrolls that keep what's shown in place, as switches of
    // blocks place their messages, call the manager itself
    messageResize.onListScrolled();
    manager.scrollToPositionWithOffset(position, offset);
  }

  private void scrollToPositionImpl (int position) {
    messageResize.onListScrolled();
    manager.scrollToPosition(position);
  }

  private CancellationSignal sponsoredContext;
  private TdApi.SponsoredMessages sponsoredMessages;

  private void resetSponsoredContext () {
    sponsoredContext = null;
    sponsoredMessages = null;
  }

  private int calculateInsertedSponsoredMessagesCount () {
    if (sponsoredMessages != null && sponsoredMessages.messages.length > 0) {
      return adapter.countMessages(TGMessage::isSponsoredMessage);
    }
    return 0;
  }

  private void insertExtraSponsoredMessages (List<TGMessage> addedItems, boolean fromTop) {
    if (sponsoredMessages == null || sponsoredMessages.messages.length == 0 || sponsoredMessages.messagesBetween == 0) {
      return;
    }

    int keepExtraSponsoredMessagesCount = 0;
    if (!isLastMessageSponsored()) {
      // Keep one sponsored message for bottom.
      keepExtraSponsoredMessagesCount = 1;
    }

    int insertedSponsoredMessagesCount = calculateInsertedSponsoredMessagesCount();
    if (insertedSponsoredMessagesCount >= sponsoredMessages.messages.length - keepExtraSponsoredMessagesCount) {
      return;
    }

    int insertIndex;
    if (fromTop) {
      int indexOfClosestSponsoredMessage = adapter.indexOfMessageReverse(TGMessage::isSponsoredMessage);
      insertIndex = indexOfClosestSponsoredMessage != -1 ? sponsoredMessages.messagesBetween - (adapter.getItemCount() - indexOfClosestSponsoredMessage) : 0;
      if (insertIndex >= addedItems.size()) {
        return;
      }
      if (insertIndex < 0) {
        insertIndex = 0;
      }
    } else {
      int indexOfClosestSponsoredMessage = adapter.indexOfMessage(TGMessage::isSponsoredMessage);
      insertIndex = indexOfClosestSponsoredMessage != -1 ? addedItems.size() - sponsoredMessages.messagesBetween + indexOfClosestSponsoredMessage : addedItems.size();
      if (insertIndex <= 0) {
        return;
      }
      if (insertIndex > addedItems.size()) {
        insertIndex = addedItems.size();
      }
    }

    do {
      TGMessage topMessage = insertIndex < addedItems.size() ? addedItems.get(insertIndex) : null;
      if (topMessage != null) {
        topMessage.setNeedExtraPadding(false);
        topMessage.rebuildLayout();
      }

      boolean isBottom = insertIndex == 0;
      boolean isBelowAllMessages = isBottom && !loader.canLoadBottom() && (!fromTop || adapter.getMessageCount() == 0);
      TGMessage sponsoredMessage = TGMessage.valueOf(this, loader.getChatId(), sponsoredMessages.messages[insertedSponsoredMessagesCount], isBelowAllMessages);
      sponsoredMessage.mergeWith(topMessage, isBottom);
      sponsoredMessage.prepareLayout();
      addedItems.add(insertIndex, sponsoredMessage);
      insertedSponsoredMessagesCount++;

      TGMessage bottomMessage = insertIndex > 0 ? addedItems.get(insertIndex - 1) : null;
      if (bottomMessage != null) {
        bottomMessage.mergeWith(sponsoredMessage, true);
        bottomMessage.rebuildLayout();
      }

      if (fromTop) {
        insertIndex = insertIndex + sponsoredMessages.messagesBetween + 1;
        if (insertIndex >= addedItems.size()) {
          break;
        }
      } else {
        insertIndex = insertIndex - sponsoredMessages.messagesBetween;
        if (insertIndex <= 0) {
          break;
        }
      }
    } while (insertedSponsoredMessagesCount + keepExtraSponsoredMessagesCount < sponsoredMessages.messages.length);
  }

  private void insertFirstSponsoredMessage () {
    UI.post(this::insertFirstSponsoredMessageImpl, 350L);
  }

  private void insertFirstSponsoredMessageImpl () {
    if (sponsoredMessages == null || sponsoredMessages.messages.length == 0 || loader.canLoadBottom()) {
      return;
    }

    TGMessage bottomMessage = adapter.getBottomMessage();
    if (bottomMessage == null) {
      CancellationSignal sponsoredContext = this.sponsoredContext;
      UI.post(() -> {
        if (this.sponsoredContext == sponsoredContext) {
          insertFirstSponsoredMessage();
        }
      }, 1000L);
      return;
    }

    if (bottomMessage.isSponsoredMessage()) {
      return;
    }

    int insertedSponsoredMessagesCount = calculateInsertedSponsoredMessagesCount();
    if (insertedSponsoredMessagesCount >= sponsoredMessages.messages.length) return;

    final TdApi.SponsoredMessage sponsoredMessage = sponsoredMessages.messages[insertedSponsoredMessagesCount];
    adapter.addMessage(TGMessage.valueOf(this, loader.getChatId(), sponsoredMessage, true), false, false);
  }

  private void checkSponsoredMessages () {
    if (sponsoredContext != null) {
      insertFirstSponsoredMessage();
      return;
    }
    CancellationSignal sponsoredContext = new CancellationSignal();
    sponsoredContext.setOnCancelListener(() -> {
      if (sponsoredContext == this.sponsoredContext) {
        resetSponsoredContext();
      }
    });
    this.sponsoredContext = sponsoredContext;

    RunnableData<TdApi.SponsoredMessages> act = sponsoredMessages -> controller.runOnUiThreadOptional(() -> {
      if (sponsoredContext == this.sponsoredContext) {
        if (Config.TEST_MULTI_SPONSORED_MESSAGES && sponsoredMessages != null && sponsoredMessages.messages.length > 0) {
          TdApi.SponsoredMessage[] newMessages = new TdApi.SponsoredMessage[100];
          for (int i = 0; i < newMessages.length; i++) {
            newMessages[i] = sponsoredMessages.messages[i % sponsoredMessages.messages.length];
          }
          sponsoredMessages.messagesBetween = 2;
          sponsoredMessages.messages = newMessages;
        }
        this.sponsoredMessages = sponsoredMessages;
        insertFirstSponsoredMessage();
      }
    });

    loader.requestSponsoredMessages(loader.getChatId(), sponsoredMessages -> {
      if (sponsoredMessages != null && sponsoredMessages.messages.length > 0) {
        filterSponsoredMessages(sponsoredMessages, act);
      } else {
        act.runWithData(sponsoredMessages);
      }
    });
  }

  @SuppressWarnings("SwitchIntDef")
  private static boolean isSupported (@NonNull TdApi.InternalLinkType internalLinkType) {
    // Matches TdlibUi.openInternalLinkType
    switch (internalLinkType.getConstructor()) {
      case TdApi.InternalLinkTypeStory.CONSTRUCTOR:
      case TdApi.InternalLinkTypeLiveStory.CONSTRUCTOR:
      case TdApi.InternalLinkTypeStoryAlbum.CONSTRUCTOR:

      case TdApi.InternalLinkTypeAttachmentMenuBot.CONSTRUCTOR:

      case TdApi.InternalLinkTypeInvoice.CONSTRUCTOR:

      case TdApi.InternalLinkTypeRestorePurchases.CONSTRUCTOR:
      case TdApi.InternalLinkTypeChatBoost.CONSTRUCTOR:
      case TdApi.InternalLinkTypeGiftCollection.CONSTRUCTOR:
      case TdApi.InternalLinkTypeGiftAuction.CONSTRUCTOR:
      case TdApi.InternalLinkTypeChatAffiliateProgram.CONSTRUCTOR:
      case TdApi.InternalLinkTypeUpgradedGift.CONSTRUCTOR:

      case TdApi.InternalLinkTypePassportDataRequest.CONSTRUCTOR:

      case TdApi.InternalLinkTypeCallsPage.CONSTRUCTOR:
      case TdApi.InternalLinkTypeChatSelection.CONSTRUCTOR:
      case TdApi.InternalLinkTypeContactsPage.CONSTRUCTOR:
      case TdApi.InternalLinkTypeMyProfilePage.CONSTRUCTOR:
      case TdApi.InternalLinkTypeNewChannelChat.CONSTRUCTOR:
      case TdApi.InternalLinkTypeNewGroupChat.CONSTRUCTOR:
      case TdApi.InternalLinkTypeNewPrivateChat.CONSTRUCTOR:
      case TdApi.InternalLinkTypeNewStory.CONSTRUCTOR:
      case TdApi.InternalLinkTypeOauth.CONSTRUCTOR:
      case TdApi.InternalLinkTypePremiumFeaturesPage.CONSTRUCTOR:
      case TdApi.InternalLinkTypePremiumGiftPurchase.CONSTRUCTOR:
      case TdApi.InternalLinkTypeRequestManagedBot.CONSTRUCTOR:
      case TdApi.InternalLinkTypeBotInvite.CONSTRUCTOR:
      case TdApi.InternalLinkTypeSavedMessages.CONSTRUCTOR:
      case TdApi.InternalLinkTypeSearch.CONSTRUCTOR:
      case TdApi.InternalLinkTypeStarPurchase.CONSTRUCTOR:
      case TdApi.InternalLinkTypeTextCompositionStyle.CONSTRUCTOR:
      case TdApi.InternalLinkTypeTonConnect.CONSTRUCTOR:
      case TdApi.InternalLinkTypeTonWalletTransfer.CONSTRUCTOR:
        return false;

      case TdApi.InternalLinkTypeSettings.CONSTRUCTOR: {
        TdApi.InternalLinkTypeSettings settings = (TdApi.InternalLinkTypeSettings) internalLinkType;
        if (settings.section != null) {
          switch (settings.section.getConstructor()) {
            case TdApi.SettingsSectionAppearance.CONSTRUCTOR: {
              TdApi.SettingsSectionAppearance appearance = (TdApi.SettingsSectionAppearance) settings.section;
              switch (appearance.subsection) {
                case "your-color/profile":
                case "your-color/profile/add-icons":
                case "your-color/profile/use-gift":
                case "your-color/profile/reset":
                case "your-color/name":
                case "your-color/name/add-icons":
                case "your-color/name/use-gift":
                case "app-icon":
                case "tap-for-next-media":
                  return false;
              }
              break;
            }
            case TdApi.SettingsSectionPrivacyAndSecurity.CONSTRUCTOR: {
              TdApi.SettingsSectionPrivacyAndSecurity privacyAndSecurity = (TdApi.SettingsSectionPrivacyAndSecurity) settings.section;
              switch (privacyAndSecurity.subsection) {
                case "calls/ios-integration":
                  return false;
              }
              break;
            }
            case TdApi.SettingsSectionQrCode.CONSTRUCTOR:
            case TdApi.SettingsSectionSearch.CONSTRUCTOR:
            case TdApi.SettingsSectionMyStars.CONSTRUCTOR:
            case TdApi.SettingsSectionMyGrams.CONSTRUCTOR:
            case TdApi.SettingsSectionPowerSaving.CONSTRUCTOR:
            case TdApi.SettingsSectionPremium.CONSTRUCTOR:
            case TdApi.SettingsSectionSendGift.CONSTRUCTOR:
            case TdApi.SettingsSectionBusiness.CONSTRUCTOR:
            case TdApi.SettingsSectionInAppBrowser.CONSTRUCTOR:
            case TdApi.SettingsSectionFeatures.CONSTRUCTOR: {
              return false;
            }
            default: {
              Td.assertSettingsSection_c6f544dd();
              break;
            }
          }
        }
        break;
      }

      default:
        Td.assertInternalLinkType_166bd314();
        break;
    }
    return true;
  }

  private void filterSponsoredMessages (TdApi.SponsoredMessages sponsoredMessages, RunnableData<TdApi.SponsoredMessages> after) {
    Map<String, TdApi.InternalLinkType> internalLinkTypeMap = new HashMap<>();
    Runnable act = () -> {
      List<TdApi.SponsoredMessage> sponsoredMessagesList = new ArrayList<>();
      for (TdApi.SponsoredMessage sponsoredMessage : sponsoredMessages.messages) {
        TdApi.InternalLinkType internalLinkType = internalLinkTypeMap.get(sponsoredMessage.sponsor.url);
        if (internalLinkType == null || isSupported(internalLinkType)) {
          sponsoredMessagesList.add(sponsoredMessage);
        }
      }
      if (sponsoredMessagesList.size() < sponsoredMessages.messages.length) {
        sponsoredMessages.messages = sponsoredMessagesList.toArray(new TdApi.SponsoredMessage[0]);
      }
      after.runWithData(sponsoredMessages);
    };
    AtomicInteger remaining = new AtomicInteger(sponsoredMessages.messages.length);
    for (TdApi.SponsoredMessage sponsoredMessage : sponsoredMessages.messages) {
      tdlib.send(new TdApi.GetInternalLinkType(sponsoredMessage.sponsor.url), (internalLinkType, error) -> {
        if (internalLinkType != null) {
          internalLinkTypeMap.put(sponsoredMessage.sponsor.url, internalLinkType);
        }
        if (remaining.decrementAndGet() == 0) {
          act.run();
        }
      });
    }
  }

  private int getActiveMessageCount () {
    int messageCount = adapter.getMessageCount();
    if (messageCount > 0 && isHeaderMessage(adapter.getTopMessage())) {
      messageCount--;
    }
    TGMessage bottomMessage = adapter.getBottomMessage();
    if (messageCount > 0 && bottomMessage != null && bottomMessage.isSponsoredMessage()) {
      messageCount--;
    }
    return messageCount;
  }

  public void checkBotStart () {
    if (getActiveMessageCount() == 0 && !loader.canLoadTop() && !loader.canLoadBottom() && !loader.isLoading()) {
      controller.showActionBotButton();
    }
  }

  public boolean isWasScrollByUser () {
    return wasScrollByUser;
  }

  // Utils

  public void clear () {
    adapter.clear(false);
    onTopEndLoaded();
  }

  public void invalidateViewAt (int index) {
    if (manager == null) {
      return;
    }
    View view = manager.findViewByPosition(index);
    if (view != null) {
      if (view instanceof MessageViewGroup) {
        Views.invalidateChildren((MessageViewGroup) view);
      } else {
        view.invalidate();
      }
    } else {
      adapter.notifyItemChanged(index);
    }
  }

  public View findMessageView (long chatId, long messageId) {
    if (loader.getChatId() == chatId) {
      int i = adapter.indexOfMessageContainer(messageId);
      if (i != -1) {
        return manager.findViewByPosition(i);
      }
    }
    return null;
  }

  // View utils

  private View findTopView () {
    int count = adapter.getMessageCount();
    return count == 0 ? manager.findViewByPosition(0) : manager.findViewByPosition(count - 1);
  }

  private View findBottomView () {
    return manager.findViewByPosition(0);
  }

  public void rebuildFirstItem (boolean byLayout, boolean changed) {
    if (adapter.getMessageCount() == 0) {
      return;
    }

    final TGMessage rawMsg = adapter.getTopMessage();
    if (rawMsg == null || !(rawMsg instanceof TGMessageBotInfo)) {
      return;
    }

    final TGMessageBotInfo msg = (TGMessageBotInfo) rawMsg;

    final View view = findTopView();
    if (view == null) {
      adapter.notifyItemChanged(adapter.getMessageCount() - 1);
      return;
    }

    final int oldHeight = msg.getCachedHeight();
    view.post(() -> {
      if (oldHeight != msg.getHeight()) {
        adapter.notifyItemChanged(adapter.getMessageCount() - 1);
      }
    });
  }

  public void rebuildLastItem () {
    if (adapter.getMessageCount() == 0) {
      return;
    }
    final TGMessage rawMsg = adapter.getBottomMessage();
    if (rawMsg != null) {
      rawMsg.rebuildLayout();
      adapter.notifyItemChanged(0);
    }
  }

  public void rebuildLayouts () {
    ArrayList<TGMessage> items = adapter.getItems();
    if (items != null) {
      for (TGMessage m : items) {
        int height = m.getHeight();
        m.rebuildLayout();
        if (height != m.getHeight() && !useBubbles()) {
          m.requestLayout();
        } else {
          m.invalidate();
        }
      }
    }
  }

  public void updateDateSeparators () {
    // Dates and merging follow the days of the time zone as when the messages are loaded, and
    // the topmost visible message keeps its top
    ArrayList<TGMessage> items = adapter.getItems();
    if (items == null || items.isEmpty()) {
      return;
    }
    int anchorIndex = manager.findLastVisibleItemPosition();
    View anchorView = anchorIndex != RecyclerView.NO_POSITION ?
      manager.findViewByPosition(anchorIndex) : null;
    TGMessage anchor = anchorView instanceof MessageProvider ?
      ((MessageProvider) anchorView).getMessage() : null;
    final int count = items.size();
    boolean changed = false;
    int topFlags = 0, topTime = 0, topIndex = 0;
    for (int i = count - 1; i >= 0; i--) {
      TGMessage message = items.get(i);
      int flags = message.getMergeFlags();
      int time = message.getMergeTime();
      int index = message.getMergeIndex();
      TGMessage top = i + 1 < count ? items.get(i + 1) : null;
      message.mergeWith(top, i == 0);
      // mergeWith also changes the message above, so it's final only now
      if (top != null) {
        changed |= updateMerge(top, i + 1, topFlags, topTime, topIndex);
      }
      topFlags = flags;
      topTime = time;
      topIndex = index;
    }
    changed |= updateMerge(items.get(0), 0, topFlags, topTime, topIndex);
    if (changed && anchor != null && anchor == adapter.getMessage(anchorIndex)) {
      setMessageTop(anchor, anchorView.getTop());
    }
  }

  private boolean updateMerge (TGMessage message, int position, int flags, int time, int index) {
    if (message.getMergeFlags() == flags && message.getMergeTime() == time &&
      message.getMergeIndex() == index) {
      return false;
    }
    message.rebuildLayout();
    adapter.notifyItemChanged(position);
    return true;
  }

  public void updateTimeFormat () {
    ArrayList<TGMessage> items = adapter.getItems();
    if (items != null) {
      for (TGMessage m : items) {
        if (m.updateLocale()) {
          int height = m.getHeight();
          m.rebuildLayout();
          if (height != m.getHeight() && !useBubbles()) {
            m.requestLayout();
          } else {
            m.invalidate();
          }
        }
      }
    }
  }

  public void onUpdateTextSize () {
    ArrayList<TGMessage> items = adapter.getItems();
    if (items != null) {
      for (TGMessage m : items) {
        m.onUpdateTextSize();
      }
    }
  }

  public void onMessageHeightChanged (final long chatId, final long messageId, final int oldHeight, final int newHeight) {
    final long playingRoundVideoId = TdlibManager.instance().player().getMessageId();
    final boolean isPlayingRoundVideo = playingRoundVideoId == messageId;
    if (isPlayingRoundVideo || messageResize.isPlacing()) {
      return;
    }

    if (controller.inTextSizeMode() && !isWasScrollByUser()) {
      controller.xgramPreviewToBottom(); // XGram: the Chat look preview rests at the bottom instead of compensating
      return;
    }

    final int heightDiff = oldHeight - newHeight;
    final int recyclerHeight = getRecyclerHeight();
    final View view = findMessageView(chatId, messageId);
    if (view == null) {
      return;
    }

    if (view instanceof MessageViewGroup) {
      TGMessage message = ((MessageViewGroup) view).getMessage();
      if (message instanceof TGMessageVideo) {
        final TGMessageVideo tgMessageVideo = (TGMessageVideo) message;
        if (tgMessageVideo.inSizeAnimation()) {
          final float factor = tgMessageVideo.getScrollCompensationFactor();
          if (playingRoundVideoId == 0 && factor != 1f) {
            scrollCompensation(view, Math.round(heightDiff * (1f - factor)));
          }
          return;
        }
      }
    }

    final int top = view.getTop();
    final int bottom = view.getBottom();
    if (bottom > recyclerHeight) {
      if (top > 0) {
        scrollCompensation(view, heightDiff);
      } else {
        int topHidden = -top;
        int bottomHidden = bottom - recyclerHeight;
        float compensationScale = ((float) bottomHidden) / ((float)(topHidden + bottomHidden));
        scrollCompensation(view, (int) (heightDiff * compensationScale));
      }
      return;
    }

    if (!isWasScrollByUser()) {
      final int index = adapter.indexOfMessageContainer(messageId);
      final int lastVisibleIndex = manager.findLastVisibleItemPosition();
      final int unreadBadgeIndex = index != -1 ?
        adapter.indexOfMessageWithUnreadSeparator(index, lastVisibleIndex) : -1;
      if (unreadBadgeIndex != -1 && index != -1 && index <= unreadBadgeIndex) {
        View unreadBadgeView = manager.findViewByPosition(unreadBadgeIndex);
        if (unreadBadgeView != null && unreadBadgeView.getTop() <= controller.getTopOffset()) {
          scrollCompensation(view, heightDiff);
          return;
        }
      }
    }
  }

  public MessageResize<TGMessage> messageResize () {
    return messageResize;
  }

  int getMessageTop (TGMessage message) {
    final View view = findMessageChild(message);
    return view != null ? view.getTop() : Integer.MIN_VALUE;
  }

  boolean measureResize (TGMessage message, int finalHeight, MessageResizeRules rules) {
    final View view = findMessageChild(message);
    if (view == null) {
      return false;
    }
    final ViewGroup parent = (ViewGroup) view.getParent();
    final View lastView = findBottomView();
    // The list moves up above bars of a reply and of files and with the keyboard
    rules.listTop = controller.getTopOffset() - Math.round(parent.getTranslationY());
    rules.endBottom = parent.getMeasuredHeight() - parent.getPaddingBottom();
    rules.visibleBottom = getVisibleBottom(parent);
    rules.top = view.getTop();
    rules.height = MessagesHolder.findMessageView(view).getHeight();
    rules.finalHeight = finalHeight;
    rules.belowHeight = lastView != null ? lastView.getBottom() - view.getBottom() :
      measureBelowHeight(manager.getPosition(view));
    final boolean useBubbles = message.useBubbles();
    rules.spaceAbove = useBubbles ? message.getTopContentEdge() : 0;
    rules.spaceBelow = useBubbles ? rules.height - message.getBottomContentEdge() : 0;
    return true;
  }

  public int getCodeBlockListHeight () {
    // By the configuration alone, so that a block gets the same default at every layout and in
    // every chat of the same size, whatever the keyboard and bars of the chat
    final Configuration configuration = controller.context().getResources().getConfiguration();
    int height = Screen.dp(configuration.screenHeightDp);
    if (controller.isInForceTouchMode()) {
      height -= ForceTouchView.getMatchParentTopMargin() +
        ForceTouchView.getMatchParentBottomMargin() + Screen.dp(ForceTouchView.HEADER_HEIGHT);
    } else {
      height -= Size.getHeaderPortraitSize() + Screen.dp(49f);
    }
    return Math.max(0, height);
  }

  boolean findVisiblePart (TGMessage message, int[] range) {
    final View view = findMessageChild(message);
    if (view == null) {
      return false;
    }
    final ViewGroup parent = (ViewGroup) view.getParent();
    range[0] = getVisibleTop(parent) - view.getTop();
    range[1] = getVisibleBottom(parent) - view.getTop();
    return true;
  }

  public int getVisibleTop (ViewGroup list) {
    return controller.getTopOffset() - Math.round(list.getTranslationY());
  }

  public int getVisibleBottom (ViewGroup list) {
    return list.getMeasuredHeight() - list.getPaddingBottom() - controller.getBottomCover();
  }

  public void invalidateStickyElements () {
    if (manager == null) {
      return;
    }
    for (int i = 0; i < manager.getChildCount(); i++) {
      final View view = manager.getChildAt(i);
      final MessageView messageView = MessagesHolder.findMessageView(view);
      final TGMessage message = messageView != null ? messageView.getMessage() : null;
      if (message == null) {
        continue;
      }
      final ViewGroup list = (ViewGroup) view.getParent();
      final int top = StickyElements.topOf(view);
      if (message.hasStuckStickyElements() ||
        message.needsStickyDrawAgain(getVisibleTop(list) - top, getVisibleBottom(list) - top)) {
        list.invalidate();
        return;
      }
    }
  }

  private int measureBelowHeight (int position) {
    // So that a message that shrinks above them knows where the end of the list stops it
    if (loader.canLoadBottom()) {
      return -1;
    }
    final int width = getRecyclerWidth();
    int height = 0;
    for (int i = 0; i < position; i++) {
      final TGMessage message = adapter.getMessage(i);
      if (message == null || message.getWidth() != width) {
        return -1;
      }
      height += message.getHeight();
    }
    return height;
  }

  boolean setMessageTop (TGMessage message, int top) {
    // Offset in the reversed list is of the bottom of the message, at its height on this frame,
    // and its position is in the adapter, which a message added since the last layout has moved
    final View view = findMessageChild(message);
    if (view != null) {
      final RecyclerView parent = (RecyclerView) view.getParent();
      final int position = parent.getChildAdapterPosition(view);
      if (position != RecyclerView.NO_POSITION) {
        final int listBottom = parent.getMeasuredHeight() - parent.getPaddingBottom();
        final int offset = listBottom - top - message.getHeight();
        manager.scrollToPositionWithOffset(position, offset);
        return true;
      }
    }
    return false;
  }

  private @Nullable View findMessageChild (TGMessage message) {
    if (manager == null) {
      return null;
    }
    for (int i = 0; i < manager.getChildCount(); i++) {
      final View view = manager.getChildAt(i);
      final MessageView messageView = MessagesHolder.findMessageView(view);
      if (messageView != null && messageView.getMessage() == message) {
        return view;
      }
    }
    return null;
  }

  private void scrollCompensation (View view, int offset) {
    ScrollJumpCompensator listener = new ScrollJumpCompensator(controller.getMessagesView(), view, offset);
    listener.add();
  }

  public void modifyRecycler (RecyclerView recyclerView, LinearLayoutManager manager) {
    this.manager = manager;
    this.adapter = new MessagesAdapter(this.controller.context(), this, this.controller);

    recyclerView.removeOnScrollListener(listener);
    recyclerView.addOnScrollListener(listener);
    recyclerView.setAdapter(adapter);
    messageResize.setList(recyclerView);
  }

  public boolean isSecretChat () {
    return loader.isSecretChat();
  }

  public boolean isChannel () {
    return loader.isChannel();
  }

  // Updates

  /** XGram: one live message (not history, not sponsored) animates in (both designs). */
  private void xgramArmMessageAnimation (TGMessage message) {
    if (!message.isOld() && !message.isSponsoredMessage()) {
      xgramArmListAnimation();
    }
  }

  /**
   * XGram: arms the one-shot spring item animator for a live insert or removal. Not while history loads, and not in
   * the event log, which keeps Telegram X's own permanent item animator (arming would swap it out and then drop it).
   */
  private void xgramArmListAnimation () {
    // XGram, frame drops: and only in a focused chat (not while it slides in: MessagesRecyclerView#xgramArmOnce checks it too)
    if (loader.isLoading() || loader.getSpecialMode() == MessagesLoader.SPECIAL_MODE_EVENT_LOG || !controller.isFocused()) {
      return;
    }
    MessagesRecyclerView messagesView = controller.getMessagesView();
    if (messagesView != null) {
      messagesView.xgramArmOnce();
    }
  }

  private void updateNewMessage (TGMessage message) {
    if (xgramDeferWhileSliding(() -> updateNewMessage(message))) {
      xgramSlideQueuedMessages.add(message); // XGram, frame drops: added once the chat has focus, in arrival order
      return;
    }
    switch (loader.getSpecialMode()) {
      case MessagesLoader.SPECIAL_MODE_RESTRICTED:
      case MessagesLoader.SPECIAL_MODE_SEARCH:
        return;
    }
    TdApi.MessageTopic topicId = loader.getMessageTopicId();
    if (!Td.matchesTopic(message.getMessageTopicId(), topicId)) {
      return;
    }
    // XGram: inside a forum topic only its own messages (getMessageTopicId is null there, which matches everything).
    TdApi.MessageTopic xgramTopic = loader.xgramTopicKey();
    if (topicId == null && xgramTopic != null && message.getMessageTopicId() != null && !Td.matchesTopic(message.getMessageTopicId(), xgramTopic)) {
      return;
    }
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null) {
      messageThread.updateNewMessage(message);
    }
    if (!message.isOutgoing()) {
      controller.checkSwitchPm(message.getMessage());
    } else if (message.isSending() && !message.isOld() && controller.wallpaper() != null) {
      controller.wallpaper().xgramSwitchToNextPosition(); // XGram: as Telegram, a gradient wallpaper moves on each sent message
    }
    if (message.isOutgoing() && message.isSending() && !message.isOld() && message instanceof org.thunderdog.challegram.data.TGMessageText) {
      com.fahadali.xgram.chats.XgramTextFly.onSentMessageShown(message); // XGram: the typed text flies into this bubble
    } else if (message.isOutgoing() && message.isSending() && !message.isOld()) {
      com.fahadali.xgram.chats.XgramVoiceFly.onSentMessageShown(message); // XGram: the record button's circle flies into a voice bubble
    }
    if (!loader.canLoadBottom()) {
      controller.xgramUndoBubblesBeforeNewMessage(message); // XGram: Undo send, the faded bubble this message takes the place of
      boolean atBottom = manager.findFirstVisibleItemPosition() == 0;
      TGMessage bottomMessage = adapter.getBottomMessage();
      if (bottomMessage != null && needRemoveDuplicates() && bottomMessage.isDescendantOrSelf(message.getId())) {
        // XGram, frame drops: already in the list (a first page shown while this waited for the end of the slide):
        // an album's part would join its own album a second time (combineWith doesn't check), so it is dropped
        message.onDestroy();
        controller.xgramUndoBubblesAfterNewMessage();
        return;
      }
      if (bottomMessage != null && bottomMessage.combineWith(message.getMessage(), true)) {
        if (!atBottom) {
          bottomMessage.markAsUnread();
        }
        bottomMessage.invalidateContentReceiver(message.getId(), -1);
        message.onDestroy();
        controller.xgramUndoBubblesAfterNewMessage(); // XGram
        return;
      }
      boolean xgramStay = message.isSending() && !atBottom && com.fahadali.xgram.XgramSettings.instance().stayOnSend(); // XGram: Stay where you are after sending
      boolean scrollToBottom = ((message.isSending() && !xgramStay) || (atBottom && (!message.isOld() || message.isChatMember()))) && !message.isSponsoredMessage();
      // message.mergeWith(bottomMessage, true);
      if (scrollToBottom) {
        xgramArmMessageAnimation(message);
        boolean hasScrolled = adapter.addMessage(message, false, scrollToBottom);
        if (!hasScrolled)
          scrollToBottom(false);
        if (message.isSending()) {
          revokeReturnMessages();
        }
      } else if (atBottom) {
        int scrollOffsetInPixels = 0;
        View view = manager.findViewByPosition(0);
        if (view != null && view.getParent() != null) {
          scrollOffsetInPixels = calculateOffsetInPixels(view, 0);
        }

        boolean bottomFullyVisible = manager.findFirstCompletelyVisibleItemPosition() == 0;
        xgramArmMessageAnimation(message);
        if (!adapter.addMessage(message, false, scrollToBottom)) {
          if (message.isSponsoredMessage() && bottomFullyVisible) {
            if (controller.canWriteMessages()) {
              scrollToPositionImpl(1);
            } else {
              scrollToPositionWithOffsetImpl(1, getExtraScrollSpacing());
            }
          } else {
            scrollToPositionWithOffsetImpl(0, scrollOffsetInPixels);
          }
        }
      } else {
        adapter.addMessage(message, false, scrollToBottom);
      }
      controller.xgramUndoBubblesAfterNewMessage(); // XGram: Undo send, the faded bubbles stay under the newest message
    } else if (message.isSending() && !com.fahadali.xgram.XgramSettings.instance().stayOnSend()) {
      loadFromStart();
    }
  }

  /** XGram: the list shows the chat's newest messages: Undo send's faded bubbles go under them. */
  public boolean xgramShowsNewest () {
    return adapter != null && loader.getSpecialMode() == MessagesLoader.SPECIAL_MODE_NONE && !loader.canLoadBottom() && adapter.getMessageCount() > 0;
  }

  /** XGram: to the newest message, as a send does (Undo send: a faded bubble came in while the list was scrolled up). */
  public void xgramScrollToNewest () {
    if (xgramShowsNewest()) {
      scrollToBottom(false);
    }
  }

  private int getExtraScrollSpacing () {
    if (controller.canWriteMessages()) {
      return 0;
    } else {
      return Screen.dp(48f);
    }
  }

  private int calculateOffsetInPixels (View view, int extraPadding) {
    View parentView = (View) view.getParent();
    return parentView.getMeasuredHeight() - parentView.getPaddingBottom() - view.getBottom() + extraPadding;
  }

  @Override
  public void onMessageSendAcknowledged (final long chatId, final long messageId) {
    tdlib.ui().post(() -> xgramRunAfterSlide(() -> { // XGram, frame drops: after the slide, in order with the new messages
      if (loader.getChatId() == chatId) {
        int index = adapter.indexOfMessageContainer(messageId);
        if (index != -1 && adapter.getMessage(index).onMessageSendAcknowledged(messageId)) {
          invalidateViewAt(index);
        }
      }
    }));
  }

  @Override
  public void onMessagePendingContentChanged (long chatId, long messageId) {
    tdlib.uiExecute(() -> xgramRunAfterSlide(() -> { // XGram, frame drops
      if (loader.getChatId() == chatId) {
        int index = adapter.indexOfMessageContainer(messageId);
        if (index != -1) {
          TGMessage msg = adapter.getItem(index);
          switch (msg.setMessagePendingContentChanged(chatId, messageId)) {
            case TGMessage.MESSAGE_INVALIDATED: {
              invalidateViewAt(index);
              break;
            }
            case TGMessage.MESSAGE_CHANGED: {
              getAdapter().notifyItemChanged(index);
              break;
            }
            case TGMessage.MESSAGE_REPLACE_REQUIRED: {
              TdApi.Message message = msg.getMessage(messageId);
              replaceMessage(msg, index, messageId, message);
              break;
            }
          }
        }
      }
    }));
  }

  private void updateReturnToMessageId (long oldMessageId, long newMessageId) {
    if (hasReturnMessage()) {
      int index = ArrayUtils.indexOf(returnToMessageIds, oldMessageId);
      if (index >= 0) {
        this.returnToMessageIds[index] = newMessageId;
        Arrays.sort(this.returnToMessageIds);
        for (int i = 0; returnToStates != null && i < returnToStates.length; i++) {
          if (returnToStates[i].messageId == oldMessageId) {
            returnToStates[i] = returnToStates[i].withMessageId(newMessageId);
          }
        }
        saveScrollPosition();
      }
    }
  }

  private void updateMessageSendSucceeded (TdApi.Message message, long oldMessageId) {
    if (xgramDeferWhileSliding(() -> updateMessageSendSucceeded(message, oldMessageId))) {
      return; // XGram, frame drops: once the chat has focus, in order with the new messages
    }
    updateReturnToMessageId(oldMessageId, message.id);
    int index = adapter.indexOfMessageContainer(oldMessageId);
    if (index != -1) {
      TGMessage msg = adapter.getItem(index);
      switch (msg.setSendSucceeded(message, oldMessageId)) {
        case TGMessage.MESSAGE_INVALIDATED: {
          invalidateViewAt(index);
          break;
        }
        case TGMessage.MESSAGE_CHANGED: {
          getAdapter().notifyItemChanged(index);
          break;
        }
        case TGMessage.MESSAGE_REPLACE_REQUIRED: {
          replaceMessage(msg, index, message.id, message);
          break;
        }
      }
      checkPositionInList(msg, index, message.id);
      ThreadInfo messageThread = loader.getMessageThread();
      if (messageThread != null) {
        messageThread.updateReadInbox(message);
      }
      viewMessages(false);
    }
  }

  private void checkPositionInList (TGMessage msg, int index, long newMessageId) {
    if (true) {
      return;
    }
    ArrayList<TGMessage> items = adapter.getItems();
    if (items != null) {
      items.remove(index);
      int i = Collections.binarySearch(items, msg, this);
      if (i >= 0) {
        items.add(index, msg);
        return;
      }
      int newIndex = i * -1 - 1;
      items.add(index, msg);
      if (newIndex != index) {
        int firstCompletelyVisibleItemPosition = manager.findFirstCompletelyVisibleItemPosition();
        adapter.moveItem(index, newIndex);
        if (firstCompletelyVisibleItemPosition == 0) {
          scrollToPositionWithOffsetImpl(0, 0);
        }
      } else {
        items.add(newIndex, msg);
      }
    }
  }

  @Override
  public int compare (TGMessage o1, TGMessage o2) {
    return Long.compare(o2.getId(), o1.getId());
  }

  private void updateMessageSendFailed (TdApi.Message message, long oldMessageId) {
    if (xgramDeferWhileSliding(() -> updateMessageSendFailed(message, oldMessageId))) {
      return; // XGram, frame drops
    }
    updateReturnToMessageId(oldMessageId, message.id);
    int index = adapter.indexOfMessageContainer(oldMessageId);
    if (index != -1 && adapter.getItem(index).setSendFailed(message, oldMessageId)) {
      invalidateViewAt(index);

      ThreadInfo messageThread = loader.getMessageThread();
      if (messageThread != null) {
        messageThread.updateReadInbox(message);
      }
    }
  }

  private void replaceMessage (TGMessage msg, int index, long messageId, TdApi.Message message) {
    switch (msg.removeMessage(messageId)) {
      case TGMessage.REMOVE_COMPLETELY: {
        TGMessage replace = TGMessage.valueOf(this, message, msg.getChat(), msg.messagesController().getMessageThread(), chatAdmins);
        adapter.replaceItem(index, replace);
        controller.xgramUndoBubblesAfterNewMessage(); // XGram: Undo send, the faded bubbles merge under the new instance in this pass
        break;
      }
      case TGMessage.REMOVE_COMBINATION: {
        // TODO
        Log.w("Warning: message combination breaking is not supported");
        break;
      }
    }
  }

  private void replaceMessageContent (TGMessage msg, int index, long chatId, long messageId, TdApi.MessageContent content) {
    switch (msg.replaceMessageContent(chatId, messageId, content)) {
      case TGMessage.MESSAGE_INVALIDATED: {
        invalidateViewAt(index);
        break;
      }
      case TGMessage.MESSAGE_CHANGED: {
        getAdapter().notifyItemChanged(index);
        break;
      }
      case TGMessage.MESSAGE_NOT_CHANGED: {
        // Nothing to do
        break;
      }
      case TGMessage.MESSAGE_REPLACE_REQUIRED: {
        TdApi.Message message = msg.getMessage(messageId);
        message.content = content;
        replaceMessage(msg, index, messageId, message);
        break;
      }
    }
  }

  private void updateMessageContent (long chatId, long messageId, TdApi.MessageContent content) {
    if (xgramDeferWhileSliding(() -> updateMessageContent(chatId, messageId, content))) {
      return; // XGram, frame drops
    }
    controller.onMessageChanged(chatId, messageId, content);
    ArrayList<TGMessage> items = adapter.getItems();
    if (!adapter.isEmpty() && items != null) {
      int index = 0;
      for (TGMessage item : items) {
        replaceMessageContent(item, index, chatId, messageId, content);
        index++;
      }
    }
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null) {
      messageThread.updateMessageContent(messageId, content);
    }
  }

  public void updateMessageTranslation (long chatId, long messageId, TdApi.FormattedText translatedText) {
    tdlib.ui().post(() -> xgramRunAfterSlide(() -> { // XGram, frame drops
      if (loader.getChatId() == chatId) {
        controller.onInlineTranslationChanged(chatId, messageId, translatedText);
        ArrayList<TGMessage> items = adapter.getItems();
        if (!adapter.isEmpty() && items != null) {
          for (TGMessage item : items) {
            item.replaceReplyTranslation(chatId, messageId, translatedText);
          }
        }
      }
    }));
  }

  private void updateMessageEdited (long messageId, int editDate, @Nullable TdApi.ReplyMarkup replyMarkup) {
    if (xgramDeferWhileSliding(() -> updateMessageEdited(messageId, editDate, replyMarkup))) {
      return; // XGram, frame drops
    }
    int index = adapter.indexOfMessageContainer(messageId);
    if (index != -1) {
      TGMessage message = adapter.getItem(index);
      switch (message.setMessageEdited(messageId, editDate, replyMarkup)) {
        case TGMessage.MESSAGE_INVALIDATED: {
          invalidateViewAt(index);
          break;
        }
        case TGMessage.MESSAGE_CHANGED: {
          getAdapter().notifyItemChanged(index);
          break;
        }
      }
      message.stopTranslated();
      com.fahadali.xgram.chats.XgramAutoTranslate.onMessageEdited(message); // XGram: the new text is translated again
    }
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null) {
      messageThread.updateMessageEdited(messageId, editDate, replyMarkup);
    }
  }

  private void updateMessageOpened (long messageId) {
    if (xgramDeferWhileSliding(() -> updateMessageOpened(messageId))) {
      return; // XGram, frame drops
    }
    int index = adapter.indexOfMessageContainer(messageId);
    if (index != -1) {
      adapter.getItem(index).setMessageOpened(messageId);
      invalidateViewAt(index);
    }
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null) {
      messageThread.updateMessageOpened(messageId);
    }
  }

  public void updateMessageMentionRead (long messageId) {
    if (xgramDeferWhileSliding(() -> updateMessageMentionRead(messageId))) {
      return; // XGram, frame drops
    }
    if (closestMentions != null && !closestMentions.isEmpty()) {
      int i = 0;
      for (TdApi.Message message : closestMentions) {
        if (message.id == messageId) {
          closestMentions.remove(i);
          break;
        }
        i++;
      }
    }
    int index = adapter.indexOfMessageContainer(messageId);
    if (index != -1) {
      adapter.getItem(index).readMention(messageId);
      // TODO nothing?
    }
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null) {
      messageThread.updateMessageMentionRead(messageId);
    }
  }

  public void updateMessageUnreadReactions (long messageId, @Nullable TdApi.UnreadReaction[] unreadReactions) {
    if (xgramDeferWhileSliding(() -> updateMessageUnreadReactions(messageId, unreadReactions))) {
      return; // XGram, frame drops
    }
    int index = adapter.indexOfMessageContainer(messageId);
    if (index != -1 && adapter.getItem(index).setMessageUnreadReactions(messageId, unreadReactions)) {
      invalidateViewAt(index);
      viewMessages(false);
    }
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null) {
      messageThread.updateMessageUnreadReactions(messageId, unreadReactions);
    }
  }

  public void updateMessageInteractionInfo (long messageId, @Nullable TdApi.MessageInteractionInfo interactionInfo) {
    if (xgramDeferWhileSliding(() -> updateMessageInteractionInfo(messageId, interactionInfo))) {
      return; // XGram, frame drops: reactions and view counts
    }
    int index = adapter.indexOfMessageContainer(messageId);
    if (index != -1 && adapter.getItem(index).setMessageInteractionInfo(messageId, interactionInfo)) {
      invalidateViewAt(index);
    }
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null) {
      messageThread.updateMessageInteractionInfo(messageId, interactionInfo);
    }
  }

  // XGram: a fact check added, changed or removed under a message
  public void xgramUpdateMessageFactCheck (long messageId, @Nullable TdApi.FactCheck factCheck) {
    if (xgramDeferWhileSliding(() -> xgramUpdateMessageFactCheck(messageId, factCheck))) {
      return;
    }
    int index = adapter.indexOfMessageContainer(messageId);
    if (index != -1) {
      adapter.getItem(index).xgramSetFactCheck(messageId, factCheck);
    }
  }

  public void updateMessageIsPinned (long messageId, boolean isPinned) {
    if (xgramDeferWhileSliding(() -> updateMessageIsPinned(messageId, isPinned))) {
      return; // XGram, frame drops
    }
    int index = adapter.indexOfMessageContainer(messageId);
    if (index != -1 && adapter.getItem(index).setIsPinned(messageId, isPinned)) {
      invalidateViewAt(index);
    }
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null) {
      messageThread.updateMessageIsPinned(messageId, isPinned);
    }
  }

  private void handleMessageChange (TGMessage msg, int index, long messageId, @TGMessage.MessageChangeType int changeType) {
    switch (changeType) {
      case TGMessage.MESSAGE_INVALIDATED: {
        invalidateViewAt(index);
        break;
      }
      case TGMessage.MESSAGE_CHANGED: {
        getAdapter().notifyItemChanged(index);
        break;
      }
      case TGMessage.MESSAGE_NOT_CHANGED: {
        // Nothing to do
        break;
      }
      case TGMessage.MESSAGE_REPLACE_REQUIRED: {
        TdApi.Message message = msg.getMessage(messageId);
        replaceMessage(msg, index, messageId, message);
        break;
      }
    }
  }

  public void updateMessagesDeleted (long chatId, long[] messageIds) {
    final long[] xgramDeletedIds = messageIds; // (messageIds is reassigned below)
    if (xgramDeferWhileSliding(() -> updateMessagesDeleted(chatId, xgramDeletedIds))) {
      return; // XGram, frame drops
    }
    // XGram: messages others deleted stay in the chat, marked as deleted.
    if (!inSpecialMode()) {
      messageIds = com.fahadali.xgram.history.XgramDeleted.keepInChat(this, tdlib, chatId, messageIds);
      if (messageIds.length == 0) {
        return;
      }
    }
    controller.removeReply(chatId, messageIds);
    controller.onMessagesDeleted(chatId, messageIds);

    int removedCount = 0;
    int removedUnreadCount = 0;
    int selectedCount = controller.getSelectedMessageCount();
    boolean unselectedSomeMessages = false;

    TdApi.Chat chat = tdlib.chatStrict(chatId);
    ThreadInfo messageThread = loader.getMessageThread();
    long lastReadInboxMessageId = messageThread != null ? messageThread.getLastReadInboxMessageId() : chat.lastReadInboxMessageId;

    int index = 0;
    main: while (index < adapter.getMessageCount()) {
      TGMessage item = adapter.getMessage(index);

      for (long messageId : messageIds) {
        switch (item.removeMessage(messageId)) {
          case TGMessage.REMOVE_NOTHING: {
            @TGMessage.MessageChangeType int changeType = item.removeMessagePreview(chatId, messageId);
            if (changeType != TGMessage.MESSAGE_NOT_CHANGED) {
              handleMessageChange(item, index, messageId, changeType);
            }
            break;
          }
          case TGMessage.REMOVE_COMBINATION: {
            if (controller.unselectMessage(messageId, item)) {
              selectedCount--;
              unselectedSomeMessages = true;
            }
            if (!item.isOutgoing() && messageId > lastReadInboxMessageId) {
              removedUnreadCount++;
            }
            if (++removedCount == messageIds.length) {
              break main;
            } else {
              continue main;
            }
          }
          case TGMessage.REMOVE_COMPLETELY: {
            if (messageIds.length <= 20 && com.fahadali.xgram.history.XgramDeleted.isSelfDeleted(tdlib, item.getChatId(), messageId)) {
              com.fahadali.xgram.chats.XgramDust.play(item.findCurrentView()); // XGram: as Telegram, what you delete turns to dust
            }
            xgramArmListAnimation(); // XGram: the message fades out and the gap closes on a spring
            TGMessage removed = adapter.removeItem(index);
            if (controller.unselectMessage(messageId, removed)) {
              selectedCount--;
              unselectedSomeMessages = true;
            }
            if (!item.isOutgoing() && messageId > lastReadInboxMessageId) {
              removedUnreadCount++;
            }
            if (++removedCount == messageIds.length) {
              break main;
            } else {
              continue main;
            }
          }
        }
      }

      index++;
    }

    if (unselectedSomeMessages) {
      if (selectedCount == 0) {
        controller.closeSelectMode();
      } else {
        controller.setSelectedCount(selectedCount);
      }
    }

    if (removedCount > 0) {
      int messageCount = adapter.getMessageCount();
      if (messageCount == 0) {
        if (loader.canLoadTop() || loader.canLoadBottom()) {
          controller.reloadData();
        } else {
          clear();
        }
      } else if (messageCount == 1 && adapter.getMessage(0) instanceof TGMessageBotInfo) {
        rebuildFirstItem(false, false);
        controller.showActionBotButton();
      }
      controller.xgramUndoBubblesAfterNewMessage(); // XGram: Undo send, the faded bubbles merge under the new newest message in this pass
    }
    if (messageThread != null) {
      if (areScheduled()) {
        messageThread.updateMessagesDeleted(messageIds, /* removedCount */ 0, /* removedUnreadCount */ 0);
      } else {
        messageThread.updateMessagesDeleted(messageIds, removedCount, removedUnreadCount);
      }
    }
  }

  public void updateChatReadOutbox (long lastReadOutboxMessageId) {
    if (xgramDeferWhileSliding(() -> updateChatReadOutbox(lastReadOutboxMessageId))) {
      return; // XGram, frame drops: also reaches the messages that wait for the slide, as it comes after them
    }
    TGMessage item, prevItem = null;
    for (int i = adapter.getMessageCount() - 1; i >= 0; i--) {
      item = adapter.getMessage(i);
      if (item.isOutgoing() && item.updateUnread(lastReadOutboxMessageId, prevItem)) {
        invalidateViewAt(i);
      }
      prevItem = item;
    }
  }

  // Collectors

  public MediaStack collectMedias (final long fromMessageId, final boolean isSponsored, @Nullable TdApi.SearchMessagesFilter filter) {
    ArrayList<TGMessage> items = adapter.getItems();
    if (items == null) {
      return null;
    }

    final ArrayList<MediaItem> result = new ArrayList<>();

    AtomicBoolean found = new AtomicBoolean();
    AtomicInteger addedAfter = new AtomicInteger();

    RunnableData<MediaItem> addItem = item -> {
      if (item != null) {
        result.add(0, item);
        if (found.get()) {
          addedAfter.incrementAndGet();
        }
      }
    };
    RunnableData<TdApi.Message> callback = message -> {
      if (Td.isSecret(message.content))
        return;
      boolean matchesFilter = filter == null || Td.matchesFilter(message, filter);
      MediaItem item = matchesFilter ? MediaItem.valueOf(controller.context(), tdlib, message) : null;
      if (item != null) {
        addItem.runWithData(item);
        if (message.id == fromMessageId) {
          found.set(true);
        }
      }
    };

    for (TGMessage parsedMessage : items) {
      if (parsedMessage.isSponsoredMessage() != isSponsored) {
        continue;
      }
      if (!isSponsored) {
        parsedMessage.iterate(callback, true);
        continue;
      }
      if (Td.matchesFilter(parsedMessage.getMessage(), filter)) {
        MediaItem item = MediaItem.valueOf(controller.context(), tdlib, parsedMessage.getChatId(), parsedMessage.getSponsoredMessage());
        if (item != null) {
          addItem.runWithData(item);
          if (parsedMessage.getId() == fromMessageId) {
            found.set(true);
          }
        }
      }
    }

    if (!found.get()) {
      return null;
    }

    MediaStack stack;
    stack = new MediaStack(controller.context(), tdlib);
    stack.set(addedAfter.get(), result);
    stack.setReverseModeHint(false);
    stack.setForceThumbsHint(false);

    return stack;
  }

  // Reading messages

  private boolean parentPaused, parentFocused, parentHidden;

  public void setParentHidden (boolean isHidden) {
    if (this.parentHidden != isHidden) {
      this.parentHidden = isHidden;
      checkFocus();
    }
  }

  public void setParentFocused (boolean isFocused) {
    if (this.parentFocused != isFocused) {
      this.parentFocused = isFocused;
      checkFocus();
    }
  }

  public void setParentPaused (boolean isPaused) {
    if (this.parentPaused != isPaused) {
      this.parentPaused = isPaused;
      checkFocus();
    }
  }

  private void checkFocus () {
    boolean passcodeShowing = controller.context().isPasscodeShowing();
    if (Log.isEnabled(Log.TAG_MESSAGES_LOADER)) {
      Log.i(Log.TAG_MESSAGES_LOADER, "MessagesManager checkFocus parentFocused:%b, parentPaused:%b, isFocused:%b, passcodeShowing:%b", parentFocused, parentPaused, isFocused, passcodeShowing);
    }
    setFocused(parentFocused && !parentPaused && !passcodeShowing);
  }

  public boolean needRemoveDuplicates () {
    switch (loader.getSpecialMode()) {
      case MessagesLoader.SPECIAL_MODE_EVENT_LOG:
      case MessagesLoader.SPECIAL_MODE_RESTRICTED:
        return false;
    }
    return true;
  }

  public boolean needSort () {
    return loader.getSpecialMode() == MessagesLoader.SPECIAL_MODE_SCHEDULED;
  }

  @Override
  public void onPasscodeShowing (BaseActivity context, boolean isShowing) {
    checkFocus();
  }

  private boolean isFocused;

  private void setFocused (boolean isFocused) {
    if (this.isFocused != isFocused) {
      if (Log.isEnabled(Log.TAG_MESSAGES_LOADER)) {
        Log.i(Log.TAG_MESSAGES_LOADER, "MessagesManager isFocused -> %b", isFocused);
      }
      if (isFocused) {
        this.isFocused = true;
        onFocus();
      } else {
        // The position is saved while the chat is still focused
        onBlur();
        this.isFocused = false;
      }
    }
  }

  private boolean hasVisibleProtectedContent;

  public boolean hasVisibleProtectedContent () {
    return hasVisibleProtectedContent;
  }

  private void setHasVisibleProtectedContent (boolean hasProtectedContent) {
    if (this.hasVisibleProtectedContent != hasProtectedContent) {
      this.hasVisibleProtectedContent = hasProtectedContent;
      controller.context().checkDisallowScreenshots();
    }
  }

  private boolean isHeaderVisible;

  public boolean isHeaderVisible () {
    return isHeaderVisible;
  }

  public void setHeaderVisible (boolean headerVisible) {
    if (this.isHeaderVisible != headerVisible) {
      this.isHeaderVisible = headerVisible;
      TGMessage message = adapter.getMessage(getActiveMessageCount() - 1);
      if (message != null) {
        message.updateDate();
        controller.getMessagesView().invalidate();
      }
    }
  }

  public boolean isFocused () {
    return isFocused;
  }

  private void onBlur () {
    saveScrollPosition();
  }

  public boolean readMessagesDisabled () {
    return controller.isInForceTouchMode() || Settings.instance().dontReadMessages() ||
      // XGram: ghost mode. Channels have no read receipts, so they are read normally.
      com.fahadali.xgram.ghost.XgramGhost.dontReadMessages(tdlib, loader.getChatId());
  }

  private boolean canRead () {
    return !(inSpecialMode() || readMessagesDisabled());
  }

  private void saveScrollPosition () {
    // XGram: ghost mode's "don't read" keeps messages unread on the server only: where the chat was left is still
    // saved here, or a chat left at the bottom would reopen at an old position every time.
    if (inSpecialMode() || controller.isInForceTouchMode() || Settings.instance().dontReadMessages()) {
      return;
    }

    if (!isFocused) {
      return;
    }

    int firstVisibleItemPosition = manager.findFirstVisibleItemPosition();
    int lastVisibleItemPosition = manager.findLastVisibleItemPosition();

    int overlayHeight = getExtraScrollSpacing();
    if (firstVisibleItemPosition != RecyclerView.NO_POSITION) {
      while (firstVisibleItemPosition != lastVisibleItemPosition) {
        View view = manager.findViewByPosition(firstVisibleItemPosition);
        if (view == null) {
          break;
        }
        int top = calculateOffsetInPixels(view, 0) + view.getMeasuredHeight();
        if (overlayHeight == 0 || top > overlayHeight) {
          TGMessage message = adapter.getMessage(firstVisibleItemPosition);
          if (message == null || !message.isSponsoredMessage() || (firstVisibleItemPosition == 0 && !loader.canLoadBottom())) {
            break;
          }
        }
        firstVisibleItemPosition++;
      }
    }

    long scrollChatId = 0;
    long scrollMessageId = 0, scrollMessageChatId = 0;
    long[] returnToMessageIds = this.returnToMessageIds;
    long[] scrollMessageOtherIds = null;
    int scrollOffsetInPixels = 0;
    boolean readFully = false;
    long topEndMessageId = 0;

    TGMessage message = adapter.getMessage(firstVisibleItemPosition);

    if (firstVisibleItemPosition != RecyclerView.NO_POSITION && MessagesHolder.isMessageType(adapter.getItemViewType(firstVisibleItemPosition))) {
      boolean isBottomSponsored = adapter.getBottomMessage() != null && adapter.getBottomMessage().isSponsoredMessage() && adapter.getMessageCount() > 1;

      ThreadInfo threadInfo = loader.getMessageThread();
      if (message != null && message.getChatId() != 0) {
        scrollMessageChatId = message.getChatId();
        scrollMessageId = message.getBiggestId();
        scrollMessageOtherIds = message.getOtherMessageIds(scrollMessageId);
        scrollChatId = message.getChatId();
        if (threadInfo != null) {
          readFully = scrollChatId == loader.getChatId() && threadInfo.getLastMessageId() == scrollMessageId;
        } else {
          TdApi.Chat chat = tdlib.chat(scrollChatId);
          readFully = chat != null && chat.lastMessage != null && chat.lastMessage.id == scrollMessageId;
          if (!readFully && loader.xgramTopicKey() instanceof TdApi.MessageTopicForum) {
            // XGram: in a forum topic the chat's last message may be another topic's: the topic's own bottom counts.
            readFully = firstVisibleItemPosition == 0 && !loader.canLoadBottom();
          }
        }
        View view = manager.findViewByPosition(firstVisibleItemPosition);
        if (view != null && view.getParent() != null) {
          scrollOffsetInPixels = calculateOffsetInPixels(view, message.getExtraPadding());
        }
        final View bottomView = manager.findViewByPosition(isBottomSponsored ? 1 : 0);
        final boolean isAtEnd = bottomView != null && bottomView.getParent() != null &&
          calculateOffsetInPixels(bottomView, 0) >= 0 && !loader.canLoadBottom();
        if (isAtEnd && !hasReturnMessage()) {
          scrollMessageId = scrollMessageChatId = scrollOffsetInPixels = 0;
          scrollMessageOtherIds = null;
        } else if (isBottomSponsored) {
          if (message.isSponsoredMessage()) {
            // the bottom VISIBLE message is sponsored - no need to save that data
            scrollMessageId = scrollMessageChatId = scrollOffsetInPixels = 0;
            scrollMessageOtherIds = null;
            readFully = true;
          }
        }
      }

      //if (adapter.getBottomMessage())
    } else if (isTotallyEmpty()) {
      scrollChatId = loader != null ? loader.getChatId() : 0;
    } else {
      return;
    }

    if (!loader.canLoadTop()) {
      TGMessage topMessage = adapter.getMessage(getActiveMessageCount() - 1);
      if (topMessage != null && topMessage.getChatId() == loader.getChatId()) {
        topEndMessageId = topMessage.getSmallestId();
      }
    }

    if (scrollChatId != 0) {
      final int accountId = tdlib.id();
      final long chatId = loader.getChatId();
      final TdApi.MessageTopic topicId = loader.xgramTopicKey(); // XGram: a forum topic keeps its own position, apart from the merged history
      Settings.SavedMessageId savedMessageId = new Settings.SavedMessageId(
        new MessageId(scrollMessageChatId, scrollMessageId, scrollMessageOtherIds),
        scrollOffsetInPixels,
        returnToMessageIds,
        readFully, topEndMessageId,
        findVisibleStates(),
        returnToStates
      );
      Settings.instance().setScrollMessageId(accountId,
        chatId, topicId,
        savedMessageId
      );
      if (Config.ENABLE_TEST_HOOKS) {
        // Builds of tests: checks count the saves while a message changes its height
        android.util.Log.i("ScrollPosition", "saved " + chatId);
      }

      if (pinnedMessages != null && chatId == scrollMessageChatId) {
        pinnedMessages.ensureMessageAvailability(scrollMessageId);
      }
    }
  }

  private @Nullable Settings.MessageState[] findVisibleStates () {
    // Of messages on the screen, so that the chat opens with them as they are, e.g. at the same
    // height when a code block wraps its lines
    final int first = manager.findFirstVisibleItemPosition();
    final int last = manager.findLastVisibleItemPosition();
    ArrayList<Settings.MessageState> states = null;
    for (int i = first; first != RecyclerView.NO_POSITION && i <= last; i++) {
      final TGMessage message = adapter.getMessage(i);
      final Settings.MessageState state =
        message != null ? findState(message, message.getId(), 0, false) : null;
      if (state != null) {
        if (states == null) {
          states = new ArrayList<>();
        }
        states.add(state);
      }
    }
    return states != null ? states.toArray(new Settings.MessageState[0]) : null;
  }

  private @Nullable Settings.MessageState findState (
    TGMessage message,
    long messageId,
    int offsetPixels,
    boolean hasPosition
  ) {
    // States that a user left, or null without them unless the position is kept
    final int[] blocks = message.getSwitchedBlocks();
    final int[] resize = messageResize.getKeptChange(message);
    if (blocks == null && resize == null && !hasPosition) {
      return null;
    }
    return new Settings.MessageState(
      messageId,
      message.isDescendantOrSelf(messageId) ? message.getEditDate() : 0,
      offsetPixels,
      blocks,
      resize
    );
  }

  @AnyThread
  @Nullable Settings.MessageState[] findKeptStates () {
    // Kept with the position of the chat, for the messages that it loads first
    final Settings.SavedMessageId saved = isEventLog() ? null : Settings.instance()
      .getScrollMessageId(tdlib.id(), loader.getChatId(), loader.getMessageTopicId());
    return saved != null ? saved.states : null;
  }

  @AnyThread
  @Nullable Settings.MessageState findKeptState (
    TGMessage message,
    @Nullable Settings.MessageState[] states
  ) {
    // A message of a basic group of the history of a supergroup may have the same id
    if (message.getChatId() != loader.getChatId()) {
      return null;
    }
    final Settings.MessageState returnState = this.returnState;
    Settings.MessageState state = Settings.MessageState.find(states, message.getId());
    if (returnState != null && message.isDescendantOrSelf(returnState.messageId)) {
      state = returnState;
    }
    // The newest edit of an album, whose caption may be on another message than this id
    return state != null && message.isDescendantOrSelf(state.messageId) &&
      message.getEditDate() == state.editDate ? state : null;
  }

  private void restoreChanges (List<TGMessage> items) {
    // Blocks are restored by the loader before the layout of the messages
    final Settings.MessageState[] states = findKeptStates();
    for (TGMessage message : items) {
      final Settings.MessageState state = findKeptState(message, states);
      if (state != null && state.resize != null) {
        messageResize.restoreChange(message, state.resize);
      }
    }
  }

  public void onMissedMessagesHintReceived () {
    if (xgramDeferWhileSliding(this::onMissedMessagesHintReceived)) {
      return; // XGram, frame drops: in order with the new messages that wait (it stops adding them at the bottom)
    }
    loader.setCanLoadBottom();
    onCanLoadMoreBottomChanged();
  }

  private void onFocus () {
    viewMessages(false);
    saveScrollPosition();
    checkSponsoredMessages();
  }

  // Highlight message id

  public static final int HIGHLIGHT_MODE_WITHOUT_HIGHLIGHT = -2;
  public static final int HIGHLIGHT_MODE_START  = -1;
  public static final int HIGHLIGHT_MODE_NONE   = 0;
  public static final int HIGHLIGHT_MODE_NORMAL = 1;
  public static final int HIGHLIGHT_MODE_UNREAD = 2;
  public static final int HIGHLIGHT_MODE_POSITION_RESTORE = 3;
  public static final int HIGHLIGHT_MODE_UNREAD_NEXT = 4;
  public static final int HIGHLIGHT_MODE_NORMAL_NEXT = 5;

  private MessageId highlightMessageId;
  private int highlightMode;
  public void setHighlightMessageId (MessageId messageId, int highlightMode) {
    this.highlightMessageId = messageId;
    this.highlightMode = highlightMode;
  }

  // Empty text

  /**
   * XGram M3E: the empty chat card (MessagesHolder with Expressive design), with an icon by context: the chat bubble,
   * the lock in a secret chat, history in the recent actions, schedule in scheduled messages and reminders. While
   * loading, the contained loading indicator.
   */
  public void xgramBindEmptyChat (com.fahadali.xgram.appearance.XgramR5Chat.EmptyChatView view, boolean isLoaded) {
    if (!isLoaded) {
      view.bindLoading();
      return;
    }
    if (loader.getSpecialMode() == MessagesLoader.SPECIAL_MODE_RESTRICTED) {
      String restrictionText = Lang.getRestrictionText(tdlib.chatRestriction(loader.getChatId()));
      if (!StringUtils.isEmpty(restrictionText)) {
        view.bind(R.drawable.baseline_block_24, null, restrictionText, false, null);
        return;
      }
    }
    if (isEventLog()) {
      final String source;
      if (StringUtils.isEmpty(eventLogQuery) && eventLogUserIds == null && eventLogFilters == null) {
        source = Lang.getString(isChannel() ? R.string.EventLogEmptyChannel : R.string.EventLogEmpty);
      } else if (StringUtils.isEmpty(eventLogQuery)) {
        source = Lang.getString(R.string.EventLogEmptySearch);
      } else {
        view.bind(R.drawable.baseline_history_24, null, Lang.getStringBold(R.string.EventLogEmptyTextSearch, eventLogQuery), false, null);
        return;
      }
      String[] parts = new String[2];
      com.fahadali.xgram.appearance.XgramR5Chat.splitBoldTitle(source, parts);
      // Telegram X breaks these lines by hand for its narrow text: the card wraps them itself
      view.bind(R.drawable.baseline_history_24, parts[0], parts[1] != null ? parts[1].replace('\n', ' ') : null, false, null);
      return;
    }
    if (controller.areScheduledOnly()) {
      final boolean reminders = controller.isSelfChat();
      view.bind(R.drawable.baseline_schedule_24,
        com.fahadali.xgram.appearance.XgramR5Chat.englishOr(reminders ? R.string.XgramR5ChatEmptyRemindersTitle : R.string.XgramR5ChatEmptyScheduledTitle, R.string.NoMessages),
        com.fahadali.xgram.appearance.XgramR5Chat.englishOr(reminders ? R.string.XgramR5ChatEmptyRemindersText : R.string.XgramR5ChatEmptyScheduledText, 0),
        false, null);
      return;
    }
    if (controller.isSecretChat()) {
      view.bind(R.drawable.baseline_lock_24, com.fahadali.xgram.appearance.XgramR5Chat.englishOr(R.string.XgramR5ChatEmptySecretTitle, R.string.SecretChats),
        Lang.getString(R.string.format_EncryptedDescription, Lang.getString(R.string.EncryptedDescription1), Lang.getString(R.string.EncryptedDescription2), Lang.getString(R.string.EncryptedDescription3), Lang.getString(R.string.EncryptedDescription4)),
        true, controller.xgramCanSayHi() ? controller::xgramSayHi : null);
      return;
    }
    if (controller.inPreviewSearchMode()) {
      view.bind(R.drawable.baseline_search_24, com.fahadali.xgram.appearance.XgramR5Chat.englishOr(R.string.XgramR5ChatEmptySearchTitle, R.string.NoMessages), null, false, null);
      return;
    }
    view.bind(R.drawable.baseline_chat_bubble_24,
      com.fahadali.xgram.appearance.XgramR5Chat.englishOr(R.string.XgramR5ChatEmptyTitle, R.string.NoMessages),
      com.fahadali.xgram.appearance.XgramR5Chat.englishOr(R.string.XgramR5ChatEmptyText, 0),
      false, controller.xgramCanSayHi() ? controller::xgramSayHi : null);
    if (xgramGreetingApplies()) {
      if (xgramGreetingSticker != null && xgramGreetingChatId == loader.getChatId()) {
        view.bindGreeting(tdlib, xgramGreetingSticker, this::xgramSendGreeting);
      } else {
        xgramLoadGreeting();
      }
    }
  }

  // XGram: as Telegram, a greeting sticker in an empty private chat (both designs); tapping it sends it

  private @Nullable org.thunderdog.challegram.component.sticker.TGStickerObj xgramGreetingSticker;
  private long xgramGreetingChatId;
  private boolean xgramGreetingLoading;

  private boolean xgramGreetingApplies () {
    return loader.getSpecialMode() == MessagesLoader.SPECIAL_MODE_NONE && !controller.isSecretChat() && !controller.inPreviewSearchMode() &&
      controller.xgramCanSayHi() && com.fahadali.xgram.chats.XgramGreetingSticker.applies(tdlib, loader.getChatId());
  }

  private void xgramLoadGreeting () {
    final long chatId = loader.getChatId();
    if (xgramGreetingChatId != chatId) {
      xgramGreetingChatId = chatId;
      xgramGreetingSticker = null;
      xgramGreetingLoading = false;
    }
    if (xgramGreetingLoading) {
      return;
    }
    xgramGreetingLoading = true;
    com.fahadali.xgram.chats.XgramGreetingSticker.load(tdlib, sticker -> {
      if (xgramGreetingChatId != chatId || loader.getChatId() != chatId || sticker == null) {
        return;
      }
      xgramGreetingSticker = sticker;
      if (adapter.getItemCount() == 1 && adapter.getItemViewType(0) == ListItem.TYPE_CHAT_EMPTY) {
        adapter.notifyItemChanged(0);
      }
    });
  }

  private void xgramSendGreeting () {
    if (xgramGreetingSticker != null && xgramGreetingApplies()) {
      View view = controller.getMessagesView();
      controller.onSendSticker(view, xgramGreetingSticker, Td.newSendOptions());
    }
  }

  /** XGram: the classic design's empty chat: the greeting sticker under "No messages" (null when it has none). */
  public @Nullable org.thunderdog.challegram.component.sticker.TGStickerObj xgramClassicGreeting () {
    if (!xgramGreetingApplies()) {
      return null;
    }
    if (xgramGreetingSticker == null || xgramGreetingChatId != loader.getChatId()) {
      xgramLoadGreeting();
      return null;
    }
    return xgramGreetingSticker;
  }

  public void xgramSendGreetingSticker () {
    xgramSendGreeting();
  }

  public void setEmptyText (TextView view, boolean isLoaded) {
    if (loader.getSpecialMode() == MessagesLoader.SPECIAL_MODE_RESTRICTED) {
      String restrictionText = Lang.getRestrictionText(tdlib.chatRestriction(loader.getChatId()));
      if (!StringUtils.isEmpty(restrictionText)) {
        view.setText(restrictionText);
        return;
      }
    }
    if (!isEventLog()) {
      view.setText(Lang.getString(isLoaded ? R.string.NoMessages : R.string.LoadingMessages));
      return;
    }

    if (!isLoaded) {
      view.setText(Lang.getString(R.string.LoadingActions));
      return;
    }

    if (StringUtils.isEmpty(eventLogQuery) && eventLogUserIds == null && eventLogFilters == null) {
      view.setText(Strings.replaceBoldTokens(Lang.getString(isChannel() ? R.string.EventLogEmptyChannel : R.string.EventLogEmpty)));
    } else if (StringUtils.isEmpty(eventLogQuery)) {
      view.setText(Strings.replaceBoldTokens(Lang.getString(R.string.EventLogEmptySearch)));
    } else {
      view.setText(Lang.getStringBold(R.string.EventLogEmptyTextSearch, eventLogQuery));
    }
  }

  // Mentions

  private ArrayList<TdApi.Message> closestMentions;
  private CancellableResultHandler mentionsHandler;

  public int getMinimumDate () {
    if (!loader.canLoadTop()) {
      TGMessage msg = adapter.getTopMessage();
      if (msg != null) {
        return msg.getDate();
      }
    }
    return -1;
  }

  public int getMaximumDate () {
    if (!loader.canLoadBottom()) {
      TGMessage msg = adapter.getBottomMessage();
      if (msg != null) {
        return msg.getDate();
      }
    }
    return -1;
  }

  public void scrollToNextMention () {
    if (closestMentions != null && !closestMentions.isEmpty()) {
      TdApi.Message message = closestMentions.remove(0);
      highlightMessage(new MessageId(message.chatId, message.id), HIGHLIGHT_MODE_NORMAL, null, true);
      return;
    }
    if (mentionsHandler != null) {
      return;
    }
    final long fromMessageId;
    if (lastViewedMentionMessageId != 0) {
      fromMessageId = lastViewedMentionMessageId;
    } else {
      TGMessage message = adapter.getTopMessage();
      if (message == null) {
        return;
      }
      fromMessageId = message.getBiggestId();
    }
    final long chatId = loader.getChatId();
    final TdApi.MessageTopic topicId = loader.getTopicId();
    final AtomicBoolean isRetry = new AtomicBoolean();
    mentionsHandler = new CancellableResultHandler() {
      @Override
      public void processResult (final TdApi.Object object) {
        if (object.getConstructor() == TdApi.FoundChatMessages.CONSTRUCTOR) {
          TdApi.FoundChatMessages messages = (TdApi.FoundChatMessages) object;
          if (messages.totalCount > 0 && messages.messages.length == 0 && isRetry.getAndSet(true)) {
            tdlib.client().send(new TdApi.SearchChatMessages(chatId, topicId, null, null, 0, 0, 10, new TdApi.SearchMessagesFilterUnreadMention()), this);
          } else {
            setMentions(this, messages, isRetry.get() ? 0 : fromMessageId);
          }
        } else {
          setMentions(this, null, fromMessageId);
        }
      }
    };
    tdlib.client().send(new TdApi.SearchChatMessages(chatId, topicId, null, null, fromMessageId, -9, 10, new TdApi.SearchMessagesFilterUnreadMention()), mentionsHandler);
  }

  private void setMentions (final CancellableResultHandler handler, final TdApi.FoundChatMessages messages, final long fromMessageId) {
    tdlib.ui().post(() -> {
      if (handler == mentionsHandler) {
        mentionsHandler = null;
        if (messages != null && messages.messages.length > 0) {
          setMentionsImpl(messages.messages, fromMessageId);
        }
      }
    });
  }

  private void setMentionsImpl (final TdApi.Message[] messages, final long fromMessageId) {
    ArrayList<TdApi.Message> mentions = new ArrayList<>(messages.length);
    Collections.addAll(mentions, messages);
    this.closestMentions = mentions;
    if (!mentions.isEmpty()) {
      scrollToNextMention();
    }
  }



  // Reactions

  private ArrayList<TdApi.Message> closestUnreadReactions;
  private CancellableResultHandler reactionsHandler;
  private long lastViewedReactionMessageId = 0;
  private Runnable messageViewer;

  private void setUnreadReactions (final CancellableResultHandler handler, final TdApi.FoundChatMessages messages, final long fromMessageId) {
    tdlib.ui().post(() -> {
      if (handler == reactionsHandler) {
        reactionsHandler = null;
        if (messages != null && messages.messages.length > 0) {
          setUnreadReactionsImpl(messages.messages, fromMessageId);
        }
      }
    });
  }

  private void setUnreadReactionsImpl (final TdApi.Message[] messages, final long fromMessageId) {
    ArrayList<TdApi.Message> reactions = new ArrayList<>(messages.length);
    Collections.addAll(reactions, messages);
    this.closestUnreadReactions = reactions;
    if (!reactions.isEmpty()) {
      scrollToNextUnreadReaction();
    }
  }

  public void scrollToNextUnreadReaction () {
    if (closestUnreadReactions != null && !closestUnreadReactions.isEmpty()) {
      TdApi.Message message = closestUnreadReactions.remove(0);
      highlightMessage(new MessageId(message.chatId, message.id), HIGHLIGHT_MODE_NORMAL, null, true);
      return;
    }
    if (reactionsHandler != null) {
      return;
    }
    final long fromMessageId;
    if (lastViewedReactionMessageId != 0) {
      fromMessageId = lastViewedReactionMessageId;
    } else {
      TGMessage message = adapter.getTopMessage();
      if (message == null) {
        return;
      }
      fromMessageId = message.getBiggestId();
    }
    final long chatId = loader.getChatId();
    final TdApi.MessageTopic topicId = loader.getTopicId();
    final AtomicBoolean isRetry = new AtomicBoolean();
    reactionsHandler = new CancellableResultHandler() {
      @Override
      public void processResult (final TdApi.Object object) {
        if (object.getConstructor() == TdApi.FoundChatMessages.CONSTRUCTOR) {
          TdApi.FoundChatMessages messages = (TdApi.FoundChatMessages) object;
          if (messages.totalCount > 0 && messages.messages.length == 0 && !isRetry.getAndSet(true)) {
            tdlib.client().send(new TdApi.SearchChatMessages(chatId, topicId, null, null, 0, 0, 10, new TdApi.SearchMessagesFilterUnreadReaction()), this);
          } else {
            setUnreadReactions(this, messages, isRetry.get() ? 0 : fromMessageId);
          }
        } else {
          setUnreadReactions(this, null, fromMessageId);
        }
      }
    };
    tdlib.client().send(new TdApi.SearchChatMessages(chatId, topicId, null, null, fromMessageId, -9, 10, new TdApi.SearchMessagesFilterUnreadReaction()), reactionsHandler);
  }



  // Search

  public boolean isReadyToSearch () {
    return !adapter.isEmpty();
  }

  private MessagesSearchManager searchManager;

  public void searchMoveToMessage (MessageId message) {
    if (searchManager == null || message == null) {
      return;
    }
    searchManager.moveToMessage(message);
  }

  public void onPrepareToSearch () {
    if (searchManager == null) {
      searchManager = new MessagesSearchManager(tdlib, this, searchMiddleware);
    }
    searchManager.onPrepare();
  }

  public void search (long chatId, @Nullable ThreadInfo messageThread, @Nullable TdApi.MessageTopic topicId, TdApi.MessageSender sender, TdApi.SearchMessagesFilter filter, boolean isSecret, String input, MessageId foundMessageId) {
    if (isEventLog()) {
      applyEventLogFilters(eventLogFilters, input, eventLogUserIds);
    } else {
      searchManager.search(messageThread != null ? messageThread.getChatId() : chatId, topicId, sender, filter, isSecret, input, foundMessageId);
    }
  }

  public boolean isMessageFound (TdApi.Message message) {
    return (message != null && searchManager != null && controller.inSearchMode() && (searchManager.isMessageFound(message) || controller.inSearchFilteredShowMode()));
  }

  /** XGram: the Saved Messages tag the in-chat search keeps to (null: none). */
  public void xgramSetSavedTag (@Nullable TdApi.ReactionType tag) {
    onPrepareToSearch();
    searchManager.xgramSetSavedTag(tag);
  }

  public void onDestroySearch () {
    searchManager.xgramSetSavedTag(null);
    searchManager.onDismiss();
    if (isEventLog()) {
      applyEventLogFilters(eventLogFilters, "", eventLogUserIds);
    }
  }

  public void moveToNextResult (boolean next) {
    searchManager.moveToNext(next);
  }

  // Delegate

  public int getRecyclerHeight () {
    int height = manager.getHeight();
    if (height != 0 && controller.isFocused()) {
      return height;
    }
    return controller.makeGuessAboutHeight();
  }

  public int getTopOverlayOffset () {
    return controller.getTopOffset() + controller.getBottomOffset();
  }

  public int getTargetHeight () {
    return getRecyclerHeight() - controller.getTopOffset();
  }

  public int getRecyclerWidth () {
    final int width = manager.getWidth();
    if (width != 0 && controller.isFocused()) {
      return width;
    }
    return controller.makeGuessAboutWidth();
  }

  /**
   * XGram: lays a message out for a scroll calculation. {@code width} is the list's own while the chat is focused, and
   * only a guess before (the chat opening, a screen over it): a message laid out already keeps its width then. Laying
   * it out again for the guess left a message on screen in that width (a list doesn't measure an unchanged view again),
   * wider than the pane in two panes.
   */
  private void xgramLayoutForScroll (TGMessage message, int width) {
    if (message.getWidth() == 0 || (manager.getWidth() != 0 && controller.isFocused())) {
      message.buildLayout(width);
    }
  }

  private void stopScroll () {
    RecyclerView recyclerView = controller.getMessagesView();
    if (recyclerView != null) {
      recyclerView.stopScroll();
    }
  }

  private int calculateScrollBy (int index, int offset) {
    return calculateScrollBy(index, offset, false);
  }

  private int calculateScrollBy (int index, int offset, boolean useRoundVideoScrollFix) {
    int firstVisibleItemPosition = manager.findFirstVisibleItemPosition();

    long totalScrollBottom = 0;
    View view = manager.findViewByPosition(firstVisibleItemPosition);
    if (view != null) {
      totalScrollBottom = view.getBottom() - manager.getHeight();
    }

    long desiredScrollBottom = -offset;
    long maxScrollBottom = -manager.getHeight();

    int i = 0;
    int messageCount = adapter.getMessageCount();
    final long roundVideoMessageId = useRoundVideoScrollFix ? TdlibManager.instance().player().getMessageId() : -1;
    while (i < messageCount) {
      TGMessage message = adapter.getMessage(i);
      int messageHeight = message.getHeight();
      if (useRoundVideoScrollFix && message instanceof TGMessageVideo) {
        messageHeight = ((TGMessageVideo) message).getVideoMessageTargetHeight(message.getId() == roundVideoMessageId);
      }

      if (i < firstVisibleItemPosition) {
        totalScrollBottom += messageHeight;
      }
      if (i < index) {
        desiredScrollBottom += messageHeight;
      }
      maxScrollBottom += messageHeight;
      i++;
    }

    if (maxScrollBottom > 0) {
      desiredScrollBottom = Math.max(0, Math.min(maxScrollBottom, desiredScrollBottom));
      if (desiredScrollBottom != totalScrollBottom) {
        return (int) (totalScrollBottom - desiredScrollBottom);
      }
    }

    return 0;
  }

  private void scrollToPositionWithOffset (final int index, final int offset, boolean smooth) {
    scrollToPositionWithOffset(index, offset, smooth, false);
  }

  private void scrollToPositionWithOffset (final int index, final int offset, boolean smooth, boolean useRoundVideoScrollFix) {
    stopScroll();

    if (smooth) {
      int scrollBy = calculateScrollBy(index, offset, useRoundVideoScrollFix);
      if (Math.abs(scrollBy) < controller.getMessagesView().getMeasuredHeight() * (useRoundVideoScrollFix ? 1.5f : 1f)) {
        controller.getMessagesView().smoothScrollBy(0, scrollBy);
      } else {
        scrollToPositionWithOffsetImpl(index, offset);
      }
    } else {
      scrollToPositionWithOffsetImpl(index, offset);
    }
  }

  private void scrollToHistoryStart () {
    int messageCount = adapter.getMessageCount();
    if (messageCount == 0)
      return;
    boolean isTopMessageHeader = isHeaderMessage(adapter.getTopMessage());
    int scrollIndex = isTopMessageHeader ? messageCount - 2 : messageCount - 1;
    if (scrollIndex < 0)
      return;
    TGMessage scrollMessage = adapter.getMessage(scrollIndex);
    if (scrollMessage == null)
      return;
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread != null) {
      int targetHeight = getTargetHeight();
      if (FeatureToggles.SCROLL_TO_HEADER_MESSAGE_ON_THREAD_FIRST_OPEN && isTopMessageHeader) {
        scrollToPositionWithOffsetImpl(messageCount - 1, targetHeight / 2);
        return;
      }
      if (shouldShowThreadHeaderPreview() && isTopMessageHeader) {
        int previewHeight = SettingHolder.measureHeightForType(ListItem.TYPE_MESSAGE_PREVIEW);
        int sumHeight = previewHeight;
        for (int index = scrollIndex; index >= 0; index--) {
          TGMessage message = adapter.getMessage(index);
          if (message == null)
            break;
          sumHeight += message.getHeight();
          if (targetHeight <= sumHeight)
            break;
        }
        if (targetHeight <= sumHeight) {
          controller.showHidePinnedMessage(true, messageThread.getOldestMessage());
          targetHeight -= previewHeight;
        }
      }
      scrollToPositionWithOffsetImpl(scrollIndex, targetHeight - scrollMessage.getHeight());
    } else {
      scrollToPositionWithOffsetImpl(scrollIndex, -scrollMessage.getHeight());
    }
  }

  private void scrollToMessage (int index, TGMessage scrollMessage, int highlightMode, boolean smooth, boolean blocking) {
    final Settings.MessageState returnState = this.returnState;
    this.returnState = null;
    if (returnState != null && highlightMode == HIGHLIGHT_MODE_NORMAL &&
      scrollMessage.isDescendantOrSelf(returnState.messageId)) {
      final int offset = returnState.offsetPixels - scrollMessage.getExtraPadding();
      scrollToPositionWithOffset(index, offset, smooth);
      return;
    }
    if (highlightMode == HIGHLIGHT_MODE_START) {
      scrollToPositionWithOffset(index, 0, false);
      return;
    }
    if (highlightMode == HIGHLIGHT_MODE_POSITION_RESTORE) {
      final int accountId = tdlib.id();
      Settings.SavedMessageId messageId = Settings.instance().getScrollMessageId(accountId, loader.getChatId(), loader.xgramTopicKey()); // XGram: per forum topic
      int offset = messageId != null ? messageId.offsetPixels - scrollMessage.getExtraPadding() : 0;
      this.returnToMessageIds = messageId != null ? messageId.returnToMessageIds : null;
      this.returnToStates =
        messageId != null && Config.RETURN_TO_MESSAGE_STATE ? messageId.returnToStates : null;
      scrollToPositionWithOffset(index, offset, false);
      checkScrollToBottomButton();
      return;
    }

    final int offset = 0; // controller.isPinnedMessageVisible() ? controller.getPinnedMessageHeight() : 0;
    final int width = getRecyclerWidth();
    int height = getTargetHeight();

    xgramLayoutForScroll(scrollMessage, width);
    int fullHeight = scrollMessage.getHeight();

    final boolean isPlayingRoundMessage = scrollMessage.getId() == TdlibManager.instance().player().getMessageId();
    if (isPlayingRoundMessage && scrollMessage instanceof TGMessageVideo) {
      fullHeight = ((TGMessageVideo) scrollMessage).getVideoMessageTargetHeight(true);
    }

    if (fullHeight > height - offset) {
      height -= offset;
    }

    if (highlightMode == HIGHLIGHT_MODE_UNREAD || highlightMode == HIGHLIGHT_MODE_UNREAD_NEXT || fullHeight + scrollMessage.findTopEdge() >= height) {
      scrollToPositionWithOffset(index, height - fullHeight, smooth, isPlayingRoundMessage);
      wasScrollByUser = false;
    } else {
      scrollToPositionWithOffset(index, height / 2 - fullHeight / 2 + scrollMessage.findTopEdge(), smooth, isPlayingRoundMessage);
    }

    // scrollToPositionWithOffsetImpl(index, 0);

    /*int padding = scrollMessage.findTopEdge();
    if ((fullHeight - padding) > height) {
      scrollToPositionWithOffsetImpl(index, height - fullHeight + padding);
    } else {
      int itemHeight = (int) ((float) (fullHeight - padding) * .5f);
      scrollToPositionWithOffsetImpl(index, (int) ((float) height * .5f - itemHeight));
    }
    context.showScrollButton(animateScrollButton);*/
  }

  public boolean isAtVeryBottom () {
    View view = findBottomView();
    return view != null && view.getBottom() == ((View) view.getParent()).getMeasuredHeight() - ((View) view.getParent()).getPaddingBottom();
  }

  /*public boolean canApplyRecyclerOffsets () {
    return (highlightMode != HIGHLIGHT_MODE_POSITION_RESTORE && !isAtVeryBottom()) || (highlightMode == HIGHLIGHT_MODE_UNREAD && unreadBadgeIsUnderTopMessage());
  }

  private boolean unreadBadgeIsUnderTopMessage () {
    if (highlightMessageId == null) {
      return false;
    }
    int i = adapter.indexOfMessageContainer(highlightMessageId);
    if (i != -1) {
      View view = manager.findViewByPosition(i);
      TGMessage msg = adapter.getMessage(i);
      return view != null && view.getTop() <= controller.getPinnedMessageHeight() && msg != null && msg.hasUnreadBadge();
    }
    return false;
  }*/

  private long[] returnToMessageIds;
  // Of messages to return to, with their positions, and of the one that a return goes to until
  // the list is scrolled to it
  private @Nullable Settings.MessageState[] returnToStates;
  private volatile @Nullable Settings.MessageState returnState;

  public long[] extendReturnToMessageIdStack (MessageId addMessageId) {
    final long[] stack;
    if (!hasReturnMessage() || !highlightMessageId.compareTo(addMessageId)) {
      stack = new long[] {addMessageId.getMessageId()};
    } else {
      stack = ArrayUtils.addElement(returnToMessageIds, addMessageId.getMessageId());
    }
    if (Config.RETURN_TO_MESSAGE_STATE) {
      returnToStates = withReturnState(stack, addMessageId.getMessageId());
    }
    return stack;
  }

  private @Nullable Settings.MessageState[] withReturnState (long[] stack, long messageId) {
    // The message that a link is followed from as it's on the screen now
    final ArrayList<Settings.MessageState> states = new ArrayList<>();
    final Settings.MessageState[] kept = retainStates(returnToStates, stack);
    if (kept != null) {
      for (Settings.MessageState state : kept) {
        if (state.messageId != messageId) {
          states.add(state);
        }
      }
    }
    final int index = adapter.indexOfMessageContainer(messageId);
    final TGMessage message = adapter.getMessage(index);
    final View view = index != -1 ? manager.findViewByPosition(index) : null;
    if (message != null && view != null && view.getParent() != null) {
      final int offset = calculateOffsetInPixels(view, message.getExtraPadding());
      states.add(findState(message, messageId, offset, true));
    }
    return states.isEmpty() ? null : states.toArray(new Settings.MessageState[0]);
  }

  private static @Nullable Settings.MessageState[] retainStates (
    @Nullable Settings.MessageState[] states,
    @Nullable long[] messageIds
  ) {
    if (states == null || messageIds == null) {
      return null;
    }
    final ArrayList<Settings.MessageState> kept = new ArrayList<>(states.length);
    for (Settings.MessageState state : states) {
      if (ArrayUtils.indexOf(messageIds, state.messageId) != -1) {
        kept.add(state);
      }
    }
    return kept.isEmpty() ? null : kept.toArray(new Settings.MessageState[0]);
  }

  public void highlightMessage (MessageId messageId, int highlightMode, long[] returnToMessageIds, boolean allowSmooth) {
    if (isEventLog()) {
      return;
    }

    this.highlightMessageId = messageId;
    this.highlightMode = highlightMode;
    if (!Arrays.equals(this.returnToMessageIds, returnToMessageIds)) {
      this.returnToMessageIds = returnToMessageIds;
      this.returnToStates = retainStates(returnToStates, returnToMessageIds);
      saveScrollPosition();
      checkScrollToBottomButton();
    }
    int index = adapter.indexOfMessageContainer(messageId);
    if (index == -1) {
      resetByMessage(messageId, highlightMode);
    } else {
      if ((highlightMode == HIGHLIGHT_MODE_UNREAD_NEXT || highlightMode == HIGHLIGHT_MODE_NORMAL_NEXT) && index > 0) {
        index--;
      }
      TGMessage msg = adapter.getMessage(index);
      msg.highlight(true);
      scrollToMessage(index, msg, highlightMode, allowSmooth, false);
    }
  }

  private String buildSearchResultsCounter (int index, int totalCount, boolean knownIndex, boolean knownTotal) {
    if (knownIndex && knownTotal) {
      return Lang.getXofY(index + 1, totalCount);
    } else if (knownIndex) {
      return Lang.getXofApproximateY(index + 1, totalCount);
    } else if (knownTotal) {
      return Lang.plural(R.string.SearchExactlyResults, totalCount);
    } else {
      return Lang.plural(R.string.SearchApproximateResults, totalCount);
    }
  }

  @Override
  public void showSearchResult (int index, int totalCount, boolean knownIndex, boolean knownTotalCount, MessageId messageId) {
    switch (index) {
      case MessagesSearchManager.STATE_LOADING: {
        controller.onChatSearchStarted();
        break;
      }
      case MessagesSearchManager.STATE_NO_INPUT: {
        controller.onChatSearchFinished("", -1, -1);
        break;
      }
      case MessagesSearchManager.STATE_NO_RESULTS: {
        controller.onChatSearchFinished(Lang.getXofY(0, 0), 0, 0);
        break;
      }
      default: {
        controller.onChatSearchFinished(buildSearchResultsCounter(index, totalCount, knownIndex, knownTotalCount), index, totalCount);
        if (messageId != null) {
          highlightMessage(messageId, HIGHLIGHT_MODE_NORMAL, null, true);
        }
        break;
      }
    }
  }

  @Override
  public void onSearchUpdateTotalCount (int index, int totalCount, boolean knownIndex, boolean knownTotalCount) {
    controller.onChatSearchFinished(buildSearchResultsCounter(index, totalCount, knownIndex, knownTotalCount), index, totalCount);
  }

  @Override
  public void onAwaitNext (boolean next) {
    controller.onChatSearchAwaitNext(next);
  }

  @Override
  public void onTryToLoadPrevious () {
    // UI.showToast("Animate try to load previous", Toast.LENGTH_SHORT);
  }

  @Override
  public void onTryToLoadNext () {
    // UI.showToast("Animate try to load next", Toast.LENGTH_SHORT);
  }

  public boolean canSearchNext () {
    return searchManager.canMoveToNext();
  }

  public boolean canSearchPrev () {
    return searchManager.canMoveToPrev();
  }

  public boolean centerMessage (final long chatId, final long messageId, boolean delayed, boolean centered) {
    // TODO if !centered, then make the view just visible, if it's hidden or partially visible
    if (loader.getChatId() != chatId) {
      return false;
    }
    final int i = adapter.indexOfMessageContainer(messageId);
    if (i == -1) {
      return false;
    }

    if (delayed) {
      tdlib.ui().postDelayed(() -> {
        if (loader.getChatId() == chatId) {
          int newIndex = adapter.indexOfMessageContainer(messageId);
          if (newIndex != -1) {
            scrollToMessage(newIndex, adapter.getMessage(newIndex), HIGHLIGHT_MODE_NONE, true, false);
          }
        }
      }, Config.SLOW_VIDEO_SWITCH ? 120 : 40);
    } else {
      scrollToMessage(i, adapter.getMessage(i), HIGHLIGHT_MODE_NONE, true, false);
    }

    // asdf

    return true;
  }


  public static class VideoScrollParameters {
    public boolean canAnimateScrollPosition;
    public TGMessageVideo message;
    public int index;
    public int offset;
    public int dy;
    public int duration;
  }

  public boolean calculateScrollDyForCenterVideoMessage (final long chatId, final long messageId, VideoScrollParameters out) {
    if (loader.getChatId() != chatId) {
      return false;
    }
    final int index = adapter.indexOfMessageContainer(messageId);
    if (index == -1) {
      return false;
    }

    final TGMessage msg = adapter.getMessage(index);
    if (!(msg instanceof TGMessageVideo)) {
      return false;
    }

    final TGMessageVideo message = (TGMessageVideo) msg;

    final int width = getRecyclerWidth();
    final int height = getTargetHeight();

    xgramLayoutForScroll(message, width);
    final int fullHeight = message.getVideoMessageTargetHeight(true);
    final int offset = height / 2 - fullHeight / 2 + message.findTopEdge();
    final int scrollBy = calculateScrollBy(index, offset, true);

    out.message = message;
    out.index = index;
    out.offset = offset;
    out.dy = scrollBy;
    out.canAnimateScrollPosition = Math.abs(scrollBy) < controller.getMessagesView().getMeasuredHeight() * 1.25f;
    out.duration = (int) (TGMessageVideo.RESIZE_DEFAULT_DURATION + ((float) Math.abs(scrollBy) / height) * TGMessageVideo.RESIZE_DEFAULT_DURATION);

    return true;
  }

  // Unread

  public static final int CHATS_THRESHOLD = 1;

  public static boolean canGoUnread (TdApi.Chat chat, @Nullable ThreadInfo threadInfo) {
    if (threadInfo != null) {
      return threadInfo.hasUnreadMessages(chat) && threadInfo.getLastReadInboxMessageId() != 0;
    }
    return chat.unreadCount >= CHATS_THRESHOLD &&
            chat.lastReadInboxMessageId != 0 && chat.lastReadInboxMessageId != MessageId.MAX_VALID_ID &&
            chat.lastMessage != null && chat.lastMessage.id > chat.lastReadInboxMessageId &&
            !chat.lastMessage.isOutgoing;
  }

  public static int getAnchorHighlightMode (int accountId, TdApi.Chat chat, @Nullable ThreadInfo threadInfo) {
    if (chat == null) {
      return HIGHLIGHT_MODE_NONE;
    }
    boolean canGoUnread = canGoUnread(chat, threadInfo);
    Settings.SavedMessageId messageId = Settings.instance().getScrollMessageId(accountId, chat.id,
      threadInfo != null ? threadInfo.getMessageTopicId() : null
    );
    boolean preferUnreadFirst = messageId == null || messageId.readFully;
    if (preferUnreadFirst) {
      if (canGoUnread)
        return HIGHLIGHT_MODE_UNREAD;
      if (messageId != null && messageId.id.getMessageId() != 0)
        return HIGHLIGHT_MODE_POSITION_RESTORE;
    } else {
      if (messageId != null && messageId.id.getMessageId() != 0)
        return HIGHLIGHT_MODE_POSITION_RESTORE;
      if (canGoUnread)
        return HIGHLIGHT_MODE_UNREAD;
    }
    if (threadInfo != null) {
      return HIGHLIGHT_MODE_UNREAD;
    }
    return HIGHLIGHT_MODE_NONE;
  }

  public static MessageId getAnchorMessageId (int accountId, TdApi.Chat chat, @Nullable ThreadInfo threadInfo, int anchorMode) {
    switch (anchorMode) {
      case HIGHLIGHT_MODE_POSITION_RESTORE: {
        Settings.SavedMessageId messageId = Settings.instance().getScrollMessageId(
          accountId, chat.id, threadInfo != null ? threadInfo.getMessageTopicId() : null
        );
        return messageId != null && messageId.id.getMessageId() != 0 ? messageId.id : null;
      }
      case HIGHLIGHT_MODE_UNREAD:
      case HIGHLIGHT_MODE_UNREAD_NEXT: {
        if (threadInfo != null) {
          return new MessageId(threadInfo.getChatId(), threadInfo.getLastReadInboxMessageId() == 0 ? MessageId.MIN_VALID_ID : threadInfo.getLastReadInboxMessageId());
        } else if (chat.lastReadOutboxMessageId == MessageId.MAX_VALID_ID || ChatId.isMultiChat(chat.id)) {
          return new MessageId(chat.id, chat.lastReadInboxMessageId);
        } else {
          return new MessageId(chat.id, Math.max(chat.lastReadOutboxMessageId, chat.lastReadInboxMessageId));
        }
      }
      case HIGHLIGHT_MODE_NORMAL:
      case HIGHLIGHT_MODE_NORMAL_NEXT:
      default: {
        return null;
      }
    }
  }

  // Subscriber

  private long lastSubscribedChatId;
  private @Nullable ThreadInfo lastSubscribedMessageThread;

  private void subscribeForUpdates () {
    long chatId = loader.getChatId();
    if (lastSubscribedChatId != chatId) {
      if (lastSubscribedChatId != 0) {
        controller.unsubscribeFromUpdates(lastSubscribedChatId);
        tdlib.listeners().unsubscribeFromMessageUpdates(lastSubscribedChatId, this);
        tdlib.listeners().unsubscribeFromMessageEditUpdates(lastSubscribedChatId, this);
        tdlib.cache().removeChatMemberStatusListener(lastSubscribedChatId, this);
      }
      lastSubscribedChatId = chatId;
      if (chatId != 0) {
        controller.subscribeToUpdates(chatId);
        tdlib.listeners().subscribeToMessageUpdates(chatId, this);
        tdlib.listeners().subscribeToMessageEditUpdates(chatId, this);
        tdlib.cache().addChatMemberStatusListener(lastSubscribedChatId, this);
      }
    }
    ThreadInfo messageThread = loader.getMessageThread();
    if (lastSubscribedMessageThread != messageThread) {
      if (lastSubscribedMessageThread != null) {
        lastSubscribedMessageThread.removeListener(this);
      }
      lastSubscribedMessageThread = messageThread;
      if (messageThread != null) {
        messageThread.addListener(this);
      }
    }
  }

  private void unsubscribeFromUpdates () {
    if (lastSubscribedChatId != 0) {
      controller.unsubscribeFromUpdates(lastSubscribedChatId);
      tdlib.listeners().unsubscribeFromMessageUpdates(lastSubscribedChatId, this);
      lastSubscribedChatId = 0;
    }
    if (lastSubscribedMessageThread != null) {
      lastSubscribedMessageThread.removeListener(this);
      lastSubscribedMessageThread = null;
    }
  }

  // Updates

  private boolean areScheduled () {
    return loader.getSpecialMode() == MessagesLoader.SPECIAL_MODE_SCHEDULED;
  }

  @Override
  public void onNewMessage (final TdApi.Message message) {
    final ThreadInfo messageThread = loader.getMessageThread();
    // XGram: inside a forum topic only its own messages; filters and shadow-banned senders.
    TdApi.MessageTopic openTopic = loader.xgramTopicKey(); // getMessageTopicId() is null inside a forum topic
    if (openTopic instanceof TdApi.MessageTopicForum && message.topicId != null && !Td.matchesTopic(message.topicId, openTopic)) {
      return;
    }
    if (!inSpecialMode() && com.fahadali.xgram.chats.XgramFilters.isHidden(tdlib, message)) {
      return;
    }
    if (TD.isScheduled(message) == areScheduled()) {
      if (indexOfSentMessage(message.chatId, message.id) != -1)
        return;
      final TdApi.Chat chat = tdlib.chatStrict(message.chatId);
      final TGMessage parsedMessage = TGMessage.valueOf(this, message, chat, messageThread, chatAdmins);
      showMessage(chat.id, parsedMessage);
    } else if (isFocused() && TD.isScheduled(message) && messageThread == null && !com.fahadali.xgram.ghost.XgramGhostSend.isScheduleEnabled()) {
      // XGram: ghost mode sends messages as scheduled ones; they show up in the chat once sent.
      controller.viewScheduledMessages(true);
    }
  }

  private void showMessage (final long chatId, final TGMessage message) {
    message.prepareLayout();
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        updateNewMessage(message);
      }
    });
  }

  public List<TGMessage> parseMessages (List<TdApi.Message> messages) {
    final List<TGMessage> parsedMessages = new ArrayList<>(messages.size());
    final TdApi.Chat chat = tdlib.chatStrict(messages.get(0).chatId);
    final ThreadInfo messageThread = loader.getMessageThread();
    TGMessage cur = null;
    LongSparseArray<TdApi.ChatAdministrator> chatAdmins = this.chatAdmins;
    for (TdApi.Message message : messages) {
      if (cur != null) {
        if (cur.combineWith(message, true)) {
          continue;
        }
        cur.prepareLayout();
        parsedMessages.add(cur);
      }
      cur = TGMessage.valueOf(this, message, chat, messageThread, chatAdmins);
    }
    if (cur != null) {
      cur.prepareLayout();
      parsedMessages.add(cur);
    }
    return parsedMessages;
  }

  /*@Override
  public void __onNewMessages (TdApi.Message[] messages) {
    final TdApi.Chat chat = tdlib.chatStrict(messages[0].chatId);
    TGMessage cur = null;
    SparseArrayCompat<TdApi.ChatAdministrator> chatAdmins = this.chatAdmins;
    for (TdApi.Message message : messages) {
      if (cur != null) {
        if (cur.combineWith(message, true)) {
          continue;
        }
        showMessage(chat.id, cur);
      }
      cur = TGMessage.valueOf(this, message, chat, chatAdmins);
    }
    if (cur != null) {
      showMessage(chat.id, cur);
    }
  }*/

  @Override
  public void onMessageSendSucceeded (final TdApi.Message message, final long oldMessageId) {
    int sentMessageIndex = indexOfSentMessage(message.chatId, oldMessageId);
    if (sentMessageIndex != -1) {
      sentMessages.set(sentMessageIndex, message);
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == message.chatId) {
        updateMessageSendSucceeded(message, oldMessageId);
      }
    });
  }

  @Override
  public void onMessageSendFailed (final TdApi.Message message, final long oldMessageId, TdApi.Error error) {
    tdlib.ui().post(() -> {
      if (loader.getChatId() == message.chatId) {
        controller.xgramOnSendFailed(message); // XGram: unpaid in a chat that charges Stars: offer to pay and send
      }
    });
    int sentMessageIndex = indexOfSentMessage(message.chatId, oldMessageId);
    if (sentMessageIndex != -1) {
      sentMessages.set(sentMessageIndex, message);
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == message.chatId) {
        updateMessageSendFailed(message, oldMessageId);
      }
    });
  }

  @Override
  public void onMessageContentChanged (final long chatId, final long messageId, final TdApi.MessageContent newContent) {
    int sentMessageIndex = indexOfSentMessage(chatId, messageId);
    if (sentMessageIndex != -1) {
      sentMessages.get(sentMessageIndex).content = newContent;
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        updateMessageContent(chatId, messageId, newContent);
      }
    });
  }

  @Override
  public void onMessageEdited (final long chatId, final long messageId, final int editDate, @Nullable final TdApi.ReplyMarkup replyMarkup) {
    int sentMessageIndex = indexOfSentMessage(chatId, messageId);
    if (sentMessageIndex != -1) {
      TdApi.Message msg = sentMessages.get(sentMessageIndex);
      msg.editDate = editDate;
      msg.replyMarkup = replyMarkup;
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        updateMessageEdited(messageId, editDate, replyMarkup);
      }
    });
  }

  @Override
  public void onMessageOpened (final long chatId, final long messageId) {
    int sentMessageIndex = indexOfSentMessage(chatId, messageId);
    if (sentMessageIndex != -1) {
      TD.setMessageOpened(sentMessages.get(sentMessageIndex));
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        updateMessageOpened(messageId);
      }
    });
  }

  @Override
  public void onMessageUnreadReactionsChanged (long chatId, long messageId, @Nullable TdApi.UnreadReaction[] unreadReactions, int unreadReactionCount) {
    int sentMessageIndex = indexOfSentMessage(chatId, messageId);
    if (sentMessageIndex != -1) {
      sentMessages.get(sentMessageIndex).unreadReactions = unreadReactions;
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        updateMessageUnreadReactions(messageId, unreadReactions);
      }
    });
  }

  @Override
  public void onAnimatedEmojiMessageClicked (long chatId, long messageId, TdApi.Sticker sticker) {
    // XGram: the other person tapped a big animated emoji: its effect plays here too, as in Telegram
    tdlib.ui().post(() -> {
      if (loader.getChatId() != chatId || !controller.isFocused()) {
        return;
      }
      int index = adapter.indexOfMessageContainer(messageId);
      if (index != -1) {
        com.fahadali.xgram.chats.XgramMessageEffects.onAnimatedEmojiClicked(adapter.getItem(index), sticker);
      }
    });
  }

  @Override
  public void xgramOnMessageFactCheckChanged (long chatId, long messageId, @Nullable TdApi.FactCheck factCheck) {
    int sentMessageIndex = indexOfSentMessage(chatId, messageId);
    if (sentMessageIndex != -1) {
      sentMessages.get(sentMessageIndex).factCheck = factCheck;
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        xgramUpdateMessageFactCheck(messageId, factCheck);
      }
    });
  }

  @Override
  public void onMessageInteractionInfoChanged (long chatId, long messageId, @Nullable TdApi.MessageInteractionInfo interactionInfo) {
    int sentMessageIndex = indexOfSentMessage(chatId, messageId);
    if (sentMessageIndex != -1) {
      sentMessages.get(sentMessageIndex).interactionInfo = interactionInfo;
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        updateMessageInteractionInfo(messageId, interactionInfo);
      }
    });
  }

  @Override
  public void onMessagePinned (long chatId, long messageId, boolean isPinned) {
    int sentMessageIndex = indexOfSentMessage(chatId, messageId);
    if (sentMessageIndex != -1) {
      sentMessages.get(sentMessageIndex).isPinned = isPinned;
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        updateMessageIsPinned(messageId, isPinned);
      }
    });
  }

  @Override
  public void onMessageMentionRead (final long chatId, final long messageId) {
    int sentMessageIndex = indexOfSentMessage(chatId, messageId);
    if (sentMessageIndex != -1) {
      sentMessages.get(sentMessageIndex).containsUnreadMention = false;
      return;
    }
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        updateMessageMentionRead(messageId);
      }
    });
  }

  @Override
  public void onMessagesDeleted (final long chatId, final long[] messageIds) {
    tdlib.ui().post(() -> {
      if (loader.getChatId() == chatId) {
        updateMessagesDeleted(chatId, messageIds);
      }
    });
  }

  @Override
  public void onMessageThreadReadOutbox (long chatId, TdApi.MessageTopic topicId, long lastReadOutboxMessageId) {
    if (chatId == loader.getChatId() && Td.equalsTo(topicId, loader.getMessageTopicId())) {
      TdApi.Chat chat = tdlib.chat(chatId);
      long lastGlobalReadOutboxMessageId = chat != null ? chat.lastReadOutboxMessageId : 0;
      if (lastReadOutboxMessageId > lastGlobalReadOutboxMessageId) {
        updateChatReadOutbox(lastReadOutboxMessageId);
      }
    }
  }

  private void checkMessageThreadReplyCounter () {
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread == null || inSpecialMode() || loader.canLoadTop() || loader.canLoadBottom())
      return;
    int messageCount = getActiveMessageCount();
    if (messageCount > 10000)
      return;
    int replyCount = 0;
    for (int index = 0; index < messageCount; index++) {
      replyCount += adapter.getItem(index).getMessageCount();
    }
    messageThread.updateReplyCount(replyCount);
  }

  private void checkMessageThreadUnreadCounter () {
    if (manager != null) {
      checkMessageThreadUnreadCounter(manager.findFirstVisibleItemPosition());
    }
  }

  private void checkMessageThreadUnreadCounter (int firstVisibleItemPosition) {
    ThreadInfo messageThread = loader.getMessageThread();
    if (messageThread == null || inSpecialMode() || !isFocused || firstVisibleItemPosition == -1)
      return;
    if (loader.canLoadBottom()) {
      if (messageThread.getUnreadMessageCount() == ThreadInfo.UNKNOWN_UNREAD_MESSAGE_COUNT) {
        View view = manager.findViewByPosition(firstVisibleItemPosition);
        if (view instanceof MessageProvider) {
          TGMessage message = ((MessageProvider) view).getMessage();
          messageThread.updateReadInbox(message.getBiggestId());
        }
        return;
      }
      long lastReadInboxMessageId = messageThread.getLastReadInboxMessageId();
      long maxReadInboxMessageId = lastReadInboxMessageId;
      int readMessageCount = 0;
      for (int index = firstVisibleItemPosition; index < manager.getItemCount(); index++) {
        View view = manager.findViewByPosition(index);
        if (!(view instanceof MessageProvider))
          continue;
        TGMessage message = ((MessageProvider) view).getMessage();
        if (message.isOutgoing())
          continue;
        if (message.isThreadHeader())
          break;
        long inboxMessageId = message.getBiggestId();
        if (inboxMessageId <= lastReadInboxMessageId)
          break;
        maxReadInboxMessageId = Math.max(maxReadInboxMessageId, inboxMessageId);
        readMessageCount += 1 + message.getMessageCountBetween(lastReadInboxMessageId, inboxMessageId);
      }
      if (maxReadInboxMessageId > lastReadInboxMessageId) {
        int unreadMessageCount;
        if (messageThread.getUnreadMessageCount() > readMessageCount) {
          unreadMessageCount = messageThread.getUnreadMessageCount() - readMessageCount;
        } else {
          unreadMessageCount = ThreadInfo.UNKNOWN_UNREAD_MESSAGE_COUNT;
        }
        messageThread.updateReadInbox(maxReadInboxMessageId, unreadMessageCount);
      }
    } else {
      if (firstVisibleItemPosition == 0) {
        messageThread.markAsRead();
        return;
      }
      long lastReadInboxMessageId = messageThread.getLastReadInboxMessageId();
      View firstVisibleItemView = manager.findViewByPosition(firstVisibleItemPosition);
      if (firstVisibleItemView instanceof MessageProvider) {
        TGMessage firstVisibleMessage = ((MessageProvider) firstVisibleItemView).getMessage();
        lastReadInboxMessageId = Math.max(lastReadInboxMessageId, firstVisibleMessage.getBiggestId());
      }
      int unreadMessageCount = 0;
      int messageCount = getActiveMessageCount();
      for (int index = 0; index < messageCount; index++) {
        TGMessage message = adapter.getItem(index);
        if (message.isOutgoing())
          continue;
        if (message.isThreadHeader())
          break;
        long inboxMessageId = message.getBiggestId();
        if (inboxMessageId <= lastReadInboxMessageId)
          break;
        unreadMessageCount += 1 + message.getMessageCountBetween(lastReadInboxMessageId, inboxMessageId);
      }
      messageThread.updateReadInbox(lastReadInboxMessageId, unreadMessageCount);
    }
  }

  // Colors

  public final int getOverlayColor (@ColorId int plainModeColorId, @ColorId int bubbleColorId, @ColorId int bubbleNoWallpaperColorId, @PropertyId int overridePropertyId) {
    if (!useBubbles())
      return Theme.getColor(plainModeColorId);
    float transparency = controller().wallpaper().getBackgroundTransparency();
    if (transparency == 1f) {
      return Theme.getColor(bubbleNoWallpaperColorId);
    } else {
      int color = Theme.getColor(bubbleColorId);
      // XGram: Expressive keeps the mapped M3 roles over a picked wallpaper instead of a tint taken from the image
      float override = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? 0f : Theme.getOverrideProperty(overridePropertyId);
      if (override > 0f)
        color = ColorUtils.fromToArgb(color, controller().wallpaper().getDefaultOverlayColor(color, false), override);
      if (transparency > 0f)
        color = ColorUtils.fromToArgb(color, Theme.getColor(bubbleNoWallpaperColorId), transparency);
      return color;
    }
  }

  public final int getColor (@ColorId int plainModeColorId, @ColorId int bubbleColorId, @ColorId int bubbleNoWallpaperColorId, @PropertyId int overridePropertyId) {
    if (!useBubbles())
      return Theme.getColor(plainModeColorId);
    float transparency = controller().wallpaper().getBackgroundTransparency();
    if (transparency == 1f) {
      return Theme.getColor(bubbleNoWallpaperColorId);
    } else {
      int color = Theme.getColor(bubbleColorId);
      float override = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? 0f : Theme.getOverrideProperty(overridePropertyId);
      if (override > 0f)
        color = ColorUtils.fromToArgb(color, controller().wallpaper().getDefaultOverlayColor(color, true), override);
      if (transparency > 0f)
        color = ColorUtils.fromToArgb(color, Theme.getColor(bubbleNoWallpaperColorId), transparency);
      return color;
    }
  }
}
