# A fórmula das vilas geradas: o crescimento é o gerador

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **aceite** (2026-12-18), com um spike medido (secção 4) e as decisões da secção 6. Liga a
[geração das vilas](geracao-de-vilas.md) (§5, idade) à [história das vilas](historia-das-vilas.md)
(§5, `Fate`).

## 1. O pedido

Uma vila deixada a correr ficou uma cidade grande, com casas, quintas, torre, muralha e caminhos.
O que se quer é encontrar o "X" da fórmula: gerar no mundo, como o Minecraft gera as suas,
**vilas pequenas, grandes ou abandonadas**, mas que funcionem como as que crescem em jogo
(lotes, obras, camas, ofícios, caminhos e muralha conhecidos pela vila).

## 2. A resposta: X é o número de passos do crescimento

A vila viva já é um programa determinístico: a cada decisão escolhe o que construir
(`VillageGrowth`: necessidades, nível, custo) e onde (`LotPlanner`), desenha-o (`VillageDesigns`,
receitas puras) e liga-o à vila (`Footpaths`). Dados a seed, a posição e o terreno, a sequência
de edifícios é sempre a mesma. Portanto:

```
vila(seed, posição, n) = os primeiros n passos de Crescimento(seed, posição, terreno)
```

- **X = n**, o número de passos (cada passo é um edifício novo, uma melhoria ou um troço de
  muralha). Também se pode pedir por nível: n é o primeiro passo em que a vila chega ao nível L.
- **É monótona**: `vila(n) ⊂ vila(n + 1)`. Pequena e grande são a mesma função em pontos
  diferentes. Uma aldeia é o início de uma cidade, e a cidade gerada é a que essa aldeia teria
  feito.
- **Corre sem mundo**: o crescimento é jogado "em seco", dia a dia, com a simulação abstrata da
  vila (a sua gente produz, come, nasce, e paga cada obra). A ordem das obras é a que a vila
  escolheria. A primeira ideia, o crescimento rápido de debug (`FastGrowth`, materiais que nunca
  faltam), dava uma vila só de casas: ver §8.
- **O destino escolhe n**: a cadeia da história (`historia-das-vilas.md` §5) dá o `Fate`, e o
  `Fate` dá o pico de passos e o que aconteceu depois.

| O que o jogador encontra | Como sai da fórmula |
|---|---|
| Aldeia, vila, cidade, capital | `vila(n)` com n até ao nível do `Fate` |
| Vila em declínio | `vila(pico)`, com parte dos lotes gastos (`Decay`, desgaste 1–2) e menos gente do que camas |
| Abandonada ou em ruínas | `vila(pico)` com todos os lotes gastos (desgaste 2–3), sem villagers e sem vila registada até alguém a refundar |

## 3. O circuito fechado

Ninguém guarda a vila gerada: ela **recalcula-se**. A geração do mundo e a adoção chamam a mesma
função pura e obtêm o mesmo resultado.

1. **Geração** (`VillageStructure`): calcula `Crescimento` até n sobre o terreno do gerador de
   ruído (`SiteProbe`: alturas e biomas sem carregar chunks; sem árvores, que só nascem depois).
   Cada edifício passa a ser uma peça com receita, seed e rotação; cada chunk põe a parte que lhe
   cabe, como já faz a câmara fundadora. Os caminhos, os troços de muralha e as pontes também são
   peças.
2. **Adoção** (como `GeneratedHall` faz hoje com a câmara): a vila encontrada recalcula o mesmo
   `Crescimento` e regista cada lote, obra, rotação e frente; o nível, a população (uma pessoa por
   cama, com ofícios pelas oficinas), o stock inicial e a crónica.
3. **Daí em diante é a simulação viva**: a vila continua a crescer (ou a decair) a partir do passo
   n, com as regras de sempre. Não há construção instantânea depois do carregamento.

O que estragar a sincronia (um jogador construir antes da adoção, uma árvore crescer num lote)
é tratado como hoje: o construtor repara o que falta, e um lote que já não serve é abandonado.

