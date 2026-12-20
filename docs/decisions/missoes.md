# Missões: o que o jogador ganha no lugar das vilas vanilla

> Pedido (2026-12-19): «não adianta nada tirar as vilas e deixar um vazio no lugar, o user deve
> receber algo melhor do que foi tirado». Duas partes: o cartão das pessoas organizado (com as trocas
> dentro dele, decisão 1) e **missões procedurais que sejam interessantes**, «caso contrário vai ser
> só um monte de fetch quests».
>
> Respostas do utilizador (2026-12-19):
> - o uso abre sempre o nosso cartão, que tem uma opção para as trocas;
> - dão missões as **pessoas** (no cartão) e o **quadro da vila** (Village Board), como mural;
> - as missões **podem criar coisas no mundo** (acampamentos, covis, ruínas, emboscadas) com mobs e
>   blocos vanilla, mas **quando acabam o mundo volta a ser como era**, «caso contrário vai ser só
>   griefing no mapa»;
> - ordem: este documento e o cartão novo primeiro, depois as missões por fatias.

## 1. O que o vanilla dava e o que damos

O villager vanilla dá trocas e pouco mais. O mod já tirou a vila vanilla e pôs uma que cresce,
casa, troca entre vilas, defende-se e lembra-se do jogador. As trocas continuam (no cartão). O que
falta é **o que fazer** com tudo isso: as missões são a porta do jogador para os sistemas que já
existem, e a recompensa é coisa que o vanilla nunca deu (§5).

## 2. A regra: nenhuma missão nasce do nada

Uma missão procedural fica aborrecida quando é um sorteio («traz 10 X», «mata 5 Y»). Aqui cada
missão **nasce de um problema que a simulação já tem** e que se vê no mundo, e **resolvê-la muda a
simulação**. Se o problema desaparece por si (a vila comprou o material, a caravana chegou), a
missão acaba e o jogador é avisado: a vila não espera por ele (como os favores, decisão
conversas-e-relacoes).

Uma missão é a soma de quatro partes, todas escolhidas pela semente do mundo, da vila e do dia
(determinístico, como o resto do core):

| Parte | O que é | Exemplo |
|---|---|---|
| **Origem** | o problema real, lido do estado da vila | 7 ameaças à volta; dois rivais; obra parada por falta de vidro; caravana atrasada |
| **Forma** | o que o jogador faz | escoltar, investigar, mediar, explorar, defender, entregar, procurar |
| **Reviravolta** | uma complicação a meio, sorteada entre as que a origem admite | a emboscada; o mercador que desvia a carga; o «monstro» era um aldeão zombificado |
| **Escolha** | como acaba, com consequência | curar o zombie ou matá-lo (mercy); devolver a carga ou ficar com ela (honesty); dar razão a um dos rivais |

A escolha mexe no que já existe: a conduta do jogador (`Conduct`: generosidade, honestidade,
misericórdia, valentia), a relação com cada pessoa envolvida, o boato que corre (`Acquaintances.Word`)
e o estado da vila (stock, obra, ameaça, ligação a outra vila). Duas pessoas da mesma vila podem
querer finais opostos: ajudar uma pode irritar a outra.

## 3. Catálogo de origens (por sistema existente)

