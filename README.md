# یادداشت (Yaddasht) — نسخه 1.5 (آماده انتشار در کافه‌بازار)

یک اپلیکیشن یادداشت‌برداری اندروید فوق‌العاده ساده، سبک، راست‌به‌چپ (RTL) و رایگان با تایپ صوتی سریع و پیوسته فارسی.

## تغییرات نسخه 1.5
- **پوسته پیش‌فرض نارنجی/کهربایی گرم** با امکان جابه‌جایی آنی به پوسته سرمه‌ای و عاجی.
- **اصلاح رنگ نوار وضعیت ضبط میکروفن بزرگ:** جایگزینی رنگ قرمز با نوار ملایم هماهنگ با پوسته و دکمه سبز زمردی آرام حین ضبط.
- **کادر حمایت مالی در انتهای پنجره راهنما (`؟`):** همراه با دکمه کپی فوری شماره کارت.
- **آماده انتشار در کافه‌بازار:** ارتقا به `compileSdk 35` / `targetSdk 35` و پشتیبانی از بیلد رسمی **`Release` امضاشده** از طریق GitHub Secrets.

## راهنمای ساخت نسخه رسمی (Release) برای کافه‌بازار
1. یک بار کلید اختصاصی خود را بسازید (و فایل `.jks` و رمزها را امن نگه دارید):
   ```bash
   keytool -genkey -v -keystore yaddasht-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias yaddasht
   ```
2. فایل کلید را به Base64 تبدیل کنید:
   - در مک/لینوکس/Git Bash: `base64 -w 0 yaddasht-release.jks`
   - در ویندوز PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("yaddasht-release.jks")) | Set-Clipboard`
3. در گیتهاب به مسیر **Settings → Secrets and variables → Actions → New repository secret** بروید و این ۴ مقدار را ثبت کنید:
   - `KEYSTORE_BASE64` (متن Base64 مرحله قبل)
   - `KEYSTORE_PASSWORD` (رمز فایل keystore)
   - `KEY_ALIAS` (مثلاً `yaddasht`)
   - `KEY_PASSWORD` (رمز کلید)
4. پس از ثبت، گیتهاب به‌صورت خودکار فایل امضاشده رسمی **`Yaddasht-v1.5-Release-Bazaar.apk`** را تولید می‌کند.

---
**کپی‌رایت:** تمامی حقوق این برنامه متعلق به **محمد آینه‌ساز** است.  
ایمیل: `ainesaz@gmail.com`
