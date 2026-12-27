# Geração das vilas pelo mod

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **primeira fatia implementada** (secção 9): as vilas vanilla já são as nossas, nascidas com
a câmara de nível 1. O resto (planta, idade, paridade de loot) continua proposta.
Proposta original, sem edição: [`geracao-de-vilas-proposal.md`](geracao-de-vilas-proposal.md).

## 1. Objetivo

No fim, as vilas do mundo deixam de ser as vanilla e passam a ser geradas pelo mod. O gerador de
vilas é o eixo: a vila que aparece no mundo e a vila que cresce em jogo saem do mesmo código, com o
mesmo estilo, e há um só gerador para manter e testar.

## 2. O que já existe e se aproveita

- **Receitas puras** (`core.structure`): tipo, medidas, paleta e seed dão sempre os mesmos blocos
  (`StructureRecipe`, `Structures.GENERATORS`, goldens). É o que o worldgen precisa.
- **Construtor físico** (`LevelGrowth`, Fase 2) e **integração dos geradores** (casas, câmara a
  castelo, igreja, quartel, muralha, estradas, pontes).
- **Adoção** (`SettlementDetector`): um ponto de encontro com casas vira vila, com identidade e nome
  derivados de seed, dimensão e posição, independentes da ordem de exploração. Já adota as aldeias
  vanilla.
- **Amostragem sem carregar chunks** (R2.25): altura e bioma pelo gerador de ruído, usada pelos
  colonos para escolher sítio. É a base do `SiteProbe` do worldgen.
- **Simulação** online ≡ catch-up offline (Fase 0), mas **abstrata**: o catch-up muda números
  (stock, população, nível), não coloca blocos.

## 3. Revisão da proposta

| Ponto da proposta | Decisão | Porquê |
|---|---|---|
| Uma receita, três executores (worldgen, construtor físico, reparação) | **Sim** | Já é a forma das receitas; falta o executor de worldgen |
| `StructureType` próprio, plano puro no `findGenerationPoint`, peças com receita + seed | **Sim** | O worldgen corre em várias threads e não pode tocar no mundo vivo nem em `SavedData` |
| Teste de independência da ordem dos chunks | **Sim, obrigatório** | Sem ele há paredes cortadas nas fronteiras |
| Neutralizar as vilas vanilla por data pack, nossa estrutura em `#minecraft:village` | **Sim**, atrás de `vanilla_villages` | `/locate`, mapas de cartógrafo e outros mods continuam a funcionar |
| "Catch-up com construção instantânea" no primeiro carregamento | **Corrigido** (secção 5) | O catch-up atual não constrói; e uma cidade inteira de uma vez é um pico de lag |
| Idade da vila pelo catch-up | **Corrigido**: idade por seed e posição | Se depender de quando o jogador chega, o mesmo mundo dá vilas diferentes a jogadores diferentes |
| Villagers com ofícios e camas desde a geração | **Sim**, com o censo (secção 6) | Os habitantes com nome só entram no censo na adoção |
| Worldgen real ou fundação preguiçosa | **Worldgen real** | `/locate`, mapas, vilas visíveis ao explorar |
| Mundos existentes | **Adotar** as vanilla já geradas | Já está feito pela deteção por pontos de encontro |

## 4. Worldgen

- `StructureType` registado nos dois loaders; o `Structure` decide o ponto de início e devolve
  peças. O plano simbólico (sítio, ruas, lotes, programa de edifícios) é uma função pura de seed do
  mundo e posição, calculada no início da estrutura com alturas e biomas do `SiteProbe` (R2.25).
- Cada peça guarda receita + seed + rotação, não blocos. Cada chunk voxeliza só a parte da peça que
  lhe cabe (corte pela caixa do chunk).
- **Alcance**: as peças têm de caber no alcance em que o vanilla procura inícios de estrutura à
  volta de um chunk (por confirmar no spike; parece ser 8 chunks, ~128 blocos). A vila gerada é
  pequena; o que for maior cresce em jogo.
- **Terreno**: ajustar o terreno às peças (como o `terrain_adaptation` das jigsaw) ou nivelar os
  lotes pela própria receita (alicerces até ao chão, como as pontes). Confirmar no spike se o vanilla
  o faz para peças que não são jigsaw; senão, os lotes nivelam-se a si mesmos.
- **Espaçamento**: `StructurePlacement` próprio, maior que o vanilla. As vilas geradas são a
  geração A (as raízes de cada linhagem); o resto nasce por colonização (Fase 5), e o mundo fica com
  regiões de civilizações que crescem até se encontrar.
- **Paletas por bioma**: planície, deserto, savana, taiga e neve, com os estilos de vila que já
  existem (`village_styles.json`) e aspeto vanilla.

## 5. Idade das vilas

A proposta envelhecia cada vila no primeiro carregamento, correndo o catch-up com construção
instantânea. Duas correções:

- **A idade é determinística**: sai da seed e da posição (por exemplo, mais velha longe do spawn,
  com um teto), e não do tempo que o jogador levou a chegar. Assim o plano da vila gerada é função
  pura, e dois jogadores veem a mesma vila.
- **A vila gerada já é a vila com essa idade**: o plano do worldgen inclui os edifícios do nível
  correspondente (aldeia, vila, cidade), pelo mesmo programa que a vila usa para crescer. Não há
  construção instantânea depois do carregamento; a adoção só regista a vila com o estado coerente
  (nível, stock inicial, edifícios construídos, população).
- Danos e chunks descarregados: o executor de reparação continua a ser o construtor físico em jogo.
  Se um dia houver construção sem construtor, tem de ser repartida por ticks, nunca de uma vez.

## 6. Paridade com o início de jogo

- Baús de loot por data pack (camas, comida, ferro) para igualar o ritmo inicial vanilla.
- Villagers (e atores dos ofícios com ferramentas) com ofício e cama, criados na geração com um id
  estável; ganham nome e entram no **censo** na adoção (ver
  [villagers-oficios-e-governacao.md §12](villagers-oficios-e-governacao.md)).
