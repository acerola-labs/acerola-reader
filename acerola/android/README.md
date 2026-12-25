# acerola-android

**Português** · [English](README.en.md)

Acerola é um leitor de mangá para Android focado em coleções locais. Basta apontar para uma pasta no dispositivo que o aplicativo encontra os arquivos, organiza automaticamente sua biblioteca e deixa tudo pronto para leitura.

---

## Preview

<p align="center">
  <img src="../../docs/github/ptbr/showcase/android-solo.png" alt="Acerola Reader no Android" width="80%">
</p>

---

## Galeria

<table>
  <tr>
    <td rowspan="2" valign="top" align="center">
      <img src="../../docs/github/ptbr/prints/android/reader.png" width="260" style="display:block;"><br>
      <sub><b>Leitura</b></sub>
    </td>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/android/library.png" width="140"><br>
      <sub><b>Biblioteca</b></sub>
    </td>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/android/history.png" width="140"><br>
      <sub><b>Histórico</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="../../docs/github/ptbr/prints/android/settings.png" width="140"><br>
      <sub><b>Configurações</b></sub>
    </td>
    <td></td>
  </tr>
</table>

---

```mermaid
flowchart LR
    Pasta[Sua pasta<br/>no dispositivo] --> Scan[Acerola escaneia]
    Scan --> Biblioteca[Biblioteca organizada]
    Biblioteca --> Metadados[Busca capas e<br/>metadados]
    Biblioteca --> Leitura[Comece a ler]
```

---

## Funcionalidades

* **Biblioteca**

  * Escaneia automaticamente a pasta que você escolher.
  * Detecta novos arquivos.
  * Visualização em grade ou lista.
  * Busca rápida.
  * Organização por marcadores.

* **Metadados**

  * Busca automaticamente capa, sinopse, autor e gênero.
  * Integração com MangaDex, AniList e ComicInfo.
  * Troca da fonte de metadados quando desejar.

* **Leitura**

  * Suporte nativo para `.cbz` e `.cbr`.
  * Conversão automática de `.pdf` para `.cbz`.
  * Três modos de leitura: paginado, vertical e webtoon.
  * Salvamento automático do progresso.

* **Histórico**

  * Acesso rápido aos mangás lidos recentemente.

* **Personalização**

  * Tema claro e escuro (seguindo o sistema).
  * Padrões de nome para reconhecer capítulos e volumes.

* **Sincronização entre dispositivos**

  * Pareamento por QR code ou código de conexão, sem conta.
  * Descoberta automática na mesma rede.
  * Histórico, progresso e capítulos sincronizados direto entre os aparelhos.
  * Biblioteca do outro dispositivo acessível pelo Android.
  * Acesso fora da rede pelo seu próprio relay ou pela Iroh Services.

---

## Como funciona

```mermaid
flowchart TD
    A[Abrir o aplicativo] --> B[Conceder permissão de armazenamento]
    B --> C[Selecionar a pasta da coleção]
    C --> D[Escaneamento automático]
    D --> E[Biblioteca pronta]

    E --> F{Próximo passo}

    F --> G[Sincronizar metadados]
    F --> H[Abrir um mangá]

    H --> I[Escolher um capítulo]
    I --> J[Começar a leitura]
```

1. Abra o aplicativo.
2. Conceda a permissão de armazenamento.
3. Escolha a pasta onde sua coleção está armazenada.
4. Aguarde o escaneamento automático.
5. Sincronize os metadados para baixar capas e informações.
6. Abra um mangá e comece a leitura.

---

## Formatos suportados

| Formato | Descrição                                                  |
| ------- | ---------------------------------------------------------- |
| `.cbz`  | Comic Book ZIP (ZIP contendo imagens)                      |
| `.cbr`  | Comic Book RAR (RAR contendo imagens)                      |
| `.pdf`  | Convertido automaticamente para `.cbz` no escaneamento     |

---

## Ecossistema

### acerola-desktop

O Acerola para Android conversa direto com o [acerola-desktop](../desktop/README.md), e com outros aparelhos Android, por P2P criptografado:

* A biblioteca do computador aparece no Android, e você escolhe o que trazer.
* O progresso e o histórico de leitura seguem com você.
* Quadrinhos e capítulos vão de um dispositivo para o outro.
* Na mesma rede, os dispositivos se encontram sozinhos (mDNS).
* Fora dela, o acesso usa o seu [acerola-relay](https://github.com/acerola-labs/acerola-relay) ou um ticket da Iroh Services, sem abrir portas no roteador nem configurar VPN.
