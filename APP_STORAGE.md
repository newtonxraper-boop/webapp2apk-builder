# App storage folder (pics, videos, files)

Every generated Android app now has an **empty private folder** (`<app files>/appdata`) that the website can fill
with its own data: pictures, videos, audio, documents, JSON, anything. It is created on first launch, stays after
restarts, works offline, and needs **no storage permission**. It is only removed when the site deletes the files or the
user clears the app's storage.

| File | What it does |
|---|---|
| `StorageBridge.java` | `window.AndroidStorage` for the page + serves the files back to the page |
| `MainActivity.java` | Registers the bridge; answers `https://<site>/__appdata__/...` from the folder |

## Use it from the website
```js
if (window.AndroidStorage) {            // only exists inside the app
  // save a picture/video/file (base64 or a data: URL)
  AndroidStorage.saveBase64('photos/me.jpg', base64OrDataUrl);

  // big files (videos): send in chunks
  AndroidStorage.remove('videos/clip.mp4');
  AndroidStorage.appendBase64('videos/clip.mp4', chunk1);
  AndroidStorage.appendBase64('videos/clip.mp4', chunk2);

  // download straight from a URL into the folder (uses the site's login cookies)
  window.onSaved = (ok, path) => console.log(ok, path);
  AndroidStorage.saveFromUrl('https://site.com/a.mp4', 'videos/a.mp4', 'onSaved');

  // show it on the page
  img.src   = AndroidStorage.url('photos/me.jpg');   // https://<site>/__appdata__/photos/me.jpg
  video.src = AndroidStorage.url('videos/a.mp4');    // seeking works

  // text files
  AndroidStorage.saveText('notes/a.txt', 'hello');
  AndroidStorage.readText('notes/a.txt');

  // manage
  JSON.parse(AndroidStorage.list(''));       // [] when empty; items: name, path, size, modified, dir, url
  AndroidStorage.exists('photos/me.jpg');
  AndroidStorage.remove('photos');           // file or whole sub-folder
  AndroidStorage.makeDir('photos/2026/trip');   // sub-folders, any depth, created as the site wishes
  AndroidStorage.isDir('photos');
  JSON.parse(AndroidStorage.listAll(''));       // everything incl. all nested sub-folders
  AndroidStorage.move('photos/a.jpg', 'archive/a.jpg');  // rename/move file or folder
  AndroidStorage.size();                     // bytes used (string)
  AndroidStorage.clear();                    // empty the folder
}
```
Paths are relative to the folder. Sub-folders can be nested as deep as the site wants: `makeDir('a/b/c')` creates them,
and saving to `a/b/c/file.jpg` creates any missing folders automatically. `..` and paths outside the folder are rejected.

## Notes
- Only the app's own site (the app URL's host) can load files through `/__appdata__/`.
- `saveBase64` goes through the JS bridge, so for files over a few MB use `appendBase64` chunks (about 1-2 MB each)
  or `saveFromUrl`.
- Not yet compiled or run on a device: build the APK and test saving a picture and a video, then reopen the app offline.
- This is the Android app only; the desktop (Electron) apps are unchanged.
