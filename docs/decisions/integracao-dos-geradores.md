# Integração dos geradores na vila

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **feito**: passos 1 a 5 (torre de vigia e armazém; salão, paço e castelo; quartel e igreja;
torres e portões no muro; estradas e pontes), ver secção 6. Nada visto em jogo para além dos GameTests.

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

### Passo 3a: quartel (feito)

O que existe:

- **O quartel é do gerador.** `garrison` (nível 5, a cidade): `garrison` de 1 andar e 4 beliches,
  12 a 13 de largura e 13 a 15 de fundo, no centro (o defeito). Responde à `security`, um por vila
  (`buildings.citymustgrow:garrison < 1`), depois da torre de arqueiro. Não é abrigo: os aldeões
  escondem-se nas casas, não no pátio dos guardas. Como recurso, o template da torre de arqueiro
  (`citymustgrow:archer_tower`), que já passa o GameTest dos templates: um quartel que o gerador
  não desenha fica uma torre de guarda.
- **Os guardas dormem no quartel.** `Situation.bunks` são os beliches (`BED`) dos quartéis
  acabados, postos no mundo por `GeneratedPlaces` a partir de `WorksSavedData`
  (`DefenseScan.garrisons`). De noite, os guardas que folgam (os que passam das três rondas, um sim
  um não, à vez) vão cada um para um beliche, por ordem; sem quartel gerado, descansam no abrigo
  mais perto do ponto de reunião, como antes.
- **O miradouro é um posto.** O `LOOKOUT` da torre do quartel junta-se aos postos de arqueiro (o
  topo das torres de arqueiro, o adarve da muralha). Num quartel de 11 de largura a torre não tem
  escada nem `LOOKOUT` (0 em 288 receitas); de 12 tem em 9 de cada 10, de 13 em todas: por isso o
  mínimo é 12.

Preço (sem estilo de vila, na mesma unidade da tabela do passo 1):

| Edifício | Planícies, taiga, savana, neve | Deserto |
|---|---|---|
| Quartel | 390 a 495 | 428 a 575 |

É o preço de um salão grande ou de um armazém, com o muro do pátio e a torre por cima. Os 4
beliches não mudam o preço: de 2 a 4 o quartel sai igual.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---|---|---|
| Nível 4, como a torre de arqueiro | Nível 5 | No nível 4 a vila poupa para a torre de arqueiro e fecha a muralha, que o nível 5 pede; um quartel de 400 a 575 ao mesmo tempo atrasava-a. No 5 a vila já tem os 4 guardas que o nível 4 pede e quer chegar a 8 |
| `MUSTER` como ponto de reunião dos guardas | Fica marcado, não é usado | O ponto de reunião (`Situation.rally`) é onde a reserva fica com os aldeões, o centro da trela e das rondas: tem de estar à porta da câmara, no coração da vila. A reunião do esquadrão (`Squad`) faz-se sobre a ameaça mais perto da vila, não num sítio fixo. Pôr qualquer das duas no pátio do quartel afastava os guardas de quem defendem |
| Beliches para os guardas | Para os que folgam de noite | Os guardas são atores, não aldeões: não dormem, vão até ao sítio. O beliche é o sítio |

Por resolver:

- **As camas são da vila.** Os beliches são camas: os aldeões podem reclamá-las como casa, e a vila
  conta-as nos lares. Um guarda que vai para um beliche ocupado fica ao pé dele.
- **`MUSTER` sem uso.** Pode servir para os guardas de folga de dia (hoje vivem a vida vanilla) ou
  como ponto de partida do esquadrão quando o quartel está perto da ameaça.
- **Um quartel só.** A resposta pede um por vila; uma capital com mais guardas do que beliches
  pode pedir outro (`garrison * 4 < guards`), quando se vir quantos folgam de noite.
- **Nada foi visto em jogo.** Não há GameTest: nem a vila a construir o quartel, nem um guarda a
  ir para o beliche, nem um arqueiro a subir à torre.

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

### Passo 4: torres e portões no muro (feito)

O que existe:

- **O muro de pedra tem torres e portões.** `WallPieces` (`core.app`) escolhe, sobre o anel do muro
  (`Walls.outline`, pela ordem em que corre) e o que se encontrou em cada coluna, onde ficam as
  peças (`WallPiece`): um `gatehouse` sobre cada abertura de até `GATE_WIDTH` (linhas cardeais e
  caminhos), a passagem centrada na abertura; uma `wall_tower` em cada canto, no fim do troço reto
  com a ponta encostada à volta; e mais torres ao longo do muro, a cada `SPACING` = 24 colunas no
  mínimo (3 × `WallPosts.SPACING`), nunca a menos de `GATE_CLEARANCE` = 8 colunas de muro de um
  portão nem a menos de `APART` = 12 de outra torre. A mesma vila tem sempre as mesmas peças
  (semente da vila, ordem do anel).
