# Integração dos geradores na vila

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **proposta**; passo 1 (torre de vigia e armazém) e o salão de grau 1 do passo 2 feitos, ver secção 6.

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

- ~~**Igreja.** Não está na árvore nem responde a nenhuma necessidade. Precisa de nível e de
  necessidade (prosperidade? fé?) antes do passo 3.~~ Fechada no passo 3b: necessidade nova `faith`
  (pressão 9), capela no nível 3, igreja no 5, catedral no 6, os três no mesmo lote de 21 por 29.
  Ver secção 6, passo 3b.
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

### Passo 3b: igreja, capela → igreja → catedral (feito)

O que existe:

- **A igreja responde à fé.** Necessidade nova `faith` (pressão 9, entre a prosperidade e o
  comércio): existe com 10 habitantes e 3 dias de comida. A prosperidade não servia: é a necessidade
  que leva a vila ao nível seguinte, e as suas respostas (casas melhoradas, poço) vêm à frente de
  quem lá estiver depois delas, por isso uma capela no fim da escada nunca saía, e no princípio
  passava à frente de todas as melhorias de casas. Com necessidade própria, a capela fica com o que
  sobra: custa mais do que tudo o que uma vila do nível 3 faz, e o custo tira-lhe os 9 pontos
  (`GrowthNeeds.MOST_COST_PENALTY`), por isso só começa quando nada mais pressiona ou nada mais
  cabe. Nenhum nível a pede: é um edifício que a vila ganha, não uma porta para subir.
- **Três edifícios numa cadeia.** `chapel` (nível 3) → `church` (nível 5) → `cathedral` (nível 6),
  por `upgrades_to`, como `house` → `improved_house` → `two_storey_house`: o gerador `church` com
  `floors` 1, 2 e 3. A escada da `faith` é capela (enquanto a vila não tem nenhuma das três), igreja
  (com 30 habitantes) e catedral (com 50); a igreja e a catedral só abrem com uma capela ou uma
  igreja de pé, que é melhorada. São ids separados porque nada mais no jogo depende do id da igreja
  (ao contrário da câmara, ver passo 2b). Os três são abrigo.
- **O lote é o da catedral desde a capela.** Os três pedem 21 por 29, o menor lote de uma catedral
  (o gerador deixa-a com 21 de vão e 29 de comprido). A capela fica ao meio do lote, um caminho
  até à porta, o resto é chão (a secção 3, ponto 5). A melhoria é a mesma receita crescida no mesmo
  lote, da mesma semente: a porta fica no mesmo topo nos três graus. O chão a mais não custa nada:
  uma capela de 23 por 33 custa o mesmo que uma de 21 por 29, mais 2 unidades.
- **Templates de recurso.** A capela usa o templo da savana 2 (7 por 9, o único templo vanilla que
  cabe no limite de 9 dos edifícios novos); a igreja e a catedral os templos das planícies 3 e do
  deserto 1 (cabem no limite de 13 das melhorias). Só servem se o gerador não der nada, o que não
  acontece em nenhuma paleta nem semente vista.

Preço (sem estilo de vila; cada grau na paleta do seu nível, 8 sementes por paisagem):

| Edifício | Planícies, taiga, savana, neve | Deserto |
|---|---|---|
| Capela (nova) | 720 a 830 | 1320 a 1470 |
| Igreja (melhorar a capela) | paga 1420 a 1590 (inteira: 2150 a 2360) | paga 2140 a 2350 (inteira: 3500 a 3710) |
| Catedral (melhorar a igreja) | paga 870 a 910 (inteira: 2890 a 3150) | paga 390 a 450 (inteira: 3890 a 4160) |

Na melhoria a vila só paga o que o grau novo tem a mais (`ConstructionService.upgradeCost`): a
pedra da capela entra na igreja. O teto por material da secção 3, ponto 4, fica testado no
`ShippedContentTest` sem código novo: nenhum passo pede mais de um material (no máximo 2343 de
pedregulho, a igreja no deserto) do que cabe no stock de uma vila com a câmara e um armazém (4096),
que todas as vilas do nível 3 já têm.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---|---|---|
| Teto por material (`maxPerMaterial`) no `Brief` | Lote fixo e limite testado | O `Brief` conta blocos e não unidades de material, e o `VillageDesigns` é partilhado com a câmara (passo 2b, em paralelo). Com um só tamanho o preço já não varia com o lote; basta testar que cada passo cabe no stock |
| Sino útil | Os sinos da capela e das torres ficam decorativos | Um sino é um ponto de encontro vanilla, mas a vila já tem o seu na câmara. O da igreja não funda outra vila (só funda um sino a mais de 96 blocos de um centro, `SettlementDetector.MIN_SPACING`, e a igreja está na terra da vila), mas também não serve para nada sem código novo |

Por resolver:

- **Uma vila sem um terreno de 21 por 29 nunca tem capela.** Não há tamanho mais pequeno de
  propósito (com um, o `smallest` dava uma capela que depois não tinha chão para crescer, e a
  igreja ficava presa). O planeador pede chão com 2 blocos de desnível no máximo: numa encosta pode
  não haver. Se for um problema em jogo, a capela pode pedir o lote da igreja paroquial (15 por 25)
  e a catedral crescer para o lado, com o `join`.
- **A capela gerada é cara para o nível 3**: duas câmaras, e no deserto quase quatro, quase tudo
  pedra. Fica para depois de a ver em jogo; a pressão baixa já a deixa para o fim.
- **Nada foi visto em jogo.** Não há GameTest novo: o `shippedTemplatesAreBuildableAtAFairPrice`
  já verifica os templates de recurso e os tamanhos gerados dos três, e a melhoria no mesmo lote
  está testada em `core` (`VillageDesignsTest`), mas uma vila a construir a capela e a melhorá-la
  ainda não foi vista.
