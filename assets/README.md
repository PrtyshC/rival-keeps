# Assets

| Folder | What is in it | In Git? |
|---|---|---|
| `fonts/` | Pixelify Sans (OFL) | Yes |
| `sounds/` | 53 sound effects, WAV | Yes |
| `music/` | 5 music tracks, WAV | Yes |
| `tools/` | `build_audio.py`, which made the WAV files | Yes |
| `third_party/tiny_swords/` | The art pack, by Pixel Frog | Yes |

See `CREDITS.md` for every source and license.

## The art: Tiny Swords (Free Pack), by Pixel Frog

The pack lives in `third_party/tiny_swords/`. Its license allows free use and modification, but not redistribution. Original pack: https://pixelfrog-assets.itch.io/tiny-swords

If the folder is missing, the game still runs. It draws plain coloured shapes instead of the art.

## Rebuilding the sounds (optional)

The WAV files are already in Git, so you only need this if you want to change a sound.

1. Download the three sound packs and the five music tracks listed in `CREDITS.md`.
2. `pip install numpy scipy soundfile`
3. Run:

```
python assets/tools/build_audio.py <kenney_interface_Audio_folder> <kenney_rpg_folder> <rpg_sound_pack_folder> <music_folder> assets
```
