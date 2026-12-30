package com.example.core.web

/**
 * Public marketing site served by LocalWebPortalServer at "/" (and sub pages).
 * The interactive web app (SPA) lives at "/app".
 *
 * Rules respected here (same as the portal):
 *  - no external resources, everything is inline (CSP: default-src 'self'; script-src/style-src 'unsafe-inline')
 *  - no onclick= attributes, listeners are attached from the inline script
 *  - the inline JavaScript never uses the dollar sign (this file is Kotlin source)
 */
internal object WebSitePages {

    private val PAGES = listOf("/", "/features", "/how-it-works", "/stickers", "/privacy", "/faq", "/download")

    fun isSitePath(path: String): Boolean {
        val p = normalize(path)
        return p in PAGES
    }

    private fun normalize(path: String): String {
        var p = path.substringBefore('?')
        if (p == "/index.html") return "/"
        if (p.length > 1 && p.endsWith("/")) p = p.trimEnd('/')
        if (p.endsWith(".html")) p = p.removeSuffix(".html")
        return p
    }

    /** @param stickersJson JSON array text: [{"u":"/sticker/ar/static/001.webp","ue":"...","a":0,"l":"..","le":".."}] */
    fun render(path: String, arabic: Boolean, stickersJson: String): String {
        val p = normalize(path)
        val c = Ctx(arabic)
        val body = when (p) {
            "/features" -> c.features()
            "/how-it-works" -> c.how()
            "/stickers" -> c.stickers()
            "/privacy" -> c.privacy()
            "/faq" -> c.faq()
            "/download" -> c.download()
            else -> c.home()
        }
        val safeJson = stickersJson.replace("</", "<\\/")
        return c.shell(p, body, safeJson)
    }

    private class Ctx(val ar: Boolean) {
        fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

        /** Bilingual text node: default text follows the app language, the page script can swap it. */
        fun t(a: String, e: String): String =
            "<span data-ar=\"" + esc(a) + "\" data-en=\"" + esc(e) + "\">" + esc(if (ar) a else e) + "</span>"

        private fun nav(active: String, href: String, a: String, e: String): String {
            val cls = if (active == href) "nav-link active" else "nav-link"
            return "<a class=\"" + cls + "\" href=\"" + href + "\">" + t(a, e) + "</a>"
        }

        fun shell(active: String, body: String, stickersJson: String): String {
            val lang = if (ar) "ar" else "en"
            val dir = if (ar) "rtl" else "ltr"
            val title = if (ar) "بيننا — مساحتكم الخاصة" else "Baynana — your private space"
            val nav = nav(active, "/", "الرئيسية", "Home") +
                nav(active, "/features", "المميزات", "Features") +
                nav(active, "/how-it-works", "إزاي بيشتغل", "How it works") +
                nav(active, "/stickers", "الملصقات", "Stickers") +
                nav(active, "/privacy", "الخصوصية", "Privacy") +
                nav(active, "/faq", "أسئلة", "FAQ")
            return "<!DOCTYPE html>\n" +
                "<html lang=\"" + lang + "\" dir=\"" + dir + "\" data-theme=\"dark\">\n<head>\n" +
                "<meta charset=\"utf-8\">\n" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n" +
                "<title>" + esc(title) + "</title>\n" +
                "<link rel=\"icon\" type=\"image/svg+xml\" href=\"/logo.svg\">\n" +
                "<style>\n" + CSS + "\n</style>\n</head>\n<body>\n" +
                "<header class=\"site-head\"><div class=\"wrap head-in\">\n" +
                "<a class=\"brand\" href=\"/\"><img src=\"/logo.svg\" alt=\"\" width=\"38\" height=\"38\"><b>" + t("بيننا", "Baynana") + "</b></a>\n" +
                "<nav class=\"nav\">" + nav + "</nav>\n" +
                "<div class=\"head-tools\">" +
                "<button class=\"icon-btn\" id=\"langBtn\" type=\"button\" aria-label=\"language\">EN</button>" +
                "<button class=\"icon-btn\" id=\"themeBtn\" type=\"button\" aria-label=\"theme\">◐</button>" +
                "<a class=\"btn main sm\" href=\"/app\">" + t("افتح التطبيق", "Open the app") + "</a>" +
                "</div>\n</div></header>\n" +
                "<main>\n" + body + "\n</main>\n" +
                "<footer class=\"site-foot\"><div class=\"wrap foot-in\">" +
                "<span><img src=\"/logo.svg\" alt=\"\" width=\"22\" height=\"22\"> " + t("بيننا — بيني وبينك وبس.", "Baynana — just between us.") + "</span>" +
                "<span class=\"muted\">" + t("بتشتغل على شبكتك المحلية بس، من غير إنترنت ولا سيرفرات.", "Runs on your own network only. No internet, no servers.") + "</span>" +
                "</div></footer>\n" +
                "<script>\nvar STICKERS = " + stickersJson + ";\n" + JS + "\n</script>\n</body>\n</html>"
        }

