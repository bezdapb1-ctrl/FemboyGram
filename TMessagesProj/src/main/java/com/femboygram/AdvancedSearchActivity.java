package com.femboygram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;

import com.radolyn.ayugram.database.AyuData;
import com.radolyn.ayugram.database.entities.AyuMessageBase;
import com.radolyn.ayugram.database.entities.DeletedMessageFull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Search over the server and the saved deleted / edited messages, with HTML export. */
public class AdvancedSearchActivity extends UniversalFragment {

    private static final int PAGE = 100;
    private static final int MAX_PAGES = 3;
    private static final int LOCAL_LIMIT = 300;
    private static final int EXPORT_REQUEST = 7401;
    private static final int EXPORT = 1;
    private static final int RESULT = 1000;

    private static class Query {
        String text = "";
        String in = "";
        String from = "";
        String type = "";
        int after;
        int before;
        boolean deletedOnly;
        boolean editedOnly;
    }

    private static class Result {
        long dialogId;
        int messageId;
        int date;
        String chat;
        String author;
        String text;
        String kind = "";
    }

    private FrameLayout inputBox;
    private EditText input;
    private ArrayList<Result> results = new ArrayList<>();
    private String status = "";
    private int generation;

    @Override
    protected CharSequence getTitle() {
        return "Расширенный поиск";
    }

