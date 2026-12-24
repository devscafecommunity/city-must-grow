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

### Feito na parte B

- **Artesãos de oficina** (`common/craft/WorkshopLife`): um villager cujo local de trabalho é uma
  estação de uma oficina da vila é o artesão dela. Em horas de trabalho (2000–9000 do dia) anda entre
  a estação e os pontos do pátio (`WORK_SPOT`); onde chega, trabalha: vira-se, mexe o braço e ouve-se
  o som de trabalho do seu ofício. Quem trabalhou na oficina hoje é um dos artesãos do dia.
- **Cadeias de oficina** (`Chain.workshop`): só os artesãos do dia fazem os bens da oficina, um lote
  cada (ou dois). Mais grau = mais uma estação = mais um artesão. As 11 cadeias enviadas:

  | Oficina | Ofício | Faz |
  |---|---|---|
  | Forja | ferramenteiro | machado, picareta e enxada de ferro |
  | Forja | armeiro de armas | espada de ferro |
  | Forja | armeiro | peitoral de ferro |
  | Cabana do flecheiro | flecheiro | flechas (8 por lote, 2 lotes) |
  | Oficina do pedreiro | pedreiro | 4 pedras → 3 tijolos de pedra |
  | Quinta | pastor / talhante / curtidor | lã; carne e couro; peitoral de couro |
  | Casa do pescador | pescador | bacalhau |

- **O que a vila faz com isso**:
  - um lenhador, mineiro ou agricultor ator leva do stock a ferramenta de ferro do seu ofício; com
    ela cada carga traz metade a mais; gasta-se em 24 cargas e volta a de pedra;
  - um arqueiro que tira flechas do stock da vila atira com metade da espera;
  - quem pega em armas leva do stock o peitoral de ferro (sobre o de malha ou couro) e a espada de
    ferro (sobre a de pedra ou madeira);
  - a pedra cortada paga o dobro em pedregulho nas obras (`Payment.CUT_STONE`).

Limitações: o vanilla continua a mandar o villager para a sua estação; o empurrão para os pontos do
pátio é de 10 em 10 segundos, por isso nem sempre se vê. Os artesãos vistos não são guardados: depois
de reiniciar o servidor só contam a partir do dia seguinte. Nada visto num mundo real.

### Correção (2026-12-24): o alcance do ofício não cobria a vila

Reparo do dono do projeto: «ago que esta faltando os villagers tem pouca interacao pois eles somen
entao quando voce quer achar um ferreiro voce nunca consegue porque ele nunca esta na sua oficina
mesma coisa para quase todos os outros villagers».

- **Causa**: `Lodgings` (`common/actor`) reivindica cama, estação e sino do mesmo jeito que um
  villager vanilla, dentro de `REACH` blocos de onde a pessoa está, e `REACH` ficou em **48** — o
  alcance de aldeia do próprio vanilla. As avenidas (decisão `forma-das-vilas`) alargaram as vilas: a
  capital de nível 6 mede até 123×131, diagonal **~180 blocos**. Uma pessoa cuja casa nasce de um lado
  nunca chega aos 48 blocos da forja do outro lado: fica sem ofício, e sem ofício nunca vai à
  oficina — é a causa de «ele nunca está na sua oficina».
- **Correção**: `REACH` passa para **200** (cobre a diagonal medida com folga). Único número tocado;
  a cadência da procura (`LOOK_EVERY = 40`) e a lógica ficam como estavam.
- **Testes** (`RoutineGameTests`): um artesão a 52 blocos da sua oficina (acima do alcance antigo de
  48, dentro do novo de 200) ainda a reivindica, em menos de 5 s reais.
- Limitação: uma caixa de GameTest tão larga quanto a diagonal de uma vila real (~140+ blocos) nunca
  terminou um tick no ator que lá nasce (ficava com `tickCount` preso a 0, nunca simulado); o teste
  prova só a travessia do alcance antigo, não a diagonal inteira medida.
- Limitação: o mesmo `REACH` serve a cama, a estação e o sino; não há um alcance por lote. Uma vila
  maior do que o medido (bairros e terraplanagem, por fazer) pode voltar a precisar de mais.

### Feito na parte C

- **Obras em paralelo** (`BuilderSlots`): uma vila faz `1 + mesas` obras de cada vez, sendo `mesas`
  as mesas do construtor das suas oficinas do construtor em pé (uma oficina do grau n tem n). Só
  edifícios novos sobem lado a lado: uma melhoria, uma junção, uma reparação ou uma demolição é uma
  obra sozinha — começa só sem nada em curso, e nada começa ao lado dela.
- `Village` guarda a lista das obras (`constructions()`); `construction()` é a mais antiga, ou a que
  está a ser acabada (`focus`), por isso o código que acaba uma obra continua a ler "a obra da vila".
  `isUnderway(lot)` diz se um lote ainda não está de pé (qualquer das obras). Gravado: a primeira em
  `construction`, as outras em `parallel_works` (mundos antigos carregam sem elas).
- **Um construtor por obra** (`LevelBuilders.crew`): o construtor da vila na primeira; nas outras,
  primeiro quem foi escolhido nas mesas, depois os que já tinha, depois outros construtores da vila,
  depois um villager que a vila dispensa, senão um mandado vir de fora. Cada um fica na obra que
  começou.
- **Escolher na mesa**: usar a Mesa do Construtor agachado escolhe o próximo habitante adulto da
  vila sem outro ofício (ou já construtor) como construtor daquela mesa; depois do último, ninguém (a
  vila escolhe). A mensagem diz quantas obras a vila faz de cada vez. Guardado por mesa
  (`BuildersTablesSavedData`).

Limitações: a vila decide uma obra por conselho (uma vez por dia, ou quando o stock chega para o que
esperava), por isso as obras paralelas enchem-se ao longo de dias. A vigilância de obra parada só
olha para a primeira. Os construtores a mais ficam atores quando já não há obra para eles. Nada
visto num mundo real.

## Ordem de entrega

A. Famílias e graus, desenhos próprios, melhoria no lugar, árvore de necessidades.
B. Trabalho físico nos pontos do pátio e produção por grau.
C. Obras em paralelo e a escolha do construtor na mesa.

Cada parte é uma PR empilhada sobre a anterior.
