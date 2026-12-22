# Arquitetura

Regra central: **o núcleo do mod não conhece o Minecraft.** Tudo o que toca em
`net.minecraft`, mixins ou loaders vive nas bordas (portas e adaptadores / hexagonal),
com SOLID aplicado por cima.

## Módulos Gradle

```
api/        SPI pública de extensão. Java puro.
core/       Domínio + aplicação + Sim Kernel. Java puro, zero Minecraft no classpath.
common/     Adaptadores vanilla: SavedData, Brain, mixins, comandos, composition root.
protocol/   Payloads cliente<->servidor e codecs, em canais versionados. Só vanilla.
client-common/  Apresentação só de cliente (ecrãs, renderização). Só vanilla + protocol.
fabric/     Só bootstrap, eventos e config do Fabric.
neoforge/   Só bootstrap, eventos e config do NeoForge.
```

Dependências permitidas (nunca no sentido inverso):

```
fabric / neoforge ──▶ common ──▶ core ──▶ api
         │              └────▶ protocol ──▶ api
         └──▶ client-common ──▶ protocol
```

`client-common` nunca vê `core` nem `common`: o cliente só apresenta o que o servidor envia.
O contrato entre os dois lados vive em `protocol`: payloads versionados e o que o cliente pode
saber de uma entidade própria (ex.: `ActorView`, implementada pelo `Actor` do servidor e lida
pelo `ActorRenderer`, genérico sobre ela).
Como os loaders compilam tudo numa só unidade, essa fronteira e a de `common` nunca tocar em
classes de cliente (`net.minecraft.client`) são verificadas com ArchUnit em cada módulo.

`core` não tem Minecraft no classpath: violar a regra **não compila**. As regras mais finas
(camadas internas, ausência de relógio/aleatoriedade escondidos) são verificadas com
ArchUnit nos testes.

Os jars finais de cada loader incluem as classes de `api`, `core`, `common`, `protocol` e
`client-common` — continua a
ser um único jar por loader. As únicas dependências em runtime são os próprios loaders
(NeoForge; Fabric Loader + Fabric API).

## Pacotes do core

```
core.kernel   SimRandom (SplitMix64 persistível), TickScheduler, CommandQueue, TickTimer (porta),
              Chamfer (distâncias numa grelha, usada pela muralha e pelo terreno)
core.village  Domínio: Village (aggregate), Stockpile, WorkLedger, Storehouse, VillagePlan/Lot, VillageSnapshot,
              Land (o terreno onde a vila pode construir), Fortune/Decline/Condition (o declínio)
core.sim      VillageSimulator + SimulationSystem (um por responsabilidade):
              RuleSystem → Settlers (boom de fundação) → WorkforceAllocation → JobProduction → Crafting
              → Feeding → Emigration → PopulationGrowth → Treasury → Emptiness
core.port     Portas: VillageRepository, GameClock, StorehouseWorld (fakes + contract tests em testFixtures)
core.economy  Economy, JobDefinition, Diet, WorkforcePlanner, Recipe, MaterialCosts/MaterialKey,
              Payment (dados + matemática pura)
core.rules    Linguagem de regras (RuleParser), Rule/RuleBook, VillageMetrics, ações
core.naming   VillageNamer (vocabulários por paisagem, determinístico)
core.work     Trabalho físico como máquinas de estados puras: GatheringTask (genérica) sobre uma
              WorkSource (TreeFelling/Forest, CropHarvesting/Fields, Quarrying/Rock) e WorkerBody;
              WorkerAssignment (quem faz o quê). Testado com um mundo falso em memória
core.planning Planeamento urbano puro: LotPlanner sobre a porta Terrain
core.building Blueprint/Placement, BuildOrder, Orientation, BuilderTask sobre a porta ConstructionWorld
core.structure Gerador procedural de estruturas (Fase 6): Grid de Role, StructureRecipe, HouseGenerator,
              VoxelValidator, Emission (plano simbólico → Blueprint). Geometria pura, sem vila nem mundo
core.app      Casos de uso: SimulationService, VillageFounder, SettlementDetector, VillageDeliveries,
              StorehouseKeeper, LotPlanning, ConstructionService
```

Camadas: `kernel ← village ← economy ← rules ← (sim, port, naming, work, planning) ← building ← structure ← app` (verificado por ArchUnit). Aleatoriedade só via
`SimRandom` e tempo só via portas: `java.util.Random`, `Math.random`, `System.nanoTime`,
`currentTimeMillis` e `java.time` são proibidos no core.

## Adaptadores (common)

```
common.persistence  VillagesSavedData (SavedData + VillageRepository), VillageCodecs
common.server       ServerRuntime + DimensionRuntime (um por dimensão), SimulationSettings
common.world        SettlementScanner (POIs vanilla), LandscapeClassifier (tags de bioma)
common.storehouse   VillageChestBlock, VillageChestView (uma página do stock), LevelStorehouse (StorehouseWorld)
common.planning     LevelTerrain (Terrain: heightmap + tags de chão natural)
common.building     TemplateBlueprints (templates NBT → Blueprint), LevelConstruction, LevelItemGroups
common.work         PhysicalWork (tabela de ofícios), LevelForest (Forest), LevelFields (Fields), LevelRock (Rock),
                    VillagerBody (WorkerBody), WorldScan
common.command      /citymustgrow debug, /citymustgrow edit (docs/dev-tools.md)
common.edit         editor de mundo próprio: seleção, área de transferência, desfazer
CityMustGrow        composition root; os loaders só encaminham eventos
```

- Tempo da simulação = `gameTime` do overworld (monótono). `/time` e dormir não fazem
  avançar as vilas, o que evita exploits; `/tick sprint` sim.
- Cada adaptador de porta herda o contract test da porta (ex.: `VillagesSavedDataTest`).
- Deteção: a cada 100 ticks por dimensão, sinos (POI `meeting`) num raio de 64 blocos de cada
  jogador; um sino com ≥ 3 camas num raio de 48 e sem outra vila a menos de 96 blocos vira
  vila. Id e nome derivam de seed do mundo + dimensão + posição: o mesmo mundo gera sempre as
  mesmas vilas, seja qual for a ordem de exploração.

## Linguagem de regras (interna)

```
when: food_days < 2 and population > 3
      stock.minecraft:oak_log > population * 64
      not (free_homes > 0 or workers.minecraft:farmer >= 5)
```

- Métricas: `population`, `homes`, `free_homes`, `food`, `food_days`, `day`,
  `stock.<recurso>`, `workers.<emprego>`.
- Aritmética `+ - * /` (divisão por zero = 0), comparações `< <= > >= == !=`,
  `and` / `or` / `not`, parênteses.
- As regras são validadas quando o livro é construído (métrica desconhecida = erro com o id da
  regra). Prioridade mais alta aplica-se por último e ganha; `cooldown` em dias.
- Ações: `AdjustJobWeight(emprego, fator, dias)`. Novas ações = novas implementações de
  `RuleAction`.

## Trabalho físico

Quando o centro de uma vila está a ser ticked (perto de um jogador), `PhysicalWork` dá os
ofícios físicos (agricultor primeiro, depois lenhador) a villagers adultos desempregados num
raio de 48 blocos, os mais próximos do centro primeiro, tantos quantos o `Workforce` pede.
Quem já tem um ofício mantém-no enquanto for preciso (`WorkerAssignment`), para não trocar de
trabalhador a meio de uma árvore. Cada um corre uma `GatheringTask` (um passo a cada 10 ticks):
procura o local de trabalho mais próximo, anda, trabalha, segue para o próximo e volta a casa
com a carga cheia ou quando não há mais nada.

| Ofício | WorkSource | Local de trabalho | Processamento na entrega |
|---|---|---|---|
| `citymustgrow:woodcutter` | `TreeFelling` | árvore natural: tronco em `#dirt` com folhas não persistentes; corta de cima para baixo e replanta a espécie (tronco 2x2 → 4 rebentos em quadrado); deixa sempre de pé as 2 árvores mais longe; ignora mangais | — |
| `minecraft:farmer` | `CropHarvesting` | `CropBlock` maduro sobre farmland (loot table, replanta na idade 0, sementes a mais para o stock); cana-de-açúcar acima do primeiro bloco; depois semeia farmland hidratado vazio com sementes do stock (`Seeds`) | 3 trigo → 1 pão, 3 cana → 3 papel |
| `citymustgrow:miner` | `Quarrying` | rocha natural (`#base_stone_overworld`, minérios de carvão/ferro/cobre) numa face exposta, a ≥ 8 blocos do centro | — |

Regras do mineiro: só blocos ao lado de um sítio onde o villager consegue estar (pés até 2
blocos abaixo); por cima só pode haver ar, rocha ou terra (nunca mina debaixo de construções);
rocha descoberta só é extraída acima dos pés de quem a extrai, portanto chão e degraus nunca são
rebaixados e nunca se abrem buracos — corta encostas e falésias.

- Construções de jogadores nunca são cortadas; culturas jovens nunca são colhidas.
- Respeita a game rule `mob_griefing`; o andar usa o Brain vanilla (`walk_target`) para um bloco
  livre ao lado do alvo (à mesma altura ou até 2 blocos abaixo); as distâncias contam a altura.
  Locais inalcançáveis (timeout de 40 passos, ou 20 passos parado no mesmo bloco) são evitados
  durante 5 minutos, junto com tudo num raio de 3 blocos. A lista (`UnreachablePlaces`) é
  partilhada pelos trabalhadores do mesmo ofício na mesma vila.
- O construtor limpa o tronco inteiro de uma árvore selvagem que esteja no lote (`LevelConstruction`).
- O cartógrafo abaixo do nível 2 recebe uma lição por dia: 4 papéis do stock e 5 de XP por
  `notifyTrade`, sem orbe (`CartographerTraining`, R2.22).
- As procuras percorrem colunas da mais próxima para a mais longe, de forma preguiçosa
  (`WorldScan.columnsByDistance`): param no primeiro resultado em vez de varrer o raio inteiro.
- Contabilidade sem duplicação: a entrega entra no `Stockpile` e no `WorkLedger` (só bens
  acabados contam: o trigo conta quando vira pão); ao fim do dia `JobProduction` só produz o que
  faltar.
- Tarefas são transitórias: se a vila descarrega ou o trabalhador deixa de ser preciso, o que ele
  leva é entregue na hora. O `WorkLedger` é persistido (formato 5 do SavedData).
- Novo ofício = uma `WorkSource` no core + um adaptador + uma linha na tabela de `PhysicalWork`.

## Armazém (baú da vila)

O `Stockpile` é a única verdade. O baú da vila (`citymustgrow:village_chest`, um bloco próprio) não
guarda nada: abre para o stock, por páginas. Substitui o baú vanilla espelhado, que só mostrava os
maiores stocks e ficava sempre cheio (64 arcos ocupavam 64 slots).

- **Construção:** sem baú, a vila constrói um a 2–3 blocos do centro quando tem 2 troncos de sobra
  e um jogador está perto (`StorehouseKeeper`, respeita `mob_griefing`). Um baú partido não perde
  nada (o stock fica) e a vila volta a construí-lo. Não larga item. Um baú vanilla que a vila tinha
  de um mundo anterior passa a baú da vila no mesmo sítio (`LevelStorehouse.renew`): o que mostrava
  era cópia do stock e desaparece, o que os jogadores lá deixaram de seu cai no chão.
