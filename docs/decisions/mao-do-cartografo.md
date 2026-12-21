# Mão do Cartógrafo: o governador traça o plano da vila

Estado: primeira fatia feita (branch `feat/mao-do-cartografo`). Quem pode usar a ferramenta fica à
espera da porta de governação (`feat/direito-de-reinar`): até lá, só um operador em modo criativo.

## 1. O pedido

> «Cartographers hand: deve ser uma ferramenta interativa em que o player pode gerir a vila de forma
> simples com UIs e demarcações; esta ferramenta é disponível apenas se o player for o prefeito (por
> causa do sistema de votação) ou rei (Right to rule).»

A vila continua a crescer sozinha (`village-progression.md`, `formula-das-vilas.md`): decide pelas
necessidades e o cartógrafo escolhe o sítio. A Mão não constrói nada à mão nem salta regras: dá
**ordens** que a vila obedece quando decide e quando procura sítio.

## 2. O item

- `citymustgrow:cartographers_hand` (`common/cartography/CartographersHandItem`), registado nos dois
  loaders como o mapa do reino e a placa de identidade, no separador de Ferramentas.
- Receita: uma bússola sobre um mapa, numa moldura de oito lingotes de ouro (caro de propósito: é
  uma ferramenta de quem governa). Textura própria (`tools/hand-art/hand.py`, só biblioteca padrão).
- Usar a Mão (botão direito) numa vila que o jogador governa abre o plano. Fora de uma vila, ou numa
  que não governa, diz porquê na barra de ação e não abre nada.

## 3. Quem pode (a porta de governação)

`HandAccess` (`common/cartography`) é a única pergunta: `governs(player, village)`. Cada ordem é
verificada no servidor com ela; um cliente que mande ordens para uma vila que não governa é recusado
sem resposta. O irmão `feat/direito-de-reinar` é dono de `Governors.governs` (o rei agora, o prefeito
eleito depois). Fica **um** sítio marcado:

```java
// WAVE2-REINO: Governors.governs(player, village) (the king now, the elected mayor later) replaces this.
HandAccess PLACEHOLDER = (player, village) -> player.isCreative() && Commands.LEVEL_GAMEMASTERS.check(player.permissions());
```

O coordenador liga-o com `CityMustGrow#hands().accessBy(Governors::governs)` (ou troca o placeholder).

## 4. As ordens (`core.cartography`, Java puro, determinístico)

`Orders` de uma vila:

| Ordem | O que é | Limite |
|---|---|---|
| Zonas (`Zone`, `ZoneKind`) | caixas de colunas guardadas para **casas**, **campos**, **oficinas** ou **livre** | 24 por vila; lado 3–96 |
| Pino (`Pin`) | o próximo edifício; opcionalmente um sítio, ou o lote a melhorar | um |
| Ordem das necessidades (`first`) | a ordem em que a vila pesa as necessidades | todas |
| Demolições | origens de lotes a deitar abaixo | 4 |
| Estradas (`Road`) | linha reta de 3 colunas de largura entre dois pontos | 8; 3–128 colunas |

`OrderDesk.rule(orders, command, plan)` decide se cada ordem (`Command`, interface selada) fica e
devolve um `Verdict` (`DONE`, `OFF_LAND`, `BAD_SIZE`, `OVERLAPS`, `TOO_MANY`, `NOT_ALLOWED`,
`NO_SUCH_ZONE`, `NO_SUCH_LOT`, `NO_SUCH_NEED`, `NO_SUCH_ROAD`). Uma ordem recusada não muda nada.
O que o balcão precisa de saber da vila vem por uma porta (`OrderDesk.Plan`: terra, o que se pode
marcar, necessidades, lotes de pé, em que melhora cada um, o que se pode demolir).

Regras escolhidas:
- Uma zona só fica se o seu meio for terra da vila e não pisar outra zona (o jogador apaga primeiro).
- Só se marca o que o crescimento **permite agora**: as respostas com estado `OPEN` de qualquer
  necessidade, a pressionar ou não (`Steering.pinnable`). Um pino que deixou de ser permitido fica
  «à espera» e diz porquê.
