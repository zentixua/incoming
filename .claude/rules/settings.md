---
paths:
  - "mod/src/main/java/ua/zentix/incoming/IncomingConfig.java"
  - "mod/src/main/java/ua/zentix/incoming/*ConfigMigration.java"
  - "mod/src/main/java/ua/zentix/incoming/{Preset,Atmosphere,Aftermath}.java"
  - "mod/src/main/java/ua/zentix/incoming/client/screen/IncomingConfigScreen.java"
  - "mod/src/main/java/ua/zentix/incoming/client/screen/SettingsScreen.java"
  - "mod/src/main/java/ua/zentix/incoming/strike/FlightScale.java"
  - "mod/src/main/java/ua/zentix/incoming/command/RuleCommand.java"
  - "docs/guide/settings.md"
  - "docs/guide/ru/settings.md"
---

# Settings and map scale

- **Four kinds of settings** (AGENTS.md "Settings"): world rules (phenomena, permissions,
  salvos, flight time, real-product choices such as nuclear yield and burst height); map time/distance scale;
  performance (one work budget per tick, quality); convenience. Laws compute crater size, destruction, kill
  probability, penetration, audibility, smoke amount and lifetime. Signs of an excess setting: named after a
  consequence ("blast power ×", "kill probability", "radar range") or a multiplier without physical meaning.
- **Speed** `scale_preset`: `GAME` default (flight 0, wave 0.6), `REAL` real life, `CUSTOM` uses `flight_speed`,
  `nuclear.wave_speed` and `nuclear.effects_scale` as set. Block = meter, so everything at the target (charge,
  fragments, crater, penetration, damage) stays real under every setting.
- **Approach speed is a game property, not the product's:** two spec numbers per weapon (game `WeaponSpec.Airframe`,
  real sourced `Article.Envelope`) and one world `scale.flight_speed` (`strike/FlightScale`). Real-speed fast weapons
  would cross the render range (a few hundred blocks) in fractions of a second. Never derive game speed from render
  distance: each player's differs, server flight is shared.
- **Screens:** `SettingsScreen` (four tabs, at most 14 controls each so that they fit 320×240) holds what players change;
  `IncomingConfigScreen` behind «All settings» holds everything. A new setting goes into the first only if a player would look for it.
- **Four presets, four questions:** Style (`atmosphere`, how I see it), Quality (`effects_quality`, what my machine can do), Speed (`scale_preset`, how fast all flies), Aftermath
  (`world.aftermath`, what a strike leaves). The first value is the default and the best; one choice changes what does not suit, never fifteen switches.
  - One preset answers one question. Mine is apart from the world's: my choice never changes another player's game.
  - The truth is in every style; CINEMA only adds, and only where life is empty from where the player stands.
  - The difference is seen at the first blast, else it is no preset. No single preset over everything.
  - Any detail can be changed, and the preset becomes CUSTOM by itself.
- **How:** `Preset` writes a row into settings that exist, so code reads the settings, never the preset (`CLIENT.flash.get()`); its value is a name that follows them, in the
  screens, by `/incoming rule` and in the file (`isCorrect`, `complete`, `name` in the migrations). A new governed setting: a line `.over(…)` with its row. A row changed
  after a release makes players of that preset CUSTOM: move them in the migration. Only Speed reads its numbers under CUSTOM alone (`lenient`): old files hold numbers that never counted.
  Its names on screen live in the lang files only (`IncomingConfig.shown`), one word for a choice on every button and in its tooltip (`LangTest`); a tooltip of the tabs keeps to
  about 350 characters, or it leaves a 320×240 screen: the rest is the guide's.
- No time setting (`docs/design/time.md` §8.3).