- **Onde fica** (`ChestHome`, Fase 7, passo 3): nasce junto ao sino e segue-o para a câmara
  (`TownHall.moveChestBeside`); com um armazém de pé, a casa do baú é o **primeiro armazém**. Muda-se
  quando o armazém fica pronto e, para os mundos que já o tinham, na verificação periódica
  (`DimensionRuntime.keepStorehouses`), para o canto mais arrumado do lote (`TownHall.tidiness`).
  Um baú perdido é refeito junto ao sino, como sempre, e volta para o armazém na verificação
  seguinte; a câmara já não o tira de lá. Os jogadores perto recebem a notícia da mudança.
- **Menu** (`VillageChestMenu`, protocol): 54 slots por página, um bem por slot. O slot mostra até
  uma pilha; quanto a vila tem de facto vai nos dados do menu (dois shorts por slot, até 2^30), como
  a página, o número de páginas, o número de bens e a capacidade.
- **Vista** (`VillageChestView`, common): os slots são uma fotografia do stock. `sync()` aplica ao
  stock a diferença entre a fotografia e os slots (o que saiu foi tirado, o que entrou foi dado) e
  volta a pintar a página. Corre antes e depois de cada clique e a cada tick, por isso um clique
  nunca age sobre uma fotografia velha e nada se duplica. Clicar com um bem no slot do mesmo bem, ou
  shift-clique do inventário, entrega direto no stock.
- Só pilhas simples (sem componentes) são bens da vila. Itens com nome, encantamentos ou desgaste
  não entram.
- **Pesquisa:** o servidor não sabe a língua do jogador. O cliente envia os itens cujo nome (na sua
  língua) ou id contém o texto (`VillageChestSearch`), e o servidor mostra os bens que estão entre
  eles.
- **Pagar o que se tira (R4.10):** o saldo do que o jogador tirou e deu conta ao fechar o baú
  (`Markets.taken`). Tirar e voltar a pôr não custa nada.
- **Capacidade** (`Storage`, core.village): o stock tem lugar para um tanto de cada bem. 1024 de
  base, mais 1024 com a câmara, mais 2048 por armazém construído (o que está em obra ainda não
  conta). O limite é por bem, para um bem a acumular nunca tirar lugar a outro. As esmeraldas (a
  tesouraria) não têm limite.
  - `Stockpile.store` guarda até haver lugar e devolve o que entrou: usa-se onde a vila recebe ou
    produz (trabalho, receitas, ofícios, vendas dos jogadores, o baú). `Stockpile.deposit` aceita
    sempre: é para o que já é da vila (fundação, reembolsos, pagamentos, fusões).
  - Cheio: os trabalhadores não acrescentam esse bem, as receitas não o fazem (não gastam o
    ingrediente), o mercado recusa a venda (`WAREHOUSE_FULL`), o contrato pausa (`VILLAGE_FULL`) e
    o baú devolve ao jogador o que não coube.
  - Métricas das regras: `storage` (capacidade) e `storage_full` (bens a 90% ou mais). O tipo
    `citymustgrow:storehouse` passa a pedir outro armazém quando há dois bens quase cheios e a vila
    tem 8 villagers por cada armazém que já tem.
  - GameTest `every_building_is_affordable_within_the_base_storage`: nenhuma planta pede mais de
    metade da capacidade base de um só material.
- Persistido no SavedData: só a posição do baú.

## Plano de lotes

`LotPlanner` (core, puro) escolhe onde vai o próximo edifício, dentro do terreno da vila.

**Terreno da vila** (`core.village.Land`, terceiro playtest). O terreno segue a forma da vila; já
não é um círculo à volta do sino:

- É a união de duas coisas: tudo a ≤ 48 blocos do centro (`HEART`) e tudo a ≤ 32 blocos
  (`REACH`) do que a vila tem, ou seja, os seus lotes e as casas e ruas da aldeia gerada (os mesmos
  pontos que contornam a muralha, `VillageOutline`). Cada obra empurra o terreno um pouco mais
  para fora, por isso a vila cresce para onde já está a ir.
- Nunca passa de 128 blocos do centro (`MAX_REACH`) nem entra em chão mais perto do centro de
  outra vila.
- Um lote é do terreno se a sua coluna do meio o for. Sem `Land` dado (testes, câmara, colónias), o
  planeador usa um terreno redondo com o raio das definições (`LotPlanner.heart`).
- No jogo, `VillageLands` (common) guarda o terreno de cada vila e redesenha-o quando os lotes
  mudam ou de minuto a minuto. É ele que diz onde a vila constrói (`LevelGrowth.onItsLand`), que
  camas contam como casas (`SettlementScanner.homesOn`), em que vila está o jogador (HUD, livro, atril) e
  que borda o cliente desenha (`BuildZones.edge`, protocolo v10).

**Avenidas** (`core.planning.Avenues`, decisão `forma-das-vilas.md`). Cada vila tem três ou quatro
avenidas: linhas retas que saem da praça, com o rumo tirado da seed do mundo e do centro da vila
(`Avenues.of(seed, centro)`, a mesma resposta sempre que se pergunta), nunca a menos de 15° dos eixos
da grelha nem a menos de 36° umas das outras.

- Começam na orla do coração da vila (`HEART`, 12 blocos): dentro dele a vila é como era.
- Nenhum lote é planeado em cima de uma (`crosses`: a coluna da linha e 3 de cada lado ficam livres),
  nem uma casa cresce para dentro dela. A câmara e o lote reservado para ela ficam na praça seja qual
  for a avenida que de lá sai.
- O chão junto a uma avenida conta como mais perto da praça do que o chão entre duas (`reach`: a
  distância mais a distância à avenida mais próxima), e os anéis do planeador seguem essa medida: a
  vila estica-se em braços ao longo das avenidas em vez de crescer em disco.
- A vila calça a avenida até cada edifício que lhe fica de frente (`towards`), com 3 de largura, antes
  do carreiro do próprio edifício, que assim se liga a ela. Só em chão natural e seco; contorna um lote
  na linha (a câmara) e pára na água ou num degrau de mais de um bloco.
- `LotPlanner(Settings)` planeia sem avenidas (testes, colónias); `LotPlanner(Settings, avenidas)`
  com elas. No jogo, `VillageAvenues` (common) dá as avenidas de um nível a quem planeia lotes e a quem
  calça caminhos; o ensaio das vilas geradas (`GrowthReplay`) usa as mesmas. O sistema `avenues` em
  `systems` desliga-as para as vilas que crescem em jogo (as geradas nascem com elas).

O planeador:

- Candidatos em anéis à volta do centro, de dentro para fora (a vila cresce compacta à volta da
  praça). Dentro do anel ganha o lote que exige menos terra movida, depois o mais perto, depois
  x, z: determinístico. Um lote longe de caminhos (`Surface.WAY` a mais de 2 blocos) conta como se
  movesse mais 6 blocos (`OFF_STREET`, R2.4): a vila cresce ao longo das ruas.
- Válido se: fora da praça (raio 5), a 2 blocos (um caminho) de qualquer outro lote, só chão
  natural (`LevelTerrain`: terra, areia, pedra, terracota, neve, gelo, gravilha; nada de água,
  lava, troncos, tábuas, caminhos ou construções), com desnível ≤ 2 e sem lava a 2 blocos ou menos
  (`Surface.LAVA`, R2.3). O lote é nivelado na altura mediana.
- Cada coluna do terreno é lida no máximo uma vez por planeamento; chunks descarregados contam
  como bloqueados. Só se lê chão do terreno da vila.
- Uma decisão que procura lugar para vários edifícios lê cada coluna uma só vez
  (`RememberedTerrain`). Uma planta que não coube não volta a ser procurada durante um minuto,
  salvo se os lotes da vila mudarem (`LevelGrowth.NO_ROOM_RETRY_TICKS`); os jogadores ouvem que a
  vila quer construir mas não tem lugar (`VillageNews.noRoom`).
- Os lotes ficam no `VillagePlan` da vila (SavedData formato 7). Debug: `/citymustgrow debug plan
  <largura> <profundidade>` reserva e desenha o contorno com partículas; `debug lots` lista e
  desenha os lotes da vila mais próxima.

## Construção

- **Plantas** vêm de structure templates (`data/<ns>/structure/**.nbt`), por omissão as peças das
  vilas vanilla (`minecraft:village/plains/houses/...`). Jigsaws viram o seu `final_state`,
  `structure_void` é ignorado, e o primeiro jigsaw horizontal (a ligação à rua) marca a frente.
  Dados de block entities e entidades não são copiados (baús vazios, sem villagers). Cada bloco é
  corpo (`SOLID`) ou detalhe (`DETAIL`: block entity, POI, porta, luz, tapete, planta, escada de
  mão, interruptor), que só entra com o corpo de pé (R2.7).
- **Estilos** (R2.13): `data/<ns>/citymustgrow/style/*.json` (`landscapes`, `replace`, `random`
  com pesos, `weathering`), lidos por `VillageStyles`. `Look` (core) é o estilo da paisagem da vila
  mais a cor fixa da vila (camas, lã, tapetes, estandartes); o template vestido tem id próprio
  (`<template>/_look/<ns>/<estilo>/<cor>`), que `TemplateBlueprints` lê trocando a paleta. Custo,
  obra, reparações e `WorksSavedData` seguem o id vestido. Paisagens sem templates próprios usam os
  da paisagem mais próxima (`Landscape.kin`: mesa → deserto, as outras → planície).
- **Custo**: `data/<ns>/citymustgrow/material_cost/*.json`
  (`{"costs": {"minecraft:oak_planks": {"#minecraft:logs": 0.25}}}`); chaves `#tag` aceitam
  qualquer membro (qualquer tronco), pagos do que houver mais. Itens sem custo são grátis.
  Ficheiros posteriores (por id) sobrepõem-se aos anteriores.
- **Início** (`ConstructionService`): uma obra de cada vez; só se a vila pode pagar tudo e há lote;
  paga à cabeça, reserva o lote e roda a planta para a frente ficar virada para a praça (plantas
  oblongas só rodam 180° para caberem no lote). `Earthworks` (R2.3) mede o que o lote escolhido
  corta e enche; a pedra da fundação (buracos sob a borda) soma-se ao custo.
- **Obra** (`BuildOrder` + `BuilderTask`): primeiro aterra 2 camadas por baixo do lote (pedra na
  borda, `FOUNDATION`; terra dentro, `FILL`), depois sobe o corpo camada a camada, limpando (ar)
  antes de encher, e o telhado fecha por último; por fim os detalhes, de baixo para cima. Um bloco
  por passo (os duros levam até 4 turnos, `ConstructionWorld.effort`); passos sem efeito não gastam
  turno. O progresso vive na `Construction` (SavedData formato 8): outro construtor, ou o mesmo
  após reinício, continua onde parou; lote descarregado espera.
