# Mapa do reino: o primeiro item do mod, e o nosso minimapa

Estado: implementado (servidor, protocolo, cliente). Branch `feat/mapa-do-reino`.

## 1. Porquê

O mod não deve depender de outros mods para ser jogável. Até aqui o mapa vinha do Xaero's Minimap,
e é esse o papel que este item assume. Ao mesmo tempo o mapa mostra o que só o nosso mod sabe: as
aldeias e as suas terras, os reinos, as estradas, as caravanas e as suas rotas. Os modelos são o
mapa de campanha do Mount & Blade e o mapa do Civilization.

## 2. O item

- `citymustgrow:kingdom_map` (`common/map/KingdomMapItem`). Empilha 1 e aparece no separador de
  ferramentas do criativo.
- **Craftado** (`data/citymustgrow/recipe/kingdom_map.json`, receita shaped): papel à volta, tinta
  em cima, bússola ao centro e um mapa vanilla em baixo.
- **Vendido** pelos cartógrafos a partir do nível 2 (`KingdomMapTrade`): 10 esmeraldas mais uma
  bússola, com 4 usos. É acrescentado às ofertas do nível no `Actor.addOffers`, por isso os nossos
  aldeões vendem-no como vendem os mapas de exploração.
- Basta **levá-lo** em qualquer parte do inventário para ter o minimapa no canto. **Usá-lo**, ou
  carregar em `M` (tecla configurável), abre o mapa inteiro.
- A textura é gerada por `client-common/tools/item_icons.py`: pergaminho, terra, rio, estrada, a
  marcha a vermelho e um selo.

## 3. O que o servidor diz (`protocol/KingdomMap`, protocolo v24)

O servidor envia o `KingdomMap` de 3 em 3 segundos (`KingdomMapFeed`, no ritmo do status) e só a
quem leva o mapa. Leva:

| Campo | O quê |
|---|---|
| `places` | aldeias: nome, centro, nível, raio da terra (passa o lote mais longe em 8 blocos; nunca menos de 24), reino, se é capital |
| `realms` | reinos: o nome da capital e uma cor estável, tirada do id da capital |
| `roads` | estradas da rede, com no máximo 200 pontos cada |
| `trade` | caravanas a caminho: o percurso (pela estrada, se a houver), de onde, para onde e quanto já andaram (0..1) |
| `players` | os outros jogadores da dimensão (nenhum se o servidor tiver `map.show_players` a `false`) |
| `bed` | a cama do jogador, se for nesta dimensão |
| `home` | a aldeia onde o jogador casou |

O cliente não vê o mundo inteiro, por isso tudo o que é "do reino" vem do servidor. A terra é a
exceção: o cliente desenha-a do que o próprio jogador viu.

## 4. O cliente (`client-common/client/map`)

- `ExploredTerrain` / `TerrainRegion`: tal como o Xaero, olha para os chunks carregados à volta
  (6 por tick, cada um de novo a cada 10 s) e guarda a cor do mapa de cada coluna. A cor é sombreada
  pela inclinação para norte; na água, pela profundidade. Guarda tudo em regiões de 256×256, em
  `citymustgrow/maps/<mundo>/<dimensão>/r.X.Z.bin` (gzip). Desenha uma textura por região. Dimensões
  com teto (o Nether) não têm terreno, só as camadas do reino.
- `MapView`: a vista é o centro, a escala, a rotação e o ponto no ecrã, com `toScreen`/`toWorld`,
  zoom e pan. É pura, e está testada em `KingdomMapTest`.
- `RoutePlanner` faz a marcha à M&B: a pé até à estrada mais próxima, depois pela estrada (que conta
  como duas vezes mais rápida) e por fim a pé até ao destino. Dá o próximo ponto de viragem, quanto
  falta e o rumo (N, NE, …).
- `MapPainter` desenha a terra, as terras dos reinos (manchas com a cor do reino) e as das aldeias
  sem reino (só o contorno). Por cima vêm as estradas, as rotas e caravanas, a marcha, os marcos, a
  cama e a última morte, as aldeias (capital a dourado, a casa do jogador a verde), os jogadores e
  por fim a seta do jogador.
- `MinimapHud`: o minimapa no canto superior direito, com 96, 128 ou 176 px. Pode ter o norte em
  cima ou rodar com o jogador. Por baixo mostra as coordenadas e o próximo passo da marcha
  ("→ Pedra Alta · 340 blocos · NE").
- `KingdomMapScreen` / `MapWidget`: o mapa inteiro. Arrastar para olhar em volta; a roda aproxima ou
  afasta à volta do ponteiro. Um clique marca a marcha para esse ponto (ou para a aldeia, se o clique
  for nela). O botão direito põe um marco; com shift, tira o mais próximo. Passar o rato por uma
  aldeia mostra o nome, o nível, o reino e se é a casa do jogador. Ao lado: cada camada liga ou
  desliga, as definições do minimapa e a marcha.
- `MapSettings` (`config/citymustgrow-map.json`) e `Waypoints` (`waypoints.json` junto da terra).

## 5. Testes

- client-common: `KingdomMapTest` (vista e rota) e `MapPartsTest` (região guardada e lida, recorte
  de linhas, posição de uma caravana no percurso).
- protocol: `KingdomMapPayloadTest` (ida e volta).
- GameTests (`MapGameTests`):
  - a receita existe, e levar o mapa conta;
  - o cartógrafo de nível 2 vende o mapa e o lavrador não;
  - o mapa mostra as duas aldeias e a rota da caravana, a partir da aldeia de onde saiu.

## 6. Por verificar e por fazer

- **Não verificado no cliente**: o minimapa, o ecrã e o terreno desenhado nunca foram vistos a
  correr (só corremos o headless). Também não foram vistos no NeoForge.
- Falta a nuvem sobre a terra por explorar além do cinzento liso; também não há ícones por tipo de
  aldeia.
- A marcha não tem em conta rios nem montanhas fora das estradas.
- Feito: um servidor pode esconder os outros jogadores do mapa com `"map": {"show_players": false}` em
  `serverconfig/citymustgrow.json` (por omissão aparecem).
