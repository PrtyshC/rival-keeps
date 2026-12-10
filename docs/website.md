# The website (and the 7-minute presentation)

`deploy/site/` is one static page. It scrolls like a normal site, and turns into an 16-slide deck on a 1920x1080 stage. No build step, no libraries, no network requests; it opens from `file://` by double-click.

## Files

| File | What it holds |
|---|---|
| `index.html` | All words, tables, the diagram SVG, the 16 slides and their deep dives |
| `site.css`, `diagram.css` | Look, both layouts, diagrams (packet SVG and the HTML block diagrams) |
| `site.js` | Presenter mode: scaling, steps, keys, timer, deep-dive dialog, hash restore, video |
| `scene.js` | Canvas scenery: face-off, panorama, panning world |
| `fx.js` | Arrow typer, diagram packet, meteor, test counter, architecture-map highlight |
| `img/`, `fonts/` | WebP art (Tiny Swords, Pixel Frog) and screenshots, Pixelify Sans |
| `media/demo.mp4` | Optional backup demo video. Not in the repo; add it by hand |

## Presenting

Open `index.html?deck`, or press P, or click **Present**. Press F for full screen.

| Key | Action |
|---|---|
| PageDown, Right, Down, Space, Enter | Next step or slide (clickers send PageDown) |
| PageUp, Left, Up, Backspace | Back |
| Home, End | First, last slide |
| D | Deep dive for this slide; the next/back keys scroll it |
| Esc, D | Close the deep dive |
| T / R | Start or pause the timer / reset it |
| F | Full screen |
| M | Replay the meteor (download slide) |
| B or . | Blank the screen |
| P | Leave presenter mode |

The first slide holds the face-off; the first press opens it into the panorama and starts the timer. The bottom bar shows each slide's time window; the clock turns gold when you are behind and red after 7:20. The address (`?deck#atomic.2`) keeps your place across reloads.

Before the talk: open from the local copy, check zoom is 100%, go full screen, and put the demo video at `deploy/site/media/demo.mp4`.

## Editing

- Slides are `<section class="slide">` in `index.html`. `data-time` is the planned start, `data-steps` the number of extra presses, and `data-step="n"` marks what appears on press n.
- Deep dives are the `<details class="deep">` inside each slide.
- The game tables and code excerpts were copied from `seed.sql`, `schema.sql` and the Java sources. If those change, update the page by hand.
- Source link: put the public repository URL in `href` of `<a data-repo>`; the button shows only when it is not empty.
- Check after every edit: `python -I presentation/check_site.py`.

## Deploying

Follow `deploy/DEPLOY.md`, section 8: copy the contents of `deploy/site` next to the `downloads/` folder in `/srv/rivalkeeps`. Back the folder up first and do not touch `downloads/`. The old `assets/` folder and the PNG/GIF images on the server are no longer used. The game server does not need a restart.