- Sino e golem. **Raids, gatos e golems** parecem depender dos pontos de interesse (camas, sino),
  que existem assim que os blocos existem; confirmar no spike.
- Opção de pôr uma vila-raiz perto do spawn.

## 7. Ordem de trabalho

1. **Spike de worldgen**: `StructureType` em Fabric e NeoForge, uma peça com receita + seed,
   teste de independência da ordem dos chunks (mesmo hash de blocos em ordens aleatórias), alcance
   das peças, terreno, raids e gatos com a nossa estrutura.
2. **Fatia vertical**: uma casa completa no worldgen e no construtor físico, a partir da mesma
   receita.
3. **Planta da vila no worldgen**: o planeador de lotes e ruas corre dentro do `findGenerationPoint`,
   só com o `SiteProbe`.
4. **Substituição**: `vanilla_villages` (`manter` | `substituir`), estrutura nas tags vanilla,
   paridade de loot e villagers, paletas por bioma.
5. **Idade e adoção**: idade por seed e posição, vila gerada já com o nível dela, adoção com estado
   coerente e censo.

## 8. Decisões

1. **Worldgen real ou fundação preguiçosa.** Por omissão: worldgen real.
2. **Mundos existentes.** Por omissão: `vanilla_villages = manter` nos mundos já criados (adotam-se
   as vanilla, como hoje) e `substituir` nos novos.
3. **Idade.** Por omissão: por seed e posição, com teto no nível de vila (cidades e capitais só
   crescendo em jogo).

## 9. Primeira fatia: as vilas vanilla são as nossas

Pedido do operador: onde o jogo poria uma vila vanilla, põe-se a nossa, disfarçada de vanilla para
não partir outros mods; e a vila nasce já com a câmara de nível 1 no centro, sem pôr terreno de lado
nem mudar blocos de sítio.

- **Disfarce por data pack.** `data/minecraft/worldgen/structure/village_{plains,desert,savanna,
  snowy,taiga}.json` passam a ser do tipo `citymustgrow:village`, com os mesmos biomas, passo e
  `terrain_adaptation: beard_thin`. Ficam os ids, a tag `#minecraft:village`, o `structure_set`
  `minecraft:villages` (o mesmo espaçamento do vanilla), o `/locate`, os mapas dos cartógrafos e o
  que os outros mods leem. Não há a opção `vanilla_villages` da secção 7: substitui-se sempre. Os
  chunks já gerados guardam as vilas vanilla, que continuam a ser adotadas como antes.
- **A câmara fundadora** (`core.structure.FoundingHall`): a mesma câmara de nível 1 que a vila
  ergueria (`town_hall.json`: tipo `hall`, 13–15 × 11–13), na paleta da paisagem, com 4 camas. São
  8 desenhos por paisagem, desenhados uma vez e guardados. O ponto de geração só sorteia entre eles,
  porque o jogo procura vilas na thread do servidor (mapas, `/locate`) através de centenas de chunks.
  Toda a câmara tem sino: no campanário, se o gerador o desenhou; senão no chão, perto do meio e
  longe da porta (as de telhado plano, de arenito, não têm campanário).
- **Estrutura e peça** (`common.worldgen`): `VillageStructure.plan` é função pura de seed do mundo,
  chunk e paisagem. Escolhe o desenho e a rotação, centra a câmara no chunk (cabe dentro dele) e
  assenta-a na média das alturas do gerador em 9 pontos (`Seat`). Recusa água, encostas com mais de
  6 blocos de desnível e chão abaixo do nível do mar: o `beard_thin` escava o terreno à volta até ao
  chão da câmara, e o jogo enche de água o que fica escavado abaixo do mar. Na praia, a câmara ficava
  num fosso de onde os guardas não saíam. A `FoundingHallPiece` guarda a receita,
  a origem e a rotação. Cada chunk põe a parte que lhe cabe, enche o chão por baixo do soalho, pendura
  o sino e põe um villager persistente ao pé de cada cama.
- **Adoção** (`building.GeneratedHall`): a vila encontrada no sino toma a câmara como sua. Regista o
  lote, a planta, a rotação e a frente (para a reparar e melhorar como uma que construiu), equipa-a,
  e o sino passa para dentro com o baú do armazém ao lado; o do campanário fica. A câmara lê-se do
  início guardado no chunk ou, sem ele (vila posta com `/place structure`), recalcula-se pelo
  `plan` e confere-se pela posição do sino.
- **Testes**: `FoundingHallTest` (todos os desenhos de todas as paisagens têm camas e sino);
  GameTests `the_vanilla_villages_are_ours_under_their_names` e
  `a_generated_village_is_born_with_its_town_hall`; e, no teste de cliente, uma vila posta com
  `/place structure minecraft:village_plains`, adotada e fotografada por fora e por dentro (os mundos
  de teste do Fabric não geram estruturas).

![Câmara fundadora](img/vila-gerada-camara.png)

## 10. O arranque: boom de fundação

Playtest de 2026-12-17: uma vila gerada ficava parada no início, e só começava a crescer quando o
jogador lhe trazia aldeões. Reproduzido em e2e (vila posta com `/place structure`, três dias de
jogo):

- nasce com 4 pessoas nas 4 camas da câmara, por isso **não nasce ninguém**: os nascimentos só
  enchem camas livres (`PopulationGrowth`);
- 4 pessoas dão 2 agricultores, 1 lenhador e 1 mineiro: uns 6 troncos e 12 pedras por dia. A
  quinta custa 55 e a casa 106, e o stock de fundação não chega a nenhuma. A quinta só começou ao
  quinto dia, e a casa, que traria a primeira cama livre, ficava semanas à espera;
