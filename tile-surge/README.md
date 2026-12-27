# Tile Surge

A touch-screen puzzle game for Android in the tile-swapping, rising-stack style: slide tiles sideways, line up three or more, and keep the stack from reaching the top. It is its own game. The name, the tiles, the mascot, the bosses, the sounds, the stage list and all of the code were made for it; nothing is taken from any other game.

Kotlin, drawn on a plain Android `Canvas`, no libraries. Minimum Android 8 (API 26), targets Android 17 (API 37). No permissions, no network, no ads.

| | | | |
| --- | --- | --- | --- |
| ![Title](docs/title.png) | ![A world on the map](docs/map.png) | ![A boss fight](docs/boss.png) | ![The Spanish tiles](docs/azulejo.png) |
| ![A three-step chain](docs/play.png) | ![Stage Clear, with the clear line in view](docs/stage-clear.png) | ![The shop](docs/shop.png) | ![How to play](docs/how-to.png) |

## How it plays

- **Slide.** Put a finger on a tile and slide it left or right. It swaps with its neighbour, one cell at a time, and follows the finger across as many cells as you like. Tiles only move sideways. Slide one over a drop and it hangs for a moment, then falls.
- **Match.** Three or more of the same tile in a row or a column flash, pop one by one, and vanish together. Whatever was resting on them falls.
- **Combos.** Four or more cleared at once is a combo.
- **Chains.** When tiles that fall after a clear land in a new match, that is a chain, and it can keep going (×2, ×3, ...). You can line tiles up while a group is still flashing so that what falls next completes a match.
- **The stack rises.** New rows come up from below all the time. The stack waits while tiles are falling or popping, and combos and chains hold it still for a few seconds more (the teal bar above the well).
- **RAISE.** Hold the button under the well to bring rows up faster. A quick tap brings exactly one row. One finger can hold RAISE while another slides tiles.
- **The top.** When a tile is in the top row the stack stops and a red bar runs down. Clear the top row before it runs out or the game is over.

- **Blockers.** Grey blocks that cannot be slid or matched. A match right next to one turns it (and any blockers touching it) into ordinary tiles, which count as part of a chain if they then match. They drop in from the top in Infinite above Easy once the speed reaches 6, in some stages, and in Versus.
- **Frozen tiles** cannot be slid until a match beside them thaws them. **Surge tiles** glow, and clear their whole row when matched.
- **Fever.** The gold bar under the well fills as tiles are cleared. When it is full the stack holds still for eight seconds and everything scores double.
- **A hint.** Until you have made forty chain steps, a swap that would start a chain is outlined if you leave the board alone for a few seconds (Stage Clear and Infinite only).

**Stage Clear** has 290 stages in twelve worlds, each with its own scenery and a boss at the end. The small picture on a stage says what it asks for:

| | |
| --- | --- |
| Clear the line | A line comes up from below; clear every tile above it. |
| Break the blockers | Break every one on the board. |
| Chains | Make a number of chain steps. |
| Hold out | Last for a minute or more while blockers rain down. |
| Collect (from 42) | Clear a number of one kind of tile. |
| Thaw (from 67) | Set every frozen tile free. |
| Combos (from 92) | Clear four or more at once, a number of times. |
| Rush (from 117) | Clear enough tiles before the clock runs out. |

A stage opens when the one before it is cleared, and each keeps your best time and up to three stars. Each world starts gentler than the last one ended and climbs from there. Stages 1 to 40 are the same as they were in version 1.0, so times set on them still stand.

**Bosses.** Clear a world's stages to face its boss, and beat the boss to open the next world. Everything you clear is a blow; big clears and chains hit much harder and push its next attack back. When the ring beside its next attack is full, it strikes: it drops blockers, freezes tiles, shoves rows up, shuffles the top of the stack, splashes ink over tiles, hurries the stack, or puts up a shield that only chains and combos get through. Below 40 per cent health it loses its temper and attacks faster. Each loss makes it start 8 per cent weaker, up to 40, until you win. Anyone who was already past a world when the bosses arrived keeps the stages they had open.

**Infinite** has no end. Choose Easy, Normal or Hard and a starting speed; the speed goes up as you clear tiles. Each difficulty keeps its best score.

