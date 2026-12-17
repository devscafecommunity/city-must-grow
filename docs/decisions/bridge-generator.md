# Gerador de pontes: convenção vertical, travessia e graus

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **implementado** (gerador `bridge` v1, `core.structure.BridgeGenerator`) e **ligado às estradas
entre vilas** (`core.app.RoadBridges`, ver [integracao-dos-geradores.md, passo 5b](integracao-dos-geradores.md)).

## 1. Contexto

Quando a vila liga duas vilas por estrada, o `RoadPlanner` aceita atravessar água numa ponte curta
(`Settings.maxBridge`, 8 colunas de água seguidas; `RoadGround.Ground.WATER`). Hoje o
`LevelRoads` "faz a ponte" pondo tábuas de carvalho à superfície da água, coluna a coluna. Para a
cidade parecer crescer, uma ponte tem de ser uma estrutura a sério, que melhora com o nível da
vila, como as casas.

## 2. Decisão

Uma ponte é mais uma estrutura gerada, com o mesmo caminho das casas: `StructureRecipe` →
`Grid` de papéis → `Palette` → `Emission`. A receita lê-se assim:

| Campo     | Na ponte |
|-----------|----------|
| `width`   | o vão ao longo da travessia: o rio mais os encontros nas duas margens |
| `depth`   | a largura da ponte, guardas incluídas: 3 a 7 (a grande, 6 a 7) |
| `floors`  | o **grau**: 1 = madeira, 2 = pedra com arcos, 3 = ponte monumental |
| `beds`    | tem de ser 0 |

A travessia corre sempre ao longo de x, da margem oeste (`x = 0`) para a leste; a frente do plano
é `EAST`. Quem a colocar no mundo roda o plano, como faz com qualquer blueprint.

### 2.1 Convenção vertical: o zero é o leito do rio

`y = 0` é a camada do bloco de topo do **leito**. A água tem uma altura fixa, sem parâmetro:
ocupa `y = 1..2` (`WATER = 2`), e o bloco de topo das margens está em `y = 3` (`BANK`), um acima da
água. Escolhemos o leito, e não a margem, porque:

- a grelha não tem coordenadas negativas, e os pilares e postes têm de assentar em alguma coisa
  dentro dela; com o zero no leito, o validador de suporte (`VoxelValidator`) vê-os assentes na
  camada de baixo, como vê as paredes de uma casa;
- os arcos precisam de espaço debaixo do tabuleiro, e esse espaço fica todo dentro da grelha.

Os pés dos pilares e dos postes em `y = 0` são **fundações**: onde o leito real for mais fundo, o
construtor prolonga-os para baixo até ao firme. Debaixo das rampas, a margem é `GROUND` até
`y = 3`: terra a completar onde faltar (aterro), como num lote.

**A grelha nunca põe água.** Todas as células que devem ter água (debaixo dos arcos, entre os
cavaletes) são `OUTSIDE`: ficam como o rio as tem. O teste `the_river_is_left_to_flow` garante que
nenhuma célula do rio até `y = 2` é `CLEAR` (ar, que esvaziaria o rio) nem terra.

### 2.2 Os topos encontram a margem

Cada ponta é um patamar de pavimento ao nível da margem (`y = 3`), depois uma escada de degraus
(`STEP` na madeira, `MASONRY_STAIR` na pedra) até ao tabuleiro, cada degrau assente em pedra sobre
a margem, e por fim a coluna do encontro, uma parede de pedra do leito ao tabuleiro, virada ao rio.

### 2.3 A travessia é verificada à parte

O `VoxelValidator` verifica caminhos da porta até às camas, e chama "entrada" a uma porta inteira.
Uma ponte não tem porta nem camas: se lhe déssemos âncoras `ENTRANCE` nas pontas, o validador
acusava porta partida e fuga de ar. Por isso:

- o gerador corre o `VoxelValidator` sem agentes (só suporte e integridade);
- e corre a sua própria verificação, `BridgeGenerator.crossable`, para aldeão e jogador: partindo
  do patamar da margem oeste, a um passo de subida ou a uma queda de cada vez, chega-se ao
  patamar da margem leste. Só conta o que está dentro da grelha (o rio não leva ninguém), e o topo
  de um muro de guarda (`PARAPET`, bloco e meio de alto) não é chão.

As lanternas ficam como âncoras `LIGHT`.

## 3. Os graus

1. **Madeira (cavaletes).** Tabuleiro de tábuas (`DECK`) a `y = 6`, sobre longarinas (`BEAM`) nas
   bordas e no meio, cavaletes de postes de tronco (`POST`) assentes no leito a cada 3 ou 4 colunas
   (pela semente), com viga de chapéu e escoras de joelho. Guarda de vedação (`RAIL`) com um poste
   sobre cada cavalete e lanterna em postes alternados, nos topos e ao pé de cada escada.
2. **Pedra com arcos.** Arcos de volta perfeita (segmentados a partir de vão 7, flecha máxima 3),
   em número ímpar quando o comprimento deixa, de vãos iguais a ±1, simétricos. Pilares de 3 com
   talhamar (`MASONRY` no bico, `MASONRY_STAIR` dos lados e um chapéu inclinado), anel do arco em
   `DRESSED` com os rins em `CORBEL`, tímpanos em `MASONRY`, cornija de `CORBEL` sob as guardas
   (`PARAPET`), pilaretes `DRESSED` com lanterna sobre os pilares (todos ou alternados, pela
   semente) e ao pé das escadas. Pavimento `PAVING`.
3. **Ponte monumental.** Pelo menos três arcos de volta perfeita, o do meio (ou os dois do meio)
   dois mais largo. Os pilares sobem como contrafortes até ao tabuleiro e abrem **refúgios** no
   passeio, com um poste de candeeiro na guarda de cada um. Guardas sobre a face do arco, faixa
   `DRESSED` e cornija de `CORBEL`. Onde as margens têm espaço (e a semente quer, 2 em 3), uma
   **porta** em cada topo: dois pilares de pedra, lintel `DRESSED` e telhado de madeira (`ROOF`)
   com beiral para todos os lados.

Em todos os graus a pedra é misturada: o papel novo `WEATHERED` (pedra musgosa: `mossy_cobblestone`
/ `mossy_stone_bricks`; no deserto `smooth_sandstone`) aparece em metade da alvenaria até ao nível
da margem e numa em oito acima.

O vão mínimo de cada grau (a largura da receita) é 9, 11 e 27; o máximo é 48. A largura do rio
é a receita menos os dois encontros: 4 por lado na madeira, `deck - 2` na pedra (mais 4 com porta).

## 4. Fora deste passo (feito depois, no passo 5b da integração)

- Ligar ao `RoadPlanner`/`LevelRoads`: medir o rio, escolher grau pela vila, rodar e colocar. **Feito**
  por `RoadBridges`.
- O construtor ainda não prolonga fundações para baixo nem trata `GROUND` acima da camada de baixo.
  **Feito** pelo adaptador: as fundações são obras do mesmo bloco por baixo de cada pé até ao leito real,
  e o `GROUND` é aterro a qualquer altura (`LevelRoadWorks`).
- Profundidade de água fixa: um rio mais fundo pede pilares mais compridos (ver 2.1), não outra grelha.
