/*
 * Copyright (c) 2026 Mohammad Hassan Ainesaz (محمد حسن آینه‌ساز)
 * Email: ainesaz@gmail.com
 * All rights reserved.
 */
package ir.ainesaz.yaddasht;

import java.util.Calendar;

public final class PersianDateUtil {

    private PersianDateUtil() {}

    public static String formatTimestamp(long millis) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(millis);
        int gy = cal.get(Calendar.YEAR);
        int gm = cal.get(Calendar.MONTH) + 1;
        int gd = cal.get(Calendar.DAY_OF_MONTH);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        int[] j = gregorianToJalali(gy, gm, gd);
        String raw = String.format("%04d/%02d/%02d  %02d:%02d", j[0], j[1], j[2], hour, minute);
        return toPersianDigits(raw);
    }

    public static String toPersianDigits(String input) {
        if (input == null) {
            return "";
        }
        char[] persian = {'۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹'};
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '0' && c <= '9') {
                sb.append(persian[c - '0']);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static int[] gregorianToJalali(int gy, int gm, int gd) {
        int[] gdm = {0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334};
        int gy2 = (gm > 2) ? (gy + 1) : gy;
        int days = 355666 + (365 * gy)
                + ((gy2 + 3) / 4)
                - ((gy2 + 99) / 100)
                + ((gy2 + 399) / 400)
                + gd + gdm[gm - 1];
        int jy = -1595 + (33 * (days / 12053));
        days %= 12053;
        jy += 4 * (days / 1461);
        days %= 1461;
        if (days > 365) {
            jy += (days - 1) / 365;
            days = (days - 1) % 365;
        }
        int jm;
        int jd;
        if (days < 186) {
            jm = 1 + (days / 31);
            jd = 1 + (days % 31);
        } else {
            jm = 7 + ((days - 186) / 30);
            jd = 1 + ((days - 186) % 30);
        }
        return new int[]{jy, jm, jd};
    }
}
