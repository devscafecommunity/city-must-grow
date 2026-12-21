# Progressão da vila: nível, árvore de construções e decisão por necessidades

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **aceite** pelo operador em 2026-12-08, com os defaults da secção 12. Passo 1 (nível e
árvore) implementado; a secção 14 diz o que ficou feito e onde difere deste texto.

## 1. Contexto

O objetivo do mod é uma vila que cresce sozinha, de um lugarejo até um reino com capital, cidades
muradas e comércio, sem o jogador gerir nada. A inspiração é o Civilization VI: o crescimento tem
etapas visíveis e cada etapa abre coisas novas.

O terceiro playtest (2026-12-08, sem fastgrowth) mostrou que isso ainda não acontece. A vila
"Ribeira Alegre" construiu a câmara, 2 quintas, 2 casas e o armazém, e depois só reparou o que
tinha. O save e o log dizem porquê:

- A vila tinha 5 habitantes e 12 camas.
- Cada tipo de edifício tem uma condição fixa (`BuildingType.when`), quase sempre presa à
  população: casa com menos de 2 camas livres, poço e mercado aos 6 habitantes, torres aos 8.
- Só há 8 tipos de edifício.
- A população sobe no máximo 1 por dia de jogo, e só com comida de reserva (`PopulationGrowth`).

Com a população parada, nenhuma condição se cumpria e a vila não tinha nada para querer. O
problema é de desenho: a vila decide por uma lista de condições soltas, e não há nada que a puxe
para a etapa seguinte.

Há três queixas ligadas, do mesmo playtest:

- As estruturas nunca melhoram nem se reorganizam: uma casa pequena fica pequena para sempre, e
  os caminhos são sempre terra batida.
- A informação da vila está espalhada por vários HUD e por um livro aberto por tecla.
- Todas as vilas do mesmo bioma são iguais, porque usam as mesmas peças vanilla.

## 2. Decisão

1. A vila ganha um **nível** explícito, de 1 a 6. Subir de nível é o motor do crescimento.
2. Os edifícios formam uma **árvore linear**: cada um tem um nível mínimo.
3. A vila decide por **necessidades**. Cada necessidade tem uma pressão medida e uma escada de
   respostas; a vila responde à que mais aperta com a resposta que o seu nível permite.
4. Quando nada aperta, a vila investe em **prosperidade**, que é o que a faz subir de nível. Uma
   vila com recursos nunca fica parada.
5. Os edifícios **melhoram no próprio lote** e as estradas melhoram com o nível. Demolir para
   reorganizar vem depois, com regras apertadas.
6. O **atril** no centro da vila passa a ser o sítio onde se vê tudo. O baú muda-se para o
   armazém quando existe um.
7. O **gerador procedural** (Fase 6) fornece os edifícios de cada nível, para cada vila ter a sua
   identidade.

O jogador continua sem gerir. Influencia a vila pelo que já existe: comércio, defesa, contratos e
marcas de muralha. O atril mostra; não manda.

## 3. Nível da vila

O nível substitui o `VillageTier` de hoje (4 escalões só por população e câmara).

| Nível | Nome | Requisitos para chegar aqui (valores iniciais, afináveis) | Desbloqueia |
|-------|------|-----------------------------------------------------------|-------------|
| 1 | Lugarejo | Sino com 3 camas (a deteção de hoje) | Câmara |
| 2 | Aldeia | Câmara construída | Casa, quinta, armazém, caminhos, pontes, candeias de tocha |
| 3 | Vila | 8 habitantes, armazém, 2 quintas, comida para 3 dias | Mercado, poço, torre de vigia, paliçada, guardas, lanternas, rua principal em gravilha, casa melhorada |
| 4 | Vila murada | 16 habitantes, mercado, poço, paliçada fechada, 4 guardas | Torre de arqueiro, quartel, oficinas, muralha de pedra, segundo armazém, colónias |
| 5 | Cidade | 30 habitantes, muralha de pedra, quartel, 2 oficinas, prosperidade 60 | Casas de dois andares, muralha de tijolo com torres, ruas calcetadas, praça, obras em paralelo |
| 6 | Capital | 50 habitantes, prosperidade 80, 2 colónias vivas ou rotas com 2 vilas | Palácio, grande mercado, o reino (secção 9) |

Regras:

- O nível é guardado na vila e **só sobe**. Uma vila que perde gente depois de um ataque continua
  cidade; o que cai é a prosperidade. Assim o que já foi desbloqueado nunca desaparece.
  *Revisto em [`historia-das-vilas.md`](historia-das-vilas.md) §4:* com `decline.enabled`, o
  nível desce após 20 dias seguidos a falhar os requisitos, e o pico fica guardado.
- Os requisitos são condições na linguagem de regras que já existe (`RuleParser`), em data pack:
  `data/<ns>/citymustgrow/level/<n>.json`. Um servidor pode mudar os números ou acrescentar níveis.
- A vila verifica os requisitos no conselho diário. Subir de nível é um acontecimento: notícia
  aos jogadores, entrada na crónica, e o nome do nível no atril e no HUD.
- Tudo o que hoje lê `VillageTier` (estilo das candeias e da muralha, quotas de ofícios) passa a
  ler o nível.

**Prosperidade** é um número de 0 a 100, calculado todos os dias a partir do que a vila já mede:

- comida de reserva (dias);
- camas livres;
- stock acima do alvo e esmeraldas na tesouraria;
- qualidade das casas (quantas já foram melhoradas);
- parte da vila iluminada e ligada por caminhos;
- dias sem mortes nem edifícios danificados.

Cada parcela tem um teto, para nenhuma compensar as outras. A prosperidade é requisito dos níveis
5 e 6 e é o alvo da vila quando nada aperta (secção 4).

## 4. Decisão por necessidades

Hoje cada edifício tem a sua condição e a sua urgência, e a vila escolhe o edifício com mais
pontos (`GrowthPriorities`). Passa a escolher primeiro **a necessidade** e só depois a resposta.

Uma necessidade tem:

- uma **pressão** de 0 a 100: uma expressão sobre as métricas da vila;
- uma **escada de respostas**, por ordem. Cada resposta tem um nível mínimo e uma condição, que é
  a pergunta de diagnóstico ("está escuro?", "a muralha está fechada?", "há quem produza?").

A vila pega na necessidade com mais pressão, percorre a escada e fica com a primeira resposta que
o nível permite e cuja condição se cumpre. Se não puder pagar, poupa para ela e pede o material
ao mercado, como hoje.

