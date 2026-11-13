# Credits

Every piece of art, sound, music and type in Rival Keeps, where it came from, and its license.

## Art

| Pack | Used for | Link | License | In Git? |
|---|---|---|---|---|
| Tiny Swords (Free Pack) by Pixel Frog | Everything you see: castles, towers, troops, effects, terrain, and all UI panels, buttons, ribbons, icons and portraits | https://pixelfrog-assets.itch.io/tiny-swords | Pixel Frog's license: free to use and modify, no redistribution | No. Download it (see `assets/README.md`) |

The whole game uses this one pack, so it has one style. Three things the pack does not have are drawn in code in the pack's colours: the Griffin Rider's wings, the Tar Pit icon, and the arrow shapes on the minigame keys.

## Font

| Font | Used for | Link | License | In Git? |
|---|---|---|---|---|
| Pixelify Sans by Stefie Justprince | All text | https://fonts.google.com/specimen/Pixelify+Sans | SIL Open Font License 1.1 (`assets/fonts/PixelifySans-OFL.txt`) | Yes |

## Music

All five tracks are CC0 (public domain) from OpenGameArt. They were converted to 32 kHz mono WAV, because Java's built-in sound only plays WAV.

| File | Track | Author | Link |
|---|---|---|---|
| `music/lobby.wav` | Medieval: The Old Tower Inn | RandomMind | https://opengameart.org/content/medieval-the-old-tower-inn |
| `music/battle.wav` | Medieval: Battle | RandomMind | https://opengameart.org/content/medieval-battle |
| `music/overtime.wav` | Battle Theme A | cynicmusic | https://opengameart.org/content/battle-theme-a |
| `music/victory.wav` | Medieval: Victory Theme | RandomMind | https://opengameart.org/content/medieval-victory-theme |
| `music/defeat.wav` | Medieval: Defeat Theme | RandomMind | https://opengameart.org/content/medieval-defeat-theme |

## Sound effects

All CC0. Converted to 22 kHz mono WAV by `assets/tools/build_audio.py`, which lists the exact source file for every sound.

| Pack | Used for | Link |
|---|---|---|
| Kenney Interface Sounds | Clicks, tabs, confirmations, errors, item sparkle, pause and resume | https://kenney.nl/assets/interface-sounds |
| Kenney RPG Audio (50 RPG sound effects) | Buying, selling, recruiting, repair | https://opengameart.org/content/50-rpg-sound-effects |
| RPG Sound Pack by artisticdude | Sword hits, coins, chest, Streak Shield, sabotage | https://opengameart.org/content/rpg-sound-pack |

## Made for this project

These sounds are original. `assets/tools/build_audio.py` builds them from plain maths (sine waves and filtered noise), with no recordings:

- the eight rising minigame notes (`key_1` to `key_8`)
- explosion, meteor warning and meteor impact
- arrow, bolt and fire-pot shots
- castle hit, building thud, troop death puff
- war horn, overtime horn, alarm bell, heartbeat
- lightning, arrow volley, tar bubbles
- streak chime, Golden Hour chime, countdown beeps

## Tools used to prepare assets (not part of the game)

Python with `numpy`, `scipy` and `soundfile`, only inside `assets/tools/build_audio.py`. The game itself uses no audio or image library.
