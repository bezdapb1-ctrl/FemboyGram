"""Connects com.femboygram to upstream files. Safe to run again after a merge."""
from pathlib import Path

J = Path(__file__).resolve().parent.parent / 'TMessagesProj/src/main/java'


def put(path, anchor, new):
    f = J / path
    t = f.read_bytes().decode('utf-8')
    if new in t:
        return
    if t.count(anchor) != 1:
        raise SystemExit(f'{path}: anchor found {t.count(anchor)} times: {anchor[:70]}')
    f.write_bytes(t.replace(anchor, new).encode('utf-8'))
    print('ok', path)


a = '        ActionBarPopupWindow.ActionBarPopupWindowLayout menu = params.menuView;\n\n        if (fragment == null || checkTransitionAnimation()'
put('org/telegram/ui/ActionBar/ActionBarLayout.java', a, a.replace(
    '\n\n', '\n\n        if (com.femboygram.ChatLock.intercept(this, params)) {\n            return false;\n        }\n'))

a = '        Timer.finish(t);\n\n        if (restoreVoiceRecording) {'
put('org/telegram/ui/ChatActivity.java', a, a.replace('\n\n', '\n        com.femboygram.ChatLock.closeIfLocked(this);\n\n'))
a = ('        if (!showGhostMode && !showSaveDeleted && !showRegexFilters && !showViewDeleted && !showClearDeleted) {\n'
     '            return;\n        }\n\n        Runnable dismissMenu')
put('org/telegram/ui/ChatActivity.java', a, '        // The submenu always has the chat lock item.\n        Runnable dismissMenu')

a = '        if (showGhostMode) {\n            ActionBarMenuSubItem item = addItem(mainOptionsContainer, R.drawable.ayu_ghost'
put('tw/nekomimi/nekogram/menu/ayugram/AyuGramMenuPopupWrapper.java', a, '''        if (org.telegram.messenger.DialogObject.isUserDialog(chatId) || org.telegram.messenger.DialogObject.isChatDialog(chatId)) {
            boolean chatLocked = com.femboygram.ChatLock.isLocked(fragment.getCurrentAccount(), chatId);
            ActionBarMenuSubItem lockItem = addItem(mainOptionsContainer, R.drawable.msg_permissions, chatLocked ? "Снять замок" : "Замок чата", false);
            lockItem.setOnClickListener(v -> {
                if (dismissMenu != null) dismissMenu.run();
                AndroidUtilities.runOnUIThread(() -> com.femboygram.ChatLock.toggle(fragment, chatId), 50);
            });
        }

''' + a)

a = '        if (topicIconInName == null) {\n            nameString = MessageHelper.zalgoFilter(nameString);\n        }\n        int timeWidth;'
put('org/telegram/ui/Cells/DialogCell.java', a, a.replace('        int timeWidth;', '''        if (com.femboygram.ChatLock.isLocked(currentAccount, currentDialogId)) {
            messageString = "\\uD83D\\uDD12 Чат закрыт PIN-кодом";
            messageNameString = null;
            thumbsCount = 0;
        }
        int timeWidth;'''))

n = 'org/telegram/messenger/NotificationsController.java'
a = ('    public String getShortStringForMessage(MessageObject messageObject, String[] userName, boolean[] preview) {\n'
     '        if (shouldHideNotificationContentForPasscode()) {')
put(n, a, a.replace('ForPasscode()) {', 'ForPasscode() || com.femboygram.ChatLock.isLocked(currentAccount, messageObject.getDialogId())) {'))
a = ('    private String getStringForMessage(MessageObject messageObject, boolean shortMessage, boolean[] text, boolean[] preview) {\n'
     '        if (shouldHideNotificationContentForPasscode()) {')
put(n, a, a.replace('ForPasscode()) {', 'ForPasscode() || com.femboygram.ChatLock.isLocked(currentAccount, messageObject.getDialogId())) {'))

v = 'org/telegram/messenger/voip/VideoCapturerDevice.java'
f = J / v
t = f.read_bytes().decode('utf-8')
for call in ('changeCaptureFormat', 'startCapture'):
    t = t.replace(call + '(size.x, size.y, CAPTURE_FPS)', call + '(size.x, size.y, com.femboygram.ScreencastQuality.fps(CAPTURE_FPS))')
f.write_bytes(t.encode('utf-8'))
a = '    private static Point getScreenCaptureSize(int roundBy) {\n'
put(v, a, a + '''        Point custom = com.femboygram.ScreencastQuality.size(roundBy);
        if (custom != null) {
            return custom;
        }
''')

m = 'tw/nekomimi/nekogram/settings/NekoAyuMomentsSettingsActivity.java'
a = '    private final AbstractConfigCell ghostModeRow ='
put(m, a, '    private final AbstractConfigCell femboyRow = cellGroup.appendCell(new ConfigCellTextCheckIcon(null, "FemboyGram", "FemboyGram", R.drawable.msg_settings, true, () -> presentFragment(new com.femboygram.FemboySettingsActivity())));\n' + a)

w = ("WHERE userId = :userId AND (:dialogId = 0 OR dialogId = :dialogId) AND (:fromId = 0 OR fromId = :fromId) "
     "AND date BETWEEN :after AND :before AND (:query = '' OR text LIKE '%' || :query || '%' ESCAPE '\\\\') ORDER BY date DESC LIMIT :limit")
args = '(long userId, long dialogId, long fromId, int after, int before, String query, int limit);\n'
a = 'public interface DeletedMessageDao {\n'
put('com/radolyn/ayugram/database/dao/DeletedMessageDao.java', a,
    a + f'    @Transaction\n    @Query("SELECT * FROM deletedmessage {w}")\n    List<DeletedMessageFull> searchAll' + args + '\n')
a = 'public interface EditedMessageDao {\n'
put('com/radolyn/ayugram/database/dao/EditedMessageDao.java', a,
    a + f'    @Query("SELECT * FROM editedmessage {w}")\n    List<EditedMessage> searchAll' + args + '\n')
