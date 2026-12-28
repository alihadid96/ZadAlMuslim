@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.zad.muslim.ios

import androidx.compose.runtime.mutableStateOf
import com.zad.muslim.data.DayNotesRepo
import com.zad.muslim.data.ZadPrefs
import com.zad.muslim.prayer.NotificationPlan
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.Foundation.NSBundle
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitSecond
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSURL
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** الشاشة المطلوب فتحها من إشعار (تُمرَّر إلى الواجهة كما في أندرويد). */
internal val notificationOpen = mutableStateOf<String?>(null)

/**
 * تنبيهات iOS: إشعارات محلية مجدولة من خطة التنبيهات المشتركة (NotificationPlan) بالنصوص والقواعد نفسها.
 * يُعاد بناؤها عند فتح التطبيق وعند تغيير الإعدادات، وتغطي الأيام القادمة (حد النظام ٦٤ إشعاراً).
 * صوت الأذان: أول ٣٠ ثانية من الأذان المختار (أقصى مدة يسمح بها iOS لصوت الإشعار).
 */
object IosNotifications {
    private val center get() = UNUserNotificationCenter.currentNotificationCenter()

    fun reschedule(prefs: ZadPrefs, notes: DayNotesRepo?) {
        val plan = runCatching { NotificationPlan.build(prefs, notes) }.getOrDefault(emptyList())
        center.removeAllPendingNotificationRequests()
        val cal = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
        for (n in plan) {
            val content = UNMutableNotificationContent().apply {
                setTitle(n.title)
                setBody(n.body)
                setUserInfo(mapOf<Any?, Any?>("open" to n.open))
                setThreadIdentifier(n.id.substringBefore('_'))
                setSound(n.sound?.let { UNNotificationSound.soundNamed("$it.caf") } ?: UNNotificationSound.defaultSound)
            }
            val date = NSDate.dateWithTimeIntervalSince1970(n.at.toEpochMilli() / 1000.0)
            val comps = cal.components(
                NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay or NSCalendarUnitHour or NSCalendarUnitMinute or NSCalendarUnitSecond,
                fromDate = date,
            )
            val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(comps, repeats = false)
            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(n.id, content, trigger), withCompletionHandler = null)
        }
    }

    /** يعرض الإشعار والتطبيق مفتوح، ويفتح الشاشة المناسبة عند الضغط عليه. */
    private class Delegate : NSObject(), UNUserNotificationCenterDelegateProtocol {
        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            willPresentNotification: UNNotification,
            withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
        ) = withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound)

        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            didReceiveNotificationResponse: UNNotificationResponse,
            withCompletionHandler: () -> Unit,
        ) {
            val open = didReceiveNotificationResponse.notification.request.content.userInfo["open"] as? String
            dispatch_async(dispatch_get_main_queue()) { if (open != null) notificationOpen.value = open }
            withCompletionHandler()
        }
    }

    // مرجع قوي: خاصية delegate في النظام ضعيفة
    private val delegate by lazy { Delegate() }

    fun installDelegate() { center.delegate = delegate }

    // ---- معاينة صوت الأذان في الإعدادات
    private var player: AVAudioPlayer? = null

    fun preview(index: Int) {
        stopPreview()
        val name = if (index == -2) NotificationPlan.FAJR_FILE else NotificationPlan.VOICE_FILES.getOrElse(index) { NotificationPlan.VOICE_FILES[0] }
        val path = NSBundle.mainBundle.pathForResource(name, ofType = "caf") ?: return
        runCatching {
            AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, error = null)
            AVAudioSession.sharedInstance().setActive(true, error = null)
        }
        player = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(path), error = null).also { it.prepareToPlay(); it.play() }
    }

    fun stopPreview() { player?.stop(); player = null }
}