- **Segurança** (`LevelConstruction`): só substitui ar, plantas, fluidos, folhas e chão natural;
  qualquer outra coisa no caminho fica e o passo é saltado. Sem updates de vizinhos (como a
  colocação vanilla de estruturas). Respeita `mob_griefing`. Cada bloco posto toca o seu som e
  solta partículas. Um bloco que pode ter água só a tem se já lá havia uma fonte (R2.8).
- **Inspeção** (R2.8, `BuildingInspection`, no fim da obra): as duas metades de portas e camas, a
  camada mais alta do corpo do edifício (o telhado) e, numa quinta, a terra arável (pisada, volta a
  ser terra: `Problem.FIELD`). Problemas vão para o log e para `LevelRepairs.lookNow`, que os
  repara (a terra pisada conta como dano: lavra primeiro, semeia depois). O chão para andar à
  frente da porta é perguntado mais tarde, quando o caminho do edifício é posto
  (`LevelGrowth.layWays`, `BuildingInspection.opensOntoAWay`): a casa acaba antes do caminho. A
  câmara pendura o estandarte da vila ao lado da porta.
- **Desgaste** (R2.14, `LevelRepairs.weather`, a cada minuto, uma vez por dia por vila): só em vilas
  cujo estilo tenha `weathering`; algumas pedras de um edifício ficam com musgo ou rachadas
  (`Weathering`). A pedra gasta continua a contar como construída.
- O construtor é o primeiro ofício na tabela do `PhysicalWork` (1 trabalhador enquanto houver obra).
- Debug: `/citymustgrow debug build <template>` e `/citymustgrow debug give <item> <n>`.
- **Muralha** (`core.defense.Walls`, `WallTrace`, `WallPlan`; `LevelCartography` no mundo):
  - *Traçado.* O anel segue a forma da vila a 10 blocos dos edifícios, mas não cada reentrância: o
    `WallTrace` percorre a borda da forma, fica só com as viragens que se afastam mais de 2,5
    blocos da reta (Douglas-Peucker) e desenha retas entre elas, cada coluna encostada à seguinte
    por um lado (nunca só por um canto). Um troço inclinado é uma escadaria regular.
  - *Onde se constrói* (`WallPlan`). Cada coluna do anel é terra, água, caminho, ocupada (árvore,
    telhado) ou desconhecida (chunk por carregar). Água não se mura: uma vila na costa fica com a
    muralha só do lado de terra, de água a água. Um pedaço de terra entre duas águas com menos de
    12 colunas (um banco de areia) fica por murar. Uma vila com água a toda a volta tem a muralha
    dada como fechada.
  - *Estilo.* Nível 3: paliçada de cercas, 1 de altura (sobe até 2 para igualar a vizinha de cima
    num degrau). Nível 4: pedregulho; nível 5 e 6: tijolo de pedra. Estes são de blocos inteiros
    com 4 de altura (`Walls.RAMPART`) e o topo é um adarve: entre duas colunas vizinhas nunca
    desce mais de um bloco, por isso a coluna de baixo sobe (até 3 blocos; numa falésia o adarve
    interrompe-se). Paga-se um item por bloco. Ao subir de nível, cada coluna é refeita no estilo
    novo e o material antigo volta ao stock.
  - *Escadas.* Cada troço com 8 colunas ou mais tem um lanço de escadas para o adarve junto a uma
    ponta (junto às duas, a partir de 32 colunas): degraus de escada do material da muralha, a
    entrar a direito para dentro da vila, um por bloco de altura, sobre blocos inteiros. Dois lanços
    nunca partilham um degrau.
  - *O cartógrafo não fica preso.* Uma coluna a que ninguém conseguiu chegar (o recado esgotou a
    paciência) fica de parte um quarto de dia; uma que o stock não paga, ou onde está alguém (blocos
    inteiros sufocavam-no), fica de parte uns segundos, e ele segue para a seguinte.
  - *Postos no adarve* (`WallPosts`). O adarve é seguido a partir da cabeça de cada lanço de
    escadas já construído, de coluna em coluna, enquanto o topo não sobe nem desce mais de um
    bloco. Só no que assim se alcança há postos: um em cada ponta (junto a um portão, onde a
    muralha acaba na água) e depois um a cada 8 colunas. A cabeça das escadas fica livre. Um troço
    sem escadas feitas, ou para lá de uma falha ou de uma falésia, não tem postos.
  - *Arqueiros na muralha.* Os postos do adarve juntam-se aos das torres de arqueiro
    (`Situation.posts`) e quem os ocupa são os arqueiros (`GuardTactics.manPosts`):
    - Em calma, de dia e de noite, cada arqueiro fica num posto livre, espalhados (um posto a
      menos de 16 blocos de outro ocupado fica para o fim).
    - Com ameaças conhecidas, um posto só é ocupado se uma ameaça estiver a 24 blocos dele ou menos
      e o arqueiro não estiver mais longe do posto do que dessa ameaça: a muralha é para o que está
      do lado de fora, e um hostil já entre as casas combate-se no chão. Quem já está no posto
      fica nele até a ameaça se afastar mais de 32 blocos.
    - Sob alarme sem nada à vista, sobem e esperam.
    - No posto, e a caminho dele, o arqueiro dispara sobre o que chega ao alcance do arco mas não
      persegue nada (`Actor.holdGroundUntil`).
    - A subida faz-se por pontos de passagem (`WallWalk`, `GuardCommands.holdPost`): pé das
      escadas, cabeça das escadas, posto. Sem isso o arqueiro ia a direito até à base da muralha
      por baixo do posto e ficava lá, porque a procura de caminho só vê 24 blocos.
    - Um arqueiro que não se aproxima um bloco do posto em 20 segundos desiste dele: o posto fica
      de fora dois minutos (`VillageDefense.postsOutOfReach`) e ele toma outro, ou volta às rondas.
  - *Limites.* Só os arqueiros sobem; os outros guardas ficam em baixo. O topo não é iluminado,
    por isso de noite podem nascer monstros lá em cima. Um hostil encostado à base da muralha
    fica fora da linha de vista de quem está por cima dele. Uma coluna com uma árvore em cima
    fica por fazer até a árvore sair. Um rio estreito abre a muralha como o mar.
  - Debug: `/citymustgrow debug village wall [<nível>]` ergue a muralha toda de uma vez e de graça
    (`LevelCartography.raiseNow`), pelo mesmo código do construtor; com um nível, no estilo desse
    nível, que fica fixo em memória (`forced`) até `wall remove` ou o servidor parar. O que estava
    de pé é desmontado primeiro. Uma coluna onde está alguém fica por fazer.
  - `/citymustgrow wall plan` diz o estilo, quantas colunas se muram, em quantos troços, quanta
    água fica aberta, quantas escadas e quantos postos para arqueiros há no adarve.
- Muralha do jogador (RP.3): `/citymustgrow wall expand` marca o sítio onde o jogador está
  (`WallExpansions`: um lote `citymustgrow:plot/expansion` de 1×1 no plano da vila, até 16 marcas e
  96 blocos do centro). O contorno da muralha inclui todos os lotes, por isso o cartógrafo
  redesenha-a à volta da marca no minuto seguinte. O construtor desmonta o troço antigo, com
  reembolso, e ergue o novo. `wall marks` mostra as marcas e `wall clear` tira-as.
- Reparação (R3.12): `WorksSavedData` guarda o template e a rotação de cada obra acabada.
  `LevelRepairs` (de segundo a segundo) espera 10 s depois de um ataque. Depois compara os
  edifícios com o template e, para o mais danificado, encomenda uma obra de reparação
  (`ConstructionService.repair`), que só paga os blocos em falta. `Village.underway()` ignora as
  reparações, por isso o edifício nunca deixa de contar como construído.
- Pós-ataque (lote 4, `LevelDefense`): entre ondas de raid os guardas reagrupam. No fim do raid
  ficam contadas as baixas e a vila descansa (`calmFor` falso durante `RECOVERY_TICKS`). Um golem
  ferido é tratado com ferro do stock. Um guarda morto é substituído logo; um que desapareceu
  continua no rol durante um dia (`DefenseScan.AWAY_TICKS`). Os guardas órfãos são recolhidos. O
  jogador que mata hostis ganha reputação, e os jogadores próximos recebem o aviso na actionbar.
- Defesa (RP.1): a reunião é a praça à porta da câmara (2 blocos fora da porta virada para os
  outros lotes; `DefenseScan.rally`). A câmara é abrigo, à noite e no alarme. Em dias calmos, cada
  arqueiro fica no posto livre mais perto (`GuardOrder.Post`: o topo de uma torre de arqueiro ou
  um posto no adarve da muralha; ver "Arqueiros na muralha" acima).
- Abrigo (sexto playtest, RS.1–RS.2): os villagers escondem-se nas casas, nunca na praça. Casas
  são os lotes de abrigo e as camas debaixo de teto (`DefenseScan.houses`). `Refuges.keep` escolhe
  as mais perto do coração da vila (uma por 4 villagers, 2 no mínimo) e cada um vai para a casa
  segura mais perto dele dentro dessas. Quem já está dentro de uma casa (`Situation.indoors`) fica
  lá enquanto houver hostis à volta dela; só sai, para o reduto, com o alarme e o
  caminho livre. Os guardas cobrem o caminho do villager até à casa dele, não até à praça. O ponto
  de reunião (`DefenseScan.rally`) é dos guardas; só uma vila sem casas se junta lá.
- Rondas (RS.3–RS.4): a rota é uma sugestão (`core.defense.Rounds`, com estado por vila). Quem
  anda a ronda (guardas e vigia) vai para o ponto seguinte; um ponto de que não se aproxima um
  bloco em 5 s (`Progress`) sai das rondas de todos por 2 minutos, e ao terceiro seguido o guarda
  passeia 10 s e volta a entrar onde estiver. `GuardRoutes.walkable` já deixa de fora os pontos em
  cima de árvores, telhados e muros, e os que caem dentro de lotes. O vigia anda a ronda sem parar
  e pára uns segundos em cada ponto a olhar (e a procurar escuro). `Pursuit` larga por meio minuto
  a ameaça a que nenhum guarda chega. `ThreatFilter.buried` ignora hostis em cavernas. Um ator sob
  ordens não está preso à sua "casa" vanilla (`Actor.isWithinHome`), que só limita os passeios.
- Debug `/citymustgrow debug fastgrowth on|off|status` (`LevelFastGrowth`, não fica guardado):
  a cada segundo de jogo, cada vila perto de um jogador recebe no stock o que
  precisa — `FastGrowth.WORKS_KIT` (toros, tábuas, pedra, tijolos, tochas, carvão, pão), o stock de
  fundação, o custo do clérigo, os preços e o equipamento dos guardas, tudo a pelo menos 64 (4 do que não empilha, como arcos), e a
  conta inteira da obra que não podia pagar (uma tag paga-se com o primeiro item dela). Sem obra,
  decide logo, sem esperar pelo conselho do dia (dez segundos de pausa se nada arrancar). Os
  villagers vanilla mantêm o horário (RP.9): só o construtor, que é nosso, trabalha de noite.
  Corre em ticks de jogo, por isso o `ultratick` acelera-o com o resto do mundo.

## Gerador de estruturas (Fase 6, `core.structure`)

