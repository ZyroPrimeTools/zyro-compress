# Zyro Compress v1.11.8

versionName: 1.11.8
versionCode: 58

No-retry calibration and faster encode, researched tarteeb:

- Target budget worked backwards from size and duration,
  about 5% reserve (7% on long files), audio at most 20%
  of the budget, resolution stepped down when bits get thin.
- Preparing step: a short calibration sample with the exact
  plan settings measures this phone encoder's real rate and
  corrects the bitrate before the full encode, so the first
  full attempt lands inside the limit instead of retrying
  after 100%.
- CBR bitrate mode holds the requested rate tighter than
  default VBR. Hardware encoder first, fallback only on
  refusal.
- Progress caps at 99% while encoding; 100% only when the
  measured result is done.

Signed with the original release key. Device check pending.
