package com.crewpocket.helper;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Advanced editors for existing local App Skills data; no duplicate previews. */
public class CrewLearnedActivity extends Activity {
    private int dp(float value) { return CrewTheme.dp(this, value); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(CrewTheme.BG_PRIMARY);
        getWindow().setNavigationBarColor(CrewTheme.BG_PRIMARY);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(CrewTheme.BG_PRIMARY);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(26), dp(20), dp(32));
        scroll.addView(content);
        TextView back = new TextView(this);
        back.setText(I18n.get(this, "‹ 返回 App 技能", "‹ Back to App Skills"));
        back.setTextColor(CrewTheme.INDIGO_400);
        back.setMinHeight(dp(44));
        back.setOnClickListener(v -> finish());
        content.addView(back);
        TextView title = new TextView(this);
        title.setText(I18n.get(this, "進階記憶管理", "Advanced memory"));
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(CrewTheme.TEXT_PRIMARY);
        content.addView(title);
        TextView hint = new TextView(this);
        hint.setText(I18n.get(this,
                "管理所有 App 的已學控制、操作記憶與舊版歷史。記憶不會自行取得敏感操作權限。",
                "Manage learned controls, operational memory and legacy history across all apps. Memory never grants sensitive-action authority."));
        hint.setTextColor(CrewTheme.TEXT_SECONDARY);
        hint.setPadding(0, dp(8), 0, dp(14));
        content.addView(hint);
        addEditor(content, I18n.get(this, "已學控制", "Learned controls"), ActionMemoryActivity.class);
        addEditor(content, I18n.get(this, "操作記憶與驗證", "Operational memory & verification"), RefinedMemoryDashboardActivity.class);
        addEditor(content, I18n.get(this, "舊版學習紀錄", "Legacy learning history"), CrewExperienceActivity.class);
        setContentView(scroll);
    }

    private void addEditor(LinearLayout content, String label, Class<?> target) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextColor(CrewTheme.TEXT_PRIMARY);
        button.setBackground(CrewTheme.createCard(this, CrewTheme.BG_SURFACE, CrewTheme.BORDER_SUBTLE, 12));
        button.setOnClickListener(v -> startActivity(new Intent(this, target)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        button.setMinHeight(dp(48));
        content.addView(button, lp);
    }
}
