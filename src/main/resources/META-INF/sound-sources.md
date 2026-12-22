# YearEcho sound sources

All 25 files below are derived from [CC0 1.0 Universal](https://creativecommons.org/publicdomain/zero/1.0/) public domain dedications and may be used commercially. Paths are relative to `assets/yearecho/sounds/`. Each export is mono Ogg Vorbis at 44,100 Hz (quality 5), with DC removal, level adjustment, peak limiting and short edge fades.

| Export | Source and author | Edit | License |
| --- | --- | --- | --- |
| `ignite.ogg` | [Minetest Game][tnt] · theneedle.tv, edited by TumeniNodes · `tnt_ignite.ogg` | First 0.45 s | CC0 1.0 |
| `ignite_2.ogg` | [themightyglider][fuse] · `fuse_0.ogg` | First 0.29 s | CC0 1.0 |
| `burn.ogg` | [Minetest Game][tnt] · frankelmedico, edited by TumeniNodes · `tnt_gunpowder_burning.ogg` | First 1 s | CC0 1.0 |
| `burn_2.ogg` | [themightyglider][fuse] · `fuse_0.ogg` | Two excerpts joined with an equal-power fade, 1 s | CC0 1.0 |
| `common/sizzle.ogg` | [Minetest Game][tnt] · theneedle.tv, edited by TumeniNodes · `tnt_ignite.ogg` | 0.45–2.95 s | CC0 1.0 |
| `common/sparkler_crackle.ogg` | [AntumDeluge][crackle] · `fire-1_0.ogg` | 0.60–3.10 s | CC0 1.0 |
| `firecracker/pop_1.ogg` | [rubberduck][bang] · `bang_01.ogg` | 200 Hz high-pass, 4.5 dB presence boost, 350 ms decay envelope | CC0 1.0 |
| `firecracker/pop_2.ogg` | [rubberduck][bang] · `bang_04.ogg` | 200 Hz high-pass, 4.5 dB presence boost, 350 ms decay envelope | CC0 1.0 |
| `firecracker/pop_3.ogg` | [rubberduck][bang] · `bang_06.ogg` | 200 Hz high-pass, 4.5 dB presence boost, 350 ms decay envelope | CC0 1.0 |
| `firecracker/large_1.ogg` | [rubberduck][bang] · `cannon_01.ogg` | 115 Hz high-pass, 4 dB presence boost, 530 ms decay envelope | CC0 1.0 |
| `firecracker/large_2.ogg` | [rubberduck][bang] · `cannon_02.ogg` | 115 Hz high-pass, 4 dB presence boost, 530 ms decay envelope | CC0 1.0 |
| `firecracker/snap_1.ogg` | [rubberduck][bang] · `shot_02.ogg` | 245 Hz high-pass, 3 dB presence boost, 148 ms decay envelope | CC0 1.0 |
| `firecracker/snap_2.ogg` | [rubberduck][bang] · `shot_03.ogg` | 245 Hz high-pass, 3 dB presence boost, 148 ms decay envelope | CC0 1.0 |
| `firecracker/string_1.ogg` | [rubberduck][bang] · `bang_04.ogg`, `fw_03.ogg` and [AntumDeluge][crackle] · `fire-1_0.ogg` | Attacks at 0, 31, 76, 108, 161 ms, 230 ms total | CC0 1.0 |
| `firecracker/string_2.ogg` | [rubberduck][bang] · `bang_04.ogg`, `fw_03.ogg` and [AntumDeluge][crackle] · `fire-1_0.ogg` | Attacks at 0, 26, 74, 122, 158 ms, 230 ms total | CC0 1.0 |
| `firecracker/string_3.ogg` | [rubberduck][bang] · `bang_04.ogg`, `fw_03.ogg` and [AntumDeluge][crackle] · `fire-1_0.ogg` | Attacks at 0, 19, 68, 103, 145 ms, 230 ms total | CC0 1.0 |
| `firework/burst_1.ogg` | [rubberduck][bang] · `fw_03.ogg` | Silence trimmed | CC0 1.0 |
| `firework/burst_2.ogg` | [rubberduck][bang] · `fw_04.ogg` | Silence trimmed | CC0 1.0 |
| `firework/launch_1.ogg` | [qubodup][launch] · `launch/launch.wav` | 1.65–3.05 s | CC0 1.0 |
| `firework/launch_2.ogg` | [LEGIT Audio][staff] · `LEGIT_FIR_Fire_Staff 1-Audio.wav` | First 1.35 s | CC0 1.0 |
| `firework/chair_ignite.ogg` | [LEGIT Audio][staff] and [qubodup][launch] · same launch excerpts | First 1 s of launch 2 plus 0.75 × launch 1 | CC0 1.0 |
| `firework/chair_boost.ogg` | [EZduzziteh][boost] · `boost_0.mp3` | Boost cue | CC0 1.0 |
| `firework/chair_thrust_1.ogg` | [theMinesAreShakin][engine] · `rocket_engine.001.wav` and [EZduzziteh][thruster] · `space_ship_0.ogg` | 1–5 s of each, engine above 45 Hz with levelled thruster air above 850 Hz, soft limiting | CC0 1.0 |
| `firework/chair_thrust_2.ogg` | [EZduzziteh][thruster] · `space_ship_0.ogg` | 1–5 s | CC0 1.0 |
| `firework/chair_overheat.ogg` | [EZduzziteh][thruster] · `space_ship_0.ogg` and [PagDev][fireplace] · `fire.wav` | 1–4 s of each, fire mixed at 0.4 × | CC0 1.0 |

## Original recordings and archives

The [Minetest Game credits][tnt] at revision `9e895af6e9feb98332fa1a778001442f5669bc20` identify [sparkler_fuse_nm.wav by theneedle.tv](https://freesound.org/s/316682/) and [road flare ignite burns.wav by frankelmedico](https://freesound.org/s/348767/). The [simple fuse][fuse] also credits [j1987](https://freesound.org/people/j1987/sounds/111325/).

The bang clips come from [25-CC0-bang-sfx.zip][bang], the launch recording from [launch.7z][launch] and the fire staff recording from [legit_audio_fire_staff_-_free_0.zip][staff]. Firecracker edits use the original trimmed game exports, with presence boosted between 2.5 and 7.5 kHz. Each string variant layers one bang, three fire crackles and one firework crackle at different pitches with a 245 Hz high-pass filter, a 3.8 dB presence boost and short exponential decays.

[tnt]: https://github.com/luanti-org/minetest_game/blob/9e895af6e9feb98332fa1a778001442f5669bc20/mods/tnt/README.md
[fuse]: https://opengameart.org/content/simple-fuse-sound
[crackle]: https://opengameart.org/content/fire-crackling
[bang]: https://opengameart.org/content/25-cc0-bang-firework-sfx
[launch]: https://opengameart.org/content/rocket-launch
[staff]: https://opengameart.org/content/fire-staff-sound-effects
[boost]: https://opengameart.org/content/boost-or-launch-or-thruster-sound-effect
[engine]: https://opengameart.org/content/rocket-engine
[thruster]: https://opengameart.org/content/thruster
[fireplace]: https://opengameart.org/content/fireplace-sound-loop
