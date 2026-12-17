# Lote de fecho dos refinamentos (Fases 0–4)

Todos os refinamentos `[ ]` das Fases 0–4 de [roadmap.md](roadmap.md), por ordem de trabalho, antes da
Fase 5. Um lote = um PR contra `main`. A fonte de verdade de cada item continua a ser o roadmap
(marca-se lá); aqui só se ordena e se agrupa. Prioridade primeiro, depois dependências.

Itens já feitos em parte (R4.9, R2.35 e outros) voltam aqui só pelo que falta.

| Lote | Tema | Itens | Prioridade |
|------|------|-------|------------|
| 1 | Defesa estável | R3.2, R3.4, R3.7, R3.16 | P1 |
| 2 | Clérigo | R3.17, R3.18, R3.19, R3.21, R3.22 (R3.20 é decisão, só documentar) | P1 |
| 3 | Guardas visíveis e equipados | R3.26, R3.27, R3.29, R3.30, R3.32 | P1/P2 |
| 4 | Reparação e raids | R3.12, R3.5, R3.6, R3.11, R3.13 | P1/P2 |
| 5 | Cartógrafo e culturas | R1.11, R2.22, R1.8, R1.9 | P1/P2 |
| 6 | Mercado e tesouraria | R4.7, R4.8, R4.9 (resto), R4.10, R4.13, R4.11, R4.12 | P2/P3 |
| 7 | Contratos | R1.23, R1.24, R1.25, R1.39 | P2/P3 |
| 8 | Construção | R2.3, R2.4, R2.7, R2.8, R2.12, R2.15, R2.13, R2.14 | P2/P3 |
| 9 | Colónias | R2.27, R2.34, R2.36 | P2 |
| 10 | Defesa P2/P3 | R3.3, R3.8, R3.9, R3.14, R3.15, R3.33 | P2/P3 |
| 11 | Economia e operação da vila | R1.2, R1.4, R1.6, R1.13, R1.16 | P2 |
| 12 | Fundações e operação | R0.5, R0.6, R0.7, R0.10, R0.12, R0.14, R0.15, R0.16, R0.17 | P2/P3 |

## Lote P — playtest com fastgrowth (2026-12-06), antes do lote 4

O que o playtest mostrou e a causa no código. Cada ponto vira um item `RP.n`.

