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
* simple calendar widget: show the coming week and its events in a minimal space
* on widget click choose between
  * just open to google calendar
  * custom activity
    * for my terrible eyesight, shows the week in larger text. can click on events here
    * manual refresh mechanism, is a bit faffy because google prefer to manage this
    * preferences activity
      * choose which configured calendars to use
      * ...

# Clone
Needs a recursive clone for loglib (which admittedly probably shouldn't be a release build dependency)
```
git clone --recursive https://github.com/m4pp1/android_calendar
```

# Implementation notes
* my original implementation is very very old
* refreshed it a bit recently to add some colour (yay, rainbows!) and fix some bugs
* daylight saving time issues: hopefully i've finally fixed these >_<
