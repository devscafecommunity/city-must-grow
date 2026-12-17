# UI kit: ecrãs construídos em código, num tema

Estado: primeira entrega. Módulo `ui-kit`; Censo e Guarnição migrados.

## Problema

Cada ecrã do mod desenhava-se à mão:
- coordenadas fixas (`top + 40`, `x + 190`);
- cores próprias, repetidas ficheiro a ficheiro (`0xD0101010`, `0xFFFFD866`…);
- scroll, hover e corte de texto reescritos em cada um.

O resultado era o painel preto genérico, sem nada do mundo, e qualquer mudança de aspeto tinha de ser
feita em oito sítios. Um ecrã mais pequeno que 340×230 cortava o conteúdo.

## Decisão

Um módulo `ui-kit` (só depende do Minecraft cliente, como o `client-common`), em três camadas:

1. **Layout** (`ui.layout`, Java puro, testado sem o jogo). Uma árvore de `Node`:
   - cada lado é `fixed(n)`, `FIT` (o conteúdo) ou `fill(peso)` (uma parte do que sobra);
   - os filhos ficam em `ROW`, `COLUMN` ou `STACK`, com `gap`, `padding`, `alignAcross`/`alignAlong`
     (`START`, `CENTER`, `END`, `STRETCH`, `BETWEEN`);
   - texto que quebra mede-se à largura que a coluna lhe dá;
   - o que não cabe é cortado ao pai, nunca transborda.
   `Layout.path` dá a caixa sob o ponteiro (a última desenhada primeiro).
2. **Tema** (`ui.theme`). `Theme` guarda:
   - a cor de cada `Tone` (TITLE, INK, MUTED, ALARM, GOOD, ACCENT, ON_WOOD);
   - os passos de espaçamento;
   - o sprite nine-slice de cada `Frame` (WINDOW, PAPER, INSET, PLANK, BUTTON*, GAUGE*, TRACK, THUMB,
     BADGE, CHECK*) e o espaço que cada moldura guarda por dentro.
   Um ecrã nunca diz uma cor nem um píxel de padding: trocar o tema muda todos.
   O tema `PARCHMENT` é pergaminho numa moldura de madeira, com pregos de latão nos cantos.
3. **Widgets** (`ui.widget`), criados por `Ui`:
   - caixas: `window`, `section`, `framed`, `row`, `column`, `stack`, `spacer`, `gap`;
   - texto: `header`, `heading`, `text`, `muted`, `paragraph`, `field`, `rule`;
   - controlos: `button`, `check`, `tabs`, `input`;
   - indicadores: `gauge`, `badge`, `item`;
   - listas: `list` e `listRow`.
   `ScrollList` só constrói as linhas visíveis. Tem roda, polegar arrastável, hover, seleção e clique
   por linha; um botão dentro de uma linha responde antes da linha. O texto corta com reticências ou
   quebra até N linhas. O que muda com o ecrã aberto lê-se por `Supplier` a cada frame.

`KitScreen` é a base:
- o ecrã diz `build(ui)` e o tamanho máximo da janela;
- o kit centra a janela e encolhe-a ao ecrã, com margem;
- volta a construir ao redimensionar, ou quando o ecrã chama `rebuild()`;
- desenha no tema, escurece o mundo atrás e leva cliques, roda e arrastos ao widget certo;
- as caixas de texto são o `EditBox` do jogo, colocado onde o layout manda.

```java
return ui.window(ui.header(title),
        ui.framed(Frame.PAPER, ui.text(resumo), ui.gauge(() -> prontidao, () -> Tone.GOOD)),
        ui.list(this::shown, 12, (p, i) -> ui.listRow(ui.text(nome(p)).width(Sizing.fill()), ...)).grow(),
        ui.footer(ui.button(Component.translatable("gui.done"), this::onClose)));
```

As texturas vêm de `ui-kit/tools/kit_sprites.py`: pixel art desenhada a partir de paletas e de grão
com semente, por isso sai igual em todas as corridas. O script escreve os PNG e os `.mcmeta`
nine-slice em `assets/citymustgrow/textures/gui/sprites/kit/`.

## Como fica

![Galeria: os widgets](img/ui-kit-galeria.png)
![Galeria: estados](img/ui-kit-galeria-estados.png)
![Censo](img/ui-kit-censo.png)
![Guarnição](img/ui-kit-guarnicao.png)

## Testes

- `LayoutTest`: partes por peso que somam o que sobra, alinhamentos, medidas com padding e gaps,
  texto que quebra, corte em vez de transbordo, `STACK` e o caminho sob o ponteiro.
- `ThemeTest`: cada moldura tem o seu sprite, cada tom é opaco, o `.mcmeta` tem o tamanho do PNG e
  uma borda que deixa meio para repetir, e o conteúdo não pisa a borda.
- GameTest de cliente (Fabric): captura `ui_kit_gallery` (`GalleryScreen`, todos os widgets juntos)
  e as capturas do Censo e da Guarnição.

## Por fazer

- Migrar os outros ecrãs: livro da vila, mercado, cartão do villager, mesa do construtor, contratos
  e HUD.
- Navegação por teclado (Tab entre controlos) e leitor de ecrã (`narrationMessage`).
- Um segundo tema (escuro) para provar a troca.
