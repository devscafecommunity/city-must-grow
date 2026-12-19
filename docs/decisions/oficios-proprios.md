# Ofícios próprios: profissões nossas, além das do vanilla

> Pedido (2026-12-18): «como não estamos mais presos aos villagers vanilla podemos ter uma explosão
> de possibilidades. Mais tipos de tropas, aldeões e profissões; o Mount and Blade tem 1072 tropas,
> podemos aumentar a diversidade». As tropas seguem noutra decisão; esta trata dos **ofícios civis**.
> Parte de [`vida-social-e-gente-propria.md`](vida-social-e-gente-propria.md) §4 (toda a gente é o
> nosso agente `townsfolk`) e de [`villagers-oficios-e-governacao.md`](villagers-oficios-e-governacao.md)
> §5 (o mercador e a Mesa de Negócios, o primeiro ofício nosso).

## 1. Resumo

A vila ganha seis ofícios seus, todos **profissões de villager registadas a sério** (Fabric e
NeoForge), cada uma com um posto de trabalho nosso que é o seu ponto de interesse. Como são
profissões verdadeiras, tudo o que já lia o ofício de um aldeão funciona sem mudar: o
`VillagerData` do ator, os `Lodgings` (cama, posto, sino pelo `PoiManager`), o censo, os artesãos das
oficinas (`WorkshopLife`) e as cadeias de produção. O que vendem e o que fazem é dado (data pack). A
vila ganha os postos em duas oficinas novas do `WorkshopGenerator`, a **Estalagem** e a **Cabana do
mato**, com três graus cada uma, como a forja e a quinta.

| Ofício | Posto (bloco nosso) | Oficina, grau | O que faz na economia da vila (`chain/`) |
|---|---|---|---|
| Padeiro (`citymustgrow:baker`) | Forno de Lenha (`bakers_oven`) | Estalagem, 1.º | 3 trigo → 1 pão (4 fornadas por padeiro e dia): o trigo não alimenta, o pão sim, logo sobem os dias de comida |
| Estalajadeiro (`innkeeper`) | Pipa (`ale_cask`) | Estalagem, 2.º | 2 vaca crua + 1 carvão vegetal → 2 vaca assada |
| Jogral (`bard`) | Estante de Música (`music_stand`) | Estalagem, 3.º | nada ainda (o efeito no ânimo da vila fica por fazer, §6) |
| Caçador (`hunter`) | Cavalete de Caçador (`hunters_rack`) | Cabana do mato, 1.º | 3 flechas → 2 coelho, 2 pele de coelho, 1 couro (gasta as flechas do flecheiro) |
| Apicultor (`beekeeper`) | Cortiço (`bee_skep`) | Cabana do mato, 2.º | 1 tronco (os cortiços) → 3 favos, 1 frasco de mel |
| Carvoeiro (`charcoal_burner`) | Forno de Carvão (`charcoal_kiln`) | Cabana do mato, 3.º | 5 troncos → 4 carvão vegetal (o lume do estalajadeiro) |

Cada um tem: ofertas próprias nos níveis 1 a 5, traje gerado pelo `skinsmith` (8 pessoas), três
falas de trabalho em pt_pt e en_us, nomes nas duas línguas, receita do posto, lembrança e gostos
(`Keepsakes`, `Tastes`) e lugar nas bancas do mercado (`price/vanilla.json`, `stalls`).

## 2. Revisão da proposta