- trazer aldeões dava braços, os braços davam material, e só então havia casas. Era o círculo que
  faltava fechar.

**Decisão: uma vila nova atrai colonos** (`core.village.Boom`, `core.sim.Settlers`), como uma
terra de fronteira. Enquanto a vila está abaixo de `boom.until_level` (vila, nível 3), recebe
gente além das camas, até `boom.pioneers` (4) colonos a acampar. Cada lugar livre enche com
`arrival_permille` (500 ‰) por dia, no máximo `most_per_day` (2) por dia. Só chegam colonos que o
stock consiga alimentar nos dias de reserva, a mesma regra dos nascimentos
(`PopulationGrowth.outlook`), e nunca numa vila vazia ou em racionamento. Chegam de madrugada,
antes da distribuição do trabalho, por isso trabalham logo no dia em que chegam. A crónica regista cada chegada (`settlers_arrived`). Os colonos são aldeões
adultos do censo, como os que nascem; ganham corpo perto do jogador e trabalham como os outros.
Quando as casas sobem, os lugares sobem com elas (camas + colonos). Ao chegar a vila, o boom acaba
e a vila cresce só por nascimentos.

- Configuração: secção `boom` (`enabled`, `pioneers`, `until_level`, `arrival_permille`,
  `most_per_day`). Desligada, volta-se ao comportamento antigo.
- Na simulação pura, as vilas nunca sobem de nível, por isso os cenários de equilíbrio contam com
  os colonos: a população fica entre 0 e camas + colonos.

### 10.1 Dez fundadores e a trégua dos primeiros dias

Segundo playtest (2026-12-17): a vila tem de começar com pelo menos 10 aldeões e não pode ser
castigada logo no início. Os ataques de zombies à noite matavam os fundadores e, com todos
mortos, nada mais acontecia.

- **Dez fundadores** (`FoundingHall.FOUNDERS`; `founders` no JSON da estrutura, de 1 a 64). A câmara
  continua com 4 camas e os fundadores repartem-se por elas; os que não têm cama acampam até
  haver casas, como os colonos do boom. Com 10 pessoas há braços para as primeiras obras e gente
  para a guarnição. Uma câmara gerada antes desta mudança mantém um fundador por cama.
- **Provisões de fundação** à medida de 10 pessoas (`founding/default.json`): 64 troncos,
  64 pedras, 60 pães, 80 trigos e 40 esmeraldas. A primeira quinta pode começar no primeiro dia,
  e a vila não entra em racionamento enquanto a lavoura ainda não dá.
- **Trégua** (`boom.truce_days`, 5 dias desde a fundação, guardados em `Fortune.founded`):
  - os monstros que o mundo gera nas terras da vila desaparecem num sopro de fumo antes de chegarem
    às pessoas (`FoundingTruce`, uma vez por segundo, onde o mundo corre). Ficam os que alguém
    guarda (com nome, de um spawner, de um teste) e os atacantes de um raid, que é o jogador que o
    traz;
  - se mesmo assim a vila perder toda a gente, continuam a chegar colonos durante a trégua. Passada
    a trégua, uma vila vazia é abandonada como antes.
  - Uma vila de um save antigo não tem dia de fundação e não tem trégua.


## 11. O nível pelo isolamento

Pedido do operador (2026-12-20): «as vilas de nível superior geradas são muito raras; em vez de
depender da sorte, regras definidas: tendo em conta a seed, e não a geração, porque permite olhar
para uma região maior do que a render distance, quanto mais isolada for uma vila maiores são as
chances de ser de nível alto, desde aldeia até reino».

Até aqui todas as vilas geradas cresciam até ao nível 3 (`grown_to_level` do JSON). Agora:

- **As vizinhas lêem-se da seed** (`common.worldgen.VillageNeighbours`). A colocação do vanilla do
  `structure_set` das vilas (`RandomSpreadStructurePlacement`: um início por célula de 34 chunks, com
  a separação de 8) dá o chunk de cada início possível; o `BiomeSource` com o amostrador de clima
  diz se o bioma desse início aceita alguma vila do conjunto. Nenhum chunk é gerado nem carregado, e
  o resultado de cada célula fica guardado (16 384 células, as mais recentes), por isso uma região
  calcula-se uma vez, venha a primeira vila de onde vier.
- **O isolamento** (`core.village.Isolation`): a distância à vizinha mais próxima, até ao alcance
  (`reach`, 1024 blocos por omissão), e quantas há a menos de 768 blocos. A **lonjura**
  (`remoteness`) junta as duas: a distância à mais próxima vezes 1,25 sem vizinhas por perto, 1,0
  com 2 ou 3, 0,85 com 4 ou 5, 0,7 com 6 ou mais.
- **A regra** (`core.village.IsolationLevels`, três tabelas):
  1. faixas de lonjura → nível base (ver abaixo);
  2. um empurrão da seed por vila (0–99): 20 % um nível abaixo, 60 % nada, 20 % um acima;
  3. o limite da decisão [formula-das-vilas §6.2](formula-das-vilas.md): nenhuma vila passa de
     metade do caminho até à vizinha (raios 20, 32, 36, 50, 56 e 85 blocos, do 1 ao 6).

  Propriedades provadas (jqwik): para o mesmo empurrão, uma vila mais isolada nunca fica com nível
  mais baixo; e por isso o nível esperado também nunca desce.
- **Ligado à geração** (`VillageStructure`): `"level_by_isolation": {"enabled": true, "reach": 1024}`
  nos cinco JSON das vilas. Desligado, volta o `grown_to_level`. O nível só se calcula quando o
  chunk faz mesmo a vila, nunca quando o jogo só pergunta onde ela fica.
- **A vila nasce com o que o nível pede**: o ensaio em seco (`GrownVillage`) cresce até lá, e cada
  edifício que cresceu põe uma pessoa ao pé de cada cama (como a câmara põe os fundadores).
