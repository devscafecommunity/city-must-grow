# Integração dos geradores na vila

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **proposta**; passo 1 (torre de vigia e armazém), o salão de grau 1 do passo 2 e o passo 5 (estradas e pontes) feitos, ver secção 6.

## 1. Contexto

O gerador de estruturas (`core.structure`) já desenha, além da casa, a torre de vigia, o armazém,
o quartel (`garrison`), a igreja (capela → igreja paroquial → catedral), o salão (salão → paço →
castelo), a torre e o portão do muro (`wall_tower`, `gatehouse`), a ponte e o vestir das estradas
(`RoadDresser`). Tudo testado em `core` e visto em renders, nada visto em jogo.

A vila só usa o gerador nas casas. O caminho existe e é genérico: um edifício do data pack com
`generated` passa a ser desenhado pelo gerador (`VillageDesigns`): semente da vila, paleta pela
paisagem e pelo nível, melhoria como a mesma receita crescida, templates vanilla como recurso. Os
outros edifícios continuam em templates, e alguns mal: a `watchtower` usa o chafariz das planícies.

## 2. Decisão

Os geradores entram em três famílias, porque entram no mundo de três maneiras:

| Família | Geradores | Entrada no mundo |
|---|---|---|
| A. Edifício num lote | `watchtower`, `storehouse`, `hall`, `garrison`, `church` | `generated` no data pack, como as casas |
| B. Peça do muro | `wall_tower`, `gatehouse` | `Walls`/`WallPlan` põem-nas no eixo do anel ([muralha-torres-portoes.md §3](muralha-torres-portoes.md)) |
| C. Rede | `RoadDresser`, `bridge` | `LevelRoads`/`LevelStreets` e `RoadPlanner` ([road-dressing.md §6](road-dressing.md), [bridge-generator.md §4](bridge-generator.md)) |

Cada passo é um PR próprio, por esta ordem:

1. Torre de vigia e armazém (família A, a mais simples).
2. Salão de grau 1, depois paço e castelo.
3. Quartel e igreja.
4. Torres e portões no muro.
5. Estradas, depois pontes.

## 3. Família A: o que falta ao caminho das casas

1. **Largura e fundo separados.** O `generated` só tinha `min_size`/`max_size` para os dois lados.
   O armazém é comprido (vão de 9 a 15, comprimento de 11 a 21) e o quartel tem fundo mínimo: com
   os dois lados no mesmo intervalo, muitas das tentativas do `Structures.design` saem inviáveis. O
   `Brief` já os separa. Passa a haver `min_width`/`max_width`/`min_depth`/`max_depth`, cada um a
   valer `min_size`/`max_size` quando falta.
2. **O grau é o `floors`.** O salão, a igreja e a torre já leem o grau nos andares da receita: o
   salão que vira paço e castelo é uma cadeia de `upgrades_to` com `floors` 1, 2, 3. Não é preciso
   campo novo.
3. **Os âncoras substituem as buscas no mundo.** Hoje o jogo procura onde pôr cada coisa:
   - o sino e as bancadas vão para o canto mais arrumado do salão (`TownHall`, até 8 de altura);
   - o baú vai para o canto mais arrumado do armazém (`ChestHome`, até 3 de altura);
   - o posto do arqueiro vai para o bloco mais alto da torre (`DefenseScan.post`, pelo heightmap).

   Num edifício do gerador isto falha: o armazém tem fardos e barris encostados às paredes todas,
   a torre de vigia tem um telhado por cima do miradouro, o castelo tem um pátio e uma torre de
   menagem mais alta do que 8. O gerador sabe onde fica cada coisa (`Anchor`): `STORAGE` (barris do
   armazém), `LOOKOUT` (miradouro), `MUSTER` (reunião dos guardas), `ENTRANCE` (porta). O jogo
   passa a ler os âncoras da obra acabada (receita e rotação em `WorksSavedData`) e só procura no
   mundo para os edifícios de template.
4. **Custo.** Cada tipo gerado entra no `ShippedContentTest` com um intervalo de preço, como as
   casas. O teto por material (`maxPerMaterial`) fica para quando entrarem os edifícios grandes
   (castelo, catedral), com o armazenamento da vila como limite.