| Item | Queixa | Causa | Correção proposta |
|------|--------|-------|-------------------|
| RP.1 | Os arqueiros ficam sempre dentro da câmara | O ponto de reunião, a casa, o descanso e a trela dos guardas são o meio do lote da câmara (`DefenseScan.rally` → `TownHall.middle`); o sino também se muda para dentro (`moveBellInto`) | **Decidido:** os construtores erguem torres e postos de arqueiro, e cada arqueiro fica no seu posto. A reunião passa para a praça, à porta da câmara. A câmara serve só de abrigo à noite e no alarme |
| RP.2 | Uma obra num buraco de onde ninguém sai | O `LotPlanner` só mede a planura dentro do lote; não compara com o chão à volta nem confirma acesso; os caminhos só se traçam no fim e uma falha é ignorada | Recusar lotes cuja base fique mais de 1 bloco abaixo ou acima da borda à volta, ou cuja frente não tenha caminho (`Footpaths.plan`) até à rede da vila. Rampa ou degraus na frente quando a diferença é de 1–2 blocos |
| RP.3 | A muralha construída não se pode mudar para a vila crescer | A expansão é automática (redesenho de minuto a minuto, `takeDownLeftovers`), sem intervenção do jogador | Expansão planeada: a vila decide mover um troço quando já tem lotes ou casas encostados à muralha. O jogador pode marcar uma expansão (comando ou item) e a vila desmonta e volta a erguer esse troço com reembolso |
| RP.4 | O limite não cobre a vila toda | O contorno usa POIs a 48 blocos do sino (que está dentro da câmara) e os lotes do mod; as casas geradas pelo mundo não são lotes | Ler as peças da estrutura da aldeia gerada (`structure pieces`) e juntá-las ao contorno, com um raio à volta do centro geométrico da vila e não do sino |
| RP.5 | Os construtores constroem ao acaso e em sítios maus | A decisão é a mais urgente da lista; o lugar é o primeiro anel plano a partir do centro, igual para todos os tipos. Ninguém decide de facto | **Decidido:** só decidem o bibliotecário e o cartógrafo; os construtores apenas executam. O **bibliotecário** (o "presidente da câmara") decide se a obra é precisa e se há recursos; se faltarem, põe no mercado os itens mais pedidos. O **cartógrafo** (o "engenheiro") decide se o lugar é bom: livre, não bloqueado, não num buraco, com acesso, e se é preciso alargar a muralha para a obra caber |
| RP.6 | Muralhas só de madeira, em sítios errados e cheias de buracos | O estilo é escolhido pelo tier e nunca se melhora; colunas sobre caminhos, árvores ou telhados ficam por fazer e são buracos permanentes; só há portões nos 2 eixos que passam pelo sino; não há verificação de continuidade nos degraus | Melhorar o troço por fases (paliçada → pedra → tijolo) quando a vila sobe de tier e tem material. Portões onde os caminhos cruzam o anel. Colunas bloqueadas por árvores são limpas, e as que ficam sobre telhados são desviadas. Verificar que o anel fica fechado, também na diagonal e nos degraus |
| RP.7 | A câmara precisa dos ofícios que decidem | Os ofícios que decidem precisam de posto de trabalho | A câmara vem com atril, mesa de cartografia e suporte de poções (vanilla), para a vila ter bibliotecário, cartógrafo e clérigo |
| RP.8 | A muralha é feita "à burra" e atravessa casas (a linha vermelha passa por cima de uma casa; devia contorná-la pela verde) | Quem constrói a muralha é o cartógrafo vanilla (ou um desempregado), com a IA vanilla. O anel é desenhado sobre uma grelha e as colunas sobre telhados ou caminhos ficam por fazer | **Decidido:** a muralha passa a ser obra do **construtor** (o nosso ator, com IA toda nossa), como uma obra qualquer. O cartógrafo só a planeia. O traçado contorna os edifícios a uma distância fixa (nunca passa por cima nem encosta) e fecha-se em linha contínua |
| RP.9 | Villagers vanilla a trabalhar de noite | O fastgrowth e as obras mandavam cartógrafos, bibliotecários e desempregados trabalhar a qualquer hora | **Decidido:** só os nossos atores (construtor, guardas, clérigo) trabalham de noite. Nenhum villager vanilla trabalha fora das horas de trabalho, nem no fastgrowth. Os cartógrafos e bibliotecários vanilla deixam de construir: decidem |

