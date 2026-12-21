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
     BADGE, CHECK*, STAGE) e o espaço que cada moldura guarda por dentro.
   Um ecrã nunca diz uma cor nem um píxel de padding: trocar o tema muda todos.
   O tema `PARCHMENT` é pergaminho numa moldura de madeira, com pregos de latão nos cantos.
3. **Widgets** (`ui.widget`), criados por `Ui`:
   - caixas: `window`, `section`, `framed`, `row`, `column`, `stack`, `spacer`, `gap`;
   - texto: `header`, `heading`, `text`, `muted`, `paragraph`, `field`, `rule`;
   - controlos: `button`, `check`, `tabs`, `input`;
   - indicadores: `gauge`, `badge`, `item` (com uma contagem no canto, como no inventário), `portrait`
     (a cara, 2D) e `figure` (a pessoa inteira, em 3D: ver «Figuras»);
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
![Figuras: o cavaleiro no seu cavalo de guerra, no cartão](img/figuras-cartao-cavaleiro.png)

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

## Figuras: a nossa gente inteira, em 3D

Pedido do jogador (2026-12-19): «render a sério, como no Warband e no Bannerlord: um cavaleiro com a
sua arma, montado no cavalo». Como no ecrã de grupo do Bannerlord (lista de lado, a tropa grande ao
meio) e na ficha do Warband (a figura à esquerda).

- **`Figure`** (ui-kit): a pessoa inteira num palco (`Frame.STAGE`, uma sala escura de pedra num
  aro de madeira, com luz quente no chão). Desenha-se como o inventário desenha o jogador: o
  `EntityRenderState` vai para o renderizador picture-in-picture do GUI
  (`GuiGraphics.submitEntityRenderState`), recortado à caixa, com a luz `ENTITY_IN_UI`. Balança devagar
  (±18° em 9 s, `Turn`) e roda arrastando-a com o rato (2,5° por píxel; depois de arrastada fica onde
  o jogador a deixou). `headroom` guarda o topo para o nome escrito por cima.
- **`Stage.fit`** (puro): a escala que mete a figura inteira na caixa, com margem, pela altura e pela
  maior largura que tem a rodar (um cavalo de lado), para nunca se cortar ao rodar.
- **`Figures`** (client-common) escolhe o que desenhar:
  - corpo carregado no cliente → esse corpo, como está agora (o que veste e segura, a montada em que
    vai mesmo);
  - longe (o Censo e a Guarnição listam gente fora de alcance) → um corpo do próprio cliente, nunca
    posto no mundo, vestido com o que o servidor disse (`Face` + `Gear`), guardado enquanto o nível
    dura (32 no máximo);
  - montado → o cavalo e o cavaleiro no **mesmo** desenho (`ActorRenderState.mount`: o
    `ActorRenderer` desenha a montada pelo seu renderizador e depois o ator sentado na sela), para o
    cavalo tapar a perna do outro lado. A sela é a do vanilla (`getPassengerRidingPosition` menos o
    ponto de montar do ator, que agora é o do jogador: `ActorType.vehicleAttachment`).
  - Pose de retrato: de frente, luz cheia, tamanho sem escala, sem sombra, nome nem passo. Uma pessoa
    descansa virada 20° para o lado da arma (o escudo na outra mão tapava a cara); um cavaleiro 50°,
    para se ver o flanco do cavalo e não o focinho (`FigureSize`).
- **`Gear`** (protocolo 29): o item de cada mão e de cada parte do corpo, a cor da insígnia (o
  elmo de couro tinge-se no cliente, como no `applyPersona`) e a montada (`Mount`: tipo de entidade e
  armadura). Vai no `VillagerCard`, no `CensusPanel.Person` e no `GarrisonPanel.Guard`. O servidor
  (`Gears`) lê-o do corpo quando está carregado (a montada é o veículo, senão a da persona) e da
  persona quando não está.
- **A montada da persona** (`Steed`, campo `mount` nos JSON de persona e tropa): o Cavaleiro das
  Planícies vai num cavalo com armadura de ferro; os Exploradores das Planícies e da Savana num
  cavalo com armadura de couro. Por agora é **como se mostram** nos ecrãs: no mundo ainda andam a pé
  (montar, caminhos e combate a cavalo são outra fatia, decisão arvores-de-tropas §10). Um ator que
  vá mesmo a cavalo no mundo aparece no cavalo em que vai (o GameTest de cliente põe um cavaleiro num
  cavalo com armadura de ouro e o cartão mostra esse).
- **Onde**:
  - cartão: o palco à esquerda, a toda a altura (116 px), com o ofício e a vila escritos por cima;
    a cara 2D sai do título (a figura é a pessoa);
  - Censo e Guarnição: o palco à direita da lista (100/104 px). Clicar numa linha põe essa pessoa
    no palco (`Picked`: lembra-se dela por quem é, mesmo quando a lista volta do servidor; se um
    filtro a esconde, vai para o palco o primeiro mostrado). Apontar no mundo passou do clique na
    linha para o botão «Apontar» no rodapé. As caras 2D ficam nas linhas.
  - Guarnição: a coluna «Ordem» saiu das linhas para caber o palco; a ordem lê-se na dica da linha
    e na do palco.
- Cabe no ecrã mais pequeno (854×480, GUI 2: janelas de 224 px de altura).

![Cartão: a lavradora](img/figuras-cartao-lavradora.png)
![Censo: o cavaleiro escolhido](img/figuras-censo.png)
![Guarnição: o cavaleiro](img/figuras-guarnicao-cavaleiro.png)
![Guarnição: a exploradora a cavalo](img/figuras-guarnicao-exploradora.png)
![Um cavaleiro perto, no cavalo em que vai](img/figuras-cavaleiro-perto.png)

Testes: `StageTest` (escala pela altura e pela largura, nada numa caixa pequena, o balanço, o arrasto
e a volta inteira), `FigureSizeTest`, `PickedTest`, `GearPayloadsTest` (o fio dos três painéis),
`SteedAndGearTest` (o campo `mount`, a roupa da persona, o cavaleiro e os exploradores enviados),
GameTest `a_knight_is_told_armed_and_mounted_near_on_his_own_horse_and_far_away` (perto, no próprio
cavalo, e longe) e o GameTest de cliente `PeopleInThreeD` (cartão, Censo e Guarnição com cliques e
arrasto do rato a sério, e um cavaleiro no mundo montado).

## Por fazer

- O HUD (é uma camada sobre o jogo, não um ecrã).
- Navegação por teclado (Tab entre controlos) e leitor de ecrã (`narrationMessage`).
- Um segundo tema (escuro) para provar a troca.
- Figuras: animações de pose (a guarda levanta o escudo, o arqueiro puxa o arco), a figura no ecrã
  de recrutamento e de promoção (a tropa seguinte ao lado da atual), e um palco no Mercado com o
  mercador.
