# Mestre da caravana

> Pedido (2026-12-20, pt-BR): «Mestre da caravana> e um papel feito com papel e uma espada de ferro, que
> permite gerir a sua caravana
> 1. Permite recolher e guardar npc.s do grupo mercenarios recrutados etc. alem de permitir gerir prisioneiros
> 2, Permite abrir os menus dos npcs por exemplo os companions, permitindo trocar os equipamentos alterar
> niveis etc»

Estado: **fatia 1** no ramo `feat/mestre-da-caravana` (por cima de `fix/vilas-e-mapa`). Assenta no
séquito das tabernas (`tavernas-e-mercenarios.md` §7, §12), nos bandidos (`bandidos-e-desvantagem.md`),
nas árvores de tropas (`arvores-de-tropas.md` §4) e na ficha (`ficha-do-jogador.md`).

## 1. Decisões

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| O objeto | bloco; item | **item** `citymustgrow:caravan_master`, receita **sem forma**: 1 papel + 1 espada de ferro (nenhuma receita vanilla usa só os dois) | o pedido: «um papel feito com papel e uma espada de ferro». O modelo é o papel com a espada por cima (as duas texturas vanilla em camadas), sem textura nova |
| Onde se gere | na ficha; ecrã próprio | **ecrã próprio** do kit (`PartyScreen`), aberto ao usar o item, como a placa de identidade abre a ficha | o grupo é outra coisa que a personagem; separadores «Grupo» e «Prisioneiros» |
| Ordens | seguir só; seguir/esperar/recolher | **seguir**, **esperar aqui** e **recolher** (guardar na caravana); **chamar** traz de volta um recolhido | «recolher e guardar»: quem é recolhido sai do mundo e fica no rol do grupo |
| Quem é recolhido | corpo guardado algures; sem corpo | **sem corpo**: o corpo vai-se e nenhum é dado enquanto estiver recolhido; chamado, nasce ao lado do jogador | os corpos do séquito já eram efémeros (os dados são a verdade, `tavernas` §1); é só não dar corpo |
| Soldo de quem está recolhido | inteiro; nada; metade | **metade, arredondada para cima** (nunca de graça: um soldo de 1 continua 1) | guardar não pode ser um truque para não pagar; mas quem não luta nem anda custa menos |
| Esperar aqui | fica parado; volta ao sítio | **guarda o sítio** onde estava quando lhe disseram: luta com o que vem e volta para lá (a mais de 3 blocos) | «espera aqui» à Mount & Blade. Se o chunk descarrega, o corpo vai-se (é efémero) e é dado de novo ao pé do jogador, ainda à espera |
| Recolhidos e experiência | aprendem; não | **não aprendem**: só quem tem corpo ganha os dias de serviço | quem está na carroça não treina |
| Lugar no séquito | recolhidos não contam; contam | **contam** para o limite da Liderança | o limite é de quem o jogador consegue comandar, esteja onde estiver |
| Prisioneiros: como | todo o bandido derrotado; rendição | **rendição**: um bandido abatido a **⅓ da vida** por um jogador que **leva o mestre da caravana** (ou pelo seu séquito) rende-se com uma probabilidade; o chefe de um esconderijo **nunca** se rende | sem o item tudo fica como estava (nenhum teste de bandidos muda); o chefe continua a ser o objetivo de limpar o esconderijo |
| Probabilidade de rendição | sorte a cada golpe; uma vez | **35 %**, +25 % se o bando debandou, +2 % por nível de Liderança, **no máximo 90 %**; sorteada **uma vez** pela semente do mundo e pelo corpo | bater outra vez não volta a sortear; determinístico (`SimRandom`) |
| Prisioneiros: onde | a seguir o jogador atados; no rol | **no rol** (sem corpo), «amarrados na caravana» | nada de corpos lentos a perderem-se nos chunks; o ecrã mostra-os em 3D |
| Quantos | sem limite; pela Liderança | **3 + Liderança ÷ 2** | como o séquito, a Liderança manda |
| O que se faz com eles | só libertar; libertar, recrutar, resgatar | **libertar**, **recrutar** e **resgatar** | o pedido: «gerir prisioneiros», com as três saídas do M&B |
| Recrutar | sempre; sorte | **sorte uma vez por dia**: 10 % + 3 % por nível de Liderança + 5 % por dia de cativeiro, no máximo 60 %; quem aceita entra no séquito como **mercenário da sua tropa de bandido** ao soldo da sua tropa; precisa de lugar no séquito | perguntar outra vez no mesmo dia dá a mesma resposta (sorteio pela semente, o prisioneiro e o dia) |
| Resgatar | em qualquer lado; a quem paga | **ao pé de um taberneiro ou de um capitão da guarda** (um soldado de tropa de nível 4+, de uma vila, a 8 blocos) | o corretor de resgates do M&B está na taberna; o capitão é quem guarda a vila. Preço por nível: 4, 9, 16, 25, 36, 50 esmeraldas; o **Comércio** vende mais caro (+1 % por nível, até +30 %) |
| Menu do companheiro | ecrã de informação; menu de inventário real | **menu de contentor real** (`CompanionGearMenu`, servidor manda), registado nos dois loaders: as duas mãos e as quatro peças de armadura trocadas com o inventário do jogador | o pedido: «trocar os equipamentos»; nada de copiar itens no cliente |
| O que o companheiro veste | o equipamento da tropa vai para o menu; por cima da tropa | **por cima da tropa**: um espaço vazio deixa o equipamento da tropa (que **nunca sai** para o jogador); o que o jogador lá põe é dele e volta-lhe | sem ferro de graça a cada companheiro; o que se empresta não se perde |
| Quando parte | o equipamento perde-se; volta | **volta ao jogador** (inventário, ou aos pés se não couber), parta como partir (dispensado, sem soldo, caído) | um companheiro caído não leva a espada de diamante do jogador |
| Níveis do companheiro | perícias fixas; níveis | **níveis modestos**: experiência das lutas e dos dias de serviço (`60 × nível` mais para cada nível: 60, 180, 360…; até ao nível 10), **um ponto por nível** para subir uma perícia em 1 (máximo 20) | «alterar níveis»; contido de propósito |
| O que os níveis dão | nada; muito | **1 de vida por nível** acima do 1 e **+2 % de dano por ponto aprendido de Combate** (modificadores transitórios, dados de novo a cada corpo) | as perícias próprias do companheiro (o ficheiro dele) já estão na sua tropa; o que aprende soma. As outras perícias aprendidas ficam registadas e mostradas, sem efeito ainda (§5) |
| Experiência | só o jogador; lutas e dias | **quem mata aprende** (`5 + vida ÷ 2`, a regra das tropas); o que o **jogador** mata ensina **metade** a quem tem corpo a 24 blocos; cada **dia de serviço** dá 10 (no máximo 3 dias de uma vez) | as mesmas contas das tropas da vila (`Experience`) |
| Mercenários | equipamento livre; fixo pela tropa | **fixo pela tropa**; com a experiência que a tropa pede, o jogador **promove-o** a uma das tropas seguintes da árvore por esmeraldas: o preço de contratar a nova menos o da antiga (o Comércio desconta), e o soldo passa a ser o da nova (a Liderança desconta). A experiência que sobra fica | a promoção das árvores de tropas (`arvores-de-tropas` §4), paga pelo jogador em vez do stock da vila. Um bandido recrutado não tem árvore: fica o que é |
| Estado | no `TavernSavedData`; próprio | **`PartySavedData`** próprio (`citymustgrow_parties`, com o overworld): ordens, progresso, prisioneiros e o equipamento de cada companheiro | regra do trabalho em paralelo: não mexer nos dados partilhados. O séquito continua a ser a verdade de quem segue |
| Ligação às tabernas | o mestre substitui o séquito; porta | **porta** `RetinueOrders` que as tabernas leem ao dar corpos, ao seguir e ao pagar; sem mestre da caravana fica tudo como antes | uma linha nas tabernas; o resto é código novo |
| Interruptor | sistema novo; o das tabernas | **o das tabernas** (`taverns`): desligado, o ecrã diz que a caravana está desligada e nada se faz; a rendição precisa também dos bandidos (`bandits`) | não é uma mecânica que castiga: é gestão do grupo; nada novo a desligar |
| Formações | aqui; irmão | **no irmão** `feat/formacoes`: um único ponto marcado `// WAVE2-FORMACOES:` em `Caravan#walks` | não fazer a parte do irmão |
| Protocolo | — | **38**: `PartyView` (servidor → cliente) e `PartyAct` (cliente → servidor: abrir, seguir, esperar, recolher, dispensar, equipamento, gastar ponto, promover, libertar, recrutar, resgatar); o menu `CompanionGearMenu` | o coordenador renumera ao integrar |