        private fun feature(icon: String, a: String, e: String, da: String, de: String): String =
            "<div class=\"card feat\"><div class=\"ico\">" + icon + "</div><h3>" + t(a, e) + "</h3><p>" + t(da, de) + "</p></div>"

        fun home(): String =
            "<section class=\"hero\"><div class=\"wrap hero-in\">" +
                "<div class=\"hero-text\">" +
                "<span class=\"pill\">" + t("خاص بالاتنين بس", "Made for two") + "</span>" +
                "<h1>" + t("مساحتكم الخاصة، بيني وبينك وبس.", "Your private space, just between us.") + "</h1>" +
                "<p class=\"lead\">" + t(
                "شات مشفّر، ذكريات، تقويم، جوابات حب وملصقات — كله على موبايلكم وبشبكتكم، من غير حسابات ولا سيرفرات.",
                "Encrypted chat, memories, a shared calendar, love letters and stickers — all on your phones and your own network. No accounts, no servers."
            ) + "</p>" +
                "<div class=\"cta\"><a class=\"btn main\" href=\"/app\">" + t("افتح التطبيق في المتصفح", "Open the app in the browser") + "</a>" +
                "<a class=\"btn ghost\" href=\"/how-it-works\">" + t("إزاي بيشتغل؟", "How does it work?") + "</a></div>" +
                "</div>" +
                "<div class=\"hero-shot\"><div class=\"frame\"><img id=\"heroShot\" src=\"/site/home.webp\" alt=\"\"></div></div>" +
                "</div></section>" +
                "<section class=\"sec\"><div class=\"wrap\"><h2 class=\"sec-t\">" + t("كل اللي بينكم في مكان واحد", "Everything between you, in one place") + "</h2>" +
                "<div class=\"grid3\">" +
                feature("💬", "شات ومكالمات مشفّرة", "Encrypted chat & calls", "رسائل صوتية وصور وفيديوهات ومكالمات بتشفير ما بعد الكم من طرف إلى طرف.", "Voice notes, media, and calls with post-quantum end-to-end encryption.") +
                feature("📸", "ذكريات وألبومات مرنة", "Flexible memories & albums", "اعرض لحظاتكم كقائمة ملفات مضغوطة بالصورة على اليمين أو شبكة 3 أعمدة.", "Browse moments in a compact file-manager list or a 3-column grid.") +
                feature("🔐", "نسخ احتياطي بكلمة مرور", "Password-encrypted backup", "صدّر بياناتك في ملف .baynana مشفر بكلمة مرور واستعيدها في أي وقت.", "Export your data in a password-encrypted .baynana file and restore anytime.") +
                "</div><div class=\"center\"><a class=\"btn ghost\" href=\"/features\">" + t("كل المميزات", "All features") + "</a></div></div></section>" +
                gallery() +
                "<section class=\"sec\"><div class=\"wrap\"><h2 class=\"sec-t\">" + t("ملصقات بتعبّر عنكم", "Stickers that speak for you") + "</h2>" +
                "<p class=\"center muted\">" + t("120 ملصق أصلي، ثابت ومتحرك، بالعربي والإنجليزي.", "120 original stickers, static and animated, in Arabic and English.") + "</p>" +
                "<div class=\"wall\" id=\"wall\"></div>" +
                "<div class=\"center\"><a class=\"btn ghost\" href=\"/stickers\">" + t("شوف كل الملصقات", "See all stickers") + "</a></div></div></section>" +
                "<section class=\"sec\"><div class=\"wrap\"><h2 class=\"sec-t\">" + t("3 خطوات وتبدأ", "Start in 3 steps") + "</h2>" + steps() + "</div></section>" +
                cta()

