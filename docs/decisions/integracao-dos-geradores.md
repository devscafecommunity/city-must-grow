# Integração dos geradores na vila

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **proposta**; passos 1 (torre de vigia e armazém) e 2 (salão, paço e castelo) feitos, ver secção 6.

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
- ~~**Graus do salão.**~~ Fechada: salão no nível 1, paço no 4 (passo 2b), castelo no 6, a capital (passo 2c).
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

Por resolver (passo 2b, paço e castelo; os dois primeiros resolvidos no passo 2b):

- **A câmara é um id.** O jogo reconhece a câmara pelo `building` do lote (`TownHall.ID`), e a
  progressão pede `built.citymustgrow:town_hall`. Um `upgrades_to` para `manor` e `castle` troca o
  id do lote, e a vila deixava de ter câmara. É preciso escolher: subir de grau sem mudar de id
  (melhoria para o mesmo tipo, hoje proibida), ou ensinar ao `TownHall` e à progressão que paço e
  castelo também são a câmara.
- **Chão para crescer.** Um salão de 15 não chega a castelo (23 ou mais). Ver secção 3, ponto 5.
- **Nada foi visto em jogo.** Os GameTests põem o sino e as bancadas num salão gerado, mas uma vila
  a construir a sua câmara gerada ainda não foi vista.

### Passo 2b: paço (feito)

O que existe:

- **O paço é um edifício seu, e é a câmara.** `manor` (nível 4): `hall` de grau 2, 19 a 21 de
  largura e 15 a 17 de fundo, só gerado (sem templates). A câmara (`town_hall`) tem
  `upgrades_to: manor`, e o paço nunca é construído em terreno novo. Das duas saídas da secção
  anterior escolheu-se a segunda: o lote muda de id, e o jogo passa a saber que `town_hall`,
  `manor` e `castle` são todos a câmara (`VillageLevel.SEATS`, `isTownHall`). `TownHall.built`, o
  sino e as bancadas no fim da obra, a bandeira à porta, a adoção de casas, o armazenamento
  (`Storage`) e as métricas `built.citymustgrow:town_hall`/`buildings.citymustgrow:town_hall`
  contam qualquer grau; durante a obra do paço a vila continua a ter câmara, como continua a ter as
  camas de uma casa em obras. A câmara nunca é deitada abaixo para abrir a rua principal.
- **Porquê a segunda.** Subir de grau sem mudar de id pedia um campo de grau no lote (guardado),
  uma resposta "melhorar a câmara" nas necessidades e um caminho de melhoria só para ela. Com tipos
  próprios, o paço usa o caminho que as casas já usam (custa só a diferença, a necessidade só abre
  com uma câmara de pé, `debug grow why` mostra-o), e só o reconhecimento da câmara muda.
- **Quando.** Necessidade nova `seat` (pressão 6, a mais baixa): nível 4 e 3 dias de comida. A
  vila só faz o paço quando nada mais aperta.
- **Terreno para crescer (`Grounds`, `core.village`).** O lote da câmara é reservado à fundação
  com o lado do último grau a que a cadeia de `upgrades_to` chega (21 com o paço), ou só com o da
  câmara se o terreno não dá. A câmara fica ao meio e o resto fica reservado como terreno dela: até
  quatro plots (`plot/grounds/<id>`) à volta do lote, porque os lotes não se sobrepõem. Como todos
  os plots, afastam as outras obras e não contam como edifício. Se a obra da câmara for abandonada,
  o terreno volta a ser o plot inteiro.
- **Crescer no lugar.** Uma melhoria com terreno, ou de um edifício que tem a praça dentro (a
  câmara, onde está o sino), não procura lote à volta (`LotPlanner.enlarge` recusa a praça):
  `ConstructionService.inPlace` vira o edifício novo para o lado para onde o antigo estava virado,
  põe a porta (`ENTRANCE`) na linha da porta antiga e o lote antigo dentro do novo, e
  `LotPlanner.fitsGrown` só pede que o chão novo esteja a um caminho de distância dos outros lotes,
  seja natural e esteja à altura. No terreno da câmara um caminho que a vila lá fez fica debaixo do
  edifício; fora dele, não. O terreno que sobra volta a ficar à volta do lote novo. O
  `VillageDesigns.grown` já dava o salão crescido com a mesma semente, e o `HallGenerator` guarda
  a frente e o eixo da porta para a mesma semente: o paço sobe à volta do salão.

Preço (na mesma unidade das tabelas acima; o paço de 19 a 21 por 15 a 17, níveis 4 a 6):

| Edifício | Planícies, taiga, savana, neve | Deserto |
|---|---|---|
| Salão (para comparar) | 284 a 426 | 371 a 531 |
| Paço inteiro | 790 a 850 | 990 a 1075 |
| Paço, a melhoria (o salão volta ao stock) | 420 a 564 | 467 a 625 |

