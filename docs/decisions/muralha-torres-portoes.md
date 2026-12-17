# Muralha com portões e torres: os geradores `gatehouse` e `wall_tower`

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **mecanismo de geração implementado** (geradores, testes, registo em `Structures`) e **ligado
ao muro**: o cartógrafo levanta torres e portões no muro de pedra (`WallPieces`), ver
[integracao-dos-geradores.md, passo 4](integracao-dos-geradores.md#passo-4-torres-e-portões-no-muro-feito),
que diz também onde a implementação difere da secção 3.

## 1. Contexto

O muro da vila já existe como sistema (`core/defense`): `Walls.outline` traça o anel, `WallPlan`
diz onde e quão alto se constrói, `WallPosts` onde ficam os arqueiros. É uma paliçada de cercas
numa vila (nível `TOWN`), depois pedregulho (`WALLED_TOWN`) e tijolo de pedra (`CITY`), em blocos
inteiros com `RAMPART` = 4 de altura e o topo caminhável, aberto `GATE_WIDTH` = 3 onde cruza as
linhas cardeais e os caminhos, com escadas para subir.

Faltam as peças que fazem de um muro uma *muralha*: portões com torres e torres ao longo do muro.
Esta fase acrescenta só o **mecanismo de geração** dessas peças, como estruturas `Grid` no pacote
`core/structure`, ao lado do `HouseGenerator`.

## 2. O que foi feito

| Tipo | Classe | Tamanhos | `floors` | Camas |
|---|---|---|---|---|
| `wall_tower` | `WallTowerGenerator` (v1) | 7 a 11 por lado | 1 a 3 andares acima do adarve | 0 |
| `gatehouse` | `GatehouseGenerator` (v1) | largura 7 a 23, profundidade 15 a 23 | 1 a 2 andares acima do passadiço | 0 |

O desenho comum (fuste, escada em caracol, seteiras, base em talude, telhado, coroa) está em
`Towers` (package-private). Papel novo: `Role.SHINGLE` (`x`), o bloco inteiro da madeira do
telhado debaixo de cada degrau de um telhado íngreme (pináculo); custa o mesmo que as tábuas.

### Convenções de orientação (o contrato com o muro)

- O muro corre **norte–sul (ao longo de z)** pela coluna do meio das torres. A **largura** da
  receita é *através* do muro, a **profundidade** *ao longo* dele. O campo fica a oeste, a vila a
  leste. Para outra orientação, a vila roda a planta ao colocá-la.
- Os andares têm a altura do muro (`STOREY` = `RAMPART` = 4): o primeiro sobrado fica ao nível do
  adarve. As **portas para o adarve** são âncoras `ENTRANCE` em `y = RAMPART + 1`, viradas a norte e
  a sul, na coluna do muro (`WallTowerGenerator.walkDoors(plan)` devolve-as, para os dois tipos).
- De cada porta até à borda da grelha corre um **toco de muro** com `RAMPART` de altura, do
  material do muro do nível (troncos na paliçada, pedregulho, tijolo de pedra). As colunas do muro
  da vila continuam a partir da borda da grelha.
- A **porta ao pé** fica sempre do lado da vila (leste). Numa torre `front` é leste; num portão
  `front` é oeste (a saída).

### `wall_tower`

Fuste quadrado de 5 a 9 (o maior ímpar que cabe com um beiral à volta; o resto é terreno), que
sobe de um a três andares acima do adarve. Escada em caracol encostada às paredes, do chão ao
último andar, escolhida entre as que deixam chegar às duas portas do adarve (pela semente).
Seteiras de vidro (no rés-do-chão só para o campo), talude de degraus de pedra, candeeiros junto à
porta. O material segue o *tier* da paleta: madeira (aldeia) = pé de pedra até ao adarve e depois
tábuas entre cunhais de tronco com cinta de tronco; pedra/tijolo = alvenaria com cunhais e cornija
de pedra aparelhada (o tijolo acima do pé), às vezes com o último andar em enxaimel. Remate:

- `EAVES`: pináculo íngreme (2 de subida por célula) com beiral a uma célula das paredes, sobre
  mísulas; nunca rente à parede.
- `CROWNED` (só pedra/tijolo, pela semente): coroa de merlões sobre mísulas e o pináculo a nascer
  logo atrás do parapeito (o beiral é a própria coroa).
- `FLAT` (paletas de deserto): terraço com a mesma coroa.

### `gatehouse`

Duas torres quadradas (as de cima) ladeando uma **passagem de `GATE_WIDTH`** pavimentada, livre em
toda a largura com pelo menos 2 de altura (3 no meio: o arco tem mísulas nos cantos). Por cima, uma
sala ao nível do adarve que liga as duas torres (o adarve atravessa o portão) e, no telhado, um
passadiço ameado. Do lado do campo o arco recua uma célula entre as torres e o parapeito do
passadiço avança sobre mísulas por cima dele (ideia de matacães). As torres sobem 1 ou 2 andares
acima do passadiço, com o remate da torre.

**Portões e aldeões.** Os aldeões não abrem portões (`AgentProfile` trata `GATE` como porta, mas no
jogo não é assim). Por isso a passagem fica sempre **livre** e as folhas do portão (`GATE`) estão
abertas, encostadas às faces das torres do lado do campo, fora do caminho. Fechar o portão de noite
seria uma regra da defesa (trocar blocos no mundo), não do desenho.

### Validação

Tudo passa no `VoxelValidator` (VILLAGER e PLAYER): apoio, portas inteiras, vedação a partir de
todas as portas (as seteiras são vidro; o passadiço e as coroas ficam do lado de fora de portas),
pé-direito. Os testes verificam ainda, com um caminhante próprio que não abre portões: a passagem
atravessa-se de ponta a ponta; do pé de cada torre chega-se às portas do adarve, à sala, ao
passadiço e ao último andar; o adarve entra por uma torre e sai pela outra. Há *goldens* em
`core/src/test/resources/structure/golden/generated_{wall_tower,gatehouse}_v1_*.txt`.

## 3. Como o `Walls` deve colocá-los (feito, com as diferenças do passo 4 da integração)

1. **Portões onde o muro já abre.** Cada abertura de `GATE_WIDTH` (linhas cardeais e caminhos) é
   o eixo de um `gatehouse`: a passagem centra-se na abertura e a profundidade da receita corre ao
   longo do muro. As colunas do anel dentro da grelha do portão (as torres e os tocos) saem do
   `WallPlan` — o portão constrói-as. As duas pontas da grelha encostam às colunas seguintes do anel.
2. **Torres a cada N colunas.** Uma `wall_tower` a cada ~24 colunas de troço reto
   (3 × `WallPosts.SPACING`), sempre nos cantos (onde o traço vira) e nunca a menos de 8 colunas de
   um portão. Também aqui o anel salta as colunas dentro da grelha da torre.
3. **Só em troço reto.** O gerador desenha o muro reto pela torre; num canto, rodar a torre para o
   troço mais longo e deixar o outro entrar pela face (uma porta a mais, a resolver nessa altura),
   ou pôr a torre só onde os dois lados são retos por pelo menos meia grelha.
4. **Altura.** O `WallPlan` sobe colunas para manter o adarve contínuo numa encosta (até
   `MAX_RAISE`). As estruturas assumem terreno plano: nivelar o lote ao `floor` da coluna do muro no
   eixo da estrutura e só aceitar o lugar se as colunas vizinhas tiverem o topo a ±1 do adarve da
   estrutura (`floor + RAMPART`); senão, saltar para a posição seguinte.
5. **Nível da vila.** O *tier* da paleta vem de `Palettes.Tier.of(level)` (madeira até 2, pedra até
   4, tijolo daí para cima), enquanto o estilo do muro vem de `Walls.styleFor` (paliçada em `TOWN` = 3).
   Para a peça condizer com o muro, usar a paleta pelo estilo do muro: paliçada → *tier* madeira,
   `STONE` → pedra, `BRICK` → tijolo. Com paliçada (1 de altura) as portas do adarve dão para o
   toco de troncos: a torre de madeira é o "paiol" da paliçada; quando o muro subir de estilo, a
   torre é refeita pela receita nova (como as casas que crescem).
6. **Escadas do muro.** Com torres, as escadas do `WallPlan` deixam de ser precisas onde há uma
   torre ou um portão a menos de `STAIR_SEARCH` colunas: sobe-se por dentro da torre.
   `WallPosts` deve contar as portas do adarve como cabeças de escada.
7. **Postos.** Os arqueiros podem usar o passadiço dos portões (`GatehouseGenerator.WALKWAY`) e o
   último andar das torres como postos.

### O pano de muro entre as peças (`feat/muralhas-com-forma`)

O playtest achou o muro "super básico": uma fiada de um bloco de espessura, toda do mesmo bloco.
Sem mudar o traçado nem o passadiço:

- **Ameias** (`WallPlan.battlements`): em cada célula de fora do anel ao lado de uma coluna a
  construir, penduradas do topo: uma mísula (escada invertida, costas para o muro) ao nível do
  último bloco do muro, o parapeito ao nível do passadiço e, em células alternadas, um merlão. Nos
  cantos de fora, um bloco inteiro fecha o entalhe. Não há ameias sobre portões, água nem nas
  células das torres e portões. O cartógrafo pendura-as depois das colunas e das escadas, a um
  item por bloco; contam como colunas do muro (desmontadas com o resto, o material volta ao stock).
  Um arqueiro no passadiço fica atrás de um parapeito e dispara pelas aberturas entre merlões.
- **Desgaste** (`Walls.weathering`): as fiadas entre o pé e o passadiço ganham musgo (pedra: um
  bloco em cinco; tijolo: um em oito) e rachas (tijolo: um em oito). É um hash da posição, não
  sorte, por isso o mesmo muro tem sempre o mesmo aspeto. O pé e o passadiço ficam inteiros.
- **Paliçada de troncos**: dois troncos de carvalho de pé (antes era uma vedação de um bloco de
  altura) e, em colunas alternadas, uma estaca (um poste de vedação) cortada dos mesmos troncos.
  Custa dois troncos por coluna. A paliçada antiga é refeita no sítio.

## 4. Limitações conhecidas

- Torres só quadradas (cunhais aparelhados, sem cantos chanfrados/redondos) e só no eixo do muro.
- A coroa e o terraço das torres não são acessíveis (só o passadiço do portão o é): uma saída para o
  topo precisaria de uma casinha de escada com porta para não abrir a vedação.
- Seteiras são vidraças de 1×2 (as seteiras abertas abririam a vedação do validador).
- O renderizador de pré-visualização desenha muros de pedra (`*_wall`) e portões como cubos
  inteiros: no jogo os merlões intermédios do passadiço e os candeeiros são postes finos.
- Sem custo verificado num intervalo de preço (`ShippedContentTest` só cobre casas); todos os
  blocos usados já têm preço em `material_cost`.

## 5. Decisões em aberto (fechadas por default)

- **Portão sempre aberto.** Default: sim; fechar de noite fica para a defesa.
- **Distância entre torres.** Default: ~24 colunas e nos cantos (secção 3.2).
- **Paleta pela muralha ou pelo nível.** Default: pelo estilo do muro (secção 3.5).
