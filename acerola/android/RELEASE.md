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

## 1.3.0 · 2 jan 2027

A biblioteca do outro aparelho abre mais rápido, e suas imagens e capítulos ficam mais protegidos nas trocas de arquivo.

### Correções

- **Biblioteca do computador:** abrir pelo celular não fica mais esperando até dar erro.
- **Relay:** trocar o relay reinicia a conexão sozinho, sem precisar desligar e ligar.
- **Capítulos e capas recebidos:** só substituem os atuais depois de salvos por inteiro.
- **Capa, banner e metadados:** trocar ou limpar não apaga mais outras imagens da pasta.
- **Apagar quadrinho:** o app avisa quando a pasta não pôde ser apagada.
- **Padrões de nome:** um padrão editado vale na hora.
- **Indicador de sincronização:** não some mais antes de a sincronização terminar.
- **Abertura do app:** o app abre mesmo quando a sincronização não consegue iniciar.

### Mudanças e melhorias

- **Capas do outro aparelho:** chegam mais rápido e ficam salvas, sem baixar de novo.
- **Visual:** botões, etiquetas e barras sobre as capas têm fundo sólido, mais fácil de ler.

### Atenção

- **Celular novo ou restaurado:** a identidade de sincronização não vai mais no backup do Android. Depois de restaurar um backup, pareie os aparelhos de novo.
- **Sincronização:** atualize também o Acerola do computador para a 1.3.0, para ter as correções nos dois lados.

## 1.2.1 · 6 dez 2026

Ajustes internos de manutenção: nada muda no uso do app.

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
