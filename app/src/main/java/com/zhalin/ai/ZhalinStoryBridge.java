package com.zhalin.ai;

import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;
import org.godotengine.godot.Godot;
import org.godotengine.godot.plugin.GodotPlugin;
import org.godotengine.godot.plugin.UsedByGodot;

/** Passes the active Android story form into the embedded Godot scene. */
public final class ZhalinStoryBridge extends GodotPlugin {
    public ZhalinStoryBridge(Godot godot) { super(godot); }

    @Override
    public String getPluginName() { return "ZhalinStoryBridge"; }

    @UsedByGodot
    public String getStoryJson() {
        try {
            Intent intent = getActivity().getIntent();
            String title = value(intent, "zhalin_title", "Cerita ZHALIN");
            String castText = value(intent, "zhalin_cast", "");
            String dialogueText = value(intent, "zhalin_dialogue", "");
            JSONArray cast = lines(castText);
            JSONArray dialogue = lines(dialogueText);
            JSONObject story = new JSONObject();
            story.put("title", title);
            story.put("description", title);
            story.put("cast", cast);
            story.put("dialogue", dialogue);
            return story.toString();
        } catch (Exception error) {
            return "";
        }
    }

    private static String value(Intent intent, String key, String fallback) {
        String result = intent == null ? null : intent.getStringExtra(key);
        return result == null ? fallback : result.trim();
    }

    private static JSONArray lines(String text) {
        JSONArray result = new JSONArray();
        if (text == null) return result;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (!line.isEmpty()) result.put(line);
        }
        return result;
    }
}
