# Gerador de estradas: o vestir de uma estrada (pavimento, bermas, rampas, candeeiros)

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **implementado e ligado ao mundo**: as estradas entre vilas e a rua principal são vestidas
pelo adaptador da secção 6 ([integracao-dos-geradores.md, passo 5a](integracao-dos-geradores.md)).

## 1. Contexto

As estradas entre vilas já são planeadas: o `RoadPlanner` (A* em grelha grossa) devolve uma
`Road`, uma polilinha cujas colunas (`Road.columns()`) seguem umas às outras, diagonais
incluídas, sem subir mais do que `maxClimb` entre colunas e com pontes curtas sobre rios.
O que se põe no mundo é pobre: o `LevelRoads` vira em `dirt_path` três colunas em cruz por cada
coluna da estrada, só onde há terra natural ao ar livre, e sobre a água deita um estrado de
tábuas de carvalho à superfície. A rua principal da vila (`Streets`/`LevelStreets`) troca o
caminho por gravilha e depois por pedra, bloco a bloco. Nenhum dos dois trata degraus (uma subida
de um bloco é um salto para uma carroça), bermas, lancis, iluminação ou pontes a sério.

Os itens R5.8 (candeeiros e placas) e R5.9 (pavimento por bioma, pontes) do roadmap pedem mais.
Este passo dá o mecanismo que falta, puro e determinístico, sem mexer no que já se pavimenta.

## 2. Decisão

1. Um gerador puro, `RoadDresser.dress(centreline, settings)`, em `core.structure`. Recebe a
   linha central como lista de `RoadColumn(x, z, y, ground)` (coluna a coluna, cada uma ao lado
   da anterior) e um `Settings(width, grade, lampEvery, headroom, seed)`. Devolve um
   `RoadDressing`: as células da estrada em coordenadas do mundo, cada uma com o seu `Role`, e os
   troços onde nada se pôs (água, para ponte; terra por levantar).
2. Três **graus** (`RoadGrade`), que dão a forma e os papéis; a **paleta** dá os blocos, como em
   qualquer estrutura:
   - `TRACK`: terra batida (`Role.TRACK`, novo, `dirt_path` em todas as paletas) com bermas de
     relva que o caminho vai comendo aqui e ali (uma coluna em três, decidida pela posição e pela
     semente). Sem candeeiros.
   - `COBBLED`: `PAVING` entre lancis de `MASONRY` com uma `MASONRY_SLAB` por cima, meio bloco
     acima da faixa. Sem gravilha (não tem preço). Candeeiro num poste de madeira (`RAIL` +
     `LANTERN`) a cada 16 blocos, alternando o lado.
   - `AVENUE`: `PAVING`, valeta meio bloco abaixo (`MASONRY` + `MASONRY_SLAB`), lancil `DRESSED`
     à cota da faixa, candeeiros em poste de pedra (`PARAPET` ×2 + `LANTERN`) a cada 10 blocos,
     alternando o lado.
   - `RoadGrade.of(Tier)` liga o grau ao escalão da paleta (madeira → trilho, pedra → calçada,
     tijolo → avenida). Com `oak_stone` a calçada é de pedra com lancil de tijolo de pedra; com
     `oak_brick` a avenida é de tijolo de pedra com lancil de pedra lisa.
3. **Largura** é a da faixa (3, 5, 7; qualquer ímpar até 9). As bermas ficam por fora: 1 banda
   para `TRACK`/`COBBLED`, 2 para `AVENUE`. Uma avenida de 5 ocupa 9 colunas.
4. **Geometria**: a linha central é suavizada (média de ±2 colunas, encolhendo nas pontas para as
   pontas não se mexerem) para os degraus do Bresenham não aparecerem nas bermas. Cada coluna do
   mundo pertence à coluna da linha central de que está mais perto (e herda a cota dela); é faixa
   até meia largura + 0,5 e banda k até meia largura + 0,5 + k. As pontas ficam arredondadas.
5. **Rampas sem saltos**: a superfície conta-se em meios blocos e muda no máximo meio bloco entre
   duas colunas lado a lado (um bloco a cada duas colunas). Cada célula quer a cota do seu
   terreno; fica com a média do envelope inferior e superior 1-Lipschitz (duas pesquisas de
   Dijkstra com todas as células como fonte). Isto corta e aterra metade-metade, simétrico, sem
   preferir o sentido da estrada, e vale também em curvas e cruzamentos porque se faz sobre as
   células e não sobre a linha. Onde a superfície fica a meio bloco põe-se uma `MASONRY_SLAB`.
   Escolheu-se laje e não degrau: a laje não tem orientação, e numa estrada diagonal um degrau
   não tem para onde virar.
6. **Folga por cima**: `CLEAR` desde a superfície até `headroom` (4) blocos, e até à cota do
   terreno onde a estrada corta um talude. Por baixo, `GROUND` (terra onde falta) desde o terreno
   da linha central até à base do pavimento.
