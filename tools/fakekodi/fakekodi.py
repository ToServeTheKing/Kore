#!/usr/bin/env python3
"""A stand-in Kodi media center, for trying Kore on an emulator without a real TV.

It answers Kodi's JSON-RPC over HTTP with an invented library (movies, TV shows, music), a queue
and a movie that plays, and draws placeholder artwork. Nothing here talks to a real Kodi.
See README.md beside this file for how to use it.
"""
import argparse, json, sys, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

START = time.time()
PLAYING = True
PAUSED = False
VOLUME = 60
VERBOSE = False

def playing():
    return PLAYING

def t(seconds):
    seconds = int(seconds)
    return {"hours": seconds // 3600, "minutes": seconds // 60 % 60, "seconds": seconds % 60, "milliseconds": 0}

def lim(n):
    return {"start": 0, "end": n, "total": n}

MOVIE = None  # set below, from the library


# A made-up library: invented titles, a few watched, a few part-way through
import hashlib, io, random, urllib.parse
R = random.Random(4)
MOVIE_TITLES = ["The Lighthouse Keeper's Daughter", "Northbound", "Paper Moons", "A Quiet Harbor", "Ember Falls",
    "The Last Orchard", "Glass Rivers", "Midnight at the Depot", "Small Hours", "Kingdom of Salt", "The Tin Parade",
    "Winter Signal", "Copper Sky", "The Long Way Round", "Foxglove", "Sundown Express", "Harbor Lights",
    "The Clockmaker", "Wild Acre", "Station Eleven Forty", "The Velvet Map", "Lantern Season", "Blue Meridian",
    "Hollow Creek", "Second Sunrise", "The Paper Kite", "Iron Bloom", "Under the Juniper"]
GENRES = ["Drama", "Comedy", "Adventure", "Family", "Mystery", "Romance", "Animation", "Documentary", "Thriller"]
SHOW_TITLES = [("Maple Street", 3, 10), ("The Night Desk", 2, 8), ("Tidewater", 4, 6), ("Pocket Planet", 2, 12),
    ("Small Town Detectives", 3, 8), ("Kitchen Table", 1, 10), ("Starlight Diner", 2, 6)]

STREAMS = {"audio": [{"channels": 2, "codec": "aac", "language": "eng"}], "subtitle": [{"language": "eng"}],
           "video": [{"aspect": 1.78, "codec": "h264", "duration": 1800, "height": 1080, "width": 1920}]}

def art(kind, key):
    return "image://fake/%s/%s/" % (kind, key)

MOVIES = []
for i, title in enumerate(MOVIE_TITLES, start=1):
    runtime = R.randint(80, 150) * 60
    watched = i % 4 == 0
    position = runtime * R.uniform(0.2, 0.8) if i in (3, 11, 19) else 0
    MOVIES.append({"movieid": i, "id": i, "type": "movie", "label": title, "title": title,
        "year": R.choice(range(1958, 2026)), "runtime": runtime, "rating": round(R.uniform(5.5, 8.9), 1),
        "genre": R.sample(GENRES, 2), "plot": "An invented film for trying out the remote.", "tagline": "",
        "playcount": 1 if watched else 0, "dateadded": "2026-%02d-%02d 12:00:00" % (1 + i % 12, 1 + i % 27),
        "lastplayed": ("2026-12-%02d 20:00:00" % (1 + i % 16)) if (watched or position) else "",
        "resume": {"position": position, "total": runtime if position else 0},
        "art": {"poster": art("poster", "movie%d" % i), "fanart": art("fanart", "movie%d" % i)},
        "thumbnail": art("poster", "movie%d" % i), "fanart": art("fanart", "movie%d" % i),
        "file": "/movies/%d.mkv" % i, "cast": [], "director": [], "studio": [], "country": [], "writer": [],
        "tag": [], "showlink": [], "mpaa": "", "votes": "100", "streamdetails": STREAMS})

SHOWS, SEASONS, EPISODES = [], [], []
eid = 1
for s, (title, nseasons, per) in enumerate(SHOW_TITLES, start=1):
    total = nseasons * per
    watched_upto = [total, per + 3, 2, 0, per * 2 - 1, 5, 0][s - 1]
    for season in range(1, nseasons + 1):
        for e in range(1, per + 1):
            n = (season - 1) * per + e
            position = 900.0 if n == watched_upto + 1 and s in (2, 5) else 0
            EPISODES.append({"episodeid": eid, "id": eid, "type": "episode", "tvshowid": s, "showtitle": title,
                "season": season, "episode": e, "label": "Episode %d" % e, "title": "Chapter %d" % n,
                "playcount": 1 if n <= watched_upto else 0, "runtime": 1800 + 60 * (s % 4),
                "firstaired": "20%02d-%02d-%02d" % (10 + season, 1 + e % 12, 1 + e), "plot": "",
                "rating": 7.5, "file": "/tv/%d/%d.mkv" % (s, eid),
                "lastplayed": ("2026-12-%02d 21:00:00" % (1 + s)) if n <= watched_upto + 1 and watched_upto else "",
                "dateadded": "2026-11-%02d 10:00:00" % (1 + s),
                "resume": {"position": position, "total": 1800 if position else 0},
                "art": {"thumb": art("thumb", "ep%d" % eid)}, "thumbnail": art("thumb", "ep%d" % eid),
                "cast": [], "director": [], "writer": [], "streamdetails": STREAMS})
            eid += 1
        sw = sum(1 for ep in EPISODES if ep["tvshowid"] == s and ep["season"] == season and ep["playcount"])
        SEASONS.append({"seasonid": len(SEASONS) + 1, "tvshowid": s, "showtitle": title, "season": season,
            "label": "Season %d" % season, "episode": per, "watchedepisodes": sw, "playcount": 1 if sw == per else 0,
            "art": {"poster": art("poster", "show%d" % s)}, "thumbnail": art("poster", "show%d" % s), "fanart": ""})
    SHOWS.append({"tvshowid": s, "id": s, "type": "tvshow", "label": title, "title": title, "year": 2010 + s,
        "premiered": "%d-09-01" % (2010 + s), "episode": total, "watchedepisodes": min(watched_upto, total),
        "season": nseasons, "genre": R.sample(GENRES, 2), "plot": "An invented show for trying out the remote.",
        "rating": round(R.uniform(6.5, 9.0), 1), "playcount": 1 if watched_upto >= total else 0,
        "lastplayed": ("2026-12-%02d 21:00:00" % (1 + s)) if watched_upto else "",
        "dateadded": "2026-%02d-10 10:00:00" % (6 + s % 6), "studio": [], "mpaa": "", "cast": [], "tag": [],
        "art": {"poster": art("poster", "show%d" % s), "fanart": art("fanart", "show%d" % s)},
        "thumbnail": art("poster", "show%d" % s), "fanart": art("fanart", "show%d" % s), "file": ""})

def page(items, node, params):
    params = params or {}
    limits = params.get("limits") or {}
    start, end = limits.get("start", 0), limits.get("end", len(items))
    end = len(items) if end in (-1, None) else min(end, len(items))
    return {node: items[start:end], "limits": {"start": start, "end": end, "total": len(items)}}

def in_progress(items, params):
    f = (params or {}).get("filter") or {}
    if f.get("field") == "inprogress":
        return [i for i in items if i["resume"]["position"] > 0]
    return items

def library(method, params):
    params = params or {}
    # Watched changes stick, so a sync after them reads them back
    if method in ("VideoLibrary.SetMovieDetails", "VideoLibrary.SetEpisodeDetails"):
        items, key = (MOVIES, "movieid") if "Movie" in method else (EPISODES, "episodeid")
        for item in items:
            if item[key] == params.get(key):
                if "playcount" in params: item["playcount"] = params["playcount"]
                if "resume" in params: item["resume"] = params["resume"]
        for show in SHOWS:
            show["watchedepisodes"] = sum(1 for e in EPISODES if e["tvshowid"] == show["tvshowid"] and e["playcount"])
        for season in SEASONS:
            season["watchedepisodes"] = sum(1 for e in EPISODES if e["tvshowid"] == season["tvshowid"]
                                            and e["season"] == season["season"] and e["playcount"])
        return "OK"
    if method == "VideoLibrary.GetMovies": return page(in_progress(MOVIES, params), "movies", params)
    if method == "VideoLibrary.GetMovieDetails":
        return {"moviedetails": next(m for m in MOVIES if m["movieid"] == params.get("movieid"))}
    if method == "VideoLibrary.GetTVShows": return page(SHOWS, "tvshows", params)
    if method == "VideoLibrary.GetTVShowDetails":
        return {"tvshowdetails": next(s for s in SHOWS if s["tvshowid"] == params.get("tvshowid"))}
    if method == "VideoLibrary.GetSeasons":
        return page([s for s in SEASONS if s["tvshowid"] == params.get("tvshowid")], "seasons", params)
    if method == "VideoLibrary.GetEpisodes":
        eps = [e for e in EPISODES if params.get("tvshowid") in (None, -1, e["tvshowid"])
               and params.get("season") in (None, -1, e["season"])]
        return page(in_progress(eps, params), "episodes", params)
    if method == "VideoLibrary.GetEpisodeDetails":
        return {"episodedetails": next(e for e in EPISODES if e["episodeid"] == params.get("episodeid"))}
    return None


# Made-up music: artists, albums and songs, with genre ids as Kodi has them
MUSIC_GENRES = ["Folk", "Jazz", "Indie", "Electronic", "Soul", "Classical"]
ARTIST_NAMES = ["The Paper Lanterns", "Mira Vale", "Northern Static", "June & the Harbor", "Otto Fernsby",
                "Glasswing", "The Quiet Engines", "Sol Amaro"]
ALBUM_NAMES = ["Low Tide Radio", "Small Fires", "Hollow Bones", "Night Market", "Weather Report",
               "Cedar & Smoke", "Long Division", "Afterglow", "The Blue Hour", "Field Notes", "Static Bloom",
               "Second Light"]
WORDS = ["River", "Lantern", "Morning", "Glass", "Paper", "Echo", "Harbor", "Ember", "Silver", "Hollow",
         "Northern", "Quiet", "Wire", "Velvet", "Orchard", "Signal", "Dust", "Tide", "Garden", "Satellite"]
ARTISTS = [{"artistid": i, "artist": n, "label": n, "description": "An invented artist.",
            "genre": [MUSIC_GENRES[i % len(MUSIC_GENRES)]], "thumbnail": art("artist", "artist%d" % i),
            "fanart": art("fanart", "artist%d" % i)} for i, n in enumerate(ARTIST_NAMES, start=1)]
GENRE_LIST = [{"genreid": i, "title": g, "label": g, "thumbnail": ""} for i, g in enumerate(MUSIC_GENRES, start=1)]
ALBUMS, SONGS = [], []
sid = 1
for a, name in enumerate(ALBUM_NAMES, start=1):
    artist = ARTISTS[(a - 1) % len(ARTISTS)]
    genre = artist["genre"][0]
    ALBUMS.append({"albumid": a, "title": name, "label": name, "displayartist": artist["artist"],
                   "artist": [artist["artist"]], "artistid": [artist["artistid"]], "year": 1994 + a * 2,
                   "genre": [genre], "rating": 7.0, "albumlabel": "Fake Records", "description": "",
                   "playcount": a % 3, "thumbnail": art("album", "album%d" % a), "fanart": artist["fanart"],
                   "lastplayed": "2026-12-%02d 18:00:00" % (1 + a)})
    for n in range(1, 9 + a % 4):
        title = "%s %s" % (WORDS[(a * 3 + n) % len(WORDS)], WORDS[(a + n * 7) % len(WORDS)])
        SONGS.append({"songid": sid, "albumid": a, "album": name, "title": title, "label": title, "track": n,
                      "disc": 1, "duration": 150 + (sid * 37) % 180, "file": "/music/%d/%d.flac" % (a, n),
                      "thumbnail": art("album", "album%d" % a), "fanart": artist["fanart"],
                      "artist": [artist["artist"]], "artistid": [artist["artistid"]],
                      "displayartist": artist["artist"], "albumartist": [artist["artist"]],
                      "albumartistid": [artist["artistid"]], "genre": [genre],
                      "genreid": [MUSIC_GENRES.index(genre) + 1], "playcount": 0, "rating": 0})
        sid += 1

def music(method, params):
    params = params or {}
    if method == "AudioLibrary.GetArtists": return page(ARTISTS, "artists", params)
    if method == "AudioLibrary.GetGenres": return page(GENRE_LIST, "genres", params)
    if method == "AudioLibrary.GetAlbums": return page(ALBUMS, "albums", params)
    if method == "AudioLibrary.GetSongs": return page(SONGS, "songs", params)
    if method == "AudioLibrary.GetRecentlyPlayedAlbums":
        return page(sorted(ALBUMS, key=lambda a: a["lastplayed"], reverse=True)[:8], "albums", params)
    return None

# Placeholder artwork: a colour per item, its title, drawn once and kept
_images = {}
def image(path):
    from PIL import Image, ImageDraw, ImageFont
    url = urllib.parse.unquote(path[len("/image/"):])
    if url in _images: return _images[url]
    parts = url.replace("image://fake/", "").strip("/").split("/")
    kind, key = (parts + ["", ""])[:2]
    size = {"poster": (400, 600), "fanart": (960, 540), "thumb": (480, 270)}.get(kind, (400, 400))
    h = hashlib.md5(key.encode()).digest()
    top, bottom = (h[0], h[1], h[2]), (h[3] // 3, h[4] // 3, h[5] // 3)
    im = Image.new("RGB", size)
    d = ImageDraw.Draw(im)
    for y in range(size[1]):
        f = y / size[1]
        d.line([(0, y), (size[0], y)], fill=tuple(int(a * (1 - f) + b * f) for a, b in zip(top, bottom)))
    title = ""
    if key.startswith("movie"): title = MOVIES[int(key[5:]) - 1]["title"]
    elif key.startswith("show"): title = SHOWS[int(key[4:]) - 1]["title"]
    elif key.startswith("album"): title = ALBUMS[int(key[5:]) - 1]["title"]
    elif key.startswith("artist"): title = ARTISTS[int(key[6:]) - 1]["artist"]
    elif key.startswith("ep"): e = EPISODES[int(key[2:]) - 1]; title = "%s %dx%02d" % (e["showtitle"], e["season"], e["episode"])
    if kind != "fanart" and title:
        try: font = ImageFont.truetype("DejaVuSans-Bold.ttf", size[0] // 12)
        except OSError: font = ImageFont.load_default()
        words, lines, line = title.split(), [], ""
        for w in words:
            if d.textlength((line + " " + w).strip(), font=font) > size[0] * 0.85: lines.append(line); line = w
            else: line = (line + " " + w).strip()
        lines.append(line)
        y = size[1] - (len(lines) + 1) * size[0] // 10
        for l in lines:
            d.text((size[0] * 0.07, y), l, fill=(255, 255, 255), font=font); y += size[0] // 10
    buf = io.BytesIO(); im.save(buf, "JPEG", quality=80)
    _images[url] = buf.getvalue()
    return _images[url]

MOVIE = MOVIES[6]
# The video queue: the playing movie first
QUEUE = [MOVIES[i] for i in (6, 1, 4, 11, 19, 23)]

def result(method, params):
    global PLAYING, PAUSED, MOVIE, VOLUME
    if VERBOSE:
        sys.stderr.write("%s %s\n" % (method, json.dumps(params)[:200] if params else "")); sys.stderr.flush()
    if method == "Player.Stop": PLAYING = False
    if method == "Player.Open":
        PLAYING, PAUSED = True, False
        item = (params or {}).get("item") or {}
        chosen = next((m for m in MOVIES if m["movieid"] == item.get("movieid")), None) or \
                 next((e for e in EPISODES if e["episodeid"] == item.get("episodeid")), None)
        if chosen: MOVIE = chosen
        return "OK"
    if method == "Application.SetVolume":
        volume = (params or {}).get("volume")
        if volume == "increment": VOLUME = min(100, VOLUME + 5)
        elif volume == "decrement": VOLUME = max(0, VOLUME - 5)
        elif isinstance(volume, int): VOLUME = max(0, min(100, volume))
        return VOLUME
    if method == "Player.PlayPause":
        PAUSED = not PAUSED
        return {"speed": 0 if PAUSED else 1}
    if method == "Player.GoTo" and MOVIE in QUEUE:
        to = (params or {}).get("to")
        index = QUEUE.index(MOVIE)
        if to == "next": index = min(index + 1, len(QUEUE) - 1)
        elif to == "previous": index = max(index - 1, 0)
        elif isinstance(to, int): index = max(0, min(to, len(QUEUE) - 1))
        MOVIE, PAUSED = QUEUE[index], False
        return "OK"
    found = library(method, params)
    if found is None: found = music(method, params)
    if found is not None: return found
    on = playing()
    if method == "JSONRPC.Ping": return "pong"
    if method == "JSONRPC.Version": return {"version": {"major": 13, "minor": 5, "patch": 0}}
    if method == "JSONRPC.Introspect": return {}
    if method == "Application.GetProperties":
        return {"volume": VOLUME, "muted": False, "name": "Kodi",
                "version": {"major": 21, "minor": 1, "revision": "", "tag": "stable"}}
    if method == "Player.GetActivePlayers":
        return [{"playerid": 1, "type": "video", "playertype": "internal"}] if on else []
    if method == "Player.GetProperties":
        elapsed = (time.time() - START + 700) % MOVIE["runtime"]
        return {"speed": 0 if PAUSED else 1, "position": QUEUE.index(MOVIE) if MOVIE in QUEUE else 0, "time": t(elapsed), "totaltime": t(MOVIE["runtime"]), "percentage": elapsed * 100 / MOVIE["runtime"],
                "playlistid": 1, "shuffled": False, "repeat": "off", "type": "video",
                "canseek": True, "partymode": False, "live": False, "audiostreams": [], "subtitles": [],
                "subtitleenabled": False, "currentaudiostream": None, "currentsubtitle": None, "videostreams": []}
    if method == "Player.GetItem": return {"item": MOVIE if on else {"type": "unknown", "label": ""}}
    if method == "Playlist.GetItems":
        items = QUEUE if on else []
        return {"items": items, "limits": lim(len(items))}
    if method == "Playlist.Swap":
        a, b = params["position1"], params["position2"]
        QUEUE[a], QUEUE[b] = QUEUE[b], QUEUE[a]
        return "OK"
    if method == "Playlist.Insert":
        item = params.get("item") or {}
        movie = next((m for m in MOVIES if m["movieid"] == item.get("movieid")), None)
        if movie: QUEUE.insert(params["position"], movie)
        return "OK"
    if method == "Playlist.Remove":
        del QUEUE[params["position"]]
        return "OK"
    if method == "Playlist.GetPlaylists": return [{"playlistid": 0, "type": "audio"}, {"playlistid": 1, "type": "video"}]
    for name, node in [("GetMovies", "movies"), ("GetTVShows", "tvshows"), ("GetEpisodes", "episodes"),
                       ("GetSeasons", "seasons"), ("GetAlbums", "albums"), ("GetArtists", "artists"),
                       ("GetSongs", "songs"), ("GetGenres", "genres"), ("GetMusicVideos", "musicvideos"),
                       ("GetRecentlyPlayedAlbums", "albums"), ("GetRecentlyAddedMovies", "movies")]:
        if method.endswith("." + name): return {node: [], "limits": lim(0)}
    if method == "Settings.GetSettingValue": return {"value": False}
    if method == "Addons.GetAddons": return {"addons": [], "limits": lim(0)}
    if method == "Favourites.GetFavourites": return {"favourites": [], "limits": lim(0)}
    if method == "PVR.GetChannelGroups": return {"channelgroups": [], "limits": lim(0)}
    sys.stderr.write("unhandled %s %s\n" % (method, json.dumps(params)[:200]))
    return "OK"

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))) or b"{}")
        reply = {"jsonrpc": "2.0", "id": body.get("id"), "result": result(body.get("method"), body.get("params"))}
        data = json.dumps(reply).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        global PLAYING
        if self.path in ("/play", "/stop"):
            # Switch between a movie playing and nothing playing, from a browser or curl
            PLAYING = self.path == "/play"
            data = ("playing\n" if PLAYING else "idle\n").encode()
            self.send_response(200)
            self.send_header("Content-Type", "text/plain")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)
            return
        if not self.path.startswith("/image/") or not HAVE_PIL:
            self.send_response(404); self.end_headers(); return
        data = image(self.path)
        self.send_response(200)
        self.send_header("Content-Type", "image/jpeg")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *args):
        pass

try:
    import PIL  # noqa: F401
    HAVE_PIL = True
except ImportError:
    HAVE_PIL = False

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="A stand-in Kodi media center for trying Kore without a real TV.")
    parser.add_argument("--port", type=int, default=8085, help="port to listen on (default 8085)")
    parser.add_argument("--bind", default="127.0.0.1",
                        help="address to listen on (default 127.0.0.1; an emulator reaches it at 10.0.2.2)")
    parser.add_argument("--idle", action="store_true", help="start with nothing playing")
    parser.add_argument("--verbose", action="store_true", help="print every JSON-RPC call")
    args = parser.parse_args()
    PLAYING = not args.idle
    VERBOSE = args.verbose
    if not HAVE_PIL:
        sys.stderr.write("Pillow is not installed: artwork is off (pip install pillow to turn it on)\n")
    sys.stderr.write("Fake Kodi on http://%s:%d, %s\n" % (args.bind, args.port, "playing" if PLAYING else "idle"))
    try:
        ThreadingHTTPServer((args.bind, args.port), Handler).serve_forever()
    except KeyboardInterrupt:
        pass