| Origem | Lida de | Formas | Reviravoltas possíveis | Escolhas |
|---|---|---|---|---|
| **Covil** | `ThreatMap` (ameaças que voltam ao mesmo sítio) | encontrar e limpar um acampamento criado no mundo (§4) | era um aldeão desaparecido zombificado; o covil tem um prisioneiro | curar/matar; libertar o prisioneiro e levá-lo à vila dele |
| **Escolta** | `Caravan` na estrada (`network`) | acompanhar a caravana física até ao destino | emboscada de illagers; o caravaneiro desvia parte da carga | denunciá-lo ou aceitar suborno; salvar a carga ou as pessoas |
| **Rivais** | `Bond.RIVALS` entre duas pessoas | ouvir os dois (cartão), juntar provas (memórias, quem viu o quê) | um mente; há um terceiro que lucra com a briga | dar razão a um, reconciliar (custa presentes certos, `Tastes`), ou expulsar |
| **Boato** | `Acquaintances.Word` e `Deed` | investigar quem fez o quê: suspeitos são pessoas da vila, pistas vêm das suas rotinas, gostos e memórias | o culpado é amigo de quem pediu | expor, encobrir, chantagear (conduta) |
| **Obra parada** | `LevelGrowth`/`GrowthProgram` à espera de um material que a vila não produz | expedição a um sítio concreto do mundo (ruína criada, §4, ou bioma no mapa) | o sítio está guardado; outra vila também o quer | trazer tudo, partilhar com a outra vila (relação entre vilas) |
| **Amor** | `Courtship`, casamentos entre vilas, fugas | levar a carta, convencer a família, trazer de volta quem fugiu | a família tem razão; o par já não quer | ajudar a fuga ou trazer de volta |
| **Desaparecido** | aldeão que saiu e não voltou (vagueia, morreu, foi levado) | seguir o rasto (pegadas, testemunhas) | está bem e não quer voltar | forçar, deixar ficar, mediar |
| **Vila a morrer** | `Decline`, vila abandonada | escoltar colonos, reerguer a câmara | os colonos são de uma vila rival | aceitar ou recusar; ficar como fundador |
| **Mapa** | cartógrafo e mapa do reino | explorar e marcar um sítio por descobrir; achar caminho para uma estrada nova | o sítio é perigoso | partilhar o mapa com uma vila ou com outra |
| **Cerco** | noite de ataque anunciada pela guarnição | comandar a defesa ao lado das tropas | um muro cede | proteger as casas ou as pessoas |

Missões **encadeiam**: o prisioneiro libertado do covil é de outra vila e abre uma missão lá; o
mercador denunciado deixa uma caravana sem dono; o rival expulso aparece noutra vila a falar mal do
jogador.

## 4. Coisas criadas no mundo, e o mundo devolvido

As missões podem pôr no mundo um **sítio** (acampamento de illagers, covil, ruína com o material,
caravana emboscada) feito só de blocos e mobs vanilla. Para não ser griefing:

- **Onde:** só em terreno natural (as regras dos trabalhadores: blocos naturais, nada construído
  por cima), fora da terra de qualquer vila e longe de tudo o que não é natural (camas, blocos de
  jogador, contentores), e nunca perto do ponto de nascimento de um jogador.
- **Livro de obra:** o sítio guarda cada bloco que mudou e o que lá estava, e cada mob que criou
  (marcado como da missão).
- **Devolução:** quando a missão acaba (cumprida, falhada, expirada, abandonada), o sítio é
  desfeito: cada bloco volta ao que era **se ainda for o que a missão pôs** (se um jogador mudou
  esse bloco, fica o do jogador); os mobs marcados que restam saem; os contentores do sítio
  esvaziam-se antes. Um chunk descarregado é devolvido quando volta a carregar.
- **Prazo:** todo o sítio tem um prazo máximo; passado ele, é devolvido mesmo sem missão.
- Comando `debug quest sites` lista os sítios por devolver; `debug quest restore` força.

## 5. Recompensas: melhor do que o vanilla

| Recompensa | Como |
|---|---|
| **Fama e títulos** | «Amigo de Campo do Sol», «Campeão», «Fundador»: aparecem no cartão de cada pessoa da vila e mudam a primeira impressão (`Conduct.regard`) |
| **Relação** | com quem pediu e com quem beneficiou; pode baixar com quem perdeu |
| **Encomendas e trocas exclusivas** | desbloqueia `RareEnchant` e ofertas que só existem para quem fez a missão |
| **Casa ou lote** | a vila reserva um lote para o jogador (o `LotPlanner` já planeia lotes) |
| **Gente que segue** | um aldeão ou soldado (as tropas já existem) acompanha o jogador por uns dias |
| **Itens com história** | um item único com nome e descrição da missão («Lâmina de Rita Nogueira, tirada do covil do Vale») |
| **Mapa** | sítios revelados no mapa do reino |
| **Para a vila** | o material chega, a obra anda, a ameaça some, a ligação a outra vila abre: a vila cresce por causa do jogador |

Esmeraldas só como parte, nunca a recompensa toda.

## 6. Onde se recebem e seguem

- **Pessoas:** o separador «Missões» do cartão mostra o que aquela pessoa pede, com a razão dita por
  ela (fala, como os temas de conversa). Quem pede depende da origem: o rival pede pelo rival, o
  caravaneiro pela escolta.