- **Onde cabe.** Só onde o anel corre a direito por toda a peça, nada mais do anel nem nenhum lote
  fica debaixo dela, o chão está a ±2 (`LEVEL`) do `floor` da coluna do eixo (o construtor nivela
  o resto, como numa casa), e o muro de cada lado tem o topo a ±1 do adarve da peça
  (`floor + RAMPART`). Senão a posição salta-se.
- **Rodadas para o anel.** As plantas são desenhadas com o muro a correr norte–sul; a peça roda em
  quartos de volta (`Orientation`) para pôr a vila do lado da porta ao pé. Os dois lados são
  ímpares, por isso o meio fica no meio; um teste verifica que a coluna do muro de cada receita cai
  nas colunas do anel nas quatro rotações e que a passagem do portão fica `CLEAR`.
- **Pela pedra do muro, não pelo nível.** Só o muro de blocos inteiros as tem: a paliçada fica com
  as estacas. A paleta é a da paisagem no *tier* do estilo do muro (`Palettes.forVillage(paisagem,
  tier)`): pedregulho → pedra, tijolo de pedra → tijolo. Numa vila (`STONE`), torre 7×7 de 1 andar
  e portão 7×15; numa cidade (`BRICK`), torre 9×9 de 2 andares e portão 9×19, ou os de vila onde
  esses não cabem.
- **O cartógrafo constrói-as.** Depois do muro, não antes: com as colunas e as escadas todas
  postas, o cartógrafo vai ao pé da peça mais próxima que a vila pode pagar, paga a conta inteira
  (`material_cost`, como uma casa), desfaz as colunas e degraus do muro que estavam no chão dela
  (o material volta ao stock) e levanta-a pela ordem do construtor (`BuildOrder`), uns blocos de
  cada vez (`PIECE_BLOCKS` = 4) ao pé dela. Uma peça começada acaba-se antes de outra começar, e
  mesmo sem pedregulho para o muro. As colunas do anel debaixo de uma peça começada são dela
  (`WallPlan.Ground.TOWER`): o plano não as constrói e os troços acabam contra ela.
- **Lembradas e desfeitas.** As peças começadas ficam em `WallsSavedData` (receita, meio,
  rotação, `floor`). Uma peça que o anel já não atravessa da mesma maneira (a vila cresceu), ou de
  outra pedra (o muro subiu de estilo), é desfeita: o que ainda está como foi posto sai, de cima
  para baixo, e o material volta ao stock; as colunas voltam a ser do muro. Quando o anel é
  redesenhado, as peças são revistas e o que lhes faltar é reposto.
- **O muro só está fechado** quando nenhuma peça começada está por acabar (as colunas dela já
  saíram). A passagem de um portão construído conta como caminho que cruza o anel.
- **Debug.** `debug village wall` levanta também as torres e os portões, e `wall remove` desfá-los;
  `wall plan` diz quantas torres e portões tem e quantos estão de pé.

Preço (sem estilo de vila, em unidades de `material_cost`, as peças que o cartógrafo desenha num
anel de 400 colunas):

| Peça | Vila (pedregulho) | Vila, deserto | Cidade (tijolo) | Cidade, deserto |
|---|---|---|---|---|
| Torre (para comparar: torre de vigia 350 a 380) | 181 a 239 | 265 | 181 a 464 | 265 a 541 |
| Portão | 490 a 647 | 729 | 759 a 980 | 1157 |

Onde difere do desenho, e porquê:

| Desenho ([muralha-torres-portoes.md §3](muralha-torres-portoes.md)) | Implementado | Porquê |
|---|---|---|
| Torres também num canto, rodadas para o troço mais longo | No fim do troço reto, encostadas à volta | O gerador só desenha o muro reto; assim nenhum troço entra pela face da torre e não há porta a mais |
| A paliçada tem a torre de madeira | A paliçada não tem peças | Uma torre de 4 de altura com tocos de troncos ao lado de uma cerca de 1 não fecha nada; e a torre teria de ser desfeita logo que o muro passa a pedra |
| Nivelar o lote ao `floor` do eixo | Aceita chão a ±2 e deixa o resto ao construtor | O construtor já enche buracos até 2 (`BuildOrder.FILL_DEPTH`) e limpa o chão natural; mais do que isso é saltar o lugar |
| Sem escadas do muro perto de uma torre; portas do adarve como cabeças de escada em `WallPosts` | As escadas ficam; só se afastam das peças começadas | Os arqueiros sobem pelas escadas (testado em jogo); subir pela escada em caracol de uma torre não foi visto. Uma torre por começar pode ver desfeitos os degraus que lhe ficam no chão |
| Postos no passadiço do portão e no último andar das torres | Não feito | Pela mesma razão: só as escadas do muro levam a postos |

