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
package com.fahadali.xgram.compose.pages

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.fahadali.xgram.XgramComposeBridge
import com.fahadali.xgram.XgramReorder
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramDoubleTapReaction
import com.fahadali.xgram.chats.XgramForwardOptions
import com.fahadali.xgram.chats.XgramInlineVideo
import com.fahadali.xgram.chats.XgramInputButtonsController
import com.fahadali.xgram.chats.XgramSwipeActions
import com.fahadali.xgram.chats.XgramUndoSend
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.ui.GroupScope
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.layout.XgramKeyboard
import org.thunderdog.challegram.R

/**
 * Chats and messages: the message menu, gestures, sending (the message box, Enter, Undo send), forwarding and deleting,
 * videos, links, reactions in channels, details (seconds, IDs) and Telegram's AI tools.
 */
@Composable
fun MessagesPage() {
  val host = LocalXgramHost.current
  // Double tap reaction: its row names this account's default reaction, read again once that reaction is loaded
  // (checked after every change and focus, so a reaction picked in the grid or on another device is loaded too)
  DisposableEffect(host.tdlib, host.version) {
    var active = true
    XgramDoubleTapReaction.load(host.tdlib) {
      if (active) {
        host.changed()
      }
    }
    onDispose { active = false }
  }
  SettingsPage(title = str(R.string.XgramMessages)) {
    val settings = XgramSettings.instance()
    // Worked out once per build of the page, not while rows are drawn.
    val hidden = XgramComposeBridge.messageMenuHiddenCount()

    // One Settings: Telegram X's Stickers and emoji page (it needs the Settings page under it) and Tweaks' chat items
    group {
      if (com.fahadali.xgram.XgramSettingsLinks.findSettings(host.controller) != null) {
        link(R.id.btn_xgramLinkStickers, s(R.string.StickersAndEmoji)) {
          com.fahadali.xgram.XgramSettingsLinks.open(host.controller, R.id.btn_xgramLinkStickers)
        }
      }
      link(R.id.btn_xgramLinkChatOptions, s(R.string.XgramChatOptions), s(R.string.XgramChatOptionsSub)) {
        com.fahadali.xgram.XgramSettingsLinks.open(host.controller, R.id.btn_xgramLinkChatOptions)
      }
    }

    // No header over this group: its only row is called Message menu already.
    group {
      value(
        R.id.btn_xgramMessageMenu, s(R.string.XgramMessageMenu),
        if (hidden > 0) {
          s(R.string.XgramHiddenCount, hidden)
        } else {
          s(if (XgramReorder.hasOrder(XgramReorder.MESSAGE_MENU)) R.string.XgramOrderCustom else R.string.XgramOrderDefault)
        }
      ) {
        host.openPage(XgramPage.MESSAGE_MENU)
      }
      // The chat's ⋮ menu, trimmed the same way
      val chatMenuHidden = com.fahadali.xgram.chats.XgramChatMenu.hiddenCount()
      value(
        R.id.btn_xgramChatMenu, s(R.string.XgramChatMenu),
        if (chatMenuHidden > 0) {
          s(R.string.XgramHiddenCount, chatMenuHidden)
        } else {
          s(if (XgramReorder.hasOrder(XgramReorder.CHAT_MENU)) R.string.XgramOrderCustom else R.string.XgramOrderDefault)
        }
      ) {
        host.openPage(XgramPage.CHAT_MENU)
      }
    }

    // Voice to text: which engine turns voice messages into text (Telegram, the phone, Gemini with your key)
    group {
      value(R.id.btn_xgramSpeech, s(R.string.XgramSpeechTitle), speechEngineName(settings.speechEngine())) {
        host.openPage(XgramPage.VOICE_TO_TEXT)
      }
    }

    header(R.string.XgramHeaderGestures)
    group {
      swipe(host, settings, R.id.btn_xgramSwipeLeft, R.string.XgramSwipeLeft, toRight = false)
      swipe(host, settings, R.id.btn_xgramSwipeRight, R.string.XgramSwipeRight, toRight = true)
    }
    description(R.string.XgramSwipeInfo)
    group {
      // Select text without the menu: a long press on text that moves selects (XgramTextSelection)
      switch(R.id.btn_xgramTextSelectDrag, s(R.string.XgramSelTextDrag), s(R.string.XgramSelTextDragSub), checked = settings.textSelectDrag()) {
        settings.setTextSelectDrag(it)
      }
      // Double tap on a message: one action for received messages, one for your own (Edit only there); with one set,
      // a single tap opens the menu a moment later
      doubleTap(host, settings, R.id.btn_xgramDoubleTapReact, R.string.XgramDoubleTapReceived, own = false)
      doubleTap(host, settings, R.id.btn_xgramDoubleTapOwn, R.string.XgramDoubleTapOwn, own = true)
      // Double tap reaction: the account's default reaction (TdApi.SetDefaultReactionType), picked in Telegram X's
      // reaction grid (one choice); what a double tap sends first
      value(
        R.id.btn_xgramDoubleTapReaction, s(R.string.XgramDoubleTapReaction), XgramDoubleTapReaction.rowValue(host.tdlib),
        enabled = settings.doubleTapReacts()
      ) {
        host.open(XgramDoubleTapReaction.newPicker(host.activity, host.tdlib))
      }
      // Swipe between emoji categories: a sideways swipe on the emoji panel's grid jumps a category (XgramEmojiCategorySwipe)
      switch(R.id.btn_xgramEmojiCategorySwipe, s(R.string.XgramEmojiCategorySwipe), s(R.string.XgramEmojiCategorySwipeSub), checked = settings.emojiCategorySwipe()) {
        settings.setEmojiCategorySwipe(it)
      }
      switch(R.id.btn_xgramPullToNext, s(R.string.XgramPullToNext), s(R.string.XgramPullToNextSub), checked = settings.pullToNext()) {
        settings.setPullToNext(it)
      }
      switch(R.id.btn_xgramChannelForwardButton, s(R.string.XgramChannelForwardButton), s(R.string.XgramChannelForwardButtonSub), checked = settings.channelForwardButton()) {
        settings.setChannelForwardButton(it)
      }
    }

    header(R.string.XgramHeaderSending)
    group {
      val hiddenButtons = XgramInputButtonsController.hiddenCount()
      value(
        R.id.btn_xgramInputButtons, s(R.string.XgramInputButtons),
        if (hiddenButtons > 0) s(R.string.XgramHiddenCount, hiddenButtons) else s(R.string.XgramAllShown)
      ) {
        host.openPage(XgramPage.INPUT_BUTTONS)
      }
      // Changes the voice and video button, which the buttons above can hide.
      val recordReason = XgramSettingDeps.tapToRecordReason()
      switch(
        R.id.btn_xgramTapToRecord, s(R.string.XgramTapToRecord),
        s(if (recordReason != 0) recordReason else R.string.XgramTapToRecordSub),
        checked = settings.tapToRecord(), enabled = recordReason == 0
      ) {
        settings.setTapToRecord(it)
      }
    }
    description(R.string.XgramTapToRecordInfo)
    group {
      // Off: a video without sound is sent as a video (official Telegram); on: as a GIF when short (Telegram X)
      // Keep screen on: while a chat is open, or while XGram is (media watched in the chat without opening it)
      val keepOn = settings.keepScreenOn()
      val keepOnNames = listOf(
        s(R.string.XgramKeepScreenOnOff) to XgramSettings.KEEP_SCREEN_ON_OFF,
        s(R.string.XgramKeepScreenOnChats) to XgramSettings.KEEP_SCREEN_ON_CHATS,
        s(R.string.XgramKeepScreenOnAlways) to XgramSettings.KEEP_SCREEN_ON_ALWAYS
      )
      value(R.id.btn_xgramKeepScreenOn, s(R.string.XgramKeepScreenOn), keepOnNames.first { it.second == keepOn }.first) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramKeepScreenOn),
            info = s(R.string.XgramKeepScreenOnInfo),
            options = keepOnNames,
            selected = keepOn
          ) { picked ->
            settings.setKeepScreenOn(picked)
          }
        )
      }
      switch(R.id.btn_xgramWordEmoji, s(R.string.XgramWordEmoji), s(R.string.XgramWordEmojiSub), checked = settings.wordEmoji()) {
        settings.setWordEmoji(it)
      }
      switch(R.id.btn_xgramSilentVideoGif, s(R.string.XgramSilentVideoGif), s(R.string.XgramSilentVideoGifSub), checked = settings.silentVideosAsGifs()) {
        settings.setSilentVideosAsGifs(it)
      }
      switch(R.id.btn_xgramPhotosHd, s(R.string.XgramPhotosHd), s(R.string.XgramPhotosHdSub), checked = settings.photosHd()) {
        settings.setPhotosHd(it)
      }
      switch(R.id.btn_xgramStayOnSend, s(R.string.XgramStayOnSend), s(R.string.XgramStayOnSendSub), checked = settings.stayOnSend()) {
        settings.setStayOnSend(it)
      }
    }
    group {
      // Enter to send, the only Enter control: Telegram X's Send with Enter is hidden, its old value carried over once
      // (XgramKeyboard.enterToSend). Auto sends when a hardware keyboard is attached.
      val enterToSend = XgramKeyboard.enterToSend()
      value(R.id.btn_xgramEnterToSend, s(R.string.XgramEnterToSend), XgramKeyboard.enterToSendName(enterToSend)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramEnterToSend),
            options = listOf(XgramSettings.ENTER_TO_SEND_AUTO, XgramSettings.ENTER_TO_SEND_ON, XgramSettings.ENTER_TO_SEND_OFF)
              .map { XgramKeyboard.enterToSendName(it) to it },
            selected = enterToSend
          ) { picked ->
            settings.setEnterToSend(picked)
          }
        )
      }
    }
    description(R.string.XgramEnterToSendInfo)
    group {
      // Undo send: how long a message waits; voice and video messages only wait while it is on.
      val delay = settings.undoSendSeconds()
      value(R.id.btn_xgramUndoSend, s(R.string.XgramUndoSend), XgramUndoSend.delayName(delay)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramUndoSend),
            info = s(R.string.XgramUndoSendChoiceInfo),
            options = XgramSettings.UNDO_SEND_SECONDS.map { XgramUndoSend.delayName(it) to it },
            selected = delay
          ) { picked ->
            settings.setUndoSendSeconds(picked)
          }
        )
      }
      // Faded bubbles in the chat, and only the newest waiting: only read while Undo send is on.
      val optionsReason = XgramSettingDeps.undoSendOptionsReason()
      switch(
        R.id.btn_xgramUndoSendBubbles, s(R.string.XgramUndoSendBubbles),
        s(if (optionsReason != 0) optionsReason else R.string.XgramUndoSendBubblesSub),
        checked = settings.undoSendBubbles(), enabled = optionsReason == 0
      ) {
        settings.setUndoSendBubbles(it)
      }
      switch(
        R.id.btn_xgramUndoSendNewest, s(R.string.XgramUndoSendNewest),
        s(if (optionsReason != 0) optionsReason else R.string.XgramUndoSendNewestSub),
        checked = settings.undoSendNewestOnly(), enabled = optionsReason == 0
      ) {
        settings.setUndoSendNewestOnly(it)
      }
      val voiceReason = XgramSettingDeps.undoSendVoiceReason()
      switch(
        R.id.btn_xgramUndoSendVoice, s(R.string.XgramUndoSendVoice),
        s(if (voiceReason != 0) voiceReason else R.string.XgramUndoSendVoiceSub),
        checked = settings.undoSendVoice(), enabled = voiceReason == 0
      ) {
        settings.setUndoSendVoice(it)
      }
    }
    description(R.string.XgramUndoSendInfo)

    header(R.string.XgramHeaderForwardDelete)
    group {
      // Sender in forwards: whether the forward sheet starts with Show sender or Hide sender, or as the last forward did
      val forwardSender = settings.forwardSender()
      value(R.id.btn_xgramForwardSender, s(R.string.XgramFwdSetting), XgramForwardOptions.defaultName(forwardSender)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramFwdSetting),
            info = s(R.string.XgramFwdSettingInfo),
            options = XgramForwardOptions.DEFAULTS.map { XgramForwardOptions.defaultName(it) to it },
            selected = forwardSender
          ) { picked ->
            settings.setForwardSender(picked)
          }
        )
      }
      switch(
        R.id.btn_xgramDeleteForEveryone, s(R.string.XgramDeleteForEveryone), s(R.string.XgramCheckedByDefault),
        checked = settings.deleteForEveryoneByDefault()
      ) {
        settings.setDeleteForEveryoneByDefault(it)
      }
    }

    // Join requests: the add button asks first, until "Approve, and don't ask again" is picked once
    group {
      switch(R.id.btn_xgramApproveAlways, s(R.string.XgramJoinRequestConfirm), null, checked = !settings.joinRequestApproveDirectly()) {
        settings.setJoinRequestApproveDirectly(!it)
      }
    }
    description(R.string.XgramJoinRequestConfirmInfo)

    // The page's media part: the photo editor and the camera have no settings of their own
    header(R.string.XgramHeaderVideos)
    group {
      switch(R.id.btn_xgramInlineVideo, s(R.string.XgramInlineVideo), s(R.string.XgramInlineVideoSub), checked = settings.inlineVideo()) {
        settings.setInlineVideo(it)
        // Open chats are rebuilt too: whether a video message gets the player is decided when the message is made.
        XgramInlineVideo.postSettingChanged()
      }
      buttons(
        R.id.btn_xgramInlineVideoStart, s(R.string.XgramInlineVideoStart),
        listOf(
          s(R.string.XgramInlineVideoStartAuto) to XgramSettings.INLINE_VIDEO_START_AUTO,
          s(R.string.XgramInlineVideoStartTap) to XgramSettings.INLINE_VIDEO_START_TAP
        ),
        selected = settings.inlineVideoStart(),
        enabled = XgramSettingDeps.inlineVideoStartEnabled() // only read for videos played in the message
      ) {
        settings.setInlineVideoStart(it)
      }
    }
    // What the rows do, or that Telegram X's Autoplay GIFs keeps videos from starting by themselves.
    description(XgramSettingDeps.inlineVideoInfo())
    group {
      switch(
        R.id.btn_xgramVideoAutoHide, s(R.string.XgramVideoAutoHide), s(R.string.XgramVideoAutoHideSub),
        checked = settings.videoAutoHide()
      ) {
        settings.setVideoAutoHide(it)
      }
      switch(R.id.btn_xgramSpoilerNoBlur, s(R.string.XgramSpoilerNoBlur), s(R.string.XgramSpoilerNoBlurSub), checked = settings.spoilerNoBlur()) {
        settings.setSpoilerNoBlur(it)
      }
    }
    description(R.string.XgramVideoAutoHideInfo)

    header(R.string.XgramHeaderLinks)
    group {
      switch(R.id.btn_xgramCleanLinks, s(R.string.XgramCleanLinks), s(R.string.XgramCleanLinksSub), checked = settings.cleanLinks()) {
        settings.setCleanLinks(it)
      }
      switch(R.id.btn_xgramFixLinkPreviews, s(R.string.XgramFixLinkPreviews), s(R.string.XgramFixLinkPreviewsSub), checked = settings.fixLinkPreviews()) {
        settings.setFixLinkPreviews(it)
      }
      switch(R.id.btn_xgramNoLinkPreviews, s(R.string.XgramNoLinkPreviews), s(R.string.XgramNoLinkPreviewsSub), checked = settings.noLinkPreviews()) {
        settings.setNoLinkPreviews(it)
      }
    }
    description(R.string.XgramFixLinkPreviewsInfo)

    header(R.string.XgramR7ChReactHeader)
    group {
      switch(
        R.id.btn_xgramR7ChannelReactions, s(R.string.XgramR7ChReactTitle), s(R.string.XgramR7ChReactSub),
        checked = settings.channelReactions()
      ) {
        // Open chats follow at once: MessagesController listens for the key.
        settings.setChannelReactions(it)
      }
    }
    description(R.string.XgramR7ChReactInfo)

    // Showing more about a message or a profile
    header(R.string.XgramHeaderDetails)
    group {
      switch(R.id.btn_xgramShowSeconds, s(R.string.XgramShowSeconds), s(R.string.XgramShowSecondsSub), checked = settings.showSeconds()) {
        settings.setShowSeconds(it)
      }
      switch(R.id.btn_xgramPlainTimeBottom, s(R.string.XgramPlainTimeBottom), s(R.string.XgramPlainTimeBottomSub), checked = settings.plainTimeAtBottom()) {
        settings.setPlainTimeAtBottom(it)
      }
      switch(R.id.btn_xgramTapTimeDetails, s(R.string.XgramTapTimeDetails), s(R.string.XgramTapTimeDetailsSub), checked = settings.tapTimeForDetails()) {
        settings.setTapTimeForDetails(it)
      }
      switch(R.id.btn_xgramShowPeerIds, s(R.string.XgramShowPeerIds), s(R.string.XgramShowPeerIdsSub), checked = settings.showPeerIds()) {
        settings.setShowPeerIds(it)
      }
    }

    header(R.string.XgramHeaderTelegramAi)
    group {
      switch(R.id.btn_xgramAiTools, s(R.string.XgramAiTools), s(R.string.XgramAiToolsSub), checked = settings.aiTools()) {
        settings.setAiTools(it)
      }
    }
    description(R.string.XgramAiToolsInfo)
  }
}