- **Quadro da vila:** mural com as missões da vila inteira (as da câmara, do cartógrafo, da
  guarnição) e as que as pessoas puseram lá.
- **Diário:** ecrã do kit com as missões aceites, o passo em que estão, o prazo e um marcador no
  mapa do reino.
- **Multijogador:** cada missão é de quem a aceitou (UUID); uma origem só dá uma missão de cada vez
  (dois jogadores não limpam o mesmo covil por duas missões).

## 7. Arquitetura

- `core.quest` (puro, determinístico): `Quest` (origem, forma, reviravolta, passos, escolhas,
  prazo), `QuestSource` (uma por origem do §3, porta que lê o estado e propõe), `QuestBoard` (o que
  a vila oferece hoje), `QuestLog` (o do jogador), `Reward`. As origens são registáveis pela API
  (Open/Closed), as falas e pesos por data pack.
- `common.quest`: `QuestSavedData`, os passos que precisam do mundo (chegar a um sítio, matar
  marcados, falar com alguém), `QuestSite` (livro de obra e devolução, §4).
- Cliente: separador do cartão, mural no quadro, diário.
- Configuração: secção `quests` com `enabled`, prazo máximo dos sítios e distâncias.

## 8. Fatias (um PR cada)

1. **Cartão novo** (separadores Conversa, Relação, Trocas, Encomendas; Missões vazio) e trocas
   redesenhadas.
2. **Núcleo das missões** + diário + mural + origens que não mexem no mundo: **Rivais** e **Boato**.
3. **Sítios no mundo** (§4, com GameTest de devolução) + **Covil**.
4. **Escolta** e **Obra parada**.
5. **Amor**, **Desaparecido**, **Mapa**.
6. **Vila a morrer**, **Cerco**, cadeias entre vilas, recompensas grandes (casa, títulos).

Cada fatia: testes no core, GameTest, defeitos injetados, docs.

## 9. Estado

**Fatia 1 (cartão e trocas):** feita. Ver [`ui-kit.md`](ui-kit.md), «Cartão e trocas».

**Fatia 2 (núcleo, diário, mural, Rivais e Boato):** feita.

- Núcleo puro em `core.quest` (ver [`../architecture.md`](../architecture.md), «Missões»).
- **Rivais**: o pedinte quer razão contra o rival. Ouve-se o rival e uma testemunha; a reviravolta
  é quem mente, ou um terceiro que atiça os dois (e então é preciso confrontá-lo). Acaba a dar razão
  a um (justa ou injustamente: honestidade ±5), a reconciliá-los (misericórdia; o problema acaba de
  vez) ou a desmascarar quem atiçou.
- **Boato**: alguém fala nas costas do pedinte. Dois ou três suspeitos (rivais e faladores), cada um
  com um álibi e alguém que o abone; confirmar os álibis é opcional, e só o do culpado cai. Acusar
  o certo é justo; um inocente, injusto (e fica magoado); deixar estar é misericórdia.
- Recebem-se no separador **Missões** do cartão (ouvir, aceitar, perguntar sobre ela, decidir) e no
  botão **Missões** do livro do quadro; seguem-se no **diário** (tecla J): passos feitos e por fazer,
  dias, como acabou, desistir (custa honestidade e a estima de quem pediu).
- Recompensas desta fatia: relação, conduta e esmeraldas do tesouro da vila (só as que tem).
- Interruptor: sistema `quests` em `systems` da configuração do servidor.
- Ainda sem títulos nem itens com história (fatias seguintes).

![Missões no cartão](img/missoes-cartao.png)
![Diário de missões](img/missoes-diario.png)

## 10. No mapa

> Pedido (2026-12-19): «as missões têm de interagir com o mapa».

Cada missão tem um sítio no mapa do reino (ver [`mapa-do-reino.md`](mapa-do-reino.md), §8):

- **Onde manda a seguir** vem do plano, que a origem refaz da oferta (por isso é determinístico, como o
  resto): `core.quest.QuestTargets` dá, por ordem, quem falta ouvir e é preciso, depois quem se pode
  ouvir; quando a missão já se pode resolver, quem pediu vem à frente. Uma missão acabada não manda a
  lado nenhum.