Por resolver:

- **Nada foi visto em jogo.** Os testes do `core` põem as peças num anel quadrado e o GameTest do
  `debug village wall` foi ajustado para elas, mas uma vila a levantar uma torre ou um portão
  numa encosta ainda não foi vista. Um anel pequeno (uma vila de uma câmara) tem troços curtos e
  muitas vezes nenhuma peça cabe.
- **Postos e escadas pelas torres** (secção 3.6 e 3.7 da nota da muralha).
- **Preço.** Um portão de cidade no deserto custa 1157, umas seis casas; pago de uma vez, pode
  fazer a vila esperar muito. Pagar por partes, como uma casa, fica para quando for visto em jogo.
- O anel pode virar de modo (portões nos eixos ↔ portões nos caminhos) se a contagem de caminhos
  mudar; a passagem de um portão construído fora dos eixos conta como caminho para o evitar.

### Acabamentos dos geradores integrados (feito, `feat/polir-geradores`)

Revisão do que os passos 4 e 5 ligaram, com o que se corrigiu:

- **Desfazer uma peça do muro não deixa cova nem itens no chão.** A planta de uma torre ou de um
  portão inclui a camada do chão (`floor - 1`); ao desfazê-la essa camada saía e ficava uma cova,
  e as colunas do anel dentro dela não voltavam a ser muradas (num mundo plano de teste; num mundo
  real o muro descia um bloco). Agora o chão volta a ser terra. O que está pendurado (portas,
  candeeiros) sai primeiro e sem avisar os vizinhos, por isso nada salta como item.
- **Uma peça desfeita a meio devolve tudo o que a vila pagou.** A peça é paga inteira ao começar;
  se o anel mudar ou o muro subir de estilo antes de ela estar acabada, voltam ao stock os blocos
  postos *e* os que nunca chegaram a ser postos (antes só os postos). Como antes, o que volta são
  os blocos da planta, não as matérias-primas com que foi paga.
- **Uma peça sob chunks por carregar não é esquecida.** Fica como começada (as suas colunas
  continuam dela) e é desfeita quando o anel voltar a ser desenhado com o mundo carregado.
- **Uma coluna da rua a que ninguém chega é deixada para depois** (`giveUp`), como as do muro e das
  pontes; antes o cartógrafo voltava sempre à mesma e nunca chegava ao muro.
- **Neve e água não são obra.** Uma obra de "limpar o ar" de uma estrada ou rua ignora camadas de
  neve e água: voltavam sempre, e a obra (grátis) nunca acabava.
- **Guardas e parapeitos das pontes ligam-se** ao que têm ao lado quando são postos.
- **Nada se põe por cima de um bloco que ninguém pôde pagar** numa estrada (um candeeiro sem poste).
- **Uma melhoria tira o chão antigo de debaixo do jardim novo** (`BuildOrder.upgrade`): as células
  onde a planta nova só pede terra não contavam como livres, e o soalho antigo ficava no pátio.

Achados depois e resolvidos (`feat/defeitos-dos-geradores`):

- **A estrada já não lê um muro de pedra como terra.** O levantamento (`LevelRoads.survey`) só lê
  um bloco de pavimento como chão se foi uma estrada que o pôs ou se está raso, sobre não mais de
  dois blocos de pavimento (a rocha natural, o saibro e o caminho de terra não contam). Um muro de
  pedregulho ou de tijolo levantado antes da estrada é obra: a estrada deixa ali uma falha, como em
  qualquer construção.
- **A estrada lembra-se do que pôs** (`RoadSurveySavedData`, formato 2): cada bloco posto fica
  registado na estrada. Vestida de novo (a vila mais pobre subiu de nível), os seus blocos dão
  lugar aos novos: a ponte de madeira passa a pedra. O que ela não pôs fica como está. Os pilares
  de madeira que a ponte de pedra já não usa ficam de pé (por ver em jogo se incomodam).
- **Uma melhoria abandonada fica como obra da vila** (`DimensionRuntime.abandonWork`): o edifício
  melhorado até onde chegou é registado em `WorksSavedData`, com reparações e âncoras, e pode ser
  melhorado outra vez. As reparações vão completando o que faltava, aos poucos e pagas.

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

### Passo 6: oficinas dos ofícios (feito, `feat/oficinas-dos-oficios`)

Os ofícios vanilla só tinham posto de trabalho onde calhava: nas peças vanilla que o armazém usava
(pedreiro, ferramenteiro, curtume, pescador) até às construções nativas (`feat/construcoes-nativas`),
que as tiraram. Hoje o salão só dá o bibliotecário, o cartógrafo e o clérigo, e a quinta o
agricultor; o flecheiro, os ferreiros, o talhante, o pastor e os outros não tinham onde trabalhar.
O construtor (ator) não tinha oficina.

