# UI kit: ecrãs construídos em código, num tema

Estado: todos os ecrãs do mod no kit (livro da vila, mercado, cartão do villager, encomendas,
contrato, baú da vila, Censo e Guarnição). Falta o HUD, que é uma camada e não um ecrã.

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
   `Layout.path` dá a caixa sob o ponteiro (a última desenhada primeiro). Cliques e scroll usam
   `Layout.under`: todas as caixas sob o ponteiro, a mais funda da última desenhada primeiro e
   depois as que ficam por baixo dela. Uma caixa sobreposta que não responde (a mensagem de lista
   vazia por cima da lista do Mercado, num `STACK`) deixa passar o evento à de baixo. Antes, o
   scroll do Mercado ficava preso nessa mensagem.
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
   - indicadores: `gauge`, `badge`, `item` (com uma contagem no canto, como no inventário);
   - listas: `list` e `listRow`;
   - árvore: `tree` (`TreeView`), como a dos progressos do jogo.
   As `tabs` que não cabem numa linha partem-se em várias, cada linha à largura do widget. Um widget
   pode ter uma dica de várias linhas (`tooltipLines`).
   `ScrollList` só constrói as linhas visíveis. Tem roda, polegar arrastável, hover, seleção e clique
   por linha; um botão dentro de uma linha responde antes da linha. O texto corta com reticências ou
   quebra até N linhas. O que muda com o ecrã aberto lê-se por `Supplier` a cada frame.

`KitScreen` é a base:
- o ecrã diz `build(ui)` e o tamanho máximo da janela;
- o kit centra a janela e encolhe-a ao ecrã, com margem;
- volta a construir ao redimensionar, ou quando o ecrã chama `rebuild()`;
- desenha no tema, escurece o mundo atrás e leva cliques, roda e arrastos ao widget certo (o widget
  que aceitou o clique recebe os arrastos até o botão ser largado);
- `ui.shiftHeld()` diz se o clique foi com shift (vender tudo, comprar muitos);
- as caixas de texto são o `EditBox` do jogo, colocado onde o layout manda.

```java
return ui.window(ui.header(title),
        ui.framed(Frame.PAPER, ui.text(resumo), ui.gauge(() -> prontidao, () -> Tone.GOOD)),
        ui.list(this::shown, 12, (p, i) -> ui.listRow(ui.text(nome(p)).width(Sizing.fill()), ...)).grow(),
        ui.footer(ui.button(Component.translatable("gui.done"), this::onClose)));
```

`KitContainerScreen` é a base dos ecrãs com slots (baú, contrato): desenha a janela e um slot
afundado sob cada slot do menu, onde o menu o pôs, e os títulos na tinta do tema. O resto são
`Region`s: um widget numa caixa da janela, fora dos slots, que o ponteiro alcança antes deles.

### A árvore

`TreeView` mostra nós em colunas num quadro quadriculado que se arrasta e se rola, como os
progressos do jogo:
- cada coluna é uma etapa (no livro, um nível da vila), com o título por cima; as colunas ligam-se
  pelo topo e as que ainda não se alcançaram ficam esbatidas;
- cada nó é o ícone do que representa num azulejo de madeira: dourado quando está feito (com a
  contagem no canto), normal quando se pode fazer, desbotado enquanto está trancado;
- um nó que cresce de outro liga-se a ele por uma linha em ângulo reto;
- passar o rato por um nó mostra o que diz (no livro: quantos há, de onde é melhorado e porque não
  se pode construir ainda).

Onde cada nó fica decide-se uma vez, só das colunas e das ligações (`TreeView.place`): primeiro as
cadeias, cada uma numa linha só sua ao longo de todo o comprimento, para nenhuma linha passar por
outro nó (o segundo filho de um nó desce para uma linha nova); depois os nós soltos, na primeira
linha livre da sua coluna. O livro da vila abre a árvore no nível em que a vila está. O ícone de
cada edifício vem de `BuildingIcons` (trigo para a quinta, sino para a câmara; um edifício de um
data pack sem ícone mostra tijolos).

As texturas vêm de `ui-kit/tools/kit_sprites.py`: pixel art desenhada a partir de paletas e de grão
com semente, por isso sai igual em todas as corridas. O script escreve os PNG e os `.mcmeta`
nine-slice em `assets/citymustgrow/textures/gui/sprites/kit/`.

## Como fica

![Galeria: os widgets](img/ui-kit-galeria.png)
![Galeria: estados](img/ui-kit-galeria-estados.png)
![Censo](img/ui-kit-censo.png)
![Guarnição](img/ui-kit-guarnicao.png)
![Livro da vila: a árvore](img/ui-kit-arvore.png)
![Mercado](img/ui-kit-mercado.png)
![Cartão do villager](img/ui-kit-cartao.png)
![Trocas](img/ui-kit-trocas.png)
![Baú da vila](img/ui-kit-bau.png)

## Testes

- `LayoutTest`: partes por peso que somam o que sobra, alinhamentos, medidas com padding e gaps,
  texto que quebra, corte em vez de transbordo, `STACK` e o caminho sob o ponteiro.
- `ThemeTest`: cada moldura tem o seu sprite, cada tom é opaco, o `.mcmeta` tem o tamanho do PNG e
  uma borda que deixa meio para repetir, e o conteúdo não pisa a borda.
- `TreeViewTest`: uma cadeia fica numa linha e nenhum nó se põe no caminho da sua linha; o segundo
  filho desce para uma linha sua; os nós soltos enchem a coluna de cima para baixo.
- `VillageBookScreenTest`: os níveis em colunas, o estado de cada edifício, a ligação ao edifício de
  onde é melhorado, o ícone de cada tipo.
- GameTest de cliente (Fabric): captura `ui_kit_gallery` (`GalleryScreen`, todos os widgets juntos),
  o livro (resumo, árvore, armazém), o mercado, o baú da vila, o Censo, a Guarnição, o cartão (um
  separador de cada vez) e as trocas (`TradeScreen`, uma oferta esgotada escolhida).

## Cartão e trocas

- Qualquer uso numa pessoa abre o cartão (`VillagerCards`); o `Actor` nunca abre trocas sozinho. O
  cliente não sabe quem é das pessoas, por isso o ator aceita todos os usos do lado do cliente e a
  mão secundária não é tentada a seguir (antes, era ela que abria as trocas vanilla por cima do
  cartão).
- O cartão: nome, relação (selo e barra), quem é (com o feitio), a última fala, e três separadores
  (Conversa, Gestos, Relação). Em baixo, o que sai do cartão: Trocas, Pedidos, Dar o que tenho;
  um botão que não se pode usar diz porquê na dica.
- As trocas abrem no `TradeScreen` sobre um `TradeMenu`: o `MerchantMenu` vanilla com um tipo de menu
  nosso, para o cliente escolher o ecrã do kit. Ofertas, escolha e troca são as do vanilla; só abrem
  com o `trading.vanilla` do servidor ligado.

## Por fazer

- O HUD (é uma camada sobre o jogo, não um ecrã).
- Navegação por teclado (Tab entre controlos) e leitor de ecrã (`narrationMessage`).
- Um segundo tema (escuro) para provar a troca.
