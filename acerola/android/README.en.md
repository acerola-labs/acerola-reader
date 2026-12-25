# acerola-android

[Português](README.md) · **English**

Acerola is a manga and comic reader for Android, made for local collections. Point it at a folder on your device: the app finds the files, organizes your library and gets everything ready to read.

---

## Preview

> The app is available in English. The screenshots below still show it in Portuguese.

<p align="center">
  <img src="../../docs/github/ptbr/showcase/android-solo.png" alt="Acerola Reader on Android" width="80%">
</p>

---

## Gallery

<table>
  <tr>
    <td rowspan="2" valign="top" align="center">
      <img src="../../docs/github/ptbr/prints/android/reader.png" width="260" style="display:block;"><br>
      <sub><b>Reader</b></sub>
    </td>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/android/library.png" width="140"><br>
      <sub><b>Library</b></sub>
    </td>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/android/history.png" width="140"><br>
      <sub><b>History</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/android/settings.png" width="140"><br>
      <sub><b>Settings</b></sub>
    </td>
    <td></td>
  </tr>
</table>

---

```mermaid
flowchart LR
    Folder[Your folder<br/>on the device] --> Scan[Acerola scans it]
    Scan --> Library[Organized library]
    Library --> Metadata[Fetches covers<br/>and metadata]
    Library --> Reading[Start reading]
```

---

## Features

* **Library**

  * Scans the folder you choose automatically.
  * Detects new files.
  * Grid or list view.
  * Quick search.
  * Bookmarks to organize your comics.

* **Metadata**

  * Fetches cover, synopsis, author and genre automatically.
  * Works with MangaDex, AniList and ComicInfo.
  * Switch the metadata source whenever you want.

* **Reading**

  * Native support for `.cbz` and `.cbr`.
  * Automatic conversion from `.pdf` to `.cbz`.
  * Three reading modes: paged, vertical and webtoon.
  * Progress saved automatically.

* **History**

  * Quick access to what you read recently.

* **Customization**

  * Light and dark themes (following the system).
  * Naming templates to recognize chapters and volumes.

* **Sync between devices**

  * Pairing by QR code or connection code, with no account.
  * Automatic discovery on the same network.
  * History, progress and chapters synced straight between devices.
  * Browse another device's library from Android.
  * Access from outside your network through your own relay or Iroh Services.

---

## How it works

```mermaid
flowchart TD
    A[Open the app] --> B[Grant storage permission]
    B --> C[Choose the collection folder]
    C --> D[Automatic scan]
    D --> E[Library ready]

    E --> F{Next step}

    F --> G[Sync metadata]
    F --> H[Open a comic]

    H --> I[Pick a chapter]
    I --> J[Start reading]
```

1. Open the app.
2. Grant the storage permission.
3. Choose the folder where your collection is stored.
4. Wait for the automatic scan.
5. Sync the metadata to download covers and information.
6. Open a comic and start reading.

---

## Supported formats

| Format | Description                                      |
| ------ | ------------------------------------------------ |
| `.cbz` | Comic Book ZIP (a ZIP with images inside)        |
| `.cbr` | Comic Book RAR (a RAR with images inside)        |
| `.pdf` | Converted to `.cbz` automatically during the scan |

---

## Ecosystem

### acerola-desktop

Acerola for Android talks directly to [acerola-desktop](../desktop/README.en.md), and to other Android devices, over encrypted P2P:

* Your computer's library shows up on Android, and you pick what to bring over.
* Your reading progress and history follow you.
* Comics and chapters move from one device to another.
* On the same network, devices find each other on their own (mDNS).
* Outside it, access goes through your own [acerola-relay](https://github.com/acerola-labs/acerola-relay) or an Iroh Services ticket, with no router ports to open and no VPN to set up.