- «Melhorar» um lote é marcar aquilo em que esse edifício melhora (`upgrades_to`), com o lote
  preferido: a melhoria tenta primeiro esse edifício (`GrowthProgram.raise(..., preferred)`).
- A câmara nunca se manda abaixo; só se demole o que a vila construiu (sabe a planta).

## 5. Como a vila obedece (ganchos mínimos)

- **Decidir** (`core.app.Steering.grow`, chamado por `LevelGrowth.decideNow` em vez de
  `VillageGrowth.grow`): o edifício marcado é tentado antes das necessidades; se começa, o pino é
  cumprido; se não há dinheiro, a vila **poupa** para ele e não constrói outra coisa (o governador
  disse que é o próximo); se não há espaço ou não é agora, as necessidades seguem. Depois as
  necessidades na ordem do governador (`Steering.ordered`): as que não pressionam continuam por último.
  `VillageGrowth.grow` ganhou uma sobrecarga com `UnaryOperator<List<Ranked>>` (identidade por defeito).
- **Sítio** (`core.cartography.Siting.lands`, ligado por `ConstructionService.sitedBy`): para cada
  lote, o planeador recebe uma lista de terras por ordem: perto do sítio do pino (raio 10), depois
  só dentro das zonas do seu tipo, depois o resto da terra que pode usar. Nenhuma delas tem colunas
  cujo lote tocaria terra **livre**, uma zona de **outro tipo** ou uma **estrada** traçada. O
  planeador só olha para a coluna do meio do lote (`land.contains`), por isso a máscara é feita para
  o tamanho do lote (somas acumuladas: uma caixa por coluna em O(1)). `Land.where(ColumnTest)` é o
  único acrescento ao domínio.
- Para que serve cada edifício (`Uses`): pela necessidade a que responde (`shelter`/`prosperity` →
  casas; `food` → campos; `trades`/`commerce`/`storage`/`hospitality` → oficinas). Tudo o resto
  (câmara, igreja, torres, necessidades de data packs) é da vila inteira: só a terra livre o trava.
- **Demolir** (`LevelGrowth.demolishOrdered`): antes de começar algo novo, com a vila calma, sem obra
  e com `mob_griefing`, a vila deita abaixo o primeiro edifício mandado que puder
  (`ConstructionService.demolish`: só com camas livres para quem lá mora). Uma ordem para um edifício
  que já não está de pé sai da lista.
- **Estradas** (`common/cartography/RoadLaying`, `Hands.layRoads`, a cada segundo): a vila calca 6
  colunas da primeira estrada em caminho. Só solo natural à superfície (relva, terra, podzol…) com
  ar ou uma planta por cima; tudo o resto (água, pedra, areia, qualquer coisa construída) fica como
  está. Chunks por carregar esperam. Nenhum lote é planeado por cima de uma estrada mandada.

Nada disto pesa sobre vilas sem ordens: `Orders.NONE` dá a terra tal como era (`Siting` devolve a
própria terra) e a ordem das necessidades é a da vila.

## 6. O que fica guardado

`HandOrdersSavedData` (`data/citymustgrow_hand_orders.dat` por dimensão, `format` 1): as ordens de
cada vila; uma vila sem ordens não tem entrada. Listas tolerantes: uma zona estragada salta, o resto
fica (antes do teste, um tipo desconhecido rebentava a carga — corrigido).

## 7. O protocolo (v38)

- `HandView` (S2C): nome e centro da vila, borda da terra (como `BuildZones`, em offsets), lotes
  (tipo, estado, melhoria possível, se se pode demolir, se está mandado abaixo, e o lote **proposto**
  para o pino), zonas, pino (com «à espera»), o que se pode marcar, necessidades pela ordem, estradas
  (com percentagem calcada), a última decisão da vila (edifício + resultado) e o veredicto da última
  ordem. `open` abre o ecrã; sem ele só atualiza (ecrã aberto, contornos no chão).
- `HandAct` (C2S): `REFRESH`, `MARK_ZONE`, `CLEAR_ZONE`, `PIN`, `UNPIN`, `PRIORITISE`,
  `RESET_PRIORITIES`, `DEMOLISH`, `UPGRADE`, `DRAW_ROAD`, `CANCEL_ROAD`. O servidor traduz cada uma
  (`HandCommands`) e o balcão decide.
