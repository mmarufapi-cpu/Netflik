# Navigation (tab bar only)

Only the tab bar, no app page, no music bar. No page behind it. In your own app, put the tab bar over your scrolling page and use the scroll rule below.

Files
- `navigation.html`  — standalone, plain HTML/CSS/JS. Double-click to open. Easiest thing to copy code from.
- `design-component/Pnav.dc.html` — the same screen as the Design canvas component.

## Parts
1. **Tab bar** – floating capsule, 16px from sides, 20px from bottom, 66px tall, radius 33. 4 tabs (Home, Search, Library, Settings).
2. **Collapsed state** – round 60px buttons: left = current tab icon (tap to bring the bar back), right = Search.

## Animations (all CSS transitions, no libraries)
| What | Effect | Timing |
|---|---|---|
| Active tab pill | grey pill slides to the new tab with a small overshoot (spring) | `left .42s cubic-bezier(.32,1.25,.5,1)` |
| Tab colour | icon/label fades to brick red | `color .25s` |
| Tab bar appears | rises 14px + fades in | `.32s cubic-bezier(.22,1,.36,1)` |
| Round buttons appear | scale .82 → 1 with overshoot + fade | `.42s cubic-bezier(.32,1.25,.5,1)` |
| Any button press | shrinks to 94% | `.16s ease` |
| Reduced motion | all animation off | `prefers-reduced-motion` |

## Scroll behaviour
- Scroll **down** past 40px → bar folds away and two round buttons pop in.
- Scroll **up** (any amount ≥ 8px) → everything comes back.
- Moves smaller than 8px are ignored so it doesn't flicker.
- Switching tab resets scroll to the top and shows the bar.
- Tapping the left round button also brings the bar back; right round button opens Search.

The whole scroll rule is 6 lines — see the `scroll` listener in `navigation.html`.