Estado:
- **Parte 1 (#61):** RP.2, RP.7 e RP.9 feitos. RP.5 feito em parte: quem decide e onde (bibliotecário e cartógrafo, `placement`).
- **Parte 2:** RP.4, RP.8 e RP.6 feitos.
  - O contorno junta as peças da aldeia gerada e marca a borda inteira de cada lote e peça. A muralha guarda a margem de todos os edifícios. Com a muralha redesenhada a partir dos lotes, uma obra planeada fora dela alarga-a sozinha (fecha o RP.5).
  - Quem ergue a muralha e as pontes é o construtor (o nosso ator), a qualquer hora. Os cartógrafos vanilla deixam de construir.
  - Os portões ficam onde os caminhos cruzam o anel. Os 4 eixos só ficam abertos quando há menos de 2 caminhos a cruzar.
  - A paliçada é reconstruída em pedra e depois em tijolo quando a vila sobe de tier (o material antigo volta ao stock).
  - Uma coluna abaixo da vizinha numa encosta sobe até 2 blocos para nenhum mob saltar por cima.
- **Parte 3:** RP.3 e RP.1 feitos.
  - O jogador marca com `/citymustgrow wall expand` onde a muralha deve chegar. A muralha é redesenhada à volta da marca e o troço antigo é desmontado com reembolso. `wall clear` desfaz.
  - Com 8 habitantes, os construtores erguem torres de arqueiro na borda (uma por cada 16 habitantes). Cada arqueiro fica de dia no posto livre mais perto.
  - A reunião passa para a praça, à porta da câmara. A câmara fica como abrigo, à noite e no alarme.
  - Por fazer: no alarme os arqueiros saem do posto como os outros guardas; a marca é por comando e ainda não há item para isso.
- **RP.2, segunda parte (playtest 2026-12-17: uma casa no fundo de um fosso e outra cercada de troncos, sem caminho):**
  - O `LotPlanner` só aceita um lote se um caminho de pé puder ligar a porta da frente a um caminho da vila ou à praça (`Footpaths.reachable`). Dentro de cada anel, o lugar preferido sem acesso dá lugar ao seguinte. São testados no máximo 24 lugares por plano (`ACCESS_TRIES`). O `debug grow` passa a dizer `no way`.
  - O caminho pode **abater árvores** (custa mais 4 passos) e **nivelar o chão natural**: cava até 2 blocos e enche até 2 com terra (`CUT`, `FILL`), mais 2 passos por bloco. Assim, um barranco alto demais para subir vira uma rampa, e um desvio curto continua a ser preferido.
  - Nunca nivela um caminho que já existe nem o que alguém construiu. O caminho sai da porta à altura do chão do edifício.
  - O `LevelFootpaths` faz o trabalho:
    - abate o tronco;
    - cava ou enche a coluna até à altura do caminho;
    - limpa folhas e plantas nos 2 blocos por onde se passa;
    - só depois põe o `dirt_path`.

Ordem: RP.2 → RP.7 → RP.5 + RP.9 (com o RP.2 lá dentro, como critério do cartógrafo) → RP.4 → RP.8 + RP.6 → RP.3 → RP.1. Tudo antes do lote 4, em vários PRs.

## Terceiro playtest (2026-12-08): a vila parou e não fez muros

Vila "Ribeira Alegre", junto a um rio, com fastgrowth, deixada a correr vários minutos.

| Item | Queixa | Causa (medida no save e no log) | Correção |
|------|--------|-------|----------|
| RT.1 | Os muros não são feitos | O construtor era trazido para o centro sempre que se afastava mais de 64 blocos (`LevelBuilders`). O vigia tinha marcado 3 postes de luz a 72–80 blocos. O construtor nunca lá chegava, os postes ficavam por acender para sempre e, como as candeias vêm antes da muralha, nenhuma coluna foi erguida (anel de 660 colunas, material em stock) | A trela passa a cobrir o terreno todo e a muralha (`BuilderLeash`, 192 blocos) e um construtor a meio de uma tarefa nunca é tirado dela. Um poste sem lugar por cima é esquecido em vez de prender o construtor |
| RT.2 | Os limites da vila continuam a ser um círculo à volta do centro | O `LotPlanner` só procurava lotes a 48 blocos do sino, e o cliente desenhava esse círculo. Com rio e lago à volta, o Armazém e o Mercado não cabiam. A vila dizia "falta material" (verdade só na primeira tentativa) e depois calava-se, a procurar o círculo inteiro de 3 em 3 segundos (16 ms, o dobro do orçamento) | O terreno segue a forma da vila (`Land`: 48 blocos do centro mais 32 à volta do que a vila tem, até 128). As casas contam no terreno todo. O cliente desenha a borda verdadeira. A vila diz que não tem lugar e só volta a procurar quando os lotes mudam ou passado um minuto |

Por fazer: as notícias da vila ainda só chegam a quem está a 48 blocos do centro; os trabalhadores vanilla continuam a ser procurados a 48 blocos; a muralha deixa de ser desenhada acima de 1600 colunas.

## Sexto playtest (2026-12-08): abrigo nas casas, vigia e guardas presos

Vila "Ribeira Alegre" (nível 2, gerada pelo mundo), com as casas geradas do passo 6. No log: um
arqueiro e dois villagers mortos por zombies, um deles a 46 blocos do sino.

| Item | Queixa | Causa (lida no código e no log) | Correção |
|------|--------|-------|----------|
| RS.1 | Os villagers correm para o centro da vila | O ponto de reunião (o sino, ou a praça da câmara) era o primeiro refúgio, e o único numa vila gerada pelo mundo: só os lotes construídos pelo mod contavam como abrigo. Sob alarme, quem estava em casa era tirado de lá e atravessava a vila, passando pelos zombies, para ficar ao ar livre | Os refúgios são as casas: os lotes de abrigo e qualquer cama debaixo de teto (`DefenseScan.houses`, camas a 4 blocos ou menos contam como a mesma casa; só as que estão a 32 blocos do centro e mais perto dele do que do de outra vila). A vila recolhe-se na **reduto** (`Refuges.keep`): as casas mais perto do coração da vila, uma por cada 4 villagers, 2 no mínimo. Só uma vila sem casa nenhuma se junta no ponto de reunião |
| RS.2 | Com zombies à volta da casa, o villager sai na mesma | A ordem não sabia quem estava dentro de casa | `Situation.indoors`: quem está dentro de uma casa, debaixo de teto e sem hostil lá dentro (nenhum a 5 blocos que ele veja). Com hostis a menos do raio de perigo dessa casa, fica (`CivilianProtocol`), com ou sem alarme. Sem alarme fica sempre. Só sai para o reduto com o alarme a tocar e o caminho livre |
| RS.3 | O vigia faz pouco | Ficava 30 s parado num ponto alto e 30 s a ir para **um** ponto da ronda: um ponto por minuto, e só procurava escuro uma vez em cada paragem | Anda a ronda sem parar (`LevelDefense.lookOut`), 3 s em cada ponto (8 s nos 4 mais altos) a olhar para fora da vila; em cada paragem procura um sítio escuro. Usa as mesmas rondas dos guardas, por isso também não fica preso |
| RS.4 | Os guardas ficam presos em sítios sem sentido, com o caminho livre | Quatro causas. **(a)** Um guarda contratado tem "casa" de 32 blocos à volta do sino, e o ataque vanilla (`MeleeAttackGoal.canContinueToUse`) larga, a cada tick, um alvo que esteja fora dela: mandado contra um zombie a mais de 32 blocos do sino, o guarda ficava parado à frente dele. Os testes não o apanhavam: os guardas de teste não tinham casa. **(b)** Hostis em cavernas debaixo da vila contavam como ameaça ("visto" é só distância), e os guardas iam pôr-se por cima deles. **(c)** A ronda era um carril: o guarda ia sempre para o ponto a seguir ao mais próximo, sem memória; um ponto inalcançável (em cima de uma árvore, de um telhado, da própria muralha: a altura vinha do mapa de alturas) prendia-o para sempre. **(d)** Um guarda a lutar com algo que a vila não conta como ameaça era puxado para a ronda duas vezes por segundo | **(a)** Sob ordens a casa não prende o ator (`Actor.isWithinHome`); a casa acompanha a ronda da vila (`LevelDefense.keepHome`). **(b)** `ThreatFilter.buried`: 3 blocos cheios seguidos por cima da cabeça é caverna, não é ameaça. **(c)** `Rounds`: a rota é uma sugestão. Um ponto de que o guarda não se aproxima em 5 s fica fora das rondas de todos durante 2 minutos; ao terceiro seguido, o guarda passeia 10 s à vontade e volta a entrar na ronda onde estiver. Os pontos em cima de coisas, ou dentro de lotes, já nem entram na rota (`GuardRoutes.walkable`). **(d)** Ronda e descanso não mexem num guarda que está a lutar. E uma ameaça a que nenhum guarda chega em 8 s é deixada em paz meio minuto (`Pursuit`), a não ser que se mexa |

Para o próximo playtest: o log diz, uma vez por ponto, `no way to the round's point at x y z` e
`its guards found no way to <mob>`, e `/citymustgrow debug threats` mostra `indoors`, os pontos de
ronda sem caminho e as ameaças fora de alcance.

Quem fica em casa é mantido a 2 blocos do meio dela (`CivilianCommands.stayIn`): entregue a si
próprio, um villager sai por uma porta a 3 blocos e, cá fora, já tem de correr para outra casa. Se
se afastou, volta ao meio; se a cabeça dele escolheu um caminho que o leva para longe do meio (um
passeio, o trabalho, o sino), o caminho é cancelado. Isto é feito a cada tick
(`LevelDefense.holdIndoors`), não só a cada ordem: de meio em meio segundo não chegava, o villager
alcançava a porta entre duas ordens e o teste falhava uma vez em cada cinco.

Por fazer: o pânico vanilla ainda pode fazer um villager sair de casa ao ver um zombie (a ordem
puxa-o de volta para o meio da casa de meio em meio segundo, mas não lhe tira o pânico); as casas
de camas não sabem onde é a porta (o villager vai para junto da cama); uma ameaça fora de alcance
continua a contar para a vila não estar calma (não começa obras enquanto ela lá estiver); a vista
dos villagers continua a não precisar de linha de vista à superfície (um zombie atrás de uma
parede conta).

### Avisos da vistoria no log do sexto playtest

No log, duas das três casas geradas acabaram "with problems: [PATH]" e uma quinta "[ROOF]", e a
vila foi logo "reparar" a quinta. Lido no log, no save (os blocos das duas quintas, lidos dos
ficheiros de região) e reproduzido em GameTest:

| Item | Aviso | Causa | Correção |
|------|-------|-------|----------|
| RV.1 | Casa acabada "with problems: [PATH]" | Falso alarme de ordem. A vistoria (R2.8) perguntava pelo caminho à porta no instante em que a casa acabava; o caminho é posto depois, quando a necessidade o pede (no log, 1 a 20 s depois: `lays 15 blocks of footpath`). As mesmas três receitas, construídas num teste, ficam sãs com o caminho posto | A vistoria ao acabar só olha para os blocos (porta, cama, telhado, campo). O caminho à porta é perguntado quando o caminho é posto (`LevelGrowth.layWays` → `BuildingInspection.opensOntoAWay`); se mesmo assim a porta não dá para caminho nenhum, o log diz `the door of its <edifício> at x y z opens onto no way, even with its footpath laid` |
| RV.2 | Quinta acabada "with problems: [ROOF]", e reparada sem fim | Dano verdadeiro, com o nome errado. Alguém caiu em cima da terra arável (`FarmBlock.fallOn`: quem cai de mais de meio bloco transforma-a em terra, e o trigo salta). No save: 1 talhão na primeira quinta, 3 na segunda, terra com ar por cima; o modelo tem humidade 7, por isso não secou. "Telhado" era a camada mais alta do modelo, que numa quinta é o trigo. A reparação só via o trigo em falta (terra não é "bloco em falta") e voltava a pô-lo em cima de terra, onde não se aguenta: paga, não resolve, e repete | O telhado é a camada mais alta do **corpo** do edifício (um trigo, uma lanterna ou um sino por cima não são telhado). Terra arável pisada é um problema próprio (`Problem.FIELD`, `BuildingInspection.trodden`), e a reparação conta-a como dano (`LevelRepairs.damage`): lavra primeiro, semeia depois |

Não se sabe quem pisou as quintas (o construtor, um villager, um zombie ou o jogador): o save só
mostra o resultado. Por fazer: impedir que a gente da vila pise as suas próprias quintas (precisa
de um mixin no Fabric; o NeoForge tem evento); a quinta só é olhada pela reparação depois de um
ataque ou ao acabar, por isso um talhão pisado em tempo de paz fica à espera do próximo.

### Tempo da decisão de construir no sexto playtest

No log, seis decisões passaram o orçamento de 8 ms: 14, 19 e 41 ms nas três primeiras da sessão,
depois 9,7 a 10 ms. O orçamento é só um aviso (a decisão não é cortada): o custo é um soluço num
tick, uma vez por obra começada.

Medido com cronómetros temporários em cada fase, num GameTest que decide 14 vezes seguidas:

| Fase | Sem memória | Com memória |
|------|-------------|-------------|
| Primeira decisão (a frio: modelos lidos pela primeira vez, classes por carregar) | 16,8 ms | 13,8 ms |
| Decisão seguinte, começa uma casa | 4,9 a 5,9 ms | 3,9 a 4,0 ms |
| Decisão sem terreno livre (procura a terra toda uma vez) | 11,6 ms | 8,9 ms |
| Decisões seguintes sem nada de novo | 4,9 a 7,3 ms | 1,2 a 1,9 ms |

| Item | Causa | Correção |
|------|-------|----------|
| RD.1 | O gerador de estruturas desenhava as mesmas casas de raiz várias vezes por decisão: para saber o custo de cada resposta (9 perguntas por decisão), para escolher o que erguer, para a casa mais pequena e para o que cada casa passaria a ser ao ser melhorada. Cada desenho custa cerca de 2 ms (9 ms o de dois andares) e dá sempre o mesmo resultado | `Structures` lembra-se das últimas 128 receitas e dos últimos 128 projetos (`Remembered`): uma receita dá sempre o mesmo projeto e um pedido a mesma receita. `Structures.generate`, pedido às claras, desenha sempre (os testes e o debug olham para o plano) |

O que **não** era a causa: procurar terreno pesa 0,05 a 0,8 ms numa decisão normal (3,7 a 4,6 ms
quando não há terreno e a terra toda é percorrida; fica lembrado durante algum tempo). A cache do
gerador não mexe na primeira decisão da sessão, que continua acima do orçamento: é ler os modelos
pela primeira vez.

O aviso passou a dizer para onde foi o tempo: `took X ms to decide what to build (budget 8 ms): Y ms
looking for room, N structures drawn`.

Não medido: o tempo no mundo do playtest (vila maior, terreno verdadeiro). Os números acima são do
terreno plano dos testes.

## Regras de trabalho

- Cada lote termina com build completo (`./gradlew build`, ambos os loaders) e PR com o que ficou por fazer.
- Item que precisa de desenho novo e não cabe no lote fica marcado "em parte" no roadmap, com o motivo.
- Dependências: R2.22 usa a R1.11 (cana → papel); R3.13 liga à reputação (R4.9); R1.24 liga ao R4.7.

## Estado

- [x] Lote P (playtest: RP.1–RP.9)  - [x] Lote 1 (R3.16 em parte: visão escalonada por fazer)  - [x] Lote 2 (R3.18/R3.19/R3.21 em parte)  - [x] Lote 3 (R3.26/R3.27/R3.29 em parte)  - [x] Lote 4 (R3.11 em parte)  - [x] Lote 5 (R2.22 simplificado: todas as vilas)  - [x] Lote 6 (R4.12 por decisão: o mercador é o nosso ator)
- [x] Lote 7 (R1.23 em parte: sem encantamentos, catálogo vanilla)  - [x] Lote 8 (R2.7 sem andaimes, R2.14 só degradação, R2.15 sem planeamento repartido)  - [ ] Lote 9  - [ ] Lote 10  - [ ] Lote 11  - [ ] Lote 12
