# 🚀 Zyro Compress v1.9.1: Home Scroll, Rebuilt Simple

- Home scroll architecture rebuilt from the code up: the screen is now one plain ScrollView, no wrapper page, no hardware layer on the scrolling content, no press-scale touch listener between finger and scroll.
- Root cause found by reading every layer: Home content was only a few dozen dp taller than the viewport, so dragging hit the scroll end almost immediately with overscroll feedback disabled. That is the stuck feel.
- Home now fits fully above the floating dock on a normal phone, Batch included, nothing cut. On smaller screens or larger font sizes the same plain ScrollView scrolls freely with edge feedback.
- Every other screen untouched: shared scroll factory, dock, theme and logo unchanged.
- Full code-read report: AUDIT_v1.9.1.md.
- Version 1.9.1 (versionCode: 39), minSdk 24, targetSdk 36, signed with the original signing key.
