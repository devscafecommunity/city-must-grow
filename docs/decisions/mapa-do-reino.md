# Mapa do reino: o primeiro item do mod, e o nosso minimapa

Estado: implementado (servidor, protocolo, cliente). Branch `feat/mapa-do-reino`; arrumado como mapa de
campanha, com grupos de marcadores extensíveis e as missões no mapa em `feat/mapa-arrumado` (§7 a §9).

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

## 3. O que o servidor diz (`protocol/KingdomMap`, protocolo v24; missões e grupos desde v29)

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
| `quests` | as missões do jogador e o que as aldeias do mapa oferecem, cada uma onde manda o jogador (§8) |
| `parties` | quem mais anda no mapa com um tipo seu (bandidos, exércitos...): vazio por agora (§7) |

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
- `MapPainter` desenha a terra, uma grelha ténue de 256 em 256 blocos (só no mapa inteiro), as terras
  dos reinos (manchas com a cor do reino) e as das aldeias sem reino (só o contorno). Por cima vêm as
  estradas, as rotas das caravanas e a marcha; depois cada marcador (§7) pelo aspeto do seu tipo, as
  placas com os nomes (só no mapa inteiro, nenhuma por cima de outra) e por fim a seta do jogador.
- `MinimapHud`: o minimapa no canto superior direito, com 96, 128 ou 176 px. Pode ter o norte em
  cima ou rodar com o jogador. Por baixo mostra as coordenadas, o próximo passo da marcha
  ("→ Pedra Alta · 340 blocos · NE") e a missão seguida ("◆ Rivais: … · 177 blocos · SE"), com uma
  seta na borda quando o sítio dela fica fora do minimapa.
- `KingdomMapScreen` / `MapWidget`: o mapa inteiro, arrumado como o mapa de campanha do Bannerlord
  (§9). Arrastar para olhar em volta; a roda aproxima ou afasta um degrau de cada vez. Um clique num
  marcador escolhe-o (o cartão diz o que é e o que se pode fazer); um clique na terra marcha até lá.
  O botão direito põe um marco; com shift, tira o mais próximo.
- `MapSettings` (`config/citymustgrow-map.json`, cada camada pelo seu nome: um ficheiro antigo lê-se
  igual) e `Waypoints` (`waypoints.json` junto da terra).

## 5. Testes

- client-common: `KingdomMapTest` (vista e rota), `MapPartsTest` (região guardada e lida, recorte de
  linhas, posição de uma caravana no percurso), `MapMarkersTest` (cada fonte de marcadores, missões
  oferecidas lado a lado sobre a aldeia, os selos de uma missão em curso, um tipo de grupo registado
  depois, a escolha do marcador mais perto do ponteiro), `MapPiecesTest` (ícones, degraus do zoom,
  enquadrar, placas sem amontoar, seta na borda, a marcha que segue a missão, camadas guardadas) e
  `MapWordsTest` (todas as palavras do mapa nas duas línguas, com os mesmos argumentos).
- protocol: `KingdomMapPayloadTest` (ida e volta, com missões e grupos; a forma antiga sem eles).
- core: `QuestTargetsTest` (para onde a missão manda a seguir).
- GameTests (`MapGameTests`, `MapQuestGameTests`):
  - a receita existe, e levar o mapa conta;
  - o cartógrafo de nível 2 vende o mapa e o lavrador não;
  - o mapa mostra as duas aldeias e a rota da caravana, a partir da aldeia de onde saiu;
  - o mapa mostra onde uma missão manda o jogador: a oferta no centro da aldeia, as pessoas a ver
    (onde está o corpo de quem está à vista, no centro da aldeia de quem não está) e, quando já ouviu
    quem precisava, quem pediu, para a resolver.
- Client GameTest (`KingdomMapClientTests`): as camadas, «mostrar tudo» clicado, uma missão escolhida
  na lista com um clique a sério (centrada e seguida), a legenda, o minimapa com a seta e o botão «No
  mapa» do diário, clicado, a abrir o mapa na missão.

## 6. Por verificar e por fazer

- Visto a correr no cliente Fabric (client GameTest, capturas em `img/`); no NeoForge só headless.
- Falta a nuvem sobre a terra por explorar além do cinzento liso.
- A marcha não tem em conta rios nem montanhas fora das estradas.
- Feito: um servidor pode esconder os outros jogadores do mapa com `"map": {"show_players": false}` em
  `serverconfig/citymustgrow.json` (por omissão aparecem).