Decisão e proposta em `docs/decisions/procedural-structure-generator-v2.md`. Está feita a **casa**
(versão 2: janelas, várias camas, segundo andar, paletas por nível) e as vilas já a constroem: as
casas do mod são geradas, com os templates vanilla como recurso.

- **Primeiro símbolos, depois blocos.** Uma estrutura é uma `Grid` densa (`short[]`, índice
  `y·W·D + z·W + x`, sem objeto por célula) de `Role` (PLINTH, FLOOR, WALL, POST, BEAM, GABLE, ROOF,
  RIDGE, WINDOW, STEP, DOOR_*, BED_*, LIGHT, CLEAR, GROUND) com uma orientação por célula. Só a `Palette`
  conhece blocos, e só no fim.
- **A receita é o id do blueprint.** `StructureRecipe(type, version, width, depth, floors, beds,
  palette, seed)` escreve-se e lê-se como
  `citymustgrow:generated/house/v2/7x9/1f1b/oak/00c0ffee00c0ffee`. As obras, as
  reparações, a inspeção e os saves já guardam um edifício só pelo id do blueprint, por isso não
  mudou nenhum formato: `TemplateBlueprints.find(id)` reconhece um id gerado e volta a gerar o mesmo
  blueprint (função pura da receita), e o `Look` da vila veste-o como veste um template
  (`.../_look/citymustgrow/none/red`). Quem pede um blueprint pelo id não distingue um do outro.
- **Versão do gerador.** Uma alteração que mude o que uma receita dá sobe `HouseGenerator.VERSION`
  e mantém o gerador antigo: o que está construído foi feito pela versão que o id diz. Os golden
  tests (`core/src/test/resources/structure/golden`) apanham a mudança que não era para acontecer.
- **Passos com falha precoce**, cada um com o seu fluxo aleatório (`Phase.random(seed)`, sal fixo
  por passo, nunca o ordinal): `MASSING` (caixa, altura das paredes 3–4, cumeeira ao longo do lado
  maior, beirais de 1 a partir de 7 de largura), `FACADE` (frente e porta, ao meio ou um ao lado),
  `STAIRS` (num segundo andar: um lanço direito encostado a uma parede, um degrau por nível, com o
  poço aberto no soalho por cima), `INTERIOR` (cada cama com a cabeceira na parede, o mais longe da
  entrada, de preferência num canto, sem cortar o caminho às outras nem ao pé da escada; primeiro
  no andar de cima; uma luz por piso), `VOXEL` (escrita e verificação das células). O que um
  passo tira não desloca o que outro decidiu: a mesma receita com mais uma cama, mais um andar ou
  outra paleta (`formed`, `in`) mantém a caixa, a porta, as janelas e a primeira cama. É isso que
  faz de uma melhoria a mesma casa crescida.
- **Janelas** a um compasso par contado das duas pontas de cada parede (uma ao meio numa parede
  curta, um par de cada lado do meio numa comprida), nunca num canto; a porta fica com o lugar da
  janela em que calha. Num segundo andar repetem-se por cima.
- **A camada de baixo substitui o bloco de cima do terreno**, como o lote a entrega (`Lot.origin.y`
  é o Y do chão): o piso fica ao nível do terreno e a porta abre diretamente para ele. Debaixo dos
  beirais o terreno fica (`GROUND`: aterra-se com terra só onde faltar).
- **`VoxelValidator`** verifica as células, venha de onde vierem: apoio (nada no ar; porta, cama
  e luz com chão por baixo), caminho do terreno à volta até um lugar ao lado de cada cama, altura
  livre em todo o piso, selagem (o ar do interior não chega ao limite da estrutura senão pelas
  portas) e portas e camas inteiras. Caminho e altura são por `AgentProfile` (altura, degrau que
  sobe, queda que aguenta, se abre portas); a casa é verificada para o villager e para o jogador.
  Os meta-testes estragam uma casa boa de cada maneira e exigem que o validador a apanhe.
- **`Structures.design(Brief)`** responde ao pedido de uma vila (camas, tamanhos que o terreno
  permite, paleta, máximo de cada material, seed) com uma receita que funciona, em até 3
  tentativas tiradas da seed do pedido. O máximo por material é restrição dura; o comando usa
  metade de `Storage.BASE`, o invariante que nenhum edifício pode ultrapassar. Uma casa tem 1 a 6
  camas e 1 ou 2 andares; um segundo andar precisa de 7 de lado ao longo da escada.
- **O que já foi desenhado fica lembrado.** `Structures.design` e `Structures.emit` guardam as
  últimas 128 respostas (`Remembered`, a menos pedida há mais tempo sai): uma receita dá sempre o
  mesmo projeto, e uma vila pede os mesmos poucos de cada vez que pesa o que construir.
  `Structures.generate` desenha sempre, e `Structures.generated()` conta os desenhos feitos (o
  aviso de decisão lenta diz quantos foram).
- **Paleta pela paisagem e pelo nível.** `Palettes.forVillage(paisagem, nível)`: a base é a da
  paisagem (carvalho; abeto na taiga e na neve; acácia na savana; arenito, com telhado plano, no
  deserto; as paisagens sem edifícios próprios usam a da sua parente e o `Style` troca depois os
  blocos) e o escalão (`Tier`) é o do nível: `oak` (tábuas entre postes de toro) até ao nível 2,
  `oak_stone` (paredes de pedregulho, empena e telhado em madeira) no 3 e no 4, `oak_brick`
  (tijolo sobre pedra talhada) a partir do 5. A escolha fica na receita, por isso a casa não muda
  quando a vila sobe; só uma melhoria lhe dá a paleta nova. As paletas vivem em Java (`Palettes`)
  até a forma estar assente; depois passam a data packs.
- **As vilas constroem-no** (`core.app.VillageDesigns`, progressão passo 6): um `BuildingType` com
  `generated` é desenhado para a vila (`fresh`: semente da vila e do número de lotes, tamanho
  dentro dos limites do tipo; `smallest` quando o primeiro tamanho não tem lugar), e
  `VillageGrowth.templateFor` devolve essa receita em vez de um template. Numa melhoria,
  `grown` dá a mesma receita com a forma e a paleta do tipo novo, primeiro no mesmo lote e depois
  2 e 4 mais larga; uma casa vanilla melhorada é desenhada de novo para o seu lote.
- **`Emission`** transforma o plano num `Blueprint` normal: corpo `SOLID`, porta, cama e luz
  `DETAIL`, o que fica livre `AIR`, o terreno debaixo dos beirais `FILL`. A `BuildOrder`, o custo
  (`bill()`), o `BuilderTask`, as reparações (`LevelRepairs`, por comparação com o blueprint, como
  nos templates) e a `BuildingInspection` não sabem que a casa foi gerada.
- **Onde corre.** Na thread do servidor, na primeira vez que o id é pedido (depois fica na cache
  de `TemplateBlueprints`). Gerar, verificar e emitir mede 0,07 ms (5×5) a 0,3 ms (15×15), por isso
  cabe no orçamento de crescimento. Gerar fora da thread fica para quando houver K candidatas.
- **Debug.** `/citymustgrow debug structure house [seed] [largura profundidade] [andares camas]
  [paleta]`: a vila mais próxima constrói uma casa gerada como qualquer outra obra (paga-a, o
  construtor ergue-a, fica registada e é reparada), na paleta que ela usa (ou na pedida) e com o
  estilo e a cor dela. `debug structure place ...` (os mesmos argumentos): ergue-a de uma vez ao
  lado de quem pede, sem vila nem custo, para ver o que uma seed dá
  (`debug structure place 7 9 9 2 4 spruce_brick`). A resposta traz o id, e
  `debug build <id>` constrói exatamente a mesma casa.
- **Afinar.** `Measures` tira números das células de um plano, um `Refinement` prende uma medida
  entre dois limites (`Refinements.HOUSE`) e um `Survey` desenha muitas receitas e diz como as
  medidas se espalham e que regras são quebradas, com receitas para ir ver. O `SurveyTest` é o
  trinco. Em jogo: `debug structure gallery|survey|inspect|raise` (ver `docs/dev-tools.md`).
- **Por fazer** (passos seguintes): luz por cobertura, várias salas, variantes de telhado com K
  candidatas pontuadas, terreno desnivelado, e geradores para os outros edifícios (só as casas são
  geradas).

## Camadas de execução

| Camada | Responsabilidade | Corre quando |
|---|---|---|
| Dados | Vila, população, armazém, lotes, ameaças, relações | Sempre (SavedData) |
| Simulação abstrata | Produção, consumo, crescimento, preços, caravanas | Tick lento, também offline |
| Agentes | Villagers a trabalhar, guardas, fuga e alerta | Só em chunks carregados |
| Construção | Planeador urbano e colocação de blocos | Orçamento de blocos por tick |

A verdade vive nos dados; as entidades são avatares. Ao voltar, a vila recupera o tempo
perdido por cálculo (catch-up) — o mesmo código da simulação online, sem adaptadores.

## SOLID na prática

- **S** — um sistema, uma responsabilidade (`ProductionSystem`, `PricePolicy`, `ThreatMap`).
  Nenhum sistema toca no mundo.
- **O** — comportamento novo entra por implementações registadas e data packs.
- **L** — *contract tests*: todas as implementações de um contrato passam a mesma bateria.
- **I** — portas pequenas (`TerrainReader`, `BlockPlacer`, `VillageRepository`), nunca um
  `WorldAccess` gigante.
- **D** — o domínio depende de portas; `common` implementa-as. Ligação num único
  composition root, sem singletons estáticos.

## Threads

- Estado: thread única (a do servidor). Nada de estado partilhado exposto fora dela.
- Cálculo pesado (planeamento urbano, rotas, tática): snapshot imutável → pool de workers →
  resultado volta como **comandos** (`Order`) numa fila aplicada com orçamento por tick.

## Regras para adaptadores

- Mixins e Brain behaviors são finos: lêem o jogo, chamam o core, executam o resultado.
- Mixins mínimos, sem `@Overwrite`, `@Inject` com prioridade baixa.
- A simulação devolve intenções (`Order.Flee`, `Order.BuildLot`); o adaptador executa-as.
- Só se cria uma porta onde há fronteira real (Minecraft, loader, persistência).
- Persistência própria via SavedData, sem Data Attachments de nenhum loader.

## Extensão (Open/Closed)

- Registos públicos em `api`: papéis, tipos de edifício, regras de preço, produtores.
- Edifícios, tabelas económicas e regras de crescimento em JSON de data pack.
- Eventos próprios canceláveis/modificáveis em `api`, alimentados por cada loader.

## Crescimento (o que construir)

- **Core**: `BuildingType` diz o que o edifício é e como se constrói (id, templates por
  `Landscape` + `default`, abrigo, se bloqueia, colocação, nível mínimo). Quando a vila o quer
  está nas **necessidades** (Fase 7, passo 2): `Need` (`core.rules`) tem uma pressão de 0 a 100
  (base mais `urgency`, zero enquanto o `when` falha) e uma escada de `Answer` (edifício e
  pergunta de diagnóstico). `Progression` (`core.app`) junta necessidades, edifícios e escada de
  níveis, que é tudo o que a decisão lê.