- O servidor põe cada pessoa onde está o seu corpo; fora de vista, no centro da aldeia.
- Uma **oferta** (de uma aldeia que está no mapa) é um «!» sobre a aldeia, para o jogador saber onde
  há trabalho, como no Bannerlord.
- No mapa, a lista de missões encontra-as; o cartão marcha até lá (a marcha segue a pessoa e acaba com
  a missão) e segue a missão no **minimapa**, com uma seta na borda e a distância e o rumo por baixo.
- No **diário**, o botão **No mapa** abre o mapa na missão.

![Mapa aberto do diário](img/mapa-aberto-do-diario.png)

## 11. Tarefas: missões que vivem do mundo à volta da aldeia

> Pedido (2026-12-20): «Melhoras nas mecânicas de jogo, adicionar mais tasks».

As primeiras missões (Rivais, Boato) eram só de ouvir pessoas. Com bandidos, covis, tabernas,
viajantes, livros e a fome das aldeias já no jogo, há problemas de sobra **lá fora** a que o jogador
pode acudir. Estas são as **tarefas** (*errands*): cada uma nasce de uma **pista** que o servidor lê
à volta da aldeia, pede **um feito no mundo** (seguido pelo servidor, sem confiar no cliente) e acaba
com quem pediu, com uma escolha.

### 11.1 Os seis tipos

| Tipo | Nasce de (pista) | Quem pede | O feito | Recompensas (escolha) | Falha |
|---|---|---|---|---|---|
| **Covil** (`hideout`) | um sítio de covil de bandidos a menos de 400 blocos, de pé ou ainda por ver, nunca limpo | um soldado (senão qualquer adulto) | limpar o covil: o chefe morto (o sítio fica `CLEARED`) | 8 esmeraldas do tesouro + saque (`quests/bounty`) + relação +10; **ou** nada (+20, favor visto) | prazo (8 dias); o sítio não aguenta cabana (`UNSUITABLE`) |
| **Salteadores** (`raid`) | a aldeia foi assaltada há 3 dias ou menos | um soldado | matar 3 bandidos a 192 blocos da aldeia | 4 esmeraldas + relação +10; **ou** nada (+18, favor) | prazo (5 dias) |
| **Caçada** (`hunt`) | a vigia viu 6 ou mais inimigos nos últimos 3 dias | um soldado | matar 8 monstros a 96 blocos da aldeia | 3 esmeraldas + treino de combate + relação +8; **ou** nada (+14, favor) | prazo (4 dias) |
| **Fome** (`famine`) | a aldeia está há dias com falta de comida | qualquer adulto | levar 16 de uma comida (pão, batata assada, bacalhau cozinhado, cenoura) a quem pediu; vai logo para o armazém | dar (+15, presente visto); **ou** vender (4 esmeraldas, +4) | prazo (4 dias) |
| **Carta** (`letter`) | uma aldeia vizinha a menos de 1200 blocos (a mais próxima) | qualquer adulto | levar a carta selada (papel com nome, sem item novo) ao centro da vizinha | 3 esmeraldas + relação +10 + treino de fala | prazo (3 dias + 1 por 250 blocos, até 8); a vizinha desaparece |
| **História de viajante** (`tale`) | a aldeia tem taberna (os viajantes, o bardo, contam o que viram) | qualquer adulto | chegar ao sítio da história, a 120–280 blocos | ficar com tudo (livro de perícia + moedas, `quests/tale_cache`); **ou** repartir (o livro, 6 esmeraldas para o armazém, +12, presente) | prazo (5 dias) |

Toda a tarefa acabada escreve uma linha na **crónica** da aldeia (`quest_<tipo>`), contada em prosa
como os outros factos (`Beats.FACTS`, duas maneiras em cada língua). Acertá-la dá o treino de
«missão» da ficha, como as outras.

### 11.2 Regras

- **Nenhuma tarefa nasce do nada**: sem a pista, não há oferta (teste por tipo). As pistas são lidas
  só quando o quadro é visto; os bandidos só dão pistas onde andam (interruptor `bandits`).
- **Uma de cada vez por problema**: o covil é a origem (`hideout:x,z`), por isso duas aldeias à volta
  do mesmo covil não o dão a dois jogadores ao mesmo tempo (§6).
