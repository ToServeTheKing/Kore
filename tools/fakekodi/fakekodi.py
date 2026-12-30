#!/usr/bin/env python3
"""A stand-in Kodi media center, for trying Kore on an emulator without a real TV.

It answers Kodi's JSON-RPC over HTTP and TCP, notifications included, with an invented library (movies, TV shows, music), a queue
and a movie that plays, and draws placeholder artwork. Nothing here talks to a real Kodi.
See README.md beside this file for how to use it.
"""
import argparse, json, socket, sys, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PLAYING = True
PAUSED = False
# The playback clock: where it was at a time, and how fast it has run since
CLOCK_AT, CLOCK_POSITION = time.time(), 700.0
TEMPO = 1.0
DISPLAY_SYNC = False
VOLUME = 60
VERBOSE = False

def playing():
    return PLAYING

def playhead():
    run = 0 if PAUSED or not PLAYING else TEMPO
    return min(CLOCK_POSITION + (time.time() - CLOCK_AT) * run, MOVIE["runtime"])

def set_clock(seconds):
    global CLOCK_AT, CLOCK_POSITION
    CLOCK_AT, CLOCK_POSITION = time.time(), max(0.0, float(seconds))

# Kodi's TCP server, which also announces what happens
CLIENTS, CLIENTS_LOCK = [], threading.Lock()
SILENT = False   # keeps connections open without answering, as a TV that lost power does

def notify(method, data=None):
    if SILENT: return
    message = json.dumps({"jsonrpc": "2.0", "method": method, "params": {"sender": "xbmc", "data": data}}).encode()
    with CLIENTS_LOCK:
        for client in list(CLIENTS):
            try: client.sendall(message)
            except OSError: CLIENTS.remove(client)

def notify_player(event, **more):
    data = {"item": {"id": MOVIE["id"], "type": MOVIE["type"]},
            "player": {"playerid": 1, "speed": 0 if PAUSED else 1, **more}}
    notify("Player." + event, data)

def notify_watched(item):
    notify("VideoLibrary.OnUpdate", {"item": {"id": item["id"], "type": item["type"]}, "playcount": item["playcount"]})

def start_playing(item, at=0):
    """Plays an item, first ending what played"""
    global PLAYING, PAUSED, MOVIE, TEMPO
    if PLAYING: end_playing(quiet=True)
    MOVIE, PLAYING, PAUSED, TEMPO = item, True, False, 1.0
    set_clock(at)
    notify_player("OnPlay"); notify_player("OnAVStart")

def end_playing(quiet=False):
    """Stops, noting where, or that it was watched when near the end, as Kodi does"""
    global PLAYING
    if not PLAYING: return
    at, total = playhead(), MOVIE["runtime"]
    PLAYING = False
    set_clock(0)
    MOVIE["lastplayed"] = time.strftime("%Y-%m-%d %H:%M:%S")
    if at > total * 0.9:
        MOVIE["playcount"] += 1
        MOVIE["resume"] = {"position": 0, "total": 0}
    elif at > 180: MOVIE["resume"] = {"position": at, "total": total}
    count_watched()
    if not quiet: notify("Player.OnStop", {"item": {"id": MOVIE["id"], "type": MOVIE["type"]}, "end": at > total * 0.9})
    notify_watched(MOVIE)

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

def count_watched():
    for show in SHOWS:
        show["watchedepisodes"] = sum(1 for e in EPISODES if e["tvshowid"] == show["tvshowid"] and e["playcount"])
        show["playcount"] = 1 if show["watchedepisodes"] >= show["episode"] else 0
    for season in SEASONS:
        season["watchedepisodes"] = sum(1 for e in EPISODES if e["tvshowid"] == season["tvshowid"]
                                        and e["season"] == season["season"] and e["playcount"])