| Proposta | Decisão | Porquê |
|---|---|---|
| Registar `VillagerProfession` reais e o seu `PoiType`, nos dois loaders | **Sim.** `OwnProfession` (enum em `common.profession`) dá o bloco, o item, o ponto de interesse e a profissão; o Fabric regista com `Registry.register` + `PointOfInterestHelper`, o NeoForge no `RegisterEvent` | O mercador (`TradingDeskBlocks`) já provou o caminho nos dois loaders em 1.21.11. Não foi preciso cair numa camada de ofícios do lado do mod |
| Postos: blocos vanilla que não são POI (fornalha, bigorna, fogueira, mesa de trabalho) | **Não: blocos nossos.** Seis blocos simples (`WorkstationBlock`), modelos feitos só com texturas vanilla, sem PNG novo | A fornalha e a mesa de trabalho estão nas casas e nos pátios das oficinas que o gerador desenha (`Role.FURNACE`, `CRAFTING_TABLE`) e nas bases dos jogadores. Torná-las POI fazia cada fornalha de jogador ser reclamada como posto e partia a regra «uma oficina tem exatamente um posto vanilla». A bigorna e a fogueira têm o mesmo problema (forja, casas da taiga) |
| 10 a 14 ofícios novos | **6 agora**, os que têm efeito real com o que a simulação já tem; o resto fica escrito (§6) | Um ofício sem efeito é só um traje. A vila já tem cadeias por dados (`chain/*.json` com `workshop`): bastou dar-lhes um `job` novo |
| Moleiro | **Não por agora** | O Minecraft não tem farinha: o moleiro faria o mesmo que o padeiro |
| Curtidor (peles → couro) | **Não**: trocado pelo apicultor | O vanilla já tem o curtidor (leatherworker, «Curtidor» em pt_pt, o 3.º grau da quinta). O caçador dá couro e peles que o curtidor vanilla já usa |
| Herbanário (remédios para a cura) | **Por fazer** | A cura (`Care`, `LevelCare`) não gasta nada do stock; o herbanário precisa primeiro de um remédio que a cura consuma |
| Ofertas por nível em `Actor.addOffers` ou num ficheiro | **Ficheiro**: `data/<ns>/citymustgrow/offers/<profissão>.json`, lido por `OwnTrades` (listener próprio, nos dois loaders) | Fica dado, como as personas. Um data pack pode mudar as ofertas, e também dar ofertas próprias a uma profissão vanilla (ganham às do `VillagerTrades`) |
| As ofertas vendem-se ao jogador | **Só com `trading.vanilla` ligado** (desligado por omissão, decisão villagers §6). Com ele desligado, os ofícios vendem pelas bancas do mercado (`stalls` no preço) | Usar um aldeão abre o cartão, não a troca; não se reabre essa decisão aqui |
| Uma oficina por ofício, ou um posto numa construção que já existe | **Duas oficinas novas com três graus**, um ofício por grau (o desenho da forja e da quinta) | Respeita «tudo vem dos nossos geradores» e «uma construção nova tem lugar num `need/`». São 6 construções para 6 ofícios; uma oficina por ofício seriam 18 |
| Efeito na produção sem mudar os goldens | **Cumprido**: nenhum golden da simulação mudou | As cadeias novas só existem no data pack; os goldens do `core` usam a economia de referência |

## 3. Como está feito

- **Profissões e postos.** `OwnProfession` tem, por ofício: o id (`citymustgrow:baker`), o bloco
  (`bakers_oven`), a forma, o som de trabalho e o traje. O ponto de interesse tem o nome do bloco
  (como `trading_desk`) e entra na tag `acquirable_job_site`: um aldeão sem ofício toma o posto como
  toma um vanilla (`Lodgings.professionOf`). Os blocos estão no separador de blocos funcionais e têm
  receita sem forma (o forno: fornalha + tijolos + trigo, e assim por diante).
- **Gerador.** Seis `Role` novos, no fim do enum (a grelha guarda os papéis pela ordem), mapeados nos
  `Palettes` para os nossos blocos. `Workshop.INN` e `Workshop.LODGE` com os desenhos `Designs.Inn`
  (lenha para o forno ao canto, toldo sobre as mesas) e `Designs.Lodge` (peles a secar num varal
  entre dois postes, lenha para a carvoeira). Passam no `VoxelValidator` em todas as paletas.
- **Construções e necessidades.** `building/inn{,_2,_3}.json` e `lodge{,_2,_3}.json` (níveis 3 a 5,
  9-11 x 12-14). Respostas no `need/trades.json`: estalagem com 12 habitantes, cabana com 14, 2.º grau
  com 20 e 22, 3.º com 26 e 28. Nenhum `level/*.json` exige ainda estas construções (§5).
- **Ofertas.** `OwnTrades` lê os ficheiros; `Actor.addOffers` tira duas ofertas novas por nível,
  como o vanilla. Itens desconhecidos e níveis fora de 1 a 5 são reportados e deixados de fora.
- **Trabalho.** O `WorkshopLife` já contava como artesão quem tem o posto numa oficina; o
  `LevelCrafting` passa a ler o nível real de qualquer profissão registada (antes, só as `minecraft:`).
- **Trajes.** `skinsmith` ganhou seis trajes (`townsfolk.py`: padeiro de barrete e avental brancos,
  estalajadeiro de avental e bolsa, jogral de chapéu com pena, capa e alaúde às costas, caçador com
  aljava, apicultor de chapéu de palha com véu, carvoeiro sujo de fuligem) e cinco opções novas
  (`cap_color`, `feather`, `veil`, `gloves`, `lute`). As 96 skins antigas ficaram iguais byte a byte.
  `ActorView.OUTFITS` tem 18 trajes; `Townsfolk.outfit` veste o ofício próprio.
- **Falas.** As falas de trabalho são `citymustgrow.talk.work.citymustgrow.<ofício>.<n>`, como as
  vanilla; o `DialogueWordsTest` varre os ofícios novos.

## 4. Testes

