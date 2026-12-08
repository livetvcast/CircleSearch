# CircleSearch

নিজের ফোনের স্ক্রিনের যেকোনো অংশ আঙুল দিয়ে সিলেক্ট করে সরাসরি Google Lens-এ সার্চ করার ছোট্ট Android app।
Target device: **Vivo Y03t, Android 14, no root.**

## কীভাবে কাজ করে

1. কোনো floating bubble বা persistent overlay button নেই।
2. Trigger: Android **Accessibility button** অথবা **Volume Up + Volume Down একসাথে** চাপলে।
3. Screenshot নেওয়া হয় **MediaProjection** দিয়ে, প্রতিবার তোমার permission নিয়ে (Android 14-এর নিয়ম অনুযায়ী `mediaProjection` foreground service ব্যবহার করা হয়েছে)।
4. আঙুল দিয়ে circle বা rectangle সিলেক্ট করা যায়, কোণা টেনে adjust করা যায়, ভেতরে ধরে move করা যায়।
5. শুধু crop করা অংশটাই Google Lens-এ খোলে। Lens না পেলে Android share sheet আসে।

## Privacy

- No account, no analytics, no ads, no server.
- App-এ **INTERNET permission নেই** — চাইলে AndroidManifest.xml-এ নিজে যাচাই করে দেখতে পারো।
- Full screenshot কখনো gallery-তে সেভ হয় না; শুধু app-এর private cache-এ থাকে।
- Temporary image ব্যবহারের পর delete হয়, আর app পরের বার চালু হলেও আগের সব temp file delete হয়ে যায়।
- Accessibility service screen-এর text পড়তে পারে না (`canRetrieveWindowContent=false`)।

## APK বানানো (কম্পিউটার লাগবে না — GitHub Actions)

**YOUR ACTION:**
1. GitHub-এ এই project-এর সব file upload করো (repo নাম: `CircleSearch`)।
2. Repo-র **Actions** tab-এ যাও → "Build APK" workflow চলতে দেখবে (push করলেই নিজে থেকে চলে; না চললে workflow সিলেক্ট করে **Run workflow** চাপো)।
3. Build শেষ হলে (সবুজ ✓) ওই run-টা খোলো → নিচে **Artifacts** → **CircleSearch-debug-apk** download করো।
4. ZIP ফাইলটা খুললেই ভেতরে `app-debug.apk` পাবে।

## ফোনে Install

**YOUR ACTION:**
1. `app-debug.apk` ফোনে নাও, তারপর ফাইলটায় tap করো।
2. "Install unknown apps" permission চাইলে যে app দিয়ে খুলছো (Files/Chrome) সেটাকে allow করো।
3. Install শেষ হলে CircleSearch খোলো।

## Vivo (Funtouch OS) সেটিংস — এগুলো না করলে shortcut মাঝে মাঝে কাজ বন্ধ করে দিতে পারে

**YOUR ACTION:**
1. **Autostart:** Settings → Apps → App management → CircleSearch → অথবা iManager → App manager → Autostart manager → CircleSearch **ON** করো।
2. **Battery:** Settings → Battery → Background power consumption management → CircleSearch → **Don't restrict** (অথবা "High background power usage" allow)।
3. **Recents-এ lock:** Recent apps খুলে CircleSearch কার্ডটা নিচে টেনে ধরে lock icon-এ tap করো, যাতে "clear all" দিলেও service মরে না যায়।
4. **Accessibility ON:** Settings → Shortcuts & accessibility → Accessibility → Installed services → CircleSearch → ON।
5. **Shortcut বসানো:** ওই একই Accessibility পেজে "Accessibility button" / "Accessibility shortcut" অপশনে CircleSearch সিলেক্ট করো। Navigation gesture mode-এ থাকলে accessibility button floating আসতে পারে অথবা দুই আঙুলের swipe লাগতে পারে — সেক্ষেত্রে Volume Up + Down shortcut-টাই সবচেয়ে নির্ভরযোগ্য।

## সৎ সীমাবদ্ধতা (Android 14-এর নিয়ম)

- MediaProjection permission dialog **প্রতিবার** আসবে — root ছাড়া এটা বন্ধ করার কোনো বৈধ উপায় নেই।
- Screenshot-এ ওই মুহূর্তে স্ক্রিনে যা ছিল সবই থাকে; crop করার আগ পর্যন্ত full screenshot শুধু app-এর private cache-এ থাকে, তারপর delete হয়ে যায়।
- Google Lens খুলতে ফোনে Google app থাকতে হবে; না থাকলে share sheet আসবে (সেখান থেকেও Lens বা অন্য app বেছে নেওয়া যায়)।
- Debug APK দিয়ে build হয় — নিজের ব্যবহারের জন্য যথেষ্ট; Play Store-এ দেওয়ার জন্য নয়।

## Troubleshooting

| সমস্যা | সমাধান |
|---|---|
| Shortcut কাজ করছে না | উপরের Vivo battery/autostart সেটিংস দাও; Accessibility service OFF হয়ে গেলে আবার ON করো |
| Permission dialog আসে না | App settings থেকে CircleSearch-এর সব permission ঠিক আছে কিনা দেখো; app একবার খুলে "Test capture now" চেষ্টা করো |
| Lens খোলে না, share sheet আসে | এটাই fallback behavior; Google app install/update করলে Lens সরাসরি খুলবে |
| Build fail (Actions-এ লাল ✗) | Actions run-এর log-এর screenshot পাঠিয়ে দাও, কারণ খুঁজে fix করা হবে |
