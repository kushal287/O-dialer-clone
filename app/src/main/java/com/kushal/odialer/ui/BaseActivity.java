package com.kushal.odialer.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Prefs;
import com.kushal.odialer.util.Ui;

/** Applies the app theme (light/dark override) and edge-to-edge drawing. */
public abstract class BaseActivity extends Activity {
    private String themeAtCreate;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        String t = Prefs.theme(base);
        if (!"system".equals(t)) {
            Configuration c = new Configuration();
            c.uiMode = "dark".equals(t) ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
            applyOverrideConfiguration(c);
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        themeAtCreate = Prefs.theme(this);
        Ui.edgeToEdge(this, !Ui.isNight(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (themeAtCreate != null && !themeAtCreate.equals(Prefs.theme(this))) recreate();
    }

    /** Standard toolbar: back button + title. */
    protected void setupToolbar(int titleRes) {
        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { onBackPressed(); }
        });
        android.widget.TextView title = findViewById(R.id.toolbar_title);
        if (title != null && titleRes != 0) title.setText(titleRes);
        View root = findViewById(R.id.root);
        if (root != null) Ui.applyInsets(root, findViewById(R.id.toolbar), findViewById(R.id.content_bottom));
    }
}