- `/citymustgrow debug isolation [raio]` lista as vilas que a seed põe à volta, com o isolamento, a
  lonjura, o nível e o nível esperado, quantas há de cada nível e quanto custou;
  `debug isolation grow <nível>` cresce a seco a vila mais próxima até esse nível e diz quanto
  custou.

### 11.1 O que o e2e mostrou, e o que se corrigiu

Medido num mundo normal (seed 20261220, Fabric, `debug isolation`):

- **Custo de ler as vizinhas:** 74 vilas num raio de 4000 blocos encontradas em 17,6 ms e avaliadas em
  0,44 ms cada (frio); 474 vilas num raio de 12 000 blocos em 65 ms + 0,12 ms cada. Desprezável ao
  lado do resto da geração.
- **A primeira tabela dava capitais a mais:** com o alcance de 1024 blocos, as faixas 300/450/600/800/1000
  davam 9 % aldeias, 19 % vilas, 19 % vilas grandes, 20 % muralhadas, 16 % cidades e **16 % capitais**.
  A lonjura, por décimos, foi 337, 407, 466, 532, 610, 708, 806, 940 e 1108 blocos, e cerca de 9 % das
  vilas não tinham vizinha a menos de 1024 blocos. Daí as faixas de agora (470/620/820/1000/1500) e o
  alcance de 1536 blocos: a capital é a vila sem vizinha a menos de 1200 blocos. Medido com elas:

  | Região (raio de 12 000 blocos) | Vilas | Aldeia | Vila | Vila grande | Muralhada | Cidade | Capital |
  |---|---|---|---|---|---|---|---|
  | à volta de (0, 0) | 474 | 29 % | 19 % | 21 % | 15 % | 10 % | 5,5 % |
  | à volta de (30 000, 30 000) | 467 | 35 % | 24 % | 15 % | 10 % | 11 % | 5 % |

  Antes, todas eram vilas grandes (nível 3).
- **Um `/locate` deitava o servidor abaixo** (o vigia: um tick de 60 s). O jogo monta as peças de uma
  estrutura quando o chunk chega aos inícios de estrutura, e o `/locate` espera por isso. As vilas de
  nível 5 e 6 nunca chegavam lá: o ensaio da geração não conhecia a torre de arqueiros (é um template,
  não um gerador) e uma capital precisa de dois aliados. O ensaio jogava então até aos 3000 dias.
  Corrigido:
  - a torre de arqueiros entra no ensaio e no mundo a partir do template, lido como o construtor o lê
    (`TemplateBlueprints.template`, `WorldgenTemplates`), por isso a vila repara o que lá foi posto;
  - uma capital gerada é a sede de um reino: o mundo dá-lhe os dois aliados que pede;
  - o ensaio da geração pára aos 400 dias (`GrownVillage.MOST_DAYS`; uma capital em terreno plano leva
    uns 140).
- **Custo de crescer uma vila no terreno real** (`debug isolation grow`, na thread do servidor): nível 3
  em 3,9 s (com as caches frias), 4 em 5,9 s, 5 em 10,3 s e 6 em 14,1 s (66 passos, 50 pessoas). Na
  geração corre nas threads de trabalho, mas os chunks à volta, e um `/locate`, esperam por ela. Um
  servidor que não o possa pagar baixa `most_level` no JSON da vila.

**Por fazer:** correr o ensaio fora da geração (guardado por seed e sítio, já que é função pura dos
dois) e baixar o custo por passo; ver se uma vila gerada de nível alto se aguenta ao declínio
(guardas, aliados por estrada) depois de encontrada.

## 12. A câmara que dá lugar ao solar

Playtest de 2026-12-20: «quando se destrói o town hall para evoluir para mansão, o lote fica vazio
para sempre porque os blocos antigos continuam lá».

- **Reproduzido** em e2e (vila posta com `/place structure`, nível 4, solar construído noutro lote, a
  câmara velha deitada abaixo): ficavam 70 blocos não-ar na caixa da câmara. No GameTest, os que ficavam
  eram as **estações de trabalho que a vila pôs na câmara** (`TownHall.furnish`: atril, mesa de
  cartografia, suporte de poções, mesa do estratega, quadro da vila). Não fazem parte da planta, por
  isso nem a demolição nem a melhoria as podiam tirar: o lote saía do plano, mas o terreno continuava
  ocupado e o planeador nunca mais construía lá.
- **Corrigido** (`common.building.Fittings`): o que a vila põe num edifício é desse edifício. Numa
  melhoria, o construtor pode tirá-lo do caminho como tira os blocos da planta velha
  (`LevelConstruction.replacing`); quando a obra acaba, o que fica dos edifícios deitados abaixo sai
  com eles (`Fittings.afterWork`, chamado no fim de qualquer obra): numa demolição, tudo; numa
  melhoria, o que fica fora do lote novo. O sino e o baú da vila, onde estão agora, nunca contam: mudam
  com a câmara.
- Testes: GameTests `a_generated_hall_grown_into_a_manor_leaves_nothing_of_itself_behind` e
  `a_generated_hall_taken_down_leaves_its_ground_free` (nada acima do chão, o chão livre para o próximo
  edifício, o material de volta ao stock).

## 13. O sítio pela seed

Queixa do operador (2026-12-22): «mesmo com tudo o que fizemos, as vilas/reinos continuam a NÃO ser
gerados naturalmente. Já te disse que tens de usar um esquema com a SEED para PLANEAR O TERRENO e ver
quão isolada está, porque a seed pode dar-nos o mapa todo a computar muito pouco ou quase nada».

### 13.1 O que se mediu antes

Servidor dedicado sem janela, mundo novo, seed 20261220, em `main` (1fa288a3):

- `debug isolation 3000` prometia 42 vilas (as que têm bioma de vila no meio do chunk de início).
- Carregados à força os chunks de início das 14 primeiras, **só 3 nasceram** (21 %). As outras 11 não
  deixaram nada: nem câmara, nem sino.