def library(method, params):
    params = params or {}
    # Watched changes stick, so a sync after them reads them back
    if method in ("VideoLibrary.SetMovieDetails", "VideoLibrary.SetEpisodeDetails"):
        items, key = (MOVIES, "movieid") if "Movie" in method else (EPISODES, "episodeid")
        for item in items:
            if item[key] == params.get(key):
                if "playcount" in params:
                    item["playcount"] = params["playcount"]
                    if params["playcount"]: item["lastplayed"] = time.strftime("%Y-%m-%d %H:%M:%S")
                if "lastplayed" in params: item["lastplayed"] = params["lastplayed"]
                if "resume" in params: item["resume"] = params["resume"]
                count_watched()
                notify_watched(item)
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
    global PAUSED, VOLUME, TEMPO, DISPLAY_SYNC
    params = params or {}
    if VERBOSE:
        sys.stderr.write("%s %s\n" % (method, json.dumps(params)[:200] if params else "")); sys.stderr.flush()
    if method.startswith("Player.") and not PLAYING and method not in ("Player.Open", "Player.GetActivePlayers", "Player.GetItem"):
        raise ValueError("Failed to execute method.")
    if method == "Player.Stop":
        end_playing()
        return "OK"
    if method == "Player.Open":
        item = params.get("item") or {}
        chosen = next((m for m in MOVIES if m["movieid"] == item.get("movieid")), None) or \
                 next((e for e in EPISODES if e["episodeid"] == item.get("episodeid")), None)
        if chosen: start_playing(chosen, chosen["resume"]["position"] if (params.get("options") or {}).get("resume") else 0)
        return "OK"
    if method == "Player.Seek":
        value = params.get("value")
        if isinstance(value, dict) and "time" in value: value = value["time"]
        elif isinstance(value, dict) and "step" in value: value = value["step"]
        steps = {"smallforward": 30, "smallbackward": -30, "bigforward": 600, "bigbackward": -600}
        if value in list(steps): to = playhead() + steps[value]
        else: to = value.get("hours", 0) * 3600 + value.get("minutes", 0) * 60 + value.get("seconds", 0)
        set_clock(min(to, MOVIE["runtime"]))
        notify_player("OnSeek", time=t(playhead()))
        return {"time": t(playhead()), "totaltime": t(MOVIE["runtime"])}
    if method == "Player.SetTempo":
        if not DISPLAY_SYNC: raise ValueError("Failed to execute method.")
        set_clock(playhead()); TEMPO = float(params["tempo"])
        notify_player("OnSpeedChanged")
        return {"tempo": TEMPO}
    if method == "XBMC.GetInfoLabels":
        return {l: {"Player.PlaySpeed": "%.2f" % TEMPO}.get(l, "") for l in params["labels"]}
    if method == "XBMC.GetInfoBooleans":
        # Like a Raspberry Pi, it can restart and shut down but not suspend
        return {b: b in ("System.CanReboot", "System.CanPowerDown") or
                   (b == "Player.TempoEnabled" and PLAYING and DISPLAY_SYNC) for b in params["booleans"]}
    if method == "Settings.SetSettingValue":
        if params["setting"] == "videoplayer.usedisplayasclock": DISPLAY_SYNC = params["value"]
        return True
    if method == "Settings.GetSettingValue":
        return {"value": DISPLAY_SYNC if params.get("setting") == "videoplayer.usedisplayasclock" else False}
    if method == "Application.SetVolume":
        volume = params.get("volume")
        if volume == "increment": VOLUME = min(100, VOLUME + 5)
        elif volume == "decrement": VOLUME = max(0, VOLUME - 5)
        elif isinstance(volume, int): VOLUME = max(0, min(100, volume))
        notify("Application.OnVolumeChanged", {"volume": VOLUME, "muted": False})
        return VOLUME
    if method == "Player.PlayPause":
        play = params.get("play", "toggle")
        set_clock(playhead())
        PAUSED = not PAUSED if play == "toggle" else not play
        notify_player("OnPause" if PAUSED else "OnResume")
        return {"speed": 0 if PAUSED else 1}
    if method == "Player.GoTo" and MOVIE in QUEUE:
        to = params.get("to")
        index = QUEUE.index(MOVIE)
        if to == "next": index = min(index + 1, len(QUEUE) - 1)
        elif to == "previous": index = max(index - 1, 0)
        elif isinstance(to, int): index = max(0, min(to, len(QUEUE) - 1))
        start_playing(QUEUE[index])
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
        elapsed = playhead()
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
    if method == "Addons.GetAddons": return {"addons": [], "limits": lim(0)}
    if method == "Favourites.GetFavourites": return {"favourites": [], "limits": lim(0)}
    if method == "PVR.GetChannelGroups": return {"channelgroups": [], "limits": lim(0)}
    sys.stderr.write("unhandled %s %s\n" % (method, json.dumps(params)[:200]))
    return "OK"

