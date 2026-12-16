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
 * File created on 09/02/2016 at 18:31
 */
package org.thunderdog.challegram.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.annotation.UiThread;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.attach.AvatarPickerManager;
import org.thunderdog.challegram.component.user.UserView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGUser;
import org.thunderdog.challegram.filegen.PhotoGenerationInfo;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.navigation.ActivityResultHandler;
import org.thunderdog.challegram.navigation.BackHeaderButton;
import org.thunderdog.challegram.navigation.EditHeaderView;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.DateChangeListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibCache;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Keyboard;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.unsorted.Size;
import org.thunderdog.challegram.util.Unlockable;
import org.thunderdog.challegram.widget.ListInfoView;

import java.util.ArrayList;

import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.ArrayUtils;

public class CreateGroupController extends ViewController<Void> implements EditHeaderView.ReadyCallback, Unlockable, ActivityResultHandler,
  TdlibCache.UserDataChangeListener, TdlibCache.UserStatusChangeListener, DateChangeListener {

  private final AvatarPickerManager avatarPickerManager;
  private ArrayList<TGUser> members;

  public CreateGroupController (Context context, Tdlib tdlib) {
    super(context, tdlib);
    avatarPickerManager = new AvatarPickerManager(this);
  }

  public void setMembers (ArrayList<TGUser> members) {
    this.members = members;
  }

  private EditHeaderView headerCell;
  private MembersAdapter adapter;
  private RecyclerView recyclerView;

  // XGram M3E: a standard app bar ("New group"); the 96dp avatar picker and the filled "Group name" field (a length
  // counter, IME Done) lead the content, above the members. The EditHeaderView stays as the photo's holder for the
  // avatar picker manager, off screen.
  private final boolean xgram = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
  private @androidx.annotation.Nullable View xgramForm;
  private @androidx.annotation.Nullable org.thunderdog.challegram.widget.MaterialEditTextGroup xgramNameField;
  private @androidx.annotation.Nullable org.thunderdog.challegram.widget.AvatarView xgramAvatar;
  private CharSequence xgramTitle = "";

  private int xgramOffset () {
    return xgram ? 1 : 0;
  }

  @Override
  public CharSequence getName () {
    if (xgram) {
      return com.fahadali.xgram.appearance.XgramR6B6Lists.title(R.string.NewGroup);
    }
    return super.getName();
  }

  private View xgramNewForm (Context context) {
    android.widget.LinearLayout form = new android.widget.LinearLayout(context) {
      @Override
      protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
        // the field: the width less 16dp on each side, at most 480dp, centred (the inner Fold screen, landscape)
        View field = getChildCount() > 1 ? getChildAt(1) : null;
        if (field != null && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
          int want = Math.max(0, Math.min(MeasureSpec.getSize(widthMeasureSpec) - Screen.dp(32f), Screen.dp(com.fahadali.xgram.appearance.XgramR5People.FORM_MAX_WIDTH)));
          ViewGroup.LayoutParams params = field.getLayoutParams();
          if (params != null && params.width != want) {
            params.width = want;
          }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
      }
    };
    form.setId(R.id.xgram_r6b6_groupForm);
    form.setOrientation(android.widget.LinearLayout.VERTICAL);
    form.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
    RecyclerView.LayoutParams formParams = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    form.setLayoutParams(formParams);

    org.thunderdog.challegram.widget.AvatarView avatarView = new org.thunderdog.challegram.widget.AvatarView(context);
    avatarView.setId(R.id.avatar);
    avatarView.xgramSetPicker(true);
    avatarView.xgramSetImageFile(headerCell.getImageFile());
    avatarView.setContentDescription(Lang.getString(R.string.SetGroupPhoto));
    avatarView.setOnClickListener(v -> {
      if (!isCreating) {
        if (xgramNameField != null) {
          Keyboard.hide(xgramNameField.getEditText());
        }
        avatarPickerManager.showMenuForNonCreatedChat(headerCell, false);
      }
    });
    addThemeInvalidateListener(avatarView);
    android.widget.LinearLayout.LayoutParams avatarParams = new android.widget.LinearLayout.LayoutParams(Screen.dp(com.fahadali.xgram.appearance.XgramR6B6Lists.AVATAR_HERO), Screen.dp(com.fahadali.xgram.appearance.XgramR6B6Lists.AVATAR_HERO));
    avatarParams.topMargin = Screen.dp(16f);
    avatarParams.bottomMargin = Screen.dp(16f);
    form.addView(avatarView, avatarParams);

    org.thunderdog.challegram.widget.MaterialEditTextGroup field = new org.thunderdog.challegram.widget.MaterialEditTextGroup(context, tdlib, true);
    field.applyRtl(Lang.rtl());
    field.addThemeListeners(this);
    field.setHint(Lang.getString(R.string.GroupName));
    field.addLengthCounter(false);
    field.setMaxLength(tgx.td.TdConstants.MAX_CHAT_TITLE_LENGTH);
    field.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
    field.getEditText().setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    field.getEditText().setFilters(new android.text.InputFilter[] {
      new me.vkryl.android.text.CodePointCountFilter(tgx.td.TdConstants.MAX_CHAT_TITLE_LENGTH),
      new org.thunderdog.challegram.util.CharacterStyleFilter()
    });
    field.setText(xgramTitle);
    field.setTextListener((v, text) -> {
      xgramTitle = text != null ? text : "";
      onReadyStateChanged(xgramTitle.toString().trim().length() > 0);
    });
    if (isCreating) {
      field.setInputEnabled(false);
    }
    android.widget.LinearLayout.LayoutParams fieldParams = new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    fieldParams.bottomMargin = Screen.dp(8f);
    form.addView(field, fieldParams);

    xgramForm = form;
    xgramNameField = field;
    xgramAvatar = avatarView;
    setLockFocusView(field.getEditText());
    return form;
  }

  @Override
  protected View onCreateView (Context context) {
    headerCell = new EditHeaderView(context, this);
    headerCell.setInputOptions(R.string.GroupName, InputType.TYPE_TEXT_FLAG_CAP_WORDS);
    headerCell.setOnPhotoClickListener(() -> {
      avatarPickerManager.showMenuForNonCreatedChat(headerCell, false);
    });
    headerCell.setImeOptions(EditorInfo.IME_ACTION_DONE);
    headerCell.setReadyCallback(this);
    if (xgram) {
      // the picker in the content shows each photo the manager gives the header
      headerCell.xgramSetOnPhotoChanged(() -> runOnUiThreadOptional(() -> {
        if (xgramAvatar != null) {
          xgramAvatar.xgramSetImageFile(headerCell.getImageFile());
        }
      }));
    } else {
      setLockFocusView(headerCell.getInputView());
    }

    FrameLayoutFix contentView;

    contentView = new FrameLayoutFix(context);
    // XGram M3E: the page tone under the members' surfaceBright tiles
    ViewSupport.setThemedBackground(contentView, com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? ColorId.background : ColorId.filling, this);
    contentView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    FrameLayoutFix.LayoutParams params;

    params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    params.topMargin = xgram ? 0 : Size.getHeaderSizeDifference(false); // XGram M3E: a standard app bar

    recyclerView = new RecyclerView(context);
    recyclerView.setLayoutManager(new LinearLayoutManager(context, RecyclerView.VERTICAL, false));
    recyclerView.setAdapter(adapter = new MembersAdapter(context, this));
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // XGram M3E: the members as one segmented group under a "3 members" subheader
      recyclerView.addItemDecoration(new com.fahadali.xgram.appearance.XgramR5People.TileGroupDecoration(MemberViewHolder.TYPE_USER));
    }
    recyclerView.setLayoutParams(params);

    contentView.addView(recyclerView);

    subscribeToUpdates();

    return contentView;
  }

  @Override
  public boolean saveInstanceState (Bundle outState, String keyPrefix) {
    long[] userIds = getUserIds();
    if (userIds != null && userIds.length > 0) {
      super.saveInstanceState(outState, keyPrefix);
      outState.putLongArray(keyPrefix + "userIds", userIds);
      return true;
    }
    return false;
  }

  @Override
  public boolean restoreInstanceState (Bundle in, String keyPrefix) {
    long[] userIds = in.getLongArray(keyPrefix + "userIds");
    if (userIds == null || userIds.length == 0) {
      return false;
    }
    ArrayList<TGUser> members = null;
    for (long userId : userIds) {
      TdApi.User user = tdlib.cache().user(userId);
      if (user == null) {
        return false;
      }
      if (members == null) {
        members = new ArrayList<>(userIds.length);
      }
      members.add(new TGUser(tdlib, user));
    }
    if (members != null) {
      super.restoreInstanceState(in, keyPrefix);
      this.members = members;
      return true;
    }
    return false;
  }

  private long[] getUserIds () {
    if (members == null || members.isEmpty()) {
      return ArrayUtils.EMPTY_LONGS;
    }
    long[] userIds = new long[members.size()];
    int i = 0;
    for (TGUser user : members) {
      userIds[i++] = user.getUserId();
    }
    return userIds;
  }

  @Override
  public void destroy () {
    super.destroy();
    Views.destroyRecyclerView(recyclerView);
    unsubscribeFromUpdates();
  }

  private void subscribeToUpdates () {
    tdlib.cache().subscribeToUserUpdates(getUserIds(), this);
    tdlib.context().dateManager().addListener(this);
  }

  private void unsubscribeFromUpdates () {
    tdlib.cache().unsubscribeFromUserUpdates(getUserIds(), this);
    tdlib.context().dateManager().removeListener(this);
  }

  @Override
  public void onTimeFormatChanged () {
    if (adapter != null) {
      Views.updateRows(recyclerView, 1, members.size() + 1, Views::updateRowTimes);
    }
  }

  private int indexOfUser (long userId) {
    if (members == null || members.isEmpty()) {
      return -1;
    }
    int i = 0;
    for (TGUser futureMember : members) {
      if (futureMember.getUserId() == userId) {
        return i;
      }
      i++;
    }
    return -1;
  }

  @Override
  public void onUserUpdated (final TdApi.User user) {
    tdlib.ui().post(() -> updateUser(user));
  }

  @Override
  public boolean needUserStatusUiUpdates () {
    return true;
  }

  @Override
  @UiThread
  public void onUserStatusChanged (final long userId, final TdApi.UserStatus status, boolean uiOnly) {
    updateUserStatus(userId, status);
  }

  private void updateUser (TdApi.User user) {
    int i = indexOfUser(user.id);
    if (i != 0) {
      members.get(i).setUser(user, 0);
      updateUserAtIndex(i + 1 + xgramOffset(), false);
    }
  }

  private void updateUserStatus (long userId, TdApi.UserStatus status) {
    int i = indexOfUser(userId);
    if (i != 0) {
      members.get(i).setStatus(status);
      updateUserAtIndex(i + 1 + xgramOffset(), true);
    }
  }

  private void updateUserAtIndex (int i, boolean subtextOnly) {
    View view = recyclerView.getLayoutManager().findViewByPosition(i);
    if (view instanceof UserView) {
      if (subtextOnly) {
        ((UserView) view).updateSubtext();
      } else {
        ((UserView) view).updateAll();
      }
      view.invalidate();
    } else {
      adapter.notifyItemChanged(i);
    }
  }

  // Recycler

  private static class MembersAdapter extends RecyclerView.Adapter<MemberViewHolder> implements View.OnClickListener {
    private Context context;
    private CreateGroupController controller;

    public MembersAdapter (Context context, CreateGroupController controller) {
      this.context = context;
      this.controller = controller;
    }

    @Override
    public void onClick (View v) {
      if (v != null && v instanceof UserView) {
        controller.onUserClick(((UserView) v).getUser());
      }
    }

    @Override
    public void onViewAttachedToWindow (MemberViewHolder holder) {
      holder.attachReceiver();
    }

    @Override
    public void onViewDetachedFromWindow (MemberViewHolder holder) {
      holder.detachReceiver();
    }

    @Override
    public MemberViewHolder onCreateViewHolder (ViewGroup parent, int viewType) {
      switch (viewType) {
        case MemberViewHolder.TYPE_FORM: {
          // XGram M3E: the avatar picker and the name field (one view, its state kept by the controller)
          View form = controller.xgramForm;
          if (form == null || form.getParent() != null) {
            form = controller.xgramNewForm(context);
          }
          MemberViewHolder holder = new MemberViewHolder(form);
          holder.setIsRecyclable(false);
          return holder;
        }
        case MemberViewHolder.TYPE_USER: {
          UserView view = new UserView(context, controller.tdlib);
          view.setOffsetLeft(Screen.dp(22f));
          Views.setClickable(view);
          if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
            com.fahadali.xgram.appearance.XgramR5People.bindTile(view); // XGram M3E: a tile of the members group
            controller.addThemeInvalidateListener(view);
          } else {
            RippleSupport.setSimpleWhiteBackground(view);
          }
          view.setOnClickListener(this);
          return new MemberViewHolder(view);
        }
        case MemberViewHolder.TYPE_INFO: {
          if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
            // XGram M3E: the count is the subheader's, this is the space under the group
            View view = new View(context);
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(16f)));
            return new MemberViewHolder(view);
          }
          return new MemberViewHolder(new ListInfoView(context));
        }
        case MemberViewHolder.TYPE_HEADER: {
          if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
            return new MemberViewHolder(com.fahadali.xgram.appearance.XgramR5People.newSubheader(context, false)); // XGram M3E: "3 members"
          }
          View view = new View(context);
          view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(11f)));
          return new MemberViewHolder(view);
        }
      }
      return null;
    }

    @Override
    public void onBindViewHolder (MemberViewHolder holder, int position) {
      switch (holder.getItemViewType()) {
        case MemberViewHolder.TYPE_USER: {
          ((UserView) holder.itemView).setUser(controller.members.get(position - 1 - controller.xgramOffset()));
          break;
        }
        case MemberViewHolder.TYPE_INFO: {
          if (holder.itemView instanceof ListInfoView) {
            ((ListInfoView) holder.itemView).showInfo(Lang.pluralBold(R.string.xMembers, controller.members.size()));
          }
          break;
        }
        case MemberViewHolder.TYPE_HEADER: {
          if (holder.itemView instanceof android.widget.TextView) {
            ((android.widget.TextView) holder.itemView).setText(Lang.plural(R.string.xMembers, controller.members.size())); // XGram M3E
          }
          break;
        }
      }
    }

    @Override
    public int getItemViewType (int position) {
      final int offset = controller.xgramOffset(); // XGram M3E: the form leads the list
      if (offset > 0 && position == 0) {
        return MemberViewHolder.TYPE_FORM;
      }
      position -= offset;
      return position == 0 ? MemberViewHolder.TYPE_HEADER : position == controller.members.size() + 1 ? MemberViewHolder.TYPE_INFO : MemberViewHolder.TYPE_USER;
    }

    @Override
    public int getItemCount () {
      int size = controller.members == null ? 0 : controller.members.size();
      return (size == 0 ? 0 : size + 2) + controller.xgramOffset();
    }
  }

  private static class MemberViewHolder extends RecyclerView.ViewHolder {
    public static final int TYPE_USER = 0;
    public static final int TYPE_INFO = 1;
    public static final int TYPE_HEADER = 2;
    public static final int TYPE_FORM = 3; // XGram M3E

    public MemberViewHolder (View itemView) {
      super(itemView);
    }

    public void attachReceiver () {
      if (getItemViewType() == TYPE_USER) {
        ((UserView) itemView).attachReceiver();
      }
    }

    public void detachReceiver () {
      if (getItemViewType() == TYPE_USER) {
        ((UserView) itemView).detachReceiver();
      }
    }
  }

  // Popup

  private TGUser pickedUser;

  private void onUserClick (TGUser user) {
    pickedUser = user;
    // XGram M3E: a headline and supporting text for the confirm sheet (Expressive design only)
    xgramShowConfirm(null, Lang.getString(R.string.XgramConfirmRemoveMember, user.getName()), Lang.getString(R.string.XgramConfirmRemoveMemberText), new int[] {R.id.btn_deleteMember, R.id.btn_cancel}, new String[] {Lang.getString(R.string.GroupDontAdd), Lang.getString(R.string.Cancel)}, new int[] {OptionColor.RED, OptionColor.NORMAL}, new int[] {R.drawable.baseline_remove_circle_24, R.drawable.baseline_cancel_24}, this::onOptionItemPressed);
  }

  public boolean onOptionItemPressed (View optionItemView, int id) {
    if (id == R.id.btn_deleteMember) {
      if (pickedUser != null) {
        long userId = pickedUser.getUserId();
        int index = indexOfUser(userId);
        if (index != -1) {
          tdlib.cache().unsubscribeFromUserUpdates(userId, this);
          members.remove(index);
          final int offset = xgramOffset(); // XGram M3E: the form leads the list
          if (members.isEmpty()) {
            adapter.notifyItemRangeRemoved(offset, 3);
            Keyboard.hide(xgramNameField != null ? xgramNameField.getEditText() : headerCell.getInputView());
            navigateBack();
          } else {
            adapter.notifyItemRemoved(index + 1 + offset);
            adapter.notifyItemChanged(members.size() + 1 + offset);
            adapter.notifyItemChanged(offset); // XGram M3E: the "N members" subheader (after the form in Expressive)
          }
        }
      }
    }
    return true;
  }

  @Override
  public void onActivityResult (int requestCode, int resultCode, Intent data) {
    avatarPickerManager.handleActivityResult(requestCode, resultCode, data, AvatarPickerManager.MODE_NON_CREATED, null, headerCell);
  }

  @Override
  public boolean allowPopupInterruption () {
    return members.size() > 0;
  }

  // Creation

  @Override
  protected void onFloatingButtonPressed () {
    createGroup();
  }

  private boolean isCreating;
  private ImageGalleryFile currentImageFile;
  private long[] currentMemberIds;

  public interface Callback {
    boolean onGroupCreated (CreateGroupController context, TdApi.Chat chat);
    default boolean forceSupergroupChat () { return false; }
  }

  private Callback groupCreationCallback;

  public void setGroupCreationCallback (Callback callback) {
    this.groupCreationCallback = callback;
  }

  public void createGroup () {
    if (isCreating) {
      return;
    }

    if (!isReady) {
      UI.showToast(R.string.GroupEnterValidName, Toast.LENGTH_SHORT);
      return;
    }

    headerCell.setInputEnabled(false);
    if (xgramNameField != null) {
      xgramNameField.setInputEnabled(false); // XGram M3E
    }
    isCreating = true;
    currentImageFile = headerCell.getImageFile();

    String title = xgram ? xgramTitle.toString() : headerCell.getInput(); // XGram M3E: typed in the content's field

    this.currentMemberIds = new long[members.size()];
    int i = 0;
    for (TGUser member : members) {
      currentMemberIds[i++] = member.getUserId();
    }

    // XGram: no one picked (the new group's Next with no one) makes a supergroup, which needs no members to start
    boolean forceSupergroup = currentMemberIds.length == 0 || currentMemberIds.length > tdlib.basicGroupSizeMax();
    if (forceSupergroup || (groupCreationCallback != null && groupCreationCallback.forceSupergroupChat())) {
      tdlib.send(new TdApi.CreateNewSupergroupChat(title, false, false, null, null, 0, false), (createdChat, error) -> {
        if (error != null) {
          handleError(error);
        } else {
          handleCreatedChat(createdChat, true);
        }
      });
    } else {
      tdlib.send(new TdApi.CreateNewBasicGroupChat(currentMemberIds, title, 0), (createdBasicGroupChat, error) -> {
        if (error != null) {
          handleError(error);
        } else {
          handleFailedToAddMembers(createdBasicGroupChat.failedToAddMembers, () -> {
            handleCreatedChat(tdlib.chatStrict(createdBasicGroupChat.chatId), false);
          });
        }
      });
    }
  }

  @Override
  public void unlock () {
    isCreating = false;
    headerCell.setInputEnabled(true);
    if (xgramNameField != null) {
      xgramNameField.setInputEnabled(true); // XGram M3E
    }
  }

  private void handleError (TdApi.Error error) {
    UI.showError(error);
    UI.unlock(this);
  }

  private void handleFailedToAddMembers (TdApi.FailedToAddMembers failedToAddMembers, Runnable after) {
    if (failedToAddMembers.failedToAddMembers.length > 0) {
      // TODO handle failedToAddMembers
    }
    after.run();
  }

  private void handleCreatedChat (TdApi.Chat chat, boolean needAddMembers) {
    if (needAddMembers && currentMemberIds.length > 0) { // XGram: a group of one adds no one
      tdlib.send(new TdApi.AddChatMembers(chat.id, currentMemberIds), (failedToAddMembers, error) -> {
        if (error != null) {
          handleError(error);
        } else {
          handleFailedToAddMembers(failedToAddMembers, () -> handleCreatedChat(chat, false));
        }
      });
      return;
    }
    if (currentImageFile != null) {
      tdlib.send(new TdApi.SetChatPhoto(chat.id, new TdApi.InputChatPhotoStatic(PhotoGenerationInfo.newFile(currentImageFile))), tdlib.typedOkHandler());
    }
    runOnUiThreadOptional(() -> {
      if (groupCreationCallback == null || !groupCreationCallback.onGroupCreated(this, chat)) {
        tdlib.ui().openChat(this, chat.id, null);
      }
    });
    UI.unlock(this);
  }

  @Override
  protected void handleLanguageDirectionChange () {
    super.handleLanguageDirectionChange();
    if (adapter != null) {
      adapter.notifyDataSetChanged();
    }
  }

  // Setup

  private boolean isReady;

  @Override
  public void onReadyStateChanged (boolean ready) {
    final boolean changed = isReady != ready;
    isReady = ready;
    if (xgram && changed && floatingButton != null) {
      // XGram M3E: under a standard app bar the button doesn't come with the header (Telegram X hangs it on the tall
      // one), so, like New channel, it shows once the group has a name and hides when the name is cleared
      if (ready) {
        floatingButton.show(this);
      } else {
        floatingButton.hide();
      }
    }
  }

  @Override
  public int getId () {
    return R.id.controller_newGroup;
  }

  @Override
  public View getCustomHeaderCell () {
    return xgram ? null : headerCell; // XGram M3E: a standard app bar, no input in it
  }

  @Override
  protected int getBackButton () {
    return BackHeaderButton.TYPE_BACK;
  }

  @Override
  protected int getHeaderHeight () {
    return xgram ? Size.getHeaderPortraitSize() : Size.getHeaderBigPortraitSize(false);
  }

  @Override
  protected int getFloatingButtonId () {
    if (xgram) {
      return xgramTitle.toString().trim().isEmpty() ? 0 : R.drawable.baseline_check_24; // XGram M3E: the name is in the content
    }
    return R.drawable.baseline_check_24;
  }
}
