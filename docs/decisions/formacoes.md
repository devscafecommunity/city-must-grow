# Formações — ordens às tropas por teclas

> Pedido (2026-12-20, pt-BR): «Formacoes> Um menu com hotkeys que permite comandar formacoes a tropas sob
> controle». No espírito das ordens de batalha do Mount & Blade (Warband/Bannerlord): escolher quem
> (todos, infantaria, atiradores, cavalaria) e depois a ordem — segue-me, mantenham a posição, carregar,
> avançar/recuar, linha, muralha de escudos, ordem dispersa, coluna, cunha, círculo, fogo à vontade /
> cessar fogo, montar / apear.

Estado: **feito** no ramo `feat/formacoes` (por cima de `fix/vilas-e-mapa`). Hoje comanda-se o
**séquito** (mercenários e companheiros, tavernas-e-mercenarios §7); a guarnição de uma vila governada
pelo jogador fica com a porta deixada (§7).

## 1. Decisões

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| Como se abre | ecrã; chat; sobreposição no HUD | **sobreposição no HUD** (tecla **G**, «Ordens às tropas»), sem ecrã: o jogador continua a andar e a lutar com o menu aberto | como no Warband; um ecrã parava o jogador no meio da batalha; «chat-free» |
| Como se escolhe | rato (roda); teclas numéricas | **teclas 1–9**: grupo → página → ordem (três toques depois do G); G de novo volta uma página, e do topo fecha (a dica diz «G: voltar» / «G: fechar»); fechado sozinho após 10 s | os F-keys do Warband; as teclas da barra rápida são lidas **no início do tick do cliente**, antes do vanilla: com o menu aberto nunca mudam o slot da mão |
| Grupos | por tropa; por classe | **por classe**: Todos, Infantaria, Atiradores, Cavalaria. A classe lê-se da persona: com cavalo (`steed`) é cavalaria (montada ou não), com arco/besta na mão é atirador, o resto infantaria | as classes do Warband; a árvore de tropas já separa o resto (§ arvores-de-tropas) |
| Páginas | uma lista; por tipo | **Movimento** (segui-me, mantenham esta posição, carregar, avançar, recuar), **Formação** (linha, muralha de escudos, ordem dispersa, coluna, cunha, círculo), **Tiro** (fogo à vontade, cessar fogo), **Montada** (montar, apear) | F1–F4 do Warband; cada página muda uma coisa só |
| Onde vale a ordem | onde o jogador aponta; onde está | **onde o jogador está e para onde olha** quando a ordem chega ao servidor | sem raycast nem cursor; «mantenham esta posição» do Warband é onde o capitão está |
| Avançar / recuar | — | **8 blocos** para a frente/trás do chão mantido (ou do jogador, se seguiam): passam a manter | Warband |
| Ordem de batalha | um bloco só; por classe | **cada classe forma o seu bloco**: infantaria à frente, atiradores 2 blocos atrás da última fila da infantaria, cavalaria no flanco direito (3 blocos) | os atiradores atiram por cima; a cavalaria não atropela |
| Seguir | atrás do jogador | a frente do bloco **3 blocos atrás do jogador**, virada para onde ele olha; a mais de 32 blocos são postos ao lado dele (como antes) | o comportamento antigo do séquito, agora em forma |
| Carregar | — | cada um ao inimigo mais perto (até 24 blocos), nunca a mais de 40 do jogador; sem inimigos, ficam à volta dele | |
| Manter / seguir com inimigos | perseguir; ficar | luta **o que chega a 10 blocos do seu lugar**, e volta a ele; mais longe deixa estar — nem o escolhe como alvo (o objetivo de alvo do ator lê o posto do `Drill`): entre dois passos da formação um alvo longe arrastava-os 5–6 blocos (achado pelo GameTest). O atirador em formação **atira de onde está** e não persegue (`holdGroundUntil`) | uma formação que se desfaz ao primeiro zombie não é formação |
| Muralha de escudos | só mais apertada; escudos | **apertada** (8 por fila, 1 bloco) **e escudo levantado** sempre que não está a golpear | «tight, shields front» |
| Cessar fogo | — | o atirador **não puxa o arco** (`ActorBowGoal` não arranca) e larga o alvo | |
| Apear / montar | regra nova; regras da sela | **as regras da sela** (`core.defense.cavalry.Saddle`): «apear» conta como «ir descansar» — a cavalo apeia e o cavalo fica preso onde ficou; a pé fica a pé. «Montar» devolve a decisão à sela: cavalo ao lado → monta; perto → vai buscá-lo (e a formação espera por ele) | sem tabela paralela; os cavaleiros montados já sabem tudo isto |
| De frente | — | no seu lugar, **olhos em frente**: nem o olhar para o jogador nem o olhar à volta (os objetivos de olhar do ator ficam parados enquanto está no posto) | uma linha onde cada um olha para seu lado não parece linha (achado pelo GameTest) |
| Guardar | sim; não | **não**: as ordens duram enquanto o jogador está no servidor; quem volta encontra os seus a seguir em linha | como cada batalha do Warband; o séquito é efémero (corpos dados de novo) |
| HUD | por cima das cabeças; linha | **canto inferior direito, por cima da barra rápida, dos corações e da comida** (longe do minimapa e dos avisos): uma linha por classe — «Infantaria (5): Em posição · Muralha · Fogo livre · Montados»; e a ordem gritada na barra de ação («Infantaria: Muralha de escudos!») | o nome por cima da cabeça já diz quem é |
| Interruptor | — | **nenhum** | não penaliza nada; sem séquito o G diz «Ninguém sob o teu comando» |
| Protocolo | — | **38**: `FormationCommand` (cliente → servidor: grupo + ordem) e `FormationState` (servidor → cliente: as linhas do HUD, mandadas só quando mudam) | |

