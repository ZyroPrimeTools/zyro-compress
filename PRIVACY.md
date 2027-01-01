# Zyro Compress Privacy Policy

Last updated: 1 January 2027

Hosted copy: https://github.com/ZyroPrimeTools/zyro-compress/blob/main/PRIVACY.md

Your videos never leave this phone. Zyro Compress works on-device,
and this page explains exactly what the app does with data.

## What is processed on your phone

Every video, audio file and photo you compress, trim, resize,
convert or turn into a GIF is processed on this phone, normally with the Android hardware
encoder, with a software fallback on some phones.
Thumbnails, sizes and the PASS measurement are also calculated here.

## What is never uploaded

Your videos, photos, audio, filenames and history are never uploaded
anywhere. There is no account, no login, no analytics, no tracking
and no watermark. The only thing ever sent is the anonymous crash
report described below, and you can turn it off.

## Internet use

Internet permission is used for two things only: checking and
downloading app updates from the GitHub repository
ZyroPrimeTools/zyro-compress, and sending automatic crash reports
described below. The check runs when the app opens
and about every 15 minutes in the background; GitHub sees your IP
address and the app name, nothing about your videos. Every tool
works fully offline. An update downloads only after you tap
Download, and its package, size and signature are verified
before install; the file hash is also checked when the update
feed provides one.

## Crash reports

If the app crashes or a tool fails, a technical report is saved on
this phone and sent automatically the next time the app opens or
internet is available, so the problem can be found and fixed. The
report contains only the tool and screen in use, the last actions in
the app, the error type and where in the code it happened, the app
version, your phone model and Android version, and the time. It
never contains your videos, photos, audio, file names, or anything
that identifies you. Reports go to a private developer page that
only the developer can see. You can turn this off any time with the
Crash reports switch in Settings, Privacy Policy; the app works
exactly the same either way.

## Permissions, and why

- Video, audio and photo access is asked so the Files manager,
  players and tools can list and open your media on this phone.
  Smart Scan uses video access to find large videos. Android may
  also let you allow only selected media.
- Modify system settings is asked only if you set a ringtone,
  notification or alarm tone, so the chosen tone can be applied.
- Notification permission is asked when an update download or a
  compression job starts, to show progress and Cancel.
- On Android 7-9 only, storage write permission is asked so
  finished videos can be saved to the public Movies, DCIM or
  Download folder. Newer Android needs no such permission.
- Install permission is used only to install an update you approved.

## Where your data lives

Settings, presets and compression history stay in the app storage on
this phone. Queued and failed jobs also stay there, with the video
name and its on-device address, so the queue survives the app
closing. Nothing about them leaves the phone. Finished videos are saved to the gallery folder you
choose in Settings. Your original files are never modified.

## Deleting your data

delete finished files
from Files or your gallery, reset settings in About, or uninstall
the app to remove its settings and history completely.

## Ads and Premium

This version has no ads and no ads SDK, so no ad company receives
any data. Premium is not live yet and nothing can be purchased. If
that ever changes, this policy will say so clearly before it happens.

## Children and third parties

The app is a general video tool and does not collect personal data
from anyone, including children. The only third parties the app
talks to are GitHub, for the update check and the private crash
reports, and the Cloudflare relay that forwards those reports,
as described above.

## Changes to this policy

If a future version changes any of this, the change will be written
here and in the release notes before you install that version.

Developer: Zayed Ali