- Causa confirmada: `VillageStructure.plan` assentava a câmara num único sítio, o meio do chunk que a
  colocação do vanilla sorteia, e o `Seat` recusava-o por água, chão abaixo do mar ou desnível acima de
  6 blocos. Nada procurava um sítio melhor ao lado. Lido agora pela sonda (ver abaixo), o meio do chunk
  só assenta uma câmara em 17 dos 43 inícios com bioma de vila dessa região (28 de 51 na seed
  987654321).
- `VillageNeighbours` contava como vizinha qualquer início com bioma de vila, por isso o isolamento, e
  com ele o nível, calculava-se contra vilas que nunca existiriam.

### 13.2 Ler o terreno sem o gerar: três leituras, medidas

O gerador dá três maneiras de saber a altura de uma coluna. Medidas no servidor com
`/citymustgrow debug isolation calibrate 24` (576 pontos a 97 blocos uns dos outros, à volta de
(0, 0), seed 20261220: 478 em terra, 98 em água), contra a coluna verdadeira:

| Leitura | Custo por coluna | Erro em terra | Terra lida como água | Água lida como terra |
|---|---|---|---|---|
| **Coluna verdadeira** (`getBaseColumn`) | 11–14 ms | — | — | — |
| **Sonda** (`NoiseTerrain.probe`: a densidade final do `NoiseRouter` em pontos soltos, a partir do esboço) | 0,66 ms | 90 % a 2 blocos ou menos, 97 % a 4, 99 % a 8 | 21 de 478 (4 %) | **0** |
| **Esboço** (`NoiseTerrain.sketch`: `preliminarySurfaceLevel` do `NoiseRouter`) | 0,085 ms | 42 % a 2 blocos, 67 % a 4, 89 % a 8 | 82 de 478 (17 %) | 5 de 98 |

- O `preliminarySurfaceLevel` do 1.21.11 (visto com `javap` em `NoiseRouterData`) é um
  `findTopSurface` sobre a densidade sem a parte «jagged», em passos da altura de célula (8 blocos): o
  topo da célula onde a densidade passa a sólida. Não é a superfície. Medido, o chão verdadeiro fica
  uma mediana de **13 blocos acima** (decis do erro com o ajuste de 8 que o vanilla usa nos aquíferos:
  −39, −13, −9, −7, −7, −5, −4, −3, −1, 0, +28). O esboço leva agora esse ajuste (`SKETCH_LIFT` = 13).
  A primeira versão desta secção usava o esboço sozinho, sem ajuste: dava 20 vilas em 196 inícios,
  pior do que `main`.
- A coluna verdadeira é cara demais para planear: 11 ms cada. Era também quase todo o custo de crescer
  uma vila (o ensaio lia duas por amostra).
- A sonda nunca tomou água por terra nos 576 pontos; erra para o lado seguro (recusa alguma terra
  baixa junto à costa).

### 13.3 Decisões

| Proposta | Decisão | Porquê |
|---|---|---|
| Levantar o terreno pela seed e escolher o sítio | **Levantamento em duas etapas** (`common.worldgen.VillageSites`, regras puras em `core.village.SiteSurvey`). 1) O esboço numa grelha de 13 × 13 amostras a 16 blocos à volta do início só **ordena** os lugares (terra seca e de declive suave a 64 blocos, e um pouco pior quanto mais longe do início); lê o mar com 6 blocos de folga e não recusa nada sozinho. 2) Os melhores lugares são **confirmados** um a um pela sonda na pegada de uma câmara (9 pontos, a regra do `Seat`), num bioma de vila; o primeiro que assenta é o sítio. No máximo 8 tentativas. | O esboço é barato e impreciso; a sonda é precisa e 8 vezes mais cara. Assim cada início custa 169 esboços e, quase sempre, 9 sondas. |
| Confirmar com colunas verdadeiras | **Não: com a sonda.** | A 11 ms por coluna, 9 pontos são 100 ms por lugar e por início; o jogo pergunta por centenas de inícios num `/locate`. A sonda dá o chão a 2 blocos e nunca deu água por terra. O `beard_thin` ajusta o terreno à câmara. |
| Até onde pode mudar a vila | **32 blocos** do meio do chunk de início, em cada eixo (`MOST_OFFSET`). | A vila crescida chega a 96 blocos da câmara e o jogo só encontra peças de uma estrutura a 8 chunks do início: 32 + 96 cabe. O chunk de início continua a ser o do vanilla (`/locate`, mapas de explorador e outros mods lêem `minecraft:villages`). |
| Densidade | Um início cujo **próprio bioma** não aceita vila não tem vila, como no vanilla, e custa uma leitura de bioma. | A contagem por área nunca passa a do vanilla; e 3 em cada 4 inícios (mar, floresta, montanha) saem sem ler terreno. |
| Isolamento | `VillageNeighbours` só conta inícios **com sítio**, na posição do sítio. | O nível deixa de se medir contra vilas que não existem. |
| Nível limitado pelo terreno | `VillageSites.land`: 8 sondas em cada um de 6 anéis, nos raios da fórmula (20, 32, 36, 50, 56, 85). Um nível aguenta-se se 60 % dos pontos até ao seu anel forem terra boa (seca, acima do mar, a declive suave do chão da câmara). `levelAt` nunca passa disso. Só se lê quando se pede o nível. | Uma vila não é prometida a um nível que o seu terreno não deixa crescer. |
| A câmara pode ser recusada depois do levantamento | **Não.** `plan` assenta-a sempre no sítio e no chão que o levantamento deu. | O que a seed promete, existe: previsão e geração lêem o mesmo levantamento, guardado por (seed, conjunto, chunk). |
| Terreno do ensaio de crescimento | `NoiseTerrain` lê pela **sonda** em vez de colunas verdadeiras. | Ler o terreno era quase todo o custo de crescer uma vila. |

