# Dune Companion

An Android companion for **Dune: Imperium and its expansions**, built to track the game, measure time taken
by each player and round, and record stats to look back on after play.

One phone lies on the table, showing whose turn it is and announcing handovers and phases
out loud. Players use taps, spins, shakes and drawn gestures to keep play moving. That one phone
is all you need, with no network: a second phone, and sharing stats online, are optional.

*Fan-made. Not affiliated with or endorsed by Dire Wolf or Legendary.*

## At the table

![Animated guide: double tap or spin for agent, triple tap or shake for reveal, combat and the next round, hold to answer the extra-agent question, draw S/C/M for claims](docs/media/gestures.gif)

*Illustrated gesture guide. [HTML animation source](docs/gesture-demo.html) ·
[Original promo video](promo/dune-companion-promo-v3.mp4) (shows the earlier controls).*

1. Open the Android app and set up the players on its first page.
2. Start the game and lay the phone face up on the table.
3. Play the physical game. The companion handles turn timing, spoken handovers and round flow.
4. Review the finished game's stats locally; optionally share an unlisted DubbleG page.

## After the game

**STATS** on the setup page shows your saved games, time per player and round, agent
and reveal turns, and victory-point checkpoints. These stats stay on the phone and work offline.

![Offline local stats, using fictional game data](docs/media/local-stats-example.png)

*The optional browser remote's stats page, with fictional game data and seat names. The app's own pages show the same figures.

[Open the offline example](docs/local-stats-example.html).*

## Features

- **Gestures on the display phone:**
  - **Spin it a full turn** while it lies face up to end an agent turn. Two half-turns the same
    way also count. It must have been lying still for a second first, so setting it down with a
    twist doesn't count.
  - **Shake it** in the hand to reveal. During combat, a shake marks combat resolved. After
    recall, it starts the next conflict.
  - **Double-tap** to end an agent turn; **triple-tap** does the same as a shake.
    The app waits 400 ms after the last tap to distinguish them.
  - Draw **S**, **C** or **M** to claim Swordmaster, High Council or Mentat for the current player.
- **Extra agents:** ending an agent turn with no agents left asks whether it was the Swordmaster,
  an extra agent or a mistake. Hold a button on the display to answer, or answer on the remote.
- **3v3 teams:** the six-player Uprising game, with Muad'Dib and Shaddam opposite each other, nine
  rounds, team totals, checkpoints after conflicts 5 and 8, and a tiebreak choice at the end.
- **Voice:** the phone's text-to-speech names whoever has the turn, and calls out phases, turn
  timers (5, 7 and 10 minutes, then every 2) and hourly game time. Recorded clips replace any line if
  installed.
- **Round flow:** rounds 1–10, conflict tiers, and the automatic makers and recall phases.
  - Swordmaster, Mentat and High Council tracking.
  - The game waits after recall, so setting up the next conflict isn't charged to anyone.
  - Scores can be saved or corrected in any round, not only at the checkpoints.
  - Undo for the last turn and the last round.
- **Setup, scores and corrections on the phone:** long-press during a game for the menu: pause,
  undo a turn, enter scores or finish the game, or go back to setup to correct names or start a
  new game. **FIXES** corrects Swordmaster, High Council and Mentat, and undoes or ends a round.
  Gestures are ignored while any of these pages is open.
- **Remote (optional, off by default):** the same controls from a second device's browser, on the same
  Wi-Fi or the display phone's hotspot. Switch it on in **SETTINGS** and scan the QR code. While it is on,
  anyone on that network with its address can control the game. It is served on port 8080.
- **Game is saved** on every change, so closing the app or a restart picks up where it was.
- **Victory-point checkpoints** after conflicts 5 and 9, and at the end. The companion asks for
  the scores, and once they are entered it reads the standings back, leader first.
- **Stats:** every game that ends with a winner is saved on the display phone. **STATS** on the
  setup page shows the live game and every past game: game time, time per player and per round,
  agent vs reveal turns, and victory points by checkpoint. It also shows all-time wins and
  averages by player name, and has a JSON export. The history is only on the phone, so
  uninstalling the app deletes it.
- **Optional web stats:** host your finished-game stats on a DubbleG webpage to view and share.
  Games stay on your phone unless you choose to share them.
- **Guide:** **GUIDE** on the setup page covers setup, gestures, the round flow and troubleshooting.

## Build and install

Requires JDK 17 and the Android SDK (API 34). The app runs on Android 10 or later.
See [distribution](docs/distribution.md) for signing and releases.

```sh
./gradlew testDebugUnitTest          # rules, gesture and speech tests
./gradlew assembleRelease            # shrunk APK, ~1.4 MB
adb install -r build/outputs/apk/release/dune-companion-release.apk
adb logcat -s DuneTilt DuneAudio     # gesture and audio logs
```

## Using it

1. Open the app on the display phone and allow notifications.
2. Set up the seats and names, tap the star of whoever goes first, and press **START GAME**.
3. Lay the display phone face up on the table.
4. **Long-press** the display during a game for the menu: pause or resume, undo, scores, fixes,
   setup, back to the game, or exit. Hold a button until it fills. Live sensor readings are in the remote's **GESTURE DEBUG** section.
5. To close the app and keep the game, use **Stop** on its notification (clocks pause until
   resumed from the menu). To discard the game, long-press the display and hold
   **EXIT · END GAME**.

Recorded clips are optional. Push them to the app's `files/clips/` directory, named as in
`DuneSpeech.kt` (for example `dune_phase_combat.wav`).

## Optional DubbleG stats

DubbleG is a local board game meetup network I created. If you'd like, you can also host your
finished-game stats on a DubbleG webpage and share its unlisted link. Sharing is optional and
off by default; anyone with the link can view the names, scores and timings you share.

![Optional DubbleG webpage showing anonymized finished-game stats](docs/media/stats-example.png)

*Optional hosted webpage: names replaced by seat colors; date and game link removed.
[Full web stats example](docs/stats-example.html).*

[Connection and sharing details](docs/dubbleg-setup.md).

## Status

An early companion tested at the table; gesture changes still need a device playtest.
3v3 and the extra-agent question have been tested in code but not yet at a table.

Earlier sensor tuning: The gestures were tuned on a Pixel 4a (Android 16):

- **Spin:** fires at 300°. Deliberate spins coasted to rest at 314–329°; accidental handling
  never passed about 240°.
- **Shake:** fires at 20 m/s² using the hardware linear-acceleration sensor. Hard tilting
  peaked at 12.9, a real shake at 46–62.

Sensor draw is about 1.7 mA rated, under 0.2% of the battery over a three-hour game.

Not yet verified:

- the remote over a hotspot
- a controlled full-game battery test
- more phone models

Thresholds live in `Config.kt`.

## Licence

Open source under the [MIT License](LICENSE).