- `GrowthNeeds.rank` ordena as necessidades: pressão − 0,05 × unidades de material da primeira
  resposta (máx. 10) + 8 se a vila já poupa para uma das respostas (histerese, R2.12; `LevelGrowth`
  guarda o compromisso até a obra arrancar). Para cada uma diz o estado de cada resposta
  (`OPEN`, `NOT_NEEDED`, `LOCKED`, `NEEDS_CARTOGRAPHER`, `NO_TEMPLATE`, `UNKNOWN`), que é o que o
  `debug grow why` mostra. Uma necessidade com `nextLevel` responde primeiro com o que a
  `LevelRule` seguinte pede (`LevelRule.buildingsAsked`) e a vila ainda não tem: é assim que uma
  vila com tudo em ordem continua a construir.
- `GrowthProgram` (`core.app`) é o que a vila faz com o que decidiu
  ([`formula-das-vilas.md`](decisions/formula-das-vilas.md), passo 1):
  - `held` diz o que a impede de começar (calma, limite de obras, bibliotecário, cartógrafo);
  - `raise` melhora o que está de pé, junta um vizinho, ou ergue num lote novo (no tamanho mais
    pequeno se o primeiro não cabe);
  - `retireOldSeat` retira a câmara velha.

  O mundo entra por portas (`Designs`, `Works`, `Hands`). O `LevelGrowth` liga-as aos templates,
  ao `WorksSavedData` e às regras do servidor; um ensaio em seco usa `Hands.ALWAYS`.
- `VillageGrowth.grow` percorre as necessidades por essa ordem (uma obra de cada vez) até uma
  arrancar. Dentro de uma necessidade, a resposta sem lugar dá a vez à seguinte; a resposta sem
  materiais fecha a necessidade (a vila poupa para ela) e passa-se à necessidade seguinte, exceto
  se o edifício bloqueia (a câmara), que para tudo. Um edifício pedido por duas necessidades é
  tentado uma vez. O template é escolhido de forma determinística pela vila e pelo número de
  lotes (as ruas não ficam iguais).
- `Prosperity` (`core.rules`) mede a vila de 0 a 100 em cinco parcelas com teto (comida, camas
  livres, tesouro, variedade de bens, tipos de edifício de pé); é a métrica `prosperity`.
- `GrowthCouncil`: no máximo uma decisão por dia por vila, nunca no dia em que a vila é vista, e
  uma vila por verificação (`nextToMeet`), para não somar várias decisões no mesmo tick.
- Métrica nova `buildings.<id>`: lotes do plano com esse tipo de edifício (o lote guarda o tipo,
  não o template).
- **Nível da vila** (Fase 7, passo 1). `Village.level()` é guardado com a vila, começa em 1 e só
  sobe (`raiseLevel`); `VillageLevel` dá nome aos seis níveis do mod e substitui o `VillageTier`.
  `LevelLadder` (`core.rules`) é a escada: uma `LevelRule` por nível, cada uma com os seus
  requisitos (condição mais o texto em que foi escrita). `VillageProgress.advance` (`core.app`)
  sobe a vila enquanto o nível seguinte se cumpre e regista `level_up` na crónica;
  `missing`/`readings` dizem o que falta. As métricas dos níveis são as do `VillageMetrics` (com
  `level` e `built.<id>`, os edifícios de pé) mais dois factos do mundo, `guards` e `wall_closed`,
  que o `DimensionRuntime` fornece por `VillageProgress.seen` (só são lidos quando um requisito os
  pede e os anteriores já se cumprem; longe do mundo valem 0).
- **Declínio** (Fase 10, decisão `historia-das-vilas.md` §4). O nível também desce:
  `VillageProgress.decline` julga a vila contra os requisitos do seu próprio nível uma vez por dia
  da vila (`Fortune.judge`; só nos dias em que é vista, porque `guards` e `wall_closed` só existem
  no mundo) e, ao fim de `decline.level_fall_after_days` dias seguidos em falta (20), desce um nível
  (`Village.fallLevel`) e regista `level_down`. O pico (`Fortune.peak`) nunca desce: muralha e
  calçada seguem o estilo do pico (`VillageLevel.peak`), para uma cidade caída não refazer a
  muralha de tijolo em pedra; o que a vila pode erguer de novo segue o nível atual. A
  `Emigration` (`core.sim`, depois da `Feeding`) conta os dias de tempos difíceis (prosperidade
  abaixo de `(nível − 1) × decline.hard_times_per_level`, por isso um lugarejo nunca os tem) e,
  passada a tolerância (`grace_days`), cada aldeão parte com `leave_permille`/1000 por dia, com
  `hard_times_begin`, `left_hard_times` e `hard_times_end` na crónica. A `Condition` (em crise, em
  declínio, decadente, florescente, estável) sai de uma tabela de sinais e vai no livro
  (`VillageBook.Fortune`, protocolo v20). Tudo atrás de `decline.enabled` na config; o
  `Fortune` guarda-se dentro da `Life` (`fortune`), sem migração.
- `BuildingType.level` é o nível mínimo: o `GrowthNeeds` marca como `LOCKED` a resposta que a vila
  ainda não pode construir. `LevelGrowth.advance` corre em cada verificação (1200 ticks) e antes de
  cada decisão, guarda a vila e avisa os jogadores (`VillageNews.levelUp`). `Lamps`, `Walls` e
  `JobQuota` leem o nível.
- **Obras como respostas** (Fase 7, passo 4). Candeias, caminhos, pontes, muralha e guardas além
  da guarnição são `VillageWork` (`core.rules`): uma `Need.Answer` pode ser um edifício ou uma
  obra (`work`), que abre a um nível como um edifício mas não ocupa lote nem a vez do construtor.
  `GrowthNeeds.ordered` dá as obras que a vila faz agora (todas as abertas de todas as necessidades
  que apertam) e o `rank` mostra-as em `Ranked.works`. No mundo, `LevelGrowth.orders` guarda a
  resposta por 100 ticks e cada sistema pergunta antes de trabalhar (`orderedBy`): o vigia antes de
  marcar um poste (`LevelDefense.lookForDark`), o cartógrafo antes de cada coluna de muralha ou de
  ponte (`LevelCartography`), a contratação além da guarnição (`GuardRecruitment.tryHire`), e os
  caminhos em `LevelGrowth.layWays` (ao acabar um edifício e em cada verificação).
- **Melhorar no lote** (Fase 7, passo 5). `BuildingType.upgradesTo` diz em que tipo um edifício se
  transforma; o tipo de destino nunca vai para terreno novo (`Progression.improvedFrom`,
  `GrowthNeeds` só o dá por aberto com uma origem de pé). `LevelGrowth.improve` percorre os lotes de
  origem do mais antigo para o mais novo e as plantas do destino, e chama
  `ConstructionService.upgrade`: `LotPlanner.enlarge` procura o lote novo (contém o antigo, só
  cresce para chão `BUILDABLE`, respeita os outros lotes e a praça; a planta pode deitar-se,
  `Orientation.facingCenter`), a vila paga `upgradeCost` (novo menos antigo) e o lote novo toma o
  lugar do antigo no plano (`VillagePlan.replace`). A obra é uma `Construction` com `replaces`
  (lote, planta e rotação do antigo, guardados com a vila): o construtor segue
  `BuildOrder.upgrade` (os passos do novo e, no fim, o que sobra do antigo onde o novo não põe
  nada) e o `LevelConstruction.replacing` deixa-o tirar os blocos do antigo que ainda são o que
  ele lá pôs, e mais nenhuns. O registo da obra antiga (`WorksSavedData`) é esquecido ao começar,
  para as reparações não a quererem repor, e `LevelGrowth.countHomes` não deixa as camas descer
  enquanto a melhoria dura.
- **A rua principal** (Fase 7, passo 5) é mais uma `VillageWork` (`STREETS`, nível 3), respondida
  pela ligação com o facto `streets_missing`. `Streets` (`core.planning`, puro) traça-a: um
  Dijkstra da borda da praça para fora, com os caminhos existentes a custar 1 e o resto 4, à volta
  dos lotes e das colunas da muralha, até cada portão (`Streets.gates` junta as colunas abertas do
  anel em portões), e alarga-a para 3. `LevelStreets` planeia-a uma vez por dia (ou quando mudam
  os lotes ou o nível), conta o que falta e pavimenta bloco a bloco, pago do stock; o
  `LevelCartography` pousa-a entre as pontes e a muralha, pelos mesmos recados do cartógrafo.
  Gravilha e pedregulho são chão como outro qualquer, por isso `StreetsSavedData` guarda os blocos
  pavimentados: `LevelTerrain` dá-os como `WAY`, os caminhos juntam-se a eles e o anel da muralha
  conta-os como cruzamento (um portão).
- **Juntar e demolir** (Fase 7, passo 7). Uma `Construction` pode levar consigo vizinhos
  (`absorbs`, numa melhoria) ou ser só uma demolição (`demolition`); `takesDown()` dá tudo o que a
  obra tira do caminho. `LotPlanner.enlargeOver` é o `enlarge` com um vizinho a contar como terreno
  livre (o lote tem de chegar a ele); `ConstructionService.join` paga o novo menos os dois antigos
  e devolve a sobra, `demolish` começa a demolição e `demolished` liberta o lote e devolve o
  material. Os dois exigem camas livres para quem mora na casa que desce
  (`ConstructionService.beds`). `BuildOrder.upgrade` aceita vários edifícios antigos e repõe terra
  onde um chão fica de fora; `BuildOrder.demolition` tira tudo de cima para baixo e repõe o chão.
  `PhysicalWork.stepsOf` e `worldOf` escolhem os passos e o que o construtor pode tirar.
  No `LevelGrowth`, `improve` tenta a junção (`join`) quando nenhuma casa cresce em terreno livre,
  e `openStreet` (cidade, uma vez por dia, sem mais nada começado) pergunta ao `Streets.inTheWay`
  que casa está sozinha no caminho da rua: dois Dijkstras, um à volta dos lotes e outro com as
  casas da vila como terreno aberto. No fim, o `DimensionRuntime` tira o lote do plano e o
  `LevelStreets.tread` pisa a rua no terreno livre.
- **O reino** (Fase 7, passo 7). O `ColonyBook` guarda a capital de cada linhagem (`crown`,
  `capitalOf`, `line`); `Kingdoms.crown` coroa a primeira vila da linhagem a chegar ao nível 6 e
  escreve-o nas crónicas. O `LevelGrowth` avisa o `DimensionRuntime` de cada vila ativa depois de
  ela subir de nível (`afterLooking`). Os factos `colonies`, `routes` e `allies`
  (`VillageNetwork.allies`) entram no `VillageProgress.WORLD`; o nível 6 pede `allies >= 2`.
- **O que a vila sabe para decidir isso.** `Incidents` (`core.village`, em `Life`, guardado com a
  vila) conta por dia hostis vistos, hostis mortos por guardas, aldeões mortos e edifícios
  danificados; `Village.lately` soma os últimos 3 dias e o `VillageMetrics` expõe-nos. Quem conta é
  o `LevelDefense` (compara a vigia deste passo com a do anterior) e o `LevelRepairs` (o que
  encontra ao olhar pelos edifícios depois de um ataque). Os factos do mundo
  (`VillageProgress.WORLD`: `guards`, `wall_closed`, `dark_spots`, `lamps`, `unconnected`,
  `bridges_missing`, `streets_missing`) vêm do `DimensionRuntime` por `VillageProgress.seen`, cada um calculado só
  quando uma condição o lê, e servem os níveis e as necessidades.
