# Fake Kodi

A stand-in Kodi media center for trying Kore on an emulator without a real TV. It answers Kodi's
JSON-RPC over HTTP and TCP with an invented library, announces what happens as Kodi does, and draws placeholder artwork, so every screen has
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

Do things at the "TV" while it runs, which the app should then show:

```sh
curl localhost:8085/stop                # and /play, /pause, /resume, /next
curl localhost:8085/seek/3000           # to a time in seconds
curl localhost:8085/watched/movie/3     # and /unwatched, and episode instead of movie
curl localhost:8085/drop                # closes the TCP connections
curl localhost:8085/silent              # keeps them open without answering; /answer ends it
```

Playing faster or slower works as in Kodi: only once "Sync playback to display" is on, which it isn't
at the start.

## Adding it to Kore on the emulator

Add a media center by hand with these settings:

- Address `10.0.2.2` (the emulator's name for your computer), port `8085`
- TCP port `9090`, or HTTP only to try the app without notifications; turn off the EventServer

Then pull down on Movies, TV Shows or Music to load the library.

The library starts fresh each time the server starts, so changes from a previous run are gone.
