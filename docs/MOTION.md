# Happy Pills motion system

Motion is feedback, orientation and continuity; it never changes dosing, stock, OCR, schedules or reminder state. All transitions are native Android property/window animations; no animation SDK, tracking or remote script is added.

Read-only design references:
- [LottieFiles Motion Design Skill](https://github.com/LottieFiles/motion-design-skill) — consistent motion personality, purpose, feedback and choreography.
- [Interaction Design](https://github.com/wshobson/agents/tree/main/plugins/ui-design/skills/interaction-design) — separate immediate action feedback from page change, loading and success.
- [Material motion for Android](https://github.com/material-components/material-components-android/blob/master/docs/theming/Motion.md) — spatial continuity and shared-axis concepts.
- [Android haptics principles](https://developer.android.com/develop/ui/views/haptics/haptics-principles) — semantic system haptics, obey device preferences.

| Interaction | Feedback |
|---|---|
| Button, icon, list item, navigation tab | Ripple plus distinct press shrink (84 ms), release (185 ms) / canceled touch restores identity |
| Tab and nested cabinet navigation | Directional translation and opacity, 285–300 ms, old content hidden from accessibility |
| Day gesture | Finger-tracking preview, threshold tick, settle/reverse and date label entrance |
| Intake receipt | Checkmark and confirmation haptic after the existing successful save, green receipt or neutral undo, 310 ms settle |
| Daily progress | Animates to committed fraction, no fake progress; exact count remains visible |
| Expand/collapse, pack reorder | Bounded bounds/fade/chevron, haptic at change and confirmation only after saved drop |
| Dialogue / scanner | Brief enter/exit scale-fade, camera sweep only while actual camera is active |
| Form/color | Short choice feedback; values and labels remain accessible |

System animator duration 0 disables the effects; gesture semantics and button actions remain. No animation triggers a medication change. The intake confirmation uses an independent completion callback and does not permit duplicate writes. The emulator test in `tests/android/MotionFeedbackInstrumentedTest.java` requires a separate target package ending in `.qamotion`; never run it on a real user database. Haptic hardware sensation is not measurable on an emulator.