| Necessidade | A pressão sobe quando | Escada de respostas (nível mínimo) |
|-------------|-----------------------|------------------------------------|
| Comida | Há poucos dias de comida, há racionamento, vende-se mais comida do que se produz | Mais agricultores (2) → quinta (2) → quinta junto à água (3) → padaria (4) → celeiro (4) |
| Abrigo | As camas livres são menos de um quarto da população | Casa (2) → melhorar uma casa (3) → casa de dois andares (5) |
| Armazém | O stock bate no teto | Armazém (2) → segundo armazém (4) → celeiro (4) |
| Segurança | Hostis vistos, mortes e edifícios danificados nos últimos 3 dias | Candeias, se está escuro (2) → torre de vigia (3) → paliçada, se não há muralha fechada (3) → mais guardas (3) → torre de arqueiro (4) → muralha de pedra (4) → quartel, com 6 guardas (4) → muralha de tijolo (5) |
| Luz | Há pontos escuros dentro do terreno | Tocha (2) → lanterna (3) → poste alto (4) |
| Comércio | Há procura por satisfazer, stock a sobrar, jogadores a trocar | Mercado (3) → segunda banca (4) → estrada para a vizinha (4) → caravançarai (5) |
| Ofícios | Há bens pedidos sem artesão que os faça | Oficina desse ofício (4) |
| Ligação | Há edifícios sem caminho ou caminhos longos | Caminho (2) → ponte (2) → rua principal em gravilha (3) → calçada (5) |
| Prosperidade | Nada aperta e o stock sobra | Melhorar o edifício mais antigo → poço, praça e estandartes → o que falta para o próximo nível |

Regras da decisão:

- **Pontuação.** Pressão da necessidade, menos um desconto pelo custo, mais um prémio por manter
  a escolha anterior. É a conta do `GrowthPriorities` de hoje, aplicada a necessidades.
- **A vila nunca fica parada com recursos.** A prosperidade tem uma pressão mínima sempre que o
  stock passa do alvo. Como as respostas dela são o que os níveis pedem, a vila caminha sozinha
  para o nível seguinte.
- **As casas vão à frente da população.** A regra de hoje (menos de 2 camas livres) passa a "um
  quarto da população": a vila de 16 quer 4 camas livres. A população deixa de ser o travão.
