---
title: Overview
description: How the monorepo is organized and the rules that apply to any contribution.
section: Contributing
order: 1
---

<script>
	import Callout from '#lib/components/acerola-callout/acerola-callout.svelte';
	import CardGrid from '#lib/mdsvex/card/card-grid.svelte';
	import Card from '#lib/mdsvex/card/card.svelte';
	import SmartphoneIcon from '@lucide/svelte/icons/smartphone';
	import MonitorIcon from '@lucide/svelte/icons/monitor';
	import NetworkIcon from '@lucide/svelte/icons/network';
	import PackageIcon from '@lucide/svelte/icons/package';
</script>

Acerola is a **monorepo**: each platform lives isolated under `acerola/`, with its own stack, its own README, and its own full contribution guide. No platform depends directly on another. Android and desktop consume the [acerola-p2p](https://github.com/acerola-labs/acerola-p2p) library, which has its own repository, by git tag in `Cargo.toml`.

<CardGrid>
	<Card title="acerola/android" icon={SmartphoneIcon} badge="Android">Kotlin + Jetpack Compose</Card>
	<Card title="acerola/desktop" icon={MonitorIcon} badge="Desktop">Rust + Tauri + Svelte 5</Card>
	<Card title="acerola-p2p" icon={NetworkIcon} badge="P2P">Shared P2P library (iroh / QUIC), in its own repository</Card>
	<Card title="acerola-relay" icon={PackageIcon} badge="Relay">Remote access relay, built on top of iroh, in its own repository</Card>
</CardGrid>

```mermaid
flowchart LR
    Android["acerola/android/"] --> P2P["acerola-p2p<br/>shared library"]
    Desktop["acerola/desktop/"] --> P2P
    P2P -.->|"remote access<br/>no port forwarding"| Relay["acerola-relay"]
```

`acerola/android/` and `acerola/desktop/` never see each other directly — each implements its own FFI/binding to consume `acerola-p2p`. All communication between devices is either direct P2P (LAN via mDNS) or through the relay (`acerola-relay`) when devices aren't on the same network.

## Tools you need

[`cargo-make`](https://github.com/sagiegurari/cargo-make) is used by the individual Rust crates — see each platform's guide — and by the maintenance tasks for the whole monorepo, defined in the root `makefile.toml`:

```bash
cargo install cargo-make
```

With it installed, run the command below to remove the `target/` directory of every Rust crate in the repo (`acerola/desktop/src-tauri`, `acerola/android/native/rust`) in one go:

```bash
cargo make clean
```

## Rules that apply to the whole monorepo

- **One platform per PR**: a PR should touch a single platform (`acerola/android/`, `acerola/desktop/` or `docs/web/`), except for changes that are genuinely shared (root docs, `LICENSE`, `PRIVACY_POLICY.md`).
- **Commit convention**: `[tag](scope): description`, e.g. `[fix](desktop): fix connection leak in the reader`. `tag` can be `feat`, `fix`, `docs`, `refactor`, `perf`, `test`, `style`, `chore`, `ci`, or `merge`; `scope` is `android`, `desktop`, `web` (for `docs/web/`), or `monorepo` for root-level changes.
- **Tests**: each platform has its own runner and its own automation via `cargo-make`/Gradle/Vitest — check the platform-specific guide before running tests manually.
- **`acerola-p2p` is a git tag dependency**: a change to the library ships in a release of [its own repository](https://github.com/acerola-labs/acerola-p2p), and the tag goes up in both `Cargo.toml` files (`acerola/desktop/src-tauri` and `acerola/android/native/rust`) in the same PR.

<Callout type="note" title="Where to find each platform's guide">

The next pages in this section cover how to run and test each platform locally. For everything else (detailed code standards, full environment setup), the platform-specific guide is the source of truth.

</Callout>
