# Fake Kodi

A stand-in Kodi media center for trying Kore on an emulator without a real TV. It answers Kodi's
JSON-RPC over HTTP with an invented library and draws placeholder artwork, so every screen has
something in it and nothing you tap reaches a real TV.

What it has:

- 28 movies, some watched and some part-way through, with genres, years and ratings
- 7 TV shows with seasons and 140 episodes
- 8 artists, 12 albums and 114 songs, with "recently played" dates
- A playing movie with a queue of six; removing, undoing, reordering and marking watched all stick
  until the server stops

All titles and names are made up.

## Running it

```sh
python3 tools/fakekodi/fakekodi.py            # a movie playing, on port 8085
python3 tools/fakekodi/fakekodi.py --idle     # nothing playing
python3 tools/fakekodi/fakekodi.py --verbose  # print every call the app makes
```

Artwork needs Pillow (`pip install pillow`); without it the server still runs, with no pictures.

Switch between playing and idle while it runs:

```sh
curl localhost:8085/stop
curl localhost:8085/play
```

## Adding it to Kore on the emulator

Add a media center by hand with these settings:

- Address `10.0.2.2` (the emulator's name for your computer), port `8085`
- Protocol HTTP; turn off the TCP connection and the EventServer

Then pull down on Movies, TV Shows or Music to load the library.

The library starts fresh each time the server starts, so changes from a previous run are gone.
