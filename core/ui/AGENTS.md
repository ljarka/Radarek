# :core:ui — AGENTS.md

Design system: theme, tokens and reusable Compose components. No feature logic.

## Scope

| File | Purpose |
|---|---|
| `theme/Color.kt` | Brand palette: the only file with color literals |
| `theme/Theme.kt` | `AppTheme(darkTheme, dynamicColor = false)`: wraps every screen and screenshot |
| `theme/Type.kt`, `theme/Dimens.kt` | Type scale, spacing tokens (`Dimens.SpaceM`, ...) |
| `component/Surfaces.kt` | `SoftCard`, `PageTopBar`, glass buttons on maps, `DateTile` |
| `component/Bars.kt` | `PillTabs`, `FloatingTabBar`, `LocalBottomBarSpace` (what the bar covers: add it to bottom padding) |
| `component/SectionHeader.kt` | Title, bell and tabs of a whole section (flights, stays) |
| `component/OfferRow.kt` | One trip in a list, `sourcesText()` with the age of cached prices |
| `component/AirportPicker.kt` | Chosen places as a map card |
| `component/PlacesScreen.kt`, `PlacesMap.kt` | Full screen to choose places: list with search, or map |
| `component/RouteEnd.kt` | "From" and "to": name, plane symbol, color |
| `map/MiniMap.kt`, `RouteMap.kt` | Small maps: chosen airports, `ConnectionsMap` with lines and price pins |
| `map/BigMap.kt`, `MapLayers.kt` | MapLibre with OpenFreeMap ([ADR 0008](../../docs/decisions/0008-maps.md)); screenshots draw a preview |
| `map/WorldShapes.kt`, `MapFrame.kt`, `MapLevel.kt` | Built-in shapes, projection, what a tap means. Written by `scripts/world-map/build.js` |
| `map/MapCluster.kt` | Airports drawn as one bubble from far away |
| `component/SteadySliders.kt` | Sliders that do not fight with scrolling; do not use the plain ones of Material |
| `component/WeatherPill.kt` | Typical weather on a map card |
| `map/StayAreas.kt`, `PolandMap.kt` | Regions and cities of Poland to stay in (`res/raw/stay_areas.json`, same file as on the server), works offline |
| `map/StaysMap.kt` | MapLibre with prices of places; screenshots draw a preview |
| `map/Border.kt` | Lines around what one tap chooses, and around what is chosen |
| `theme/MapColors.kt` | Colors of sea and land |
| `component/OfferCard.kt`, `Legs.kt` | One trip like a ticket |
| `component/PriceChart.kt`, `LabelPlacer.kt` | Price over time; labels keep off the line |
| `component/ConnectionViews.kt` | `ConnectionCard` (nothing to show), `ConnectionNotice` (over earlier results), `OfflineStrip`, `LocalOnline` |
| `component/StateViews.kt` | `LoadingState`, `MessageState` (empty / error with action) |

## Rules

- Features read colors from `MaterialTheme.colorScheme`, never `Color(0x...)`.
- A broken connection uses `ConnectionViews.kt`; plain text and `MessageState` are for empty answers.
- A component used by two or more features moves here (with a screenshot in the first user's test).
- Depends on `:core:model` only. Never on `:core:network`, `:core:database` or any feature.

## Verification

```bash
./gradlew :core:ui:testDebugUnitTest
```
