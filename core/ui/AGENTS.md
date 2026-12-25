# :core:ui — AGENTS.md

Design system: theme, tokens and reusable Compose components. No feature logic.

## Scope

| File | Purpose |
|---|---|
| `theme/Color.kt` | Brand palette: the only file with color literals |
| `theme/Theme.kt` | `AppTheme(darkTheme, dynamicColor = false)`: wraps every screen and screenshot |
| `theme/Type.kt`, `theme/Dimens.kt` | Type scale, spacing tokens (`Dimens.SpaceM`, ...) |
| `component/AirportPicker.kt` | Chosen places on a small map and as chips |
| `component/PlacesScreen.kt`, `PlacesMap.kt` | Full screen to choose places: list with search, or map |
| `component/RouteEnd.kt` | "From" and "to": name, plane symbol, color |
| `map/MiniMap.kt`, `RouteMap.kt` | Small maps in cards: chosen airports, the connection of an offer |
| `map/BigMap.kt`, `MapLayers.kt` | MapLibre with OpenFreeMap ([ADR 0008](../../docs/decisions/0008-maps.md)); screenshots draw a preview |
| `map/WorldShapes.kt`, `MapFrame.kt`, `MapLevel.kt` | Built-in shapes, projection, what a tap means. Written by `scripts/world-map/build.js` |
| `theme/MapColors.kt` | Colors of sea and land |
| `component/OfferCard.kt`, `Legs.kt` | One trip like a ticket |
| `component/PriceChart.kt`, `LabelPlacer.kt` | Price over time; labels keep off the line |
| `component/StateViews.kt` | `LoadingState`, `MessageState` (empty / error with action) |

## Rules

- Features read colors from `MaterialTheme.colorScheme`, never `Color(0x...)`.
- A component used by two or more features moves here (with a screenshot in the first user's test).
- Depends on `:core:model` only. Never on `:core:network`, `:core:database` or any feature.

## Verification

```bash
./gradlew :core:ui:testDebugUnitTest
```
