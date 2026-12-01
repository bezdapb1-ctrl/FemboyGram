package com.femboygram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.WallpapersListActivity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/** Theme from nine colors. Reads and writes the desktop .ayustyle files (without the picture). */
public class StyleStudioActivity extends UniversalFragment {

    private static final int EXPORT_REQUEST = 7402;
    private static final int IMPORT_REQUEST = 7403;
    private static final int PRESET = 100;
    private static final int COLOR = 200;
    private static final int APPLY = 1;
    private static final int EXPORT = 2;
    private static final int IMPORT = 3;
    private static final int WALLPAPER = 4;

    private static final int BG = 0, SURFACE = 1, ELEVATED = 2, TEXT = 3, SUBTEXT = 4, ACCENT = 5, ACCENT_TEXT = 6, IN = 7, OUT = 8;

    private static final String[] KEYS = {"bg", "surface", "elevated", "text", "subtext", "accent", "accentText", "in", "out"};
    private static final String[] TITLES = {"Фон чата", "Списки и экраны", "Панели и меню", "Текст", "Второстепенный текст", "Акцент", "Ссылки и имена", "Входящие", "Исходящие"};
    private static final String[] PRESET_NAMES = {"Graphite Black", "Void Purple", "Midnight Blue", "Forest", "Sakura", "Classic Light"};
    private static final int[] PRESET_SHAPES = {2, 2, 3, 3, 3, 3};
    private static final String[][] PRESETS = {
            {"#0b0b0c", "#111113", "#18181b", "#ececef", "#8b8b93", "#3d6fd6", "#8fb4ff", "#1a1a1d", "#1f2b45"},
            {"#000000", "#000000", "#0e0b14", "#ececf1", "#8a8496", "#5b2fa8", "#b394ff", "#121016", "#1f1033"},
            {"#0f1624", "#131c2e", "#1a2438", "#e6edf7", "#8696b0", "#3b82f6", "#7fb2ff", "#1b2539", "#234a8a"},
            {"#0f1712", "#121c16", "#18241d", "#e5efe7", "#86998b", "#2f9e5b", "#73d39a", "#18241d", "#1d4a31"},
            {"#1a0f16", "#20121b", "#2a1824", "#f6e8f0", "#b08aa0", "#e0569b", "#ff9ccc", "#2a1824", "#5a1f43"},
            {"#ffffff", "#ffffff", "#ffffff", "#000000", "#8a8a8a", "#3390ec", "#168acd", "#ffffff", "#effdde"},
    };
    private static final String[] SHAPES = {"Не менять", "Острая", "Мягкая", "Круглая"};
    private static final int[] RADIUS = {-1, 2, 8, 16};

