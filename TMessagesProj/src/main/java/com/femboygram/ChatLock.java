package com.femboygram;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.util.Base64;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.TopicsFragment;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Chats that open only with a PIN; the list is kept on this device. */
public class ChatLock {

    private static final long UNLOCKED_FOR = 5 * 60 * 1000L;
    private static final int MIN_PIN = 4;
    private static final int MAX_TRIES = 5;
    private static final long PENALTY = 30 * 1000L;
    private static final int ITERATIONS = 60000;

    private static final ConcurrentHashMap<String, Long> unlockedTill = new ConcurrentHashMap<>();
    private static volatile Set<String> locked;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("femboygram_lock", Context.MODE_PRIVATE);
    }

    private static String key(int account, long dialogId) {
        return UserConfig.getInstance(account).getClientUserId() + ":" + dialogId;
    }

    private static Set<String> locked() {
        Set<String> result = locked;
        if (result == null) {
            locked = result = new HashSet<>(prefs().getStringSet("chats", new HashSet<>()));
        }
        return result;
    }

    public static boolean isLocked(int account, long dialogId) {
        Set<String> set = locked();
        return dialogId != 0 && !set.isEmpty() && set.contains(key(account, dialogId));
    }

    public static boolean needsUnlock(int account, long dialogId) {
        if (!isLocked(account, dialogId)) {
            return false;
        }
        Long till = unlockedTill.get(key(account, dialogId));
        return till == null || till < SystemClock.elapsedRealtime();
    }

    private static void setLocked(int account, long dialogId, boolean value) {
        Set<String> copy = new HashSet<>(locked());
        if (value) {
            copy.add(key(account, dialogId));
        } else {
            copy.remove(key(account, dialogId));
        }
        unlockedTill.remove(key(account, dialogId));
        locked = copy;
        prefs().edit().putStringSet("chats", copy).apply();
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
    }

    private static long dialogOf(BaseFragment fragment) {
        if (!(fragment instanceof ChatActivity) && !(fragment instanceof TopicsFragment) && !(fragment instanceof ProfileActivity)) {
            return 0;
        }
        Bundle args = fragment.getArguments();
        if (args == null) {
            return 0;
        }
        long chatId = args.getLong("chat_id", 0);
        return chatId != 0 ? -chatId : args.getLong("user_id", 0);
    }

    /** Returns true when the fragment must not be opened now. */
    public static boolean intercept(INavigationLayout layout, INavigationLayout.NavigationParams params) {
        BaseFragment fragment = params.fragment;
        if (fragment == null || locked().isEmpty()) {
            return false;
        }
        long dialogId = dialogOf(fragment);
        int account = fragment.getCurrentAccount();
        if (!needsUnlock(account, dialogId)) {
            return false;
        }
        Activity activity = layout.getParentActivity();
        if (!params.preview && activity != null) {
            askPin(activity, () -> {
                unlockedTill.put(key(account, dialogId), SystemClock.elapsedRealtime() + UNLOCKED_FOR);
                layout.presentFragment(params);
            });
        }
        return true;
    }

    /** Used when a chat gets into the stack without presentFragment (state restore, tablets). */
    public static void closeIfLocked(BaseFragment fragment) {
        if (needsUnlock(fragment.getCurrentAccount(), dialogOf(fragment))) {
            AndroidUtilities.runOnUIThread(fragment::removeSelfFromStack);
        }
    }

    public static void toggle(BaseFragment fragment, long dialogId) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        int account = fragment.getCurrentAccount();
        if (isLocked(account, dialogId)) {
            askPin(activity, () -> setLocked(account, dialogId, false));
        } else if (prefs().getString("hash", null) == null) {
            createPin(activity, () -> setLocked(account, dialogId, true));
        } else {
            setLocked(account, dialogId, true);
            android.widget.Toast.makeText(activity, "Чат закрыт PIN-кодом", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private static EditText pinField(Context context, String hint) {
        EditText field = new EditText(context);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setHint(hint);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        return field;
    }

    private static LinearLayout box(Context context, View... views) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(22), 0, AndroidUtilities.dp(22), AndroidUtilities.dp(8));
        for (View view : views) {
            layout.addView(view, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        return layout;
    }

    private interface Check {
        boolean run();
    }

    private static void show(Activity activity, String title, View view, EditText focus, Check check) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle(title);
        builder.setView(view);
        builder.setPositiveButton("OK", null);
        builder.setNegativeButton("Отмена", null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> {
            focus.requestFocus();
            AndroidUtilities.showKeyboard(focus);
            View button = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
            if (button != null) {
                button.setOnClickListener(v -> {
                    if (check.run()) {
                        dialog.dismiss();
                    }
                });
            }
        });
        dialog.show();
    }

    private static void askPin(Activity activity, Runnable done) {
        EditText field = pinField(activity, "PIN-код");
        show(activity, "Чат закрыт", box(activity, field), field, () -> {
            SharedPreferences prefs = prefs();
            long now = System.currentTimeMillis();
            long wait = prefs.getLong("wait", 0) - now;
            if (wait > 0 && wait <= PENALTY) {
                field.setError("Подожди " + (wait / 1000 + 1) + " с");
                return false;
            }
            if (!check(field.getText().toString())) {
                int tries = prefs.getInt("tries", 0) + 1;
                SharedPreferences.Editor editor = prefs.edit();
                if (tries >= MAX_TRIES) {
                    tries = 0;
                    editor.putLong("wait", now + PENALTY);
                }
                editor.putInt("tries", tries).apply();
                field.setText("");
                field.setError("Неверный PIN-код");
                return false;
            }
            prefs.edit().remove("tries").remove("wait").apply();
            done.run();
            return true;
        });
    }

    private static void createPin(Activity activity, Runnable done) {
        EditText first = pinField(activity, "Новый PIN-код, от 4 цифр");
        EditText second = pinField(activity, "Повтори PIN-код");
        show(activity, "PIN-код для чатов", box(activity, first, second), first, () -> {
            String pin = first.getText().toString();
            if (pin.length() < MIN_PIN) {
                first.setError("Нужно хотя бы 4 цифры");
                return false;
            }
            if (!pin.equals(second.getText().toString())) {
                second.setError("PIN-коды не совпадают");
                return false;
            }
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] hash = hash(pin, salt);
            if (hash == null) {
                return false;
            }
            prefs().edit()
                    .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
                    .apply();
            done.run();
            return true;
        });
    }

    private static boolean check(String pin) {
        String salt = prefs().getString("salt", null);
        String hash = prefs().getString("hash", null);
        if (salt == null || hash == null || pin.isEmpty()) {
            return false;
        }
        byte[] value = hash(pin, Base64.decode(salt, Base64.NO_WRAP));
        return value != null && MessageDigest.isEqual(value, Base64.decode(hash, Base64.NO_WRAP));
    }

    private static byte[] hash(String pin, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }
}
