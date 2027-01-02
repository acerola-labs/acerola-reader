# Acerola

[Português](README.md) · **English**

<p align="center">
  <img src="docs/github/en/showcase/duo-overlap.png" alt="Acerola Reader on Android and desktop" width="85%">
</p>

<p align="center">
  <a href="docs/github/en/brag.mp4">
    <img src="docs/github/en/brag.jpg" alt="Watch the Acerola launch video" width="60%">
  </a><br>
  <sub>Launch video</sub>
</p>

A reading ecosystem for the comics and manga you keep on your own devices, with 100% P2P sync between them: no central server, no account, no cloud.

This is a monorepo: each platform lives on its own under `acerola/`, with its own stack and its own full README. No platform depends directly on another: Android and desktop both consume the [acerola-p2p](https://github.com/acerola-labs/acerola-p2p) library through a git tag in `Cargo.toml`.

## Required tools

- [`cargo-make`](https://github.com/sagiegurari/cargo-make) (`cargo install cargo-make`): used by each Rust crate (see [CONTRIBUTING.md](CONTRIBUTING.md), in Portuguese) and by the maintenance tasks of the whole monorepo, defined in the root [`makefile.toml`](makefile.toml). Once it is installed, `cargo make clean` clears the `target/` of every Rust crate in the repo (`acerola/desktop/src-tauri`, `acerola/android/native/rust`) in one go.

| Folder | Platform | Stack | Read more |
| --- | --- | --- | --- |
| [`acerola/android/`](acerola/android/README.en.md) | Native Android app | Kotlin + Jetpack Compose | [acerola/android/README.en.md](acerola/android/README.en.md) |
| [`acerola/desktop/`](acerola/desktop/README.en.md) | Desktop app | Rust + Tauri + Svelte 5 | [acerola/desktop/README.en.md](acerola/desktop/README.en.md) |

The P2P library and the relay have their own repositories: [acerola-p2p](https://github.com/acerola-labs/acerola-p2p) and [acerola-relay](https://github.com/acerola-labs/acerola-relay).

## Installation

- **Android**: signed APK, available on [GitHub Releases](https://github.com/acerola-labs/acerola-reader/releases). Not on the Play Store yet.
- **Desktop (Windows)**: [Microsoft Store](https://apps.microsoft.com/detail/9ngfr81q429z), the only package signed with a trusted certificate. The standalone binaries on [GitHub Releases](https://github.com/acerola-labs/acerola-reader/releases) (`.exe`, `.msi`, `.msix`) **are not signed**, so Windows SmartScreen will warn you when you install them.

## How the pieces connect

```mermaid
flowchart LR
    Android["acerola/android/"] --> P2P["acerola-p2p\n(shared library)"]
    Desktop["acerola/desktop/"] --> P2P
    P2P -.->|"remote access\nno open ports"| Relay["acerola-relay\n(your own relay)"]
```

`acerola/android/` and `acerola/desktop/` never see each other directly: each one has its own FFI/binding to consume `acerola-p2p`. Devices on the same network always talk directly, peer to peer (LAN over mDNS). Outside it, the connection goes through your own relay ([acerola-relay](https://github.com/acerola-labs/acerola-relay)) or through the Iroh Services network, with a ticket from your account.

## Documentation

- How to contribute: [CONTRIBUTING.md](CONTRIBUTING.md) (in Portuguese)
- Privacy policy: [docs.reader.acerola.app](https://docs.reader.acerola.app/en/docs/privacy-policy) ([Portuguese original](PRIVACY_POLICY.md))
- License: [LICENSE](LICENSE) (MPL-2.0, for the whole monorepo)
- Single TODO for the monorepo, covering every component: [TODO.md](TODO.md) (in Portuguese)
- Images used in the READMEs (GitHub): [`docs/github/`](docs/github/)
- Documentation site: [docs.reader.acerola.app](https://docs.reader.acerola.app/en) (source in [`docs/web/`](docs/web/))
- Support: [support@acerola.app](mailto:support@acerola.app)
- General contact: [contact@acerola.app](mailto:contact@acerola.app)
