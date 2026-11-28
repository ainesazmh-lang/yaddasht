/*
 * Copyright (c) 2026 Mohammad Ainesaz (محمد آینه‌ساز)
 * Email: ainesaz@gmail.com
 * All rights reserved.
 */
package ir.ainesaz.yaddasht;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public class NoteStore {
    private static final String PREFS_NAME = "yaddasht_prefs";
    private static final String KEY_NOTES = "notes_json";
    private static final String KEY_ACTIVE_ID = "active_note_id";
    private static final String KEY_AUTO_VOICE = "auto_voice_on_start";
    private static final String KEY_FONT_SIZE_SP = "note_font_size_sp";
    private static final String KEY_THEME_MODE = "theme_mode";

    public static final int THEME_NAVY = 0;
    public static final int THEME_AMBER = 1;

    public static final float DEFAULT_FONT_SIZE_SP = 18f;
    public static final float MIN_FONT_SIZE_SP = 12f;
    public static final float MAX_FONT_SIZE_SP = 34f;
    public static final float FONT_STEP_SP = 2f;

    private final SharedPreferences prefs;

    public NoteStore(Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public List<NoteItem> loadNotes() {
        List<NoteItem> list = new ArrayList<>();
        String raw = prefs.getString(KEY_NOTES, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String id = obj.optString("id", "");
                String text = obj.optString("text", "");
                long updatedAt = obj.optLong("updatedAt", System.currentTimeMillis());
                if (!id.isEmpty()) {
                    list.add(new NoteItem(id, text, updatedAt));
                }
            }
        } catch (JSONException ignored) {
        }
        sortNewestFirst(list);
        return list;
    }

    public void saveNotes(List<NoteItem> notes) {
        sortNewestFirst(notes);
        JSONArray arr = new JSONArray();
        for (NoteItem item : notes) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", item.id);
                obj.put("text", item.text);
                obj.put("updatedAt", item.updatedAt);
                arr.put(obj);
            } catch (JSONException ignored) {
            }
        }
        prefs.edit().putString(KEY_NOTES, arr.toString()).apply();
    }

    public String getActiveNoteId() {
        return prefs.getString(KEY_ACTIVE_ID, null);
    }

    public void setActiveNoteId(String id) {
        if (id == null) {
            prefs.edit().remove(KEY_ACTIVE_ID).apply();
        } else {
            prefs.edit().putString(KEY_ACTIVE_ID, id).apply();
        }
    }

    public boolean isAutoVoiceEnabled() {
        return prefs.getBoolean(KEY_AUTO_VOICE, false);
    }

    public void setAutoVoiceEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_VOICE, enabled).apply();
    }

    public float getFontSizeSp() {
        float saved = prefs.getFloat(KEY_FONT_SIZE_SP, DEFAULT_FONT_SIZE_SP);
        if (saved < MIN_FONT_SIZE_SP) return MIN_FONT_SIZE_SP;
        if (saved > MAX_FONT_SIZE_SP) return MAX_FONT_SIZE_SP;
        return saved;
    }

    public void setFontSizeSp(float sp) {
        float clamped = Math.max(MIN_FONT_SIZE_SP, Math.min(MAX_FONT_SIZE_SP, sp));
        prefs.edit().putFloat(KEY_FONT_SIZE_SP, clamped).apply();
    }

    public int getThemeMode() {
        return prefs.getInt(KEY_THEME_MODE, THEME_AMBER);
    }

    public void setThemeMode(int mode) {
        prefs.edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    public NoteItem createBlankNote() {
        return new NoteItem(UUID.randomUUID().toString(), "", System.currentTimeMillis());
    }

    public static void sortNewestFirst(List<NoteItem> notes) {
        Collections.sort(notes, new Comparator<NoteItem>() {
            @Override
            public int compare(NoteItem a, NoteItem b) {
                return Long.compare(b.updatedAt, a.updatedAt);
            }
        });
    }
}
