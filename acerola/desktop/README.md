# acerola-desktop

**Português** · [English](README.en.md)

Cliente desktop do ecossistema **acerola**. Aponte para uma pasta local com `.cbz`, `.cbr` ou `.pdf`: o app organiza a biblioteca, abre os quadrinhos e sincroniza direto com os seus outros dispositivos, sem conta e sem nuvem.

---

## Preview

<p align="center">
  <img src="../../docs/github/ptbr/showcase/desktop-solo.png" alt="Acerola Reader no desktop" width="80%">
</p>

---

## Galeria

<table>
  <tr>
    <td colspan="2" align="center">
      <img src="../../docs/github/ptbr/prints/desktop/reader.png" width="640"><br>
      <sub><b>Leitura</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/desktop/library.png" width="320"><br>
      <sub><b>Biblioteca</b></sub>
    </td>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/desktop/comic.png" width="320"><br>
      <sub><b>Quadrinho e capítulos</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/desktop/history.png" width="320"><br>
      <sub><b>Histórico</b></sub>
    </td>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/desktop/settings.png" width="320"><br>
      <sub><b>Configurações</b></sub>
    </td>
  </tr>
</table>

---

```mermaid
flowchart LR
    Pasta[Pasta local<br/>no computador] --> Scan[Desktop escaneia]
    Scan --> Biblioteca[Biblioteca organizada]
    Biblioteca --> Leitura[Leitura nativa]
    Biblioteca <--> P2P[acerola-p2p]
    P2P <--> Dispositivos[Android e outros desktops<br/>na rede local ou via relay]
```

---

## Funcionalidades

- **Biblioteca**

  - Escaneia automaticamente a pasta que você escolher.
  - Detecta novos arquivos.
  - Busca rápida e organização por marcadores.
  - Padrões de nome para reconhecer capítulos e volumes.

- **Metadados**

  - Capa, sinopse e autor pelo MangaDex, AniList ou ComicInfo.
  - Gera o `ComicInfo.xml` na pasta, se você quiser.

- **Leitura**

  - Suporte nativo para `.cbz` e `.cbr`.
  - Conversão automática de `.pdf` para `.cbz`.
  - Três modos de leitura: vertical, horizontal e webtoon.
  - Cache das páginas abertas e pré-carregamento das próximas.
  - Salvamento automático do progresso.

- **Sincronização entre dispositivos**

  - Pareamento por QR code ou código de conexão, sem conta.
  - Descoberta automática na mesma rede via mDNS.
  - Histórico, progresso e quadrinhos sincronizados direto entre os aparelhos, por P2P criptografado.
  - Biblioteca do outro dispositivo acessível pelo desktop.
  - Capítulos conferidos por SHA-256 na transferência.

- **Personalização**

  - Tema claro e escuro.
  - Interface em português e em inglês.

---

## Como funciona

```mermaid
flowchart TD
    A[Abrir o aplicativo] --> B[Selecionar pasta da coleção]
    B --> C[Escaneamento automático]
    C --> D[Biblioteca pronta]
    D --> F{Próximo passo}
    F --> G[Ler localmente]
    F --> H[Parear outro dispositivo na LAN via mDNS]
    F --> I[Parear fora da rede pelo seu relay]
```

1. Abra o aplicativo.
2. Selecione a pasta onde sua coleção está armazenada.
3. Aguarde o escaneamento automático da biblioteca.
4. Abra um quadrinho e comece a leitura.
5. Para sincronizar, abra a tela **Rede** nos dois dispositivos e use o QR code ou o código de conexão.
6. Fora da mesma rede, configure antes o seu próprio relay ou um ticket da Iroh Services na tela **Rede**.

---

## Formatos suportados

| Formato | Descrição                                              |
| ------- | ------------------------------------------------------ |
| `.cbz`  | Comic Book ZIP (ZIP contendo imagens)                  |
| `.cbr`  | Comic Book RAR (RAR contendo imagens)                  |
| `.pdf`  | Convertido automaticamente para `.cbz` no escaneamento |

---

## Conectividade

| Modo          | Mecanismo                                                             | Requisito                                |
| ------------- | --------------------------------------------------------------------- | ---------------------------------------- |
| Rede local    | mDNS + P2P direto na LAN                                              | Os dois dispositivos na mesma rede       |
| Relay próprio | Iroh + [acerola-relay](https://github.com/acerola-labs/acerola-relay) | Um relay seu, configurado nos dois lados |
| Iroh Services | Iroh + rede pública de relays                                         | Ticket da sua conta na Iroh Services     |

A rede local é o padrão. Nos três casos o tráfego é criptografado de ponta a ponta: o relay só encaminha a conexão e nunca vê o conteúdo.

---

## Ecossistema acerola

O acerola-desktop funciona sozinho. Os outros projetos completam o ecossistema:

| Projeto                                                        | Linguagem             | Papel                                               |
| -------------------------------------------------------------- | --------------------- | --------------------------------------------------- |
| [acerola-android](../android/README.md)                        | Kotlin                | App Android, que lê e sincroniza com o desktop      |
| acerola-desktop                                                | Rust + Tauri + Svelte | Este projeto                                        |
| [acerola-p2p](https://github.com/acerola-labs/acerola-p2p)     | Rust                  | Biblioteca P2P usada pelos dois apps                |
| [acerola-relay](https://github.com/acerola-labs/acerola-relay) | Rust + Svelte         | Relay para conectar dispositivos fora da mesma rede |

Licença MPL-2.0 — mesma licença de todo o ecossistema.