## 2. As formas (core)

`core.formation.Shape` dá os lugares de *n* homens no referencial da formação (direita, frente; a frente
ao meio na origem, as filas para trás, a última fila curta centrada). `Ground` converte para o mundo
com o *yaw* do Minecraft (0 = sul, +z; 90 = oeste; direita = um quarto de volta à frente).

| Forma | Por fila | Entre homens | Entre filas |
|---|---|---|---|
| Linha | 10 | 1,5 | 1,5 |
| Muralha de escudos | 8 | 1,0 | 1,0 |
| Ordem dispersa | 8 | 3,0 | 3,0 |
| Coluna | 2 | 1,5 | 1,5 |
| Cunha | 1, 3, 5… (ponta à frente) | 1,5 | 1,5 |
| Círculo | anel virado para fora; raio = max(1,5; n·1,5/2π); o da frente no ponto | 1,5 ao longo do anel | — |

Tabelas de geometria em `ShapeTest`, `GroundTest`, `DeploymentTest`; ordens em `FormationsTest`.

## 3. Como corre

- Cliente: `client.formation.ClientFormations` (menu `OrderMenu`, puro e testado; `FormationHud`;
  tecla `FormationKeys.MENU`), ligado nos dois loaders (tecla, HUD, recetor, tick de início).
- Servidor: `common.formation.Warband` guarda as ordens por jogador; cada passo do séquito
  (`RetinueBodies`, a cada 10 ticks) chama-o como `Steering`: `Deployment` dá o posto de cada um e
  `Drillmaster` leva o corpo lá (andar, correr a mais de 6 blocos, parar e virar-se de frente, lutar
  perto do posto, carregar). O que as ordens pedem ao corpo vive no `Drill` do ator (cessar fogo,
  muralha, a pé, olhos em frente), renovado a cada passo por 30 ticks: um soldado que deixa de ser
  comandado volta aos seus hábitos em segundo e meio.
- Sem ordens, o séquito faz o que fazia: segue (agora em linha atrás do jogador).

## 4. Verificação

- Unitários (todos verdes): core 2495 (46 das formações: formas, chão, ordens, posições), protocolo 63
  (5), common 267 (4: nomes do fio = do core; `Drill`), client-common 96 (8: menu, linha do HUD, chaves
  de língua nos dois ficheiros e nenhuma órfã), api 12, ui-kit 23.
- GameTests: Fabric 242/243 e NeoForge 242/243 — as falhas são as instáveis conhecidas de `main`
  (`villagers_work_fields_and_forest_but_never_player_builds`; `the_cartographer_walls_the_village_and_leaves_its_ways_open`).
  Os quatro novos: a linha mantida quando o jogador se afasta, de frente; muralha de escudos com escudos
  levantados sem inimigos e arqueiro que não puxa o arco com um inimigo ao alcance até «fogo à vontade»;
  inimigo a 14 blocos que nenhum toma por alvo enquanto mantêm, e carregado quando mandados; cavaleiro
  que apeia, fica a pé e volta a montar por ordem.
- Client GameTest: o G e as teclas 1–9 reais (o slot da mão não muda), as três páginas do menu e as
  tropas em muralha e em cunha, vistas de cima.
- Mutantes: 10 no core, 6 em client-common/common, 5 nos GameTests — todos mortos (lista no PR).

![Menu: a quem](img/formacoes-menu-grupos.png)
![Menu: as páginas](img/formacoes-menu-paginas.png)
![Menu: movimento](img/formacoes-menu-movimento.png)
![Muralha de escudos mantida](img/formacoes-muralha.png)
![Em cunha](img/formacoes-cunha.png)

## 5. Para depois

- **Guarnição**: o jogador que governa uma vila (irmão `feat/direito-de-reinar`) comanda também a
  sua guarnição — porta marcada `// WAVE2-DIREITO-DE-REINAR:` em `Warband.steer` (juntar os corpos
  da guarnição aos seguidores).
- Apontar o chão com o olhar (raycast) em vez de usar o sítio do jogador; arrastar a frente (Bannerlord).
- Mais perto / mais espaçado (Warband), «virar para» e formações por grupo à escolha (F-keys próprias).
- Atiradores a cavalo a atirar em movimento (arvores-de-tropas §11).
- Ordens mantidas fora do alcance de vista: um corpo num pedaço descarregado volta a ser dado ao lado
  do jogador (os corpos do séquito são efémeros).
