# Account Snapshot

A passive RuneLite plugin that stores observed account data in per-section JSON files and produces a compact, LLM-friendly latest snapshot.

The plugin never clicks, moves, opens interfaces, or performs gameplay actions. Bank and other interface-backed data are only captured after the player opens those interfaces normally.

## Prototype scope

- Skills, quests, inventory, equipment, and bank
- Achievement Diary levels plus per-region task/status lists
- Combat Achievement overview statistics plus the complete filtered task/status list
- Per-page Collection Log slots captured from the in-game interface
- Current-player POH capabilities, portal destinations, and filled costume-room storage
- Up to three sailing boats with selection-screen details and facilities observed after boarding
- Per-account canonical section files
- Filtered `latest-snapshot.json`
- Update-and-copy and update-only sidebar actions
- Bank-close commit boundary
- Coverage reminders for planned collectors

Skills and quests are captured only with inventory/equipment writes, avoiding login-time client stalls. Diary levels are refreshed from the diary tab, while region tasks are refreshed from each region's task window. Combat Achievement tasks are accepted only when all four filters are set to `All`.

POH data is rebuilt only after a confirmed entry into the current player's own house. Empty room-space templates and the exit portal are ignored; ordinary teleport portals are represented by one `Portal` capability and a separate `Portal Destinations` section. Storage sections contain only visibly filled slots and are removed when their furniture is no longer present.

The Included data settings provide individual POH checkboxes for portals, the Portal Nexus, and each supported costume-room storage facility.

Opening the ship selection screen updates `boats.json`. Boats are matched by name, the file is capped at three entries, and a newly discovered fourth boat replaces the oldest entry. Opening a boat's details records its facilities; boarding the boat refreshes them from the Sailing side panel as a fallback.

Wise Old Man exposes only the aggregate `collections_logged` hiscores metric, not individual Collection Log slots. Detailed Collection Log data therefore comes from the in-game interface.