        private fun shot(name: String, a: String, e: String): String =
            "<figure class=\"shot\"><div class=\"frame\"><img loading=\"lazy\" data-full=\"/site/" + name + ".webp\" src=\"/site/" + name + ".webp\" alt=\"\"></div><figcaption>" + t(a, e) + "</figcaption></figure>"

        private fun gallery(): String =
            "<section class=\"sec alt\"><div class=\"wrap\"><h2 class=\"sec-t\">" + t("لقطات من التطبيق", "Inside the app") + "</h2>" +
                "<div class=\"shots\">" +
                shot("home", "الشاشة الرئيسية", "Home") +
                shot("chat", "الشات", "Chat") +
                shot("albums", "الألبومات", "Albums") +
                shot("memories", "الذكريات", "Memories") +
                shot("calendar", "التقويم", "Calendar") +
                shot("days", "الأيام المميزة", "Special days") +
                shot("letters", "جوابات الحب", "Love letters") +
                shot("calls", "سجل المكالمات", "Call log") +
                shot("alerts", "الإشعارات", "Notifications") +
                shot("notes", "الملاحظات", "Notes") +
                shot("profile", "إعداد الملف الشخصي", "Profile setup") +
                shot("link", "الربط عن بعد", "Remote link") +
                shot("wifi", "الربط بالواي فاي", "Wi-Fi link") +
                shot("qrcode", "الربط بكود QR", "QR code link") +
                shot("verify", "تأكيد أمان التشفير", "Encryption check") +
                "</div></div></section>"

        private fun steps(): String =
            "<div class=\"grid3\">" +
                "<div class=\"card step\"><span class=\"num\">1</span><h3>" + t("فعّل ميزة المتصفح", "Enable the browser feature") + "</h3><p>" +
                t("من التطبيق: الإعدادات ← ربط المتصفح.", "In the app: Settings → Browser link.") + "</p></div>" +
                "<div class=\"card step\"><span class=\"num\">2</span><h3>" + t("افتح العنوان", "Open the address") + "</h3><p>" +
                t("اكتب العنوان اللي ظاهر في التطبيق من متصفح على نفس الشبكة.", "Type the address shown in the app into a browser on the same network.") + "</p></div>" +
                "<div class=\"card step\"><span class=\"num\">3</span><h3>" + t("وافق وادخل الكود", "Approve and enter the code") + "</h3><p>" +
                t("وافق من موبايلك واكتب كود الـ 5 أرقام، أو امسح كود QR من التطبيق (حسابي ← ربط المتصفح).", "Approve on your phone and type the 5-digit code, or scan the QR code from the app (My account → Browser link).") + "</p></div>" +
                "</div>"

        private fun cta(): String =
            "<section class=\"sec\"><div class=\"wrap\"><div class=\"card cta-card\"><h2>" + t("جاهز؟", "Ready?") + "</h2><p>" +
                t("افتح التطبيق دلوقتي من هنا.", "Open the app right from here.") + "</p>" +
                "<a class=\"btn main\" href=\"/app\">" + t("افتح التطبيق", "Open the app") + "</a></div></div></section>"