- **O atril da vila** (Fase 7, passo 3) é o sítio onde o jogador lê tudo. Usar um atril vazio no
  terreno de uma vila abre o livro dela (`VillageLectern`, no gancho `onBlockUse` dos dois
  loaders): com livro pousado, com um livro na mão ou a agachar, o vanilla (e o mercado do
  bibliotecário) seguem como antes. A tecla do livro abre o mesmo ecrã dentro do terreno.
  O `VillageBook` (protocolo v14) leva o nível e o mais alto que há, a prosperidade, o que o nível
  seguinte pede (`VillageProgress.goals`: cumprido ou não, e "tem / pede" quando o requisito é
  `métrica >= n`), as necessidades que apertam com a resposta escolhida (`LevelGrowth.ranking`), a
  árvore (`LevelGrowth.tree`, quantos de cada estão de pé e, desde a v14, de que edifício cada
  um é melhorado) e a crónica, além do que já levava.
  O `VillageBookScreen` mostra-o em nove separadores; o servidor calcula tudo e o cliente só
  traduz ids. O `VillageStatus` (o HUD) ficou só com nome, nível e alarme.
- **A praça** (`VillageSquare`): enquanto não há câmara, a vila põe um atril e uma mesa de
  cartografia lado a lado a 3 blocos do sino, e repõe o que faltar (como o baú: só com um jogador
  perto e com `mob_griefing`; olha pela praça quando é vista pela primeira vez e depois uma vez por
  dia). Dão-lhe bibliotecário e cartógrafo desde o nível 1, à custa de dois desempregados.
- **Adaptador** `LevelGrowth` (job de `DimensionRuntime`, a cada 1200 ticks): para vilas com o
  centro ativo, reconta as camas pelos POIs de casa (`SettlementScanner.homesAround`: as vilas de
  comando não têm sino e as casas novas registam POIs um tick depois) e, se o conselho reunir,
  decide. O `Starter` carrega o template (`TemplateBlueprints`, `NO_TEMPLATE` se faltar) e chama
  `ConstructionService.start(village, tipo, planta, LevelTerrain)`. Decisões a `info` (arranque) e
  `debug` (recusas).
- Camadas: `building` pode depender de `rules` (condições dos tipos de edifício).
- **Custo medido** (`debug grow` imprime o tempo): 2–8 ms por decisão em terreno natural,
  dominado pela leitura do terreno; o `LotPlanner` puro custa < 0,5 ms (lê cada coluna uma vez para
  arrays e guarda os anéis de candidatos). Fica na thread do servidor. R2.15: cada decisão aparece
  no profiler como `citymustgrow_growth`, uma acima de 8 ms (`LevelGrowth.BUDGET_NANOS`) fica no
  log, e `LotPlannerTest.planning_stays_within_its_budget` é o teste de regressão.

## Defesa

Núcleo em `core.defense` (Java puro, determinístico; só vê o domínio `village`). Um passo de
defesa por vila ativa (`VillageDefense.step(Situation)`) a cada 10 ticks:

1. **Alerta por vizinhança** (`AlertNetwork`): quem vê um hostil (raio 16) avisa quem está a
   ≤ 12 blocos, que avisa os seus vizinhos, e assim por diante (componentes ligados, por id). Um
   hostil é *reportado* quando o aviso chega a um guarda (ou um guarda o vê). Um villager isolado
   sabe do perigo e foge, mas os guardas não ficam a saber.
2. **Mapa de ameaças** (`ThreatMap`): o que foi reportado fica conhecido na última posição
   reportada (os guardas continuam a caçá-lo quando os villagers o perdem de vista); esquece-se
   quando morre, sai da área vigiada ou passa 200 ticks sem novo aviso.
3. **Utility AI dos guardas** (`GuardTactics`): cada ação tem um score — intercetar (perigo da
   ameaça × proximidade; o perigo cresce perto do centro e de civis expostos), escoltar um civil
   exposto, guardar o ponto de reunião, patrulhar (base baixa). Três passos:
   *reserva* (sempre ≥ 1 guarda com os civis havendo perigo, ⅓ sob alarme — o guarda que menos
   falta faz noutro sítio), *guloso* (o melhor par guarda/ação, com retornos decrescentes para o
   mesmo trabalho e escoltas exclusivas) e *esquadrão* (`Squad`: com ≥ 2 ameaças os intercetores
   reúnem-se no membro mais perto do centro e só então atacam juntos a ameaça mais perigosa; não
   voltam a reunir-se por se espalharem no combate). Empates por id.
4. **Civis** (`CivilianProtocol`): com um hostil a ≤ 8 blocos, vão para o ponto de reunião; se o
   próprio ponto está tomado, fogem para longe do hostil. Sob **alarme** (raid ativa, sino tocado
   ou `debug alarm`, 600 ticks), todos se reúnem no ponto (o centro da vila, onde está o sino).
5. **Contratação** (`GuardRecruitment`): 1 guarda por 6 villagers (máx. 3); com ferro no stock
   a vila paga 36 lingotes e ganha um iron golem; no máximo uma contratação por dia.

Adaptadores em `common.defense`:

| Classe | Papel |
|---|---|
| `DefenseScan` | Só vilas com o centro a ser ticked; caixas à volta do centro, os mais perto primeiro (orçamento: 48 civis, 8 guardas, 24 hostis). Villagers e golems pertencem ao centro mais próximo; hostis (`Enemy`, sem creepers) são partilhados. Lê `ServerLevel.getRaidAt` e os sinos da vila (POIs de reunião a ≤ 32 blocos) a tocar. |
| `GuardCommands` | Iron golems vanilla: `setTarget` quando a ameaça está a ≤ 16 blocos, senão navegação até lá; o guarda da reserva pode lutar perto mas volta quando se afasta > 6 blocos. Os goals vanilla fazem o combate. |
| `CivilianCommands` | Villagers vanilla pela memória `walk_target` (como `VillagerBody`); fuga com `LandRandomPos.getPosAway`. |
| `LevelDefense` | Job do scheduler por dimensão; os villagers com uma ordem ficam fora de serviço para o `PhysicalWork`. |
| `DefenseSavedData` | `citymustgrow_defense.dat`: golems contratados e última contratação, por vila. Ameaças, alarme e esquadrões são transitórios. |

Porque guardas = iron golems: são entidades vanilla que já sabem lutar (goals de alvo e corpo a
corpo), os clientes vanilla conhecem-nos e não é preciso mexer no Brain dos villagers (que não
atacam). O mod só escolhe o alvo e o sítio; os golems de jogadores nunca são recrutados.
Debug: `/citymustgrow debug threats` (ameaças, alarme, esquadrão e ordens da vila mais próxima)
e `debug alarm`.
## Comércio com o jogador (`core.trade`)

- **Núcleo puro** (`core.trade`, regra própria no `ArchitectureTest`: só vê `kernel` e `village`; só
  `app` o usa). `PriceCurve` dá o preço unitário `p(s) = 2·base·T/(T+s)`: o dobro do preço base
  sem stock, o preço base na meta `T = target + per_villager × população`, a cair para zero com o
  excesso. O valor de um lote é o integral de `p` sobre o stock que move, a partir de uma única
  função cumulativa arredondada a micro-esmeraldas (`StrictMath.log1p`): os valores somam-se
  exatamente, por isso partir uma venda em lotes nunca rende mais do que vendê-la de uma vez.
- **`Market`** converte em esmeraldas inteiras: vendas arredondadas para baixo, compras para cima
  (mínimo 1), com spread de 10% de cada lado (`MarketTerms`). O bónus de reputação (até 3%) é
  sempre menor do que o spread, por isso comprar e revender nunca dá lucro. Limites por pesquisa
  binária: tesouraria (a vila não paga o que não tem), reserva (25% da meta nunca se vende) e a
  bolsa do comprador.
- **Reputação** (`Standing`): esmeraldas de troca justa; o que se ganha num dia só conta a partir
  do dia seguinte (todos os lotes de um dia veem o mesmo bónus). Porta `TradeLedger`, adaptador
  `MarketSavedData` (`data/citymustgrow_market.dat` por dimensão, formato 1) com reputação por
  jogador e vila e as últimas 16 trocas. O `VillagesSavedData` não mudou.
  **Uma só fonte de verdade (R4.9):** a reputação de mercado é só o `Standing`; não lê nem escreve
  o Gossip vanilla (que continua a servir apenas os preços das trocas vanilla). Cada dia, ao
  assentar, os pontos antigos aproximam-se de zero (bom nome: 0,5% ao dia, mínimo 1; mau nome,
  perdão: 2% ao dia, mínimo 1; nunca cruzam o zero), e o que se ganhou no dia anterior entra sem
  desgaste. Limite de ±100 000 pontos; o bónus de preço tem o seu teto próprio (`MarketTerms`).
  O roubo penaliza (`THEFT_PENALTY`), e ferir ou matar a gente da vila também (`HARMED`). O perdão
  devolve a confiança ao fim de dias sem novas faltas.
- **Caso de uso** `MarketService` (`core.app`): o mercado é o `Stockpile`; as esmeraldas da vila
  são a tesouraria. A vila só compra o que cabe no stock (`Storage`); cheia desse bem, recusa
  (`WAREHOUSE_FULL`). Só mexe no stock; o adaptador move os itens do jogador nas
  quantidades exatas do `Deal`.
- **UI**: o servidor (`MarketCounter`, `common.trade`) é a fonte de verdade. Envia o mercado como
  está (`MarketOffer`: bens, stock, preços, porquê) e recebe ordens (`MarketOrder`: bem, lado e
  número de pilhas). O jogador só muda nas quantidades do `Deal`; nada fica num slot que o cliente
  possa tirar. O ecrã do cliente (`MarketScreen`, R4.11) tem:
  - separadores: tudo, pedidos, comida, blocos, equipamento, outros;
  - pesquisa pelo nome traduzido ou pelo id;
  - ordenação: a da vila, nome, preço ou stock;
  - páginas de 7, com a roda do rato a mudar de página;
  - widgets e sprites de botão vanilla, e chaves de tradução.

  O filtro é puro (`MarketBrowser`, com testes). Passar o rato sobre um bem explica o preço (R4.8):
  - o preço base e o de hoje;
  - o stock e a meta;
  - quanto as obras e a comida juntam à meta (o prémio de procura);
  - o efeito no preço.
- **Mercador dedicado (R4.12, decisão):** é o ator `citymustgrow:merchant` na banca do edifício
  `citymustgrow:market`, e não uma profissão vanilla nova. É o mesmo padrão dos nossos outros
  ofícios (construtor, guardas, clérigo). Os postos de trabalho vanilla (bloco da profissão) servem
  de banca, com os bens da profissão em destaque. As trocas vanilla mantêm-se: o uso normal abre-as.
  Os preços do mercado não leem nem mexem nas ofertas vanilla, e vice-versa.
