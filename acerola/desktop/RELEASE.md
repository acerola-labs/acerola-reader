# Versões do desktop

Cada versão é uma seção `## X.Y.Z · data`, escrita na `release/X.Y.Z` junto com o bump. O
`desktop-release.yml` publica essa seção como texto da release do GitHub (a página de onde se
baixam o EXE, o MSI e o MSIX); sem ela, a release não sai.

## Como montar o texto da release

Quem lê é quem vai instalar o app no Windows. Escreva para essa pessoa, não para quem programa.

1. **Destaques**: uma a três linhas com o que mais importa nesta versão.
2. Depois, só as seções que tiverem algo, nesta ordem:
   - `### Novidades`: o que a pessoa passa a conseguir fazer.
   - `### Correções`: o que estava errado e agora funciona.
   - `### Mudanças e melhorias`: o que ficou diferente ou mais rápido.
   - `### Atenção`: o que quebra ou pede ação (reinstalar, parear de novo, dado que muda).
   - `### Dependências`: só quando a pessoa sente (segurança, compatibilidade).
3. Cada item numa linha, começando pelo nome da coisa em negrito: `- **Tela de rede:** …`.
4. Fora do texto: CI, refatoração, teste, lint, docs internas e nomes de classe ou arquivo.

## 1.3.0 · 2 jan 2027

O que você lê no celular agora aparece no histórico do desktop, e a biblioteca do outro aparelho abre mais rápido.

### Correções

- **Histórico entre aparelhos:** a leitura feita no celular entra no desktop, e o último quadrinho lido fica em destaque.
- **Biblioteca do outro aparelho:** os pedidos não ficam mais sem resposta, o que fazia a tela esperar e mostrar erro.
- **Reconstruir a biblioteca:** o histórico de leitura e as opções de cada quadrinho são mantidos.
- **Pasta sem acesso:** se uma pasta não puder ser lida (HD desconectado, falta de permissão), os quadrinhos e o histórico dela não são apagados.
- **Busca:** encontra títulos com acento.
- **Telas:** abrem sempre no topo, e o histórico não pisca ao sincronizar.
- **Recebimento de arquivos:** uma transferência que falha não deixa arquivo temporário para trás, e os nomes recebidos de outro aparelho são validados.

### Mudanças e melhorias

- **Capas do outro aparelho:** chegam mais rápido e ficam salvas, sem baixar de novo.
- **Ícone do app:** maior na barra de tarefas do Windows.
- **Barra lateral:** o ícone da Rede fica centralizado.

### Atenção

- **Sincronização:** atualize também o Acerola do celular para a 1.3.0, para ter as correções nos dois lados.

## 1.2.2 · 19 dez 2026

O app da Microsoft Store deixa de pedir acesso a todos os seus arquivos, e a leitura de CBZ fica mais segura.

### Mudanças e melhorias

- **Acesso aos arquivos:** o app não pede mais a permissão de acesso amplo ao sistema de arquivos do Windows. Ele continua abrindo qualquer pasta que você escolher para a biblioteca e recebendo quadrinhos por P2P.

### Dependências

- **Leitura de CBZ:** a biblioteca que abre os arquivos CBZ foi atualizada e fecha falhas de segurança, entre elas a que deixava um arquivo malformado gravar fora da pasta de extração.
- **Conexões e metadados:** atualizações de segurança nas bibliotecas de conexão segura (rustls) e de leitura de XML.

## 1.2.1 · 6 dez 2026

Duas correções no leitor.

### Correções

- **Leitor:** o zoom não puxa mais a página para fora do lugar.
- **Leitor:** a página fica firme durante o salto por teclado.

## 1.2.0 · 4 dez 2026

A conexão fora da rede local agora é só pelo seu próprio relay: o app não usa mais o relay do Acerola.

### Mudanças e melhorias

- **Tela de rede:** some a opção "Usar o relay do Acerola"; sobram o relay próprio e a Iroh Services.
- **Só rede local:** o texto explica que, para conectar fora da sua rede, é preciso um relay próprio ou um ticket da Iroh Services.

### Atenção

- **Fora da rede local:** quem usava o relay do Acerola precisa configurar um relay próprio ou um ticket da Iroh Services para continuar sincronizando.

## 1.1.2 · 29 nov 2026

Ícone, logo e mascote novos da marca Acerola (a 1.1.1 não chegou a ser publicada).

### Mudanças e melhorias

- **Ícone do app** no Windows (barra de tarefas, atalho e instalador) com a acerola nova.
- **Logo e mascote** atualizados na barra lateral, nas telas de boas-vindas, de vazio e de erro.

## 1.1.1 · 29 nov 2026

Ícone, logo e mascote novos da marca Acerola.

### Mudanças e melhorias

- **Ícone do app** no Windows (barra de tarefas, atalho e instalador) com a acerola nova.
- **Logo e mascote** atualizados na barra lateral, nas telas de boas-vindas, de vazio e de erro.

## 1.1.0 · 23 nov 2026

Visual novo no padrão da marca Acerola.

### Novidades

- **Visual da marca:** tema, telas, diálogos, formulários e uma tela de erro única.
- **Quatro estados** (carregando, vazio, erro e pronto) no histórico e no quadrinho.

### Mudanças e melhorias

- **Erros** sem texto técnico cru, e todos os textos fixos traduzíveis.
- **Tela de rede** em duas colunas, com o QR fixo.

### Atenção

- **Identificador do app** passa a ser `app.acerola.reader`; os dados migram sozinhos.
