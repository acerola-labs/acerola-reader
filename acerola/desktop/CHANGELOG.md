# Changelog do desktop

Registro técnico de tudo que muda no desktop, com o porquê, para quem mantém o código. O texto
para quem instala o app continua no [`RELEASE.md`](RELEASE.md).

Cada mudança entra em `## Não lançado` no mesmo PR que a faz. Na `release/X.Y.Z`, a seção vira
`## X.Y.Z · data`.

## Não lançado

## 1.3.0 · 2 jan 2027

### Corrigido

- **Histórico do Android não entrava no desktop (`abb23dad`):** o `chapter_sort` e a data da leitura
  usavam formatos diferentes nos dois apps.
  - **Como:** `chapter_sort` sem zeros à esquerda e datas em milissegundos, como no Android. As
    migrações 22 e 23 convertem o que já está no banco.
- **Pedidos do outro aparelho sem resposta (`4dd08ef8`):** a `acerola-p2p` 1.1.3 também escuta os
  pedidos nas conexões que ela mesma inicia.
- **Reconstruir a biblioteca apagava o histórico (`75352a1d`):** agora ele e as opções do quadrinho
  são mantidos. O mesmo commit valida os nomes recebidos de outro aparelho.
- **Pasta ilegível contava como vazia (`b6a70163`):** os quadrinhos e o histórico dela eram apagados.
- **Telas abrem no topo e o histórico não pisca ao sincronizar (`7ff1c676`).**

### Mudado

- **Capas do outro aparelho (`a5469715`):** vão em miniatura, ficam em disco e são pedidas 8 por vez.
- **Dependências (`de9d2268`, `c996958b`):** SvelteKit 3, Storybook 11, Vitest 5, WebdriverIO 10 e as
  majors do Rust (sqlx 0.9, reqwest, aes-gcm, keyring).
- **`acerola-p2p` por tag git (`eb225765`):** sai do repositório próprio, com iroh 1.7.
- **Arquivos do mesmo assunto em pastas (`53efb821`):** no lugar de prefixo no nome.
- **Ícone maior no Windows:** o fundo ocupa o quadro inteiro (era 80%) e a acerola cresceu 30%.
  - **Por quê:** o ícone usava a arte de macOS, com margem em volta, e na barra de tarefas ficava
    menor que os outros apps.
  - **Como:** a fonte agora é `src-tauri/icons/icon.svg` (o `foreground.svg` da marca, sem
    alteração). O MSIX copia o `icon.png`. O `icon.icns` não mudou: no macOS a margem é o padrão.

## 1.2.2 · 19 dez 2026

### Segurança

- **zip 9 na leitura de CBZ (`3886e914`):** o zip 8.6 tinha 1 alerta crítico e 3 altos (escrita
  fora da pasta de extração, symlink sem limite, decoder legado e diferença de parser entre
  cabeçalhos). No zip 9, `name()` devolve `Result<Cow<str>, ZipError>`, tratado em cada ponto.
- **rustls 0.23.49 e fast-xml-parser 5.12.1 (`ab6d5dcb`):** atualizações de segurança.

### Removido

- **MSIX sem a `broadFileSystemAccess` (18 dez 2026):** a task `init-msix`
  (`src-tauri/makefile.toml`) não adiciona mais essa capability ao `Package.appxmanifest`.
  - **Por quê:** a certificação da Microsoft Store (app `9NGFR81Q429Z`, revisão de 15 dez 2026)
    negou o uso dela com base na política 10.6.3 (Capabilities) e pediu para remover ou justificar
    de novo.
  - **Por que não faz falta:** ela só vale para as APIs `Windows.Storage` (`StorageFile`,
    `StorageFolder`), que o desktop não usa. O app é empacotado como full trust
    (`EntryPoint="Windows.FullTrustApplication"` + `runFullTrust`, padrão do `winapp init`) e lê e
    grava com `std::fs`/`tokio::fs`, com a permissão do próprio usuário. Num teste local, um
    executável empacotado do mesmo jeito, sem a capability e com identidade de pacote confirmada,
    leu e gravou em `Documents`, `Downloads`, `C:\` e `D:\`.
  - **Histórico:** ela entrou no `4589cfc7` (9 jul 2026), no mesmo commit que liberou a pasta da
    biblioteca no `fs_scope` e no `asset_protocol_scope` do Tauri. As correções de arquivo no
    MSIX que vieram depois foram no Tauri (CSP com `http://asset.localhost`, `d05db3fc`); a do P2P
    foram as capabilities de rede (`3dd93bef`), que continuam no manifesto.
  - **Falta validar:** gerar o MSIX e testar no app real a pasta da biblioteca fora de Documentos,
    a reabertura do app e o envio e recebimento por P2P.
- **Comando `open_filesystem_access_settings`:** abria a tela de privacidade da
  `broadFileSystemAccess` (`ms-settings:privacy-broadfilesystemaccess`). Saiu do `lib.rs` e do
  registro em `bios/mod.rs`. O front nunca o chamava, e sem a capability a tela não tem o que
  configurar.