5. **Crescer de grau precisa de chão.** A melhoria cresce +2/+4 por lado; um salão de 11 não chega
   a castelo (23 ou mais). Para as sedes (salão e igreja), o lote reserva desde o início o tamanho
   do último grau, e o edifício fica ao meio (a igreja já faz isso: "a chapel can stand where a
   cathedral will"). Fica para o passo 2.

## 4. Famílias B e C

Os desenhos já estão escritos nas decisões de cada gerador e não mudam aqui. A rotação não é
problema: o `Orientation` já roda plantas no lote, e as peças do muro e as pontes recebem a rotação
do eixo em vez de a escolher pela praça.

## 5. Questões em aberto

- **Igreja.** Não está na árvore nem responde a nenhuma necessidade. Precisa de nível e de
  necessidade (prosperidade? fé?) antes do passo 3.
- **Graus do salão.** Proposta: salão no nível 1, paço no 4, castelo no 6 (capital).
- **Torre de arqueiro.** Pode passar a ser uma `watchtower` com mais andares e o posto no
  `LOOKOUT`, em vez do template próprio.

## 6. Estado da implementação

### Passo 1: torre de vigia e armazém (feito)

O que existe:

- **Largura e fundo à parte.** `BuildingType.Generated` guarda `minWidth`/`maxWidth`/`minDepth`/
  `maxDepth`; no data pack, `min_width`/`max_width`/`min_depth`/`max_depth` valem mais do que
  `min_size`/`max_size`, que continuam a valer para os dois lados. As casas não mudam.
- **A torre de vigia é do gerador.** `watchtower` (nível 3, na borda): `watchtower` de 1 andar, 7 a 8
  de lado. Deixa de ser o chafariz das planícies; os templates ficam como recurso.
- **O armazém é do gerador.** `storehouse` (nível 2): `storehouse` de 1 andar, 9 a 11 de largura e
  11 a 13 de fundo.
- **O baú vai para um barril.** `GeneratedPlaces` (`core.app`) põe os âncoras de uma obra acabada
  no mundo (lote, receita e rotação de `WorksSavedData`); `Structures.anchors` lembra-os como as
  plantas. Num armazém gerado o baú da vila fica no lugar do barril marcado `STORAGE` mais perto da
  porta que não tem lanterna em cima. Há armazéns cujo único barril é o da lanterna (9 por 13,
  semente 5): aí o baú fica no canto mais arrumado do piso da porta, e nunca em cima dos fardos,
  onde a busca antiga (até 3 de altura) o punha. Num armazém de template, continua o canto mais
  arrumado.

Preço (sem estilo de vila, em unidades de `material_cost`):

| Edifício | Planícies, taiga, savana, neve | Deserto |
|---|---|---|
| Casa (para comparar) | 75 a 190 | 95 a 280 |
| Torre de vigia | 350 a 380 | 370 a 380 |
| Armazém | 280 a 460 | 410 a 620 |

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---|---|---|
| Os âncoras substituem as buscas no mundo | Só o baú do armazém | O `LOOKOUT` da torre de vigia não tem quem o use: a vigia avisa pela distância à torre, e o miradouro mais alto afastava-a dos hostis no chão. Os postos de arqueiro são da torre de arqueiro, que continua em template |
| Teto por material | Não feito | Nada deste passo passa de 620; fica para o salão e a igreja |

Por resolver:

- **Nada disto foi visto em jogo.** Os GameTests põem o armazém e o baú, mas a vila a construir uma
  torre de vigia gerada na borda, numa encosta, ainda não foi vista.
- Uma torre de vigia custa duas a quatro casas e um armazém também. Num deserto, o armazém pode
  chegar a 620 de pedregulho.
- O barril que o baú substitui foi pago e não volta ao stock.

### Passo 2a: salão de grau 1 (feito)

O que existe:

- **A câmara é do gerador.** `town_hall` (nível 1, a que trava o resto): `hall` de grau 1, 13 a 15
  de largura e 11 a 13 de fundo, sem camas. A porta fica a meio de um lado comprido. Os templates
  (templo das planícies, bibliotecas) ficam como recurso.
- **O que vai para dentro fica dentro.** `Indoors` (`core.structure`) é o ar que o edifício fecha a
  partir da porta, andares de cima incluídos; o caminho, os postes, os arbustos e o chão por baixo
  dos beirais ficam de fora. `Structures.indoors` lembra-o com a receita e
  `GeneratedPlaces.indoors` põe-no no mundo. Numa câmara gerada, o sino, as três bancadas
  (atril, mesa de cartografia, suporte de poções) e o baú que segue o sino só vão para sítios
  desse interior. O sino que ficou fora (de antes) conta como desarrumado e entra. Numa câmara de
  template, ou numa casa que a vila adotou como câmara, continua a busca no lote.

Preço do salão, nos níveis 1 a 6, na mesma unidade da tabela do passo 1: 284 a 426 fora do
deserto, 371 a 531 no deserto. É mais do que uma torre de vigia, como deve ser o primeiro edifício
da vila, que poupa para ele.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---|---|---|
| Os âncoras substituem a busca do sino | A busca fica, limitada ao interior | O sino e as bancadas não têm lugar marcado no salão; o canto mais arrumado continua a ser a regra, só não pode ser lá fora. Num salão de grau 1 a busca antiga já acertava em todas as receitas vistas (360 simuladas e duas em GameTest): o limite é para o castelo, cujo pátio é chão aberto dentro do lote |

Por resolver (passo 2b, paço e castelo):

- **A câmara é um id.** O jogo reconhece a câmara pelo `building` do lote (`TownHall.ID`), e a
  progressão pede `built.citymustgrow:town_hall`. Um `upgrades_to` para `manor` e `castle` troca o
  id do lote, e a vila deixava de ter câmara. É preciso escolher: subir de grau sem mudar de id
  (melhoria para o mesmo tipo, hoje proibida), ou ensinar ao `TownHall` e à progressão que paço e
  castelo também são a câmara.
- **Chão para crescer.** Um salão de 15 não chega a castelo (23 ou mais). Ver secção 3, ponto 5.
- **Nada foi visto em jogo.** Os GameTests põem o sino e as bancadas num salão gerado, mas uma vila
  a construir a sua câmara gerada ainda não foi vista.

### Passo 5a: estradas e ruas (feito)

O que existe:

- **O adaptador.** `RoadDressings` (`core.app`) junta a rede e o gerador sem que um veja o outro: as
  colunas da `Road` e o `RoadGround` viram `RoadColumn` (`OPEN`/`ROUGH` → terra, `WATER` → água,
  `UNKNOWN` e `LAVA` → por levantar), o grau é `RoadGrade.of(Tier.of(nível))`, a paleta é a das casas
  (`Palettes.forVillage`) e a largura da faixa é 3, a de antes. O que o `RoadDresser` desenha volta
  como `Work`: bloco a bloco, em coordenadas do mundo, com o item que custa (nenhum para o caminho de
  terra batida, o ar e a terra de aterro).
- **As estradas entre vilas são vestidas.** O `NetworkRuntime` veste cada estrada pela vila mais
  pobre das duas (nível e paisagem dela): trilho entre aldeias, calçada entre vilas, avenida entre
  cidades. Volta a vestir quando a estrada é replaneada, quando essa vila sobe de nível, e de minuto
  a minuto enquanto houver colunas por levantar. Põe-na dois chunks de cada vez onde há um jogador
  perto (como antes), cada bloco pago da vila mais pobre e depois da outra. Os lotes de todas as
  vilas ficam de fora.
- **O chão de uma estrada.** `LevelRoads.survey` lê o topo de cada coluna por baixo dos troncos,
  folhas, plantas e neve. Terra natural é terra; o que alguém construiu fica por levantar (a estrada
  tem ali um buraco, como sempre teve). A cota de cada coluna fica lembrada enquanto o servidor
  corre, e uma laje da estrada conta como o bloco de baixo: uma estrada vestida outra vez fica onde
  estava, em vez de subir meio bloco de cada vez.
- **A rua principal é vestida.** `Streets.planned` dá, além das colunas, as linhas centrais de cada
  ramo (do portão até à praça, cada uma parando onde encontra outra). O `LevelStreets` veste-as no
  grau do nível da vila: uma vila (nível 3 e 4) tem calçada entre lancis com candeeiros de madeira,
  uma cidade (5 e 6) avenida com valetas e candeeiros de pedra. Fora dos lotes (os talhões também),
  do muro e da praça. O cartógrafo põe-na coluna a coluna: a terra, os blocos pagos do stock (parando
  no primeiro que não pode pagar), o ar por cima. Uma rua de antes (gravilha, pedregulho) pode ceder
  à de agora; o resto, só o que ninguém construiu (`LevelRoadWorks`, as regras do construtor).
- **A rua continua a ser um caminho.** O `StreetsSavedData` lembra a faixa e os lancis; o que conta
  como pavimento passa a ser o que a faixa e os lancis são em qualquer paleta, mais a gravilha e o
  pedregulho de antes. A laje de uma rua lembrada conta como o bloco de baixo para os caminhos, para
  a rua replaneada ficar à mesma cota.
- **A água fica como estava.** Os troços de água (`Dressed.water`) são reportados e continuam a ter o
  estrado de tábuas pago em troncos, até às pontes (passo 5b).

Preço (por 16 blocos de estrada, com lancis e candeeiros, na unidade de `material_cost`):

| Grau | Fora do deserto | Deserto |
|---|---|---|
| Trilho (aldeia) | 0 | 0 |
| Calçada (vila) | 99 | 99 |
| Avenida (cidade) | 136 | 136 |

Uma calçada custa uma casa a cada 16 blocos; uma rua principal de 100 colunas, umas seis casas.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---|---|---|
| A rua troca o caminho por gravilha e depois por pedra | Calçada na vila, avenida na cidade | A gravilha não tem preço nem grau no gerador; o grau segue o escalão da paleta, como as casas |
| Pagar pela `bill` | Bloco a bloco, com substitutos | Uma laje, um degrau, um muro ou uma vedação pagam-se também com o bloco inteiro de que se cortam (`RoadDressings.standIns`): uma vila raramente guarda lajes |
| Pôr por troços (por chunk carregado) | Dois chunks por segundo, onde há jogador | Como o estrado de antes; o vestir de uma estrada de 300 blocos faz-se uma vez e fica em memória |

Por resolver:

- **Nada disto foi visto em jogo.** O GameTest da rua (`a_town_paves_its_main_street_and_a_city_cobbles_it`)
  põe a calçada e a avenida numa arena plana; uma estrada vestida entre duas vilas, numa encosta,
  ainda não foi vista.
- **A estrada entre vilas não se lembra do que pôs.** Uma calçada que passa a avenida só troca o que
  é natural (e o caminho de terra); o pedregulho e os lancis de pedra ficam, porque podiam ser de um
  jogador. A rua principal lembra-se (`StreetsSavedData`) e troca.
- ~~**As cotas lembradas perdem-se ao reiniciar.**~~ Resolvido no passo 5b: o chão de cada estrada
  fica guardado (`RoadSurveySavedData`).
- **Os candeeiros e os lancis antigos não saem.** Quando o grau muda, um candeeiro de madeira que não
  calha no sítio do novo fica onde estava.
- **Cruzamentos e placas** (R5.8): cada estrada é vestida sozinha; nos ramos da rua, a faixa de um
  ramo ganha ao lancil de outro onde se juntam.

### Passo 5b: pontes (feito)

O que existe:

- **Onde a estrada encontra água, uma ponte.** `RoadBridges` (`core.app`) pega em cada troço de água
  que o `RoadDresser` reportou e mede o rio a direito, a partir da coluna do meio do troço, ao longo
  do eixo de que a estrada está mais perto (onde a estrada vai em diagonal certa, o lado mais estreito
  do rio). Só há ponte se o rio não for mais largo do que o planeador atravessa
  (`RoadPlanner.Settings.maxBridge`, 8) e as duas margens forem terra levantada.
- **O grau é o da vila.** Madeira → cavaletes (grau 1), pedra → arcos (grau 2), tijolo → monumental
  (grau 3), na paleta da vila mais pobre. Um grau que não vence o rio desce ao de baixo: com rios de 8
  no máximo, a ponte monumental (vão mínimo 27) nunca cabe, e uma cidade faz arcos de pedra de tijolo.
  Largura 5 (faixa de 3 entre guardas), 7 na monumental.
- **O vão é o rio mais os encontros.** Tenta-se a receita mais curta cujo rio, entre os dois encontros
  lidos da planta (as colunas de `GROUND` da margem oeste e a parede do encontro), é o rio a direito.
  Onde nenhuma planta do grau acerta (os arcos de pedra vêm em poucos tamanhos), aceita-se um rio da
  planta até duas colunas mais largo, com o excesso sobre as margens.
- **Virada para a estrada, assente na água.** A planta corre ao longo de x; numa estrada norte-sul é
  transposta (`Grid.transposed`, com as orientações). O `y = 0` da planta fica dois blocos abaixo da
  superfície da água, como diz a convenção, e a fila do meio fica na coluna da estrada.
- **Fundações até ao leito.** Os pés dos pilares e postes (`y = 0`, construídos) continuam para baixo,
  do mesmo bloco, até ao leito real (`LevelRoads.bed`: o heightmap `OCEAN_FLOOR`), 24 blocos no
  máximo. Num leito mais alto do que o da planta, os pés substituem o leito (que é natural).
- **Terra por baixo das rampas.** O `GROUND` da planta é aterro (terra onde há ar, água ou plantas),
  a qualquer altura, como o das estradas; o construtor das estradas (`LevelRoadWorks`) já o fazia, não
  foi preciso mudar o das casas.
- **A estrada dá lugar à ponte.** O que a estrada vestida punha debaixo da planta da ponte sai; a ponte
  entra nas obras da estrada, posta e paga como ela (bloco a bloco, vila mais pobre primeiro). O troço
  de água com ponte deixa de levar estrado de tábuas; os que não têm ponte (rio largo, margem por
  levantar, um lote no caminho) continuam com ele.
- **O chão de uma estrada fica guardado.** `RoadSurveySavedData` guarda, por estrada, o chão de cada
  coluna como foi levantado a primeira vez. Depois de a ponte estar de pé, o tabuleiro e os pilares não
  são água para ninguém; a estrada é vestida outra vez sobre o rio que lá estava, e a ponte volta a ser a
  mesma.

Preço (unidades de `material_cost`, rios de 1 a 8, fundações de um bloco incluídas):

| Ponte | Fora do deserto | Deserto |
|---|---|---|
| Cavaletes (aldeia) | 113 a 270 | 153 a 270 |
| Arcos de pedra (vila, cidade) | 189 a 368 | 189 a 368 |

Uma ponte custa uma a duas casas; a de pedra mais comprida, tanto como uma torre de vigia.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---|---|---|
| Ponte monumental na cidade | Arcos de pedra | O vão mínimo da monumental é 27 e o planeador não atravessa mais de 8 colunas de água; só caberia com um `maxBridge` muito maior |
| O vão é o rio mais os encontros | Até duas colunas mais | Os arcos de pedra não vencem todos os rios exatamente (um rio de 7, com a semente que calha); antes uma ponte um pouco mais comprida do que ponte nenhuma |
| O construtor prolonga as fundações | O adaptador prolonga-as | As obras da estrada são blocos soltos no mundo, não um `Blueprint`; as fundações entram como obras do mesmo bloco por baixo de cada pé |

Por resolver:

- **Nada disto foi visto em jogo.** Não há GameTest de ponte (a arena de testes não tem leito abaixo do
  seu chão, e um GameTest novo baralha a grelha, R0.18); está tudo em testes de `core` e no
  `ShippedContentTest`.
- **A margem não se mede.** A rampa da estrada e o patamar da ponte encontram-se se a margem estiver um
  bloco acima da água, como é costume; numa margem mais alta a estrada desce ao patamar com a sua rampa
  de meio bloco, numa mais baixa o aterro da ponte (até `y = 3`) faz o resto.
- **Uma fundação por pagar pode perder-se.** Se a ponte for vestida outra vez depois de o tabuleiro
  estar posto e antes de a fundação estar paga, o leito lê-se no tabuleiro e a fundação já não é pedida.
- **Estradas em diagonal.** A ponte corre a direito pelo eixo mais perto; a estrada encontra-a de viés
  nas pontas.
- **Pontes nos caminhos da vila.** Os estrados de tábuas dos caminhos (`LevelCartography`) e a rua
  principal (que nunca atravessa água) ficam como estavam.