        fun features(): String =
            head(t("المميزات", "Features"), t("كل حاجة محتاجينها وبس.", "Everything you need, nothing you don't.")) +
                "<section class=\"sec\"><div class=\"wrap\"><div class=\"grid3\">" +
                feature("💬", "شات ومكالمات خاصة", "Private chat & calls", "رسائل صوتية وصور وفيديوهات ومكالمات ومشاركة شاشة على الواي فاي أو ZeroTier.", "Voice notes, photos, videos, calls, and screen sharing over Wi-Fi or ZeroTier.") +
                feature("📸", "ذكريات وألبومات", "Memories & albums", "عرض قائمة ملفات مضغوطة (الصورة على اليمين) أو شبكة 3 أعمدة مع مشغل فيديو كامل.", "Compact file-manager list view or 3-column grid with a full video player.") +
                feature("🔐", "نسخ احتياطي (.baynana)", "Encrypted backup (.baynana)", "أنشئ كلمة مرور عند التصدير واكتبها عند الاستيراد لحفظ بياناتك بأمان من التطبيق أو المتصفح.", "Create a password on export and enter it on import from the app or browser.") +
                feature("📝", "ملاحظات", "Notes", "ملاحظات مشتركة تفضل في مكانها.", "Shared notes that stay put.") +
                feature("📅", "تقويم ومناسبات", "Calendar & milestones", "عدّاد أيامكم، مضاعفات الـ 100 يوم، والأعياد المصرية الرسمية.", "Day counters, 100-day milestones, and official Egyptian holidays.") +
                feature("💌", "جوابات حب", "Love letters", "جوابات بتتفتح في ميعادها.", "Letters that open at the right time.") +
                feature("🎵", "أصوات ونغمة رنين مخصصة", "Sounds & custom ringtone", "اختار نغمة رنينك الخاصة وموسيقى التطبيق من قسم الأصوات والموسيقى.", "Pick your custom ringtone and app music right inside App Sounds & Music.") +
                feature("🏡", "موارد الأسرة المصرية", "Egyptian family resources", "مبادرة مودة، سكن للإرشاد الأسري، ومنصة المنتور في مكان واحد.", "Mawadda, Sakan Family Guidance, and almentor gathered in one place.") +
                feature("🌤️", "حالة الطقس والاتصال", "Smart weather status", "بيعرض حالة الطقس مباشرة، وعلامة عدم الاتصال تلقائياً عند انقطاع الشبكة.", "Shows live weather online and an offline indicator when disconnected.") +
                feature("🎨", "ثيمات وتأثير القلوب", "Themes & rich hearts", "فاتح وداكن وعنابي مع انتقال قلوب ممتلئ وناعم بين الشاشات.", "Light, dark, and burgundy themes with a rich full-screen heart transition.") +
                feature("🌐", "المتصفح و QR", "Browser & QR sign-in", "افتح التطبيق من الكمبيوتر وامسح كود QR للدخول فوراً بموافقة يدوية.", "Open from your computer and scan a QR code to sign in with manual approval.") +
                feature("🧸", "120 ملصق", "120 stickers", "ثابت ومتحرك بالعربي والإنجليزي.", "Static and animated, in Arabic and English.") +
                "</div></div></section>" + gallery() + cta()

        fun how(): String =
            head(t("إزاي بيشتغل", "How it works"), t("بسيطة وآمنة.", "Simple and safe.")) +
                "<section class=\"sec\"><div class=\"wrap\">" + steps() +
                "<div class=\"card note\"><h3>" + t("ملحوظة", "Note") + "</h3><p>" +
                t("ميزة المتصفح مقفولة افتراضيًا، وكل جهاز لازم تقبله بنفسك من الموبايل.", "The browser feature is off by default and every device must be approved by you on the phone.") + "</p></div>" +
                "</div></section>" + cta()

        fun stickers(): String =
            head(t("الملصقات", "Stickers"), t("120 ملصق أصلي لبيبو ونونا.", "120 original stickers of Bebo and Nona.")) +
                "<section class=\"sec\"><div class=\"wrap\">" +
                "<div class=\"toolbar\">" +
                "<button class=\"chip active\" data-f=\"all\" type=\"button\">" + t("الكل", "All") + "</button>" +
                "<button class=\"chip\" data-f=\"static\" type=\"button\">" + t("ثابت", "Static") + "</button>" +
                "<button class=\"chip\" data-f=\"anim\" type=\"button\">" + t("متحرك", "Animated") + "</button>" +
                "<input id=\"stSearch\" class=\"search\" type=\"search\" placeholder=\"" + esc(if (ar) "ابحث…" else "Search…") + "\">" +
                "</div><div class=\"gallery\" id=\"gallery\"></div></div></section>"

