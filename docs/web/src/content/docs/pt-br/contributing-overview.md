---
title: Visão geral
description: Como o monorepo é organizado e as regras que valem para qualquer contribuição.
section: Contribuindo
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

O Acerola é um **monorepo**: cada plataforma vive isolada em `acerola/`, com sua própria stack, seu próprio README e seu próprio guia de contribuição completo. Nenhuma plataforma depende diretamente de outra. O Android e o desktop consomem a biblioteca [acerola-p2p](https://github.com/acerola-labs/acerola-p2p), que tem repositório próprio, por tag git no `Cargo.toml`.

<CardGrid>
	<Card title="acerola/android" icon={SmartphoneIcon} badge="Android">Kotlin + Jetpack Compose</Card>
	<Card title="acerola/desktop" icon={MonitorIcon} badge="Desktop">Rust + Tauri + Svelte 5</Card>
	<Card title="acerola-p2p" icon={NetworkIcon} badge="P2P">Biblioteca P2P compartilhada (iroh / QUIC), em repositório próprio</Card>
	<Card title="acerola-relay" icon={PackageIcon} badge="Relay">Relay de acesso remoto, feito em cima do iroh, em repositório próprio</Card>
</CardGrid>

```mermaid
flowchart LR
    Android["acerola/android/"] --> P2P["acerola-p2p<br/>biblioteca compartilhada"]
    Desktop["acerola/desktop/"] --> P2P
    P2P -.->|"acesso remoto<br/>sem abrir portas"| Relay["acerola-relay"]
```

`acerola/android/` e `acerola/desktop/` nunca se enxergam diretamente — cada um implementa sua própria FFI/binding para consumir o `acerola-p2p`. Toda comunicação entre dispositivos é P2P direta (LAN via mDNS) ou via o relay (`acerola-relay`) quando fora da mesma rede.

## Ferramentas necessárias

[`cargo-make`](https://github.com/sagiegurari/cargo-make) é usado pelos crates Rust individualmente — veja o guia de cada plataforma — e pelas tarefas de manutenção do monorepo inteiro, definidas no `makefile.toml` da raiz:

```bash
cargo install cargo-make
```

Com ele instalado, execute o comando abaixo para limpar o `target/` de todos os crates Rust do repositório (`acerola/desktop/src-tauri`, `acerola/android/native/rust`) de uma só vez:

```bash
cargo make clean
```

## Regras que valem para o monorepo inteiro

- **Escopo por PR**: um PR deve tocar uma única plataforma (`acerola/android/`, `acerola/desktop/` ou `docs/web/`), salvo mudanças de fato compartilhadas (docs raiz, `LICENSE`, `PRIVACY_POLICY.md`).
- **Convenção de commit**: `[tag](escopo): descrição`, por exemplo `[fix](desktop): corrige leak de conexão no reader`. O `tag` pode ser `feat`, `fix`, `docs`, `refactor`, `perf`, `test`, `style`, `chore`, `ci` ou `merge`; o `escopo` é `android`, `desktop`, `web` (para `docs/web/`) ou `monorepo` para mudanças na raiz.
- **Testes**: cada plataforma tem seu próprio runner e sua própria automação via `cargo-make`/Gradle/Vitest — veja o guia específico antes de rodar testes manualmente.
- **`acerola-p2p` é dependência por tag git**: uma mudança na biblioteca sai numa release do [repositório dela](https://github.com/acerola-labs/acerola-p2p), e a tag sobe nos dois `Cargo.toml` (`acerola/desktop/src-tauri` e `acerola/android/native/rust`) no mesmo PR.

<Callout type="note" title="Onde encontrar o guia de cada plataforma">

As próximas páginas desta seção cobrem como rodar e testar cada plataforma localmente. Para o resto (padrões de código detalhados, setup completo do ambiente), o guia específico de cada plataforma é a fonte de verdade.

</Callout>