- **Tesouraria (R4.7, `core.sim.Treasury`, um sistema do dia):**
  - quotas de 0,1 esmeralda por aldeão e por dia;
  - manutenção de 0,05 por lote, nunca mais do que há (não há dívida);
  - acima de um teto (64 + 16 por aldeão), gasta 10% do excesso por dia.

  As frações acumulam-se ao longo dos dias sem sorteio, por isso o resto da simulação não muda.
  Teste de longo prazo (`TreasuryTest`):
  - com compras grandes todos os dias, a tesouraria estabiliza perto do teto;
  - com vendas que a esvaziam, nunca fica a zero mais de um dia;
  - 1000 dias de simulação completa mantêm a vila solvente.
- **Armazém (R4.10):** quem tira bens do baú com esmeraldas no inventário paga-os ao preço de
  compra, até onde as esmeraldas chegam (`MarketService.taken`). Só o resto conta como roubo.
- **Ataques (R4.9):** `LevelGrievances` lê o que o vanilla já guarda: quem feriu por último um
  aldeão ou golem da vila, e quando, e quem fica com o crédito da morte.
  - Cada golpe de um jogador custa `HURT_PENALTY` (10) e uma morte custa `KILL_PENALTY` (100).
  - Fica no histórico como `HARMED`.
  - A criatura conta para a vila mais próxima de cujo alcance (48 blocos) faz parte, e não para a
    primeira da lista: duas vilas próximas não se trocam as queixas.
  - Funciona igual nos dois loaders, sem eventos.
- **Carga (R4.13):**
  - `MarketLoadTest`: 40 comerciantes em 5 vilas e 50 000 ordens de todos os tipos, sem criar nem
    perder nada e sem stock negativo.
  - GameTest com 5 jogadores no mesmo mercado.
  - O mercado não usa locks (corre na thread do servidor), por isso não há deadlocks.
- **Entrada**: agachar + usar um villager adulto a ≤ 64 blocos do centro de uma vila
  (Fabric `UseEntityCallback`, NeoForge `PlayerInteractEvent.EntityInteract`, ambos para
  `CityMustGrow.onEntityUse`; sem mixins); o uso normal mantém o comércio vanilla. Debug:
  `/citymustgrow debug prices|trades|market` (`MarketDebug`, registado à parte; o Brigadier junta-o
  à árvore `debug`).

## Contratos de troca (R1.17–R1.26, R1.39)

O contrato é um barril próprio (`citymustgrow:contract`) que troca sozinho com o mercado da vila mais
próxima, um lote de cada vez, alimentado e esvaziado por funis.

- **Peças puras (`core.contract`):**
  - `ContractBook`: o registo de IDs (cópias recusadas, limites por dono, vila e chunk) e as
    condições de cada contrato (`ContractTerms`: XP, arrendamento, suspensão).
  - `ContractExchange`: cada troca é atómica (R1.19).
  - `ContractCatalog`: quem faz o quê (R1.23), com os bens que os villagers vanilla vendem, a
    profissão e o nível em que os oferecem.
  - `ContractLevel`: os níveis 1–5 pelos limiares de XP do villager (10, 70, 150, 250) e as
    trocas por dia (24 no nível 1, até 72 no 5).
  - `ContractLease`: a renda semanal (2 + 2 × nível esmeraldas).
  - `ContractPause`: o motivo de não trocar.
- **Quem faz (R1.23):**
  - Comprar um bem do catálogo pede, na vila, um villager vivo e empregado dessa profissão no nível
    do bem (`Craftsmen`, raio de 64 blocos à volta do centro), e o contrato nesse nível.
  - O contrato ganha 1 XP por troca, mas nunca passa o nível do melhor artesão.
  - Bens que nenhum villager vende (ouro, pedra) são bens simples: nível 1, sem artesão, e o
    contrato não aprende com eles. Vender à vila também nunca pede artesão.
  - Só itens simples, como o stock os guarda: os encantamentos ficam com as trocas vanilla e os
    pedidos.
- **Arrendamento (R1.24):**
  - Um contrato novo traz a primeira semana paga.
  - Quando acaba, paga a renda com as esmeraldas dos seus slots (primeiro as saídas, depois as
    entradas). As esmeraldas saem do mundo: é um sumidouro.
  - Sem renda, pausa e não deve nada pelos dias parados.
- **Suspensão (R1.24):**
  - As condições vivem no `ContractBook` com o ID, não no bloco. Partido ou explodido, o contrato
    fica suspenso, fora dos limites, e larga o que tem.
  - O item larga sempre, mesmo numa explosão, e leva o ID nos dados (`custom_data.contract_id`,
    pela tabela de loot com `copy_components`).
  - Posto outra vez, recupera o XP e o arrendamento (`Claim.RECOVERED`), se couber nos limites.
  - Uma cópia do item continua a ser uma cópia. Ao fim de 28 dias suspenso, o ID esquece-se.
  - `/citymustgrow debug contracts` (`ContractDebug`) lista todos, com estado, nível, XP, dias de
    arrendamento e o motivo da pausa dos que estão carregados.
- **Ecrã próprio (R1.25):**
  - O menu `ContractMenu` vive em `protocol`, porque o cliente o partilha: modelo ao meio, 12
    entradas à esquerda, 12 saídas à direita, inventário em baixo.
  - O estado vai pelos dados sincronizados do menu (nível, teto do artesão, nível do bem, XP,
    trocas de hoje, motivo da pausa, stock da vila, renda e dias). É o mecanismo vanilla dos menus
    e o servidor calcula tudo.
  - `ContractScreen` (cliente) só desenha, com o fundo do baú e os sprites vanilla do slot, da seta
    de troca e da barra de XP do villager.
  - Cada loader constrói o `MenuType` (o construtor é privado no vanilla) e regista o ecrã: Fabric
    pelo `MenuScreens.register`, NeoForge pelo `RegisterMenuScreensEvent`. O protocolo passa à
    versão 9 (baú da vila: `VillageChestMenu`, `VillageChestSearch`, pausa `VILLAGE_FULL`).
- **Coexistência (R1.39):** o contrato nunca lê nem muda as ofertas vanilla dos villagers. O GameTest
  do pastor compara as ofertas antes e depois.

## Rede de vilas (Fase 5)

```
core.network  VillageNetwork (aggregate por dimensão: afinidades, caravanas, estradas), Link,
              Neighbourhood, TradeNeeds + TradeAgreement (o quê trocar), NetworkDay (um dia),
              Caravan, Road/RoadPoint, RoadPlanner (A*) sobre a porta RoadGround, NetworkStore (porta)
core.app      NetworkService (dias da rede em lockstep com as vilas), RoadPlanning
common.network      NetworkRuntime (job do scheduler), LevelRoadGround, LevelRoads (dirt_path)
common.persistence  NetworkSavedData (citymustgrow_network.dat, formato próprio)
common.command      NetworkDebug (/citymustgrow debug network ...)
                    VillageDebug (/citymustgrow debug village ...): nível, obras, coroa, à força
```

- **Camadas**: `core.network` só vê `village`, `economy` e `kernel`; nada abaixo de `app` depende
  dele (ArchUnit). Tem a sua própria porta de terreno (`RoadGround`, com `UNKNOWN` para chunks não
  carregados) em vez de reutilizar `planning.Terrain`, que trata o desconhecido como bloqueado.
- **Abstrato vs físico**: as trocas são sempre abstratas (stock → caravana → stock) e correm com
  as vilas carregadas ou não; só o pavimento das estradas é físico, e só onde há jogador perto.
- **Online ≡ offline**: antes de trocar no dia `d`, o `NetworkService` avança cada vila até ao fim
  desse dia (`VillageSimulator.advanceTo`, idempotente); depois corre o `NetworkDay`. Assim a ordem
  "dia da vila → dia da rede" é a mesma num salto de 20 dias ou em 20 passos. O
  `SimulationService` continua a avançar as vilas entre dias da rede. O job da rede corre a cada
  tick; só se o scheduler o atrasasse mais ticks do que a distância entre o fim do dia da rede e o
  fim do dia de uma vila é que essa vila podia simular o dia seguinte antes da troca (janela de
  poucos ticks, documentada e aceite).
- **Conservação**: os bens só passam de um stock para uma caravana e de uma caravana para um
  stock (propriedade jqwik); uma caravana cujo destino desapareceu volta a casa.
- **Ordem determinística**: as faixas servem-se por afinidade (maior primeiro), distância e id;
  dentro de cada faixa, primeiro do menor id para o maior.
- **Desempenho**: o grafo é O(n²) por dia, com n vilas da dimensão; o planeamento de estradas é
  limitado a 20 000 nós e a uma estrada a cada 10 s; o pavimento a 32 colunas por segundo.

## Missões (`core.quest`, decisão [`missoes.md`](decisions/missoes.md))

- **Fontes (`QuestSource`).** Cada origem lê a vila (`QuestContext`: a gente crescida e o dia) e
  propõe uma missão por problema que encontra (`QuestOffer`: fonte, origem, papéis, reviravolta).
  Dá também o plano de uma missão (`QuestPlan`: título, o que o pedinte diz, os passos — falar com
  alguém de um papel — e as maneiras de acabar, cada uma com a resposta do pedinte e os
  `Effect`s). O plano não se guarda: faz-se outra vez da oferta, sempre igual.
  - `RivalsSource`: dois rivais (`Bond.RIVALS`); testemunha amiga do rival; reviravolta: mente o
    pedinte, mente o rival, ou um terceiro (rival de um deles) atiça os dois.
  - `RumourSource`: falam nas costas do pedinte; suspeitos são os seus rivais e os faladores
    (`Temper.CHATTY`); cada um tem quem o abone, e só o abonador do culpado o desmente.
- **Quadro (`QuestBoard`).** De todas as ofertas, `OFFERS` por vila, sorteadas de novo a cada
  `EPOCH_DAYS` dias do fluxo da própria vila; nunca duas com a mesma pessoa, nenhuma de um problema
  a descansar ou com alguém ocupado noutra missão.
- **Registo (`QuestLog`).** Aceitar (no máximo `MOST_ACTIVE` por jogador, uma missão por problema),
  perguntar a quem um passo espera, resolver com o pedinte quando os passos obrigatórios estão
  feitos, desistir, e falhar por prazo ou por já não ser possível. Resolvido, o problema descansa
  `REST_DAYS` dias (para sempre com `Effect.Settled`).
- **Mundo (`common.quest.Quests`).** Guarda o registo com o overworld (`QuestSavedData`), monta as
  vistas para o cartão, o quadro e o diário (`QuestView`, `QuestList`), e aplica os efeitos:
  relação com cada papel (`Acquaintances.moved`), conduta (`Conduct.Event`), esmeraldas do tesouro
  da vila (só as que há). O interruptor é o sistema `QUESTS` dos `switches`.
- **Rede.** `QuestAct` (cliente → servidor: aceitar, perguntar, resolver, desistir, abrir o diário
  ou o quadro), `QuestList` (o quadro ou o diário) e a lista `quests` do `VillagerCard`.


## Ficha do jogador (`core.progression`, decisão [`ficha-do-jogador.md`](decisions/ficha-do-jogador.md))

