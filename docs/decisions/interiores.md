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
| Casa | rés-do-chão (sala/cozinha) | lareira diante da chaminé (forno fechado onde o telhado é plano), mesa com bancos encostada à parede, arca + mesa de trabalho num canto, tapete no meio |
| Casa | quarto (onde há camas) | arca aos pés de cada cama (mesa de cabeceira onde não cabe), tapete |
| Taberna | sala comum | o balcão e as mesas que já tinha, mais lareira e forno, canto de cozinha com três arcas, uma mesa de parede, estante, tapete |
| Taberna | piso de cima | arca aos pés de cada cama, tapete, estante |
| Oficinas | a casa da oficina | o mesmo que uma casa (a oficina é uma casa com pátio); as bancadas do ofício não mudam |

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
- **Nunca no caminho.** Ficam livres as células junto às portas (duas para dentro da entrada), à volta
  do pé e do cimo das escadas e diante do que se abre; um arranjo que parta o chão em dois ou tire a uma
  cama a célula ao lado é desfeito; fica sempre livre pelo menos 55 % do chão (`ROOM_TO_WALK`). No fim
  o `VoxelValidator` corre outra vez e, se falhar, a casa fica como estava.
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
| `BOOKSHELF` | `bookshelf` | escalões de pedra e tijolo |

Reutilizados: `FURNACE` e `CRAFTING_TABLE`.

`Measures.FURNISHINGS` conta as peças e o refinamento `furnished` (pelo menos 3) faz o levantamento
falhar se uma casa voltar a ser uma caixa vazia. `room_to_walk` desceu de 0,6 para 0,5: a mobília
ocupa chão, e a passagem garante 0,55.

## Antes e depois

![Casa de dois pisos, escalão de pedra](img/interiores-casa-dois-pisos.png)

Mais em `minetest/docs/examples/interiors/`: casa pequena de carvalho, casa de arenito de telhado
plano, taberna.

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

- **Sem divisórias.** Cada piso continua uma divisão só: faltam os quartos de hóspedes da taberna com
  corredor e portas, e um quarto por par de camas nas casas.
- **A taberna ainda usa barris verdadeiros** (`Role.BARREL` = `minecraft:barrel`, posto de trabalho do
  pescador) no balcão, tal como o armazém, a guarnição, o salão e o mercado: problema anterior a esta
  passagem, por resolver (trocar por toros deitados ou por um bloco próprio).
- **Salão, armazém, guarnição e igreja não foram mobilados** por esta passagem.
- Sem vasos, velas, lanternas de mesa nem prateleiras de parede; a mobília tem um bloco de altura.
- As casas mais pequenas (sala de 3x3) levam só lareira, arca e pouco mais: não cabe mesa.
- Não visto no jogo: só nas folhas do renderer (as arcas aparecem como caixas com aros).
- Depois disto: a passagem do EXTERIOR (volumes, plantas em L, águas-furtadas).