### 13.4 O que se mediu depois

Mesmo procedimento (mundo novo, chunks de início carregados à força, linhas «a village of level N
starts at chunk …, its hall at …» do registo comparadas com o sítio previsto):

| Seed (raio 3000) | Inícios | Com bioma de vila | Vilas previstas | Recusadas (porquê) | Só o meio do chunk (antes) | Carregadas | Nasceram, no sítio previsto |
|---|---|---|---|---|---|---|---|
| 20261220 em `main` | 196 | 42 | 42 | — | — | 14 | **3 (21 %)** |
| 20261220 | 196 | 43 | **34 (79 %)** | água 5, declive 3, abaixo do mar 1 | 17 (40 %) | 34 | **34 (100 %)** |
| 987654321 | 196 | 51 | **46 (90 %)** | água 3, declive 1, bioma do sítio 1 | 28 (55 %) | 40 | **40 (100 %)** |

- Os chunks [5, 12] e [−63, −68], que já nasciam em `main`, continuam lá (níveis 6 e 3).
- As recusas que ficam são inícios em rio, costa ou encosta sem lugar a 32 blocos.
- **Um «nível 3» com 5 peças está certo**: o nível 3 pede armazém, duas quintas e oficina do
  construtor (`level/3.json`); são 4 edifícios e a peça dos caminhos. O nível 2 pede só a câmara (1
  peça, os caminhos); o 4 dá 18 a 23 peças, o 5 dá 30 a 36, a capital 56 a 60.
- **Custo do levantamento** (`debug isolation 3000`, 196 inícios): a frio 1,2 s a encontrar e 1,7 s a
  avaliar (seed 20261220; logo a seguir ao arranque do servidor chegou a 4,6 s + 8,5 s na outra seed);
  a quente 0,3–3 ms a encontrar e 46 ms a avaliar (1 ms por vila). Por início com bioma de vila: uns
  25 ms a frio; sem bioma de vila: uma leitura de bioma.
- **Custo de crescer uma vila**, com o ensaio a ler o terreno pela sonda (seed 20261220, as mesmas 34
  vilas, antes → depois): nível 3, 2,6–18,5 s → 0,9 s em média (máx. 1,8 s); nível 4, 6,4–21,5 s →
  3,3 s; nível 5, 27,6–33,9 s → 6,0 s (máx. 7,9 s); a capital de [5, 12], 17,3 s (39,7 s em `main`) →
  9,9 s. As peças são as mesmas em número (5, 18–22, 36, 56).
- **`/locate structure #minecraft:village`** responde em 1,2 a 5 s a frio (em (0, 0), (4000, 4000),
  (−6000, 5000) e (9000, −7000)) sem deixar cair a ligação RCON.
- **Avisos «Tried to load a block entity»** das bancadas da forja que não guardam nada (tina de
  têmpera, mó, bancada do armeiro): 5 a 12 por corrida antes, **0** depois (`BlueprintBlocks` tira a
  entidade pendente que a geração deixava).
- **O servidor «preso» ao parar** não é um bloqueio nosso: nos três `jstack` o fio do servidor está em
  `ChunkMap.saveAllChunks` à espera do fio de E/S, que está em `RegionFile.write`; nenhum fio tem código
  do mod. São os milhares de chunks carregados à força a serem escritos. Com `sync-chunk-writes=true`
  (o padrão do servidor dedicado) passou de 7 minutos; com `false` parou sozinho em 2 min 20 s. Não se
  mexeu no código; fica a nota para as corridas e2e.

### 13.4.1 A medição repetida, e um jogador a explorar

Repetida em 2026-12-22 no commit `e34e401e`, com um guião (`debug isolation 3000` para o plano, um
`forceload` por chunk de início, e as linhas «a village of level N starts at chunk …» do registo
comparadas com o plano: sítio a 16 blocos ou menos, e o mesmo nível):

| Seed (raio 3000) | Com bioma de vila | Vilas previstas | Carregadas | Nasceram no sítio e no nível previstos | Abaixo do nível prometido | Erros no registo |
|---|---|---|---|---|---|---|
| 20261220 | 43 | 34 | 34 | **34** | 0 | 0 |
| 987654321 | 51 | 46 | 40 (as que o comando lista) | **40** | 0 | 0 |

- Recusas iguais às da tabela de cima (água 5, declive 3, abaixo do mar 1; água 3, declive 1 e um
  bioma do sítio). Só o meio do chunk daria 17 e 28.
- **O limite pela terra**: nas 74 vilas nenhuma ficou abaixo do nível que a seed prometeu (20 delas de
  nível 4 ou mais: onze vilas muralhadas, quatro cidades... e uma só capital).
- **Tempo a crescer na geração**, lido do registo («grown in»), nesta máquina: nível 3, 0,1–0,6 s;
  nível 4, 0,6–0,9 s; nível 5, 1,0–1,3 s; a capital, 2,9 s (3,2 s com um cliente ligado). Mais
  depressa do que os números de cima, que são de outra corrida.

**Com um jogador** (`ExploreClientTests`, no teste de cliente: `-PclientOnly=explore` corre-o
sozinho, 70 a 100 s): um cliente verdadeiro entra num mundo normal da seed 20261220, com estruturas e
**sem nenhum chunk carregado à força**. O teste lê o plano da seed à volta do jogador, leva-o (a voar,
em criativo) à vila mais próxima e à mais próxima das que o levantamento deslocou os 32 blocos
(inícios onde, antes, o jogo não dava vila), e espera que a passagem que procura vilas à volta dos
jogadores as encontre: a vila tem de estar a 10 blocos ou menos do sítio previsto (um sítio deslocado
fica a 16 ou 32 do meio do chunk), com a câmara como sua e no nível prometido.