- **A câmara continua a bloquear** tudo o resto até ser paga, como hoje.
- **Explicável.** O `debug grow why` e o atril mostram as necessidades por ordem, a pressão de
  cada uma, a resposta escolhida e o que falta. O risco 3 da visão ("o jogador não percebe o que
  acontece") é o que mais pesa aqui.

Métricas novas. Hoje as regras só conhecem população, camas, comida, armazenamento e stock. As
necessidades pedem contagens por janela de dias, guardadas na vila:

- hostis vistos, hostis mortos por guardas, mortes de habitantes, edifícios danificados;
- pontos escuros no terreno (o vigia já os procura);
- unidades vendidas e compradas por bem, e procura que ficou por satisfazer;
- edifícios sem caminho até à praça.

Candeias, muralha, pontes e guardas não são edifícios: hoje cada sistema decide por si (o vigia
marca, o cartógrafo desenha, a defesa recruta). No primeiro passo só mudam de `VillageTier` para
nível. Passam a ser respostas de uma necessidade num passo próprio (secção 11, passo 4).

Dados: `data/<ns>/citymustgrow/need/<id>.json` com a pressão e a escada. Os edifícios deixam de
ter `when`, `priority` e `urgency`, que passam para a necessidade a que respondem.

## 5. Árvore de construções

A árvore é linear: um edifício só depende do nível. Não há ramos nem escolhas do jogador. É o que
torna a decisão automática simples: em cada nível a vila tem uma lista fechada de respostas.

Cada `BuildingType` ganha:

- `level`: o nível mínimo;
- `upgrades_to`: o tipo em que se transforma quando é melhorado (casa → casa melhorada → casa de
  dois andares);
- a necessidade a que responde fica na escada dessa necessidade, não no edifício.

Edifícios novos que a tabela da secção 3 pede e que ainda não existem: casa melhorada, casa de
dois andares, quartel, oficina, padaria, celeiro, praça, caravançarai, palácio. Cada um entra
quando houver planta para ele (vanilla ou do gerador); enquanto não houver, a resposta é saltada.

## 6. Melhorar e reorganizar

Por ordem de risco, do menor para o maior:

1. **Melhorar no lote.** O edifício é substituído pela versão seguinte no mesmo lote, ou no lote
   alargado para a margem livre. Apoia-se na obra de reparação que já existe (o construtor
   percorre uma planta e põe o que falta), agora com a planta nova. O material do que sai volta
   ao stock. Os habitantes dessa casa contam
   como alojados durante a obra.
2. **Estradas.** A rede de caminhos melhora com o nível: terra batida, depois gravilha na rua
   principal, depois calçada. A rua principal é o caminho entre a praça e os portões.
3. **Demolir e mudar de sítio.** Só para abrir uma rua ou juntar dois lotes pequenos num grande.
   Regras:
   - só edifícios que o mod construiu, ou peças da aldeia gerada sem blocos de jogadores;
   - nunca um bloco posto por um jogador (a obra compara com a planta e respeita os claims);
   - os habitantes são realojados antes; se não houver camas livres, não se demole;
   - o material volta ao stock.

O ponto 3 fica para depois dos pontos 1 e 2 estarem jogados (secção 12, questão 3).

## 7. O atril da vila

Hoje a vila mostra-se por um HUD, um livro aberto por tecla e mensagens no chat. Passa a haver um
sítio: o **atril** no centro da vila.

- **Onde fica.** Na praça enquanto não há câmara; dentro da câmara depois (a câmara já vem com
  atril, mesa de cartografia e suporte de poções, RP.7).
- **O que mostra**, ao usar o atril:
  - o nível, o nome e o que falta para o seguinte;
  - as necessidades por ordem, com a pressão e a resposta escolhida;
  - a árvore: o que já está desbloqueado e o que vem a seguir;
  - a obra em curso e a fila;
  - o stock em resumo e a crónica.
- **O que deixa de existir.** O HUD fica só com o nome e o nível da vila. A tecla do livro abre o
  mesmo ecrã quando o jogador está no terreno da vila.
- **Não tem botões de gestão.** É coerente com a visão: a vila decide.

**Bibliotecário e cartógrafo.** A ideia original era o atril servir de posto de trabalho aos
dois. O vanilla não deixa: um bloco de trabalho emprega um só villager. Há duas saídas:

- **A (recomendada para já): atril e mesa de cartografia lado a lado.** O atril emprega o
  bibliotecário e abre o ecrã; a mesa emprega o cartógrafo. É o que a câmara já traz, só falta
  pôr o par na praça desde o nível 1.
- **B: os dois decisores passam a ser atores do mod**, como o construtor e os guardas. Ficam
  sempre garantidos e deixam de depender da IA vanilla, mas é um passo maior.

**O baú.** Hoje fica junto ao sino ou na câmara. Passa a ir para o primeiro armazém quando este
fica pronto, e volta ao sítio default se o armazém desaparecer.

## 8. Identidade pela geração procedural

O gerador da Fase 6 já produz uma casa determinística a partir de uma receita (semente, tamanho,
paleta). Liga-se à progressão assim:

- A semente de cada edifício deriva da vila, por isso duas vilas do mesmo bioma são diferentes.
- A paleta vem do bioma e do aspeto da vila (`Look`), e enriquece com o nível: madeira, depois
  pedra, depois tijolo.
- O tamanho vem do lote: o gerador faz a casa que cabe, em vez de procurar um lote para a peça.
- "Melhorar no lote" (secção 6) é uma operação incremental do gerador: acrescentar um andar ou
  uma ala à mesma receita.

As peças vanilla continuam como fallback até cada tipo ter gerador próprio.

## 9. Do nível 6 ao reino

Um reino é uma capital e as vilas que saíram dela. As peças já existem: colónias com linhagem
(Fase 2, sistema de colonos), rede de vilas, estradas e caravanas (Fase 5).

- As colónias desbloqueiam-se no nível 4.
- A capital é a vila de nível 6 de uma linhagem. As outras vilas da linhagem são do seu reino.
- O que o reino faz (tributo, defesa comum, fronteiras) fica para um desenho próprio. Aqui só se
  garante que o nível 6 tem um requisito que obriga a vila a olhar para fora.

## 10. Encaixe na arquitetura

- `core.village`: `VillageLevel` (o nível guardado e a prosperidade); contadores por janela de
  dias. O `VillageTier` sai.
- `core.rules`: as métricas novas no `VillageMetrics`.
- `core.app`: `GrowthNeeds` substitui o `GrowthPriorities`; o `VillageGrowth` percorre
  necessidades em vez de tipos.
- `core.building`: `BuildingType` ganha `level` e `upgrades_to` e perde `when`, `priority` e
  `urgency`.
- `common`: carregamento dos data packs `level` e `need`; o `LevelGrowth` passa a decidir por
  necessidades; a obra de melhoria; o atril.
- `protocol` e `client-common`: o ecrã do atril e o HUD reduzido (sobe a versão do protocolo).
- SavedData: formato novo, sem migração (decisão do projeto).

O terreno que segue a forma da vila (`Land`, PR #72) é pré-requisito: sem ele, a vila bate no
círculo de 48 blocos assim que começa a crescer.

## 11. Ordem de implementação

Um PR por passo; cada passo fica jogável sozinho.

1. **Nível e árvore.** `VillageLevel`, data pack `level`, `level` nos edifícios, tudo o que lê o
   tier passa a ler o nível, notícia de subida de nível. *Pronto quando:* uma vila sobe do nível
   1 ao 3 num GameTest e o `debug grow why` mostra o que falta para o seguinte.
2. **Necessidades.** `GrowthNeeds`, data pack `need`, prosperidade, casas à frente da população.
   *Pronto quando:* uma vila com stock e sem nenhuma necessidade a apertar começa uma obra de
   prosperidade em vez de parar (o caso do terceiro playtest, em GameTest).
3. **Atril e baú.** O par atril e mesa na praça, o ecrã do atril, o HUD reduzido, o baú no
   armazém.
4. **Obras como respostas.** Candeias, muralha, pontes e guardas passam a ser respostas das
   necessidades de luz, segurança e ligação, com os contadores de ameaças.
5. **Melhorar no lote e estradas.** `upgrades_to`, a obra de melhoria, a rua principal.
6. **Gerador por nível.** Casas do gerador como resposta de abrigo, paleta por nível.
7. **Demolir e reino.** Só depois de os passos anteriores terem sido jogados. *Feito a pedido,
   antes de os passos 5 e 6 terem sido vistos em jogo* (ver o estado do passo 7).

## 12. Questões em aberto

| # | Questão | Default recomendado |
|---|---------|---------------------|
| 1 | O nível pode descer? | Não. Só sobe; o que cai é a prosperidade. |
| 2 | Atril duplo | Saída A: atril e mesa de cartografia lado a lado. |
| 3 | Demolir casas da aldeia gerada | Não nos primeiros passos. Primeiro melhorar no lote. |
| 4 | Quantos níveis e que nomes | Os 6 da secção 3. |
| 5 | Ritmo da população | Mantém-se 1 nascimento por dia no máximo; as casas vão à frente. Rever depois do primeiro playtest com necessidades. |
| 6 | A tecla do livro | Fica, como atalho para o ecrã do atril dentro do terreno da vila. |
| 7 | Os números da tabela de níveis | Os da secção 3, em data pack, afinados em playtest. |

## 13. Riscos

- **A vila gasta tudo em prosperidade e fica sem reserva para uma emergência.** A prosperidade só
  gasta o que passa do alvo de stock, e qualquer necessidade com pressão acima dela passa à
  frente.
- **Oscilação entre duas necessidades com pressão parecida.** O prémio por manter a escolha
  (já existe) e a decisão uma vez por dia limitam-na.
- **Mais métricas, mais custo por tick.** Os contadores são somas feitas onde o acontecimento já
  é tratado (a defesa já vê os hostis, o mercado já regista as trocas); a decisão continua a ser
  diária.
- **Melhorar uma casa com gente lá dentro.** A obra nunca tira a cama antes de pôr a nova, e os
  habitantes contam como alojados durante a obra.
- **Âmbito.** São 7 passos. Os dois primeiros resolvem a estagnação; os restantes podem ser
  reordenados sem os desfazer.

## 14. Estado da implementação

### Passo 1: nível e árvore (feito)

O que existe:

- O nível vive na vila (`Village.level()`, só sobe) e é guardado com ela. Uma vila de um save
  antigo carrega no nível 1 e sobe sozinha, na primeira verificação, até onde já merece.
- Os requisitos estão em `data/citymustgrow/citymustgrow/level/2.json` a `6.json`. Cada requisito
  é uma condição; o `debug grow why` lista os que faltam com o valor atual de cada métrica.
- Os edifícios têm `level` no seu ficheiro: câmara 1; casa, quinta, armazém 2; mercado, poço,
  torre de vigia 3; torre de arqueiro 4.
- Candeias, muralha e quotas de ofícios leem o nível. O HUD mostra o nome e o número do nível.
- Subir de nível dá notícia no chat e uma entrada `level_up` na crónica.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---------|--------------|--------|
| A vila verifica o nível no conselho diário | Verifica a cada minuto (com a recontagem das camas) e antes de cada decisão | A câmara fica pronta e a vila passa a aldeia logo, sem esperar pelo dia seguinte; o crescimento rápido de debug também não fica à espera |
| Nível 4 pede 4 guardas | Pedia 3 até ao passo 4; agora pede 4 | O data pack de defesa tinha `max_guards: 3`. Os guardas por nível chegaram no passo 4 |
| Nível 5 pede muralha de pedra, quartel, 2 oficinas e prosperidade 60 | Pede 30 habitantes, uma torre de arqueiro e a muralha fechada (de pedra, que é a do nível 4) | Quartel, oficinas e prosperidade ainda não existem (passos 2 e 6) |
| Nível 6 pede prosperidade 80 e colónias ou rotas | Pede 50 habitantes e a muralha fechada (de tijolo) | Idem; o requisito de olhar para fora entrou com o reino (passo 7): `allies >= 2` |
| Candeias de tocha no nível 2 | Igual; no nível 1 a vila não põe candeias | Antes punha tochas desde o início; agora tudo o que o lugarejo tem vai para a câmara |
| Poste alto no nível 4 | Igual (antes era aos 20 habitantes) | Segue a escada da luz da secção 4 |

Por resolver, anotado para os passos seguintes:

- Com `mobGriefing` desligado a vila não faz muralha, por isso não passa do nível 3 com os
  ficheiros do mod. Um servidor nessa situação muda o `level/4.json`.
- Uma vila sem câmara e sem lugar para ela fica no nível 1 e não constrói mais nada. Já era assim
  com bibliotecário e cartógrafo obrigatórios; com `"cartography": {"required": false}` é novo.
- A muralha fechada é vista só nas colunas com o chunk carregado.
- A população subia no máximo 1 por dia, com 20 % de probabilidade: do nível 2 ao 3 a vila
  esperava por 8 habitantes. Resolvido a seguir ao passo 2 (ver "Ritmo da população").

### Passo 2: necessidades (feito)

O que existe:

- A vila decide por necessidades (`need/*.json`, sete no mod: câmara, comida, abrigo, segurança,
  armazenamento, comércio, prosperidade). Cada uma tem pressão, uma condição para existir e uma
  escada de respostas com perguntas de diagnóstico. Os edifícios deixaram de ter `when`,
  `priority` e `urgency`.
- A prosperidade é uma métrica (0 a 100, cinco parcelas com teto) e uma necessidade. Como
  necessidade responde com o que o nível seguinte pede e a vila ainda não tem, por isso uma vila
  alimentada e sem nada a apertar continua a construir. É o caso do terceiro playtest, e tem
  GameTest (`a_village_with_stock_and_nothing_pressing_builds_for_prosperity`).
- Casas à frente da população: o abrigo aperta quando as camas livres são menos de um quarto dos
  habitantes (antes: menos de 2 camas livres).
- Os níveis 5 e 6 pedem prosperidade 60 e 80.
- O `debug grow why` mostra as necessidades por ordem, com a pressão, a pontuação, o estado de
  cada resposta e o custo da primeira.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---------|--------------|--------|
| O nível mínimo está na resposta da necessidade | Está no edifício (`level`, do passo 1) | Um edifício só tem um nível; escrevê-lo em cada necessidade que o usa permitia contradizer a árvore |
| A prosperidade só gasta acima de uma reserva de stock | A necessidade só existe com 3 dias de comida; não há reserva de materiais | A obra já só arranca se a vila a pode pagar, e as necessidades que apertam vêm sempre antes. Uma reserva de materiais fica para quando houver demolições e melhorias a disputar o stock (passos 5 e 7) |
| Pressão medida de 0 a 100 por necessidade | Pressão base fixa mais uma `urgency` opcional, com teto de 100 | A linguagem de regras não tem mínimo nem máximo; uma base e um acréscimo dizem o mesmo sem funções novas |
| Luz, ligação e defesa ativa como necessidades | Só as sete acima | Candeias, muralha, pontes e guardas passam a respostas no passo 4 |

Por resolver:

- Com o teto de 100 na pressão, uma vila sem câmara e muito apertada de casas já não põe as casas
  à frente da câmara. No jogo isso não acontece (sem câmara a vila está no nível 1 e só a câmara
  está aberta), mas um data pack que abra casas no nível 1 vê a câmara primeiro.
- Uma necessidade cujas respostas estão todas fechadas pelo nível não aparece ao jogador: só o
  `debug grow why` a mostra. O atril do passo 3 é onde isso se passa a ver.

### Ritmo da população (feito, a seguir ao passo 2)

O passo 2 pôs as casas à frente das pessoas, mas as pessoas continuavam a chegar ao ritmo antigo:
um nascimento por dia no máximo, com 20 % de probabilidade, ou seja um a cada 5 dias em média. A
vila do terceiro playtest tinha 5 habitantes e 12 camas e levaria uns 15 dias de jogo a chegar aos
8 do nível 3.

Agora são as casas que puxam as pessoas (`PopulationGrowth`):

- Cada cama livre pode trazer um habitante por dia, com 50 % de probabilidade
  (`StandardSystems.BIRTH_CHANCE`).
- Num dia não enchem mais camas do que a vila tem casais (metade dos habitantes).
- A comida tem de chegar para a vila **já crescida** durante 3 dias; antes bastava chegar para os
  que já lá estavam.
- Continua a ser preciso haver 2 habitantes, e uma vila em racionamento não tem nascimentos.

Com isto o ritmo é o das obras: a vila do playtest (5 habitantes, 7 camas livres) ganha em média
um habitante por dia, e uma de 16 com as 4 camas livres que o abrigo mantém ganha dois. Os números
são constantes no código, não estão em data pack.

### Passo 3: atril e baú (feito)

O que existe:

- **O atril abre o livro da vila.** Usar um atril vazio no terreno de uma vila abre o livro dela,
  com qualquer coisa na mão exceto um livro (que é para pousar no atril, como no vanilla). Um atril
  com livro pousado continua a ser do vanilla, e agachar continua a abrir o mercado do
  bibliotecário. A tecla do livro abre o mesmo ecrã dentro do terreno.
- **O livro tem nove separadores em duas filas.** Em cima, o progresso: *Geral* (nível,
  prosperidade e a lista do que o nível seguinte pede, com "tem / pede" e o que já está cumprido),
  *Necessidades* (as que apertam, por ordem, com a pressão e a resposta; as que o nível ainda não
  consegue responder aparecem a cinzento), *Árvore* (edifícios por nível, quantos de pé, níveis por
  alcançar a cinzento) e *Obras*. Em baixo, o dia a dia: *Armazém*, *Crónica* (nova: o registo da
  vila nunca tinha aparecido em lado nenhum), *Trabalho*, *Defesa* e *Vizinhos*.
- **Atril e mesa de cartografia na praça** desde o nível 1, lado a lado a 3 blocos do sino,
  repostos se desaparecerem (a vila olha pela praça uma vez por dia). A vila passa a ter
  bibliotecário e cartógrafo antes da câmara: dois aldeões desempregados ganham essas profissões
  mais cedo, e deixam de estar disponíveis como lenhadores, mineiros ou agricultores.
- **HUD reduzido**: nome, nível, o alarme quando há, e a indicação de como ler o resto.
- **O baú vive no primeiro armazém** desde que este fica pronto. A câmara já não o leva. Num mundo
  que já tinha armazém, muda-se sozinho na verificação seguinte, com notícia no chat.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---------|--------------|--------|
| O atril da vila é o do centro | Qualquer atril vazio no terreno da vila | O jogador não tem como distinguir "o" atril; e um bibliotecário com atril em casa serve igualmente |
| O HUD fica só com nome e nível | Fica também o alarme | É a única coisa urgente: o jogador tem de a ver sem ir ao atril |
| O baú volta ao sítio default se o armazém desaparecer | Um baú perdido é refeito junto ao sino e volta ao armazém; sem armazém, fica junto ao sino | Só as casas são demolidas (passo 7): um armazém não desaparece do plano |
| O atril mostra a fila de obras | Mostra a obra em curso e o que a vila construía a seguir, por ordem | A vila não tem fila: decide uma obra de cada vez |

Por resolver:

- Os requisitos escritos de outra forma que não `métrica >= n` aparecem com o texto do data pack
  (`food_days >= 3 or homes > 20`), sem tradução.
- O par da praça não é retirado quando a câmara fica pronta: ficam dois atris na vila.
- O atril e a mesa da praça não custam materiais (o baú custa 2 troncos).
- Nos GameTests a praça está desligada (`DimensionRuntime.furnishSquares(false)`, posto antes de
  cada teste): os testes correm lado a lado e o atril de uma vila dava profissão ao lenhador da
  vila do teste vizinho. A praça tem o seu próprio teste, que a mobila diretamente.
- No cliente, usar um atril vazio fora de qualquer vila deixa a resposta para o servidor: pôr um
  bloco encostado a um atril vazio funciona, mas sem a previsão imediata do cliente.

### Passo 4: obras como respostas (feito)

O que existe:

- **Uma resposta pode ser uma obra que não é edifício.** No data pack, `{"work": "citymustgrow:lamps",
  "when": "..."}` ao lado de `{"building": ...}`. As obras são cinco: candeias (nível 2), caminhos
  (2), pontes (2), muralha (3) e mais guardas (3). O aspeto continua a seguir o nível (tocha,
  lanterna, poste alto; paliçada, pedra, tijolo).
- **Cada sistema pergunta às necessidades antes de trabalhar.** O vigia só marca um poste se uma
  necessidade que aperta pede candeias; o cartógrafo só pousa muralha ou ponte se lhe pedem; a vila
  só contrata além da guarnição se a segurança pede mais guardas; os caminhos são lançados quando
  a ligação os pede. Antes, cada um decidia por si, com limites no código.
- **Contadores de ameaças na vila**: hostis vistos, hostis mortos pelos guardas, aldeões mortos e
  edifícios danificados, por dia, guardados com a vila. As métricas somam os últimos 3 dias.
- **Segurança aperta com o que aconteceu**: 20 de base (a partir de 8 habitantes), mais 1 por
  hostil visto, 10 por aldeão morto e 5 por edifício danificado. Uma vila pequena que perdeu
  alguém sente-a durante 3 dias, mesmo com menos de 8 habitantes.
- **Luz e ligação** são necessidades novas: a luz aperta com os pontos escuros que o vigia vê, a
  ligação com os edifícios sem caminho e as pontes por pousar.
- **Guardas por nível**: a guarnição de 3 mantém-se sempre; a segurança pede mais até `2 × nível − 2`
  (4 no nível 3, 6 no 4, 8 no 5), um por cada 4 habitantes. O teto geral passou de 3 para 8 e o
  nível 4 pede agora 4 guardas, como no desenho.
- **O atril mostra-o**: nas *Necessidades*, cada uma traz as obras que a vila faz por ela; na
  *Defesa*, o que a ameaçou nos últimos 3 dias. O `debug grow why` marca as obras na escada.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---------|--------------|--------|
| Escada: a vila pega na primeira resposta aberta | As obras que não são edifícios fazem-se todas ao mesmo tempo, ao lado do edifício | Não ocupam lote nem o construtor da obra principal; pô-las em fila fazia uma vila às escuras esperar pela muralha |
| Tocha, lanterna e poste alto são três respostas; paliçada, pedra e tijolo também | Uma obra por tipo (`lamps`, `wall`); o estilo vem do nível | Já era assim no código, e uma vila que sobe de nível reabre a muralha sozinha (`wall_closed` volta a 0) |
| Caminho, ponte, rua em gravilha e calçada | Só caminho e ponte | Gravilha e calçada são o passo 5 (estradas por nível) |
| Quartel com 6 guardas | Sem quartel; 6 guardas no nível 4 pela necessidade | O quartel ainda não existe como edifício |
| "Edifícios sem caminho até à praça" | Edifícios cujo caminho ainda não foi lançado nesta sessão do servidor | Um edifício a que nenhum caminho chega (longe demais, cercado) contava para sempre e a necessidade nunca deixava de apertar |
| "Caminhos longos" apertam a ligação | Não medido | Fica para as estradas do passo 5 |
| Prosperidade conta a parte iluminada e ligada e os dias sem mortes | A prosperidade não mudou | Mexia nos requisitos dos níveis 5 e 6; os contadores já existem para o fazer depois |
| Limite de candeias por nível no código | Na condição da resposta (`lamps < 4 + level * 4`) | Passa a ser afinável por data pack, como o resto |

Por resolver:

- Os pontos escuros que o vigia viu e não marcou vivem só em memória: depois de reiniciar o
  servidor, a luz só volta a apertar quando o vigia passar por lá outra vez.
- Depois de reiniciar, todos os edifícios contam como "sem caminho" até à primeira verificação (um
  minuto): a ligação aperta nesse minuto e os caminhos são relançados (só pousa o que falta).
- Uma vila de nível 1 com edifícios mostra a ligação a apertar sem resposta até ter câmara.
- Um aldeão que morre fora da vista da vigia (longe do centro) não é contado.
- `hostiles_seen` conta cada hostil uma vez por entrada na vista: o mesmo zombie que sai e volta
  conta duas vezes.
- Os contadores datam-se pelo relógio da vila (o da simulação, como a crónica). Com a economia
  desligada na configuração esse relógio para, e o que foi contado não chega a caducar.
- Com `mobGriefing` desligado, a vila não vê pontos escuros nem lança caminhos (não pode pôr
  blocos), por isso essas necessidades não apertam; a muralha continua por fechar e o nível 4
  fica fora de alcance, como já ficava.

### Passo 5: melhorar no lote e estradas (feito)

O que existe:

- **`upgrades_to` nos edifícios.** Uma casa transforma-se em casa melhorada (as casas médias
  vanilla que cabem em 13 blocos, 2 camas, nível 3) e esta em casa de dois andares (nível 5). O tipo de destino nunca é
  construído em terreno novo: quando uma necessidade o pede, a vila melhora o edifício mais antigo
  que se transforma nele.
- **A obra de melhoria.** O lote novo contém o antigo, à mesma altura, e cresce só para terreno
  natural, seco e livre, a um caminho de distância dos vizinhos e fora da praça (a planta pode
  deitar-se para o outro lado). A vila paga a diferença entre o edifício novo e o antigo. O
  construtor percorre a planta nova e pode tirar os blocos do edifício antigo que ainda são o que
  ele lá pôs (um baú ou uma parede de um jogador ficam); no fim tira o que sobrar do antigo onde a
  planta nova não põe nada. O lote novo fica no lugar do antigo na ordem dos lotes.
- **Abrigo e prosperidade pedem-na.** O abrigo constrói uma casa e, sem espaço para ela, melhora
  uma; a prosperidade, quando nada aperta, melhora a casa mais antiga.
- **A rua principal.** Mais uma obra que não é edifício (`citymustgrow:streets`, nível 3),
  resposta da ligação enquanto `streets_missing > 0`. Vai da borda da praça a cada portão, segue
  os caminhos que já existem, tem 3 de largura e é pavimentada pelo cartógrafo bloco a bloco, paga
  do stock: gravilha no nível 3, calçada (pedregulho com alguma andesite) no 5. Os blocos ficam
  guardados e contam como caminho: nenhum lote é planeado em cima e a muralha deixa-os abertos.
- **O atril e o debug.** A árvore do livro diz de que edifício cada um é melhorado; a notícia diz
  "está a melhorar: Casa passa a Casa melhorada"; o `debug grow why` marca as respostas que são
  melhorias e a obra em curso.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---------|--------------|--------|
| "A obra nunca tira a cama antes de pôr a nova" | A cama antiga sai quando a obra chega à camada dela; a contagem de camas da vila não desce enquanto a melhoria dura | A ordem de construção é por camadas e os detalhes (camas) vão no fim; guardar a cama antiga obrigava a saltar e a voltar atrás. O que o desenho quer, que os habitantes contem como alojados, cumpre-se |
| "O material do que sai volta ao stock" | A vila paga só a diferença entre o novo e o antigo, à cabeça | Dá o mesmo saldo sem depender de quantos blocos o construtor chega a tirar |
| "Melhorar o edifício mais antigo" (qualquer) | Só os tipos com `upgrades_to`; o mod traz as casas | Os outros edifícios ainda não têm versão seguinte (vêm com o gerador, passo 6) |
| Casa de dois andares no nível 5 | Só nas planícies e nas paisagens que constroem como elas | Só aí há planta vanilla com mais camas; nas outras a resposta é saltada, como o desenho prevê |
| "Terra batida, depois gravilha na rua principal, depois calçada" em toda a rede | Só a rua principal muda (gravilha, depois calçada); as outras ruas ficam em terra batida | Pavimentar todos os caminhos gastava centenas de blocos e semanas do cartógrafo; a rua principal chega para a vila se ler como vila |
| Ponte como parte da rua | A rua não atravessa água onde não há ponte | As pontes continuam a ser as dos caminhos (passo 4) |

Por resolver:

- Só são melhorados os edifícios que a vila construiu (sabe de que são feitos). As casas de uma
  vila gerada pelo vanilla ficam como estão.
- Casas encostadas umas às outras podem não ter para onde crescer: a resposta dá "sem espaço" e a
  vila fica com as casas pequenas até ter plantas de dois andares no mesmo lote (gerador).
- O custo mostrado no livro e pedido ao mercado para uma melhoria é o do edifício novo inteiro, não
  a diferença: a vila pode pedir mais material do que vai gastar.
- Uma melhoria abandonada (obra parada) fica com o lote do tipo novo e o edifício a meio.
- A rua é planeada uma vez por dia: um portão novo ou um lote no caminho só entram no traçado no
  dia seguinte (ou quando a vila ganha ou perde um lote).
- Em desertos e praias a rua é pavimentada sobre areia; em rocha nua não há rua.
- Nada disto foi visto em jogo: só em testes.

### Passo 6: gerador por nível (feito)

O que existe:

- **As casas são do gerador.** `house`, `improved_house` e `two_storey_house` têm `generated` no
  data pack: a vila constrói a casa que o gerador de estruturas desenha para ela, e os templates
  vanilla ficam só como recurso. Os outros edifícios continuam em templates.
- **Semente da vila.** O tamanho (5 a 9 de lado numa casa nova), a frente, a porta, a altura das
  paredes, os beirais e o interior saem de uma semente da vila e do número de lotes que ela tem:
  duas vilas da mesma paisagem não ficam iguais, e a mesma vila não repete a casa do lote ao lado.
- **Paleta pela paisagem e pelo nível.** Carvalho nas planícies (o estilo da vila troca-o pela
  madeira da selva, do pântano ou das cerejeiras), abeto na taiga e na neve, acácia na savana,
  arenito com telhado plano no deserto. Até ao nível 2 as paredes são de tábuas entre postes de
  toro; no 3 e no 4, de pedra, com a empena e o telhado em madeira; a partir do 5, de tijolo sobre
  pedra talhada (no deserto: arenito, arenito liso, terracota branca).
- **A casa cresceu** (versão 2 do gerador): janelas a compasso em todas as paredes, 1 a 6 camas,
  segundo andar com um lanço de escadas encostado a uma parede e as camas em cima, e as tochas
  que forem precisas para nenhum canto ficar às escuras.
- **Melhorar é a mesma casa crescida.** Numa melhoria a vila pede ao gerador a mesma receita com a
  forma e a paleta do tipo novo: a casa fica no mesmo lote, virada para o mesmo lado, com a porta
  e as janelas onde estavam, e ganha a segunda cama e as paredes de pedra (nível 3), depois o
  andar de cima, o tijolo e quatro camas (nível 5). Só quando não cabe é que o lote cresce 2 ou 4
  para cada lado. Uma casa vanilla que a vila construiu antes é desenhada de novo para o seu lote.
- **Onde não cabe, a mais pequena.** Se o tamanho que a semente dá não tiver lugar, a vila tenta a
  casa mais pequena do tipo antes de dizer "sem espaço".
- **Ver sem esperar.** `/citymustgrow debug structure place <seed> <largura> <fundo> <andares>
  <camas> <paleta>` ergue uma casa ao lado de quem pede (por exemplo
  `debug structure place 7 9 9 2 4 spruce_brick`).

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---------|--------------|--------|
| "O tamanho vem do lote: o gerador faz a casa que cabe, em vez de procurar um lote para a peça" | A semente tira um tamanho, a vila procura lote para ele e, se não houver, tenta o mais pequeno | O `LotPlanner` procura lugar para um tamanho dado; inverter (achar o maior retângulo livre e encher) era reescrevê-lo. O efeito prático (a casa não fica por construir por ser grande demais) está lá |
| "Acrescentar um andar ou uma ala à mesma receita" | Andar sim; ala não: quando precisa de mais chão, a casa é redesenhada 2 ou 4 mais larga com a mesma semente | Uma ala é uma segunda caixa com telhado próprio (o passo "várias salas" do gerador), fora do alcance deste passo |
| "A paleta vem do bioma e do aspeto da vila (`Look`)" | Do bioma e do nível; o `Look` veste-a depois, como aos templates | É a mesma ordem dos templates, por isso a cor e o estilo da vila funcionam sem código novo |
| Paleta "enriquece com o nível" | Só o que é construído ou melhorado depois de subir | Uma casa de pé não muda sozinha: é a melhoria que lhe dá a pedra e o tijolo. Repintar a vila inteira ao subir de nível era uma obra por casa sem nenhuma necessidade a pedi-la |
| Gerador para os edifícios de cada nível | Só as casas | Quinta, armazém, mercado, poço e torres precisam cada um do seu gerador; ficam em templates vanilla |

Por resolver:

- **Nada disto foi visto em jogo**, e aqui pesa mais do que nos outros passos: o aspeto das casas
  só foi lido em texto (os golden tests). Proporções, janelas e o telhado plano do deserto podem
  precisar de afinação depois de vistas.
- As casas do deserto custam mais do que as de madeira (tudo é pedra, chão e telhado incluídos):
  uma casa nova vai de 95 a 280 de pedregulho, contra 50 a 115 de materiais nas planícies, e uma
  de dois andares pode chegar a 620 (390 em tijolo nas planícies).
- Um segundo andar precisa de 7 de lado ao longo da escada (8 com paredes de 4): uma casa de 5 ou
  6 tem de crescer para o ter e, encostada às vizinhas, fica como está.
- O interior é uma sala só por piso, sem mobília além das camas e das tochas.
- O livro e o mercado continuam a mostrar, para uma melhoria, o custo de uma casa nova desse tipo
  e não a diferença.
- A paleta está em Java (`Palettes`); um data pack escolhe o tipo, a forma e os tamanhos, não os
  blocos.

### Passo 7: demolir e reino (feito)

O que existe:

- **Juntar dois lotes.** Quando uma melhoria não tem para onde crescer em terreno livre, a casa
  pode crescer por cima da vizinha: as duas descem e no lugar delas sobe uma só. A vizinha é uma
  casa (um tipo que também se transforma no tipo novo) que a vila construiu, com o chão a não mais
  de 2 blocos de diferença, a que tiver menos camas primeiro. O lote novo contém o antigo, entra
  pelo caminho que as separava e pelo lote da vizinha, e continua a um caminho de distância de
  todos os outros. A vila paga o edifício novo menos o material das duas; o que sobra volta ao
  stock. O construtor só tira os blocos que ainda são o que a vila lá pôs, e onde a vizinha tinha
  chão fora da casa nova fica terra, não um buraco.
- **Abrir a rua principal.** Uma cidade (nível 5) que não tem mais nada para começar olha, uma vez
  por dia, para a rua da praça a cada portão. Se uma casa que ela construiu está sozinha no caminho
  (sem ela a rua passava por ali, e com ela o portão não tem caminho, ou o desvio tem pelo menos
  mais metade do comprimento e mais 12 colunas), deita-a abaixo. A demolição é uma obra como as
  outras: o construtor tira os blocos de cima para baixo e repõe terra no chão; o lote é da vila
  até ao fim; o material volta ao stock quando acaba. A rua é logo pisada (terra batida) por cima
  do terreno livre, para nenhum lote ser planeado ali antes de o cartógrafo a pavimentar.
- **Ninguém fica sem cama.** Nos dois casos, só se a vila tiver camas livres para quem mora na
  casa que desce (camas menos habitantes, pelo menos as camas dessa casa). Sem elas, a casa fica.
  Com a regra `mobGriefing` desligada a vila não muda blocos, e também não deita nada abaixo.
- **O nível 6 olha para fora.** Pede `allies >= 2`: colónias que a vila fundou e que estão de pé,
  mais vilas a que uma estrada a liga, cada uma contada uma vez. Há também `colonies` e `routes`
  em separado, para quem quiser escrever a condição de outra maneira num data pack.
- **O reino.** A primeira vila de uma linhagem a chegar ao nível 6 é coroada capital, e fica com a
  coroa enquanto existir; as outras vilas da linhagem (a que a fundou, as colónias dela e as
  delas) são do seu reino. Uma vila sem linhagem é um reino de uma vila só. Fica guardado com a
  rede de vilas. Se a capital desaparece, a próxima vila da linhagem que seja de nível 6 é coroada.
- **Onde se vê.** A notícia no chat ("é agora a capital de um reino de N vilas", "é agora do reino
  de X", "está a juntar duas casas numa", "está a demolir"), a crónica, e o atril: uma linha com o
  reino, e "A demolir: Casa (n%)" em vez de "A construir". O `debug grow why` diz se a obra é uma
  junção ou uma demolição. O protocolo passou à versão 15.

Onde difere do desenho, e porquê:

| Desenho | Implementado | Porquê |
|---------|--------------|--------|
| Demolir "edifícios que o mod construiu, ou peças da aldeia gerada sem blocos de jogadores" | Só casas que a vila construiu | A vila só sabe de que é feito o que construiu; é a mesma regra das melhorias e das reparações |
| "Os habitantes são realojados antes" | Conta-se que há camas livres; ninguém é levado para outra casa | Um villager sem cama procura sozinho uma cama livre; a regra garante que ela existe |
| "Demolir e mudar de sítio" | Nada é reconstruído noutro sítio de propósito | Se as camas fizerem falta, a necessidade de abrigo constrói outra casa |
| "O material volta ao stock" | Numa junção entra no edifício novo e só a sobra volta, no início; numa demolição volta tudo no fim | É o mesmo saldo das melhorias (passo 5). Um custo por etiqueta (toros) volta como o item dessa etiqueta que a vila mais tem ou, se não tiver nenhum, o do próprio edifício |
| "2 colónias vivas ou rotas com 2 vilas" | `allies >= 2`: colónias e vilas ligadas por estrada contadas juntas | Uma métrica só mostra-se no atril como "1 / 2"; uma condição com "ou" aparecia como texto do data pack. Uma colónia e uma estrada também é olhar para fora |
| "A capital é a vila de nível 6 de uma linhagem" | A primeira a lá chegar; as seguintes são do reino dela, mesmo a vila-mãe | Uma linhagem pode ter mais de uma vila de nível 6, e a capital não deve mudar de sítio |
| Demolir "para abrir uma rua" | Só a rua principal, só numa cidade, e só quando uma casa sozinha resolve | "Regras apertadas": um caso em que a vila perde uma casa tem de ser raro e claro |

Por resolver:

- **Nada disto foi visto em jogo.** Os passos 5 e 6 também não: o desenho pedia que este passo
  viesse depois de os anteriores serem jogados.
- O nome do nível 6 é "Capital" para todas as vilas que lá chegam, mesmo as que são de um reino
  com outra capital.
- O reino ainda não faz nada: tributo, defesa comum e fronteiras ficam para um desenho próprio.
- Só se junta uma vizinha de cada vez, e só casas. Uma junção abandonada (obra parada) fica com as
  duas casas a meio, como qualquer melhoria abandonada.
- Depois de uma demolição só o traçado da rua fica protegido; o resto do terreno livre pode voltar
  a receber um edifício.
- Os limites do desvio (metade a mais, 12 colunas) estão em Java (`Streets`), não num data pack.
- O fim de uma demolição no jogo (o lote sai do plano, o material volta, a rua é pisada) corre no
  `DimensionRuntime`; os testes cobrem cada peça, não essa ligação.
- A reserva de materiais para emergências (nota do passo 2) continua por fazer.


## 15. Encomendas: o que a vila não consegue juntar, compra-o com esmeraldas (feito)

Estado: aceite e implementado (2026-12-19). Complementa o #181 (os artesãos ocupam os ofícios da
terra vazios): esse dá mãos à vila; este dá-lhe a pedra e o carvão que essas mãos não encontram.

### O problema (playtest de 2026-12-19)

Mundo superplano "Test2", vila "Vale do Sol", nível 3, 12 pessoas para 5 camas. No baú: 1038 pães,
448 toros de carvalho-escuro, 431 de abeto, 486 esmeraldas, 24 pedregulhos e nenhum carvão. O
`debug grow why` dizia "not affordable" a todos os edifícios (casa 93, poço 54, torre 334, mercado
168, capela 777, armazém 267, câmara 348, até a quinta, por causa das lanternas): todas as contas
pedem pedregulho (a pedra cortada e a lisa também se pagam em pedregulho) e carvão (tochas e
lanternas). Num mundo superplano não há pedra nem carvão a juntar, por isso a vila ficava parada
para sempre com as esmeraldas no baú (que, acima do teto do tesouro, ainda se gastam sozinhas).

### A regra (`core.order.MaterialOrders`)

Uma vez por dia, cada vila olha para o que lhe falta para o edifício que mais quer
(`LevelGrowth.nextBill`: aquele para que está a juntar, senão a primeira resposta da necessidade
que mais aperta), contado como o `Payment` paga: itens específicos primeiro, pedra cortada pelo
pedregulho, um item nunca conta duas vezes. Não se usa o `materialsWanted` da última decisão: no
e2e do mundo do jogador a vila quase nunca chegava a decidir "não consigo pagar", porque antes
disso a obra era travada pelas ameaças da noite (`not_now`) ou pela falta de cartógrafo, e o
`materialsWanted` ficava vazio; a primeira versão não observava nada.

1. **Observa antes de comprar.** Cada material em falta fica em observação (`Account.Watch`: desde
   que dia e quanto faltava então). Durante `patience_days` (3) não compra nada.
2. **Nunca compra o que consegue juntar.** Passada a paciência, mede o ritmo a que fechou a falta
   desde que começou a observar (os seus mineiros, o jogador que lhe vendeu, as caravanas dos
   vizinhos que já vêm a caminho). O que juntaria a esse ritmo em `reach_days` (10) não se compra;
   compra-se só o resto. Num mundo superplano o ritmo é zero e compra a falta toda; numa vila com
   pedreira, nada.
3. **O que já vem a caminho não se encomenda outra vez**: as caravanas da rede (a rede já pede aos
   vizinhos os materiais da obra, `TradeNeeds`) e as encomendas da própria vila.
4. **Preço da curva do mercado, com a margem do mercador.** Cada bem paga o valor da curva da vila
   (`TradeGood.curve(população, falta)`, a mesma do mercado) mais `markup_basis_points` (+50%), e
   uma margem que sobe com as unidades encomendadas na semana (`rise_basis_points`: +100% a mais
   quando chega a `weekly_units`). Sem margem já é mais caro do que o que a vila paga a um
   jogador (`Market.orderCost` > `saleValue`, propriedade jqwik): vender à vila é sempre melhor
   negócio, e o mercador é o último recurso.
5. **Limites.** Guarda `reserve_emeralds` (32) que nunca gasta; no máximo `weekly_units` (512)
   unidades e `weekly_emeralds` (128) esmeraldas por semana; no máximo uma encomenda por dia.
6. **Etiquetas e preços.** Uma etiqueta (`#minecraft:logs`) compra-se como o membro com preço mais
   barato; um material sem preço no data pack nunca se encomenda.
7. **Paga logo e chega depois.** As esmeraldas saem do baú quando encomenda; os bens chegam
   `travel_days` (2) depois. Pelo caminho não são de ninguém, como os de uma caravana. Uma
   encomenda para uma vila que desapareceu perde-se.

Desligada (`orders.enabled: false`), nenhuma vila encomenda nem observa: é o comportamento antigo.
A secção `orders` da config lê-se todos os dias (`Supplier`), por isso um `/reload` da config
aplica-se sem reiniciar.

### A caravana do mercador (`common.order.MerchantWalkers`)

No último dia da viagem, com a vila carregada, aparece um caravaneiro (o mesmo ator das caravanas
da rede) com um lama de alforges, vindo da borda da terra carregada: por uma estrada da vila,
quando ela tem uma; senão, pelo ponto seco mais afastado (até 48 blocos) numa direção tirada da
encomenda. Caminha até à vila e, ao chegar, entrega (antes do dia). A encomenda é o único registo
dos bens, por isso nada se duplica. Se o caravaneiro morre, se a terra descarrega, ou se fica
preso três minutos, as figuras saem e a encomenda chega no seu dia na mesma (matá-lo não dá nada
ao jogador). As figuras nunca se gravam com o mundo.

### Onde se vê

- `debug grow why` acaba com `orders: ordered 3 coal, 76 cobblestone, arriving day 15 (24 emeralds)` (o dia contado como no `debug villages`).
- `/citymustgrow debug orders` mostra as encomendas a caminho, o que a vila observa e o gasto da
  semana; `debug orders place` encomenda já (sem a paciência; decide primeiro se a vila ainda não
  decidiu desde o arranque); `debug orders arrive` traz as encomendas já.
- Na crónica do livro da vila: "Encomendou a um mercador (N)" e "Chegou a caravana de um mercador
  (N)". O número de caravanas do livro conta também as encomendas a caminho.
- No log do servidor: a encomenda, a caravana que aparece e a entrega.

Sem payloads novos: o protocolo não muda.

### Guardado

`data/citymustgrow_orders.dat` por dimensão (`OrdersSavedData`, formato 1): as encomendas a
caminho e a conta de cada vila (observações, semana, último dia), por isso reiniciar o servidor
não apaga a paciência já cumprida.

### Testes

- `MaterialOrdersTest` (18): paciência, só o que não junta, o ritmo lento compra só o resto, o que
  vem a caminho (vizinhos e encomendas próprias), etiqueta pelo mais barato, sem preço nunca,
  reserva, limites da semana (unidades e esmeraldas) e a semana seguinte, uma por dia, à força,
  desligado, a chegada e o caminho de uma vila que desapareceu, e a gravação do livro.
- `MarketOrderCostTest`: o preço com a margem, e duas propriedades jqwik (o mercador é sempre mais
  caro do que qualquer jogador; mais unidades nunca custam menos).
- `PaymentMissingTest`: o que falta, chave a chave, contado como se paga.
- `OrdersSavedDataTest`, `ServerConfigTest` (secção `orders`), `ArchitectureTest` (o pacote
  `core.order` só vê o domínio, a economia e o mercado; nada abaixo de `app` o usa).
- GameTests (`OrderGameTests`): uma vila do deserto num chão de erva, com toros e esmeraldas mas
  sem pedra nem carvão, e com as obras travadas (como pelas ameaças da noite) enquanto espera, não
  começa nada; ao fim da paciência encomenda a pedra, paga-a, recebe-a no dia e, calma outra vez,
  começa a construir. Os comandos `debug orders place/arrive` e o `debug grow why` na vila
  verdadeira do servidor. A caravana do mercador aparece a 20 blocos, caminha e entrega antes do
  dia.