        fun privacy(): String =
            head(t("الخصوصية", "Privacy"), t("بياناتكم عندكم وبأمان كامل.", "Your data stays safely with you.")) +
                "<section class=\"sec\"><div class=\"wrap\"><div class=\"grid2\">" +
                feature("🔒", "تشفير ما بعد الكم من طرف إلى طرف", "Post-Quantum End-to-End Encryption", "محادثاتكم ومكالماتكم مشفّرة بالكامل بين جهازيكم، وبياناتكم محفوظة محلياً ومشفرة على جهازكم فقط.", "Your chats and calls are fully encrypted between your two devices, and all data stays encrypted locally.") +
                feature("🔐", "ملفات تصدير محمية (.baynana)", "Password-encrypted .baynana backups", "عند تصدير البيانات بتنشئ كلمة مرور خاصة بيك لتشفير الملف، ومحدش يقدر يستورده من غيرها.", "When exporting data you create your own password to encrypt the file, required to decrypt on import.") +
                feature("🔗", "قطع الاتصال الآمن", "Safe disconnect control", "لو شريكك قطع الاتصال بتظهر شاشة كاملة تختار فيها الاحتفاظ ببياناتك أو مسحها بالكامل.", "If your partner disconnects, a full screen lets you choose to keep your data or wipe everything.") +
                feature("📡", "شبكتكم وموافقتكم بس", "Your network & approval only", "مفيش حسابات ولا سيرفرات خارجية؛ أي متصفح جديد لازم توافق عليه من موبايلك وتدخل الكود.", "No accounts and no external servers; every new browser requires your manual approval and code.") +
                "</div></div></section>"

        private fun qa(a: String, e: String, da: String, de: String): String =
            "<details class=\"card qa\"><summary>" + t(a, e) + "</summary><p>" + t(da, de) + "</p></details>"

        fun faq(): String =
            head(t("أسئلة شائعة", "FAQ"), t("إجابات سريعة.", "Quick answers.")) +
                "<section class=\"sec\"><div class=\"wrap narrow\">" +
                qa("محتاج إنترنت؟", "Do I need internet?", "لا، كفاية إن الجهازين على نفس الشبكة المحلية أو ZeroTier.", "No, both devices only need to be on the same local network or ZeroTier.") +
                qa("إزاي أصدّر بياناتي بكلمة مرور وأستوردها؟", "How do I export and import with a password?", "من الإعدادات ← التصدير والاستيراد (أو من المتصفح في إعدادات المتصفح): أنشئ كلمة مرور لتشفير وحفظ ملف (.baynana)، ولما تعمل استيراد اكتب نفس كلمة المرور لفك التشفير.", "From Settings → Backup & Restore (or in the browser): create a password to encrypt and save a .baynana file, then enter that same password when importing.") +
                qa("ماذا يحدث لو شريكي قطع الاتصال؟", "What happens if my partner disconnects?", "بتظهر لك شاشة كاملة تختار فيها الاحتفاظ ببياناتك بنفس الصيغة والعودة للربط، أو مسح جميع بيانات التطبيق بالكامل.", "A full screen lets you either keep your data and return to pairing, or wipe all app data completely.") +
                qa("ليه علامة الطقس بتتغير لما مفيش نت؟", "Why does the weather icon change offline?", "التطبيق بيعرض علامة عدم الاتصال تلقائياً بدل الشمس لما جهازك ميكونش متصل بالواي فاي أو الإنترنت.", "The app automatically shows an offline icon instead of the sun when there is no Wi-Fi or internet connection.") +
                qa("إزاي أدخل بكود QR في المتصفح؟", "How do I sign in with a QR code?", "افتح التطبيق ← حسابي ← ربط المتصفح، وامسح الكود اللي بيظهر في صفحة الدخول.", "Open the app → My account → Browser link and scan the code shown on the sign-in page.") +
                qa("مين يقدر يدخل؟", "Who can get in?", "بس اللي توافق عليه من موبايلك وتدخل كوده.", "Only devices you approve on your phone with the code.") +
                qa("ينفع أمسح حاجة؟", "Can I delete things?", "أيوه، وفيه تأكيد قبل أي مسح.", "Yes, and you always get a confirmation first.") +
                "</div></section>"

        fun download(): String =
            head(t("افتح التطبيق", "Open the app"), t("التطبيق بيشتغل مباشرة من المتصفح.", "The app runs right in your browser.")) +
                "<section class=\"sec\"><div class=\"wrap narrow\"><div class=\"card cta-card\">" +
                "<img src=\"/logo.svg\" alt=\"\" width=\"84\" height=\"84\">" +
                "<h2>" + t("بيننا على المتصفح", "Baynana in the browser") + "</h2><p>" +
                t("مفيش تحميل. دوس على الزرار، وافق من موبايلك، وادخل.", "Nothing to download. Press the button, approve on your phone and you're in.") + "</p>" +
                "<a class=\"btn main\" href=\"/app\">" + t("افتح التطبيق", "Open the app") + "</a></div>" + steps() + "</div></section>"