7. **Água**: nada se põe. As corridas de colunas `WATER` vêm em `RoadDressing.Bridge(start, end,
   fromY, toY)`, índices da linha central e cota do pavimento em cada margem (ou a superfície da
   água, se a água chega à ponta da estrada). Os candeeiros saltam a água. Colunas `UNKNOWN`
   (chunk não carregado) vêm como `Stretch` e também ficam por pôr.

## 3. Porquê em `core.structure` e porquê uma saída esparsa

- O `ArchitectureTest` proíbe `structure` de ver `network` e `network` de ver `structure`. Os
  papéis e as paletas (o que dá blocos e preço) estão em `structure`, por isso o gerador fica lá
  e tem o seu próprio registo de entrada, `RoadColumn`, com só o que precisa (terra, água, por
  levantar). Quem junta os dois é a camada `app`, como já faz com as casas (`VillageDesigns`).
- Os papéis são os mesmos das estruturas (`PAVING`, `MASONRY`, `DRESSED`, `MASONRY_SLAB`,
  `PARAPET`, `RAIL`, `LANTERN`, `CLEAR`, `GROUND`), mais um novo, `TRACK`. Uma estrada numa vila
  de tijolo fica do mesmo tijolo das casas, e o preço sai do mesmo `material_cost`.
- A saída não é uma `Grid` nem um `Blueprint`. Uma estrada é comprida, estreita e curva: a caixa
  de uma estrada diagonal de 300 blocos tem quase tudo vazio (300 × 300 × altura). As células vão
  numa lista em coordenadas do mundo, ordenadas de baixo para cima. `RoadDressing.draw()` dá a
  `Grid` de um troço curto, para ler em texto (testes golden) ou renderizar; `placed(palette)` dá
  estados de bloco com o `Placement.Kind` (SOLID/DETAIL/AIR/FILL) que o construtor já entende; e
  `bill(palette)` dá a lista de materiais.

## 4. O que fica de fora (por agora)

- **Placas nos cruzamentos** (R5.8): precisam de um bloco com texto (entidade de bloco) e de
  saber onde há cruzamentos, que é da rede e não de uma estrada só. Fica para o adaptador: um
  `POST` com uma placa ao lado do primeiro candeeiro depois do cruzamento.
- **Bancos e floreiras** nas avenidas: opcionais no pedido; não feitos.
- **Pavimento por bioma por data pack** (R5.9): o gerador já não escolhe blocos, a paleta é que
  escolhe. Ligar paletas a biomas por data pack é trabalho das paletas (que um dia saem do Java).
- **Cotas das bermas**: só se conhece o terreno na linha central. As colunas laterais herdam a
  cota da linha central; num terreno inclinado de lado o adaptador tem de aterrar ou cortar um
  pouco mais.
- **Cruzamentos de duas estradas**: cada estrada é vestida sozinha. Onde se cruzam, a segunda a
  ser posta ganha. O nivelamento sobre células já aguentava um conjunto de estradas de uma vez.
- Sob uma laje de trilho fica o terreno (`GROUND`), e não `dirt_path`, porque o jogo transforma
  o caminho em terra quando tem um bloco sólido por cima.

## 5. Testes

`RoadDresserTest` (core): determinismo (para cada grau e largura, em reta, colina, curva, rio e
terreno acidentado), a semente só mexe nas bermas do trilho, um trilho prolongado mantém as bermas
que tinha, largura e lancis por grau, a faixa nunca tem um degrau de bloco inteiro, uma subida de
um bloco faz-se em dois meios, folga por cima, talude cortado e aterro, ritmo e alternância dos
candeeiros, água reportada como ponte com as cotas das margens, terra por levantar deixada em
paz, validação da entrada, todas as paletas fazem todas as estradas, e quatro troços golden
(`core/src/test/resources/structure/golden/road_*.txt`).

## 6. Adaptador (feito: `RoadDressings`, ver integracao-dos-geradores.md, passo 5a)

1. `app`: para cada `Road` com troços por pavimentar, `Road.columns()` + `RoadGround.cell(x, z)`
   dão `RoadColumn`s (`OPEN`/`ROUGH` → `LAND`, `WATER` → `WATER`, `UNKNOWN` → `UNKNOWN`; `LAVA`
   nunca aparece porque o planeador não a atravessa). Grau = `RoadGrade.of(Tier.of(nível))` da
   vila mais baixa das duas; paleta = `Palettes.forVillage` dessa vila; semente = a da estrada.
2. `common`: `LevelRoads` passa a aplicar `RoadDressing.placed(palette)` por troços (por chunk
   carregado), com as mesmas regras de hoje para o que pode ser destruído (`AIR` só limpa
   natural e plantas, `FILL` só enche buracos), e a cobrar pela `bill`.
3. As pontes (`Bridge`) são o pedido para um gerador de pontes (tabuleiro à cota das margens,
   pilares, guarda), que é outra estrutura.