- Quem segura a Mão numa vila que governa recebe o plano quando muda (a cada segundo, só se mudou).

## 8. O ecrã (`client/cartography/HandScreen`, ui-kit)

O mapa ocupa a janela, sobre a terra explorada do mapa do reino (`MapPainter.paintLand`): borda da
terra a verde, zonas lavadas na sua cor (casas azul, campos amarelo, oficinas roxo, livre vermelho),
lotes contornados pelo estado (de pé, em obra, reservado, proposto a ciano), os mandados abaixo
riscados a vermelho, estradas, o pino. Botão direito arrasta, roda aproxima.

Ao lado, uma secção de cada vez:
- **Terra**: as quatro zonas, «Apagar zona», «Traçar estrada» (dois cliques) e a lista das estradas
  com a percentagem e um × para desistir.
- **Obras**: o que está marcado (e se espera), a lista do que se pode marcar, «Marcar», «Num sítio»
  (clique no mapa), «Aprovar lote» (o lote que a vila propõe) e «Desmarcar».
- **Lote**: o lote clicado no mapa, «Melhorar para …» e «Deitar abaixo» / «Deixar de pé».
- **Precisa**: as necessidades pela ordem em que pesam, ▲/▼, e «Deixar a aldeia pesá-las».
- **Porquê**: a última decisão (cada edifício tentado e o resultado: começada, a juntar, sem
  espaço — «vê as zonas e estradas» —, sem cartógrafo…) e o pino à espera.

Em baixo, o veredicto da última ordem ou o que a ferramenta em mão faz, e a coluna sob o ponteiro.

## 9. Demarcações no mundo

`client/cartography/HandOutline`: com a Mão na mão, a cada meio segundo, partículas de pó só do
cliente (como `BuildZoneOutline`): a borda de cada zona na sua cor, os lotes pelo estado (vermelho os
mandados abaixo), o lote proposto, as estradas e uma coluna dourada no sítio do pino. Nada chega ao mundo.

## 10. Testes

- core: `OrderDeskTest` (10), `SitingTest` (6), `RoadTest` (3), `ZoneTest` (2), `SteeringTest` (8),
  `HandSitingTest` (3: o planeador real foge da terra livre, vai para a zona de casas lá longe e para
  o sítio do pino), duas regras novas no `ArchitectureTest`.
- protocol: `HandPayloadsTest` (5).
- common: `HandCommandsTest`, `HandOrdersSavedDataTest`, `HandWordsTest` (todas as linhas nas duas línguas).
- client-common: `HandGeometryTest` (lote sob o ponteiro, enquadramento, zoom, cores).
- GameTests (`HandGameTests`, ambiente próprio `citymustgrow:hand`): só o governador abre e manda;
  o edifício marcado é tentado primeiro; terra livre deixa a vila sem espaço; o mandado abaixo vem
  abaixo primeiro; a estrada mandada é calcada; a receita.
- GameTest de cliente (`HandClientTests`): abrir com a Mão, cada secção, uma zona arrastada com o
  rato chega ao servidor, um clique escolhe uma casa, e os contornos no chão.

![O plano: terra](img/mao-plano-terra.png)
![O plano: obras](img/mao-plano-obras.png)
![O plano: lote](img/mao-plano-lote.png)
![O plano: necessidades](img/mao-plano-necessidades.png)
![O plano: porquê](img/mao-plano-porque.png)
![Contornos no chão](img/mao-contornos-no-chao.png)

## 11. Por fazer

- Ligar `HandAccess` a `Governors.governs` (sítio `WAVE2-REINO`).
- Estradas só em linha reta e sobre o chão como está (sem nivelar nem pontes); o caminho de um lote
  até à rua pode atravessar terra livre.
- Uma zona não se redimensiona: apaga-se e marca-se de novo.
- Melhorar um lote com o pino aponta para o lote, mas se esse não tiver espaço a vila melhora outro
  do mesmo tipo (o comportamento de sempre).
