package com.femboygram;

import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;

/** Counts messages of the 30 most recent chats. Chat texts are not stored anywhere. */
public class ChatStatsActivity extends UniversalFragment {

    private static final int MAX_CHATS = 30;
    private static final int TOP = 10;
    private static final int SAMPLE = 100;
    private static final int DELAY = 300;
    private static final String[] DAYS = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};

    private static class Result {
        long dialogId;
        String name;
        int total;
        int mine;
    }

    private final ArrayList<Long> queue = new ArrayList<>();
    private final ArrayList<Result> results = new ArrayList<>();
    private final int[] hours = new int[24];
    private final int[] days = new int[7];
    private int index;
    private int pending;
    private boolean destroyed;

    @Override
    public boolean onFragmentCreate() {
        long self = getUserConfig().getClientUserId();
        for (TLRPC.Dialog dialog : new ArrayList<>(getMessagesController().getAllDialogs())) {
            long id = dialog.id;
            if (id == self || DialogObject.isEncryptedDialog(id) || DialogObject.isFolderDialogId(id)
                    || ChatLock.isLocked(currentAccount, id)) {
                continue;
            }
            if (id > 0) {
                if (UserObject.isService(id) || UserObject.isReplyUser(id)) {
                    continue;
                }
            } else {
                TLRPC.Chat chat = getMessagesController().getChat(-id);
                if (chat == null || ChatObject.isChannelAndNotMegaGroup(chat)) {
                    continue;
                }
            }
            queue.add(id);
            if (queue.size() >= MAX_CHATS) {
                break;
            }
        }
        step();
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        getConnectionsManager().cancelRequestsForGuid(classGuid);
        super.onFragmentDestroy();
    }

    private void step() {
        if (destroyed || index >= queue.size()) {
            return;
        }
        Result result = new Result();
        result.dialogId = queue.get(index);
        result.name = getMessagesController().getPeerName(result.dialogId);
        pending = 2;

        TLRPC.TL_messages_getHistory history = new TLRPC.TL_messages_getHistory();
        history.peer = getMessagesController().getInputPeer(result.dialogId);
        history.limit = 1;
        send(history, response -> result.total = count(response), result);

        TLRPC.TL_messages_search search = new TLRPC.TL_messages_search();
        search.peer = getMessagesController().getInputPeer(result.dialogId);
        search.q = "";
        search.from_id = new TLRPC.TL_inputPeerSelf();
        search.filter = new TLRPC.TL_inputMessagesFilterEmpty();
        search.limit = SAMPLE;
        send(search, response -> {
            result.mine = count(response);
            Calendar calendar = Calendar.getInstance();
            for (TLRPC.Message message : response.messages) {
                if (message.date <= 0) {
                    continue;
                }
                calendar.setTimeInMillis(message.date * 1000L);
                hours[calendar.get(Calendar.HOUR_OF_DAY)]++;
                days[(calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7]++;
            }
        }, result);
    }

    private interface Handler {
        void run(TLRPC.messages_Messages response);
    }

    private void send(TLObject request, Handler handler, Result result) {
        int id = getConnectionsManager().sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (destroyed) {
                return;
            }
            if (response instanceof TLRPC.messages_Messages) {
                handler.run((TLRPC.messages_Messages) response);
            }
            if (--pending == 0) {
                results.add(result);
                index++;
                update();
                AndroidUtilities.runOnUIThread(this::step, DELAY);
            }
        }));
        getConnectionsManager().bindRequestToGuid(id, classGuid);
    }

    private static int count(TLRPC.messages_Messages response) {
        return Math.max(response.count, response.messages.size());
    }

    private void update() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    @Override
    protected CharSequence getTitle() {
        return "Личная статистика";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (index < queue.size()) {
            items.add(UItem.asShadow("Считаю чаты: " + index + " из " + queue.size()));
            return;
        }
        ArrayList<Result> sorted = new ArrayList<>(results);
        Collections.sort(sorted, (a, b) -> Integer.compare(b.total, a.total));
        long total = 0;
        long mine = 0;
        for (Result result : sorted) {
            total += result.total;
            mine += result.mine;
        }
        items.add(UItem.asHeader("Всего"));
        items.add(UItem.asButton(1, "Чатов", String.valueOf(sorted.size())));
        items.add(UItem.asButton(2, "Сообщений", String.valueOf(total)));
        items.add(UItem.asButton(3, "Из них твоих", mine + " (" + (total > 0 ? mine * 100 / total : 0) + "%)"));
        items.add(UItem.asShadow("До 30 последних чатов, без каналов и закрытых PIN-кодом."));
        items.add(UItem.asHeader("Самые большие чаты"));
        for (int i = 0; i < Math.min(TOP, sorted.size()); i++) {
            Result result = sorted.get(i);
            items.add(UItem.asButton(100 + i, (i + 1) + ". " + result.name, result.total + " / " + result.mine));
        }
        items.add(UItem.asShadow("Всего сообщений / твоих."));
        items.add(UItem.asHeader("Активность по часам"));
        items.add(UItem.asShadow(bars(hours, null)));
        items.add(UItem.asHeader("Активность по дням"));
        items.add(UItem.asShadow(bars(days, DAYS)));
        items.add(UItem.asShadow("По последним 100 твоим сообщениям в каждом чате."));
    }

    private static String bars(int[] values, String[] labels) {
        int max = 1;
        for (int value : values) {
            max = Math.max(max, value);
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                builder.append('\n');
            }
            builder.append(labels != null ? labels[i] : String.format(java.util.Locale.US, "%02d:00", i)).append("  ");
            for (int j = 0; j < Math.round(values[i] * 16f / max); j++) {
                builder.append('█');
            }
            builder.append(' ').append(values[i]);
        }
        return builder.toString();
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