    private final int[] colors = new int[KEYS.length];
    private int shape;
    private int font;
    private JSONObject imported = new JSONObject();

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("femboygram", Context.MODE_PRIVATE);
    }

    @Override
    public boolean onFragmentCreate() {
        preset(0);
        font = SharedConfig.fontSize;
        try {
            fromJson(new JSONObject(prefs().getString("style", "{}")));
        } catch (Exception e) {
            FileLog.e(e);
        }
        return super.onFragmentCreate();
    }

    private void preset(int index) {
        for (int i = 0; i < colors.length; i++) {
            colors[i] = Color.parseColor(PRESETS[index][i]);
        }
        shape = PRESET_SHAPES[index];
    }

    private static String hex(int color) {
        return String.format(Locale.US, "#%06x", color & 0xffffff);
    }

    private JSONObject toJson() throws Exception {
        JSONObject object = new JSONObject(imported.toString());
        JSONObject values = new JSONObject();
        for (int i = 0; i < KEYS.length; i++) {
            values.put(KEYS[i], hex(colors[i]));
        }
        return object.put("format", 1).put("colors", values).put("shape", shape);
    }

    private void fromJson(JSONObject object) {
        JSONObject values = object.optJSONObject("colors");
        if (values == null) {
            return;
        }
        for (int i = 0; i < KEYS.length; i++) {
            try {
                colors[i] = 0xff000000 | Color.parseColor(values.getString(KEYS[i]));
            } catch (Exception ignore) {
            }
        }
        int value = object.optInt("shape", 0);
        shape = value >= 0 && value < SHAPES.length ? value : 0;
    }

    @Override
    protected CharSequence getTitle() {
        return "Студия стиля";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader("Готовые стили"));
        for (int i = 0; i < PRESET_NAMES.length; i++) {
            items.add(UItem.asButton(PRESET + i, swatch(Color.parseColor(PRESETS[i][ACCENT])), PRESET_NAMES[i]));
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader("Цвета"));
        for (int i = 0; i < KEYS.length; i++) {
            items.add(UItem.asButton(COLOR + i, swatch(colors[i]), TITLES[i] + "  " + hex(colors[i])));
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader("Форма пузырей"));
        items.add(UItem.asSlideView(SHAPES, shape, value -> shape = value));
        items.add(UItem.asHeader("Размер текста"));
        items.add(UItem.asIntSlideView(0, 12, Math.max(12, Math.min(30, font)), 30, value -> String.valueOf(value), value -> font = value));
        items.add(UItem.asShadow(null));
        items.add(UItem.asButton(APPLY, R.drawable.msg_theme, "Применить"));
        items.add(UItem.asButton(WALLPAPER, R.drawable.msg_background, "Картинка, размытие и затемнение фона"));
        items.add(UItem.asButton(EXPORT, R.drawable.msg_share, "Сохранить в .ayustyle"));
        items.add(UItem.asButton(IMPORT, R.drawable.msg_download, "Открыть .ayustyle"));
        items.add(UItem.asShadow("Файлы подходят и ПК-версии, картинка фона из них на телефоне не берётся. Вернуть обычную тему: Настройки чатов."));
    }

    private static GradientDrawable swatch(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        drawable.setStroke(AndroidUtilities.dp(1), 0x66888888);
        drawable.setSize(AndroidUtilities.dp(24), AndroidUtilities.dp(24));
        return drawable;
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id >= COLOR && item.id < COLOR + KEYS.length) {
            pick(item.id - COLOR);
        } else if (item.id >= PRESET && item.id < PRESET + PRESET_NAMES.length) {
            preset(item.id - PRESET);
            listView.adapter.update(false);
        } else if (item.id == APPLY) {
            apply();
        } else if (item.id == WALLPAPER) {
            presentFragment(new WallpapersListActivity(WallpapersListActivity.TYPE_ALL));
        } else if (item.id == EXPORT) {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/octet-stream");
            intent.putExtra(Intent.EXTRA_TITLE, "style.ayustyle");
            open(intent, EXPORT_REQUEST);
        } else if (item.id == IMPORT) {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            open(intent, IMPORT_REQUEST);
        }
    }

    private void open(Intent intent, int code) {
        try {
            startActivityForResult(intent, code);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void pick(int index) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        int[] value = {colors[index]};
        boolean[] lock = {false};
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(22), 0, AndroidUtilities.dp(22), 0);
        View preview = new View(context);
        preview.setBackgroundColor(value[0]);
        layout.addView(preview, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(40)));
        EditText field = new EditText(context);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setText(hex(value[0]));
        layout.addView(field);
        SeekBar[] bars = new SeekBar[3];
        int[] shifts = {16, 8, 0};
        for (int i = 0; i < 3; i++) {
            int shift = shifts[i];
            bars[i] = new SeekBar(context);
            bars[i].setMax(255);
            bars[i].setProgress((value[0] >> shift) & 0xff);
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                    if (user) {
                        value[0] = 0xff000000 | (value[0] & ~(0xff << shift)) | (progress << shift);
                        preview.setBackgroundColor(value[0]);
                        lock[0] = true;
                        field.setText(hex(value[0]));
                        lock[0] = false;
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar bar) {
                }
            });
            layout.addView(bars[i], new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(44)));
        }
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (lock[0] || s.length() != 7) {
                    return;
                }
                try {
                    value[0] = 0xff000000 | Color.parseColor(s.toString());
                    preview.setBackgroundColor(value[0]);
                    for (int i = 0; i < 3; i++) {
                        bars[i].setProgress((value[0] >> shifts[i]) & 0xff);
                    }
                } catch (Exception ignore) {
                }
            }
        });
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(TITLES[index]);
        builder.setView(layout);
        builder.setPositiveButton("OK", (dialog, which) -> {
            colors[index] = value[0];
            listView.adapter.update(false);
        });
        builder.setNegativeButton("Отмена", null);
        showDialog(builder.create());
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        try {
            if (requestCode == EXPORT_REQUEST) {
                try (OutputStream out = ApplicationLoader.applicationContext.getContentResolver().openOutputStream(uri)) {
                    out.write(toJson().toString().getBytes(StandardCharsets.UTF_8));
                }
            } else if (requestCode == IMPORT_REQUEST) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                        if (out.size() > 32 * 1024 * 1024) {
                            throw new IllegalArgumentException("too large");
                        }
                    }
                }
                JSONObject object = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
                if (object.optInt("format") != 1) {
                    throw new IllegalArgumentException("format");
                }
                fromJson(object);
                object.remove("background");
                imported = object;
                listView.adapter.update(false);
            }
        } catch (Exception e) {
            FileLog.e(e);
            BulletinFactory.of(this).createErrorBulletin("Не получилось: файл не подходит").show();
        }
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private static int on(int color) {
        double light = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return light > 160 ? 0xff000000 : 0xffffffff;
    }

    private static void put(StringBuilder out, int color, String... names) {
        for (String name : names) {
            out.append(name).append('=').append(color).append('\n');
        }
    }

    private String palette() {
        int[] c = colors;
        int line = mix(c[SURFACE], c[TEXT], 0.1f);
        int track = mix(c[SURFACE], c[TEXT], 0.3f);
        StringBuilder out = new StringBuilder();
        put(out, c[BG], "chat_wallpaper");
        put(out, c[SURFACE], "windowBackgroundWhite", "chats_menuBackground", "chat_messagePanelBackground", "dialogBackground");
        put(out, mix(c[SURFACE], c[BG], 0.6f), "windowBackgroundGray", "dialogBackgroundGray");
        put(out, c[ELEVATED], "actionBarDefault", "actionBarDefaultArchived", "actionBarActionModeDefault", "actionBarDefaultSubmenuBackground",
                "chats_menuTopBackground", "chats_menuTopBackgroundCats", "dialogSearchBackground", "chat_emojiPanelBackground",
                "glass_targetMainTabs", "glass_targetMainTopPanel", "inappPlayerBackground", "undo_background");
        put(out, line, "divider", "dialogGrayLine", "actionBarDefaultSubmenuSeparator", "windowBackgroundWhiteInputField", "dialogInputField");
        put(out, track, "switchTrack", "switchTrackBlue", "dialogRadioBackground", "dialogCheckboxSquareUnchecked", "chats_unreadCounterMuted", "chats_muteIcon", "chats_pinnedIcon");
        put(out, c[TEXT], "windowBackgroundWhiteBlackText", "actionBarDefaultTitle", "actionBarDefaultIcon", "actionBarDefaultSearch", "actionBarDefaultArchivedTitle",
                "actionBarDefaultArchivedIcon", "actionBarDefaultArchivedSearch", "actionBarActionModeDefaultIcon", "actionBarDefaultSubmenuItem", "chats_name",
                "chats_nameArchived", "chats_menuItemText", "chats_menuName", "dialogTextBlack", "chat_messageTextIn", "chat_messagePanelText",
                "dialogSearchText", "glass_defaultText", "glass_defaultIcon", "inappPlayerTitle");
        put(out, on(c[OUT]), "chat_messageTextOut");
        put(out, c[SUBTEXT], "windowBackgroundWhiteGrayText", "windowBackgroundWhiteGrayText2", "windowBackgroundWhiteGrayText3", "windowBackgroundWhiteGrayText4",
                "windowBackgroundWhiteGrayText5", "windowBackgroundWhiteGrayText6", "windowBackgroundWhiteGrayText7", "windowBackgroundWhiteGrayText8",
                "windowBackgroundWhiteHintText", "windowBackgroundWhiteGrayIcon", "actionBarDefaultSubtitle", "actionBarDefaultSearchPlaceholder",
                "actionBarDefaultSubmenuItemIcon", "chats_message", "chats_message_threeLines", "chats_messageArchived", "chats_date", "chats_menuItemIcon",
                "chats_menuPhone", "chats_menuPhoneCats", "dialogTextGray", "dialogTextGray2", "dialogTextGray3", "dialogTextGray4", "dialogTextHint", "dialogIcon",
                "dialogSearchHint", "dialogSearchIcon", "chat_inTimeText", "chat_inTimeSelectedText", "chat_messagePanelHint", "chat_messagePanelIcons",
                "chat_emojiPanelIcon", "glass_tabUnselected");
        put(out, mix(c[OUT], on(c[OUT]), 0.6f), "chat_outTimeText", "chat_outTimeSelectedText");
        put(out, c[ACCENT], "telegram_color", "chats_actionBackground", "chats_unreadCounter", "chats_onlineCircle", "switchTrackChecked", "switchTrackBlueChecked",
                "windowBackgroundChecked", "dialogRadioBackgroundChecked", "dialogCheckboxSquareBackground", "dialogRoundCheckBox", "dialogFloatingButton",
                "dialogInputFieldActivated", "windowBackgroundWhiteInputFieldActivated", "featuredStickers_addButton", "chat_messagePanelVoiceBackground",
                "chat_messagePanelSend", "chat_messagePanelCursor", "chat_goDownButtonCounterBackground", "glass_tabSelected", "progressCircle", "dialogLineProgress",
                "chats_tabUnreadActiveBackground", "chats_mentionIcon");
        put(out, mix(c[ACCENT], 0xff000000, 0.15f), "chats_actionPressedBackground", "featuredStickers_addButtonPressed");
        put(out, on(c[ACCENT]), "chats_actionIcon", "chats_unreadCounterText", "windowBackgroundCheckText", "dialogCheckboxSquareCheck", "dialogRoundCheckBoxCheck",
                "dialogFloatingIcon", "featuredStickers_buttonText", "chat_goDownButtonCounter");
        put(out, c[ACCENT_TEXT], "windowBackgroundWhiteBlueText", "windowBackgroundWhiteBlueText2", "windowBackgroundWhiteBlueText3", "windowBackgroundWhiteBlueText4",
                "windowBackgroundWhiteBlueText5", "windowBackgroundWhiteBlueText6", "windowBackgroundWhiteBlueText7", "windowBackgroundWhiteBlueHeader",
                "windowBackgroundWhiteBlueButton", "windowBackgroundWhiteBlueIcon", "windowBackgroundWhiteLinkText", "windowBackgroundWhiteValueText",
                "chats_actionMessage", "chats_attachMessage", "chats_nameMessage", "chats_nameMessage_threeLines", "chats_sentCheck", "chats_sentReadCheck", "chats_date_bold",
                "dialogTextBlue", "dialogTextBlue2", "dialogTextBlue4", "dialogTextLink", "dialogButton", "chat_messageLinkIn", "chat_inReplyNameText", "chat_inReplyLine",
                "chat_inForwardedNameText", "chat_inSiteNameText", "glass_tabSelectedText", "telegram_color_text", "telegram_color_dialogsLogo", "actionBarTabActiveText",
                "actionBarTabLine");
        put(out, mix(on(c[OUT]), c[ACCENT_TEXT], 0.5f), "chat_messageLinkOut", "chat_outReplyNameText", "chat_outReplyLine", "chat_outForwardedNameText", "chat_outSiteNameText",
                "chat_outSentCheck", "chat_outSentCheckRead");
        put(out, c[IN], "chat_inBubble");
        put(out, mix(c[IN], c[ACCENT], 0.2f), "chat_inBubbleSelected");
        put(out, c[OUT], "chat_outBubble", "chat_outBubbleGradient", "chat_outBubbleGradient2", "chat_outBubbleGradient3");
        put(out, mix(c[OUT], c[ACCENT], 0.25f), "chat_outBubbleSelected");
        put(out, 0x00000000, "chat_inBubbleShadow", "chat_outBubbleShadow");
        put(out, (c[TEXT] & 0xffffff) | 0x14000000, "listSelectorSDK21", "actionBarDefaultSelector", "dialogButtonSelector", "actionBarActionModeDefaultSelector");
        return out.toString();
    }

    private void apply() {
        try {
            prefs().edit().putString("style", toJson().toString()).apply();
            int radius = RADIUS[shape];
            if (radius >= 0) {
                SharedConfig.bubbleRadius = radius;
                MessagesController.getGlobalMainSettings().edit().putInt("bubbleRadius", radius).apply();
            }
            if (font != SharedConfig.fontSize) {
                SharedConfig.fontSize = font;
                SharedConfig.fontSizeIsDefault = false;
                ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE).edit().putInt("fons_size", font).apply();
            }
            Theme.createCommonMessageResources();
            File file = new File(ApplicationLoader.applicationContext.getCacheDir(), "femboygram_style.attheme");
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(palette().getBytes(StandardCharsets.UTF_8));
            }
            boolean applied = Theme.applyThemeFile(file, "FemboyGram Style.attheme", null, false) != null;
            file.delete();
            if (applied) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.done, "Стиль применён").show();
            } else {
                BulletinFactory.of(this).createErrorBulletin("Не удалось применить стиль").show();
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
