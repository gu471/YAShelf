# Test and improve the photos

*[Deutsche Fassung](FOTOTEST.md)*

"YAShelf-Test" is a second, small app just for trying out the cover photos. It takes the same four photos as YAShelf and sends them to the PC over your home network. The PC combines them, reports the result and keeps all the photos. This builds up a collection of real cases for measuring improvements.

YAShelf itself needs none of this and never talks to this PC.

## Principle: simple on the phone, more is fine on the PC

- **On phones and tablets**, scanning and taking photos must stay simple: no GPU, no network, and it has to work on older devices too.
- **On the PC**, learning and measuring may be demanding, with a GPU if you like. Only the result goes into the program, for example a few numbers used as weights.
- At present, everything runs on the CPU on the PC as well. There is no GPU support yet; it would be a welcome contribution.

## Set it up

1. Connect the phone over USB and install the test app:

```
bash bau testapp
```

2. Build the program for the PC:

```
bash bau :desktop:freigabe -Pziel=$HOME/.cache/yashelf/fototest/lib
```

3. Create the file `~/.cache/yashelf/fototest/buecher.tsv`. One book per line: title, tab, path to a clean image of the cover. Without an image you get photos but no verdict.

## Take photos

1. Leave the phone connected and start. The first time, this gives the app the address and the key. After that you can unplug the cable.

```
bash fototest
```

2. In the app, choose a book and tap "Starten" (start). First all books without light, then all with light. Then tap "Neuer Untergrund" (new surface).
3. After a few seconds, the terminal shows whether the edges are right.

Phone and PC must be on the same network, and a firewall must allow port 8790. The photos travel through your home network **unencrypted**, so use this only on your own network.

## Evaluate

Every run is stored in `~/.cache/yashelf/fototest/durchgaenge/<time>/`:

- `foto1.jpg` to `foto4.jpg`: the photos in full size
- `000.jpg`, `010.jpg` …: images from the viewfinder
- `ablauf.tsv`: what the viewfinder detected in each image
- `angaben.tsv`: book, surface, light
- `ergebnis.jpg`, `urteil.txt`: the finished picture and the verdict

For measuring, every run needs a file `wahr.tsv` with the correct corners, set by hand or with a tool of your own. Per line: name of the image without extension, tab, four corners as `x,y` from 0 to 1. Order: top left, top right, bottom right, bottom left. `-` means: no book visible.

```
foto1	0.21,0.18 0.79,0.19 0.80,0.84 0.20,0.83
```

The measuring tool then counts how often the frame is right:

```
bash bau :desktop:werkzeug "-Pangaben=--rahmenprobe|$HOME/.cache/yashelf/fototest/durchgaenge"
```

`--gewichte` searches for better weights for the corner detection. All tools are listed in [Technical notes and lessons learned](TECHNIK.en.md).

## Sharing photos

Photos show the publishers' covers and often your home as well. Please keep them out of the repo. Measurements or recreated images are more helpful.
