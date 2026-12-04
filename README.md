# Easy Music Player

A client-side Fabric mod that turns the whole soundtrack into a music player you can drive from
the **Music Player** button on the title screen or the mini player in the pause menu.

## What it does

- **Play any song in the game** — every track under `sounds/music/` and every music disc under
  `sounds/records/`, with a search box over the full list.
- **Transport controls** — skip to the next song, go back, pause/resume, and a volume slider.
- **Seek anywhere** — drag the seek bar: the song keeps playing while you drag and jumps once you
  let go. The seek happens inside the running audio thread, so the line is never closed and reopened
  (which is what used to cause the pause). WAV and MP3 jumps are instant; OGG decodes up to the
  target first, which is fast but not free.
- **Menu that never stops the music** — playback runs on its own audio thread, so it keeps going
  while the game is paused. Vanilla background music is muted while the player is active.
- **Album art** — imported songs use their embedded cover (ID3 `APIC` in MP3, Vorbis
  `METADATA_BLOCK_PICTURE` in OGG) or an image with the same file name next to the song; anything
  the game cannot decode directly is converted first. The game's own soundtrack uses the bundled
  PNG covers: `album1.png` for Volume Alpha songs and `album2.png` for Volume Beta, matched by song
  name. If the resource lookup ever fails, the picture is also kept in
  `config/musicplayer/covers/`.
- **Now playing on screen** — an overlay in-game shows the cover art, song name and a progress
  bar; turn it off or move it to any of the four corners in *Settings*.
- **Loop, shuffle and an on/off switch** — songs wrap around the list when it ends and shuffle picks
  a random one instead of the next. **Music Player** off puts the mod aside: nothing of ours plays,
  the overlay and pause strip disappear, and the game's music behaves exactly as vanilla.
- **Long names scroll** — the song name in the pause strip and the in-game overlay slides back and
  forth, so the whole title can be read no matter how narrow the box is.
- **Settings** — overlay on/off and corner, auto-advance, loop, shuffle, and **Player Sounds** for this mod's own
  button clicks (every other sound in the game is untouched).
- **Mini player in the pause menu** — a compact strip under the **Music & Sounds** button with
  the cover art, song name, time, a seek bar and Prev / Pause / Next. It sits in free space so it
  never covers the vanilla menu entries.
- **Music & Sounds** — the title-screen entry carries the vanilla-style label and animated
  equaliser bars so it reads as part of the options row.
- **Deselect songs for good** — the `[x]` next to a song toggles it out of shuffle and auto-play
  (`[ ]`). Manually picking it still plays it.
- **Import your own music** — `.ogg`, `.wav` and `.mp3`. Hit **Choose...** on the *My Music* tab to
  pick files in your own file explorer (on Windows a short PowerShell helper opens the native
  dialog, so it works inside the game), paste a path, drag files straight onto the screen, or use
  *Open Folder* and drop files into `config/musicplayer/music`.
- **Playlists** — create them on the *Playlists* tab, then use `+` on any song in the library to
  add it to the selected playlist. Clicking a playlist opens it so you can see its songs, play one
  from there, or remove it with `-`. `Play` starts a playlist as the queue.
- **Remembers everything** — volume, shuffle, disabled songs, playlists and the last song live in
  `config/musicplayer/config.json`.

Auto-advance is on by default: when a song ends the next one starts, skipping any song you have
deselected. Shuffle picks random songs the same way.

### Where to find things

| Screen | What is there |
| --- | --- |
| Title screen | **Music & Sounds** button, top right, with the equaliser beside it |
| Player | Left column: cover, song, time, seek bar, transport, volume, shuffle. Right column: the song list, with tabs for Library / Playlists / My Music |
| Pause menu | Compact player under the button, as wide as it: cover, song, seek bar, << / pause / >> |
| In game | Optional now-playing overlay (Settings > show on screen, and which corner) |

## Requirements

- Minecraft 26.3, Fabric Loader 0.20.1+, Fabric API, Java 25.
- No server-side install needed (`"environment": "client"`).

## Building

```bash
./gradlew build
```

The jar lands in `build/libs/`.

### Older Minecraft versions

The 26.x GUI rewrite (`Screen#extractRenderState` with `GuiGraphicsExtractor`, the new
`KeyEvent`/`MouseButtonEvent` input records) is not source compatible with 1.21.x and earlier, so
older versions need their own jar rather than one jar for everything. Everything except
`MusicScreen` is plain Minecraft API that has been stable for years — a port is mostly rewriting
that one screen's draw and input methods. `minecraft_version` / `fabric_api_version` in
`gradle.properties` decide what the build targets.

## License

MIT. See [LICENSE](LICENSE).
