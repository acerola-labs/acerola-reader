# Plano do vídeo de lançamento

Roteiro único dos vídeos `ptbr/brag.mp4` e `en/brag.mp4`, feito com a skill `/brag --full`. Só mudam os textos e o idioma das telas.

- **Ideia**: você parou na página 6 no celular e continua na página 6 no computador.
- **Tom**: `default`, direto, com o app em uso em vez de lista de recursos.
- **Formato**: 1920x1080, 30 fps, 22 s.
- **Visual**: fundo `#11111a`, destaque `#cba6f7`, DM Sans na interface e Titan One só na marca.

| Cena | Tempo | O que mostra | Texto |
|---|---|---|---|
| `stop` | 0 a 4,4 s | Leitor do Android rola da página 5 para a 6 e o contador muda | Você parou na página 6. |
| `pair` | 4,3 a 10,9 s | Celular lê o QR Code, conecta e o histórico sincroniza | Leia um código. Sem conta, sem nuvem. |
| `resume` | 10,3 a 17,4 s | Histórico do desktop já na página 6, clique em "Continuar lendo" e as duas telas na mesma página | Continue no seu computador. / Mesmo quadrinho. Mesma página. |
| `sign` | 17,3 a 22 s | Logo e fatos | Sem nuvem, sem conta, código aberto. Android e desktop |

## Som

Música "Happy Beats / Business Moves Vol. 1", de Sascha Ende (ende.app, CC BY 4.0), e efeitos da Kenney (CC0). Momentos presos à batida: contador (2,02 s), conexão (7,52 s), histórico (8,52 s), clique (13,01 s), celular de volta (14,52 s) e logo (17,52 s). O brilho do fundo segue a energia da música.

## Telas

- Desktop: telas reais do app, tiradas com os dados de exemplo de `acerola/desktop/tests/visual/prints.spec.ts`, com a leitura na página 6.
- Celular: barra do leitor recortada do print do Android, com páginas reais do quadrinho de exemplo. O cartão do contador e o leitor de QR Code foram redesenhados em HTML.

## Refazer

Em cada `brag/composition/`: `npm run check` e `npm run render`. A capa é o quadro dos 16 s, que também é o primeiro quadro do MP4.
