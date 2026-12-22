# Interiores mobilados

> Pedido (2026-12-22): depois de ver as folhas em camadas da ferramenta de pré-visualização
> (`minetest/tools/render_layers.py`), que mostravam quartos vazios (duas camas em cima, uma escada e
> uma tocha em baixo), a resposta foi: «mobila-os melhor». Este registo é a passagem dos INTERIORES.
> O volume exterior fica para a passagem seguinte.

## O que se decidiu

Uma única passagem partilhada, `core.structure.Furnishing`, corre depois de paredes, portas, escadas,
camas e luzes estarem assentes. Encontra as divisões (o chão fechado atrás das portas, `Indoors.of`, uma
divisão por nível e por troço de chão que se anda sem passar uma porta) e mobila cada uma pelo que ela
é, em ARRANJOS pequenos que se leem como uma coisa só, encostados às paredes e nos cantos.

| Edifício | Divisão | Arranjos |
|---|---|---|
| Casa | rés-do-chão (sala/cozinha) | lareira diante da chaminé, com a sua pedra por cima (forno fechado sob uma coifa onde o telhado é plano), mesa com bancos encostada à parede e um vaso ou uma lanterna em cima, arca + mesa de trabalho num canto com uma prateleira por cima, tapete diante da mesa |
| Casa | quarto (onde há camas) | arca aos pés de cada cama (mesa de cabeceira onde não cabe); onde nenhuma cama tem lugar para uma nem outra, uma arca encostada à parede para todas; tapete para sair da cama |
| Casa | piso de cima com mais de duas camas | uma parede de tábuas com porta faz um segundo quarto, onde as camas deixam sítio para ela |
| Taberna | sala comum | o balcão e as mesas que já tinha, mais lareira e forno, canto de cozinha com três arcas, uma mesa de parede, estante, uma lanterna pendurada do teto, tapete |
| Taberna | piso de cima | um quarto fechado para os hóspedes, com porta para o patamar e o mesmo que um quarto de casa; o patamar fica passagem, com uma passadeira |
| Oficinas | a casa da oficina | o mesmo que uma casa (a oficina é uma casa com pátio); as bancadas do ofício não mudam |
| Câmara | sala grande | a mesa do conselho ao meio, com um banco de cada lado de cada tábua; estantes e arcas do arquivo ao longo das paredes; tapete |
| Câmara | as outras salas | mesa de parede, estante, tapete; arca aos pés de cada cama |
| Armazém | a nave | a mesa das contas e uma arca com a mesa de trabalho; **a coxia das portas ao fundo fica livre** |
| Guarnição | caserna | arca aos pés de cada beliche, a mesa do rancho, arcas |
| Igreja | nave | uma passadeira pela coxia, da porta ao degrau do altar; mais nada (os bancos são da igreja) |

### Riqueza por escalão

A paleta já mostra a riqueza por fora (madeira, pedra, tijolo); agora mostra-a por dentro:

| Escalão | A mais |
|---|---|
| madeira | lareira, mesa e dois bancos, arca + mesa de trabalho, arca aos pés da cama, tapete 2x2 |
| pedra | + forno ao lado da lareira, mesa comprida com terceiro banco, segunda arca, estante, mesa de cabeceira, tapete 3x2 |
| tijolo | + terceira arca, duas estantes, escrivaninha no quarto, tapete 3x3 |

### Regras que nunca se quebram

- **Nada de POI.** Nenhum bloco é posto de trabalho de aldeão nem cama: só arca, mesa de trabalho, forno,
  estante, fogueira APAGADA (`campfire[lit=false]`), lajes (mesas), escadas (bancos) e tapetes.
  `FurnishingTest` verifica-o em todas as paletas.
- **As camas não mexem.** Nem o número nem o sítio: a aldeia conta e faz crescer as casas por elas. O
  teste compara as âncoras com as da casa por mobilar (`HouseGenerator.shell`).
- **Nunca no caminho.** Ficam livres as células junto às portas (duas para dentro da entrada; **a
  coxia inteira** num armazém e numa igreja, `Use.aisle`), à volta do pé e do cimo das escadas e diante
  do que se abre. Vale também para o que fica **acima do chão**: uma estante de dois blocos ou uma
  prateleira não se põem ao lado de uma escada. Um arranjo que parta o chão em dois é desfeito; fica
  sempre livre pelo menos 55 % do chão (`ROOM_TO_WALK`, que é também o limite do refinamento
  `room_to_walk`: um só número).
- **Cada cama fica com uma célula a que se chega.** Não basta uma célula livre ao lado: camas e o
  bloco de uma escada fecham cantos de chão sem caminho. Conta-se o chão a que se anda a partir das
  entradas da divisão.
- **Encostado é a uma parede a sério.** Sólida à altura de uma pessoa: um balcão ou o bloco de uma
  escada não servem (a coifa de um forno pendura-se da parede).
