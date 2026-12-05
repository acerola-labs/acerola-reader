# Versões do Android

Cada versão é uma seção `## X.Y.Z · data`, escrita na `release/X.Y.Z` junto com o bump. O
`android-release.yml` publica essa seção como texto da release do GitHub (a página de onde se
baixa o APK); sem ela, a release não sai.

## Como montar o texto da release

Quem lê é quem vai instalar o APK. Escreva para essa pessoa, não para quem programa.

1. **Destaques**: uma a três linhas com o que mais importa nesta versão.
2. Depois, só as seções que tiverem algo, nesta ordem:
   - `### Novidades`: o que a pessoa passa a conseguir fazer.
   - `### Correções`: o que estava errado e agora funciona.
   - `### Mudanças e melhorias`: o que ficou diferente ou mais rápido.
   - `### Atenção`: o que quebra ou pede ação (reinstalar, parear de novo, dado que muda).
   - `### Dependências`: só quando a pessoa sente (segurança, compatibilidade).
3. Cada item numa linha, começando pelo nome da coisa em negrito: `- **Tela de sync:** …`.
4. Fora do texto: CI, refatoração, teste, lint, docs internas e nomes de classe ou arquivo.

## 1.2.1 · 5 dez 2026

Sem mudanças para quem usa: a versão sai junto com a do desktop, para os dois apps ficarem na mesma numeração.

## 1.2.0 · 4 dez 2026

A conexão fora da rede local agora é só pelo seu próprio relay: o app não usa mais o relay do Acerola.

### Mudanças e melhorias

- **Tela de sync:** some a opção "Usar o relay do Acerola"; sobram os relays próprios e a opção "Usar o relay do Iroh".
- **Relays próprios:** a lista já abre expandida quando você ainda não adicionou nenhum.
- **Só rede local:** o texto explica que, para conectar fora da sua rede, é preciso um relay próprio ou um ticket da Iroh Services.

### Atenção

- **Fora da rede local:** quem usava o relay do Acerola precisa configurar um relay próprio ou um ticket da Iroh Services para continuar sincronizando.

## 1.1.2 · 29 nov 2026

Ícone e mascote novos da marca Acerola (a 1.1.1 não chegou a ser publicada).

### Mudanças e melhorias

- **Ícone do app:** a acerola nova, com fundo, primeiro plano e a versão monocromática dos ícones
  temáticos do Android.
- **Mascote:** atualizada nas telas de boas-vindas, de vazio e de erro, com a acerola no brinco.

## 1.1.1 · 29 nov 2026

Ícone e mascote novos da marca Acerola.

### Mudanças e melhorias

- **Ícone do app:** a acerola nova, com fundo, primeiro plano e a versão monocromática dos ícones
  temáticos do Android.
- **Mascote:** atualizada nas telas de boas-vindas, de vazio e de erro, com a acerola no brinco.

## 1.1.0 · 23 nov 2026

Visual novo no padrão da marca Acerola, igual ao desktop.

### Novidades

- **Visual da marca:** tema gerado da marca, fontes e mascote.
- **Tela de erro:** uma tela só para qualquer erro, no lugar do aviso de travamento do sistema.
- **Estados vazio e carregando** no histórico, nos padrões, nas transferências e no leitor.

### Mudanças e melhorias

- **Tela de sync** em duas colunas no modo paisagem.