    @Override
    public View createView(Context context) {
        input = new EditText(context);
        input.setHint("текст от:@user в:@chat тип:фото");
        input.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        input.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) {
                return false;
            }
            AndroidUtilities.hideKeyboard(input);
            start(parse(input.getText().toString()));
            return true;
        });
        inputBox = new FrameLayout(context);
        inputBox.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(4), AndroidUtilities.dp(16), AndroidUtilities.dp(4));
        inputBox.addView(input, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        return super.createView(context);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCustom(inputBox));
        items.add(UItem.asShadow(status.isEmpty()
                ? "Можно добавлять:\nот:@user  в:@chat\nтип: фото, видео, файл, голосовое, кружок, музыка, gif, ссылка\nпосле:2026-01-31  до:2026-02-28\nудалено:да  изменено:да\nИмя с пробелом бери в кавычки: в:\"Мой чат\""
                : status));
        if (results.isEmpty()) {
            return;
        }
        items.add(UItem.asButton(EXPORT, R.drawable.msg_share, "Сохранить в HTML"));
        for (int i = 0; i < results.size(); i++) {
            Result r = results.get(i);
            String head = r.author + (r.kind.isEmpty() ? "" : " [" + r.kind + "]") + ": ";
            String text = r.text.replace('\n', ' ');
            items.add(UItem.asButton(RESULT + i, head + (text.length() > 80 ? text.substring(0, 80) + "…" : text), r.chat));
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == EXPORT) {
            try {
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("text/html");
                intent.putExtra(Intent.EXTRA_TITLE, "femboygram_search.html");
                startActivityForResult(intent, EXPORT_REQUEST);
            } catch (Exception e) {
                FileLog.e(e);
            }
        } else if (item.id >= RESULT && item.id - RESULT < results.size()) {
            Result r = results.get(item.id - RESULT);
            Bundle args = new Bundle();
            if (DialogObject.isUserDialog(r.dialogId)) {
                args.putLong("user_id", r.dialogId);
            } else if (DialogObject.isChatDialog(r.dialogId)) {
                args.putLong("chat_id", -r.dialogId);
            } else {
                return;
            }
            args.putInt("message_id", r.messageId);
            presentFragment(new ChatActivity(args));
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != EXPORT_REQUEST || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        String html = html(results);
        Utilities.globalQueue.postRunnable(() -> {
            try (OutputStream out = ApplicationLoader.applicationContext.getContentResolver().openOutputStream(uri)) {
                out.write(html.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                FileLog.e(e);
            }
        });
    }

    private void show(int gen, String text) {
        if (gen != generation) {
            return;
        }
        status = text;
        if (listView != null) {
            listView.adapter.update(true);
        }
    }

    private static ArrayList<String> tokens(String line) {
        ArrayList<String> list = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (char ch : line.toCharArray()) {
            if (ch == '"') {
                quoted = !quoted;
            } else if (Character.isWhitespace(ch) && !quoted) {
                if (current.length() > 0) {
                    list.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(ch);
            }
        }
        if (current.length() > 0) {
            list.add(current.toString());
        }
        return list;
    }

    private static int date(String value, boolean end) {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setLenient(false);
            return (int) (format.parse(value).getTime() / 1000) + (end ? 86399 : 0);
        } catch (Exception e) {
            return 0;
        }
    }

    private static boolean yes(String value) {
        String v = value.toLowerCase(Locale.ROOT);
        return v.isEmpty() || v.equals("да") || v.equals("true") || v.equals("yes");
    }

    private static Query parse(String line) {
        Query q = new Query();
        ArrayList<String> words = new ArrayList<>();
        for (String token : tokens(line)) {
            int colon = token.indexOf(':');
            String key = colon > 0 ? token.substring(0, colon).toLowerCase(Locale.ROOT) : "";
            String value = colon > 0 ? token.substring(colon + 1) : "";
            switch (key) {
                case "from": case "от": q.from = value; break;
                case "in": case "в": q.in = value; break;
                case "has": case "тип": q.type = value.toLowerCase(Locale.ROOT); break;
                case "after": case "после": q.after = date(value, false); break;
                case "before": case "до": q.before = date(value, true); break;
                case "deleted": case "удалено": q.deletedOnly = yes(value); break;
                case "edited": case "изменено": q.editedOnly = yes(value); break;
                default: words.add(token);
            }
        }
        q.text = TextUtils.join(" ", words);
        return q;
    }

    private static TLRPC.MessagesFilter filter(String type) {
        switch (type) {
            case "photo": case "фото": return new TLRPC.TL_inputMessagesFilterPhotos();
            case "video": case "видео": return new TLRPC.TL_inputMessagesFilterVideo();
            case "file": case "doc": case "файл": return new TLRPC.TL_inputMessagesFilterDocument();
            case "voice": case "голосовое": return new TLRPC.TL_inputMessagesFilterVoice();
            case "round": case "кружок": return new TLRPC.TL_inputMessagesFilterRoundVideo();
            case "music": case "audio": case "музыка": return new TLRPC.TL_inputMessagesFilterMusic();
            case "gif": return new TLRPC.TL_inputMessagesFilterGif();
            case "link": case "url": case "ссылка": return new TLRPC.TL_inputMessagesFilterUrl();
        }
        return new TLRPC.TL_inputMessagesFilterEmpty();
    }

    private interface Resolved {
        void run(long dialogId);
    }

    private void resolve(String value, Resolved done) {
        String text = value.trim();
        if (text.isEmpty()) {
            done.run(0);
            return;
        }
        String username = text.startsWith("@") ? text.substring(1) : text;
        TLObject known = getMessagesController().getUserOrChat(username);
        if (known instanceof TLRPC.User) {
            done.run(((TLRPC.User) known).id);
            return;
        } else if (known instanceof TLRPC.Chat) {
            done.run(-((TLRPC.Chat) known).id);
            return;
        }
        if (!text.startsWith("@")) {
            String needle = text.toLowerCase(Locale.ROOT);
            for (TLRPC.Dialog dialog : new ArrayList<>(getMessagesController().getAllDialogs())) {
                if (DialogObject.isEncryptedDialog(dialog.id) || DialogObject.isFolderDialogId(dialog.id)) {
                    continue;
                }
                String name = getMessagesController().getPeerName(dialog.id);
                if (name != null && name.toLowerCase(Locale.ROOT).contains(needle)) {
                    done.run(dialog.id);
                    return;
                }
            }
        }
        TLRPC.TL_contacts_resolveUsername req = new TLRPC.TL_contacts_resolveUsername();
        req.username = username;
        getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLRPC.TL_contacts_resolvedPeer) {
                TLRPC.TL_contacts_resolvedPeer peer = (TLRPC.TL_contacts_resolvedPeer) response;
                getMessagesController().putUsers(peer.users, false);
                getMessagesController().putChats(peer.chats, false);
                done.run(DialogObject.getPeerDialogId(peer.peer));
            } else {
                done.run(0);
            }
        }));
    }

    private void start(Query q) {
        int gen = ++generation;
        results = new ArrayList<>();
        show(gen, "Ищу…");
        resolve(q.in, in -> {
            if (!q.in.trim().isEmpty() && in == 0) {
                show(gen, "Чат «" + q.in + "» не найден");
                return;
            }
            resolve(q.from, from -> {
                if (!q.from.trim().isEmpty() && from == 0) {
                    show(gen, "Автор «" + q.from + "» не найден");
                    return;
                }
                local(gen, q, in, from);
            });
        });
    }

    private void local(int gen, Query q, long in, long from) {
        boolean only = q.deletedOnly || q.editedOnly;
        boolean media = !q.type.isEmpty();
        if (!only && q.text.isEmpty() && in == 0 && from == 0) {
            server(gen, q, in, from, 0, null, 0, 0);
            return;
        }
        long self = getUserConfig().getClientUserId();
        String like = q.text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        int before = q.before == 0 ? Integer.MAX_VALUE : q.before;
        Utilities.globalQueue.postRunnable(() -> {
            ArrayList<AyuMessageBase> deleted = new ArrayList<>();
            ArrayList<AyuMessageBase> edited = new ArrayList<>();
            try {
                if (!q.editedOnly || q.deletedOnly) {
                    List<DeletedMessageFull> list = AyuData.getDeletedMessageDao().searchAll(self, in, from, q.after, before, like, LOCAL_LIMIT);
                    for (DeletedMessageFull full : list) {
                        deleted.add(full.message);
                    }
                }
                if (!q.deletedOnly || q.editedOnly) {
                    edited.addAll(AyuData.getEditedMessageDao().searchAll(self, in, from, q.after, before, like, LOCAL_LIMIT));
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (gen != generation) {
                    return;
                }
                append(deleted, "Удалено", media);
                append(edited, "Старая версия", media);
                if (only) {
                    finish(gen, "");
                } else {
                    server(gen, q, in, from, 0, null, 0, 0);
                }
            });
        });
    }

    private void append(List<AyuMessageBase> list, String kind, boolean mediaOnly) {
        for (AyuMessageBase message : list) {
            boolean media = !TextUtils.isEmpty(message.mediaPath) || message.documentType != 0;
            if (mediaOnly && !media || ChatLock.needsUnlock(currentAccount, message.dialogId)) {
                continue;
            }
            Result r = new Result();
            r.dialogId = message.dialogId;
            r.messageId = message.messageId;
            r.date = message.date;
            r.chat = name(message.dialogId);
            r.author = name(message.fromId);
            r.text = TextUtils.isEmpty(message.text) ? (media ? "[медиа]" : "") : message.text;
            r.kind = kind;
            results.add(r);
        }
    }

    private String name(long dialogId) {
        String name = dialogId == 0 ? null : getMessagesController().getPeerName(dialogId);
        return TextUtils.isEmpty(name) ? "Неизвестно" : name;
    }

    private void server(int gen, Query q, long in, long from, int rate, TLRPC.InputPeer offsetPeer, int offsetId, int page) {
        if (q.text.isEmpty() && q.type.isEmpty() && !(in != 0 && from != 0)) {
            finish(gen, "Для поиска по серверу нужен текст, тип или чат вместе с автором");
            return;
        }
        TLObject request;
        if (in != 0) {
            TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
            req.peer = getMessagesController().getInputPeer(in);
            req.q = q.text;
            if (from != 0) {
                req.from_id = getMessagesController().getInputPeer(from);
            }
            req.filter = filter(q.type);
            req.min_date = q.after;
            req.max_date = q.before;
            req.offset_id = offsetId;
            req.limit = PAGE;
            request = req;
        } else {
            TLRPC.TL_messages_searchGlobal req = new TLRPC.TL_messages_searchGlobal();
            req.q = q.text;
            req.filter = filter(q.type);
            req.min_date = q.after;
            req.max_date = q.before;
            req.offset_rate = rate;
            req.offset_peer = offsetPeer != null ? offsetPeer : new TLRPC.TL_inputPeerEmpty();
            req.offset_id = offsetId;
            req.limit = PAGE;
            request = req;
        }
        getConnectionsManager().sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (gen != generation) {
                return;
            }
            if (!(response instanceof TLRPC.messages_Messages)) {
                finish(gen, "Сервер ответил ошибкой: " + (error != null ? error.text : ""));
                return;
            }
            TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
            getMessagesController().putUsers(res.users, false);
            getMessagesController().putChats(res.chats, false);
            TLRPC.Message last = null;
            for (TLRPC.Message message : res.messages) {
                last = message;
                long dialogId = MessageObject.getDialogId(message);
                long author = MessageObject.getFromChatId(message);
                if (from != 0 && in == 0 && author != from || ChatLock.needsUnlock(currentAccount, dialogId)) {
                    continue;
                }
                MessageObject object = new MessageObject(currentAccount, message, false, false);
                Result r = new Result();
                r.dialogId = dialogId;
                r.messageId = message.id;
                r.date = message.date;
                r.chat = name(dialogId);
                r.author = name(author);
                CharSequence text = !TextUtils.isEmpty(message.message) ? message.message : object.messageText;
                r.text = text == null ? "" : text.toString();
                results.add(r);
            }
            if (last != null && res.messages.size() >= PAGE && page + 1 < MAX_PAGES) {
                server(gen, q, in, from, res.next_rate, getMessagesController().getInputPeer(MessageObject.getDialogId(last)), last.id, page + 1);
            } else {
                finish(gen, "");
            }
        }));
    }

    private void finish(int gen, String note) {
        Collections.sort(results, (a, b) -> Integer.compare(b.date, a.date));
        show(gen, "Найдено: " + results.size() + (note.isEmpty() ? "" : ". " + note));
    }

    private static String html(List<Result> list) {
        SimpleDateFormat format = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US);
        StringBuilder out = new StringBuilder("<!DOCTYPE html><html lang=\"ru\"><head><meta charset=\"utf-8\"><title>FemboyGram</title><style>"
                + "body{background:#0e1621;color:#e9eef4;font-family:sans-serif;max-width:860px;margin:24px auto;padding:0 16px}"
                + ".m{background:#182533;border-radius:12px;padding:10px 14px;margin:10px 0}.h{color:#6ab3f3;font-size:13px;margin-bottom:4px}"
                + ".k{background:#e55c5c;color:#fff;border-radius:8px;padding:1px 8px;margin-left:6px;font-size:12px}"
                + ".t{white-space:pre-wrap;line-height:1.4}</style></head><body><h1>FemboyGram: " + list.size() + "</h1>");
        for (Result r : list) {
            out.append("<div class=\"m\"><div class=\"h\">")
                    .append(TextUtils.htmlEncode(r.chat)).append(" · ").append(TextUtils.htmlEncode(r.author)).append(" · ")
                    .append(format.format(new Date(r.date * 1000L)));
            if (!r.kind.isEmpty()) {
                out.append("<span class=\"k\">").append(TextUtils.htmlEncode(r.kind)).append("</span>");
            }
            out.append("</div><div class=\"t\">").append(TextUtils.htmlEncode(r.text)).append("</div></div>");
        }
        return out.append("</body></html>").toString();
    }
}