- **Rede de segurança, e o que ela escondia.** No fim o `VoxelValidator` corre outra vez e, se falhar,
  a estrutura fica como estava. Isto fazia com que um erro da passagem aparecesse como **uma casa
  vazia** e não como uma falha: 31 de 80 tabernas (a coifa sobre um forno encostado ao balcão ficava no
  ar) e 14 de 144 casas cheias (uma arca tirava à cama o único caminho) saíam sem mobília nenhuma. O
  teste `no_crowded_house_and_no_tavern_is_left_a_bare_box` não deixa isso voltar.
- **Fogo.** A lareira são toros postos, não acesos: não arde nada ao lado de madeira.
- **Determinismo.** A mobília tira números de um fluxo só seu (`Phase.FURNISHING`), por isso caixa,
  porta, escada, camas e luzes ficam onde estavam. `HouseGenerator.VERSION` 7, `TavernGenerator` 2,
  `WorkshopGenerator` 4: as casas já de pé mantêm o id antigo.

### Papéis e blocos novos

| `Role` | Bloco | Notas |
|---|---|---|
| `TABLE` | laje (metade de cima) da madeira do telhado; `jungle_slab` no deserto | escura sobre o soalho claro, para se ler |
| `SEAT` | escadas da madeira do telhado; `sandstone_stairs` no deserto | o encosto fica do lado oposto à mesa |
| `CHEST` | `chest` | virada para a divisão |
| `CARPET` | tapete numa cor por madeira (vermelho, verde, azul, amarelo, ciano, branco) | anda-se por cima; grátis (`free.json`) |
| `HEARTH` | `campfire[lit=false]` | só diante da chaminé |
| `BOOKSHELF` | `bookshelf` | escalões de pedra e tijolo; de dois blocos onde não tapa uma janela |
| `PARTITION` | as tábuas da casa (`cut_sandstone` no deserto) | parede entre duas divisões, do chão ao teto |
| `INNER_DOOR_LOWER/UPPER` | a porta da madeira da casa | o ar da casa passa por ela (`Indoors`), como as pessoas |
| `HOOD` | a pedra da chaminé | por cima da lareira, agarrada à chaminé; ombreiras nas casas ricas; coifa do forno |
| `SHELF` | `<madeira>_shelf` | na parede, por cima da mesa de trabalho; 1 tronco cada |
| `POT` | vaso com a flor da cor dos tapetes (`potted_poppy`, `potted_fern`...) | em cima da mesa, onde há janela; grátis |
| `LAMP` | `lantern[hanging=true]` | do teto da sala comum da taberna |
| `CARPET_B`, `CARPET_C` | as outras duas cores da casa | cada divisão tira a sua pela seed |
| `CRATE` | `note_block` | os mantimentos de armazéns, guarnições, câmaras e bancas; 1,75 troncos |
| `KEG` | `spruce_log` | os barris de pé atrás do balcão |

Reutilizados: `FURNACE` e `CRAFTING_TABLE`.

`Measures.FURNISHINGS` conta as peças e o refinamento `furnished` (pelo menos 3) faz o levantamento
falhar se uma casa voltar a ser uma caixa vazia. `room_to_walk` era 0,6 com as casas vazias; passa a
ser o `ROOM_TO_WALK` da passagem (0,55), e uma parede de tábuas entra na conta do chão.

### O barril deixou de ser mobília

`Role.BARREL` é `minecraft:barrel`, o posto de trabalho do pescador: um armazém cheio deles dava
emprego de pescador a quem passasse. Fica só para a casa do pescador. O resto passa a `CRATE`
(armazém, guarnição, câmara, mercado) e `KEG` (o balcão da taberna), que nenhum aldeão toma por posto.
O baú da vila continua a tomar o lugar de um mantimento do armazém: aceita o `note_block` dos
armazéns novos e o barril dos que já estão de pé (`ChestHome`).

### Paredes de tábuas

`Furnishing.divide` corre antes da mobília, nos pisos de cima de casas e tabernas (`Use.bedsToARoom`:
2 numa casa, 1 numa taberna; `Use.landingSleeps`: numa casa também se dorme na divisão do patamar,
numa taberna ela fica passagem). Cada parede vai de sólido a sólido por chão livre, sobe até ao teto,
leva uma porta com chão dos dois lados e dá uma luz a cada parte. Só serve se as duas partes ficarem
inteiras e com pelo menos 6 células, se houver camas atrás dela e se **todas as camas continuarem a
ter caminho desde a escada**. Entre as que servem fica a que deixa o quarto mais perto do número de
camas para que é, e as partes mais iguais (ou o quarto de hóspedes mais pequeno).

Medido (5 paletas, 8 seeds por tamanho):

| | Com parede |
|---|---|
| Tabernas de 2 pisos e 4 camas | 80 de 80 (eram 21: as outras eram desfeitas por fecharem camas) |
| Tabernas de 1 piso e 2 camas | 104 de 120 |
| Casas de 2 pisos e 4 camas | 27 de 144: quase só as de 13x15 |

Nas casas a parede é rara porque a casca põe as camas sem pensar nela: encostadas umas às outras, com
os pés para o meio do piso, e a parede tirava-lhes o caminho.