- Um espectador não leva o mapa: o servidor não lho manda.

## 7. Grupos no mapa: o ponto de extensão

> Pedido (2026-12-19): «o mapa tem de beber muito do mapa de campanha do Warband/Bannerlord: claro,
> arrumado, grupos no mapa com placas e estandartes. Mais tarde o mod vai pôr bandidos, caravanas
> militares, etc. a andar no mapa: desenhem já a camada de marcadores como um modelo extensível».

Tudo o que está no mapa é um **marcador** (`MapMarker`) de um **tipo** (`MarkerKind`): o aspeto (ícone
de pixels e cor), a camada que o mostra ou esconde, como mostra o nome (sem placa, letras, ou placa
escura com a risca da sua cor, como o Mount & Blade nomeia grupos e vilas) e a ordem de desenho. O
tooltip e o cartão vêm das linhas do marcador; a ação de «marchar» vem do seu destino. Hoje são tipos
as aldeias (aldeia, capital, a casa do jogador), as caravanas, os jogadores, os marcos, a cama e a
última morte, e as missões (oferecida, alguém a ver, resolver, e uma por origem: `quest/rivals`,
`quest/rumour`).

Os marcadores nascem de **fontes** (`MapMarkers.SOURCES`, uma tabela: aldeias, caravanas, grupos,
jogadores, marcos, cama e morte, missões), todas puras, lidas da mesma maneira pelo mapa inteiro, pelo
minimapa e pelos testes.

Para pôr **bandidos, um exército ou uma caravana militar** no mapa:

1. **Servidor:** `MapParties.register(level -> List<KingdomMap.Party>)` (em `common/map`). Cada envio do
   mapa pergunta a cada fonte pelos seus grupos na dimensão; um `Party` leva `kind` (`bandits`),
   `name` (a placa), `x`, `z` e `detail` (uma linha para o tooltip). Não muda o protocolo.
2. **Cliente:** `MarkerKinds.register(new MarkerKind("party/bandits", MapLayer.PARTIES, MarkerIcon.PARTY,
   0xAA2020, MarkerKind.Plate.BANNER, 55))`, mais a linha `citymustgrow.map.kind.party.bandits` nas
   duas línguas. Um tipo sem aspeto registado aparece com o do grupo genérico (escudo cinzento).
3. A legenda, a camada «Grupos», o tooltip, o cartão e «marchar até lá» vêm sozinhos.

Os primeiros a usá-lo: as tabernas com companheiros (`party/tavern`) e os séquitos dos jogadores
(`party/retinue`), decisão [`tavernas-e-mercenarios.md`](tavernas-e-mercenarios.md) §9.

Uma nova origem de missões é o mesmo: `quest/<origem>` em `MarkerKinds`. Um ícone novo é mais uma
linha de `MarkerIcon` (linhas de caracteres: `#` contorno, `o` cor, `w` branco, `k` madeira; um
*token* é um glifo branco num selo da cor do tipo).

## 8. As missões no mapa

Ver também [`missoes.md`](missoes.md), «No mapa».

- O servidor junta ao `KingdomMap` de cada jogador as suas missões em curso e o que as aldeias do
  mapa oferecem (`common/quest/QuestMarks`). Para onde uma missão manda a seguir vem do core
  (`QuestTargets`, lido do plano que a origem refaz da oferta, por isso é sempre o mesmo): primeiro
  quem falta ouvir e é preciso, depois quem se pode ouvir se se quiser; quando já ouviu quem precisava,
  quem pediu, para resolver, à frente dos outros.
- Cada pessoa fica onde está o seu corpo, se estiver no mundo; senão, no centro da sua aldeia
  («fora de vista: procura em …»).
- No mapa: uma oferta é um «!» amarelo sobre a aldeia; uma missão em curso é um selo da cor da sua
  origem em cada pessoa a ver (espadas cruzadas para os rivais, um balão para o boato) e um selo verde
  com o visto em quem pediu, para resolver. Os selos de uma missão ligam-se por uma linha ténue. Os
  que ficam no centro da aldeia ficam por cima do marcador dela, lado a lado.
