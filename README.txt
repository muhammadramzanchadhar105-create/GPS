FAKE LOCATION (v2) - Build karne ka tareeqa
===========================================
1. Android Studio (Koala ya naya) me  File > Open  se yeh FakeLocation folder kholein.
2. Gradle sync hone den, phir  Build > Build APK(s)  (ya Run).
   APK: app/build/outputs/apk/debug/app-debug.apk
   (applicationId wahi hai: com.example.mocklocation, purani app ke upar update ho jayegi)

ONE-TIME SETUP (7 tap khatam karne ke liye)
-------------------------------------------
Phone ko USB se jorein (USB debugging on), phir PC par:

  adb shell pm grant com.example.mocklocation android.permission.WRITE_SECURE_SETTINGS
  adb shell appops set com.example.mocklocation android:mock_location allow

Is ke baad app me:
  - "Developer Mode" switch = About phone me 7 tap ka kaam (on/off)
  - "Mock Location App" switch = Developer options me app select karna
  - "Start Mock Location" switch = lat/long push karna shuru/band
Root wale phone par app yeh commands khud chala leti hai (switch dabane par).
Bina adb/root ke app seedha Developer options screen khol deti hai.
