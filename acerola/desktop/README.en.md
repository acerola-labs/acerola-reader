# acerola-desktop

[Português](README.md) · **English**

Desktop client of the **acerola** ecosystem. Point it at a local folder with `.cbz`, `.cbr` or `.pdf` files: the app organizes the library, opens your comics and syncs straight with your other devices, with no account and no cloud.

---

## Preview

<p align="center">
  <img src="../../docs/github/en/showcase/desktop-solo.png" alt="Acerola Reader on desktop" width="80%">
</p>

---

## Gallery

<table>
  <tr>
    <td colspan="2" align="center">
      <img src="../../docs/github/en/prints/desktop/reader.png" width="640"><br>
      <sub><b>Reader</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="../../docs/github/en/prints/desktop/library.png" width="320"><br>
      <sub><b>Library</b></sub>
    </td>
    <td align="center">
      <img src="../../docs/github/en/prints/desktop/comic.png" width="320"><br>
      <sub><b>Comic and chapters</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="../../docs/github/en/prints/desktop/history.png" width="320"><br>
      <sub><b>History</b></sub>
    </td>
    <td align="center">
      <img src="../../docs/github/en/prints/desktop/settings.png" width="320"><br>
      <sub><b>Settings</b></sub>
    </td>
  </tr>
</table>

---

```mermaid
flowchart LR
    Folder[Local folder<br/>on your computer] --> Scan[Desktop scans it]
    Scan --> Library[Organized library]
    Library --> Reading[Native reading]
    Library <--> P2P[acerola-p2p]
    P2P <--> Devices[Android and other desktops<br/>on the local network or via relay]
```

---

## Features

- **Library**

  - Scans the folder you choose automatically.
  - Detects new files.
  - Quick search, and bookmarks to organize your comics.
  - Naming templates to recognize chapters and volumes.

- **Metadata**

  - Cover, synopsis and author from MangaDex, AniList or ComicInfo.
  - Writes a `ComicInfo.xml` to the folder, if you want it.

- **Reading**

  - Native support for `.cbz` and `.cbr`.
  - Automatic conversion from `.pdf` to `.cbz`.
  - Three reading modes: vertical, horizontal and webtoon.
  - Caches the pages you opened and preloads the next ones.
  - Progress saved automatically.

- **Sync between devices**

  - Pairing by QR code or connection code, with no account.
  - Automatic discovery on the same network over mDNS.
  - History, progress and comics synced straight between devices, over encrypted P2P.
  - Browse another device's library from the desktop.
  - Chapters checked with SHA-256 during the transfer.

- **Customization**

  - Light and dark themes.
  - Interface in Portuguese and English.

---

## How it works

```mermaid
flowchart TD
    A[Open the app] --> B[Choose the collection folder]
    B --> C[Automatic scan]
    C --> D[Library ready]
    D --> F{Next step}
    F --> G[Read locally]
    F --> H[Pair another device on the LAN over mDNS]
    F --> I[Pair outside the network through your relay]
```

1. Open the app.
2. Choose the folder where your collection is stored.
3. Wait for the automatic library scan.
4. Open a comic and start reading.
5. To sync, open the **Network** screen on both devices and use the QR code or the connection code.
6. Outside the same network, first set up your own relay or an Iroh Services ticket on the **Network** screen.

---

## Supported formats

| Format | Description                                       |
| ------ | ------------------------------------------------- |
| `.cbz` | Comic Book ZIP (a ZIP with images inside)         |
| `.cbr` | Comic Book RAR (a RAR with images inside)         |
| `.pdf` | Converted to `.cbz` automatically during the scan |

---

## Connectivity

| Mode           | Mechanism                                                             | Requirement                              |
| -------------- | --------------------------------------------------------------------- | ---------------------------------------- |
| Local network  | mDNS + direct P2P on the LAN                                          | Both devices on the same network         |
| Your own relay | Iroh + [acerola-relay](https://github.com/acerola-labs/acerola-relay) | A relay of yours, set up on both sides   |
| Iroh Services  | Iroh + public relay network                                           | A ticket from your Iroh Services account |

The local network is the default. In all three cases traffic is encrypted end to end: the relay only forwards the connection and never sees the content.

---

## The acerola ecosystem

acerola-desktop works on its own. The other projects complete the ecosystem:

| Project                                                        | Language              | Role                                                |
| -------------------------------------------------------------- | --------------------- | --------------------------------------------------- |
| [acerola-android](../android/README.en.md)                     | Kotlin                | Android app, which reads and syncs with the desktop |
| acerola-desktop                                                | Rust + Tauri + Svelte | This project                                        |
| [acerola-p2p](https://github.com/acerola-labs/acerola-p2p)     | Rust                  | P2P library used by both apps                       |
| [acerola-relay](https://github.com/acerola-labs/acerola-relay) | Rust + Svelte         | Relay to connect devices outside the same network   |

MPL-2.0 license, the same across the whole ecosystem.