**Gerador.** `WorkshopGenerator`, um por ofício (`Trade`), com o tipo do ofício:

- A casa é uma casa do `HouseGenerator` (com a sua cama: o artesão mora onde trabalha), desenhada no
  lote menos um pátio de `YARD` = 3 filas. Fica só se a porta der para o pátio; senão tenta o pátio
  noutro lado e depois as sementes seguintes, tiradas da do lote (6 casas, 4 lados).
- A estação de trabalho do ofício fica no rés-do-chão, encostada a uma parede, longe da porta, de
  frente para a sala (âncora nova `WORKSTATION`, que o `VoxelValidator` exige alcançável).
- O pátio é calçado (`PAVING`: terra batida, pedregulho ou tijolo de pedra conforme o nível),
  vedado nos três lados de fora menos à frente da porta, com lanternas nos cantos. No lado mais
  comprido ao lado da passagem há um alpendre: telhado de uma água sobre dois postes. Debaixo dele
  e ao longo do pátio fica o que o ofício usa.
- No pátio nunca há um posto de trabalho vanilla (fornalha, mesa de trabalho, fardos, alvos, troncos,
  pedra, lã): cada oficina dá um só ofício.
- Papéis novos: as estações (`FLETCHING_TABLE`, `SMITHING_TABLE`, `BLAST_FURNACE`, `GRINDSTONE`,
  `SMOKER`, `CAULDRON`, `STONECUTTER`, `LOOM`, `BUILDERS_TABLE`), e `CRAFTING_TABLE`, `FURNACE`,
  `TARGET` e `LUMBER` (toras deitadas).

| Ofício | Tipo | Estação | Pátio | Nível |
|---|---|---|---|---|
| Construtor | `builders_workshop` | Mesa do Construtor | toras, pedra, mesa de trabalho | 2 |
| Flecheiro | `fletcher` | mesa de flechas | fardos, alvos, toras | 2 |
| Talhante | `butcher` | defumador | fardos, toras | 3 |
| Ferramenteiro | `toolsmith` | mesa de ferraria | pedra, fornalha, toras | 3 |
| Pedreiro | `mason` | cortador de pedra | pedra, pedra aparelhada, lajes | 3 |
| Pastor | `shepherd` | tear | fardos, lã | 3 |
| Pescador | `fisher` (junto à água) | barril | toras, fardos | 3 |
| Armeiro | `armorer` | alto-forno | pedra aparelhada, fornalha, pedra | 4 |
| Ferreiro de armas | `weaponsmith` | mó | pedra, fornalha, alvo | 4 |
| Curtidor | `leatherworker` | caldeirão | fardos, lã, vedação | 4 |

![As dez oficinas, 9x11, semente 3](img/oficinas-dos-oficios.png)

Medido: para lotes de 8 a 11 de lado, em 4 paletas e 16 sementes, 93% das receitas dão oficina, e
falham só por a porta de nenhuma casa dar para o pátio. Com as 3 sementes que `Structures.design`
tenta, quase todas as vilas a têm à primeira.

**Mesa do Construtor.** Bloco novo `citymustgrow:builders_table` (mesa de trabalho + machado de
ferro; parte-se com machado e cai inteira), estação da oficina do construtor. Usada, abre o livro da
vila (obras, o que está a construir e a árvore), como o Quadro.

**Árvore.** A necessidade nova `trades` (Ofícios, pressão 11, com comida para 3 dias) ergue uma
oficina de cada, por esta ordem: construtor; flecheiro (8 pessoas); talho e ferramenteiro (10);
pedreiro (12); pastor e pescador (14); armeiro (16); ferreiro de armas (18); curtume (20). O nível
de cada tipo trava-os até a vila lá chegar. A árvore de níveis passa a pedir:

- vila (3): a oficina do construtor;
- vila amuralhada (4): o ferramenteiro e o pedreiro;
- cidade (5): o flecheiro e o armeiro;
- capital (6): o ferreiro de armas.

Uma vila que já tem o nível continua com ele (os níveis nunca descem) e ergue as oficinas pela
necessidade `prosperity`, que pede o que o nível seguinte pede.

**Por fazer:**

- a Mesa do Construtor ainda não manda nada: o construtor continua a ser escolhido entre os
  habitantes sem ir à mesa, e o número de mesas não limita as obras em paralelo (R2.11);
- o painel de obras e casas da mesa (hoje abre o livro da vila);
- uma forja a sério (chaminé e fornalha abertas) para os ferreiros, em vez da casa com pátio;
- as dez oficinas eram a mesma casa com outro pátio: só o pátio e a estação as distinguiam. Resolvido
  em `oficinas-vivas.md` (seis famílias com graus, cada uma com o seu pátio);
- não foi visto num mundo real: só nos testes e nos renders.