## 2. Ordens e soldo

- `core.party.Stance`: `FOLLOW` (com corpo, anda atrás), `WAIT` (com corpo, guarda o sítio), `STASHED`
  (sem corpo, 50 % do soldo arredondado para cima). Uma tabela por estado, sem `if`s espalhados.
- As tabernas (`Taverns#follow`, `#payday`) perguntam à porta `RetinueOrders` quem tem corpo, quem anda e
  quanto ganha. `RetinueBodies#step` ganhou um predicado «guarda o sítio».
- `Payroll.settle(..., soldo)`: o dia de pagamento com o soldo de cada um dado de fora; o antigo fica igual.

## 3. Prisioneiros

`core.party.Captivity` (regras) e `core.party.Prisoner` (`p<número>`, persona do bandido, nível, dia em que
foi feito prisioneiro, último dia em que lhe perguntaram).

| Regra | Valor |
|---|---|
| Abatido | vida > 0 e ≤ ⅓ da vida máxima |
| Rende-se | 35 % (+25 % bando em fuga, +2 %/nível de Liderança), máx. 90 %; uma vez por corpo |
| Quantos se guardam | 3 + Liderança ÷ 2 |
| Resgate (nível 1…6) | 4, 9, 16, 25, 36, 50 esmeraldas × (100 + Comércio, máx. 30) % |
| Recrutar | 10 % + 3 %/Liderança + 5 %/dia preso, máx. 60 %; uma vez por dia |