/** Double tap on a received message or on your own: the action it takes, picked in a sheet. */
private fun GroupScope.doubleTap(host: XgramComposeHost, settings: XgramSettings, id: Int, @StringRes title: Int, own: Boolean) {
  val current = settings.doubleTapAction(own)
  val actions = if (own) XgramSwipeActions.DOUBLE_TAP_OWN else XgramSwipeActions.DOUBLE_TAP_RECEIVED
  value(id, s(title), XgramSwipeActions.name(current)) {
    host.choose(
      ChoiceSpec(
        title = s(title),
        options = actions.map { XgramSwipeActions.name(it) to it },
        selected = current
      ) { action ->
        settings.setDoubleTapAction(own, action)
      }
    )
  }
}

/** Swipe left or right: the action a swipe on a message takes, picked in a sheet. */
private fun GroupScope.swipe(host: XgramComposeHost, settings: XgramSettings, id: Int, @StringRes title: Int, toRight: Boolean) {
  val current = settings.swipeAction(toRight)
  value(id, s(title), XgramSwipeActions.name(current)) {
    host.choose(
      ChoiceSpec(
        title = s(title),
        options = XgramSwipeActions.ACTIONS.map { XgramSwipeActions.name(it) to it },
        selected = current
      ) { action ->
        settings.setSwipeAction(toRight, action)
      }
    )
  }
}
