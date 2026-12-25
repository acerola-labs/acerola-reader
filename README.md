# Acerola

**Português** · [English](README.en.md)

<p align="center">
  <img src="docs/github/ptbr/showcase/duo-overlap.png" alt="Acerola Reader no Android e no desktop" width="85%">
</p>

<p align="center">
  <a href="docs/github/ptbr/brag.mp4">
    <img src="docs/github/ptbr/brag.jpg" alt="Assista ao vídeo de lançamento da Acerola" width="60%">
  </a><br>
  <sub>Vídeo de lançamento</sub>
</p>

Ecossistema de leitura de quadrinhos/mangás locais com sincronização 100% P2P entre dispositivos — sem servidor central, sem conta, sem nuvem.

Este é um monorepo: cada plataforma vive isolada em `acerola/`, com sua própria stack e seu próprio README completo. Nenhuma plataforma depende diretamente de outra — o Android e o desktop consomem a biblioteca [acerola-p2p](https://github.com/acerola-labs/acerola-p2p) por tag git no `Cargo.toml`.

## Ferramentas necessárias

- [`cargo-make`](https://github.com/sagiegurari/cargo-make) (`cargo install cargo-make`) — usado pelos crates Rust individualmente (veja o [CONTRIBUTING.md](CONTRIBUTING.md)) e pelas tarefas de manutenção do monorepo inteiro, definidas no [`makefile.toml`](makefile.toml) da raiz. Com ele instalado: `cargo make clean` limpa o `target/` de todos os crates Rust do repo (`acerola/desktop/src-tauri`, `acerola/android/native/rust`) de uma vez.

| Pasta | Plataforma | Stack | Leia mais |
| --- | --- | --- | --- |
| [`acerola/android/`](acerola/android/README.md) | App Android nativo | Kotlin + Jetpack Compose | [acerola/android/README.md](acerola/android/README.md) |
| [`acerola/desktop/`](acerola/desktop/README.md) | App Desktop | Rust + Tauri + Svelte 5 | [acerola/desktop/README.md](acerola/desktop/README.md) |

A biblioteca P2P e o relay têm repositório próprio: [acerola-p2p](https://github.com/acerola-labs/acerola-p2p) e [acerola-relay](https://github.com/acerola-labs/acerola-relay).

## Instalação

- **Android**: APK assinado, disponível nos [GitHub Releases](https://github.com/acerola-labs/acerola-reader/releases). Ainda não publicado na Play Store.
- **Desktop (Windows)**: [Microsoft Store](https://apps.microsoft.com/detail/9ngfr81q429z), o único pacote assinado com certificado confiável. Os binários soltos publicados nos [GitHub Releases](https://github.com/acerola-labs/acerola-reader/releases) (`.exe`, `.msi`, `.msix`) **não têm certificado** — o Windows SmartScreen vai avisar ao instalar.

## Como as peças se conectam

```mermaid
flowchart LR
    Android["acerola/android/"] --> P2P["acerola-p2p\n(biblioteca compartilhada)"]
    Desktop["acerola/desktop/"] --> P2P
    P2P -.->|"acesso remoto\nsem abrir portas"| Relay["acerola-relay\n(seu próprio relay)"]
```

`acerola/android/` e `acerola/desktop/` nunca se enxergam diretamente — cada um implementa sua própria FFI/binding para consumir o `acerola-p2p`. Toda comunicação entre dispositivos é P2P direta na mesma rede (LAN via mDNS). Fora dela, a conexão passa pelo seu próprio relay ([acerola-relay](https://github.com/acerola-labs/acerola-relay)) ou pela rede da Iroh Services, com um ticket da sua conta.

## Documentação

- Como contribuir: [CONTRIBUTING.md](CONTRIBUTING.md)
- Política de privacidade: [PRIVACY_POLICY.md](PRIVACY_POLICY.md)
- Licença: [LICENSE](LICENSE) (MPL-2.0, para todo o monorepo)
- TODO centralizado do monorepo (todos os componentes): [TODO.md](TODO.md)
- Assets usados nos READMEs (GitHub): [`docs/github/`](docs/github/)
- Site de documentação: [docs.reader.acerola.app](https://docs.reader.acerola.app) (código em [`docs/web/`](docs/web/))
- Suporte: [support@acerola.app](mailto:support@acerola.app)
- Contato geral: [contact@acerola.app](mailto:contact@acerola.app)