**Score Attack** is two minutes on the clock: score as much as you can. Best score per difficulty.

**Daily Challenge** is a two-minute Score Attack on a board that is the same for everyone that day and changes at midnight. It keeps your best for the day and counts the days in a row you have played.

**Versus** is a game against the computer on Easy, Normal or Hard. Easy thinks slowly and lets turns go by; Hard thinks fast and plays each clear out in its head, preferring ones that chain. You each have a well: on an upright phone the computer's stands beside yours at a quarter of the size, and on a screen held sideways the two are the same size. Clearing four or more at once, or making a chain, drops blockers into the other well (one for each tile past three, plus the chain step). Blockers on their way to you are cancelled by your own clears first. Whoever's stack reaches the top loses.

**Two Players** (on the Versus screen) is the same game between two people on one screen held sideways: a well and a RAISE button each, player 1 on the right. Nothing is recorded or paid for these games.

**Missions** are three small goals a day (clear 300 tiles, make a ×4 chain, ...) that pay **coins**; stages pay 5 coins for each new star, puzzles 10 the first time, scored games up to 50, and a Versus win 15 to 35. A boss pays 100 to 320 the first time and 20 after that. The **Shop** sells ten more tile sets and eight more backdrops, shown as they look, and asks for a second tap before it takes any coins. Two sets can also be won: **Azulejo**, the hand-painted Spanish tiles, from Don Baldosa (world 3), and **Stained glass** from Boilerplate (world 6). A switch there chooses whether stages show their world's scenery or your own backdrop. In Infinite, 100 coins also buy one **continue** per game: the top half of the well is swept away and play carries on. The Missions screen also keeps lifetime figures and twelve badges. Everything stays on the phone.

**Puzzle** has 45 boards that do not rise. Clear every tile in the moves given (one to four); each cell a tile slides is a move. They open in order. Puzzles 31 to 45 have frozen tiles and surge tiles in them.

**How to Play** is four short hands-on lessons (slide, fall, chain, raise) with a ghost finger showing each move. They open by themselves the first time the game is started. Ten pages of rules, most with self-playing boards, are one tap further on.

Also: one to three **stars** for each stage by how fast it was cleared; **Play** on the title screen goes straight to the next stage or boss; **Continue** picks up a game that was left part-way (it is put away whenever the game is paused or the app is left; a boss fight is not kept); a background **tune** with its own switch, and another for bosses; a **mascot**, Teja the gecko, who watches the well and reacts to how it is going; and the screen shakes a little on chains and big combos.

## Put it on your phone

You need `app-release.apk`, either the one from the Claude session or one you build (below).

- **With a cable:** turn on Developer options and USB debugging on the phone, plug it in, then run
  `adb install -r app/build/outputs/apk/release/app-release.apk`
- **Without a cable:** send the APK to yourself (Google Drive, email), open it on the phone, and allow "Install unknown apps" for the app you opened it from when Android asks.

Android may show a Play Protect warning for an app it has not seen before. That is expected for a personal build.

**Updating:** build again and install over the top. Best scores and stage progress stay, because every build is signed with the same key (`app/signing/debug.keystore`, kept in the repo for that reason; it is for sideloading only, not for a store).

## Build it

This folder is a complete Gradle project of its own; it does not depend on the Meal & Gym app next to it.

1. Install a JDK (17 or newer) and the Android SDK (Android Studio, or just the command-line tools). The build needs SDK platform 37; Gradle downloads the rest itself.
2. Point the build at the SDK: set `ANDROID_HOME`, or put `sdk.dir=/path/to/Android/sdk` in `tile-surge/local.properties`.
3. In this folder, run `./gradlew assembleRelease` (on Windows, `gradlew.bat assembleRelease`).
4. The APK is at `app/build/outputs/apk/release/app-release.apk`. (`assembleDebug` works too, but Android runs a debug build noticeably slower. Both are signed with the same key, so either installs over the other.)

In Android Studio, open the `tile-surge` folder itself, not the repository root.

## Tests

`./gradlew testDebugUnitTest` runs everything, with no phone or emulator needed:

- **The rules** (`core/RulesTest`): one test per rule, on hand-written boards: swapping, hanging and falling, matching, pop order and timing, combos, chains, rising, RAISE, the top of the well, speeding up, the clear line.
- **Random play** (`core/FuzzTest`): millions of frames of random touches, checking after every frame that the board still makes sense (nothing floating, nothing left matched, nothing stuck in mid-air).
- **Whole games** (`core/BotTest`): a simple computer player plays every stage, and Infinite on each difficulty, and prints how long it took.
- **Worlds and bosses** (`core/WorldsTest`, `core/BossTest`, `ui/BossScreensTest`): every one of the 250 newer stages cleared by the computer player, every boss beaten by it, every attack checked, bosses set against random play, saved games from version 1.0 picked up again, and the first forty stages held to what they were.
- **Touch** (`ui/TouchPlayTest`, `ui/NavigationTest`): the real view driven by simulated fingers: sliding, flicking, two fingers at once, pause, the menus, a whole stage and a whole Infinite game played through touch events only.
- **The app itself** (`MainActivityTest`, `ui/LoopTest`): the activity started on Android 8, 10, 12, 13 and 15, with Back delivered the way each version delivers it, pausing when the app leaves the front, and the clock held to 60 ticks a second on 60, 90 and 120 Hz screens.
- **The newer modes** (`core/ModesTest`, `ui/FeaturesTest`, `ui/LessonsTest`): every puzzle's answer played in the real game and shown to need all its moves; a saved game restored and checked to carry on exactly; the daily board the same all day; lessons, puzzles and Score Attack played through by touch.
- **The how-to boards and the sounds** (`ui/DemosTest`, `ui/SfxSynthTest`).
- **Menus** (`ui/MenuScreensTest`): the title, map and shop at five shapes of screen, with nothing overlapping.
- **Pictures** (`ui/ScreensTest`, `ui/ArtTest`): draws every screen with the real drawing code and saves PNGs to `app/build/outputs/screens/`, at phone, small-phone and tablet sizes.

`./gradlew lintDebug` finds nothing in the app (it does mention newer versions of the build tools).

`MEASURE=stages` or `MEASURE=bosses` with `--tests '*BalanceTool*'` prints how often and how fast the computer player wins each one. The numbers in `Stages.kt` and `Boss.kt` were set from it.

## Where things are

```
app/src/main/java/com/personal/tilesurge/
  core/            The game itself, with no Android code in it.
    Game.kt          The well and every rule; tick() is one frame at 60 a second.
    Rules.kt         Difficulty timings, the speed table, scoring.
    Stages.kt        The twelve worlds, the 290 stages and their goals.
    Boss.kt          The twelve bosses and the rules of a fight.
    Tile.kt, GameEvent.kt, Rng.kt
  ui/              Everything on screen.
    GameView.kt      The one view: the 60-a-second clock, touch, safe area.
    PlayScene.kt     The game screen: touch handling, readouts, RAISE, effects, pause and result panels.
    BoardRenderer.kt The well and its tiles.
    BossArena.kt     The boss, its health and its next attack, above the well.
    TileArt.kt, TileStyles.kt   The tile sets, drawn from shapes in code.
    Scenery.kt       The worlds' scenery and the backdrops, painted once on a thread of their own.
    Mascot.kt, BossArt.kt, Pen.kt   Teja and the bosses.
    TitleScene.kt, StageSelectScene.kt (the map), ShopScene.kt, MissionsScene.kt, InfiniteSetupScene.kt, HowToScene.kt, Demos.kt
    Ui.kt            Colours, text, buttons, icons.
    SfxSynth.kt, MusicSynth.kt, Waves.kt, Sound.kt   Sound effects and two tunes, made from tones in code (there are no audio files).
    Prefs.kt         Saved settings, best scores and stage progress.
  MainActivity.kt    Full screen, Back, pause when the app leaves the front.
app/src/main/res/font/   Fredoka (SIL Open Font License, see licenses/)
```

## The numbers

All times are frames at 60 a second.

| | Easy | Normal | Hard |
| --- | --- | --- | --- |
| Different tiles | 5 | 5 | 6 |
| A tile hangs before it falls | 14 | 12 | 9 |
| A match flashes, then pauses | 46 + 18 | 44 + 16 | 36 + 13 |
| Between one pop and the next | 10 | 9 | 8 |
| Time allowed against the top | 180 | 120 | 80 |
| Pause earned by combos and chains | ×1.5 | ×1 | ×0.7 |