def answer(body):
    reply = {"jsonrpc": "2.0", "id": body.get("id")}
    try: reply["result"] = result(body.get("method"), body.get("params"))
    except (ValueError, StopIteration) as e: reply["error"] = {"code": -32100, "message": str(e) or "Not found"}
    return reply

def serve_tcp(bind, port):
    """Kodi's TCP server: JSON objects one after the other, with nothing between them"""
    server = socket.create_server((bind, port))
    def client(connection):
        with CLIENTS_LOCK: CLIENTS.append(connection)
        text, decoder = "", json.JSONDecoder()
        try:
            while True:
                data = connection.recv(65536)
                if not data: break
                text += data.decode()
                while text.strip():
                    try: body, end = decoder.raw_decode(text.lstrip())
                    except ValueError: break
                    text = text.lstrip()[end:]
                    if not SILENT: connection.sendall(json.dumps(answer(body)).encode())
        except OSError: pass
        with CLIENTS_LOCK:
            if connection in CLIENTS: CLIENTS.remove(connection)
        connection.close()
    while True: threading.Thread(target=client, args=(server.accept()[0],), daemon=True).start()

def control(path):
    """What someone does at the TV, or what happens to it, from a browser or curl"""
    global SILENT, PAUSED
    parts = path.strip("/").split("/")
    if parts[0] == "play": start_playing(MOVIE)
    elif parts[0] == "stop": end_playing()
    elif parts[0] == "pause": result("Player.PlayPause", {"play": False})
    elif parts[0] == "resume": result("Player.PlayPause", {"play": True})
    elif parts[0] == "next": result("Player.GoTo", {"to": "next"})
    elif parts[0] == "seek": set_clock(int(parts[1])); notify_player("OnSeek", time=t(playhead()))
    elif parts[0] in ("watched", "unwatched"):
        items = MOVIES if parts[1] == "movie" else EPISODES
        item = next(i for i in items if i["id"] == int(parts[2]))
        item["playcount"], item["resume"] = int(parts[0] == "watched"), {"position": 0, "total": 0}
        count_watched(); notify_watched(item)
    elif parts[0] == "drop":
        with CLIENTS_LOCK:
            for c in CLIENTS: c.shutdown(socket.SHUT_RDWR)
    elif parts[0] == "silent": SILENT = True
    elif parts[0] == "answer": SILENT = False
    else: return None
    return "%s, %s at %d s\n" % (path, ("paused" if PAUSED else "playing") if PLAYING else "idle", playhead())

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))) or b"{}")
        data = json.dumps(answer(body)).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        said = control(self.path)
        if said:
            data = said.encode()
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
    parser.add_argument("--tcp-port", type=int, default=9090, help="port for JSON-RPC over TCP (default 9090)")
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
    threading.Thread(target=serve_tcp, args=(args.bind, args.tcp_port), daemon=True).start()
    try:
        ThreadingHTTPServer((args.bind, args.port), Handler).serve_forever()
    except KeyboardInterrupt:
        pass
