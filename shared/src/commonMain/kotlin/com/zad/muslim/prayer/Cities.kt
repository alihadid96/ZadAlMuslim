package com.zad.muslim.prayer

import kotlin.math.*

private fun toRadians(d: Double) = d * PI / 180.0
private fun toDegrees(r: Double) = r * 180.0 / PI

data class City(val name: String, val country: String, val lat: Double, val lng: Double, val tz: String, val method: String, val region: String = "")

/** مدن مختارة للاختيار اليدوي دون إنترنت (الإحداثيات تقريبية لمركز المدينة). */
object Cities {
    val all: List<City> = listOf(
        // سوريا
        City("دمشق", "سوريا", 33.5138, 36.2765, "Asia/Damascus", "mwl"),
        City("ريف دمشق – دوما", "سوريا", 33.5711, 36.4019, "Asia/Damascus", "mwl"),
        City("حلب", "سوريا", 36.2021, 37.1343, "Asia/Damascus", "mwl"),
        City("حمص", "سوريا", 34.7324, 36.7137, "Asia/Damascus", "mwl"),
        City("حماة", "سوريا", 35.1318, 36.7578, "Asia/Damascus", "mwl"),
        City("اللاذقية", "سوريا", 35.5317, 35.7915, "Asia/Damascus", "mwl"),
        City("طرطوس", "سوريا", 34.8890, 35.8866, "Asia/Damascus", "mwl"),
        City("إدلب", "سوريا", 35.9306, 36.6339, "Asia/Damascus", "mwl"),
        City("درعا", "سوريا", 32.6189, 36.1021, "Asia/Damascus", "mwl"),
        City("السويداء", "سوريا", 32.7090, 36.5695, "Asia/Damascus", "mwl"),
        City("القنيطرة", "سوريا", 33.1250, 35.8240, "Asia/Damascus", "mwl"),
        City("دير الزور", "سوريا", 35.3359, 40.1408, "Asia/Damascus", "mwl"),
        City("الرقة", "سوريا", 35.9528, 39.0079, "Asia/Damascus", "mwl"),
        City("الحسكة", "سوريا", 36.5024, 40.7477, "Asia/Damascus", "mwl"),
        City("القامشلي", "سوريا", 37.0522, 41.2311, "Asia/Damascus", "mwl"),
        // بلاد الشام والعراق
        City("بيروت", "لبنان", 33.8938, 35.5018, "Asia/Beirut", "mwl"),
        City("طرابلس (لبنان)", "لبنان", 34.4367, 35.8497, "Asia/Beirut", "mwl"),
        City("عمّان", "الأردن", 31.9539, 35.9106, "Asia/Amman", "jordan"),
        City("إربد", "الأردن", 32.5556, 35.8500, "Asia/Amman", "jordan"),
        City("القدس", "فلسطين", 31.7683, 35.2137, "Asia/Jerusalem", "mwl"),
        City("غزة", "فلسطين", 31.5017, 34.4668, "Asia/Gaza", "mwl"),
        City("نابلس", "فلسطين", 32.2211, 35.2544, "Asia/Hebron", "mwl"),
        City("بغداد", "العراق", 33.3152, 44.3661, "Asia/Baghdad", "mwl"),
        City("الموصل", "العراق", 36.3456, 43.1450, "Asia/Baghdad", "mwl"),
        City("البصرة", "العراق", 30.5085, 47.7804, "Asia/Baghdad", "mwl"),
        City("أربيل", "العراق", 36.1911, 44.0092, "Asia/Baghdad", "mwl"),
        // الجزيرة العربية
        City("مكة المكرمة", "السعودية", 21.4225, 39.8262, "Asia/Riyadh", "makkah"),
        City("المدينة المنورة", "السعودية", 24.4686, 39.6142, "Asia/Riyadh", "makkah"),
        City("الرياض", "السعودية", 24.7136, 46.6753, "Asia/Riyadh", "makkah"),
        City("جدة", "السعودية", 21.4858, 39.1925, "Asia/Riyadh", "makkah"),
        City("الدمام", "السعودية", 26.4207, 50.0888, "Asia/Riyadh", "makkah"),
        City("الكويت", "الكويت", 29.3759, 47.9774, "Asia/Kuwait", "kuwait"),
        City("الدوحة", "قطر", 25.2854, 51.5310, "Asia/Qatar", "qatar"),
        City("المنامة", "البحرين", 26.2285, 50.5860, "Asia/Bahrain", "gulf"),
        City("أبوظبي", "الإمارات", 24.4539, 54.3773, "Asia/Dubai", "dubai"),
        City("دبي", "الإمارات", 25.2048, 55.2708, "Asia/Dubai", "dubai"),
        City("مسقط", "عُمان", 23.5880, 58.3829, "Asia/Muscat", "gulf"),
        City("صنعاء", "اليمن", 15.3694, 44.1910, "Asia/Aden", "mwl"),
        City("عدن", "اليمن", 12.7855, 45.0187, "Asia/Aden", "mwl"),
        // مصر وأفريقيا
        City("القاهرة", "مصر", 30.0444, 31.2357, "Africa/Cairo", "egypt"),
        City("الإسكندرية", "مصر", 31.2001, 29.9187, "Africa/Cairo", "egypt"),
        City("الخرطوم", "السودان", 15.5007, 32.5599, "Africa/Khartoum", "egypt"),
        City("طرابلس (ليبيا)", "ليبيا", 32.8872, 13.1913, "Africa/Tripoli", "egypt"),
        City("بنغازي", "ليبيا", 32.1167, 20.0667, "Africa/Tripoli", "egypt"),
        City("تونس", "تونس", 36.8065, 10.1815, "Africa/Tunis", "tunisia"),
        City("الجزائر", "الجزائر", 36.7538, 3.0588, "Africa/Algiers", "algeria"),
        City("وهران", "الجزائر", 35.6971, -0.6308, "Africa/Algiers", "algeria"),
        City("الرباط", "المغرب", 34.0209, -6.8416, "Africa/Casablanca", "morocco"),
        City("الدار البيضاء", "المغرب", 33.5731, -7.5898, "Africa/Casablanca", "morocco"),
        City("نواكشوط", "موريتانيا", 18.0735, -15.9582, "Africa/Nouakchott", "mwl"),
        City("مقديشو", "الصومال", 2.0469, 45.3182, "Africa/Mogadishu", "mwl"),
        City("داكار", "السنغال", 14.7167, -17.4677, "Africa/Dakar", "mwl"),
        City("لاغوس", "نيجيريا", 6.5244, 3.3792, "Africa/Lagos", "mwl"),
        // تركيا وآسيا
        City("إسطنبول", "تركيا", 41.0082, 28.9784, "Europe/Istanbul", "turkey"),
        City("أنقرة", "تركيا", 39.9334, 32.8597, "Europe/Istanbul", "turkey"),
        City("غازي عنتاب", "تركيا", 37.0662, 37.3833, "Europe/Istanbul", "turkey"),
        City("أورفا", "تركيا", 37.1591, 38.7969, "Europe/Istanbul", "turkey"),
        City("مرسين", "تركيا", 36.8121, 34.6415, "Europe/Istanbul", "turkey"),
        City("طهران", "إيران", 35.6892, 51.3890, "Asia/Tehran", "mwl"),
        City("كابل", "أفغانستان", 34.5553, 69.2075, "Asia/Kabul", "karachi"),
        City("كراتشي", "باكستان", 24.8607, 67.0011, "Asia/Karachi", "karachi"),
        City("إسلام آباد", "باكستان", 33.6844, 73.0479, "Asia/Karachi", "karachi"),
        City("لاهور", "باكستان", 31.5204, 74.3587, "Asia/Karachi", "karachi"),
        City("دلهي", "الهند", 28.6139, 77.2090, "Asia/Kolkata", "karachi"),
        City("دكا", "بنغلاديش", 23.8103, 90.4125, "Asia/Dhaka", "karachi"),
        City("كوالالمبور", "ماليزيا", 3.1390, 101.6869, "Asia/Kuala_Lumpur", "jakim"),
        City("جاكرتا", "إندونيسيا", -6.2088, 106.8456, "Asia/Jakarta", "singapore"),
        City("سنغافورة", "سنغافورة", 1.3521, 103.8198, "Asia/Singapore", "singapore"),
        City("طشقند", "أوزبكستان", 41.2995, 69.2401, "Asia/Tashkent", "mwl"),
        City("باكو", "أذربيجان", 40.4093, 49.8671, "Asia/Baku", "mwl"),
        // هولندا – حسب المقاطعات
        City("أمستردام", "هولندا", 52.3676, 4.9041, "Europe/Amsterdam", "mwl", "شمال هولندا (Noord-Holland)"),
        City("هارلم", "هولندا", 52.3874, 4.6462, "Europe/Amsterdam", "mwl", "شمال هولندا (Noord-Holland)"),
        City("زاندام", "هولندا", 52.4420, 4.8292, "Europe/Amsterdam", "mwl", "شمال هولندا (Noord-Holland)"),
        City("ألكمار", "هولندا", 52.6324, 4.7534, "Europe/Amsterdam", "mwl", "شمال هولندا (Noord-Holland)"),
        City("هيلفرسوم", "هولندا", 52.2292, 5.1669, "Europe/Amsterdam", "mwl", "شمال هولندا (Noord-Holland)"),
        City("لاهاي", "هولندا", 52.0705, 4.3007, "Europe/Amsterdam", "mwl", "جنوب هولندا (Zuid-Holland)"),
        City("روتردام", "هولندا", 51.9244, 4.4777, "Europe/Amsterdam", "mwl", "جنوب هولندا (Zuid-Holland)"),
        City("لايدن", "هولندا", 52.1601, 4.4970, "Europe/Amsterdam", "mwl", "جنوب هولندا (Zuid-Holland)"),
        City("دوردريخت", "هولندا", 51.8133, 4.6901, "Europe/Amsterdam", "mwl", "جنوب هولندا (Zuid-Holland)"),
        City("دلفت", "هولندا", 52.0116, 4.3571, "Europe/Amsterdam", "mwl", "جنوب هولندا (Zuid-Holland)"),
        City("أوتريخت", "هولندا", 52.0907, 5.1214, "Europe/Amsterdam", "mwl", "أوتريخت (Utrecht)"),
        City("أمرسفورت", "هولندا", 52.1561, 5.3878, "Europe/Amsterdam", "mwl", "أوتريخت (Utrecht)"),
        City("دن بوش ('s-Hertogenbosch)", "هولندا", 51.6978, 5.3037, "Europe/Amsterdam", "mwl", "شمال برابانت (Noord-Brabant)"),
        City("آيندهوفن", "هولندا", 51.4416, 5.4697, "Europe/Amsterdam", "mwl", "شمال برابانت (Noord-Brabant)"),
        City("تيلبورخ", "هولندا", 51.5555, 5.0913, "Europe/Amsterdam", "mwl", "شمال برابانت (Noord-Brabant)"),
        City("بريدا", "هولندا", 51.5719, 4.7683, "Europe/Amsterdam", "mwl", "شمال برابانت (Noord-Brabant)"),
        City("أرنهيم", "هولندا", 51.9851, 5.8987, "Europe/Amsterdam", "mwl", "خيلدرلاند (Gelderland)"),
        City("نايميخن", "هولندا", 51.8126, 5.8372, "Europe/Amsterdam", "mwl", "خيلدرلاند (Gelderland)"),
        City("أبلدورن", "هولندا", 52.2112, 5.9699, "Europe/Amsterdam", "mwl", "خيلدرلاند (Gelderland)"),
        City("إيده", "هولندا", 52.0402, 5.6649, "Europe/Amsterdam", "mwl", "خيلدرلاند (Gelderland)"),
        City("زفوله", "هولندا", 52.5168, 6.0830, "Europe/Amsterdam", "mwl", "أوفرآيسل (Overijssel)"),
        City("إنسخيده", "هولندا", 52.2215, 6.8937, "Europe/Amsterdam", "mwl", "أوفرآيسل (Overijssel)"),
        City("ديفنتر", "هولندا", 52.2551, 6.1639, "Europe/Amsterdam", "mwl", "أوفرآيسل (Overijssel)"),
        City("ماستريخت", "هولندا", 50.8514, 5.6910, "Europe/Amsterdam", "mwl", "ليمبورخ (Limburg)"),
        City("فينلو", "هولندا", 51.3704, 6.1724, "Europe/Amsterdam", "mwl", "ليمبورخ (Limburg)"),
        City("هيرلن", "هولندا", 50.8882, 5.9795, "Europe/Amsterdam", "mwl", "ليمبورخ (Limburg)"),
        City("خرونينغن", "هولندا", 53.2194, 6.5665, "Europe/Amsterdam", "mwl", "خرونينغن (Groningen)"),
        City("ليواردن", "هولندا", 53.2012, 5.7999, "Europe/Amsterdam", "mwl", "فريزلاند (Friesland)"),
        City("آسن", "هولندا", 52.9925, 6.5649, "Europe/Amsterdam", "mwl", "درينته (Drenthe)"),
        City("إمن", "هولندا", 52.7792, 6.9069, "Europe/Amsterdam", "mwl", "درينته (Drenthe)"),
        City("ليليستاد", "هولندا", 52.5185, 5.4714, "Europe/Amsterdam", "mwl", "فليفولاند (Flevoland)"),
        City("ألميره", "هولندا", 52.3508, 5.2647, "Europe/Amsterdam", "mwl", "فليفولاند (Flevoland)"),
        City("ميدلبورخ", "هولندا", 51.4988, 3.6136, "Europe/Amsterdam", "mwl", "زيلاند (Zeeland)"),
        City("فليسينغن", "هولندا", 51.4425, 3.5734, "Europe/Amsterdam", "mwl", "زيلاند (Zeeland)"),
        // ألمانيا – حسب الولايات
        City("شتوتغارت", "ألمانيا", 48.7758, 9.1829, "Europe/Berlin", "mwl", "بادن-فورتمبيرغ (Baden-Württemberg)"),
        City("مانهايم", "ألمانيا", 49.4875, 8.4660, "Europe/Berlin", "mwl", "بادن-فورتمبيرغ (Baden-Württemberg)"),
        City("كارلسروه", "ألمانيا", 49.0069, 8.4037, "Europe/Berlin", "mwl", "بادن-فورتمبيرغ (Baden-Württemberg)"),
        City("فرايبورغ", "ألمانيا", 47.9990, 7.8421, "Europe/Berlin", "mwl", "بادن-فورتمبيرغ (Baden-Württemberg)"),
        City("هايدلبرغ", "ألمانيا", 49.3988, 8.6724, "Europe/Berlin", "mwl", "بادن-فورتمبيرغ (Baden-Württemberg)"),
        City("أولم", "ألمانيا", 48.4011, 9.9876, "Europe/Berlin", "mwl", "بادن-فورتمبيرغ (Baden-Württemberg)"),
        City("ميونخ", "ألمانيا", 48.1351, 11.5820, "Europe/Berlin", "mwl", "بافاريا (Bayern)"),
        City("نورنبيرغ", "ألمانيا", 49.4521, 11.0767, "Europe/Berlin", "mwl", "بافاريا (Bayern)"),
        City("أوغسبورغ", "ألمانيا", 48.3705, 10.8978, "Europe/Berlin", "mwl", "بافاريا (Bayern)"),
        City("ريغنسبورغ", "ألمانيا", 49.0134, 12.1016, "Europe/Berlin", "mwl", "بافاريا (Bayern)"),
        City("فورتسبورغ", "ألمانيا", 49.7913, 9.9534, "Europe/Berlin", "mwl", "بافاريا (Bayern)"),
        City("برلين", "ألمانيا", 52.5200, 13.4050, "Europe/Berlin", "mwl", "برلين (Berlin)"),
        City("بوتسدام", "ألمانيا", 52.3906, 13.0645, "Europe/Berlin", "mwl", "براندنبورغ (Brandenburg)"),
        City("كوتبوس", "ألمانيا", 51.7563, 14.3329, "Europe/Berlin", "mwl", "براندنبورغ (Brandenburg)"),
        City("بريمن", "ألمانيا", 53.0793, 8.8017, "Europe/Berlin", "mwl", "بريمن (Bremen)"),
        City("بريمرهافن", "ألمانيا", 53.5396, 8.5809, "Europe/Berlin", "mwl", "بريمن (Bremen)"),
        City("هامبورغ", "ألمانيا", 53.5511, 9.9937, "Europe/Berlin", "mwl", "هامبورغ (Hamburg)"),
        City("فيسبادن", "ألمانيا", 50.0782, 8.2398, "Europe/Berlin", "mwl", "هسن (Hessen)"),
        City("فرانكفورت", "ألمانيا", 50.1109, 8.6821, "Europe/Berlin", "mwl", "هسن (Hessen)"),
        City("كاسل", "ألمانيا", 51.3127, 9.4797, "Europe/Berlin", "mwl", "هسن (Hessen)"),
        City("دارمشتات", "ألمانيا", 49.8728, 8.6512, "Europe/Berlin", "mwl", "هسن (Hessen)"),
        City("أوفنباخ", "ألمانيا", 50.0956, 8.7761, "Europe/Berlin", "mwl", "هسن (Hessen)"),
        City("شفيرين", "ألمانيا", 53.6355, 11.4012, "Europe/Berlin", "mwl", "مكلنبورغ-فوربومرن (Mecklenburg-Vorpommern)"),
        City("روستوك", "ألمانيا", 54.0924, 12.0991, "Europe/Berlin", "mwl", "مكلنبورغ-فوربومرن (Mecklenburg-Vorpommern)"),
        City("هانوفر", "ألمانيا", 52.3759, 9.7320, "Europe/Berlin", "mwl", "ساكسونيا السفلى (Niedersachsen)"),
        City("براونشفايغ", "ألمانيا", 52.2689, 10.5268, "Europe/Berlin", "mwl", "ساكسونيا السفلى (Niedersachsen)"),
        City("أوسنابروك", "ألمانيا", 52.2799, 8.0472, "Europe/Berlin", "mwl", "ساكسونيا السفلى (Niedersachsen)"),
        City("أولدنبورغ", "ألمانيا", 53.1435, 8.2146, "Europe/Berlin", "mwl", "ساكسونيا السفلى (Niedersachsen)"),
        City("غوتنغن", "ألمانيا", 51.5413, 9.9158, "Europe/Berlin", "mwl", "ساكسونيا السفلى (Niedersachsen)"),
        City("دوسلدورف", "ألمانيا", 51.2277, 6.7735, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("كولونيا", "ألمانيا", 50.9375, 6.9603, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("دورتموند", "ألمانيا", 51.5136, 7.4653, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("إيسن", "ألمانيا", 51.4556, 7.0116, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("دويسبورغ", "ألمانيا", 51.4344, 6.7623, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("بوخوم", "ألمانيا", 51.4818, 7.2162, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("فوبرتال", "ألمانيا", 51.2562, 7.1508, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("بيليفيلد", "ألمانيا", 52.0302, 8.5325, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("بون", "ألمانيا", 50.7374, 7.0982, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("مونستر", "ألمانيا", 51.9607, 7.6261, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("آخن", "ألمانيا", 50.7753, 6.0839, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("غيلزنكيرشن", "ألمانيا", 51.5177, 7.0857, "Europe/Berlin", "mwl", "شمال الراين-وستفاليا (Nordrhein-Westfalen)"),
        City("ماينتس", "ألمانيا", 49.9929, 8.2473, "Europe/Berlin", "mwl", "راينلاند-بفالز (Rheinland-Pfalz)"),
        City("لودفيغسهافن", "ألمانيا", 49.4774, 8.4452, "Europe/Berlin", "mwl", "راينلاند-بفالز (Rheinland-Pfalz)"),
        City("كوبلنز", "ألمانيا", 50.3569, 7.5890, "Europe/Berlin", "mwl", "راينلاند-بفالز (Rheinland-Pfalz)"),
        City("ترير", "ألمانيا", 49.7490, 6.6371, "Europe/Berlin", "mwl", "راينلاند-بفالز (Rheinland-Pfalz)"),
        City("كايزرسلاوترن", "ألمانيا", 49.4401, 7.7491, "Europe/Berlin", "mwl", "راينلاند-بفالز (Rheinland-Pfalz)"),
        City("زاربروكن", "ألمانيا", 49.2402, 6.9969, "Europe/Berlin", "mwl", "زارلاند (Saarland)"),
        City("دريسدن", "ألمانيا", 51.0504, 13.7373, "Europe/Berlin", "mwl", "ساكسونيا (Sachsen)"),
        City("لايبزيغ", "ألمانيا", 51.3397, 12.3731, "Europe/Berlin", "mwl", "ساكسونيا (Sachsen)"),
        City("كيمنتس", "ألمانيا", 50.8278, 12.9214, "Europe/Berlin", "mwl", "ساكسونيا (Sachsen)"),
        City("ماغدبورغ", "ألمانيا", 52.1205, 11.6276, "Europe/Berlin", "mwl", "ساكسونيا-أنهالت (Sachsen-Anhalt)"),
        City("هاله", "ألمانيا", 51.4970, 11.9688, "Europe/Berlin", "mwl", "ساكسونيا-أنهالت (Sachsen-Anhalt)"),
        City("كيل", "ألمانيا", 54.3233, 10.1228, "Europe/Berlin", "mwl", "شليسفيغ-هولشتاين (Schleswig-Holstein)"),
        City("لوبيك", "ألمانيا", 53.8655, 10.6866, "Europe/Berlin", "mwl", "شليسفيغ-هولشتاين (Schleswig-Holstein)"),
        City("فلنسبورغ", "ألمانيا", 54.7937, 9.4469, "Europe/Berlin", "mwl", "شليسفيغ-هولشتاين (Schleswig-Holstein)"),
        City("إرفورت", "ألمانيا", 50.9848, 11.0299, "Europe/Berlin", "mwl", "تورينغن (Thüringen)"),
        City("ينا", "ألمانيا", 50.9271, 11.5892, "Europe/Berlin", "mwl", "تورينغن (Thüringen)"),
        // أوروبا والأمريكتين
        City("فيينا", "النمسا", 48.2082, 16.3738, "Europe/Vienna", "mwl"),
        City("بروكسل", "بلجيكا", 50.8503, 4.3517, "Europe/Brussels", "mwl"),
        City("باريس", "فرنسا", 48.8566, 2.3522, "Europe/Paris", "france"),
        City("لندن", "بريطانيا", 51.5074, -0.1278, "Europe/London", "mwl"),
        City("ستوكهولم", "السويد", 59.3293, 18.0686, "Europe/Stockholm", "mwl"),
        City("أوسلو", "النرويج", 59.9139, 10.7522, "Europe/Oslo", "mwl"),
        City("كوبنهاغن", "الدنمارك", 55.6761, 12.5683, "Europe/Copenhagen", "mwl"),
        City("مدريد", "إسبانيا", 40.4168, -3.7038, "Europe/Madrid", "mwl"),
        City("روما", "إيطاليا", 41.9028, 12.4964, "Europe/Rome", "mwl"),
        City("أثينا", "اليونان", 37.9838, 23.7275, "Europe/Athens", "mwl"),
        City("موسكو", "روسيا", 55.7558, 37.6173, "Europe/Moscow", "russia"),
        City("قازان", "روسيا", 55.7887, 49.1221, "Europe/Moscow", "russia"),
        City("نيويورك", "الولايات المتحدة", 40.7128, -74.0060, "America/New_York", "isna"),
        City("شيكاغو", "الولايات المتحدة", 41.8781, -87.6298, "America/Chicago", "isna"),
        City("هيوستن", "الولايات المتحدة", 29.7604, -95.3698, "America/Chicago", "isna"),
        City("لوس أنجلوس", "الولايات المتحدة", 34.0522, -118.2437, "America/Los_Angeles", "isna"),
        City("تورونتو", "كندا", 43.6532, -79.3832, "America/Toronto", "isna"),
        City("مونتريال", "كندا", 45.5017, -73.5673, "America/Toronto", "isna"),
        City("ساو باولو", "البرازيل", -23.5505, -46.6333, "America/Sao_Paulo", "mwl"),
        City("سيدني", "أستراليا", -33.8688, 151.2093, "Australia/Sydney", "mwl"),
        City("ملبورن", "أستراليا", -37.8136, 144.9631, "Australia/Melbourne", "mwl"),
    )

    fun nearest(lat: Double, lng: Double): City = all.minBy { distanceKm(lat, lng, it.lat, it.lng) }

    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = toRadians(lat2 - lat1); val dLng = toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) + cos(toRadians(lat1)) * cos(toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
}

object Qibla {
    const val KAABA_LAT = 21.422487
    const val KAABA_LNG = 39.826206

    /** اتجاه القبلة بالدرجات من الشمال الجغرافي (مسار الدائرة العظمى). */
    fun bearing(lat: Double, lng: Double): Double {
        val p1 = toRadians(lat); val p2 = toRadians(KAABA_LAT)
        val dl = toRadians(KAABA_LNG - lng)
        val y = sin(dl)
        val x = cos(p1) * tan(p2) - sin(p1) * cos(dl)
        return (toDegrees(atan2(y, x)) + 360) % 360
    }

    fun distanceKm(lat: Double, lng: Double) = Cities.distanceKm(lat, lng, KAABA_LAT, KAABA_LNG)
}