- **Swapping** takes 4 frames; falling is one cell a frame; RAISE brings a row in 15 frames.
- **Speed** goes from level 1 (a row every 15 seconds) to level 50 (a row every 0.75 seconds), about 6% faster each level. In Infinite, level `n` takes `9 + n` cleared tiles to pass.
- **Score:** 10 a tile; a combo of `n` adds `10 × (n − 3) × (n − 2)`; step `k` of a chain adds `50 × (k − 1)²`; 1 for every row raised by hand.
- **Stages 1 to 40:** stage `n` has its line `6 + ¾(n − 1)` rows down and runs at speed `1 + ⅘(n − 1)`; stages 1 to 12 use the Easy timings, 13 to 26 Normal, 27 to 40 Hard; from 21 on there are six tiles.
- **Stages 41 to 290:** within a world the speed goes up one level every two stages, from `8 + w` (`w` is 0 for world 3, 9 for world 12), up to 28. A world's five goals come round five times, asking for more each time.
- **Blows:** a clear of `n` tiles is `n + 2 × (n − 3)`, plus `6 × (k − 1)` at step `k` of a chain. Bosses have 170 to 540 health.

## Choices made along the way

- **Raising at the top is safe.** RAISE does nothing while a tile is in the top row, rather than ending the game on the spot. The red countdown still runs.
- **A tap finishes its row.** Letting go of RAISE part-way up a row lets that row finish coming in, so a tap is always worth exactly one row.
- **Nothing can be slid in right under a hanging tile.** It has to fall first. Without this, one tile shuffled between two columns could hold them both up for ever and stop the stack rising. (A test bot found that; it is now a rule with its own test.)
- **Sliding does not hold the stack.** The stack and the countdown at the top wait for tiles that are hanging, falling or popping, but not for tiles that are only being slid. With buttons, keeping a tile on the move takes a dozen presses a second; with a finger it takes none, and rubbing one tile to and fro would otherwise freeze the game for as long as you liked.
- **Chain credit follows the usual rules.** A tile counts towards a chain if it was resting on the group that cleared. One still being slid into place when the group goes does not, and a tile that has landed keeps its credit only while the cell right under it is still mid-slide.
- **A stage is cleared once the board is still.** If something is still popping or falling under the line when the last tile above it goes, the stage waits for it.
- **A dropped tile finishes its trip.** If the finger lifts while the tile is still catching up, the tile carries on to the column where the finger left it.
- **Forgiving touches.** A touch that lands just above or just beside a tile picks that tile up, and a tile keeps the grip the finger took on it, so it takes the same movement to shift it whichever part of it was touched: two fifths of a cell, or less in a quick flick. Going back the way it came takes more, so a tile does not flutter under a finger resting between two cells.
- **Touch a tile in mid-air** and it is in your hand when it lands.
- **One hold at a time.** While one finger holds a tile, a second touch takes over only if it lands squarely on another tile. That lets two thumbs hand over to each other, while a palm on the well or a thumb that just misses RAISE knocks nothing loose. A finger resting on a tile through READY picks it up at GO.
- **Sixty a second, drawn faster.** The rules move 60 times a second on every phone, so times are fair. A 90 or 120 Hz screen is used at its full rate: the frames in between show falling, sliding and rising tiles part-way, and a held tile is drawn under the finger as it is at that moment.
- **Upright on phones, either way up on tablets.** On tablets and wide windows the readouts move to the left of the well and RAISE to the right.

- **Stars.** Three for clearing a stage at about a tile and a half a second, two at just under one a second, one for clearing it at all.
- **Puzzles are made by a tool, not by hand.** `PuzzleMaker` (in the tests; run with `MAKE_PUZZLES=1`, or `2` for the ice-and-surge set) tries random boards and keeps those whose shortest answer is exactly the length wanted. The 45 it chose are in `core/Puzzles.kt`, each with one answer.
- **The two tunes** were written for the game and are built from tones in code, like the sound effects. The boss tune and the boss sounds were checked only as numbers, not by ear. Music has its own off switch.

## Not in this version

Two players on two phones, online scores for the daily challenge (it is the same board for everyone, but scores stay on the phone), and ads.
