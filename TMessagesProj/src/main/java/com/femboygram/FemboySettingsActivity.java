package com.femboygram;

import android.view.View;

import org.telegram.messenger.R;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

public class FemboySettingsActivity extends UniversalFragment {

    private static final int SEARCH = 1;
    private static final int STATS = 2;
    private static final int STYLE = 3;

    @Override
    protected CharSequence getTitle() {
        return "FemboyGram";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader("Центр управления"));
        items.add(UItem.asButton(SEARCH, R.drawable.msg_search, "Расширенный поиск"));
        items.add(UItem.asButton(STATS, R.drawable.msg_stats, "Личная статистика"));
        items.add(UItem.asShadow("Замок чата и призрак для одного чата включаются в меню чата."));
        items.add(UItem.asHeader("Внешний вид"));
        items.add(UItem.asButton(STYLE, R.drawable.msg_theme, "Студия стиля"));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader("Демонстрация экрана"));
        items.add(UItem.asSlideView(ScreencastQuality.TITLES, ScreencastQuality.get(), ScreencastQuality::set));
        items.add(UItem.asShadow("Действует со следующей демонстрации. Чем выше качество, тем больше расход трафика и батареи."));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == SEARCH) {
            presentFragment(new AdvancedSearchActivity());
        } else if (item.id == STATS) {
            presentFragment(new ChatStatsActivity());
        } else if (item.id == STYLE) {
            presentFragment(new StyleStudioActivity());
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
