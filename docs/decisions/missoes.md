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
