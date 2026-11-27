/*
 * Copyright (c) 2026 Mohammad Hassan Ainesaz (محمد حسن آینه‌ساز)
 * Email: ainesaz@gmail.com
 * All rights reserved.
 */
package ir.ainesaz.yaddasht;

public class NoteItem {
    public String id;
    public String text;
    public long updatedAt;

    public NoteItem(String id, String text, long updatedAt) {
        this.id = id;
        this.text = text == null ? "" : text;
        this.updatedAt = updatedAt;
    }

    public String getFirstLine(String fallback) {
        if (text == null) {
            return fallback;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return fallback;
        }
        int newlineIndex = trimmed.indexOf('\n');
        if (newlineIndex >= 0) {
            String first = trimmed.substring(0, newlineIndex).trim();
            return first.isEmpty() ? fallback : first;
        }
        return trimmed;
    }
}