O paço é quase todo pedregulho (o rés-do-chão de pedra), por isso quase não muda com a paleta.
O máximo de um material (cerca de 1060 de pedregulho no deserto) cabe no armazenamento de uma vila
com câmara e um armazém (4096): o `ShippedContentTest` verifica-o.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---|---|---|
| O lote reserva desde o início o tamanho do último grau, e o edifício fica ao meio | Reserva o plot do último grau à fundação; o lote da câmara é o do salão, e o resto fica como terreno à volta | O lote é a planta (a obra, a orientação e as reparações leem o tamanho do lote); um salão desenhado num lote de castelo crescia o corpo com o lote e custava o dobro |
| Melhoria para o mesmo tipo | Tipos próprios, reconhecidos como câmara | Ver acima |

Por resolver:

- **Nada foi visto em jogo.** Os testes de `core` fazem crescer salões gerados em paços (doze
  sementes: frente e linha da porta mantidas, dentro do terreno, com a praça lá dentro); a vila a
  fazê-lo em jogo ainda não foi vista, nem o sino e as bancadas a voltarem para dentro do paço.
- **Câmaras sem obra conhecida não crescem.** Uma casa adotada como câmara (vilas geradas) ou uma
  câmara de antes desta versão não tem planta guardada nem terreno: a vila não a melhora (como já
  acontecia às casas que não construiu), e a resposta `seat` dá "sem espaço".
- **Câmaras sem terreno.** Uma câmara construída antes desta versão, ou num lugar onde só coube o
  plot do salão, só cresce se o chão à volta estiver livre.
- O plot antigo da câmara (do tamanho do template, 9) é mais pequeno do que o salão gerado (13 a
  15): numa vila que o reservou antes desta versão a câmara é planeada à parte e o plot fica. Não
  mexido aqui.

### Passo 2c: castelo (feito)

O que existe:

- **O castelo é a câmara da capital.** `castle` (nível 6): `hall` de grau 3, 25 a 27 de largura e
  23 a 24 de fundo (mais largo do que fundo, como o salão e o paço), só gerado. O paço tem
  `upgrades_to: castle`, e a necessidade `seat` responde com o castelo depois do paço. É o mesmo
  caminho do passo 2b: o castelo cresce no lugar, sobre o terreno que a câmara guardou desde a
  fundação, que passa a ter 27 de lado (o maior castelo). A porta da torre de menagem fica na linha
  da porta do salão e do paço, virada para o mesmo lado.
- **O pátio fica de fora.** O pátio é chão aberto dentro do lote; o sino e as bancadas só vão para
  o `Indoors`, que num castelo é a torre de menagem e a ala da porta, debaixo de telhado. Os testes
  verificam, para todos os tamanhos enviados, que esse interior tem pelo menos 12 lugares no
  rés-do-chão e telhado por cima de todos.
- **A torre de menagem alcança-se a pé, com os portões abertos.** A casa da guarda fecha a
  passagem com portões de cerca, e os aldeões não abrem portões: com eles fechados, nada de fora
  chega à torre de menagem (os testes verificam-no). `TownHall.openGates` abre os portões do
  rés-do-chão da câmara quando a obra acaba, e outra vez uma vez por arranque, como as bancadas.
  A inspeção e as reparações comparam só o bloco, por isso um portão aberto não conta como falta.
- **Preço e armazenamento.** O castelo é quase todo pedregulho. O teto por material
  (`maxPerMaterial`, secção 3, ponto 4) é o armazenamento de uma vila com câmara e um armazém
  (1024 + 1024 + 2048 = 4096 por bem): nenhum castelo enviado pede mais de um material do que
  isso, nem inteiro (até cerca de 3720 de pedregulho no deserto) nem, muito menos, como melhoria.

Preço (na mesma unidade das tabelas acima; o castelo de 25 a 27 por 23 a 24, nível 6):

| Edifício | Planícies, taiga, savana, neve | Deserto |
|---|---|---|
| Paço (para comparar) | 790 a 850 | 990 a 1075 |
| Castelo inteiro | 3250 a 3530 | 3480 a 3740 |
| Castelo, a melhoria do paço de 19 por 15 | 2480 a 2650 | cerca de 2500 |

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---|---|---|
| Os âncoras substituem a busca do sino | A busca fica, limitada ao interior | Como no passo 2a; no castelo é o limite que tira o sino do pátio |
| Portões na passagem da casa da guarda | Ficam no desenho e a vila abre-os no mundo | Mudar o desenho pedia nova versão do gerador e dos goldens; abrir no mundo chega e deixa o jogador fechá-los |

Por resolver:

- **Nada foi visto em jogo.** Um castelo a subir à volta de um paço, o sino a mudar-se para a
  torre de menagem e os aldeões a passar pelos portões abertos ainda não foram vistos.
- **O castelo custa oito a dez casas.** Uma capital deve tê-lo; se em jogo demorar demasiado a
  juntar o pedregulho, a necessidade `seat` (pressão 6) fica a poupar para ele sem travar o resto.
- **Um plot de 27 à fundação.** O terreno do castelo é reservado quando a vila ainda está
  no nível 1. Onde não cabe, a vila reserva só o do salão, e o castelo só cresce se o chão à volta
  estiver livre quando chegar a hora.
- Os portões que o jogador feche ficam fechados até ao próximo arranque do servidor.