O gancho é o dano depois de aplicado (`onLivingHurt`): o bandido que se rende sai do mundo e entra no rol.

## 4. Companheiros e mercenários

- `core.party.Progress` (xp, nível, pontos, perícias aprendidas) e `core.party.Growth` (níveis, pontos,
  vida e dano). `core.party.Promotion` (ofertas por ramo da árvore, preço, soldo, promover).
- O menu do equipamento (`protocol.CompanionGearMenu`): espaços 0–5 = mão principal, mão secundária,
  cabeça, peito, pernas, pés; armadura só onde se veste (`DataComponents.EQUIPPABLE`); *shift-clique* põe a
  armadura no seu lugar e o resto numa mão livre. O contentor do servidor escreve no `PartySavedData` a cada
  mudança; o corpo veste-o no passo seguinte (de 10 em 10 ticks).
- Ao fechar o menu volta-se ao ecrã do grupo.

## 5. Ecrãs

![O grupo: um mercenário pronto para a promoção](img/mestre-da-caravana-grupo.png)
![Um companheiro e as suas perícias](img/mestre-da-caravana-companheiro.png)
![Um ponto gasto em Combate com o rato](img/mestre-da-caravana-ponto-gasto.png)
![Um recolhido: sem corpo, meio soldo, «Chamar»](img/mestre-da-caravana-recolhido.png)
![O equipamento de um companheiro: a espada dada pelo menu já na mão dele](img/mestre-da-caravana-equipamento.png)
![Os prisioneiros, com um taberneiro por perto](img/mestre-da-caravana-prisioneiros.png)
![Um resgatado: 4 esmeraldas](img/mestre-da-caravana-resgate.png)

- **Grupo**: a lista (cara, nome, o que é e a ordem que tem, a vida), o palco com o escolhido em 3D e o
  cartão: as ordens que se lhe podem dar, vida, soldo, experiência; num companheiro os pontos e as perícias
  com «+»; num mercenário a tropa seguinte (um botão que dá a volta aos ramos, a milícia tem cinco) e
  «Promover (n esm.)». Por baixo «Equipamento» (só companheiros) e «Dispensar».
- **Prisioneiros**: a lista, o prisioneiro em 3D, «Recrutar (n %)», «Resgatar (n esm.)» (só com quem pague
  por perto; senão diz quem paga) e «Libertar».

## 6. Ficheiros

- core: `core.party` (`Stance`, `Progress`, `Growth`, `Prisoner`, `Captivity`, `Promotion`, `Party`) com regra
  própria no `ArchitectureTest`; `Retinue#promote`, `Payroll.settle(…, soldo)`.
- protocol: `PartyView`, `PartyAct`, `CompanionGearMenu`; `ProtocolVersion` 38.
- common: `common.party` (`CaravanMasterItem`, `Caravan`, `PartyViews`, `CompanionGear`, `PartySavedData`);
  `common.tavern.RetinueOrders`; ganchos em `CityMustGrow` (tick, dano, morte, ato).
- cliente: `client.party` (`PartyScreen`, `PartyWords`, `PartyNotes`, `CompanionGearScreen`).
- loaders: item, menu, payloads, ecrã do menu e o gancho do item, nos dois.
- dados: `recipe/caravan_master.json`, `items/caravan_master.json`, `models/item/caravan_master.json`, línguas.

## 7. Roadmap

- [x] **Fatia 1** (esta): item e receita; ordens seguir/esperar/recolher/chamar e dispensar; meio soldo de quem
  está recolhido; prisioneiros por rendição (libertar, recrutar, resgatar); menu real do equipamento dos
  companheiros; níveis e pontos dos companheiros; promoção dos mercenários pela árvore.
- [ ] **Depois**: efeitos das outras perícias aprendidas (Pontaria nos arcos, Equitação a cavalo, Liderança
  na moral); prisioneiros que fogem de noite se forem muitos para os guardas; deixar prisioneiros e
  recolhidos na guarnição de uma vila que o jogador comanda (`feat/direito-de-reinar`); as formações a
  lerem a ordem de cada um (`feat/formacoes`).
