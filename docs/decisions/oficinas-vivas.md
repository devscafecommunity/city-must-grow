# Oficinas vivas: famílias, graus, produção e a Mesa do Construtor

Estado: aceite (2026-12-17, Pedro Kaleb). Substitui as "dez oficinas" de `integracao-dos-geradores.md`.

## Problema

As dez oficinas dos ofícios (#142) são a mesma casa com outro pátio: só a estação e uns adereços as
distinguem. Um villager usa a oficina como no vanilla — um sítio onde está a mesa. A Mesa do
Construtor abre o livro da vila mas não controla nada; a vila faz uma obra de cada vez.

## Decisões

### 1. Famílias de oficina, cada uma com graus

Uma oficina pertence a uma **família** (`Workshop`) e tem um **grau**. O número de famílias e o de
graus de cada uma não têm limite fixo: uma família diz as suas estações, uma por grau, e o seu
desenho (`WorkshopDesign`). Começamos com seis famílias de três graus:

| Família | Grau 1 | Grau 2 | Grau 3 |
|---|---|---|---|
| Oficina do Construtor | mesa do construtor | +mesa (2 construtores) | +mesa (3) |
| Forja | mesa de ferreiro (ferramenteiro) | +mó (armeiro de armas) | +alto-forno (armeiro) |
| Flecharia | mesa de flecheiro | +mesa, carreira de alvos mais longa | +mesa |
| Canteiro | cortador de pedra | +cortador | +cortador |
| Quinta | tear (pastor) | +defumador (talhante) | +caldeirão (curtidor) |
| Cabana do Pescador | barril | +barril, pontão mais longo | +barril |

Cada grau é um edifício (`forge`, `forge_2`, `forge_3`, …) ligado ao seguinte por `upgrades_to`:
sobe **no mesmo lote, a mesma casa crescida** (`VillageDesigns.grown`), pelo sistema de melhoria que
as casas já usam. O grau é o `floors` da receita do gerador. A árvore de necessidades pede o grau
seguinte quando o anterior está em pé e a vila tem população/nível para ele.

Cada família tem o seu pátio desenhado por grau — a forja tem forno de pedra com chaminé, bigorna
debaixo de um telheiro e uma pia de têmpera; a flecharia uma carreira de alvos; o canteiro blocos
por talhar e um guindaste; a quinta um curral e um alpendre; o pescador um pontão sobre a água. O
gerador valida tudo (nada no ar, beiral em todos os telhados, cada estação e ponto alcançável).

### 2. Produção ligada à vila (`WORK_SPOT`, cadeias)

O artesão trabalha fisicamente: anda entre a estação e os pontos do pátio (`Anchor.Kind.WORK_SPOT`:
a bigorna, os alvos, as pilhas de pedra) durante o dia de trabalho. A produção da vila depende de
haver oficina, do seu grau e do artesão lá:

- Forja → ferramentas que os atores gastam (machado, picareta, enxada) e armas/armadura para a
  defesa;
- Flecharia → flechas para os vigias;
- Canteiro → pedra cortada que baixa o custo de pedra das obras;
- Quinta → lã, carne, couro.

Mais grau = mais lotes por dia (uma estação a mais = um artesão a mais).

### 3. A Mesa do Construtor controla as obras em paralelo

Cada mesa do construtor em pé numa oficina do construtor dá **+1 obra simultânea**, com o seu
construtor. Na mesa o jogador escolhe que habitante é o construtor dela. Sem oficina, a vila
continua com uma obra de cada vez (o construtor de sempre).

### Feito na parte A

- `Workshop` (família, estações por grau, desenho), `WorkshopDesign`, `WorkYard` (o pátio em
  coordenadas próprias: fila 0 a vedação, a última sob o beiral), `Designs` (os seis pátios),
  `WorkshopGenerator` v3 (o grau é o `floors` da receita; a mesma semente dá a mesma casa em todos os
  graus).
- `Grades`: um edifício `<família>_<n>` é o grau `n` da família; um grau mais alto conta pelos mais
  baixos em `built.`/`buildings.` (uma vila com `forge_3` tem uma `forge`) e na escada das
  necessidades.
- 18 edifícios (6 × 3), cada grau um nível de vila acima do anterior; a necessidade "trades" pede o
  primeiro grau de cada família e depois os seguintes, por população.
- Os edifícios antigos `butcher`, `toolsmith`, `shepherd`, `armorer`, `weaponsmith`,
  `leatherworker` deixam de existir (ficam na Quinta e na Forja); os níveis 4–6 pedem `forge`,
  `forge_2`, `forge_3`.
- Papéis novos: `ANVIL`, `CHAIN`; âncora nova `WORK_SPOT` (o validador exige que se chegue a ela).

![As seis famílias nos três graus, 11x14, semente 3](img/oficinas-vivas.png)

Limitações: o pátio tem sempre a mesma profundidade em todos os graus (para a oficina crescer no
mesmo lote, a mesma casa); a casa é a de sempre — a família vê-se no pátio. Nada visto num mundo
real.

## Ordem de entrega

A. Famílias e graus, desenhos próprios, melhoria no lugar, árvore de necessidades.
B. Trabalho físico nos pontos do pátio e produção por grau.
C. Obras em paralelo e a escolha do construtor na mesa.

Cada parte é uma PR empilhada sobre a anterior.