Nesta seed são a capital a 230 blocos da origem (deslocada 16; nasce em 3 s e é encontrada uns 20 s
depois de o jogador chegar) e uma vila de nível 3 a 1700 blocos (deslocada 32). Dois mutantes, cada um
sozinho, deixam o teste vermelho: a câmara posta outra vez no meio do chunk («a player came and found
[Vale Real (level 6) at … z=197]», a 19 blocos do sítio) e o levantamento sem deslocação
(`MOST_OFFSET = 0`: «should promise … a village moved 32 blocks»).

![A capital que a seed 20261220 põe a 230 blocos da origem, vista por um jogador](img/vilas-capital-explorada.png)

A imagem mostra também o que esta fatia **não** resolve: as 55 construções assentam no terreno como
ele é (socalcos, um lago a sudeste com quintas na margem), sem ruas entre elas. No registo do
servidor, ao ser encontrada, 36 das 55 construções desta capital ficam com «the door … opens onto no
way, even with its footpath laid». É o trabalho da terraplanagem (13.8).

### 13.5 Os níveis sobre os sítios reais

Mesmas duas regiões da secção 11.1, agora só com as vilas que têm sítio e com o nível limitado pelo
terreno:

| Região (raio de 12 000 blocos) | Inícios com bioma de vila | Vilas | Aldeia | Vila | Vila grande | Muralhada | Cidade | Capital |
|---|---|---|---|---|---|---|---|---|
| (0, 0), antes (secção 11.1) | — | 474 | 29 % | 19 % | 21 % | 15 % | 10 % | 5,5 % |
| (0, 0), depois | 482 | 418 (87 %) | 36 % | 19 % | 18 % | 11 % | 10 % | **5,5 %** |
| (30 000, 30 000), antes | — | 467 | 35 % | 24 % | 15 % | 10 % | 11 % | 5 % |
| (30 000, 30 000), depois | 473 | 423 (89 %) | 43 % | 22 % | 13 % | 7 % | 10 % | **4,3 %** |

Recusas: em (0, 0) água 39, declive 18, abaixo do mar 2; em (30 000, 30 000) água 30, declive 13.
Só o meio do chunk assentaria 191 e 198 câmaras (40 % e 42 %).

A distribuição continua na intenção (muitas aldeias, capitais à volta de 5 %): **as faixas de
isolamento não mudaram**. Há mais aldeias porque o terreno segura o nível de algumas vilas, e menos
vizinhas fantasma tornam as restantes um pouco mais isoladas, o que compensa nos níveis altos.
Custo destas duas medições: 50 a 55 s a frio para 2200 a 2300 inícios (uns 110 ms por vila: 9 sondas
do assento, 48 dos anéis e o isolamento), 0,1 s a quente.

### 13.6 O mapa da seed

`/citymustgrow debug seedmap [raio] [x z]` (também pela consola e por RCON, que não têm posição: dar
`x z`) desenha o plano de uma região **só a partir da seed** e escreve um PNG na pasta do servidor
(`seedmap_<seed>_<x>_<z>_r<raio>.png`). Nada é gerado nem carregado.

![O plano das vilas da seed 20261220, 3000 blocos à volta de (0, 0)](img/vilas-mapa-da-seed.png)

- Terreno pelo esboço (água mais escura com a profundidade, terra mais clara com a altura, tinta pelo
  bioma), 200 × 200 amostras.
- Disco = vila no sítio do levantamento; número e cor = nível; linha branca = a vizinha mais próxima.
- Anel dourado e tracejado = capital e as duas vilas mais próximas dela.
- X vermelho com letra = início com bioma de vila e sem sítio (W água, B abaixo do mar, S declive, N
  sem terra); x ténue = início onde o próprio jogo não começa vila.
- Custo (raio 3000): 5,2 s a desenhar o terreno (40 000 esboços e biomas), 0,9 s a planear as vilas a
  frio, 13 ms a quente.

`/citymustgrow debug isolation [raio]` dá o mesmo em texto: inícios, quantos têm bioma de vila, vilas,
recusas por motivo, o que o meio do chunk sozinho daria, níveis e custo.

### 13.7 O nível que uma vila gerada mantém: medido

Não se mexeu nos reinos nem no declínio nesta fatia; mediu-se o que acontece a uma vila gerada depois
de encontrada. `debug grow why` passou a dizer o que falta à vila **para o nível que tem**, com o
valor de cada métrica e os dias contados para a queda (`VillageProgress.shortOf`, o mesmo que o
declínio lê).

Capital da seed 20261220 (88, 216), num servidor dedicado, chunks carregados e o declínio posto a
2 dias em vez dos 20 por omissão (`decline.level_fall_after_days`), para a queda caber em três dias de
jogo:

| Dia | Nível | O que lhe falta para o nível que tem |
|---|---|---|
| 0 (encontrada) | 6 | `prosperity >= 80` (48), `wall_closed >= 1` (0), `allies >= 2` (0) |
| 1 | cai para 5 | `prosperity >= 60` (57), `wall_closed >= 1` (0) |
| 3 | cai para 4 | `guards >= 4` (0), `wall_closed >= 1` (0) |

- **Uma vila gerada de nível 4 ou mais não mantém o nível.** Com as regras por omissão cai um nível a
  cada 20 dias em falta: uma capital é cidade ao dia 20 e vila muralhada ao dia 40, e continua a
  faltar-lhe a muralha fechada. Em três dias a vila não começou a muralha (pedia quintas e casas).
- No ensaio do crescimento (`GrowthReplay`) a vila desenha a sua muralha e conta-a como fechada, e
  o mundo diz à capital que tem duas aliadas (`Goal.withAllies(2)`, `GrownVillage.CAPITAL_ALLIES`).
  O que se gera não tem nem uma nem outras: nenhuma peça do worldgen (`common.worldgen`) faz a
  muralha. Em jogo, `allies` lê a rede da dimensão (colónias e vilas ligadas por estrada), e a
  capital é por regra a vila mais isolada: a vizinha mais próxima desta está a 1316 blocos.