- **Núcleo (`core.progression`, puro, sem dependências noutros pacotes do core).** `Skill` (sete
  perícias), `XpCurve` (`50 × L × (L + 3)`, máximo 20), `Practice` (cada ação → perícia e
  centésimos de XP por unidade), `Effect` (o que um perk muda, com a sua unidade), `Perk` e
  `PerkTree` (a tabela da decisão: dois pares e um perk de mestre por perícia), `Sheet` (registo
  imutável: XP em centésimos, perks por ordem, contagens; `practise`, `verdict`/`take` com as regras
  numa tabela — já escolhido, par escolhido, nível de perícia, nível principal —, `modifier`,
  `points`) e `Pace` (percentagem de rapidez → passos extra).
- **Mundo (`common.sheet`).** `SheetSavedData` (as fichas por UUID e o comandante de cada vila, com
  o overworld), `Sheets` (a fachada: `practise`, `modifier`, `leadership`, `supervise`,
  `relationBonus`, `take`; tudo a zero com o sistema `PROGRESSION` desligado), `SheetBody`
  (modificadores transitórios de atributo no jogador e na montada, distância a cavalo; flechas mais
  rápidas ao entrar no mundo), `SheetPractice` (dano e mortes de monstros pelos eventos dos
  loaders), `SheetViews` (a vista para o ecrã), `IdentityTagItem`.
- **Ganchos nos sistemas.** `Markets` (XP por esmeralda negociada; os pontos de preço somados à
  reputação, dentro do teto), `LevelDefense` (o comandante soma guardas ao teto: `GuardRecruitment`
  com `extra`), `PhysicalWork` (supervisão dos construtores), `VillagerSocial` (relação ganha ensina
  Lábia e sobe a percentagem dos perks), `Quests` (missão cumprida).
- **Rede.** `SheetAct` (cliente → servidor: abrir, escolher perk) e `PlayerSheetView` (a ficha toda,
  com o diário); o ecrã `client.sheet.SheetScreen` usa o kit (separadores).
## Cavalaria montada (decisão arvores-de-tropas §11)

- **Regras (`core.defense.cavalry`).** `Saddle`: tabela de regras (a primeira que serve decide) que,
  dada a situação de um soldado montável (quer montada, onde está o cavalo, se vai montado, quem
  chega aonde vai, porquê, se descansa, se já assentou), diz ficar, devolver o cavalo, receber um,
  substituí-lo, apear, largar o passeio, montar ou ir buscar o cavalo. `SteedLink`: o livro do
  cavalo (qual, onde visto, quando perdido, quando mudou; substituição um dia depois, 3 esmeraldas e
  16 de trigo, tudo ou nada). `Charge`: +2 a trote, +4 a galope.
- **Mundo (`common.cavalry`).** `Cavalry` (um por `Actor`, gravado com ele): a cada 10 ticks procura o
  cavalo, vê o caminho (o do cavalo pelo vanilla, que deixa o passageiro guiar; o dos pés pela
  `footNavigation`) e cumpre a decisão. `Steeds`: cavalo vanilla domado, selado, com a armadura da
  tropa, dono = soldado, etiqueta `citymustgrow.troop_steed`; recusa a interação de jogadores (gancho
  `onEntityUse` dos dois loaders). `SteedsSavedData` (`citymustgrow_steeds.dat`): cavalos a tirar do
  mundo quando carregarem.



## Tabernas e mercenários (`core.tavern`, decisão [`tavernas-e-mercenarios.md`](decisions/tavernas-e-mercenarios.md))

- **Gerador (`core.structure.TavernGenerator`).** Uma casa de dois pisos do `HouseGenerator`,
  mobilada peça a peça no rés-do-chão (balcão com barris e o lugar do taberneiro, `WORK_SPOT`; mesas
  com cadeiras), cada peça só se o `VoxelValidator` continuar sem falhas; os quartos são as camas de
  cima.
- **Núcleo (`core.tavern`, puro; vê só `kernel`, `village`, `defense.troop` e `progression`).**
  `Terms` (preço e soldo por nível, descontos de Comércio e Liderança, tamanho do séquito),
  `MercenaryBand`, `TavernRoster` (três bandos por semana e taberna, semeados), `Week`,
  `Companion`, `Whereabouts` (onde se senta cada companheiro livre esta semana), `Retinue` (o
  séquito: membros por ordem de chegada, até que dia está pago), `Payroll` (dia de pagamento) e
  `Hiring` (as condições numa tabela de verificações).
- **Mundo (`common.tavern`).** `CompanionFiles`/`Companions` (data pack `companion/*.json`, reload
  listener nos dois loaders), `TavernSavedData` (`citymustgrow_taverns`: séquitos por UUID, bandos
  contratados por semana), `TavernPlaces` (tabernas de pé e o lugar do taberneiro pelas âncoras da
  planta), `Purse` (esmeraldas do inventário), `RetinueBodies` (corpos efémeros que seguem o jogador)
  e `Taverns` (a fachada: uso do taberneiro, vista, contratar, seguir, pagar, grupos no mapa;
  sistema `TAVERNS`).
- **Rede.** `TavernTalk` (servidor → cliente, com a `TavernView` dentro) e `TavernAct` (cliente →
  servidor: contratar, convidar, pedir uma canção, ver a mercadoria), protocolo 33; o ecrã
  `client.tavern.TavernTalkScreen` usa o kit, os palcos e as figuras 3D.
- **Taberna viva.** `core.tavern.Presence` (quem está hoje: um homem por bando, no máximo dois bandos,
  os companheiros, dias calmos; viajantes a rondas) e `Visitor`; `common.tavern.TavernFolk` (os corpos
  efémeros na sala, de pé ou sentados num `item_display` vazio sobre a cadeira), `TavernRoom` (cadeiras
  e chão livre lidos dos blocos), `Stall` (o *merchant* do taberneiro e dos viajantes, ofertas pelo
  formato dos ofícios), `Travellers` (o que dizem; o comerciante vanilla do *spawner* reformado),
  `Visitors`/`VisitorFiles` (data pack `visitor/*.json`, reload listener nos dois loaders);
  interruptor `visitors`.
- **Fogo amigo.** `core.defense.Allegiance` (o reino é um lado: vilas, as suas gentes, séquitos) e
  `common.actor.FriendlyFire`: a mira vanilla nunca escolhe um aliado (`Actor#considersEntityAsAlly`)
  e o gancho de dano dos dois loaders (`CityMustGrow#allowDamage`) segura o golpe das armas do reino
  num aliado.
- **Rede.** `TavernView` (servidor → cliente) e `TavernAct` (cliente → servidor), protocolo 32; o
  ecrã `client.tavern.TavernScreen` usa o kit, os palcos e as figuras 3D.

## Armas e mãos (`core.arms`, decisão [`armas-e-maos.md`](decisions/armas-e-maos.md))

- **Núcleo (`core.arms`, puro; vê só `progression` pela curva de XP).** `Armoury`/`Weapon` (a tabela
  das 14 armas: proficiência, pega, dano, velocidade, alcance, estocada, escudo), `Proficiency`,
  `Grip`, `Hold`/`Hands`/`Stance` (as regras das duas mãos: golpe da segunda mão, embaraço, escudo que
  bloqueia), `Drill` (o que cada proficiência dá por nível, em centésimas), `Arms` (XP por
  proficiência, `effects(stance)`), `Drilling` e `OffHand` (intervalo e dano do golpe da segunda mão).
- **Mundo (`common.arms`).** `WeaponItems` (os itens montados da tabela com os componentes vanilla
  `attack_range`, `swing_animation`, `weapon`, `blocks_attacks`; registados nos dois loaders),
  `LongbowItem`, `JavelinItem` + `ThrownJavelin` (entidade, desenhada com o `ThrownItemRenderer`),
  `WeaponTags` (etiquetas `citymustgrow:weapons/*`), `WeaponStats`, `ArmsSavedData`
  (`citymustgrow_arms`, por UUID), `Armouries` (fachada; sistema `ARMS`), `ArmsBody` (modificadores
  transitórios `citymustgrow:arms/*`, golpe da segunda mão agendado no tick do servidor, escudo que não
  bloqueia com arma de duas mãos, XP do escudo pela estatística vanilla, tiros mais rápidos) e
  `ArmsViews`.
- **Rede.** `ArmsView` (servidor → cliente, antes de cada ficha), protocolo 33; a aba
  `client.arms.ArmsTab` no `SheetScreen`.
## Bandidos e a desvantagem (`core.power`, `core.bandit`, decisão [`bandidos-e-desvantagem.md`](decisions/bandidos-e-desvantagem.md))

- **Poder (`core.power`, puro; não vê nada além de si e de `java`).** `Fighter` (vida, armadura, dano,
  perícia → poder), `Strength` (lei quadrática de Lanchester), `Disadvantage` (log₂ da razão das
  forças, antissimétrica e monótona, provada com jqwik), `Valuables` (valor e tentação) e `Stance`
  (exigir, atacar, fugir; aguentar ou debandar).
- **Bandidos (`core.bandit`, puro; vê `kernel`, `village` e `power`).** `BanditSettings` (secção
  `bandits` da config), `EncounterOdds` (regras que poupam numa tabela, fatores da probabilidade,
  sorteio por mundo/jogador/verificação), `Ledger`, `Traveller`, `BanditKind`/`BanditBand` (tropas e
  bandos por paisagem), `HutSites` (um sítio por região de 768 blocos, pela semente), `HutPlan` (o
  gerador da cabana) e `HutRaids`.
- **Mundo (`common.bandit`).** `Bandits` (fachada: verificação de 30 em 30 s, bandos, mapa; sistema
  `BANDITS`), `BandSteering` (o que um bando faz a cada segundo), `Hideouts` (erguer, guardar,
  limpar, ataques), `BanditSavedData` (`citymustgrow_bandits`), `FighterOf`, `PlayerValuables`,
  `HutBuilder`, `Ground`, `BanditDebug`; `common.actor.Foes` (a marca `citymustgrow.outlaw`, que os
  combatentes atacam, as pessoas evitam e a defesa conta como ameaça).

## Governação (`core.governance`, decisão [`direito-de-reinar.md`](decisions/direito-de-reinar.md))

- `core.governance`: `Ruler` e a porta `Governors` (quem governa uma vila: rei, prefeito, ninguém);
  `Realms` (os reinos, implementa a porta; prefeito `// WAVE2-ELEICOES`); `Reign` (estado de uma vila
  real); `Factor`, `Tax`, `Decree`, `Unrest` (tabelas); `Reigning` (o dia de uma vila real e as
  mazelas, devolvendo `Event`s para o mundo); `Charter` (onde se pode fundar). Vê só `kernel`,
  `village` e `economy` (ArchUnit).
- `common.governance`: `RightToRuleItem` (a carta), `RoyalFounding` (salão de worldgen + vila + rei),
  `RealmsSavedData` (`citymustgrow_realms.dat`, com o overworld), `Governance` (dias, mundo, atos do
  rei, painel; `Governance.governors(level)` é a porta no mundo), `GovernanceDebug`.
- Protocolo 38: `GovernPanel` (S2C), `GovernAct` (C2S). Cliente: `client.governance.GovernScreen`,
  aberto agachado com a placa de identidade.

