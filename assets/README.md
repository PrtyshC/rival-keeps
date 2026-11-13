# Assets

| Folder | What is in it | In Git? |
|---|---|---|
| `fonts/` | Pixelify Sans (OFL) | Yes |
| `sounds/` | 53 sound effects, WAV | Yes |
| `music/` | 5 music tracks, WAV | Yes |
| `tools/` | `build_audio.py`, which made the WAV files | Yes |
| `third_party/tiny_swords/` | The art pack | **No.** Download it, see below |

See `CREDITS.md` for every source and license.

## The one thing you must download: Tiny Swords (Free Pack), by Pixel Frog

The pack's license does not allow redistribution, so it is not in this repository.

1. Go to https://pixelfrog-assets.itch.io/tiny-swords and download the Free Pack (name your own price; $0 works).
2. Unzip it so these folders sit directly inside `assets/third_party/tiny_swords/`:
   `Buildings`, `Units`, `Terrain`, `Particle FX`, `UI Elements`.

The game still runs without the pack. It then draws plain coloured shapes instead of the art.

## Rebuilding the sounds (optional)

The WAV files are already in Git, so you only need this if you want to change a sound.

1. Download the three sound packs and the five music tracks listed in `CREDITS.md`.
2. `pip install numpy scipy soundfile`
3. Run:

```
python assets/tools/build_audio.py <kenney_interface_Audio_folder> <kenney_rpg_folder> <rpg_sound_pack_folder> <music_folder> assets
```