- Isto é anterior a esta fatia (as vilas já nasciam crescidas no `main`); aqui só ficou medido.

O que falta para uma vila gerada manter o nível com que nasce: (1) a muralha fechada gerada com a
vila de nível 4 ou mais, e a guarnição do nível; (2) a prosperidade do nível à nascença; (3) para a
capital, as aliadas escolhidas entre os sítios vizinhos do levantamento (o mapa já as desenha: as
duas mais próximas), guardadas por (seed, chunk de início) e ligadas quando cada uma for encontrada;
(4) um GameTest: uma vila nascida no nível N não está em falta para N no dia em que é encontrada.

### 13.8 Por fazer

- **O nível que a vila gerada mantém** (13.7): muralha, guarnição, prosperidade e aliadas à nascença.
- **Terraplanagem**: as vilas grandes assentam no terreno como ele é. Na capital de 13.4.1, 36 das 55
  construções ficam sem caminho até à porta, e as casas melhoradas nos dias seguintes acabam «with
  problems: [BED]».
- O limite do terreno conta terra seca e declive em 48 pontos; não vê lagos acima do mar (a sonda
  também não) nem árvores.
- O levantamento a frio custa uns 25 ms por início com bioma de vila e 110 ms por vila com o nível:
  um `debug isolation 12000` leva perto de um minuto. Chega para o jogo (cada vila calcula-se uma
  vez), mas o mapa de regiões grandes é lento.
- A densidade é a do jogo base (34 vilas em 6 × 6 km na seed 20261220): por decidir se se quer mais.
- Crescer uma capital leva uns 3 s num fio de geração.
- `ExploreClientTests` com `MOST_SECONDS = 240` e a câmara fora do sítio: o cliente parou aos 242 s
  sem a mensagem do teste e o processo ficou preso até ser morto; com 90 s falha com a mensagem em
  144 s. Causa não encontrada.
- O GameTest da vila que se desloca vive dentro de
  `a_generated_villages_level_is_read_from_how_remote_it_stands`: como teste próprio deslocava os
  outros na grelha e fazia falhar os do ferreiro e do padeiro (R0.18).

### 13.10 Uma câmara nascida sem ninguém em casa (2026-12-26/27)

> Pedido do dono: «no bug das vilas use os mapas criados na instancia city must grow no sklauncher».

Em vez de sondas sintéticas, usei os mundos reais do dono em
`~/.sklauncher/instances/city-must-grow/saves`: a seed da `GG` (4167799982467607063, mundo de ruído)
e da `New World` (-4084839468312620396, superplano, já corrigido em 13.9). Lidas as saves com
`nbtlib`/`anvil-parser2` (NBT e regiões `.mca` diretamente, sem abrir o jogo):

| Save | `citymustgrow_villages.dat` | O `.mca` da região |
|---|---|---|
| `GG` | 1 vila (`Vale Grande`, chunk 0,0) | `citymustgrow:founding_hall` no chunk (0,0), 1 peça |
| `GG (1)` | 1 vila (mesma) | idem |
| `GG (2)` (sessão mais recente, 26/12) | **0 vilas** | `citymustgrow:founding_hall` + `citymustgrow:village_way` **geraram mesmo assim**, no chunk (0,-22), 352 blocos a sul do spawn |

A câmara, o sino e os fundadores **existiam no terreno** em `GG (2)`; só nunca viraram "vila" para
o mod. Causa: `DimensionRuntime.detectAroundPlayers()` só procura sinos a
`SettlementScanner.SCAN_RADIUS` (64 blocos) à volta de onde os jogadores **estão**, de minuto a
minuto; não há nenhum scan à volta do spawn nem nada que registe uma `Village` no momento em que o
`FoundingHallPiece` é colocado durante a geração. Uma câmara nascida mais longe do que o costume
(por exemplo, empurrada pelo fosso da secção 13.6, ou por mundos com isolamento maior) fica
"fantasma": sem população, sem comércio, sem entrada no mapa, até um jogador lhe passar perto a pé.
Isto contradiz a própria intenção do commit `69cfd85` ("nascem com a câmara de nível 1").

**Correção:** `FoundingHallPiece.postProcess` já coloca o sino e os fundadores; agora, depois de
colocar tudo o que lhe cabe (contando os `postProcess` por cada chunk que a câmara atravessa, nunca
antes do último), chama o mesmo `DimensionRuntime.detectAround` que um jogador desencadearia, com o
próprio sino como origem. A vila nasce registada no instante em que a câmara nasce, sem depender de
ninguém a visitar.

Uma câmara cujo rectângulo atravessa a fronteira de dois chunks recebe `postProcess` uma vez por
cada lado; detetar cedo de mais fundava a vila com a contagem de gente a meio (a população só é
fixada uma vez, ao fundar-se): daí o contador `chunksPlaced`/`chunksSpanned()` só deixar a deteção
correr na última chamada.

`GeneratedVillageGameTests.aHallGeneratedWithNoPlayerAnywhereNearStillFoundsItsVillage`: uma câmara
gerada longe de tudo, sem ligar nenhum jogador, e a vila aparece já com os seus fundadores. Mutante
(voltar a comentar a chamada à deteção) falha como esperado. Suite: NeoForge correu as 316 provas
inteiras sem falhas; Fabric correu o lote de vilas (95 provas) e a suite unitária (3343 testes) sem
falhas.

Por fazer: a hipótese original ("seeds sem vila nenhuma na origem") continua por reproduzir à letra
num mundo novo — o que os saves do dono mostraram foi uma vila **fantasma**, não uma seed sem
candidato nenhum; fica para confirmar com um jar atualizado se alguma seed ainda fica mesmo sem
candidato depois desta correção.