- A secção **Missões** do painel lista-as (as oferecidas a cinzento); um clique encontra-a no mapa,
  escolhe-a e segue-a no minimapa. No cartão: **Centrar**, **Marchar** (a marcha vai para o sítio mais
  urgente e **segue-o**: se a pessoa se mexer, a marcha muda; quando a missão acaba, a marcha acaba) e
  **Seguir/Largar**.
- No **diário** (`QuestScreen`), o botão **No mapa** abre o mapa na missão escolhida (precisa de levar o
  mapa, porque só quem o leva recebe o que lá está).

## 9. O ecrã arrumado

- O mapa ocupa o ecrã. Por cima, o nome e a barra do zoom: **−**, o nível em percentagem
  (`MapZoom`: degraus de 6,3 % a 800 %), **+**, **centrar em mim** e **mostrar tudo** (`MapFraming`:
  enquadra o jogador e todos os marcadores no espaço livre entre a barra e a linha de estado). Por
  baixo, a linha de estado com as coordenadas sob o ponteiro e a marcha (× para parar), e o cartão do
  marcador escolhido.
- Ao lado, um painel de secções que abrem uma de cada vez: **O que o mapa mostra** (cada camada com o
  seu ícone, agrupadas em terra / quem anda / o que é teu, com a descrição inteira no tooltip, sem
  rótulos cortados), **Missões**, **Legenda** e **Minimapa**.
- Abre a 200 % centrado no jogador; os nomes vão em placas e nunca uns por cima dos outros
  (`PlateLayout`: primeiro os que mais pesam, a capital antes da aldeia).
- Cabe em 854×480 com escala de GUI 2.

![As camadas](img/mapa-camadas.png)
![Tudo à vista](img/mapa-tudo-a-vista.png)
![Uma missão escolhida](img/mapa-missao-escolhida.png)
![A legenda](img/mapa-legenda.png)
![O minimapa a seguir uma missão](img/minimapa-missao-seguida.png)

## 10. Os lugares das aldeias

> Pedido (2026-12-20): «mais ícones no minimapa a mostrar coisas da vila importantes, por exemplo
> posto da vila, centro da vila, igreja, etc.»

- **Servidor** (`common/map/VillagePlaces`, uma fonte de `MapParties`): cada aldeia manda o seu
  **centro** (onde o sino toca) e cada edifício de pé de um lugar que importa, ao meio do lote:
  **sede** (câmara, solar, castelo; só quando fica longe do centro, porque numa aldeia gerada o
  sino está dentro dela), **postos de guarda** (torre de vigia, torre de arqueiros, quartel),
  **igreja** (capela, igreja, catedral), **taberna** (taberna e estalagens), **mercado**, **poço**,
  **armazém** e **forja**. Que edifício é que lugar é uma tabela (`VillagePlaces.KINDS`); um
  edifício de um data pack passa a ser lugar com mais uma linha. Vão como grupos de tipo
  `place/<lugar>`, por isso **o protocolo não muda**; lotes reservados e obras a meio não contam.
- **Cliente:** uma camada nova, **Lugares das aldeias** (`MapLayer.PLACES`, no grupo da terra), e um
  tipo por lugar com o seu ícone de 7×7 (`MarkerIcon`: sino, salão com colunas, torre ameada, cruz,
  banca com toldo às riscas, poço com telhado, caixote, bigorna; a taberna usa a caneca) e a sua cor.
  Não têm placa: o tooltip diz o lugar, a aldeia e o edifício. O centro fica no mesmo sítio que o
  marcador da aldeia, por isso desenha-se **ao lado** dele (9 px à direita).
- **Só de perto:** a camada lê-se a partir de 0,5 píxeis por bloco (`MapLayer.readsAt`). O minimapa
  (1 px por bloco por omissão) e o mapa na mão a 200 % mostram-nos; com o zoom afastado
  desaparecem, para não encher o mapa de pontos. Na legenda aparecem como os outros tipos.
- Testes: `VillagePlacesTest` (centro, lugares de pé, sede afastada, tabela), `MapMarkersTest`
  (aspeto, tooltip, centro ao lado, os lugares não são grupos, só de perto, ícones 7×7) e o teste
  de cliente `VillagePlacesClientTests` (o centro vem do servidor verdadeiro; capturas do mapa, da
  legenda e do minimapa).

![Os lugares de uma aldeia no mapa](img/mapa-lugares-da-aldeia.png)
![Os lugares na legenda](img/mapa-legenda-lugares.png)
![Os lugares no minimapa](img/minimapa-lugares-da-aldeia.png)