- **Nada se constrói** para as tarefas (§4): o covil já é dos bandidos; a história não põe baú
  nenhum — o que se encontra é contado e repartido com quem pediu.
- O quadro mostra agora **3** ofertas por época (eram 2), para as tarefas não taparem as missões das
  pessoas.
- Os números estão numa tabela por tipo (uma classe pequena cada, em `core.quest`); o que se ganha em
  itens vem de **tabelas de saque** de data pack (`data/citymustgrow/loot_table/quests/*.json`).

### 11.3 Arquitetura

- `core.quest`: `Objective` (selado: `Talk`, `Bring`, `Reach`, `Deliver`, `Slay`, `Clear`) diz se se
  faz a falar, para onde manda o jogador e quanto um `Deed` (selado: `Arrived`, `Slain`, `Cleared`)
  o adianta; `QuestLog.advance` soma (`Quest.tally`) até ao necessário. `Lead` (selado) são as pistas;
  `Errand` é um tipo de tarefa e `ErrandSource` faz a oferta e o plano de qualquer tipo da mesma
  maneira (um passo, necessário; as escolhas da tabela + a linha da crónica). `Place` são os sítios de
  uma missão (o covil, a vizinha, o sítio da história, a própria aldeia), guardados com ela.
- `common.quest`: `QuestLeads` (uma linha por leitor de pista), `QuestDeeds` (a cada segundo onde está
  cada jogador com missões e as cartas que leva, e os covis das suas recompensas; a cada morte, o que
  o jogador matou), `Bringing` (as coisas entregues no cartão), `QuestRewards` (saque, armazém,
  crónica, carta), `QuestLetters`, `QuestDebug`.
- Mapa: os sítios de uma missão vão no `KingdomMap.Target` (campo novo `place`; protocolo 38) e o
  mapa mostra «Ir a o covil dos bandidos» / «Ir a Vila Vizinha» com o selo do tipo
  (`quest/hideout`, `quest/raid`, `quest/hunt`, `quest/famine`, `quest/letter`, `quest/tale`).
- Diário: o passo contado mostra quantos vão («Matar monstros à volta da aldeia: 3 de 8»).
- Comandos: `debug quest leads` (as pistas da aldeia mais próxima e o que cada tipo daria),
  `debug quest errand <tipo> [force]` (toma já a tarefa desse tipo; `force` inventa a pista se o mundo
  não a tiver, para testes e capturas).

### 11.4 No ecrã

Capturas do teste de cliente (`ErrandClientTests`), feitas com o servidor de verdade: uma aldeia
fundada onde o jogador está e uma vizinha, cinco tarefas tomadas com `debug quest errand`, três
zombies mortos pelo jogador para a caçada.

![Diário: a caçada, 3 de 8](img/missoes-tarefas-diario.png)
![Diário: a fome](img/missoes-tarefas-fome.png)
![Diário em português: a história de viajante](img/missoes-tarefas-diario-pt.png)
![Mapa: a recompensa aponta para o covil](img/missoes-tarefas-mapa.png)
![Legenda: os selos das tarefas](img/missoes-tarefas-legenda.png)
![Minimapa: a história seguida, com seta, distância e rumo](img/missoes-tarefas-minimapa.png)

### 11.5 Correção pelo caminho

- Abrir o diário (ou o cartão) **noutra dimensão** dava todas as missões por falhadas («a aldeia
  desapareceu»), porque a aldeia era procurada só na dimensão do jogador. Agora procura-se em todas
  (GameTest da história de viajante olhada do Nether).

### 11.6 Ficou para a fatia seguinte

- **Escolta de caravana** (a caravana física até à vizinha) e **aldeão perdido** (um corpo posto longe
  e trazido de volta): precisam de sítios no mundo com devolução (§4, fatia 3) e da gestão do grupo
  do jogador (ramo irmão do mestre da caravana).
- O **bardo** da taberna dizer a história ele próprio (hoje quem pede é um aldeão «que a ouviu»), e as
  **missões pessoais dos companheiros**: ganchos em `TaleErrand` / `Lead.Tavern`.
- Tipos de tarefa por data pack (a tabela já é uma linha por tipo; falta lê-la de JSON).
