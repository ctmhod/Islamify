package com.ctmhod.islamify

import android.content.Context

object T {
    private val m: Map<String, Pair<String, String>> = mapOf(
        "adhkar" to ("Adhkar" to "الأذكار"),
        "quran" to ("Quran" to "القرآن"),
        "prayer" to ("Prayer" to "الصلاة"),
        "settings" to ("Settings" to "الإعدادات"),
        "peace" to ("Peace be upon you" to "السلام عليكم"),
        "morning" to ("Morning Adhkar" to "أذكار الصباح"),
        "evening" to ("Evening Adhkar" to "أذكار المساء"),
        "morning_sub" to ("After Fajr until sunrise" to "بعد الفجر حتى شروق الشمس"),
        "evening_sub" to ("After Asr until sunset" to "بعد العصر حتى غروب الشمس"),
        "up_next" to ("Up next" to "الآن"),
        "all_done" to ("All done for today" to "تمت جميع أذكار اليوم"),
        "done_of" to ("%1\$s of %2\$s done" to "تم %1\$s من %2\$s"),
        "tap_count" to ("%1\$s of %2\$s" to "%1\$s من %2\$s"),
        "tap_hint" to ("Tap the card to count" to "اضغط على البطاقة للعد"),
        "auto_on" to ("Auto switching: on" to "التبديل التلقائي: مفعّل"),
        "auto_off" to ("Auto switching: off" to "التبديل التلقائي: متوقف"),
        "finished" to ("Well done" to "أحسنت"),
        "finished_sub" to ("You finished %1\$s." to "أتممت %1\$s."),
        "again" to ("Start again" to "ابدأ من جديد"),
        "back" to ("Back" to "رجوع"),
        "share" to ("Share" to "مشاركة"),
        "soon" to ("Coming soon" to "قريبًا"),
        "quran_soon" to ("The Quran reader with recitation, translation and tafsir is next." to "قارئ القرآن مع التلاوة والترجمة والتفسير هو التالي."),
        "prayer_soon" to ("Prayer times, adhan and reminders are next." to "مواقيت الصلاة والأذان والتذكيرات هي التالية."),
        "welcome" to ("Welcome" to "أهلًا بك"),
        "welcome_text" to ("Islamify is your calm daily companion for adhkar, the Quran and prayer. Free and without ads." to "إسلاميفاي رفيقك الهادئ كل يوم للأذكار والقرآن والصلاة. مجاني وبلا إعلانات."),
        "get_started" to ("Get Started" to "ابدأ الآن"),
        "language" to ("Language" to "اللغة"),
        "arabic" to ("العربية" to "العربية"),
        "english" to ("English" to "English"),
        "appearance" to ("Appearance" to "المظهر"),
        "theme" to ("Theme" to "السمة"),
        "theme_auto" to ("Auto (follow system)" to "تلقائي (حسب النظام)"),
        "theme_light" to ("Light" to "فاتح"),
        "theme_dark" to ("Dark" to "داكن"),
        "digits" to ("Number format" to "شكل الأرقام"),
        "digits_latin" to ("1 2 3 (Arabic numerals)" to "1 2 3 (أرقام لاتينية)"),
        "digits_hindi" to ("١ ٢ ٣ (Hindi numerals)" to "١ ٢ ٣ (أرقام هندية)"),
        "text_size" to ("Arabic text size" to "حجم الخط العربي"),
        "small" to ("Small" to "صغير"),
        "medium" to ("Medium" to "متوسط"),
        "large" to ("Large" to "كبير"),
        "product" to ("App" to "التطبيق"),
        "check_updates" to ("Check for updates" to "التحقق من التحديثات"),
        "you_have" to ("You have version %1\$s" to "لديك الإصدار %1\$s"),
        "error_log" to ("Error log" to "سجل الأخطاء"),
        "error_log_sub" to ("View or clear recent errors" to "عرض أو مسح الأخطاء الأخيرة"),
        "no_errors" to ("No errors recorded." to "لا توجد أخطاء مسجلة."),
        "close" to ("Close" to "إغلاق"),
        "clear" to ("Clear" to "مسح"),
        "about" to ("About" to "حول"),
        "source" to ("Source of the adhkar" to "مصدر الأذكار"),
        "source_sub" to ("Hisn al-Muslim (Fortress of the Muslim). Item list and counts from the PDF you provided." to "حصن المسلم. قائمة الأذكار وأعدادها من ملف PDF المقدم."),
        "source_code" to ("Source code" to "الشيفرة المصدرية"),
        "developer" to ("Developer" to "المطوّر"),
        "dev_sub" to ("Telegram @ctmhod" to "تيليجرام @ctmhod"),
        "version" to ("Version" to "الإصدار"),
        "no_app" to ("No app can open this link" to "لا يوجد تطبيق لفتح هذا الرابط"),
        "checking" to ("Checking..." to "جارٍ التحقق..."),
        "update_available" to ("Update available" to "تحديث متاح"),
        "update_msg" to ("Version %1\$s is out. You have %2\$s." to "الإصدار %1\$s متاح. لديك %2\$s."),
        "later" to ("Later" to "لاحقًا"),
        "download_install" to ("Download and install" to "تنزيل وتثبيت"),
        "open_page" to ("Open download page" to "فتح صفحة التنزيل"),
        "downloading" to ("Downloading %1\$s" to "جارٍ تنزيل %1\$s"),
        "cant_check" to ("Could not check. Are you online?" to "تعذر التحقق. هل أنت متصل بالإنترنت؟"),
        "dl_failed" to ("Download failed. Check your connection and try again." to "فشل التنزيل. تحقق من اتصالك وحاول مجددًا."),
        "allow_installs" to ("Allow installs" to "السماح بالتثبيت"),
        "allow_msg" to ("Android needs your permission to let Islamify install the update. Allow it on the next screen, then come back and tap Check for updates again." to "يحتاج أندرويد إلى إذنك ليسمح لإسلاميفاي بتثبيت التحديث. اسمح به في الشاشة التالية ثم عد واضغط التحقق من التحديثات مجددًا."),
        "open_settings" to ("Open settings" to "فتح الإعدادات"),
        "cancel" to ("Cancel" to "إلغاء"),
        "install_fail" to ("Could not start the install" to "تعذر بدء التثبيت"),
        "latest" to ("You are on the latest version" to "أنت على أحدث إصدار")
    )

    fun get(key: String, lang: String): String {
        val p = m[key] ?: return key
        return if (lang == "ar") p.second else p.first
    }
}

fun Context.s(key: String): String = T.get(key, Store.lang(this))
fun Context.s(key: String, vararg a: Any): String = String.format(T.get(key, Store.lang(this)), *a)

/** Convert latin digits in [x] to Hindi digits when the user chose them. */
fun Context.dg(x: Any): String {
    val t = x.toString()
    if (!Store.hindi(this)) return t
    val sb = StringBuilder()
    for (ch in t) sb.append(if (ch in '0'..'9') ('٠' + (ch - '0')) else ch)
    return sb.toString()
}
