---
title: Architecture
description: How Android, Desktop, Relay, and the shared libs connect, and how device sync works.
section: Concepts
order: 1
---

<script>
	import CardGrid from '#lib/mdsvex/card/card-grid.svelte';
	import Card from '#lib/mdsvex/card/card.svelte';
</script>

Acerola is a **monorepo**: each platform lives isolated, with its own stack, and none depends directly on another. Android and desktop consume the [acerola-p2p](https://github.com/acerola-labs/acerola-p2p) library, which has its own repository, by git tag in `Cargo.toml`.

<CardGrid>
	<Card title="acerola/android">Kotlin + Jetpack Compose</Card>
	<Card title="acerola/desktop">Rust + Tauri + Svelte 5</Card>
	<Card title="acerola-p2p">Shared P2P library (iroh / QUIC), in its own repository</Card>
	<Card title="acerola-relay">Remote access relay, built on top of iroh, in its own repository</Card>
</CardGrid>

## How the pieces connect

`acerola/android/` and `acerola/desktop/` never see each other directly — each implements its own FFI/binding to consume `acerola-p2p`. All communication between devices is either direct P2P (LAN via mDNS) or through a relay when devices aren't on the same network.

```mermaid
flowchart LR
    Android["Android"] --> P2P["acerola-p2p<br/>shared library"]
    Desktop["Desktop"] --> P2P
    P2P --> Relay["Relay<br/>remote access, no port forwarding"]
```

## How sync works

Library, history, and reading progress sync directly between the user's own devices — no account, no central database. How the connection happens depends on where the devices are and what's been configured:

```mermaid
flowchart TD
    Start["Two devices want to sync"] --> LAN{"Same local network?"}
    LAN -->|Yes| MDNS["mDNS discovery<br/>free, fully local"]
    LAN -->|No| Relay{"Relay configured?"}
    Relay -->|None| NoSync["No remote sync"]
    Relay -->|iroh's| IrohRelay["iroh's relay<br/>with an Iroh Services ticket"]
    Relay -->|User's own| UserRelay["User's own acerola-relay<br/>self-hosted, MPL-2.0"]
```

The three connectivity modes:

<CardGrid>
	<Card title="Local discovery (mDNS)">
		Default. Devices find each other on their own on the same Wi-Fi/LAN network — no traffic leaves the local network.
	</Card>
	<Card title="iroh's relay">
		When devices aren't on the same network and you turn this option on with the ticket from your Iroh Services account, <a href="https://iroh.computer" target="_blank" rel="noopener noreferrer">iroh</a>'s infrastructure enables the connection (NAT traversal). It only forwards end-to-end encrypted QUIC traffic — it never sees the content.
	</Card>
	<Card title="User's own relay">
		Anyone can run their own instance of <code>acerola-relay</code> (open source, MPL-2.0) on their own VPS. No third-party infrastructure is involved.
	</Card>
</CardGrid>

In all three cases the handshake and transport are the same (QUIC + TLS 1.3 via iroh) — only who brokers the connection changes when devices aren't on the same network. Details on what metadata each mode exposes live in the [Privacy Policy](/en/docs/privacy-policy).