        private fun head(title: String, sub: String): String =
            "<section class=\"page-head\"><div class=\"wrap\"><h1>" + title + "</h1><p class=\"lead\">" + sub + "</p></div></section>"
    }

    private val CSS = """
:root{--bg:#150F14;--bg2:#1D141B;--card:#251A23;--line:#3B2A38;--fg:#F7E9ED;--muted:#BFA2AC;--wine:#722F3D;--rose:#E8A0AC;--ink:#3A1520}
:root[data-theme="light"]{--bg:#FFF6F7;--bg2:#FBEAEE;--card:#FFFFFF;--line:#EBCFD6;--fg:#3A1520;--muted:#85626D;--rose:#B8485F;--ink:#FFF6F7}
*{box-sizing:border-box}
html{scroll-behavior:smooth}
body{margin:0;background:var(--bg);color:var(--fg);font-family:"Segoe UI",Tahoma,system-ui,-apple-system,Roboto,sans-serif;line-height:1.6;transition:background .2s,color .2s}
a{color:inherit;text-decoration:none}
img{max-width:100%}
.wrap{max-width:1080px;margin:0 auto;padding:0 16px}
.narrow{max-width:760px}
.muted{color:var(--muted)}
.center{text-align:center;margin-top:22px}
.site-head{position:sticky;top:0;z-index:20;background:color-mix(in srgb,var(--bg) 82%,transparent);backdrop-filter:blur(10px);border-bottom:1px solid var(--line)}
.head-in{display:flex;align-items:center;gap:12px;flex-wrap:wrap;padding-top:10px;padding-bottom:10px}
.brand{display:flex;align-items:center;gap:10px;font-size:18px}
.brand img{border-radius:50%}
.nav{display:flex;gap:4px;flex:1;overflow-x:auto;scrollbar-width:none}
.nav::-webkit-scrollbar{display:none}
.nav-link{padding:7px 14px;border-radius:999px;font-weight:600;font-size:14px;white-space:nowrap;color:var(--muted)}
.nav-link:hover{color:var(--fg)}
.nav-link.active{background:var(--rose);color:var(--ink)}
.head-tools{display:flex;gap:8px;align-items:center}
.icon-btn{width:36px;height:36px;border-radius:50%;border:1px solid var(--line);background:var(--card);color:var(--fg);cursor:pointer;font-weight:700;font-size:12px}
.btn{display:inline-flex;align-items:center;justify-content:center;gap:6px;padding:12px 24px;border-radius:999px;font-weight:700;font-size:15px;border:1.5px solid var(--rose);cursor:pointer;transition:transform .12s,opacity .15s}
.btn:hover{transform:translateY(-1px);opacity:.93}
.btn.main{background:var(--rose);color:var(--ink)}
.btn.ghost{background:transparent;color:var(--rose)}
.btn.sm{padding:8px 16px;font-size:13px}
.hero{padding:48px 0 32px;background:radial-gradient(60% 60% at 80% 0%,color-mix(in srgb,var(--wine) 45%,transparent),transparent)}
.hero-in{display:grid;grid-template-columns:1.2fr .8fr;gap:32px;align-items:center}
.pill{display:inline-block;padding:4px 14px;border-radius:999px;border:1px solid var(--line);background:var(--card);color:var(--rose);font-size:13px;font-weight:700}
h1{font-size:clamp(28px,5vw,46px);line-height:1.2;margin:14px 0}
h2{font-size:clamp(22px,3.5vw,30px);margin:0 0 10px}
h3{margin:0 0 6px;font-size:17px}
.lead{font-size:18px;color:var(--muted);margin:0 0 20px}
.cta{display:flex;gap:10px;flex-wrap:wrap}
.phone{background:var(--bg2);border:1px solid var(--line);border-radius:34px;padding:16px;max-width:290px;margin:0 auto;width:100%;box-shadow:0 20px 50px rgba(0,0,0,.28)}
.phone-top{display:flex;align-items:center;gap:8px;padding-bottom:10px;border-bottom:1px solid var(--line);margin-bottom:12px}
.bub{padding:9px 14px;border-radius:18px;margin:8px 0;max-width:80%;font-size:14px;width:fit-content}
.bub.them{background:var(--card);border:1px solid var(--line)}
.bub.me{background:var(--rose);color:var(--ink);margin-inline-start:auto}
.sec{padding:40px 0}
.sec.alt{background:var(--bg2)}
.sec-t{text-align:center;margin-bottom:22px}
.grid3{display:grid;grid-template-columns:repeat(3,1fr);gap:16px}
.grid2{display:grid;grid-template-columns:repeat(2,1fr);gap:16px}
.card{background:var(--card);border:1px solid var(--line);border-radius:22px;padding:20px}
.card p{margin:0;color:var(--muted)}
.ico{font-size:28px;margin-bottom:6px}
.num{display:inline-flex;width:34px;height:34px;border-radius:50%;background:var(--rose);color:var(--ink);font-weight:800;align-items:center;justify-content:center;margin-bottom:8px}
.cta-card{text-align:center;display:flex;flex-direction:column;align-items:center;gap:10px;margin-bottom:20px}
.note{margin-top:16px}
.page-head{padding:36px 0 8px;text-align:center}
.wall{display:grid;grid-template-columns:repeat(auto-fill,minmax(92px,1fr));gap:10px;margin-top:18px}
.wall img{width:100%;aspect-ratio:1;object-fit:contain;background:var(--card);border:1px solid var(--line);border-radius:18px;padding:6px}
.toolbar{display:flex;gap:8px;flex-wrap:wrap;margin-bottom:16px;align-items:center}
.chip{padding:7px 16px;border-radius:999px;border:1px solid var(--line);background:var(--card);color:var(--fg);font-weight:600;cursor:pointer}
.chip.active{background:var(--rose);color:var(--ink);border-color:var(--rose)}
.search{flex:1;min-width:140px;padding:9px 16px;border-radius:999px;border:1px solid var(--line);background:var(--card);color:var(--fg);outline:none}
.gallery{display:grid;grid-template-columns:repeat(auto-fill,minmax(120px,1fr));gap:12px}
.st-card{margin:0;background:var(--card);border:1px solid var(--line);border-radius:18px;padding:8px;text-align:center}
.st-card img{width:100%;aspect-ratio:1;object-fit:contain}
.st-card figcaption{font-size:12px;color:var(--muted);margin-top:4px}
.qa{margin-bottom:10px}
.qa summary{cursor:pointer;font-weight:700}
.qa p{margin-top:8px}
.site-foot{border-top:1px solid var(--line);padding:22px 0;margin-top:20px}
.foot-in{display:flex;justify-content:space-between;gap:10px;flex-wrap:wrap;align-items:center;font-size:14px}
.foot-in img{vertical-align:middle;border-radius:50%}
.hero-shot{display:flex;justify-content:center}
.frame{width:240px;aspect-ratio:1080/2305;border:7px solid #0c0709;outline:1.5px solid var(--line);border-radius:34px;overflow:hidden;background:#0c0709;box-shadow:0 24px 60px rgba(0,0,0,.35);flex-shrink:0}
.frame img{width:100%;height:100%;object-fit:cover;display:block;transition:opacity .35s}
.shots{display:flex;gap:22px;overflow-x:auto;padding:8px 4px 18px;scroll-snap-type:x proximity;scrollbar-width:thin}
.shot{margin:0;text-align:center;flex-shrink:0;scroll-snap-align:center}
.shot .frame{width:200px;cursor:zoom-in}
.shot figcaption{margin-top:10px;font-weight:700;font-size:14px}
.lb{position:fixed;inset:0;z-index:50;background:rgba(0,0,0,.82);display:flex;align-items:center;justify-content:center;cursor:zoom-out}
.lb img{max-height:92vh;max-width:92vw;border-radius:22px}
@media(max-width:760px){.hero-in,.grid3,.grid2{grid-template-columns:1fr}.nav{order:3;flex-basis:100%}.hero{padding-top:28px}}
"""