- `core`: `WorkshopGeneratorTest` (a estalagem e a cabana em todas as paletas, sementes e graus, e o
  que cada pátio tem).
- `common`: `OwnProfessionsTest` (ofertas nos níveis 1 a 5 com itens conhecidos, traje em todas as
  pessoas, nomes e falas nas duas línguas, modelo, drop, receita, tag de POI e de ferramenta, cada
  ofício com a sua oficina, todos menos o jogral com uma cadeia); `DialogueWordsTest`;
  `ShippedContentTest` (as duas oficinas na lista).
- GameTests: `a_townsfolk_takes_the_bakers_trade_at_its_oven`,
  `every_own_trade_sells_its_own_offers_at_every_level`,
  `an_inns_baker_at_work_bakes_the_villages_bread`; `LecternGameTests` com 40 ramos na árvore.

## 5. Decisões em aberto (com o default escolhido)

| Questão | Default |
|---|---|
| A estalagem ou a cabana contam para subir de nível (`level/*.json`)? | Não. Ficam como oficinas de prosperidade, como a casa do pescador |
| O jogral dá ânimo à vila? | Ainda não: o `Mood` sai da fome, das ameaças, das mortes e da prosperidade. Default quando se fizer: uma estalagem com jogral a trabalhar conta como «festa» e sobe a prosperidade de quem vive perto |
| O estalajadeiro espalha rumores (das outras vilas, dos caravaneiros)? | Sim, quando houver estalagem: os rumores do cartão vêm primeiro da estalagem. Por fazer |
| O caçador sai mesmo à caça (ator com arco no mato)? | Não nesta leva: a caça é abstrata, como a pesca. Quando se fizer, é um ofício com ferramentas (ator), como o lenhador |
| As ofertas dos ofícios vanilla passam também a ficheiros? | Não por omissão. O mecanismo já aceita `offers/<profissão vanilla>.json` num data pack |
| Mais ofícios por data pack, sem Java? | Não: o registo das profissões é no arranque, antes dos data packs. Cada ofício novo é uma linha no `OwnProfession` mais os seus dados |

## 5.1 A terra antes das bancas

Playtest de 2026-12-19, numa vila vanilla tomada: os seis adultos vinham todos com ofício e posto
(pescador, pescador, bibliotecário, cartógrafo, clérigo, agricultor). Ninguém estava desempregado,
por isso ninguém foi lenhador nem mineiro. Sem pedra nem carvão nada se pagava, e sem casas novas a
população não crescia: a vila ficava parada para sempre, com a gente à volta dos postos no centro.

Regra (`LandFirst`, chamada em `PhysicalWork.staff`): cada ofício da terra (agricultor, lenhador,
mineiro) que a vila quer e ninguém tem leva **um** artesão. Escolhe-se primeiro alguém do próprio
ofício (o agricultor vai para os campos), depois alguém cujo ofício outro ainda guarda (o segundo
pescador) e, por fim, o primeiro que houver. O último bibliotecário e o último cartógrafo nunca
vão: sem eles a vila não decide nem implanta obra nenhuma (`GrowthProgram.held`: `no_cartographer`;
foi o que a cartógrafa Maria, mandada para a mina, fez à vila no e2e). É só um por ofício vazio. Os que nascerem depois ficam
com o resto, e quem foi chamado volta à banca um dia depois de a terra deixar de precisar dele
(`Offices.discharge`, com o ofício guardado no censo).

A mesma vila não ficava calma: um slime além do fosso, a que nenhum guarda chegava, ficava na lista
das ameaças e as obras esperavam (`not_now`) para sempre. Uma ameaça a que os guardas não acham
caminho (`outOfReach`) também não chega à vila: deixa de segurar as obras e de contar no livro
(`LevelDefense.Report.pressing`/`calm`).

## 6. Por fazer

- **Herbanário** (posto: mesa de secar ervas): remédios que a cura gaste (o clérigo cura com eles e
  cura mais).
- **Parteira**: nascimentos mais seguros e mais frequentes no censo (`Census`).
- **Jogral e estalajadeiro com efeito social**: ânimo, festas, rumores (ver §5).
- **Carpinteiro**: móveis e camas para as casas, se a construção passar a gastar mobília do stock.
- **Escriba ou mestre-escola**: livros para o bibliotecário e aprendizes que sobem de nível mais
  depressa.
- **Pregoeiro**: anuncia na praça o que a vila precisa (as necessidades do atril, em voz alta).
- **Tecelão, alfaiate, oleiro, cervejeiro**: só quando houver um consumo que os justifique.
- **Rendimento por grau**: hoje o 2.º e o 3.º grau trazem ofícios novos; mais um posto do mesmo
  ofício (mais padeiros) fica para quando a vila precisar de mais pão do que um padeiro faz.