## 4. Spike (medido)

Programa de lotes com as medidas reais dos edifícios, do nível 1 ao 6 (74 lotes: câmara, 50
casas, quintas, oficinas, mercado, poço, torres, capela e igreja, quartel, castelo), planeado pelo
`LotPlanner` deste repositório (com o acesso do PR #157). Os caminhos foram assentados à medida que
a vila crescia, como no jogo.

| Terreno | Lotes | Raio (blocos) | Planeamento |
|---|---|---|---|
| Plano | 74/74 | 76 | 77 ms (1,0 ms por lote) |
| Colinas | 74/74 | 80 | 72 ms |
| Costa | 74/74 | 84 | 72 ms |
| Floresta | 74/74 | 77 | 65 ms |

Por nível, em terreno plano: o nível 2 ocupa 31 blocos de raio, o 3 ocupa 35, o 4 ocupa 48, o 5
ocupa 54 e o 6 ocupa 76.

O que isto diz:

- **Cabe**: uma capital de nível 6 ocupa um raio de cerca de 80 blocos. O jogo procura inícios de
  estrutura até cerca de 8 chunks (128 blocos; a confirmar no passo 3), por isso uma cidade inteira é **uma estrutura**.
  Os impérios (várias cidades, `historia-das-vilas.md` §8) continuam a ser um plano de região.
- **É barato**: 70 ms para uma capital, uma vez por estrutura, numa thread de geração. O `/locate`
  e os mapas só pedem o ponto de início (a câmara, como hoje), nunca o crescimento.
- **Os caminhos fazem parte do programa**: sem assentar os caminhos de cada edifício, a vila parou
  em 37–46 lotes e cerca de 52 blocos de raio, porque nenhuma porta chegava à praça a mais de 48
  passos. A vila gerada tem de incluir os caminhos, como a vila viva.
- O spike também mostrou que o PR #157 deixava o planeador 35 a 450 vezes mais lento. Já está
  corrigido nesse PR.

## 5. O que falta para chegar lá

O planeador, as receitas e os caminhos já estão no `core` e são puros. O que não está é a
**orquestração** do crescimento, que vive no `LevelGrowth` (no `common`, preso ao mundo):

- melhorar no sítio (`improve`) e o tamanho mais pequeno (`smallest`);
- a câmara que cresce e a câmara velha que se demole;
- as ruas, os candeeiros, a muralha e os portões;
- o bibliotecário e o cartógrafo que decidem.

Passos, um PR cada:

1. **`core.app.GrowthProgram`** (*feito*, #159): o que a vila faz depois de decidir passa para o `core`:
   - o que a impede de começar (calma, limite de obras, bibliotecário, cartógrafo);
   - erguer num lote novo, melhorar o que está de pé, juntar-se a um vizinho, ou ir para o tamanho
     mais pequeno;
   - retirar a câmara velha.

   O mundo entra por portas: desenhos, obras conhecidas e quem pode trabalhar. O `LevelGrowth`
   passa a chamá-lo. *Pronto quando:* todos os GameTests passam sem mudar e há testes unitários de
   cada caminho.
2. **Ensaio em seco** (*feito*: `GrowthReplay.replay`, §8; afinal com a economia simulada, e não com
   o crescimento rápido): crescimento rápido, sem
   blocos; devolve os passos (lotes, receitas, rotações, caminhos, muralha). *Pronto quando:* a
   mesma seed dá a mesma lista; uma propriedade jqwik confirma que `replay(n)` é prefixo de
   `replay(n + 1)`; e um teste com o conteúdo do mod cresce uma vila do nível 1 ao 6 em terreno
   falso.
3. **A vila gerada é o ensaio**: a `VillageStructure` gera as peças de `replay(n)` para um nível
   fixo na config (por exemplo, o 3), até o passo 4 o tornar sorteado. A adoção regista o mesmo. *Pronto quando:* o teste de
   independência da ordem dos chunks passa, e uma vila gerada adotada tem os lotes e obras que o
   ensaio diz.
4. **n sai do destino**: a cadeia da história (`historia-das-vilas.md` §10, passo 3) escolhe n e o
   desgaste. Inclui as vilas em declínio e abandonadas (`Decay`, passo 4 desse documento).
5. **Villagers e stock** da vila gerada: um por cama, com ofício pelas oficinas; o stock inicial
   pelo nível.

## 6. Decisões

1. **Até onde vai n: até ao nível máximo, por percentagens** (decisão do operador, 2026-12-18).
   *Substituída a 2026-12-20:* o nível já não é sorteado, sai do isolamento lido da seed
   ([geracao-de-vilas.md §11](geracao-de-vilas.md)); o limite do ponto 2 continua.
   Qualquer vila gerada pode ser uma capital; o que muda é a probabilidade. Metas por omissão,
   afináveis no data pack e conferidas por amostragem (`debug history stats`):

   | O que o jogador encontra | Meta |
   |---|---|
   | Nível 1 (aldeia) | 25% |
   | Nível 2 | 20% |
   | Nível 3 | 13% |
   | Nível 4 (com muralha) | 9% |
   | Nível 5 | 5% |
   | Nível 6 (capital) | 3% |
   | Em declínio (qualquer nível, a encolher) | 15% |
   | Abandonada ou em ruínas | 10% |

   Bate com as faixas de `historia-das-vilas.md` §5.4 (45% nos níveis 1–2, 22% nos 3–4, 8% nos
   5–6, 15% em declínio, 10% abandonadas).
2. **Espaçamento: o do vanilla, e o nível limitado pelas vizinhas** (deixado ao critério do
   agente). Fica o `structure_set` `minecraft:villages` (espaçamento de 34 chunks, separação de 8),
   para não mudar a densidade do mundo nem o que os outros mods esperam. Uma vila não passa do
   nível cujo raio é maior do que metade da distância à vizinha mais próxima. Os inícios das
   vizinhas calculam-se pela colocação do vanilla (uma função pura de seed e chunk), sem gerar
   nada. Raios medidos no spike, com folga: nível 1 até 20 blocos, nível 2 até 32, nível 3 até 36,
   nível 4 até 50, nível 5 até 56, nível 6 até 85. Como a separação mínima é de 128 blocos (64 para
   cada uma), qualquer vila pode chegar ao nível 5. Uma capital precisa da vizinha mais próxima a
   pelo menos 170 blocos. Quando o sorteio dá um nível que não cabe, a vila fica no maior que cabe,
   e as percentagens são conferidas já com este limite.
3. **Terreno real e terreno do ruído.** O ensaio vê o terreno sem árvores nem lagos de superfície.
   A adaptação `beard` da estrutura nivela à volta das peças, como hoje faz à câmara, e o que ficar
   estragado repara-se em jogo.

## 7. Riscos

- **O passo 1 é o maior.** O `LevelGrowth` tem mil linhas, e mexer nele mexe em tudo o que cresce.
  Os GameTests de crescimento (dezenas) são a rede de segurança.
- **Determinismo**: o ensaio não pode ler nada que dependa da ordem de geração (o `SimRandom` por
  seed e posição; nada de `HashMap`; o ArchUnit já o garante no `core`).
- **Custo na geração**: 70 ms por capital é medido em terreno falso. Ler o `SiteProbe` custa mais.
  Mede-se no passo 3 com `/locate` e com o voo por um mundo novo.

## 8. O ensaio em seco (passo 2, feito)

`core.app.GrowthReplay.replay(conteúdo, desenhos, sítio, seed, terreno, vizinhas, objetivo)` devolve
os passos da vila, por ordem. Cada passo traz:

- o tipo (`BUILT`, `IMPROVED`, `JOINED`, `RETIRED` ou `WALL`), o edifício, o lote, a planta e a
  rotação;
- os lotes que substituiu;
- o dia e o nível da vila nesse passo;
- os caminhos assentados e a muralha, quando o passo a desenhou.

O objetivo pode ser um número de passos ou um nível, e diz também quantos aliados a vila tem.

**Como corre: a simulação da vila viva, sem mundo.** A cada dia:

1. o dia passa como na simulação abstrata (`StandardSystems`): trabalho, comida, nascimentos e
   colonos do boom;
2. a vila reúne-se e decide (`VillageGrowth`), e ergue o que decidiu (`GrowthProgram`).

A vila nasce como nasce uma vila gerada: 10 fundadores e as provisões de fundação. O que se faz sem
o mundo:

- **Camas**: são as dos edifícios de pé.
- **Guardas**: a partir do nível 3, um em cada quatro habitantes.
- **Muralha**: desenhada (`Walls.outline`) quando uma necessidade a pede; desenhada de novo quando a
  vila cresce para lá dela.
- **Caminhos**: assentados com cada edifício, desde que a vila já assente caminhos. As colunas
  assentadas passam a ser caminho para o seguinte.
- **Aliados**: vêm do objetivo, isto é, do que o mundo à volta diz.
- **Ritmo**: um edifício por dia, de pé no próprio dia. Um construtor ergue uma casa em menos de um
  dia de qualquer forma. Com um passo por dia, `replay(n)` é sempre o início de `replay(n + 1)`.
- **Materiais**: a vila paga cada edifício com o que a sua gente produz, como a vila viva.

**Porque não o crescimento rápido.** A primeira versão usou materiais que nunca faltam, como dizia a
§2. Medido: a vila só fazia casas e quintas, uma por dia, e ficou no nível 2 (447 edifícios em 511
dias, 361 pessoas). O que diversifica a vila viva é a escassez: quando a casa não se paga, tenta a
resposta seguinte. Sem escassez, a necessidade de abrigo ganha sempre. Daí o ensaio pagar os
materiais.

**O bloqueio que o ensaio revelou, e a correção (também na vila viva).** Mesmo a pagar, a vila não
saía do nível 2:

- com o boom de fundação (#155) há sempre quatro colonos a acampar, por isso o abrigo pressiona
  sempre (pontuação de cerca de 70, contra cerca de 3 do armazém e da oficina);
- a casa (cerca de 105 unidades) é a resposta mais barata, por isso a vila gastava o stock numa casa
  sempre que chegava a esse valor;
- e nunca juntava os cerca de 150 da oficina do construtor nem os cerca de 300 do armazém que o
  nível 3 pede.

Isto acontecia igualmente no jogo, desde o #155.

Decisão do operador (2026-12-18): **uma vila que já tem a população do nível seguinte ergue primeiro
o que esse nível pede.** Em `GrowthNeeds`:

- `ready` é verdadeiro quando os requisitos de população do nível seguinte estão cumpridos;
- nesse caso, a necessidade que tem como resposta um edifício pedido pelo nível seguinte
  (`climbing`) passa à frente de todas as outras;
- em `VillageGrowth`, a vila junta para esse edifício (como para a câmara) em vez de fazer outra casa
  entretanto.

Testes: `GrowthNeedsTest`, com três casos novos.

**Medido** (terreno plano, conteúdo do mod, `GrowthReplayTest`):

- **Do nada à capital**: 72 passos e 141 dias, com 51 pessoas.
- **Sequência**:
  1. a câmara ao dia 13;
  2. duas quintas e a oficina do construtor;
  3. o armazém (nível 3) e a muralha ao dia 33;
  4. poço, mercado e casas;
  5. pedreiro e forja (nível 4);
  6. torre de arqueiros, forja de grau 2 e casas melhoradas;
  7. flecheiro (nível 5);
  8. forja de grau 3 (nível 6).
- **Tamanho**: 65 edifícios de pé, num raio de 56 blocos (o spike previa 76), sem lotes sobrepostos,
  sem caminho por cima de um edifício, e 690 colunas de caminho.
- **Colinas com um lago**: chega ao nível 4 com muralha e nada construído na água.
- **Determinismo**: o mesmo mundo e o mesmo sítio dão a mesma vila. Outro sítio ou outra seed dão
  outra vila.
- **Monotonia**: uma propriedade jqwik confirma que `replay(n)` é o início de `replay(30)`.

**Custo, o risco do passo 3.** Uma capital demora 15 a 20 s nesta máquina, contra os cerca de 70 ms
do spike, que não desenhava os edifícios:

| Parte | Tempo |
|---|---|
| Pesar o custo de cada resposta (`units`, que desenha cada tipo com o gerador de estruturas) | ~10 s |
| Erguer (`LotPlanner` e acesso) | ~3 s |
| Caminhos | ~3 s |
| Simulação abstrata | ~1,3 s |

Antes de a `VillageStructure` chamar o ensaio, o passo 3 tem de o tornar barato. Por exemplo:

- um custo por tipo e tamanho em tabela, em vez de desenhar para pesar;
- ou correr o ensaio fora da thread de geração, guardado por seed e sítio.

Também falta ver se uma vila viva, com os mesmos números, dá a mesma ordem que o ensaio: os
GameTests da vila viva continuam a passar, mas ninguém os comparou passo a passo.

O teste corre headless: o conteúdo vem do data pack do mod, os edifícios do gerador de estruturas e o
terreno é inventado. A torre de arqueiros é um template NBT e entra como uma caixa do seu tamanho.

## 9. Ligado à geração do mundo (passo 3, feito)

**O que gera o mundo agora.** A `VillageStructure` do mod lê `grown_to_level` do JSON da estrutura
(1 a 6; as cinco vilas do mod vêm com 3). Quando o chunk faz mesmo a vila, e não quando o jogo só
pergunta onde ela fica (mapas, `/locate`), corre o ensaio com:

- a câmara de fundação já de pé, com o sino lá dentro;
- o terreno que o gerador do mundo dá ali (`NoiseTerrain`, lido de 4 em 4 blocos e interpolado);
- o conteúdo carregado.

Daí saem as peças da estrutura:

- `GrownBuildingPiece`: um edifício por cada lote que fica de pé no fim, com a sua receita e a sua
  rotação;
- `VillageWayPiece`: os caminhos, em terra batida, e tábuas onde a coluna é água.

Cada chunk coloca a sua parte. A colocação dos blocos (`BlueprintBlocks`) é a mesma da câmara.

**Adoção.** A vila que nasce no sino lê as peças da sua estrutura (`GeneratedHall.adopt`). Fica com
cada edifício como obra sua (lote, receita, rotação), para os reparar e melhorar, e começa no nível
a que o ensaio chegou.

**Pátio da câmara.** Uma vila que nasce com a câmara no centro tem a praça dentro da câmara, onde
nenhum caminho entra, e o planeador de lotes respondia `NO_ROOM` a tudo. Por isso a vila nasce com
um pátio: uma faixa de caminho com 2 de fundo e a largura da praça, à frente da porta. Esse pátio é
o primeiro caminho que a estrutura assenta.

**Custo.** Pesar as necessidades usava o desenho exato do próximo lote, com uma seed nova de cada
vez. Passou a usar o desenho típico do tipo para a paleta (`VillageDesigns.typical`), desenhado uma
vez, com o custo guardado em `GrowthCosts`. A vila viva usa a mesma regra.

| Medida | Antes | Agora |
|---|---|---|
| Capital do zero (terreno plano) | 15–20 s | ~4 s |
| Vila de nível 3 no mundo do GameTest | — | ~0,7 s, 4 edifícios + câmara |

**Verificado (headless).**

- `GrowthReplayTest`: uma vila nascida com a câmara cresce até ao nível 3 sem refazer a câmara.
- GameTest `a_generated_village_grows_to_the_level_of_its_data_pack_and_is_taken_as_it`:
  - num sítio longe, a vila cresce até ao nível 3 com armazém e oficina do construtor;
  - nenhum edifício se sobrepõe a outro, e cada chunk coloca a sua parte;
  - a vila adotada fica no nível 3, com todos os edifícios no seu plano.

**Por ver.**

- Num mundo real: o mundo do GameTest é plano.
- No NeoForge.
- Se a adaptação do terreno da estrutura (`beard_thin`) chega para os edifícios em encosta.
- Se a geração fica lenta em níveis altos: 3 é o valor seguro; uma capital ainda leva segundos por
  vila.
- Nível 3 dá uma vila pequena (só 4 edifícios além da câmara, sem casas novas). Para se parecer com
  uma vila vanilla de 10 a 20 edifícios, talvez seja melhor crescer por passos e não por nível.

## 10. Pendente (para depois)

Estado em 2026-12-18. As PRs #160 (ensaio em seco) e #161 (passo 3, empilhada sobre a #160) estão
abertas.

**Decisão em aberto: quanto cresce uma vila gerada.** Com `grown_to_level: 3`, o ensaio só
acrescenta 4 edifícios à câmara (2 quintas, a oficina do construtor e o armazém) e nenhuma casa
nova: 10 pessoas e 5 camas. Uma vila vanilla tem 10 a 20 edifícios. Há três opções:

- crescer por número de passos (por exemplo `grown_steps`), em vez de por nível;
- subir o nível: o 4 ou o 5 dão uma vila com casas, mas custam segundos por vila;
- variar por seed: aldeias pequenas e vilas grandes no mesmo mundo.

**Por verificar.**

- Uma vila gerada num mundo real com relevo: o mundo do GameTest é plano.
  - Ver se a adaptação do terreno (`beard_thin`) e o enchimento até 12 blocos sob o chão chegam em
    encosta.
  - Ver se os caminhos assentam bem no terreno final: são lidos do heightmap `WORLD_SURFACE_WG`.
- NeoForge: as duas peças novas estão registadas, mas os GameTests nunca correram no NeoForge.
- O tempo de geração com muitos jogadores a explorar: o ensaio corre na thread de geração.
  - Nível 3: cerca de 0,5–0,7 s por vila.
  - Capital: cerca de 4 s.
  - Se pesar, correr o ensaio fora da thread de geração, guardado por seed e sítio.
- Se a vila viva, com os mesmos números, constrói pela mesma ordem que o ensaio: ninguém os comparou
  passo a passo.

**Possível bug na vila viva (não confirmado).** Uma vila gerada com `grown_to_level: 1`, ou uma das
gravações anteriores a esta mudança, tem o centro (o sino) dentro da câmara. A praça fica lá dentro,
onde nenhum caminho entra, e no ensaio isso dava `NO_ROOM` a tudo. O ensaio resolve-o com o pátio da
câmara, que a estrutura assenta como caminho. Falta ver se uma vila viva nascida só com a câmara
cresce no jogo. Se não crescer, o `LevelGrowth` deve assentar o mesmo pátio ao adotar a câmara.

**Desempenho que sobra.** Depois da cache de custos (`GrowthCosts`), o que mais pesa numa capital é:

1. erguer (`LotPlanner` e o acesso);
2. os caminhos;
3. a simulação abstrata.

Medir com JFR antes de otimizar.

**Flakes conhecidos dos GameTests (R0.18).** Passam na corrida seguinte:

- `a_debug_command_raises_the_wall_at_once_in_the_style_of_any_level`;
- `a_piece_of_the_wall_taken_down_leaves_the_ground_whole_and_nothing_lying_about`;
- `the_cartographer_walls_the_village_and_leaves_its_ways_open`;
- `bell_with_beds_becomes_named_village`;
- `a_caravaneer_*`;
- `a_villages_first_days_are_a_truce_from_the_monsters_of_the_night` (visto uma vez nesta série).

