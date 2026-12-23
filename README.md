# Purpose
Minimal android widget to show events for next 7 days.

Really just made for my own use as a hobby project

![image](./widget.png)

# Beware
See https://github.com/m4pp1/public/blob/main/BEWARE.md

# Usage
* Add the widget to your home screen
* Click it to launch an activity which you can do further configuration from

# Intent
* Simple calendar widget: show the coming week and its events in a minimal space
* On widget click choose between
  * Just open Google Calendar
  * Custom activities (week or month view)
    * For my terrible eyesight, uses larger text. Can click on events here
    * Manual refresh mechanism, is a bit faffy because google prefer to manage this (this has improved)
    * Preferences activity
      * Choose which configured calendars to use
      * ...

# Downloading APKs
* GitHub actions is building me apks on demand
* You can download these from 'Tags' (on mobile this is in the ... menu to the right of 'Code')
* There is a list of releases, click the version number of the latest
* Scroll past all the technobabble
* Click the apk at the bottom
* Android will warn it may be harmful, fair play
* Before installing it will scan it for you. Yay!

# Build your own
Needs a recursive clone for loglib (which admittedly probably shouldn't be a release build dependency)
```
git clone --recursive https://github.com/m4pp1/android_calendar
```

Beyond that, see app/build.gradle
* I deliberately try to keep the Android Studio version and min_sdk_version / compile_build_sdk_version requirements low
  to ease building (probably only min_sdk_version matters tbh)
* Keeping min_sdk_version requirements low and minimizing dependencies hopefully means it can run on as many devices
  as possible and keeps the apk size down
* Version number is embedded from version.txt, I use invcer "summary" to bump versions and create version notes.
  In the .py: I turn on debug, off checkLocalChanges and uncomment the sys.exit() to test this first
* If you want to make signed builds, keystore.properties needs data configured here
  ```
  storePassword=
  keyPassword=
  keyAlias=
  storeFile=<path to .jks>
  ```
  .github/workflows/android.yaml populates this from 'secrets'

# Implementation notes
* my original implementation is very very old
* refreshed it a bit recently to add some colour (yay, rainbows!) and fix some bugs
* daylight saving time issues: hopefully i've finally fixed these >_<