    // NOTE: no dollar signs in this JavaScript (Kotlin raw string).
    private val JS = """
(function(){
  var root = document.documentElement;
  function store(k, v){ try { if (v === undefined) return localStorage.getItem(k); localStorage.setItem(k, v); } catch (e) {} return null; }
  var theme = store('bn_theme');
  if (!theme) { try { theme = window.matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark'; } catch (e) { theme = 'dark'; } }
  root.setAttribute('data-theme', theme);
  var lang = store('bn_lang') || root.getAttribute('lang') || 'ar';
  function applyLang(l){
    lang = l;
    root.setAttribute('lang', l);
    root.setAttribute('dir', l === 'ar' ? 'rtl' : 'ltr');
    var nodes = document.querySelectorAll('[data-ar]');
    for (var i = 0; i < nodes.length; i++) { nodes[i].textContent = nodes[i].getAttribute(l === 'ar' ? 'data-ar' : 'data-en'); }
    var lb = document.getElementById('langBtn'); if (lb) lb.textContent = l === 'ar' ? 'EN' : 'ع';
    var s = document.getElementById('stSearch'); if (s) s.placeholder = l === 'ar' ? 'ابحث…' : 'Search…';
    renderGallery(); renderWall();
  }
  var tb = document.getElementById('themeBtn');
  if (tb) tb.addEventListener('click', function(){ theme = theme === 'dark' ? 'light' : 'dark'; root.setAttribute('data-theme', theme); store('bn_theme', theme); });
  var lbtn = document.getElementById('langBtn');
  if (lbtn) lbtn.addEventListener('click', function(){ var n = lang === 'ar' ? 'en' : 'ar'; store('bn_lang', n); applyLang(n); });

  function stUrl(s){ return lang === 'ar' ? (s.u || s.ue) : (s.ue || s.u); }
  function stLabel(s){ return lang === 'ar' ? (s.l || s.le) : (s.le || s.l); }
  var filter = 'all', query = '';
  function renderWall(){
    var w = document.getElementById('wall'); if (!w) return;
    w.textContent = '';
    for (var i = 0; i < STICKERS.length && i < 16; i += 1) {
      var im = document.createElement('img'); im.loading = 'lazy'; im.alt = ''; im.src = stUrl(STICKERS[i * 7 % STICKERS.length]);
      w.appendChild(im);
    }
  }
  function renderGallery(){
    var g = document.getElementById('gallery'); if (!g) return;
    g.textContent = '';
    var q = query.toLowerCase();
    for (var i = 0; i < STICKERS.length; i++) {
      var s = STICKERS[i];
      if (filter === 'static' && s.a) continue;
      if (filter === 'anim' && !s.a) continue;
      var label = stLabel(s) || '';
      if (q && (label + ' ' + (s.l || '') + ' ' + (s.le || '')).toLowerCase().indexOf(q) < 0) continue;
      var fig = document.createElement('figure'); fig.className = 'st-card';
      var im = document.createElement('img'); im.loading = 'lazy'; im.alt = label; im.src = stUrl(s);
      var cap = document.createElement('figcaption'); cap.textContent = label;
      fig.appendChild(im); fig.appendChild(cap); g.appendChild(fig);
    }
  }
  var chips = document.querySelectorAll('.chip[data-f]');
  for (var c = 0; c < chips.length; c++) {
    chips[c].addEventListener('click', function(){
      for (var k = 0; k < chips.length; k++) chips[k].classList.remove('active');
      this.classList.add('active'); filter = this.getAttribute('data-f'); renderGallery();
    });
  }
  var se = document.getElementById('stSearch');
  if (se) se.addEventListener('input', function(){ query = se.value || ''; renderGallery(); });

  var hero = document.getElementById('heroShot');
  if (hero) {
    var seq = ['home','chat','albums','calendar','letters','memories','days'];
    var hi = 0;
    setInterval(function(){
      hi = (hi + 1) % seq.length;
      hero.style.opacity = '0';
      setTimeout(function(){ hero.src = '/site/' + seq[hi] + '.webp'; hero.style.opacity = '1'; }, 350);
    }, 3500);
  }
  var shotImgs = document.querySelectorAll('.shot img');
  for (var q = 0; q < shotImgs.length; q++) {
    shotImgs[q].addEventListener('click', function(){
      var box = document.createElement('div'); box.className = 'lb';
      var big = document.createElement('img'); big.src = this.getAttribute('data-full'); big.alt = '';
      box.appendChild(big);
      box.addEventListener('click', function(){ if (box.parentNode) box.parentNode.removeChild(box); });
      document.body.appendChild(box);
    });
  }
  applyLang(lang);
})();
"""
}
