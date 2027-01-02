# Acerola Reader — regras do projeto

Leitor de quadrinhos e mangás local-first: Android (Kotlin + Compose), desktop (Tauri + Svelte),
sincronização P2P entre os dispositivos (pelo [acerola-p2p](https://github.com/acerola-labs/acerola-p2p)) e o portal de
documentação (`docs/web`).

## Regra core: mensagem de tag 🔒

Vale para toda tag deste repositório, sem exceção e sem desvio.

- A mensagem é **exatamente** `Versão X.Y.Z: <o que muda, numa frase>`, em português, para quem usa:
  `git tag -a v1.4.2 -m "Versão 1.4.2: cards clicáveis e o logo de cada app"`.
- `X.Y.Z` é o número da tag, e nada entre ele e os dois pontos.
- Nunca `[tipo](local): …`: esse formato é do commit de merge (`[merge](local): Versão X.Y.Z`), não
  da tag.

## Regra core: fluxo git 🔒

Vale para todo commit, branch, push e PR deste repositório, sem exceção e sem desvio.

- **Worktree sempre**: nada é salvo na pasta principal do projeto. Todo trabalho nasce em
  `git worktree add ../<repo>-<nome> -b feature/<nome> origin/develop`.
- **100% via PR**: `main` e `develop` não recebem commit, merge nem push direto. Tudo entra por
  pull request com base `develop`; título no mesmo formato do commit, `[tipo](local): Mensagem`.
- **Depois do merge**: apague a worktree e a branch (`git worktree remove`, `git branch -d`).
- **Imposto por código**: `scripts/git/branch-guard.sh` e `scripts/git/commit-msg.mjs`, pelo
  lefthook, bloqueiam o que fugir disso. Nunca use `--no-verify`: se bloquear, corrija a causa.

## Padrão Acerola — REGRA OBRIGATÓRIA

Antes de mexer, carregue a skill certa e siga-a:

| Vai mexer em | Skill |
|---|---|
| tela, componente, cor, fonte, ícone, peça de marca | `acerola-design` |
| nome, pasta, rota, banco, texto de tela, i18n, camada, licença | `acerola-project` |
| commit, branch, PR, issue, workflow, release | `acerola-git` |

- **Tudo que o usuário não vê é em inglês**: pastas, arquivos, rotas, identificadores, chaves,
  tabelas, colunas, modelos, logs e comentários de código.
- **i18n obrigatório**: nenhum texto de tela no código; chave em inglês e aninhada por assunto,
  sem `_`/`-` emendando contexto (`docs/web/messages/`, `acerola/desktop/svelte/messages/` e os
  `strings.xml` do Android).
- Commit `[tipo](local): Mensagem`; locais em `acerola.config.json` (`commit.scopes`).
- **Só três branches vivas: `main`, `develop` e a de trabalho.** Juntou, apaga (local e remota).
  Outra branch só fica se quem administra pedir de forma específica.
- `node scripts/design/check-design.mjs` e `node scripts/i18n/check-i18n.mjs` precisam passar
  (hooks do Claude, `pre-commit` do lefthook e CI). Exceção de design só com
  `design-allow: <motivo>` na linha.
- Licença MPL-2.0.

## Deste projeto

- **`acerola-p2p` é dependência por tag git** do Android e do desktop, do repositório `acerola-labs/acerola-p2p`:
  mudança na biblioteca sai numa release de lá, e aqui a tag sobe nos dois `Cargo.toml`
  (`acerola/desktop/src-tauri` e `acerola/android/native/rust`) no mesmo PR. Para testar antes da release,
  `[patch]` local, sem commitar. O relay é do `acerola-labs/acerola-relay`.
- Cores em `theme/colors/catppuccin.css` (web e desktop), cópia exata das cores do
  `tokens.css` do acerola-brand; raio, sombra, fonte e movimento no `theme/tokens.css`; classes
  `.ac-*` no `theme/components.css` (cópia do brand book).
- **Android**: `AcerolaColors.kt` e `Shape.kt` são gerados do `tokens.json` da marca por
  `node scripts/design/android-theme.mjs` (nunca editar à mão); a mascote vira VectorDrawable com
  `node scripts/design/android-mascot.mjs <svg> <xml>`. Fontes (DM Sans e Titan One, SIL OFL 1.1)
  em `ui/src/main/res/font/`, licenças em `ui/src/main/assets/licenses/`.
- **Logo e mascote**: Android e desktop levam os arquivos da marca como asset local (o app é open
  source e não depende da CDN). Só o `docs/web` puxa da CDN da marca, e só o que é da marca. A
  exceção é o logo da abertura (`AcerolaSplash`): ele é desenhado parte por parte e precisa do SVG na
  página, então `docs/web/src/lib/brand/acerola-logo-foreground.svg` é cópia exata do arquivo da
  marca. Mudou o logo no acerola-brand, copie de novo.
- **Tela de erro**: web e desktop usam `AcerolaErrorScreen` no `+error.svelte`; no Android é
  `Acerola.Component.ErrorScreen`, e a `ErrorActivity` (processo `:error`) recebe qualquer crash no
  lugar do diálogo do sistema (`ErrorActivity.installCrashHandler` no `AcerolaApplication`).
- Imports do front por `#lib/…` com extensão (`package.json` `imports`); funções puras em
  `lib/utils/<nome>.util.ts`.
- Cada app tem o seu guia: `acerola/desktop/CONTRIBUTING.md`.

## Desvios do padrão

- **Tags por app e canal**: `<app>/<canal>/vX.Y.Z`, com app `android`, `desktop` ou
  `docs` e canal `alpha`, `beta` ou `prod` (ex.: `desktop/prod/v1.0.2`), em vez de uma `vX.Y.Z` por
  repositório: cada app tem a sua versão e o seu canal. A tag continua sendo a única coisa que
  publica e precisa estar na `main`.
- **Versão no PR da release, por app**: `VERSION=X.Y.Z cargo make bump-<app>` na
  `release/X.Y.Z` (`bump-android` também sobe o `versionCode` em 1). Nenhum workflow faz
  commit: a `main` exige PR com aprovação e o GitHub não aceita o bot do Actions no bypass. Cada
  release confere a tag `<app>/<canal>/vX.Y.Z` contra os manifestos do app. O site de docs sai
  como imagem: a tag publica `ghcr.io/acerola-labs/acerola-reader-docs` (`web-deploy.yml`), com `X.Y.Z` no
  canal `prod` e `X.Y.Z-<canal>` no `alpha` e no `beta`. O deploy é do `acerola-labs/acerola-gitops`
  (Argo CD no k3s); variáveis e segredos ficam lá, nunca aqui.
- **Release do GitHub só para o Android e o desktop** (os apps que se baixam), cada um com o seu
  `RELEASE.md` (`acerola/android/RELEASE.md` e `acerola/desktop/RELEASE.md`; o da raiz só aponta
  para eles). A seção `## X.Y.Z · data` entra na `release/X.Y.Z` e vira o texto da release
  (`release-notes.mjs X.Y.Z <arquivo>`); sem ela, a release não sai. Como montar o texto está no topo
  de cada arquivo. O título leva o app, porque as duas saem no mesmo repositório:
  `Acerola Android vX.Y.Z` e `Acerola Desktop vX.Y.Z` (não `Versão X.Y.Z`). As docs não têm release do GitHub: a tag confere a versão e
  sobe os Storybooks e a imagem.
- **Pastas**: os apps moram em `acerola/<app>/`; o portal fica em `docs/web/` com local de commit
  `web`; o front do desktop fica em `acerola/desktop/svelte/` (o `src-tauri/` é a outra metade);
  `monorepo` é o local da configuração da raiz e de `scripts/`, para manter o histórico.
- **Pasta no lugar de prefixo e sufixo**: dois ou mais arquivos irmãos sobre o mesmo assunto viram
  uma pasta com o nome do assunto, nunca `history_handler.rs` e `history_entry_handler.rs` lado a
  lado. Modelos: `acerola/desktop/src-tauri/src/data/repositories/` e `infra/sync/protocol/`.
  - Em Rust o arquivo perde o prefixo (`history/entry_handler.rs`) e o `mod.rs` só declara e reexporta.
  - Classe Kotlin, componente e hook mantêm o nome inteiro, que é o que o arquivo exporta; só a pasta
    muda (`usecase/network/history/SyncHistoryWithPeerUseCase.kt`).
  - Hooks do desktop: pasta por assunto, com os nomes de `lib/contracts/`
    (`lib/hooks/comic/use-comic-chapters.svelte.ts`), e não `hooks/use-<nome>/` como na skill
    `acerola-project`: os hooks do mesmo assunto são lidos juntos.
  - Não mudam de lugar: rota pública (`docs/web/src/routes/api/`), classe do `AndroidManifest.xml`,
    `Worker` (o WorkManager guarda o nome da classe) e arquivo sozinho no assunto.
- **Chaves do Android**: nome de recurso do `strings.xml` não aninha, então a chave é em inglês e
  em snake_case (`action_home_select_folder`), a convenção do Android. O idioma base é o
  `values/` (pt-br) e o inglês fica em `values-en/`, com as mesmas chaves.
- **Android sem transparência**: botão, etiqueta, barra e texto sobre capa ou arte usam fundo sólido
  (`card`), nunca `bg-scrim/50`, vidro, desfoque ou degradê sobre a imagem. O `scrim` fica só no
  fundo escurecido atrás de sheet e diálogo e nas sombras.
- **Estrutura do Android**: o app é multi-módulo (`app`, `ui`, `core`, `data`, `infra`,
  `native`), não um `app/` só. O tema mora em `ui/…/common/ux/theme/` (`AcerolaColors.kt`, `Shape.kt`,
  `Type.kt`), e as telas em `ui/…/module/<área>/`.
