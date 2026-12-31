package com.zhalin.ai;

import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.app.Activity;
import androidx.fragment.app.FragmentActivity;
import org.godotengine.godot.Godot;
import org.godotengine.godot.GodotFragment;
import org.godotengine.godot.GodotHost;
import org.godotengine.godot.plugin.GodotPlugin;
import java.util.Collections;
import java.util.Set;

/** Hosts the exported ZHALIN Godot project as an embedded Android view. */
public final class GodotPreviewActivity extends FragmentActivity implements GodotHost {
    private static final int GODOT_CONTAINER_ID = 0x5A410301;
    private GodotFragment godotFragment;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101827);

        TextView heading = new TextView(this);
        heading.setText("ZHALIN AI • PRATINJAU 3D");
        heading.setTextColor(0xFFFFFFFF);
        heading.setTextSize(18);
        heading.setPadding(20, 16, 20, 16);
        root.addView(heading, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        FrameLayout container = new FrameLayout(this);
        container.setId(GODOT_CONTAINER_ID);
        root.addView(container, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        android.content.Intent intent = getIntent();
        String title = intent.getStringExtra("zhalin_title");
        String prompt = intent.getStringExtra("zhalin_prompt");
        String style = intent.getStringExtra("zhalin_style");
        int duration = intent.getIntExtra("zhalin_duration", 30);
        String cast = intent.getStringExtra("zhalin_cast");
        String dialogue = intent.getStringExtra("zhalin_dialogue");
        if (title != null) getPreferences(MODE_PRIVATE).edit().putString("story_title", title).apply();
        if (prompt != null) getPreferences(MODE_PRIVATE).edit().putString("story_prompt", prompt).apply();
        if (style != null) getPreferences(MODE_PRIVATE).edit().putString("story_style", style).apply();
        getPreferences(MODE_PRIVATE).edit().putInt("story_duration", duration).apply();
        if (cast != null) getPreferences(MODE_PRIVATE).edit().putString("story_cast", cast).apply();
        if (dialogue != null) getPreferences(MODE_PRIVATE).edit().putString("story_dialogue", dialogue).apply();

        if (state == null) {
            godotFragment = new GodotFragment();
            getSupportFragmentManager().beginTransaction()
                    .replace(GODOT_CONTAINER_ID, godotFragment, "zhalin_godot")
                    .commit();
        } else {
            android.app.Fragment unused = null;
            androidx.fragment.app.Fragment existing =
                    getSupportFragmentManager().findFragmentByTag("zhalin_godot");
            if (existing instanceof GodotFragment) godotFragment = (GodotFragment) existing;
        }
    }

    @Override public Activity getActivity() { return this; }
    @Override public Godot getGodot() {
        return godotFragment == null ? null : godotFragment.getGodot();
    }
    @Override public Set<GodotPlugin> getHostPlugins(Godot godot) {
        return Collections.singleton(new ZhalinStoryBridge(godot));
    }
}