### A arca do quarto

Num quarto estreito as camas ficam lado a lado, de cabeceira para a parede: os pés de cada uma são o
seu único acesso, e uma arca aí fechava a cama (a passagem recusa-a, e bem). Esses quartos ficavam
sem nada: 71 de 178 quartos de hóspedes e 13 de 27 quartos de casa atrás de uma parede. Onde nenhuma
cama fica com arca nem mesa, o quarto leva **uma arca encostada a uma parede** (`Furnishing.chest`),
com o chão diante dela guardado: sem isso, em 4 de 428 quartos a mesa de escrever ou a estante que
vêm depois ficavam à frente da arca. Nunca há mais arcas do que camas.

| Quartos com arca ou mesa (atrás de uma parede de tábuas) | Antes | Agora |
|---|---|---|
| Tabernas | 107 de 178 | 164 de 178 |
| Casas | 14 de 27 | 22 de 27 |

Os que ficam vazios são quartos com uma célula de largura: tudo o que lá se pusesse ficava no caminho
para a cama.

### Preços

Custo em matéria-prima (troncos, pedra), casa a casa, contra as casas vazias do `main`:

| Casa | Paleta | Antes (mín / média / máx) | Mobilada |
|---|---|---|---|
| a primeira de uma aldeia (1 cama) | madeira | 94 / 112 / 134 | 101 / 122 / 145 |
| | pedra e tijolo | 91 / 127 / 167 | 100 / 136 / 178 |
| | deserto | 163 / 220 / 278 | 181 / 241 / 307 |
| melhorada (2 camas) | madeira | 94 / 142 / 204 | 94 / 151 / 217 |
| de dois pisos (4 camas) | madeira | 178 / 218 / 283 | 186 / 229 / 298 |
| | deserto | 370 / 514 / 715 | 389 / 543 / 779 |

A mobília custa à volta de 10 numa casa de madeira (7 a 9 %) e até 30 na mais rica do deserto. O
limite da casa do deserto no teste de preços subiu de 300 para 320, e há um limite novo: a casa mais
barata de uma aldeia não passa de 105 (`FIRST_HOUSE`), para a mobília nunca atrasar o arranque.

## Antes e depois

Em cima como era, em baixo como fica; à esquerda o rés-do-chão, à direita o piso de cima.

![Casa de dois pisos, escalão de pedra](img/interiores-casa-dois-pisos.png)

![Taberna de dois pisos: os quartos dos hóspedes atrás de paredes de tábuas](img/interiores-taberna.png)

Mais em `minetest/docs/examples/interiors/`: casa pequena de carvalho, casa de arenito de telhado
plano, casa com dois quartos, taberna pequena, câmara, armazém, guarnição e igreja. Fazem-se com
`StructureDump` em cada ramo, `render_layers.py --views storeys` e `before_after.py` (ver
`minetest/tools/README.md`).

## Como acrescentar um arranjo

1. Um método privado em `Furnishing` que monta uma lista de `Piece` (célula, papel, orientação) a partir
   de `wallSpots(room)` (células livres encostadas a uma parede) e chama `place(room, pieces)`: é ele
   que recusa o que ficar em cima de células guardadas, partir o chão ou passar o limite de chão livre.
2. Chamar o método em `room(...)`, na ordem de importância (o que vem primeiro fica com o lugar).
3. Papel novo: no FIM de `Role`, bloco em TODAS as paletas de `Palettes`, estado em `Palette.state` se
   tiver propriedades, entrada em `Furnishing.PIECES`, preço em `material_cost/*.json`, e forma/textura no
   renderer (`shapes.py`, `block_textures.json`) se não for um cubo.
4. Um teste em `FurnishingTest` (onde pode e não pode estar) e folhas antes/depois vistas a olho.

## O que ainda é fraco / por fazer

- **Paredes nas casas só onde as camas deixam** (ver a tabela): falta a casca pôr as camas a pensar
  nos quartos. Nas tabernas os hóspedes ficam num quarto só quando o piso não dá para um cada.
- **Quartos com uma célula de largura** (14 de 178 nas tabernas): a parede corta-os assim porque só
  olha à área (`SMALLEST_CUT`), não à largura. Ficam com a cama, a luz e o tapete.
- **As casas grandes de madeira ficam despidas**: uma sala de 11x13 leva lareira, mesa, arca e tapete,
  e sobra chão. O escalão manda no que se põe, não o tamanho da sala.
- As casas mais pequenas (sala de 3x3) levam só lareira, arca e pouco mais: não cabe mesa.
- `CRATE` é um `note_block`: lê-se como caixote, mas toca uma nota a quem lhe mexer. Um bloco próprio
  fica para quando houver arte para ele.
- **Não visto no jogo.** Só nas folhas do renderer e nos GameTests (um construtor ergue a casa
  mobilada). As arcas aparecem nas folhas como caixas com aros.
- Depois disto: a passagem do EXTERIOR (volumes, plantas em L, águas-furtadas).
