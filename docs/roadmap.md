# Roadmap

Cada fase tem de ser jogável sozinha. Testes de multiplayer entram em cada fase.

> **Decisão de arquitetura**: o mod passou de só-servidor para servidor e cliente (variante A,
> cliente obrigatório; só 1.21.11). Ver [`docs/decisions/server-client-transition.md`](decisions/server-client-transition.md)
> para o contexto, as decisões tomadas e o impacto nos itens abaixo (secção 8).

> **Progressão da vila (Fase 7)**: o terceiro playtest mostrou a vila a estagnar por decidir com
> condições soltas presas à população. A Fase 7 dá-lhe um nível, uma árvore de construções e
> decisão por necessidades. Ver [`docs/decisions/village-progression.md`](decisions/village-progression.md)
> (os 7 passos feitos: nível, árvore, necessidades, atril, obras como respostas, melhoria no lote,
> rua principal, casas do gerador por nível, demolir e o reino; o que o reino faz fica para um
> desenho próprio).

> **As vilas do mundo geradas pelo mod (Fase 9)**: o objetivo final; a vila gerada e a que cresce
> saem da mesma receita. Ver [`docs/decisions/geracao-de-vilas.md`](decisions/geracao-de-vilas.md).

> **História das vilas (Fase 10)**: as vilas também decaem, e cada vila gerada tem um passado
> calculado da seed (cadeia de Markov de fases), do império à ruína, com lore sem LLM. Ver
> [`docs/decisions/historia-das-vilas.md`](decisions/historia-das-vilas.md).

> **Ofícios, painéis e o jogador na vila (Fase 8)**: todo o ofício com ferramentas passa a ator e conta como população,
> militares alistados da população, painéis presos a sítios da vila e um papel conquistado para o
> jogador (cidadania, casas, liderança). Ver [`docs/decisions/villagers-oficios-e-governacao.md`](decisions/villagers-oficios-e-governacao.md).
>
> **Ofícios próprios (Fase 8)**: profissões nossas registadas a sério, com posto, ofertas, traje,
> falas e produção na economia da vila (padeiro, estalajadeiro, jogral, caçador, apicultor,
> carvoeiro), nas oficinas Estalagem e Cabana do mato. Ver
> [`docs/decisions/oficios-proprios.md`](decisions/oficios-proprios.md).

> **Árvores de tropas (Fase 11)**: soldados por cultura em árvores de níveis com ramos, experiência e
> promoções pagas pela vila, como no Mount & Blade; revê o R3.26 (arquétipos em rotação). Ver
> [`docs/decisions/arvores-de-tropas.md`](decisions/arvores-de-tropas.md).

> **Gerador procedural de estruturas (Fase 6)**: a Fase 2 constrói com templates NBT vanilla
> inteiros; a Fase 6 introduz um gerador simbólico-depois-voxel próprio que os substitui
> gradualmente. Ver [`docs/decisions/procedural-structure-generator-v2.md`](decisions/procedural-structure-generator-v2.md).

## Fase 0 — Fundações
- [x] Gradle multi-módulo (`api`, `core`, `common`, `fabric`, `neoforge`) a compilar nos dois loaders, CI
- [x] Sim Kernel mínimo: RNG determinístico por vila (`SimRandom`), `TickScheduler` com orçamento, `CommandQueue`
- [x] Domínio mínimo: `Village`, `Stockpile`, população; `VillageSimulator` (online ≡ catch-up offline)
- [x] Portas `VillageRepository` e `GameClock`; casos de uso `SimulationService` e `VillageFounder`
- [x] Testes-âncora: determinismo, catch-up offline, ArchUnit
- [x] Adaptador SavedData (`VillagesSavedData`) + composition root + scheduler ligado ao tick do servidor (Fabric e NeoForge)
- [x] Deteção de vila por POIs (sino + camas + villagers) e nome procedural por paisagem
- [x] Armazenamento por dimensão
- [x] GameTests automáticos nos dois loaders (`./gradlew gameTest`)
- [x] `/citymustgrow debug` (profiler, `villages`, `found <nome>`)

## Fase 1 — Economia mínima
- [x] Economia abstrata: empregos (fazendeiro, lenhador, mineiro), força de trabalho por peso,
      produção por trabalhador, dieta com valores de comida vanilla, crescimento limitado por camas
- [x] Motor de regras `when/do` interno a ajustar prioridades (ex.: pouca comida → mais fazendeiros)
- [x] Economia e regras carregadas de data packs (`data/<ns>/citymustgrow/...`), com `/reload`
- [x] Trabalho físico (lenhadores): villagers desempregados de vilas carregadas cortam árvores
      naturais, replantam e entregam a madeira; a produção abstrata só completa o que faltar
- [x] Trabalho físico (agricultores): colhem culturas maduras em farmland, replantam e entregam;
      o trigo vira pão (3:1) na entrega
- [x] Armazém real: um baú construído pela vila (2 troncos) espelha o `Stockpile`; o que os
      jogadores tiram sai do stock, o que põem entra, itens personalizados não são tocados
- [x] Trabalho físico (mineiros): extraem faces expostas de rocha natural longe do centro, sem
      abrir buracos, sem rebaixar o chão e sem minar debaixo de construções

## Fase 2 — Construção
- [x] Plano de lotes: a vila reserva terreno plano, seco e natural à volta da praça, deixando
      caminhos entre lotes (`/citymustgrow debug plan <w> <d>`, `debug lots`)
- [x] Construtor: um villager ergue um template vanilla num lote, bloco a bloco, virado para a
      praça, com materiais pagos do stock (custos por data pack; `debug build <template>`)
- [x] Crescimento: a vila decide sozinha o que construir (uma vez por dia, vilas ativas). Tipos de
      edifício por data pack (`citymustgrow/building`: casa se `free_homes < 2`, quinta se faltar
      comida ou houver menos de 1 quinta por 4 villagers), com 4–7 templates vanilla pequenos por
      estilo (plains, taiga, savanna, snowy, desert; os outros biomas usam plains). As camas contam-se
      dos POIs todos os minutos (`debug needs`, `debug grow`)
- [x] Custos equilibrados: arenito, terracota, gelo e vidro passam a custar pedregulho/carvão (a casa
      do deserto custa ~72–92 de pedregulho, a de plains ~80–118 de troncos+pedregulho); chão natural,
      culturas, lã e camas são grátis de propósito (`material_cost/free.json`)
- [x] Planeador assíncrono: **resolvido por medição, fica síncrono**. `LotPlanner.plan` puro
      (terreno falso, raio 48): 0,04–0,5 ms por lote, 0,16 ms sem espaço (era 41 ms antes da
      reescrita com arrays). Decisão real com `LevelTerrain` (e2e NeoForge, terreno natural):
      2–8 ms, 1 vez por dia por vila ativa, e no máximo uma vila decide por verificação. O custo
      dominante é ler o terreno, que tem de ficar na thread do servidor
- [x] Armazém e poço como tipos de edifício: `citymustgrow:storehouse` (prioridade 3, uma vez por
      vila) e `citymustgrow:well` (prioridade 2), reaproveitando templates vanilla fora do catálogo
      de casas (masons/tool_smith/tannery/fisher_cottage para o armazém; fountain/meeting_point para
      o poço, alguns com um 2º sino — inofensivo, qualquer sino da vila já toca o alarme na Fase 3).
      Desert e snowy não têm meeting_point pequeno o suficiente (todos ultrapassam 9 blocos de lado):
      usam o `default` (fonte de plains) tal como o formato já previa
- [x] Planeamento incremental: **decisão por medição, fica síncrono por agora** (mesma conclusão do
      item acima). Com uma vila a decidir por verificação e 2–8 ms já medidos, não há sinal de que
      seja preciso; revisitar via R2.15 se o profiler um dia mostrar o contrário

## Fase 3 — Defesa
- [x] Mapa de ameaças por vila e alerta por vizinhança: quem vê um hostil avisa quem está perto,
      de villager em villager, até chegar aos guardas; quem está em perigo foge para o centro
- [x] Guardas = iron golems vanilla da vila (nunca os construídos por jogadores), comandados por
      uma Utility AI (intercetar, escoltar, guardar o ponto de reunião, patrulhar); fica sempre
      pelo menos um guarda com os civis
- [x] Esquadrões: contra várias ameaças os guardas reúnem-se antes de atacar e atacam juntos
- [x] Protocolo de raid: raid ativa ou sino tocado dão alarme; os villagers reúnem-se no sino e os
      guardas guardam-no (`/citymustgrow debug alarm`, `debug threats`)
- [x] Contratação: vilas com população e ferro no stock contratam um golem (36 lingotes, 1 por dia)
- [x] Depois do 1.º teste em jogo: toda a vila com ≥ 2 villagers forma o 1.º guarda sem custo (as vilas
      naturais não têm ferro); os seguintes pagam-se com ferro (12) ou, sem ele, esmeraldas (6), e os
      mineiros também encontram ferro (0,25/dia). `guard_cost` no data pack é uma lista de alternativas
- [x] Centro da vila (`citymustgrow:town_hall`, templo/biblioteca vanilla por estilo, prioridade máxima,
      junto ao sino): depois de construído é o ponto de reunião e abrigo, para os villagers se agruparem
      onde é fácil defendê-los
- [x] Fuga com cobertura: quem ouve o aviso (cadeia de villagers) vai para o refúgio mesmo sem guardas;
      um villager cujo caminho para o centro passa perto de um hostil fica exposto e um guarda põe-se
      nesse caminho, entre o hostil e a rota de fuga
- [x] Rondas à volta da vila (anel de 8 pontos a 24 blocos): de dia 1 guarda em cada 3 (sempre o 1.º),
      de noite metade, a outra metade descansa no centro
- [x] Postos de vigia que avistam perigos de longe e avisam a vila (lote `citymustgrow:watchtower`)
- [x] Abrigos e vários pontos de reunião: casas e armazém construídos (`"shelter": true` no tipo de
      edifício) são refúgios; quem está em perigo (ou sob alarme) vai para o refúgio seguro mais
      próximo (sem hostil a menos do raio de perigo), senão foge; os guardas da reserva e os restantes
      sob alarme espalham-se pelos refúgios com mais villagers. Sem casas fica tudo no centro
      *Sexto playtest:* o centro deixou de ser refúgio. As casas são os lotes de abrigo e as camas
      debaixo de teto; a vila recolhe-se nas casas mais perto do coração dela (`Refuges.keep`) e quem
      está em casa com hostis à volta fica lá dentro. O vigia anda a ronda sem parar, a rota das
      rondas é uma sugestão (`Rounds`) e os guardas já não ficam parados diante de um alvo longe do
      sino, por cima de uma caverna ou num ponto sem caminho (ver `refinements-batch.md`, RS.1–RS.4)
- [x] Creepers: fuga dos civis sem os guardas os atacarem corpo a corpo
- [x] Afinação da Utility AI por data pack (raios, esquadrão, alarme, custo e persona do guarda)
- [x] Guardas comuns são **atores** (`citymustgrow:actor`, persona `citymustgrow:guard`) contratados
      pela vila (12 lingotes de ferro), com o nome "Guarda de <vila>" e comandados pela mesma Utility AI;
      os golems naturais continuam guardas e o golem só é contratado se a persona não existir
- [x] Noite: sem ameaças, metade dos guardas faz a ronda pelos refúgios (ou à volta do centro) e a
      outra metade descansa num refúgio, trocando todas as noites; um guarda sozinho faz sempre a ronda
- [x] Reforço entre vilas vizinhas: uma vila sob alarme ou com mais ameaças do que guardas recebe um
      guarda contratado de cada vila vizinha calma a ≤ `reinforce_radius` (160) que tenha ≥ 2 guardas,
      até 2; o empréstimo é recalculado a cada passo e acaba quando a vila acalma (`debug threats`
      mostra `borrowed` e `shelters`). A afinidade entre vilas entra na Fase 5

## Fase 4 — Comércio com o jogador
- [x] Mercado da vila num ecrã de baú vanilla (9x6) aberto pelo servidor: agachar + usar um villager
      adulto da vila (`debug market` para operadores); clicar vende/compra uma pilha, shift vende
      tudo / compra 10 pilhas; nenhum clique mexe em itens (anti-dupe testado com pacotes reais)
- [x] Economia real: o que o jogador vende entra no `Stockpile`, o que compra sai; as esmeraldas da
      vila são a tesouraria (a vila não paga o que não tem e guarda uma reserva de 25% da meta)
- [x] Preço marginal por oferta e procura (`p(s) = 2·base·T/(T+s)`, meta `T` cresce com a população),
      integral exata em micro-esmeraldas: partir um lote nunca rende mais, comprar e revender nunca
      dá lucro (testes de propriedade); spread de 10% de cada lado
- [x] Reputação por jogador e por vila (SavedData `citymustgrow_market`): trocas justas dão até 3% de
      bónus, só a partir do dia seguinte; histórico das últimas 16 trocas (`debug trades`)
- [x] Preços base por data pack (`citymustgrow/price/*.json`, com `/reload`; `debug prices`)
- [x] Receitas próprias: os ofícios têm `finds` por data pack (achados raros, sempre produzidos à
      taxa diária porque o trabalho físico não os entrega); os mineiros encontram 0,15 esmeraldas por
      dia cada, para a tesouraria
- [x] Roubo: o que sai do baú do armazém enquanto um jogador o tem aberto conta como roubo (histórico
      `STOLE`, reputação −3× o valor); com reputação negativa a vila não lhe compra nada (não se revende
      o que se tirou) até voltar a comprar à vila
- [x] Procura: a meta de stock soma os materiais do edifício que a vila precisa mas ainda não pode
      pagar (última decisão de crescimento; tags valem para os itens da tag) e a parte de cada alimento
      em 3 dias de consumo, por isso o que falta fica mais caro (a obra em curso já foi paga à cabeça)
- [x] Posto de mercado: tipo de edifício `citymustgrow:market` (população ≥ 6, um template vanilla por
      estilo) com a Mesa de Negócios no meio do lote, posto do mercador villager
      (`citymustgrow:merchant`); usar a mesa ou o mercador abre o mercado da vila. Reposta se
      desaparecer

## Fase 5 — Rede de vilas
- [x] Grafo de vizinhança por dimensão: vilas com centros a ≤ 512 blocos são vizinhas
      (`Neighbourhood`, recalculado a partir das vilas, sem estado a manter)
- [x] Relações: afinidade por par de vilas, +1 por caravana entregue (máx. 100); afinidade maior
      dá caravanas maiores e prioridade na partilha do excedente
- [x] Acordo de troca: excedente/défice a partir do stock e do consumo (comida em pontos de
      nutrição, reserva de 6 dias, pede até 3; materiais dos ofícios, guarda 64, pede até 32);
      uma vila nunca envia o que precisa e conta o que já vem a caminho
- [x] Caravanas abstratas: uma vez por dia de jogo; os bens saem do stock, ficam em trânsito
      ⌈distância / 256⌉ dias (mín. 1) e chegam depois; regressam a casa se o destino desaparecer.
      Rede em lockstep com as vilas: online ≡ catch-up offline (testado com jqwik), com teto de
      60 dias como a simulação
- [x] Estado próprio em `citymustgrow_network` (SavedData): relógio da rede, afinidades,
      caravanas em trânsito e estradas planeadas
- [x] Estradas: o comércio constrói estradas (afinidade ≥ 3); A* em grelha de 4 blocos sobre a
      porta `RoadGround`, contorna água, falésias (> 1 bloco por coluna) e construções; terreno
      não carregado conta como aberto
- [x] Pavimento: `dirt_path` com 3 de largura, só sobre grama/terra natural com o topo livre
      (ervas pisadas, flores não), só em chunks com entidades a correr, com `mob_griefing`,
      longe 8 blocos das praças; 32 colunas por segundo
- [x] Debug: `/citymustgrow debug network` (vizinhos, afinidade, estradas, caravanas),
      `debug network trade`, `debug network arrive`, `debug network road`
- [x] Caravana física: com as duas vilas carregadas e estrada entre elas, um caravaneiro (ator com
      persona `citymustgrow:caravaneer`) puxa um lama pela estrada; ao chegar entrega logo (antes do dia),
      morto pelo caminho a caravana é roubada (metade perdida, afinidade −3), se a estrada descarrega
      segue abstrata. O registo da caravana é a única verdade dos bens (nunca duplica); as figuras nunca
      são guardadas com o mundo
- [x] Estradas planeadas às cegas (terreno por carregar) ficam marcadas e são replaneadas quando todo
      o traçado é conhecido; pontes: a estrada atravessa até 8 colunas de água seguidas (mais caro do que
      um desvio curto, nunca lava) e o pavimento põe um tabuleiro de tábuas de carvalho, um tronco das
      vilas por coluna
- [x] Parâmetros da rede por data pack (`citymustgrow/network/*.json`, todos os campos, com `/reload`)
      e procura das obras: a vila pede e guarda o que falta ao edifício que ainda não pode pagar
- [x] Relações que descem: −1 por cada 7 dias sem caravana e −3 por caravana assaltada. Efeitos:
      só vilas com afinidade ≥ 1 emprestam guardas (e ajudar dá +1), e 25% da reputação de um jogador nas
      vilas aliadas (afinidade ≥ 3) conta no mercado (boa fama e fama de ladrão viajam entre amigos)

## Fase 6 — Gerador procedural de estruturas
> **Ferramentas de desenvolvimento**: o editor de mundo ganha import/export de construções em
> Sponge Schematic v3 (`.schem`, compatível com WorldEdit/FAWE), e um repositório irmão
> (`minetest/`) dá uma ferramenta leve, sem motor de jogo nenhum, para pré-visualizar essas
> construções (vista isométrica texturada) via MCP. Não é uma fase (não é jogável sozinha); ver
> [`docs/decisions/building-schema-and-preview-tool.md`](decisions/building-schema-and-preview-tool.md).

Ver [`docs/decisions/procedural-structure-generator-v2.md`](decisions/procedural-structure-generator-v2.md)
para o pipeline completo, o modelo de dados e as decisões já fechadas. A Fase 2 (templates NBT)
não é removida: fica como fallback até cada `TipoDeEstrutura` ter gerador próprio testado.
- [x] Modelo de dados simbólico no `core` (`core.structure`: grelha `short[]` de papéis semânticos,
      `Brief`, `StructureRecipe`, `StructurePlan`) e pipeline com falha precoce (reporta inviável e em
      que passo, sem gerar blocos). O `Site` (terreno real) entra com o passo do terreno: por agora
      a casa assume o lote nivelado que o `LotPlanner` entrega
- [x] Casa mínima: caixa, telhado de duas águas (com beirais a partir de 7 de largura), porta, uma
      cama e uma luz, validador voxel (apoio, caminho, altura livre, selagem, por perfil de agente) e
      `StructureRecipe` determinística (RNG por fase, versão do gerador). A receita é o id do
      blueprint, por isso obras, reparações e saves funcionam sem formato novo. Também em
      `/citymustgrow debug structure house|place`
- [x] Casa versão 2, a que as vilas constroem (progressão, passo 6): janelas a compasso, 1 a 6
      camas, segundo andar com escada interior, telhado plano no deserto, paletas por paisagem e
      por nível (madeira, pedra, tijolo); a mesma receita crescida numa melhoria
- [x] Casa versão 3, com ofício: fiada de base em pedra sob as paredes e frechal do madeiramento
      sobre elas, telhado de outro material que as paredes (madeira escura sobre tábua, ao mesmo
      preço), cumeeira em viga, telhado saído sobre as empenas (a partir de 10 de comprido), chaminé
      numa parede lateral até acima da cumeeira, arbustos ao pé das paredes; afinação
      `more_than_a_box` (≥ 8 papéis sólidos). Casas da versão 2 já de pé ficam como estão
- [x] Casa versão 5, com relevo: beiral sempre que o lote o permite (lados a partir de 7 de
      largura, empenas a partir de 10 de comprido); alpendre na empena da porta (a partir de 10,
      também em dois pisos) com telhado próprio encostado à parede sob o beiral, postes e guarda;
      portadas junto às janelas do rés-do-chão; friso de lajes ao nível do andar de cima; janela
      alta na empena; paredes de 4 sob telhados largos (11+) e alpendres; empena de tábua sobre
      paredes de tijolo
- [ ] Luz por cobertura (propagação + fontes gananciosas até ao limiar); beiral nas casas de
      menos de 7 (pede telhado além do lote); a casa do deserto continua uma caixa (parapeito, toldo);
      critério mínimo de interesse visual em
      [`docs/decisions/procedural-structure-generator-visual-quality.md`](decisions/procedural-structure-generator-visual-quality.md)
- [ ] Planta com várias salas: grafo de programa, subdivisão BSP/treemap, portas pelo grafo
- [ ] Variantes de telhado (quatro águas) e andares com balanço; pontuação de K
      candidatas (encaixe, custo, estética, diversidade, função) + refinamento local
- [ ] Terreno: nível de piso por menor movimento de terras, pisos desnivelados/estacas/terraços,
      rampas de transição
- [ ] Poço (primitiva radial, água garantida), poste de luz (ao longo de estradas/cruzamentos),
      posto de vigia (substitui o item em aberto da Fase 3 — avista perigos, avisa a vila)
- [ ] Muros por níveis (paliçada → muro completo → muro com torres) com âncoras de defesa
      (postos de arqueiro, rotas de ronda) consumidas pela Utility AI da Fase 3
      *Feito em parte (`feat/muralhas-com-forma`):* a paliçada é de troncos com estacas, e o muro de
      pedra tem ameias salientes (mísula, parapeito, merlões alternados) e pedra musgosa e rachada
      (decisão `muralha-torres-portoes.md`)
- [ ] Operações incrementais (acrescentar andar/ala, subir nível de muro) e reparação a partir do
      registo de danos, nunca por comparação cega com o mundo (não desfaz alterações do jogador)
- [ ] Testes: propriedades por seed×estilo×terreno (grafo ligado, camas ≥ N, apoio, luz, selagem,
      determinismo), golden tests em texto, taxa de aceitação ≥ 95% com ≤ 3 repetições. Feito para a
      casa mínima (propriedades por seed×tamanho, 5 golden em texto, meta-testes do validador, taxa
      de aceitação, e um GameTest em que o villager do jogo acha caminho até à cama); faltam os
      eixos de estilo e terreno, que ainda não existem
- [x] Interiores mobilados: uma passagem partilhada (`Furnishing`) mobila as divisões das casas (v7), das
  tabernas (v2) e das casas das oficinas (v4) por função e por escalão de riqueza, sem blocos de ofício
  ([decisão](decisions/interiores.md)). Por fazer: divisórias, salão, armazém, guarnição, igreja.

## Fase 7 — Progressão da vila
Ver [`docs/decisions/village-progression.md`](decisions/village-progression.md): o nível, a
árvore, as necessidades e as questões em aberto. O terreno que segue a forma da vila (`Land`) é
pré-requisito.
- [x] Nível da vila (1 a 6) guardado, com requisitos por data pack (`level/<n>.json`); os edifícios
      ganham nível mínimo; o que lia `VillageTier` (candeias, muralha, ofícios) lê o nível; notícia
      e crónica ao subir; o HUD e o `debug grow why` mostram o nível e o que falta para o seguinte
- [x] Decisão por necessidades (pressão medida e escada de respostas, data pack `need/*.json`) em
      vez de uma condição por edifício; prosperidade (métrica e necessidade); casas à frente da
      população; a vila com comida e nada a apertar constrói o que o nível seguinte pede
- [x] Ritmo da população pelas casas: cada cama livre pode trazer um habitante por dia (50 %), até
      um por casal, com comida de reserva para a vila já crescida (antes: um por dia, 20 %)
- [x] Atril no centro da vila como o sítio onde se vê tudo (nível e o que falta, necessidades,
      árvore, obras, stock, crónica); atril e mesa de cartografia na praça desde o nível 1; HUD
      reduzido a nome, nível e alarme; o baú muda-se para o primeiro armazém
- [x] Candeias, muralha, pontes, caminhos e guardas como respostas das necessidades de luz,
      segurança e ligação (`"work"` em `need/*.json`), com contadores de ameaças dos últimos 3 dias
      guardados na vila (hostis vistos e mortos, aldeões mortos, edifícios danificados); guardas por
      nível (o nível 4 pede 4); o atril mostra as obras de cada necessidade e as ameaças recentes
      *Playtest (`feat/pontes-entre-caminhos`):* os caminhos de uma vila (vanilla, sobretudo) que
      paravam num rio, um em cada margem, ficavam por unir: cada casa tinha caminho na sua margem e
      só se pedia ponte a quem ficava isolado. Agora os pedaços de caminho a 64 blocos do centro que
      a água separa unem-se por uma ponte onde ficam mais perto (`Crossings`, até 12 colunas de água).
      E o `dirt_path`, um pouco mais baixo do que um bloco, conta como chão: antes, nem os caminhos
      novos nem a rua se juntavam aos caminhos de terra
- [x] Melhorar edifícios no próprio lote (`upgrades_to`: casa → casa melhorada no nível 3 → casa de
      dois andares no 5, pagando só a diferença, com as camas a contar durante a obra) e a rua
      principal da praça aos portões, pavimentada pelo cartógrafo (gravilha no nível 3, calçada
      no 5), como resposta da ligação
- [x] Casas do gerador (Fase 6) como resposta de abrigo, com a semente da vila e a paleta da
      paisagem e do nível; a melhoria é a mesma casa crescida no mesmo lote (uma cama, depois um
      andar). Os outros edifícios continuam em templates vanilla (até às construções nativas, Fase 9)
- [x] Demolir para reorganizar (juntar duas casas pequenas numa grande quando a melhoria não tem
      para onde crescer; uma cidade deita abaixo a casa que está sozinha no caminho da rua
      principal), só o que a vila construiu e com camas livres para quem lá mora; o reino (o nível 6
      pede duas colónias ou vilas ligadas por estrada, e a primeira vila de uma linhagem a chegar
      lá é coroada capital)
- [ ] O que o reino faz: tributo, defesa comum, fronteiras (desenho próprio)

## Fase 8 — Ofícios, painéis e o jogador na vila
Ver [`docs/decisions/villagers-oficios-e-governacao.md`](decisions/villagers-oficios-e-governacao.md)
(proposta original em `villagers-oficios-e-governacao-proposal.md`). Os villagers estendem-se com
ofícios e módulos de comportamento, os painéis passam a estar presos a sítios da vila e o jogador
ganha um papel conquistado; a vila continua autónoma. Nada substitui o que as fases anteriores
fazem: o mercado da Fase 4 continua, e a troca vanilla fica atrás de um interruptor, desligado.
- [ ] Spike: ofício e ponto de interesse novos reclamados por villagers; villager convertido em ator
      de ofício e de volta; painel próprio no lugar da troca; módulo de ofício dentro do `Brain`, com custo de tick
- [ ] Módulos de ofício por composição (ferreiro repara golems e forja, clérigo cura, cartógrafo
      planeia, construtor constrói), escolhidos pela Utility AI, desbloqueados pelo nível do villager
- [ ] Todo o ofício com ferramentas é ator: censo de villagers e atores como população; conversão
      villager ↔ ator ao tomar e largar o ofício; lenhadores, agricultores e mineiros migram (revê
      R3.25 e R3.32).
      *Feito:* agricultores, lenhadores e mineiros habitantes trabalham como atores do ofício e
      voltam a villager após um dia sem trabalho (decisão §11, passo 5); recolhem a uma cama da vila
      à noite e sob ataque, e o construtor da vila é um habitante que toma o ofício (passo 6). O
      villager que volta de um ofício traz o nível, a experiência e as trocas que tinha, e quem já
      trocou com um jogador nunca é chamado (passo 6). Faltam os ajudantes do construtor e os
      agricultores vanilla
- [x] Problema: a população parece nunca crescer (o `PopulationGrowth` sobe um contador sem
      criar villagers, e o contador não se reconcilia com mortes nem com a procriação vanilla);
      reproduzir, `why population`, nascimentos que criam villagers no mundo, GameTest.
      *Feito:* `Census` + `LevelCensus`, `debug village census` (decisão §11); a causa foi lida no
      código, não reproduzida num mundo
- [ ] Censo de habitantes com nome (todos, nascidos ou não, villagers e atores) como fonte da
      população, e árvore genealógica (pais, cônjuge, apelido herdado, antepassados com poda).
      *Feito para os villagers (o mercador incluído), os guardas, os trabalhadores e o construtor;*
      falta o caravaneiro e os colonos com nome. Painel do Censo no livro do Quadro
      (`feat/paineis-guarnicao-censo`)
- [ ] Militares vindos da população: a Mesa do Estratega alista villagers (limite por nível e
      população), o alistado passa a ator guarda, dorme no quartel e pode ser dispensado.
      *Feito:* alistamento entre os villagers adultos (no máximo metade da população), conversão
      villager ↔ ator com o mesmo habitante (`Offices`), dispensa quando a vila encolhe, guardas
      antigos adotados pelo censo (decisão §11, passo 2). Vigia e clérigo também vêm da população
      (passo 3). Mesa do Estratega (bloco) e limite por nível (passo 4); o quartel é a guarnição
      gerada, cujos beliches os guardas já usam (os atores abrem portas desde o passo 6). A vila põe
      a mesa no seu salão (passo 6). A mesa abre o painel da Guarnição
      (`feat/paineis-guarnicao-censo`)
- [ ] Ofícios de mercador (Mesa de Negócios, villager) e construtor (Mesa do Construtor, ator).
      *Feito o mercador* (`feat/mercador-villager`); falta a Mesa do Construtor
- [ ] Ofícios próprios além dos vanilla (decisão [`oficios-proprios.md`](decisions/oficios-proprios.md)).
      *Feitos seis* (`feat/oficios-proprios`): padeiro, estalajadeiro e jogral na Estalagem; caçador,
      apicultor e carvoeiro na Cabana do mato; profissões e postos registados nos dois loaders,
      ofertas por data pack, trajes, falas e cadeias de produção. Faltam o herbanário, a parteira, o
      efeito social do jogral e do estalajadeiro e os outros da lista (§6)
- [x] Quadro da Vila na praça e no salão (o livro da vila, e o mercado enquanto não há mercador);
      usar um villager abre o seu cartão (quem é, família, atividade, e os Pedidos), já não a troca
      (`feat/troca-nas-mesas`)
- [x] A tecla deixa de abrir painéis (resumo no chat) e o atril deixa de abrir o livro (`feat/livro-no-quadro`)
- [ ] Painéis de guarnição, obras e rede, censo e catálogo plano de obras com estados e motivos
- [x] Interruptor `trading.vanilla` no config do servidor, **desligado** por omissão: os villagers não
      negociam por si (decisão §6)
- [ ] Decretos com líder NPC (estilo pelo ofício e percurso), custo de influência e cooldown
- [ ] Cidadania e casas: comprar cidadania (até 3), comprar ou encomendar casa (até ~30%), imposto
      de propriedade com reversão, proteção suave; simulação da tesouraria antes de ligar
- [ ] Jogador líder por ranking de estatuto com histerese, inatividade e regência
- [ ] Social mínimo: rotina, necessidades, relações, diálogos por modelos, crónica.
      Direção (pedida a 2026-12-16): as boas ideias do MCA sem villagers dependentes do jogador, à
      maneira de Kingdom Come: Deliverance e Mount & Blade / Bannerlord. Relação por villager
      (−100..100, memória do que o jogador fez: ajudou, roubou, deu, defendeu a vila); conversa por
      tópicos no cartão (novidades e rumores da vila, o ofício, a família, os pedidos do villager);
      presentes que sobem a relação segundo o gosto de cada um e com rendimento decrescente; vida
      ambiente (cumprimentos ao passar, villagers que conversam entre si, opiniões sobre o líder).
      A vila continua autónoma: a relação abre conversas, preços e favores, nunca é condição para a
      vila funcionar.
      *Feito em parte* (`feat/conversas-com-villagers`, decisão
      [`conversas-e-relacoes.md`](decisions/conversas-e-relacoes.md)): relação por pessoa e jogador
      com faixas, conversa por seis temas no cartão, presentes pelos gostos de cada um, favores que
      enchem o stock da vila, a família e a vila lembram-se de quem feriu ou matou um dos seus,
      cumprimentos e conversas ouvidas na barra de ação. Faltam os efeitos nos preços, opiniões
      sobre o líder, gostos e linhas por data pack
- [ ] Eleição com fações, campanha e voto de desconfiança

## Fase 9 — As vilas do mundo geradas pelo mod
Ver [`docs/decisions/geracao-de-vilas.md`](decisions/geracao-de-vilas.md) (proposta original em
`geracao-de-vilas-proposal.md`). A vila gerada no mundo e a vila que cresce em jogo saem da mesma
receita; as vanilla deixam de ser geradas nos mundos novos e continuam a ser adotadas nos antigos.
- [ ] Spike: `StructureType` nos dois loaders, uma peça com receita + seed, independência da ordem
      dos chunks, alcance das peças, terreno, raids e gatos com a nossa estrutura
- [ ] Uma casa da mesma receita no worldgen e no construtor físico
- [ ] Planta da vila (lotes, ruas, programa) no `findGenerationPoint`, só com o `SiteProbe`
- [ ] `vanilla_villages` (manter | substituir), estrutura em `#minecraft:village` e nas tags dos
      mapas, loot, villagers com ofício e cama, paletas por bioma, raiz perto do spawn
- [ ] Idade por seed e posição; a vila gerada já com o seu nível; adoção com estado coerente e censo
- [x] Construções nativas (`feat/construcoes-nativas`): a quinta (terra lavrada e semeada, canais
      de rega ao comprido, vedação com duas aberturas, compostor e lanternas), o poço (água num
      parapeito de pedra, telhado de quatro águas sobre quatro postes) e o mercado (bancas de toldo
      às riscas dos dois lados, o centro livre para a banca do mercador) passam a ter gerador
      próprio. Nenhum tipo de edifício lista peças vanilla: tudo o que a vila ergue sai dos nossos
      geradores. As obras já feitas com peças vanilla continuam de pé e reparáveis
- [x] Oficinas dos ofícios (`feat/oficinas-dos-oficios`): um gerador de oficina por ofício (casa da
      vila com cama, a estação de trabalho do ofício encostada a uma parede, e um pátio vedado à
      frente da porta com um alpendre sobre dois postes e o que o ofício usa). Dez tipos de edifício:
      oficina do construtor (Mesa do Construtor, bloco novo), cabana do flecheiro, talho, casa do
      pastor, casa do pescador, oficina do pedreiro, forjas do ferramenteiro, do armeiro e do ferreiro
      de armas, e curtume. A necessidade `trades` (Ofícios) ergue-os por ordem, com a população, e a
      árvore de níveis pede alguns (decisão `integracao-dos-geradores.md`, passo 6). O que está no
      pátio nunca é posto de trabalho: cada oficina dá um ofício, como as do vanilla
- [x] Boom de fundação (`fix/boom-de-fundacao`): uma vila nova (abaixo do nível 3) atrai até 4
      colonos além das camas, para ter braços para as primeiras casas; a vila gerada deixa de ficar
      parada com 4 pessoas em 4 camas (`geracao-de-vilas.md` §10)
- [x] Dez fundadores e trégua (`fix/boom-de-fundacao`): a vila gerada nasce com 10 aldeões e
      provisões para eles; nos 5 primeiros dias os monstros do mundo não ficam nas suas terras e, se
      ficar vazia, chegam colonos (`geracao-de-vilas.md` §10.1)
- [x] O sítio pela seed (`feat/vilas-naturais`): o sítio de cada vila é levantado a partir da seed
      (esboço do ruído para ordenar, sonda da densidade para confirmar), o isolamento só conta vilas
      com sítio e o nível é limitado pelo terreno; na seed 20261220 nascem 34 de 34 vilas previstas
      (3 de 14 antes). Mapa da seed: `/citymustgrow debug seedmap` (`geracao-de-vilas.md` §13)
- [ ] Reinos gerados: as aliadas de uma capital gerada são as vilas reais vizinhas
      (`geracao-de-vilas.md` §13.7)
- [ ] Objetivo (2026-12-16): desligar as vilas vanilla e, onde uma existiria, gerar a nossa, ou
      gerar só as nossas com regras próprias de sítio. Falta refazer as casas adotadas das vilas
      vanilla

## Fase 10 — História das vilas
Ver [`docs/decisions/historia-das-vilas.md`](decisions/historia-das-vilas.md) (proposta original em
`historia-das-vilas-proposal.md`). As vilas decaem como crescem; a vila gerada traz um passado
determinístico (seed e posição) que decide o seu estado e alimenta a lore.
- [x] Decisão e ordem de trabalho (`feat/historia-das-vilas`)
- [x] Declínio no jogo vivo, parte 1 (`feat/declinio-das-vilas`): o nível desce um ao fim de
      `decline.level_fall_after_days` (20) dias vistos em falta, o pico fica e guarda o estilo da
      muralha e da calçada; tempos difíceis (prosperidade abaixo do que o nível espera) fazem
      partir gente depois de uma tolerância; condição da vila no livro e no `debug village`;
      crónica e notícia; tudo atrás de `decline.enabled`
- [ ] Declínio no jogo vivo, parte 2: manutenção e desgaste dos edifícios (a necessidade
      `maintenance`), emigrantes para a vila vizinha com camas livres
- [ ] História pura (`core.history`): cadeia de fases, acontecimentos, `Fate`, data pack,
      `debug history`; testes de determinismo, distribuição e validade
- [ ] Desgaste e ruínas (`structure.Decay`) no worldgen, no jogo vivo e na reparação; a vila gerada
      no estado do seu `Fate`
- [ ] Nomes por Markov de letras, por cultura, em data pack
- [ ] Crónica e lore: gramáticas por língua no cliente, livro da vila, tema *O passado*, livros nas
      ruínas, spike do Markov de palavras
- [ ] Regiões e reinos: história de região, plano de região, capitais por bairros

## Fase 11 — Árvores de tropas
Ver [`docs/decisions/arvores-de-tropas.md`](decisions/arvores-de-tropas.md). Como no Mount & Blade:
cada cultura (uma por paisagem) tem a sua árvore de tropas em níveis 1–6, com ramos; os soldados
ganham experiência e a aldeia promove-os quando paga o equipamento. Substitui a rotação fixa
guarda/arqueiro/pesado (R3.26), que fica só para data packs sem tropas.
- [x] Dados (`feat/arvores-de-tropas`): 8 culturas (`culture/*.json`), 129 tropas
      (`troop/<cultura>/*.json`, 15–18 por cultura), cada tropa uma persona para o resto do mod; as
      personas antigas (`guard`, `archer`, `heavy_guard`) são aliases de tropas das planícies
- [x] Núcleo puro (`core.defense.troop`): árvore, validação, ramo pelo que falta à guarnição ou pela
      escolha do jogador, experiência (mortes por ameaça, dias de serviço, treino na mesa do
      estratega), promoção paga do stock (tudo ou nada)
- [x] Recrutamento por cultura: recrutas de nível 1; a guarnição fundadora entra no nível 3
- [x] Painel da guarnição: nível, experiência e ramo escolhido por soldado (`GarrisonBranch`, protocolo 25)
- [x] Skins geradas por tropa (`tools/skinsmith troops`): cores da cultura, cota, tabardo, placas,
      riscas de patente na manga, capacetes; 4 pessoas por tropa
- [x] Bestas: os besteiros disparam (mais devagar, mais forte); os arqueiros nas torres são quem traz arco ou besta
- [ ] Tropas a cavalo (cavalaria, arqueiros montados): desenhadas, por fazer
- [ ] Mercenários sem cultura, contratados a esmeraldas
- [ ] Linha de apoio: o vigia e o clérigo como tropas com níveis (hoje ofícios à parte)
- [ ] Alvos de treino na vila; experiência por defender vizinhos

---

# Roadmap: refinamentos por fase

Este ficheiro não acrescenta fases. Cada fase mantém os seus itens `[ ]` já existentes e ganha aqui
sub-refinamentos, numerados (`R<fase>.<n>`) para poderem ser referidos em commits e issues.

Prioridades:
- **P1**: evita corrupção de dados, grief, exploit ou comportamento errado em multiplayer.
- **P2**: qualidade e coerência do comportamento.
- **P3**: polimento.

Os refinamentos partem só do roadmap. Alguns podem já estar tratados no código: risque-os.

## Critério de pronto de um refinamento
- [ ] Teste: unitário ou de propriedade no `core`, e GameTest se tocar na borda
- [ ] Observável: aparece no profiler ou num `debug` (e explica o porquê quando decide)
- [ ] Parametrizável: valores em data pack ou config, com default razoável
- [ ] Multiplayer: pensado para vários jogadores a agir ao mesmo tempo
- [ ] Reversível: desligável por interruptor de config, sem apagar dados

---

## Fase 0: Fundações

### Dados e ciclo de vida
- [x] **R0.1 (P1)** ~~Migrações encadeadas e fixtures de versões antigas~~. Dispensado por decisão (desenvolvimento inicial, sem retrocompatibilidade): os SavedData mantêm o número `format`, mas sem migrações. Reabrir quando houver um primeiro lançamento público.
- [x] **R0.2 (P1)** Leitura tolerante (`LenientCodecs`): campo opcional em falta ou inválido usa o default; uma entrada ilegível de uma lista (vila, relação, caravana, estrada, ronda, reputação, histórico) é registada no log e não impede o arranque. Uma vila ilegível fica isolada (guardada tal como estava, escrita de volta no save seguinte, nunca simulada nem apagada; `VillagesSavedData.isolatedCount()`); as restantes entradas, que se reconstroem sozinhas, são ignoradas com aviso.
- [x] **R0.3 (P1)** Ciclo de vida da vila: ativa, dormente, abandonada, dissolvida. Sem sino, camas ou villagers a vila fica dormente e depois abandonada (prazo configurável). Fusão quando duas vilas passam a partilhar POIs, sem duplicar stock. *Feito (parcial):* o ciclo de vida segue os dias seguidos sem população (`Lifecycle`: ativa, dormente, abandonada ao fim de `lifecycle.abandon_after_days`, dissolvida e removida ao fim de `lifecycle.dissolve_after_days`, por omissão 7 e 30; gente a voltar zera a contagem). `VillageMerger` funde vilas cujos centros ficam a menos de `lifecycle.merge_within_blocks` blocos (12 por omissão, 0 desliga) (sobrevive o id mais baixo; o que o baú de armazém mostrava fica no baú, o resto do stock passa uma só vez, sem duplicar). Não usa ainda sino/camas/POIs partilhados como critério, só a distância dos centros; centros iguais (vilas fundadas por comando) não se fundem*
- [x] **R0.4 (P1)** Falsos positivos na deteção: trading halls, farms de villagers e conversões de zombie villager não podem virar "vila". Mínimos configuráveis de camas e sino, e villagers com acesso real às camas. Comando `debug why-not-village <pos>`. *Feito (parcial):* mínimos configuráveis de camas (`detection.min_homes`) e de villagers livres (`detection.min_free_residents`); villagers presos em células (vidro ou blocos, `ThreatFilter.sealedIn`) não contam, por isso trading halls e farms de villagers deixam de formar vilas; `debug why-not-village <pos>` explica cada sino. Não trata conversões de zombie villager nem verifica caminho real até às camas, e o mínimo de sino é sempre 1.
- [ ] **R0.5 (P2)** Revalidação incremental dos POIs (sem varrer tudo): sino movido, centro recalculado com histerese.

### Nomes
- [ ] **R0.6 (P2)** Nomes únicos por mundo. Renomear o sino numa bigorna renomeia a vila (e a vila deixa de gerar nome). Listas de nomes por paisagem em data pack.
- [ ] **R0.7 (P2)** Textos com chaves de tradução próprias (`assets/citymustgrow/lang`, en_us e pt_pt), já que o cliente tem sempre o mod. Só a mensagem de recusa a clientes sem o mod usa texto de recurso (fallback), porque esse cliente não tem as traduções.

### Operação
- [x] **R0.8 (P1)** Config única e idêntica nos dois loaders (mesmo ficheiro, formato e chaves), recarregável. Interruptores por sistema (economia, construção, defesa, comércio, rede), por dimensão e por vila. *Feito (parcial):* um só ficheiro, `serverconfig/citymustgrow.json` na pasta do mundo, igual nos dois loaders, escrito com os valores por omissão no primeiro arranque e relido com `/citymustgrow config reload`. Interruptores por sistema (economia, construção, defesa, comércio, rede) e por dimensão (como tarefas do scheduler) e por vila só para a economia; os outros sistemas ainda não respeitam o interruptor por vila. As definições do motor (`SimulationSettings`) ainda não estão no ficheiro.
- [x] **R0.9 (P1)** Remoção do mod (política fechada, ver `docs/decisions/server-client-transition.md` §9): não é segura, como em qualquer mod com conteúdo próprio, e entidades, blocos e itens próprios desaparecem. Documentar no README o que se perde (atores, contratos, blocos próprios) e o que fica válido (baús do armazém, sinos, estado em SavedData migrável). Sem ferramenta de limpeza. *Feito:* secção «Remover o mod de um mundo» no README (o que se perde, o que continua válido e o ficheiro de estado que fica sem uso). Sem ferramenta de limpeza, como decidido*
- [ ] **R0.10 (P2)** Permissões dos comandos separadas: consulta (`villages`, `network`) vs. alteração (`found`, `grow`, `trade`). Autocompletar de vilas e templates.

### Kernel e determinismo
- [x] **R0.11 (P1)** `TickScheduler`: o orçamento do mod recua sozinho quando o servidor não aguenta (`Backoff`: inteiro até os ticks levarem 50% do seu período, desce linearmente até 10% quando levam o período todo, e volta com o servidor; segue o tick rate, por isso o ultratick é medido pelo seu próprio período). Fila justa já era (round-robin retomado, ≥ 1 tarefa por tick). Contador de turnos adiados e orçamento atual em `debug`.
- [ ] **R0.12 (P2)** Profiler com percentis (p50/p95/p99) por sistema, aviso no log quando o orçamento é ultrapassado N vezes seguidas, export CSV.
- [x] **R0.13 (P1)** Determinismo auditável: seed por vila derivada do ID estável (já era). Teste de propriedade (`InsertionOrderTest`) que simula as mesmas vilas guardadas em ordens aleatórias e compara snapshots. Regra ArchUnit: o `core` não cria `HashMap`/`HashSet` nem usa `Collectors.toSet/toMap/groupingBy` de ordem por hash (usa `LinkedHash*`, `Tree*` e `kernel.Ordered`). Limite: a regra não vê a iteração de `Set.of`/`Map.of` (ordem aleatória por execução): ordenar antes de iterar.
- [ ] **R0.14 (P2)** Catch-up: testar e documentar o teto de 60 dias e guardar os "dias não simulados" por vila para diagnóstico.
- [ ] **R0.15 (P2)** Escrita atómica no save. Teste que interrompe o servidor a meio de uma obra ou caravana e verifica a consistência no arranque seguinte.

### CI e compatibilidade
- [ ] **R0.16 (P2)** Matriz de versões 1.21.x no CI. Política para GameTests instáveis (retry limitado e relatório). Pelo menos um teste em servidor dedicado real.
- [ ] **R0.17 (P3)** Lista/tag de entidades a ignorar por compatibilidade. Mixins sem `@Overwrite`, com audit no arranque dos testes.
- [x] **R0.18 (P1)** Resolvido no #27: cada cenário mantém o centro e os villagers longe das bordas, e os que têm o centro na borda correm sozinhos no seu lote (`defense_solo`, `defense_solo_actor`). Grid de posicionamento dos GameTests: `WATCH_RADIUS` da Defesa (48) excede metade da estrutura `defense_area` (48x48), pelo que cada teste "vê" para lá dos seus próprios limites. Confirmado: ao adicionar qualquer teste extra ao projeto (mesmo sem relação com a Defesa), o grid interno do Minecraft reposiciona os vizinhos e dois testes de Defesa não relacionados (`guardsAnswerAVillagersWarning`, `civiliansFleeACreeperWithoutGuardsEngagingIt`) podem colidir com o vizinho e falhar por geometria, não por lógica — reproduzido isolando o novo teste do posto de vigia (PR dos postos de vigia): com ele desativado volta a 29/29 limpo, com ele ativo (30 testes) a colisão aparece. Corrigir aumentando o espaçamento entre instâncias ou reduzindo `WATCH_RADIUS`/aumentando a estrutura de teste; até lá, qualquer novo GameTest do projeto pode acionar este flake.

---

## Fase 1: Economia mínima

### Regras e dados
- [x] **R1.1 (P1)** Regras `when/do` com histerese e cooldown: uma regra não desfaz outra em ciclo (flip-flop de empregos). Ordem de avaliação determinística, profundidade limitada. *Feito:* um modificador de emprego ainda ativo de manhã não é revertido por uma regra no sentido oposto (histerese em `RuleSystem`); cooldown e ordem por prioridade e id já existiam; as regras avaliam uma vez por dia contra as métricas da manhã, logo não se encadeiam (profundidade 1). Testes de dois ciclos opostos.
- [ ] **R1.2 (P2)** `debug rules why <vila>`: regras avaliadas, condições e porque dispararam ou não.
- [x] **R1.3 (P1)** Data packs: validação ao carregar com ficheiro, campo e motivo. `/reload` atómico (se falhar mantém a configuração anterior e avisa). Campo `format` por ficheiro. *Feito (parcial):* cada ficheiro inválido é reportado com caminho, pacote de origem e motivo (o motivo nomeia o campo), e um `format` maior que o suportado (`ContentLoader.FORMAT`) é recusado. O `/reload` já é atómico (`prepare` fora do thread, troca no `apply`); se o carregamento falhar de vez mantém-se a configuração anterior. Sem `format` por ficheiro nos codecs e sem teste com um `ResourceManager` real.

### População e trabalho
- [ ] **R1.4 (P2)** Emprego estável por villager (UUID): mudança com inércia mínima de dias, preferindo quem já tem profissão vanilla compatível.
- [x] **R1.5 (P1)** Escassez com consequência: fome prolongada leva a racionamento, decrescimento (villagers partem) e eventos no registo da vila. Hoje só há limite de crescimento. *Feito (parcial):* `Life` conta dias seguidos em falta de comida; ao fim de 3 a vila raciona (sem nascimentos), e o registo da vila (`Chronicle`, 30 entradas, guardado) regista «racionamento começa», «partiram com fome» e «racionamento acaba». Os villagers já partiam por fome (25 % por falta). O registo ainda não aparece em nenhum comando nem ecrã*
- [ ] **R1.6 (P2)** Dieta com bónus de variedade e alimentos de outros mods via tag.

### Lenhadores
- [x] **R1.7 (P1)** Só árvores naturais fora das zonas dos jogadores: ignorar árvores junto a construções, com blocos não naturais à volta, folhas colocadas (`persistent=true`) ou dentro de claims (evento cancelável). *Feito:* árvores a ≤2 blocos de qualquer coisa construída (tábuas, portas, vedações, camas, baús, tochas, quintas...) ficam intactas, tal como as protegidas por um `ClaimCheck` (`api`: `Claims.register`, tipo `FELL_TREE`). GameTest `trees_near_buildings_and_claims_are_left_alone`.
- [x] **R1.8 (P2)** Sustentabilidade: replantio por espécie (guardar saplings), densidade mínima no raio, nunca desbastar tudo. Árvores gigantes, mangais e cogumelos tratados ou ignorados de forma explícita. *Feito:* `TreeFelling` deixa sempre de pé as 2 árvores mais longe de casa dentro do raio (`KEEP_STANDING`): uma árvore só é oferecida enquanto houver outras 2 para lá dela. `LevelForest` replanta cada árvore com a sua espécie. As de tronco 2x2 (carvalho escuro, carvalho pálido, abeto e selva gigantes) são replantadas com 4 rebentos em quadrado, a única forma de voltarem a crescer. Um tronco 2x2 conta como uma árvore só. Os mangais ficam de fora de propósito: raízes na água e propágulos pendurados nas folhas. Os cogumelos gigantes e os caules do Nether não são árvores aqui (sem folhas, sem terra). Não se guardam rebentos no stock: o replantio não gasta nada.
- [x] **R1.9 (P2)** Robustez de pathing: timeout por alvo, lista negra temporária de alvos inalcançáveis, tratamento de árvore que cai sobre construção. *Feito:* além do timeout de 40 passos por alvo, um trabalhador que fica 20 passos (10 s) no mesmo bloco desiste logo (`GatheringTask.STUCK_STEPS`), também a caminho de casa. Os sítios inalcançáveis (com 3 blocos à volta) são partilhados pelos trabalhadores do mesmo ofício na mesma vila durante 5 minutos (`UnreachablePlaces`): uma tarefa nova já não volta a tentar o que a anterior largou. No Minecraft as árvores não caem; o caso tratado é o da árvore em cima da obra. O construtor limpa o tronco inteiro de uma árvore selvagem no lote (folhas que nenhum jogador pôs), sem deixar troncos pendurados por cima da casa. Uma árvore encostada a uma casa continua a ser cortada só até à madeira dela.

### Agricultores
- [x] **R1.10 (P1)** Só farmland da vila (lotes de quinta e raio do centro). Quintas de jogadores não são colhidas sem consentimento (config), com forma de marcar dentro/fora. *Feito (sem marcador no mundo):* os agricultores só colhem dentro de `FarmZone` (lotes de quinta + 1 bloco, e 20 blocos à volta do centro) e onde os claims permitem (`HARVEST_CROP`). Marcar quintas dentro/fora no mundo e a flag de consentimento ficam para depois. GameTest `farmers_leave_player_farms_and_claims_alone`.
- [x] **R1.11 (P2)** Culturas completas (trigo, cenoura, batata, beterraba) com replantio e conversões próprias, e farmland hidratado. *Feito:* o agricultor colhe qualquer `CropBlock` maduro e replanta-o com uma semente da colheita. As sementes a mais vão para o stock (antes perdiam-se). Depois semeia a terra lavrada vazia dos campos da vila, mas só a hidratada (humidade 7). Usa sementes do stock (`Seeds`): escolhe a cultura de que a vila tem menos (o pão conta como trigo) e nunca semeia a última cenoura ou batata. Também corta a cana-de-açúcar acima do primeiro bloco, que volta a crescer. Conversões: trigo → pão e cana → papel (3 → 3, `Recipe.PAPER`), que alimenta a R2.22.

### Armazém
- [x] **R1.12 (P1)** Reconciliação do espelho à prova de corridas: jogador e vila a mexer no mesmo tick, funis à volta, baú destruído (o stock mantém-se e a vila reconstrói), baú duplo. Teste de propriedade com sequências aleatórias: `Stockpile` ≡ conteúdo físico. *Feito:* testes de propriedade (`StorehouseRaceTest`): só com jogadores a mexer, `Stockpile` + bolsos conserva os bens; com vila, baú destruído e remoções, o baú mostra exatamente o `shown`, nunca acima do stock e sem negativos. Funis e baús duplos dependem do mundo real e não estão cobertos.
- [x] **R1.13 (P2)** Vários armazéns por vila com atribuição por proximidade. Limite de slots, com o excedente a ficar só no abstrato. *Feito (playtest: "os baús estão sempre cheios"), de outra maneira:*
  - O baú vanilla espelhado deu lugar ao **baú da vila** (`citymustgrow:village_chest`), um bloco próprio que abre para o stock todo por páginas de 54 bens, com pesquisa. Um bem ocupa um slot, tenha 3 ou 3000 unidades; o total vem escrito sobre o slot. Tirar e pôr mexe no stock na hora, sem espelho. Isto substitui a reconciliação de R1.12 (`StorehouseRaceTest` saiu: já não há duas cópias para divergir).
  - **Capacidade** (`Storage`): 1024 de cada bem de base, mais 1024 com a câmara e 2048 por armazém. Cheio de um bem, a vila deixa de o aceitar (trabalho, receitas, mercado, contratos, baú). As esmeraldas não têm limite.
  - **Vários armazéns:** a vila constrói outro quando tem dois bens quase cheios, um por cada 8 villagers.
  - O fastgrowth guarda 4 (e não 64) do que não empilha.
  - Protocolo na versão 9.
  - *Não feito:* atribuição por proximidade (o stock é um só) e baús da vila dentro dos armazéns construídos.

### Mineiros
- [x] **R1.14 (P1)** Segurança: nunca expor lava, água ou cavernas novas, nem minar em chunks de fronteira. Política explícita de minérios (ferro e carvão alimentam contratação e custos; ouro e diamante ficam de fora). *Feito (parcial):* a política de minérios é explícita em `LevelUnderground`: pedra, terra, carvão, ferro e cobre escavam-se; ouro, diamante, esmeralda, redstone e lápis ficam onde estão e a mina acaba aí; nunca se escava a menos de 16 blocos de um chunk descarregado (fronteira). Expor lava, água e cavernas já estava coberto por `dangerBeside`. O ferro e o carvão já alimentam o stock; a ligação a contratação e custos depende do R1.17+*

### Equilíbrio
- [x] **R1.15 (P1)** Harness de equilíbrio no `core`: cenários-padrão (sem terra, sem madeira, ilha, deserto) simulados 100–300 dias, com limites aceitáveis de população e stock como testes de regressão. *Feito:* `BalanceScenariosTest` (core) simula terra fértil, sem terra, sem madeira, ilha e deserto de 150 a 300 dias com o pipeline padrão, dentro de limites de população (nunca acima das camas) e de stock (nunca negativo); sem terra tem de entrar em racionamento. «Sem terra» e «sem madeira» tiram o emprego da economia, «deserto» reduz as colheitas; a ilha limita as camas
- [ ] **R1.16 (P2)** `debug economy`: percentagem da produção física vs. abstrata e divergências. Garantia de nunca contar duas vezes.

### Contratos de troca e ofícios (sub-fase da Fase 1)

Princípio: o contrato automatiza **o que o vanilla já vende**. Itens melhores (encantados, de nível alto) vêm
de **pedidos** feitos pessoalmente aos villagers. Os raros entram na vila por **lotes de caravana** e são
transformados pelos **ofícios** ao longo dos dias.
Dependências: mercado e reputação (Fase 4), caravanas abstratas (Fase 5), proteção dos villagers (Fase 3).
Ordem sugerida: ofícios, lotes de caravana, contratos, pedidos.

Quatro travões em cadeia, para o contrato nunca ser uma fonte mágica de itens:
- **Quem faz**: o contrato liga-se a um ofício (armeiro, ferreiro, bibliotecário…). O nível máximo do
  contrato é o nível do melhor villager vivo e empregado desse ofício na vila. Para trocar por ferramentas
  de diamante, a vila precisa de um mestre armeiro de verdade — o mestre sobe pelo método vanilla, e a
  defesa (Fase 3) passa a proteger algo valioso.
- **Com quê**: os itens saem do `Stockpile` da vila. Ferro vem dos mineiros. Diamante não vem de nenhum
  trabalhador: entra por importação (lotes de caravana, Fase 5) ou por encomenda do jogador (entrega de
  matéria-prima ao ofício). Sem stock o contrato pausa, e a escassez sobe o preço pela curva da Fase 4.
- **Quanto**: teto de trocas por dia de jogo (≈ 24/dia no nível 1, equivalente a um villager com 2
  reabastecimentos; sobe até ~3× com o nível). Afina-se com o harness de equilíbrio (R1.15).
- **Quão depressa evolui**: o contrato ganha XP por uso, como um villager, mas só até ao teto do travão 1.
  O diamante exige primeiro volume de trocas nos níveis baixos.

#### Contratos (automação com funis)
- [x] **R1.17 (P1)** Contrato = bloco próprio (`citymustgrow:contract`) com aspeto vanilla (barril com faixa) e block entity com ID único, vila e ofício. O ID fica registado no SavedData e um segundo contrato com o mesmo ID (cópia ou dupe) é recusado. Ecrã próprio com metades reais de entrada e saída (ver R1.25). Ligado ao mercado de uma vila, dentro do raio. *Feito (parcial):* `citymustgrow:contract` é um barril próprio (receita: barril, papel e esmeralda) com block entity e ID único; o registo de IDs vive no SavedData (`citymustgrow_contracts`, do overworld, para todo o servidor) e uma cópia de um contrato que ainda está noutro sítio é recusada e fica inerte; um contrato movido continua o mesmo. Liga-se à vila mais próxima num raio de 64 blocos. O ecrã próprio chegou com a R1.25 e a ligação ao ofício com a R1.23; o modelo é o do barril, sem faixa (falta arte). Primeiro slot é o modelo (o bem), 13 de entrada, 13 de saída; sneak + usar com a mão vazia alterna entre comprar (esmeraldas → bem) e vender (bem → esmeraldas)*
- [x] **R1.18 (P1)** Processamento em lotes por intervalo, nunca por evento de funil: o ritmo é o do contrato (ponto de partida ≈ 24 trocas/dia de jogo no nível 1, a afinar com o R1.15), independente da velocidade dos funis. *Feito:* o contrato troca em lotes, uma troca por intervalo (1000 ticks, ou seja 24 por dia de jogo), com fase própria para os contratos não trocarem todos no mesmo tick, até 8 unidades por troca. Os funis só enchem e esvaziam o contentor, nunca disparam trocas*
- [x] **R1.19 (P1)** Transação atómica: simular a inserção da saída. Se não couber, não consome a entrada. Nunca consumir sem entregar. *Feito:* `ContractExchange` corta o lote ao que a saída aceita e só então liquida no mercado; o resultado é exatamente o que sai da entrada e entra na saída, e cabe lá. Teste de propriedades e GameTest com a saída cheia (nada se consome)*
- [x] **R1.20 (P1)** Só processa com o chunk carregado, como uma farm (sem catch-up offline). O buffer fica no contentor físico; corta uma classe inteira de exploits de produção offline. *Feito:* só troca no tick do bloco, por isso só com o chunk carregado, e nunca recupera trocas de tempos em que esteve descarregado*
- [x] **R1.21 (P1)** Lista branca de pagamento (itens "limpos", ver R4.1). Os bens de saída nunca são aceites como pagamento. Shulkers e containers com conteúdo são recusados. *Feito:* só entram pilhas simples (sem dados: nada de itens com nome ou shulkers com conteúdo) e só o que o modo paga (esmeraldas ao comprar, o bem do modelo ao vender); o que o contrato paga nunca entra como pagamento. Os funis só põem nas entradas e só tiram das saídas (ou de uma entrada que o modo já não aceita)*
- [x] **R1.22 (P1)** Invariantes testadas: contrato → mercado nunca dá lucro (incluindo o ciclo entre vilas), o contrato nunca excede o stock da vila, teto diário por contrato e por jogador/vila, máximo de contratos ativos por jogador e por vila (ex.: 3), limite por chunk (lag). *Feito (parcial):* o encadeamento comprar → vender nunca dá lucro nem passa o stock da vila (teste de propriedades no `core` e GameTest com dois contratos ligados por funil); tetos por dia: 24 trocas por contrato, 72 por dono, 96 por vila; limites de contratos ativos: 3 por dono, 6 por vila, 2 por chunk (o contrato a mais é recusado ao pôr, com o item devolvido). Os tetos diários guardam-se em memória (um reinício dá o dia outra vez) e os limites ainda não são configuráveis; o ciclo entre vilas não tem teste próprio*
- [x] **R1.23 (P2)** Níveis 1–5 por XP de uso, limitados pelo nível do melhor villager vivo e empregado do ofício. Catálogo derivado das ofertas reais dos villagers da vila, só itens como no vanilla (sem melhorias): nível 1 ferramentas de pedra/pão/papel (reputação mínima, villager ≥ nível 1); 2–3 ferro, armas e armaduras simples, livros de nível baixo (XP do contrato, villager ≥ nível 2–3); 4–5 diamante e livros de nível alto (mestre na vila, stock de matéria-prima rara, XP alto). Encantamentos seguem a lógica vanilla, catálogo sorteado por vila e rotativo (por semana de jogo, com seed); Mending fica com slot raro e preço alto. *Feito (parcial):*
  - Níveis 1–5 pelos limiares de XP do villager (10, 70, 150, 250), com 1 XP por troca.
  - O ritmo sobe com o nível: 24 trocas por dia no 1, 72 no 5.
  - O catálogo (`ContractCatalog`) tem os bens que os villagers vanilla do 1.21.11 vendem, cada um com a profissão e o nível em que é oferecido. As ferramentas de diamante pedem o ferramenteiro ou o armeiro no nível 4–5.
  - Para comprar um desses bens, a vila precisa de um villager vivo e empregado da profissão nesse nível. O contrato também tem de já estar nesse nível.
  - O XP nunca passa o nível do melhor artesão da vila.
  - Os bens que nenhum villager vende (ouro, pedra) são simples: nível 1, sem artesão, e o contrato não aprende com eles. Vender à vila nunca pede artesão.
  - *Falta:*
    - livros e itens encantados, com o catálogo rotativo de encantamentos e o Mending: o stock da vila guarda só itens simples, e os encantamentos ficam nas trocas vanilla (R1.39) e nos pedidos (R1.35–R1.37);
    - o catálogo é o das ofertas vanilla, não o das ofertas que os villagers desta vila sortearam;
    - o preçário entregue não tem preço para as ferramentas e as armaduras, por isso o mercado (e o contrato) ainda não as troca; o travão vale já para pão, maçã, redstone, lápis-lazúli, setas, vidro, tesouras e lã.
- [x] **R1.24 (P2)** Arrendamento com renovação em esmeraldas (sumidouro, ver R4.7). Contrato suspenso e recuperável se o contentor for destruído ou movido (pistões, explosões). `debug contracts`. *Feito:*
  - O arrendamento dura 7 dias de jogo e a renda é 2 + 2 × nível esmeraldas (4 a 12). A primeira semana vem paga.
  - A renda sai das esmeraldas dos slots do contrato (primeiro as saídas, depois as entradas) e desaparece: é um sumidouro.
  - Sem renda, o contrato pausa e não deve nada pelos dias parados.
  - O XP e o arrendamento vivem no `ContractBook` com o ID, por isso sobrevivem ao bloco.
  - Partido ou explodido, o contrato fica suspenso (fora dos limites) e o item larga sempre, com o ID. Posto outra vez, onde quer que seja, recupera tudo, se couber nos limites.
  - Uma cópia continua inerte. Ao fim de 28 dias suspenso, o ID esquece-se.
  - Os pistões do vanilla não movem blocos com block entity, por isso «movido» é partir e pôr.
  - `/citymustgrow debug contracts` lista todos os contratos, com o estado, o nível, o XP, os dias de arrendamento e o motivo da pausa.
- [x] **R1.25 (P2)** Ecrã próprio do contrato (cliente), com os sprites vanilla: metades de entrada e saída, nível, usos de hoje, XP, stock em falta e motivo da pausa. O servidor envia o estado por payload versionado (`protocol`) e decide tudo; o ecrã só apresenta. *Feito:*
  - Menu próprio (`ContractMenu`, em `protocol`): o modelo ao meio, 12 entradas à esquerda (só aceitam o pagamento), 12 saídas à direita (não aceitam nada) e o inventário.
  - O ecrã (`ContractScreen`) usa o fundo do baú e os sprites vanilla do slot, da seta de troca (parada quando pausa) e da barra de XP do villager.
  - Mostra o modo, o nível, o motivo da pausa (15 motivos), as trocas de hoje contra o teto, o stock da vila, a renda e os dias que faltam.
  - As dicas explicam o nível (e até onde o artesão o deixa ir), o XP e o arrendamento.
  - O estado vai nos dados sincronizados do menu, o mecanismo vanilla, em vez de um payload à parte. O servidor calcula tudo e o ecrã só desenha.
  - O protocolo passa à versão 8.
- [x] **R1.26 (P1)** GameTests com funis a alimentar e a extrair, remoção do contentor a meio da transação, contratos em cadeia (saída de um como entrada de outro) e cópia do item. *Feito:* `ContractGameTests`: funis a alimentar e a extrair, contratos em cadeia, saída cheia e partir o bloco (larga o conteúdo e liberta o ID), cópia do item (inerte), limite por dono, tetos diários e pagamento limpo. Como cada troca é atómica dentro de um tick, «remover o contentor a meio da transação» fica coberto por partir o bloco com a saída cheia*

#### Lotes especiais de caravana
- [x] **R1.27 (P1)** Depois de a vila desbloquear caravanas, cada viagem pode trazer um lote especial ganho "no caminho", nos dois sentidos (sorteios independentes). O conteúdo vem de tabelas por data pack e a vila de origem não precisa de o ter: é um buff bidirecional (a caravana sai quase vazia de X para Y e pode ganhar o lote em qualquer sentido da viagem). *Feito (parcial):* cada caravana que chega faz dois sorteios independentes, um para o destino e outro para a vila de origem (o lote «regressa» com a caravana); o conteúdo vem de `citymustgrow/windfall/*.json`, com uma tabela modesta por omissão (ferro, esmeraldas, ouro, diamante). Não passa pela vila de origem ter o item. *Falta:* a caravana física a cada sentido (hoje as duas partes saem à chegada) e caravanas desbloqueadas por vila.
- [x] **R1.28 (P1)** Raro mas regular: probabilidade por viagem com proteção contra azar (zero durante um cooldown mínimo, sobe até ficar garantida numa janela). RNG determinístico por rota. Condicionantes: distância, estrada construída, afinidade, segurança da rota. *Feito (parcial):* zero durante `cooldown_days` desde o último prémio (ou a primeira viagem) da perna, depois a hipótese sobe até ser certa aos `guarantee_days`; RNG determinístico por rota, dia e sentido (igual online e offline, e depois de um reinício); a estrada, a afinidade e a distância aumentam a hipótese. *Falta:* a segurança da rota (ainda não há dado).
- [x] **R1.29 (P1)** Orçamento global de raros por rede e por vila (crescimento sublinear com o número de vilas) e teto de stock bruto por vila, para redes grandes não inundarem tudo de itens raros. *Feito:* orçamento semanal por rede (`network_per_week` × √vilas) e por vila (`village_per_week`), teto de stock por bem (`stock_cap`); tudo guardado no `citymustgrow_network` (formato 4).
- [x] **R1.30 (P2)** Absorção: a vila destino compra o lote até ao limite da tesouraria e da procura (os villagers negoceiam o item lá). O sobrante regressa na caravana e soma-se ao lote ganho no regresso — se Y não negociar tudo e X também ganhar um buff no regresso, X fica com o dobro. Sem ping-pong infinito: o preço cai com o stock, há teto de stock e orçamento global. *Feito:* o lote ganho na ida é oferecido pela origem; o destino compra o que quer (até ao stock-alvo do bem) e o que a tesouraria paga, ao preço do mercado (`MarketAbsorption`), e a origem recebe as esmeraldas. O que não é comprado regressa à origem (chave `caravan_lot_returned`), que fica com o dobro se ganhar também o lote da volta. Sem ping-pong: o preço cai com o stock, o stock-alvo é o teto do que o destino compra, há teto de stock e orçamento semanal. Um bem sem preço continua a ser oferta ao destino. *Falta:* o lote não regressa como carga física na caravana (é depositado à chegada).
- [x] **R1.31 (P2)** Arbitragem: com preços brutos baixos em glut numa vila, correr o agente de teste da R4.6 entre as duas vilas e decidir tetos. *Feito:* o agente de teste da R4.6 (`ArbitrageAgentTest`) corre entre uma vila em glut e uma em falta; ver a decisão em R4.6.

#### Ofícios (transformação)
- [x] **R1.32 (P1)** Cadeias de produção por data pack: receita entrada → saída, tempo, ofício e nível exigidos. O bruto fica em stock alguns dias (janela barata para o jogador comprar) antes de os artesãos o consumirem — permite comprar matéria-prima rara mais barata antes de virar item acabado. *Feito:* `Chain` por data pack (`citymustgrow/chain/*.json`: emprego, nível, entradas, saídas, `maturity_days`, lotes por trabalhador); `Crafting` corre depois da produção do dia e antes de comerem. O bruto só é consumido depois de estar `maturity_days` dias seguidos em stock em quantidade para um lote (a espera guarda-se com a vila). O mod não traz cadeias por omissão.
- [x] **R1.33 (P2)** Só produz villager vivo, empregado e do nível exigido. Sem mestre a cadeia pára. Produção física opcional (o villager vai ao posto), com fallback abstrato. *Feito (parcial):* só produz com trabalhadores empregados do emprego e o melhor deles no nível pedido; sem eles a cadeia pára e a espera recomeça. O nível vem dos villagers reais da profissão em redor do centro (empregos do mod contam nível 1). *Falta:* produção física no posto, e um nível «lembrado» para vilas descarregadas (hoje, sem observação, conta nível 1).
- [x] **R1.34 (P2)** Prioridade do consumo: necessidades da vila (guardas, obras) antes de excedentes para o mercado. *Feito (parcial):* o que a vila guarda para a obra que ainda não pode pagar nunca é consumido pelas cadeias. *Falta:* guardar também o custo de um guarda a contratar.

#### Pedidos aos villagers
- [x] **R1.35 (P1)** Ecrã de pedidos próprio (cliente), aberto a partir do ecrã do villager. O jogador entrega materiais reais (ex.: ferro a um ferreiro) e paga uma taxa; o villager devolve o item melhorado (ferramenta/arma encantada, como no vanilla). Fila limitada por villager, entregas guardadas no SavedData e recolhidas no ecrã. Estado e ações por payloads versionados; o servidor valida tudo. *Feito (parcial):* ecrã próprio (`RequestScreen`) com as opções do villager (material, quatro graus com a taxa de cada um, encantamento raro), a fila do jogador e o botão de recolher. Abre-se com sneak + usar com um livro num villager adulto de uma profissão que faça pedidos (sneak + usar sem livro continua o mercado) ou com `/citymustgrow debug requests`. O jogador entrega os materiais do inventário (plain, como no mercado) e a taxa em esmeraldas; a fila é limitada por villager (4) e por jogador em cada villager (2); os pedidos ficam no SavedData (`citymustgrow_requests`, por dimensão) e recolhem-se no ecrã quando passam `work_ticks`. Estado e ações por payloads versionados (`RequestState`, `RequestAction`, `RequestClose`, protocolo 6); o servidor valida tudo. *Falta:* abrir a partir do ecrã de trocas vanilla do villager (precisa de um mixin de cliente; hoje é o gesto do livro), entregar os materiais por slots em vez de tirá-los do inventário, e caducar entregas nunca recolhidas (hoje ocupam um lugar na fila para sempre).
- [x] **R1.36 (P1)** Encantamentos dentro dos intervalos vanilla do nível do villager (`enchant_with_levels`), nunca acima — a base segue o vanilla, mas com margem de ajuste balanceada por mod. Pagar mais move a qualidade dentro do intervalo. Distribuição truncada (sem anomalias), teto semanal por villager e por jogador. *Feito (parcial):* o item é encantado com o `EnchantmentHelper.enchantItem` do vanilla (tag `on_traded_equipment`) com os níveis sorteados; o vanilla usa sempre 5 a 19 níveis nas trocas, qualquer que seja o nível do villager, por isso o mod estreita essa janela por nível de villager (`window_tops`, por omissão 9/12/14/17/19), sempre dentro dos 19 e nunca acima (o data pack não a consegue alargar). Quatro graus: cada um sorteia numa fatia da janela, média de dois sorteios uniformes (truncado por construção, sem acumular nos extremos), determinístico por semente; pagar o grau seguinte sobe a fatia. Teto semanal por villager (8) e por jogador (6), em dias de jogo. *Falta:* os tetos não são configuráveis no jogo (só por data pack) e as médias só estão testadas por amostragem; as sementes do sorteio são registadas no pedido, por isso o resultado do item (que encantamentos saem) só se decide ao recolher.
- [x] **R1.37 (P2)** Mending garantido no último nível (opção de preço alto). Outros encantamentos raros por tabela de data pack. *Feito (parcial):* o Mending vem em primeiro na tabela `rare` e, por omissão, só está ao alcance do nível 5 (o último), com sobretaxa de 24 esmeraldas; quando escolhido é sempre aplicado (testado). Outros raros (Toque de Seda e Fortuna, nível 4, 12 esmeraldas) vêm da mesma tabela por data pack (`citymustgrow/request/*.json`, campo `rare`). *Falta:* a tabela não é rotativa nem sorteada por vila (R1.23) e o preço do Mending ainda não depende da raridade do mercado.
- [x] **R1.38 (P2)** Taxa base derivada dos preços vanilla. Materiais entregues são consumidos (sumidouro). Invariante: o pedido nunca sai mais barato do que a rota vanilla equivalente. *Feito:* a taxa vem da rota vanilla (`vanilla_base` da troca equivalente, lido do `VillagerTrades` do 1.21.11, mais os níveis, no máximo 64) vezes um prémio (≥ 1000‰, por omissão 1100‰), menos o valor dos materiais pelos preços de `citymustgrow/price/vanilla.json`. Materiais e taxa são consumidos, sem ir para a tesouraria da vila (sumidouro). O invariante «taxa + materiais ≥ rota vanilla» tem teste de propriedades no `core` (todos os níveis, graus e níveis sorteados) e um teste sobre os ficheiros entregues com os preços entregues. A rota vanilla compara-se só com o preço de esmeraldas das trocas, não com o preço em XP/lapis de um encantamento na mesa.
- [x] **R1.39 (P3)** Coexistência com as trocas vanilla: os contratos não alteram as ofertas vanilla dos villagers. É a única via para itens acima do que o contrato automatizado oferece. *Feito:* o contrato só lê a profissão e o nível dos villagers, nunca as ofertas. Troca com o stock da vila e não com o villager. O GameTest do pastor compara as ofertas antes e depois de o contrato trocar. Os itens encantados ficam só nas trocas vanilla e nos pedidos.

---

## Fase 2: Construção

### Lotes
- [x] **R2.1 (P1)** Revalidar o lote antes de construir (terreno mudou, jogador construiu, árvore cresceu). Reservas com expiração. Nunca sobre blocos não naturais. *Feito (parcial):* um plot reservado é revalidado antes de construir (`LotPlanner.stillFits`: colunas naturais, secas e planas) e, se o mundo o estragou, é abandonado e a vila planeia de novo; o planeamento só usa chão natural. Os plots ainda não expiram por tempo.
- [x] **R2.2 (P1)** Respeitar o que já existe: bounding boxes de estruturas vanilla (templos, minas, cidade antiga…) e evento cancelável `LotClaimCheck` para claims de terceiros. *Feito:* `LevelTerrain` bloqueia o chão de estruturas vanilla que não são vilas (peça a peça) e de claims (`BUILD_LOT`). GameTest `claimed_ground_is_not_buildable`; as estruturas vanilla não têm GameTest (o mundo de teste não as gera).
- [x] **R2.3 (P2)** Terraformação leve (≤ 2 blocos) com custo em materiais, fundações onde o desnível o exija, atenção a água e lava vizinhas. *Feito:* o planeador já só aceita desníveis de 2 blocos; `Earthworks` mede o que o lote escolhido corta e enche. Os buracos sob a borda do lote levam fundação de pedra (`Placement.Kind.FOUNDATION`, cobblestone), que também segura a água vizinha, e os de dentro levam terra. A pedra da fundação é paga com o resto da obra (`CANNOT_AFFORD` se faltar). Lava passa a ser uma superfície própria (`Surface.LAVA`): nenhum lote a menos de 2 blocos dela, e não conta como chão para entrar no lote.
- [x] **R2.4 (P2)** Caminhos entre lotes construídos de facto. Crescimento orgânico: radial a partir da praça, preferindo lotes junto a ruas existentes. *Feito:* os caminhos de cada edifício até à rua ou à praça já existiam (`LevelFootpaths`). O terreno distingue agora os caminhos (`Surface.WAY`, `dirt_path`); dentro de cada anel à volta da praça, um lote a 2 blocos ou menos de um caminho vale como se movesse menos 6 blocos de terra (`LotPlanner.OFF_STREET`), por isso a vila cresce ao longo das ruas sem trocar o crescimento radial por terreno mau.
- [x] **R2.4b (P1)** Nenhuma casa sem caminho até à vila (playtest 2026-12-17). *Feito:* o planeador só escolhe um lote se o caminho de pé puder ligar a porta a um caminho ou à praça. Para isso, o construtor abate árvores e nivela até 2 blocos (rampa). Ver `refinements-batch.md`, RP.2 (segunda parte).

### Construtor
- [x] **R2.5 (P1)** Obra persistente: progresso bloco a bloco guardado e sobrevive a reinício. Construtor morto ou ausente é reatribuído. Obra abandonada é cancelada com política de reembolso. *Feito:* o progresso passo a passo já é guardado a cada bloco e sobrevive a reinícios; builders extra são atribuídos pela quota do ofício. Obra parada (sem passos durante 2 dias) é abandonada: o lote é libertado e o material por usar é devolvido (`ConstructionService.abandon`, `ConstructionWatch`). Custos por tag voltam como o membro de que a vila tem mais, ou perdem-se se não tiver nenhum.
- [x] **R2.6 (P1)** Materiais insuficientes a meio: pausa com prazo e depois cancelamento. Nunca deixar edifício meio construído para sempre. *Feito por desenho:* o custo é pago por inteiro ao começar (nunca falta material a meio) e uma obra parada é cancelada com reembolso (R2.5).
- [x] **R2.7 (P2)** Ordem realista (fundação, paredes, telhado, interior), ritmo por dificuldade, partículas e som por bloco, andaimes opcionais. *Feito (em parte: sem andaimes):* `BuildOrder` faz fundação e enchimento, depois o corpo camada a camada (o telhado fecha por último) e só então os detalhes (`Placement.Kind.DETAIL`: portas, camas, tochas, lanternas, mobília, estações de trabalho, tudo o que tem block entity ou se pendura), de baixo para cima. O ritmo segue a dureza do bloco: os blocos comuns levam um turno, os duros até quatro (`ConstructionWorld.effort`). Cada bloco posto toca o seu som e solta partículas; cada bloco tirado faz o efeito de partir. Andaimes ficam por fazer.
- [x] **R2.8 (P2)** Estado de blocos correto (rotação/espelho, portas, camas de duas metades, waterlogging). Validação pós-obra: porta, cama, telhado, caminho até à praça. *Feito (sem espelho):* a rotação já vinha do template, e as duas metades de portas e camas são colocações próprias, postas sem atualizar vizinhos. Os blocos que podem ter água só a têm onde já havia uma fonte. No fim da obra, `BuildingInspection` verifica as duas metades da porta e das camas, a camada de cima do telhado e chão para andar à frente da porta. O que falta fica no log e os blocos em falta vão para as reparações (`LevelRepairs.lookNow`). Os templates não são espelhados, por isso não há espelho a corrigir. *Sexto playtest:* o caminho à porta passou a ser verificado quando o caminho é posto (ao acabar a obra dava sempre falso alarme), o telhado é a camada mais alta do corpo, e a terra arável pisada de uma quinta é dano que a reparação lavra e semeia (`docs/refinements-batch.md`, RV.1 e RV.2).
- [x] **R2.9 (P1)** Iluminação e anti-spawn: lotes e ruas com luz mínima verificada, para a vila não gerar mobs lá dentro. *Feito (parcial, já existia):* o vigia marca os pontos escuros fora dos lotes e o construtor acende-os (`LevelLighting`). Falta verificar a luz dentro dos lotes e das ruas depois de construir.
- [x] **R2.10 (P1)** POIs depois de construir: a cama conta como POI e é adotada. `free_homes` só sobe quando a cama está livre e alcançável. *Feito (parcial):* só conta como casa a cama com espaço por cima e um lado livre por onde entrar (`SettlementScanner.usable`); as camas tapadas ou emparedadas deixam de contar para `free_homes`. A adoção da cama por um villager não é verificada. GameTest `a_boxed_in_bed_is_not_a_usable_home`.

### Crescimento
- [x] **R2.11 (P1)** Limite de obras simultâneas por vila e por servidor. Sem obras durante alarme, raid ou noite com ameaça. Reserva de materiais para a defesa. *Feito (parcial):* uma vila não começa obras com alarme ou ameaça conhecida (`NOT_NOW`) nem quando o servidor já tem `limits.max_concurrent_works` obras (por omissão 8); continua uma obra de cada vez por vila. Falta a reserva de materiais para a defesa.
- [x] **R2.12 (P2)** Prioridade por necessidade e custo, com histerese (sem construir e demolir). `debug grow why` com o raciocínio. *Feito:* `GrowthPriorities` ordena por urgência menos 0,05 por unidade de material (no máximo 10, para desempatar sem inverter as prioridades do data pack) e soma 8 ao edifício para que a vila já está a poupar. Assim não salta de ideia de um dia para o outro. Nunca se demole. `/citymustgrow debug grow why` mostra cada tipo: se é preciso, se falta cartógrafo, urgência, custo, pontuação, se o stock chega, o template e a última decisão.
- [x] **R2.13 (P2)** Mais biomas por data pack (jungle, swamp, mesa, cherry), com variedade (processors de blocos aleatórios, cores de cama e lã por vila, estandarte próprio). *Feito:* novas paisagens `BADLANDS` e `CHERRY`; uma paisagem sem templates próprios usa os da paisagem mais próxima (mesa → deserto, as outras → planície). Os estilos vêm de data pack (`citymustgrow/style/*.json`: `landscapes`, `replace`, `random` com pesos, `weathering`); são enviados selva, pântano, mesa e cerejeira. Cada vila tem uma cor fixa para camas, lã, tapetes e estandartes. O template vestido tem id próprio (`…/_look/<estilo>/<cor>`), por isso custo, obra, reparações e saves seguem-no. A câmara municipal pendura o estandarte da vila ao lado da porta.
- [x] **R2.14 (P3)** Variantes por tamanho e por idade da vila, com degradação estética opcional (musgo, ruína). *Feito (em parte: só a degradação):* numa vila cujo estilo tenha `weathering`, uma vez por dia algumas pedras de um edifício ficam com musgo ou rachadas (`Weathering`, `LevelRepairs.weather`). A pedra gasta continua a contar como construída. Variantes por tamanho ou idade e ruína ficam por fazer.
- [x] **R2.15 (P2)** Planeamento incremental: teste de regressão ao orçamento medido hoje (2–8 ms), com alerta no profiler. *Feito (em parte: o planeamento não é repartido por ticks):* teste de regressão `LotPlannerTest.planning_stays_within_its_budget` (30 edifícios em terreno irregular, limite folgado de 40 ms por plano). Cada decisão aparece no profiler como `citymustgrow_growth`, e uma decisão acima de 8 ms fica no log. O conselho já reparte as vilas, uma por verificação. Repartir um só plano por vários ticks fica por fazer, porque as medições não o pedem.
- [x] **R2.16 (P1)** Só overworld por defeito, com tolerância a alturas e biomas inválidos. *Feito:* só o overworld por omissão (`dimensions` no config: nether e end desligados, ligáveis). Nas dimensões desligadas não se detetam nem simulam vilas. Os biomas desconhecidos já caem em planície.

### Sistema de colonos (adição à Fase 2)

Princípio: a colonização é uma máquina de estados **abstrata e determinística**, em lockstep com a rede (online ≡ catch-up offline). O mundo físico só é tocado com chunks carregados. Nenhuma varredura custosa: usa o grafo de vizinhança já calculado e amostragem de terreno sem gerar chunks.
Dependências: população e stock (Fase 1), `LotPlanner` e construtor (Fase 2), caravanas abstratas, afinidade e estradas (Fase 5).
Ordem sugerida: linhagem e estado, cartógrafo, pesquisa de sítios, caravana de colonos, fundação, rota.

#### Elegibilidade e linhagem
- [x] **R2.17 (P1)** Linhagem: cada vila guarda `lineageId`, `geração` (A=0, B=1, C=2…) e `parentId`. Vilas naturais ou vanilla não têm linhagem. Estado em `citymustgrow_network` (SavedData), versionado (R0.1). *Feito:* `Lineage` (raiz, geração A=0, B=1…, pai) em `ColonyBook`, guardado no `citymustgrow_network` (formato 3, campo opcional `colonies`, lido entrada a entrada). Uma vila só ganha linhagem se for isolada; vilas naturais ficam sem ela. Quem a atribui às colónias (`adopt`) é a fundação, ainda por fazer (R2.31).
- [x] **R2.18 (P1)** Isolamento sem varreduras: a vila-raiz é isolada se o grafo de vizinhança (Fase 5) não tiver nenhuma vila de outra linhagem dentro do raio configurável. Aldeias vanilla nunca visitadas (que o mod não conhece): calcular posições potenciais pela matemática do `StructurePlacement` das aldeias, sem gerar chunks e sem `locate`. A validar num spike antes de depender disto. *Feito (parcial):* a raiz é isolada se nenhuma vila de outra linhagem ou sem linhagem estiver no raio `isolation_radius`, sem varreduras de chunks. As aldeias vanilla por visitar vêm da porta `SiteProbe.vanillaVillagesWithin`, que no mundo usa `StructurePlacement.isStructureChunk` do conjunto das aldeias (sem gerar chunks nem `locate`, com cache). *Falta:* o spike que confirma que coincide com onde o jogo gera as aldeias; só está testado que não carrega chunks e é estável.
- [x] **R2.19 (P1)** Paragem por contacto: se aparece no grafo uma vila de outra linhagem (ou natural), a linhagem fica `contactada` e deixa de expandir. Processos em curso: a caravana em trânsito chega e funda, mas não se iniciam novos. *Feito:* uma linha que encontra uma vila de outra linhagem (ou natural, ou uma aldeia vanilla potencial) fica `contactada` para sempre, deixa de iniciar pesquisas e cancela a que estava a meio, com registo `colony_contact`. *Falta:* a caravana de colonos em trânsito, que ainda não existe (R2.28/R2.29).
- [x] **R2.20 (P1)** Limites: as gerações A e B têm regras base. A partir da terceira (C) os requisitos crescem por geração (população, pontuação mínima do sítio, nível do cartógrafo, reserva de stock, cooldown), com a geração de arranque da rampa configurável (`ramp_start_generation`, default 2 = C). Teto duro por linhagem (orçamento de vilas, default 8) e por região do mundo. Máximo de colónias filhas por vila (default 2). *Feito:* gerações A e B com as regras base; da `ramp_start_generation` (por omissão 2 = C) cada geração soma um passo a população, pontuação mínima, nível do cartógrafo (máx. 5), reserva de comida e cooldown. Tetos por linhagem (`lineage_budget`, 8), por região (`region_budget` por quadrado de `regionSize` blocos) e filhas por vila (`max_children`, 2), no config do servidor (`colonization`). *Falta:* a «reserva de stock» é só de comida (o kit chega com R2.28), e os valores base/passo ainda não são configuráveis.

#### Cartógrafo
- [x] **R2.21 (P1)** Todas as vilas procuram ter um cartógrafo (profissão vanilla, mesa de cartografia, template vanilla da casa do cartógrafo) que gere o planeamento das obras. Sem cartógrafo a vila faz só expansões básicas (casas, quintas). Obras complexas (muros elaborados, expansões da praça, torres e postos de vigia, obras em paralelo) exigem cartógrafo: cada tipo de edifício por data pack ganha o campo `requires_cartographer_level` (default 0, para os tipos já existentes continuarem iguais). Flag de config para o modo legado, para não quebrar vilas já existentes. *Feito (parcial):* o campo `requires_cartographer_level` (0–5, defeito 0) nos edifícios por data pack: a vila não começa a obra sem um cartógrafo vivo desse nível (`LevelCartographers`); a flag `cartography.required` do config desliga a regra (modo legado). Os edifícios que o mod traz continuam a pedir 0, por isso nada muda por omissão. *Falta:* a vila procurar ativamente ter um cartógrafo (hoje só lhe dá trabalho se já o tiver) e marcar as obras complexas do mod (muros, torres, obras em paralelo).
- [x] **R2.22 (P1)** Vilas isoladas dão prioridade ao cartógrafo e a subi-lo ao nível 2 (obrigatório para explorar). A subida usa a mecânica vanilla (XP e nível do villager), alimentada por trabalho abstrato diário que consome papel do stock. O papel vem de cana-de-açúcar colhida pelos agricultores (extensão da R1.11, cana → papel como trigo → pão). O nível abre as ofertas vanilla desse nível. *Feito:* `CartographerTraining` dá uma lição por dia a cada vila cujo cartógrafo esteja abaixo do nível 2. A lição gasta 4 papéis do stock e vale 5 de XP, dados como numa troca vanilla (`notifyTrade`, sem orbe de XP para ninguém). O villager sobe de nível pouco depois, pela via vanilla, com as ofertas novas: são 2 dias de lições. *Simplificado:* vale para todas as vilas e não só para as isoladas, porque o nível 2 é preciso para explorar de qualquer forma. A "prioridade" é a lição diária, já que a câmara traz a mesa de cartografia (RP.7).
- [x] **R2.23 (P2)** Cartógrafo morto ou ausente: o processo de colonização suspende (não cancela) até haver um de nível suficiente. *Feito:* sem cartógrafo vivo do nível exigido pela geração, a pesquisa e a proposta ficam em pausa (não são canceladas) e retomam do mesmo ponto quando há um.

#### Pesquisa de sítios
- [x] **R2.24 (P1)** Gatilho: população acima do limiar de excedente (mantendo o mínimo da origem depois de enviar colonos), stock mínimo (comida e kit), cartógrafo nível 2 e nenhum processo ativo. *Feito:* `Eligibility` devolve o primeiro motivo que impede a pesquisa (desligado, sem linhagem, contactada, processo ativo, tetos, cooldown, população mantendo o mínimo da origem depois dos colonos, comida, cartógrafo). O nível do cartógrafo vem de `LevelCartographers` (villager vanilla com a profissão a ≤ 64 blocos do centro, só com o chunk carregado). *Falta:* o stock do kit. O cartógrafo sobe ao nível 2 com papel do stock (R2.22). A colonização vem desligada por omissão (`colonization.enabled`) porque ainda não há quem funde a colónia.
- [x] **R2.25 (P1)** Amostragem sem carregar chunks: anel ou espiral de candidatos (espaçamento configurável), RNG determinístico por vila, altura e bioma obtidos do gerador (ruído), 5×5 amostras por candidato para medir planura. Incremental, com orçamento por tick, retomável após reinício. Porta `SiteProbe` no `core` (fake nos testes). *Feito:* `SiteSearch` com candidatos em anéis (espaçamento, distância mínima e máxima ≤ raio de vizinhança), jitter de um RNG semeado por mundo, vila e índice (o candidato n é sempre o mesmo, por isso a pesquisa retoma após reinício a partir de `next`), 5×5 amostras por candidato, orçamento de 2 candidatos por turno do agendador. Porta `SiteProbe` no `core` com fake nos testes e `LevelSiteProbe` no mundo (altura e bioma do gerador, sem carregar chunks; testado em GameTest).
- [x] **R2.26 (P1)** Regras do sítio por data pack: bioma permitido (tag), sem oceano, rio ou pico, declive máximo, planura mínima, água, madeira e pedra a ≤ R blocos, solo cultivável, distância mínima a vilas conhecidas ou potenciais e máxima ≤ raio de vizinhança (para a rede ligar), sem estruturas vanilla, só overworld, rota sem oceano ou ravina (pontes ainda pendentes). Pontuação ponderada com limiar mínimo por geração. *Feito (parcial):* regras duras (paisagem permitida, sem oceano/rio/pico, declive máximo, planura mínima, água/madeira/pedra/solo a ≤ 48 blocos, distância mínima a vilas conhecidas ou potenciais, sem estruturas vanilla, rota sem oceano, rio ou ravina), pontuação (planura e distância ideal) com limiar mínimo por geração. *Falta:* regras por data pack (hoje `SiteRules.DEFAULT` e landscapes em vez de tag de biomas); madeira, pedra e solo são julgados só pelo bioma até a materialização verificar o terreno real (R2.32); a ravina deteta-se por degraus de altura.
- [ ] **R2.27 (P2)** Memória de falhas: sítios rejeitados ficam em lista negra por vila com TTL. Backoff exponencial entre pesquisas falhadas e limite de pesquisas por dia.

#### Caravana de colonos
- [x] **R2.28 (P1)** Composição por data pack: N villagers básicos, 1–2 guardas, lhamas de carga e kit inicial (comida para X dias, madeira, pedra, ferramentas). Custos reais debitados da origem (população e stock), que nunca desce abaixo do mínimo. *Feito (parcial):* `Composition` (guardas, lhamas, dias de comida, materiais) e `settlers` no config (`colonization`). Ao partir, a origem paga de verdade: as pessoas saem da população (nunca abaixo de `originMinimum`) e a comida (a mais nutritiva primeiro) e os materiais saem do stock para o kit da `Expedition`. Os guardas contam como população; as lhamas ainda são só um número (a versão física é R5.10). *Falta:* composição por data pack (hoje no config do servidor) e ferramentas no kit.
- [x] **R2.29 (P2)** Viagem abstrata reaproveitando as caravanas da Fase 5 (tempo ⌈distância/256⌉, risco pela segurança da rota). Perda total ou parcial registada. Versão física quando os dois extremos estão carregados (liga à R5.10). *Feito (parcial):* a expedição viaja ⌈distância/`blocksPerDay`⌉ dias (as definições da rede) e à chegada pode haver desastre (`loss_permille`, por omissão 5%): um terço das vezes perdem-se todos, senão metade das pessoas e do kit; a perda fica no registo e o sítio na lista de rejeitados. O destino de cada viagem é fixo (RNG por mundo, origem e dia de partida), pelo que é igual online e depois de um reinício. *Falta:* risco pela segurança da rota (hoje fixo) e a versão física.
- [x] **R2.30 (P1)** Colonos nunca vêm de villagers do jogador: só desempregados sem nome, sem trela, sem veículo e sem profissão, preferindo a população abstrata. Remoção física só com o chunk carregado. *Feito (parcial):* os colonos saem da população abstrata da origem, nunca de villagers do jogador. *Falta:* a remoção física de villagers (desempregados, sem nome, sem trela) quando o chunk está carregado.

#### Fundação
- [x] **R2.31 (P1)** Fundação lazy: à chegada a vila é criada como dados (estado "fundada abstrata"), com linhagem, geração, população e stock. Materializa-se (sino, casas iniciais e armazém por templates, pelo construtor) quando os chunks carregam, em vários ticks e com orçamento. Sem forceload: a colónia espera até haver chunks carregados. *Feito (parcial):* à chegada nasce a vila como dados (`ColonyService`), com linhagem (geração seguinte), nome, população e kit, e fica em `settled` à espera. `ColonyMaterializer` só a constrói com os chunks à volta carregados (nada é forçado a carregar): põe o sino no chão e o resto fica para o planeamento e as obras normais da vila. *Falta:* casas iniciais e armazém por templates do construtor, e a sequência em vários ticks (hoje só o sino).
- [x] **R2.32 (P1)** Validação com terreno real na materialização: se o `LotPlanner` não achar lotes suficientes (mínimo K), desloca o centro dentro de um raio. Se falhar, a colónia falha: os colonos regressam à origem depois de um prazo, parte do kit perde-se e o sítio vai para a lista negra. *Feito:* com o terreno real o `LotPlanner` tem de achar `min_lots` casas; se não, o centro desloca-se até `shiftRadius` (um sítio por turno). Se nada serve, passados `return_after_days` a colónia falha: as pessoas voltam à origem, perde-se metade do kit e o sítio fica em lista negra (`rejected`, 16 por origem, sem TTL).
- [x] **R2.33 (P1)** Respeito pelos jogadores: evento cancelável `LotClaimCheck`, deteção de blocos não naturais no sítio, e fundação adiada se houver construção de jogador perto (R2.1, R2.2). *Feito (parcial):* o `LevelTerrain` já bloqueia blocos não naturais, claims e estruturas vanilla, por isso o chão em uso nunca serve e a fundação espera (e falha ao fim do prazo). *Falta:* o evento cancelável `LotClaimCheck` próprio da fundação.
- [ ] **R2.34 (P2)** Nome procedural e estandarte próprios, e sequência de fundação visível para quem estiver perto (partículas e sons).

#### Rota e apoio inicial
- [x] **R2.35 (P1)** Ao fundar, criar a rota origem ↔ colónia: afinidade inicial ≥ limiar de estradas (3) e estrada planeada automaticamente (Fase 5). Acordo de apoio inicial: a origem envia comida com prioridade durante N dias. *Feito (parcial):* quando a colónia é construída, a afinidade com a mãe sobe ao limiar de estradas (`roadAffinity`), e a estrada é planeada pelo planeamento normal da Fase 5; a mãe alimenta a colónia `support_days` dias (por omissão 5) com a melhor comida que lhe sobra, nunca deixando a própria vila com fome. *Falta:* o acordo não é uma rota de comércio com prioridade nas caravanas (é uma transferência diária direta) e não se guarda a que dia foi alimentada, por isso depois de um reinício um dia pode ser alimentado duas vezes.
- [ ] **R2.36 (P2)** A colónia usa o estilo de templates do bioma local e herda a linhagem. Fica independente, mas mantém afinidade com a mãe.

#### Estado, testes e controlo
- [x] **R2.37 (P1)** Máquina de estados persistente: ociosa, a preparar, a procurar, pronta, em trânsito, fundada (abstrata), materializada ou falhada. Comandos `debug colonize state|why|sites|force`. *Feito (parcial):* `ColonyService.phase` devolve ociosa, a preparar, a procurar, pronta, em trânsito, fundada (abstrata), materializada ou falhada, derivada do estado guardado; comandos `debug colonize state|why|sites|force`. *Falta:* a fase «falhada» é deduzida (descanso depois de sítios rejeitados, sem filhas), não guardada.
- [x] **R2.38 (P1)** Testes no `core`: pontuação de sítios com terreno falso, máquina de estados e regras de linhagem (propriedades: nunca excede o teto, o contacto para a expansão, a geração está correta), determinismo e online ≡ offline em lockstep com a rede. GameTests: materialização em terreno bom e mau, chegada da caravana, claim a cancelar. *Feito (parcial):* testes de `core` cobrem a pontuação de sítios com terreno falso, as fases, as regras de linhagem, a retoma depois de reinício e a viagem; os GameTests cobrem a materialização, a chegada da caravana e a pesquisa. *Falta:* testes de propriedade (teto, contacto, geração) e a equivalência online ≡ offline em lockstep com a rede, e o GameTest do claim a cancelar.
- [x] **R2.39 (P1)** Controlo de ritmo: `colonization.enabled` por dimensão, máximo de colónias por mundo, distância mínima ao spawn, no máximo 1 fundação por linhagem a cada N dias de jogo, orçamento no profiler. *Feito (parcial):* `COLONIZATION` entre os interruptores por sistema, dimensão e vila; `colonization.max_colonies` (32), `min_spawn_distance` (128, os sítios perto do spawn não são propostos), `founding_cooldown_days` (3, entre duas fundações da mesma linhagem) e `support_days` no config; o trabalho da colonização já corre no agendador com o seu orçamento por passo. *Falta:* a distância ao spawn só filtra a pesquisa (não a fundação vinda de saves antigos) e o tempo da colonização ainda não tem linha própria no profiler.

---

## Fase 3: Defesa

### Alerta
- [x] **R3.1 (P1)** Filtro de ameaças: ignorar mobs presos (mob farms, jaulas), atrás de vidro, passivos ou neutros e os que não alcançam a vila. Linha de visão e raio configuráveis, ameaças com TTL. *Feito (parcial):* hostis sem linha de saída (selados em células de vidro ou blocos, presos por trela ou montados) deixam de contar (`ThreatFilter`); o TTL das ameaças já existia (`threat_memory_ticks`). Falta o filtro por mobs passivos/neutros que não chegam à vila (caminho) e linha de visão configurável.
- [x] **R3.2 (P1)** Alarme sem oscilação: entrada e saída com histerese, cooldown dos gritos, propagação com número máximo de saltos. *Feito (sem cooldown de gritos próprio):* o aviso passa no máximo `max_relay_hops` vezes; a histerese vem do alarme com duração (`alarm_ticks`) e da retenção do refúgio (R3.10). Limites no data pack (`limits`).
- [ ] **R3.3 (P2)** Mobs de outros mods via tags `#citymustgrow:threats` e `#citymustgrow:ignored`.

### Guardas
- [x] **R3.4 (P1)** Leash: o guarda não persegue além de um raio máximo do centro e regressa. Nunca abandona os civis. *Feito:* ameaças além de `leash_radius` (96) não são perseguidas e o guarda que já saiu é chamado de volta ao ponto de reunião; configurável em `limits`.
- [x] **R3.5 (P2)** Manutenção: a vila repara golems danificados com ferro do stock. Recontratação prioritária após baixas. Limite de guardas por população. *Feito:* fora de perigo, um golem guarda ferido recupera 25 de vida por cada lingote de ferro do stock, um golem a cada 5 segundos. Um guarda que morre conta como baixa (`lost`, `unreplaced` em `DefenseSavedData`) e é substituído logo, sem esperar pelo dia entre contratações. O limite por população já existia (`villagers_per_guard`, `max_guards`). Os guardas atores são tratados pelo clérigo, não com ferro.
- [x] **R3.6 (P2)** Vínculo persistente à vila (UUID) que sobrevive a reinício e descarga. Golems órfãos são reatribuídos. *Feito:* o guarda que não aparece (chunk descarregado, reinício) fica no rol durante um dia (`AWAY_TICKS`); só sai do rol ao fim desse dia ou quando é visto a morrer. Um guarda ator que já serviu uma vila e não está em nenhum rol volta à sua vila, se ela existir; se não, fica com a vila onde está. Os golems vanilla não guardam a vila, por isso não são reatribuídos.
- [x] **R3.7 (P1)** Jogadores: guardas não atacam jogadores acima de um limiar de reputação, de forma coerente com o comportamento vanilla (hostil a quem matou villagers). *Feito em parte:* os guardas contratados (atores) nunca retaliam contra jogadores; os golems vanilla mantêm o comportamento vanilla. O limiar de reputação não existe: a única consequência para um jogador é a perda de reputação de mercado.

### Esquadrões e Utility AI
- [ ] **R3.8 (P2)** Formação em estrangulamentos (portões, ruas estreitas) a partir do plano de lotes. Líder estável, reagrupamento quando alguém cai.
- [ ] **R3.9 (P2)** Retirada tática com vida baixa até ao ponto de reunião para reparação. Alvos prioritários.
- [x] **R3.10 (P1)** Utility AI estável: compromisso mínimo de ticks por ação (sem thrash), curvas testadas por cenários determinísticos (replay), `debug ai why <golem>`. *Feito:* `GuardCommitment` mantém o trabalho real de cada guarda (intercetar, escoltar, guardar) durante 40 ticks, a não ser que deixe de existir; `debug ai why <guarda>` explica a ordem. Testes de repetição determinísticos. As curvas ainda não têm cenários de replay próprios.

### Raid e pós-ataque
- [x] **R3.11 (P2)** Raid por ondas: reagrupar entre ondas, contar baixas, recuperação pós-raid (reposição de guardas, pausa breve no crescimento). *Feito em parte:* entre ondas, sem nada para combater, os guardas reagrupam no ponto de reunião (os arqueiros ficam nos postos). No fim, a vila conta os guardas perdidos, avisa os jogadores próximos (resistiu ou caiu) e descansa um quarto de dia (`RECOVERY_TICKS`, sem obras novas). Os guardas perdidos são repostos primeiro (R3.5). Os villagers mortos ainda não são contados (não há evento de morte para villagers vanilla), e o comportamento ainda não foi testado com um raid verdadeiro num GameTest.
- [x] **R3.12 (P1)** Reparação de danos: registar blocos destruídos nos edifícios da vila (creepers, ravagers) e reconstruir a partir do template, com custo do stock. Reaproveita o construtor da Fase 2. *Feito:* cada obra acabada fica registada com template e rotação (`WorksSavedData`). 10 segundos depois de um ataque, `LevelRepairs` compara cada edifício com o template e, para o mais danificado, paga só os blocos em falta. O construtor faz então uma obra de reparação (`Construction.repair`): só põe o que falta e o edifício continua a contar como construído. Repete até não faltar nada; se não houver dinheiro, tenta de minuto a minuto. Um bloco que o jogador trocou por outro não é mexido. As casas geradas pelo mundo não têm template registado e não são reparadas.
- [x] **R3.13 (P2)** Jogadores que ajudam na defesa ganham reputação (liga à Fase 4). Aviso por actionbar aos jogadores próximos quando a vila é atacada. *Feito:* um jogador que mata um hostil vigiado pela vila ganha 1 ponto de reputação de mercado (`DEFENSE_POINTS`, conta a partir do dia seguinte, como no comércio) e recebe um agradecimento. Os jogadores a 48 blocos recebem "a vila está a ser atacada!" na actionbar, no máximo uma vez por minuto.

### Pendentes, detalhados
- [ ] **R3.14 (P2)** Posto de vigia como tipo de edifício por data pack, no ponto alto do plano (feito como lote `citymustgrow:watchtower`, raio próprio). Pode usar blocos próprios na paleta. Vigia como ator com persona de vigia.
- [ ] **R3.15 (P3)** Abrigo: escolher a casa mais robusta e próxima, com fallback para o sino.

### Desempenho
- [x] **R3.16 (P1)** Orçamento: máximo de entidades a reagir por tick, visão escalonada (sem raycasts de todos em todos os ticks), pathfinding de alarme limitado. *Feito em parte:* no máximo `max_hostiles` hostis reagem por passo (a leitura do mundo já limitava os vigiados); visão escalonada e limite de pathfinding do alarme por fazer.

### Clérigos (adição à Fase 3)
- [x] **R3.17 (P1)** Papel Clérigo na Utility AI com a ordem Heal: cura villagers e golems feridos da vila com efeitos vanilla (regeneração ou cura instantânea) e partículas. Alcance e cooldown configuráveis. *Feito:* persona `cleric` (não combatente), `Healing` no core e `ClericWard` no adaptador; Cura Instantânea II e corações; alcance e cooldown em `healing` no data pack.
- [x] **R3.18 (P1)** Custo em stock por data pack (ex.: ingredientes de poção). Sem material o clérigo não cura e a vila regista a falta como necessidade visível. *Feito em parte:* custo em `healing.cost` (pergaminho de melão cintilante por omissão); sem material não cura e a falta fica no diário da vila (`cleric_lacks_*`), que ainda não aparece em nenhum ecrã.
- [x] **R3.19 (P1)** Segurança: só cura quando a ameaça junto ao ferido é baixa (mapa de ameaças), com prioridade por gravidade e por papel. Nunca deixa o ponto de reunião durante o alarme e fica protegido pelos guardas. *Feito em parte:* só cura com `safe_radius` livre de ameaças, pior ferido primeiro (guardas antes de villagers), nunca sai do ponto de reunião sob alarme; a proteção pelos guardas é a da reserva já existente, sem ordem própria.
- [x] **R3.20 (P2)** Fora do âmbito, por decisão: curar zombie villagers (mexe no gossip e nos halls dos jogadores). Curar jogadores com boa reputação fica como opção de config, desligada por defeito. *Feito:* decisão aplicada: só villagers e guardas da vila são curados; curar jogadores não existe (nem como opção).
- [x] **R3.21 (P2)** Clérigo morto ou ausente: a vila fica sem cura (modo básico) e o desempregado assume o posto livre. `debug` mostra a cobertura (clérigos vs. população). *Feito em parte:* sem clérigo a vila não cura (`debug care`: modo básico, com feridos e população); um clérigo perdido é substituído de graça ao fim de um dia, não por um desempregado.
- [x] **R3.22 (P2)** Testes: cenário determinístico de raid com baixas e cura, GameTest com cura durante alarme, propriedade de que o stock nunca fica negativo. *Feito:* `HealingTest` (decisão, alarme, material, propriedade do stock nunca negativo) e 2 GameTests (cura sob alarme, sem ingredientes); não há cenário de raid completo com baixas.

### Guardas villager e super infantaria (adição à Fase 3)
- [x] **R3.23 (P1)** Decisão de plataforma (revista com a transição para cliente): guardas comuns são **atores** (`citymustgrow:actor`, entidade própria com modelo derivado do villager/illager), os iron golems passam a super infantaria (elite, poucos e caros) e as caravanas usam o Wandering Trader (ver R5.14). Nenhum disfarce.
- [x] **R3.24 (P1)** Spike (pré-requisito) do ator próprio, na versão alvo: (a) tipo de entidade registado nos dois loaders, (b) modelo derivado do vanilla com armadura e itens nas mãos visíveis, (c) animação de golpe, (d) goals próprios leves em vez do `Brain`, (e) persona por data pack, (f) custo de tick com 100 atores. Feito: ver `docs/decisions/server-client-transition.md` §12.
- [x] **R3.25 (P1)** Exclusões por tipo de entidade (feito pelo tipo: a defesa conta civis por `Villager`, a deteção e o trabalho físico também; R1.23 terá de filtrar da mesma forma): o ator não é `Villager`, por isso não conta como população, não reclama camas nem postos, não procria, não negoceia e não conta como mestre de ofício (R1.23), sem hooks. Os trabalhadores continuam villagers.
- [x] **R3.26 (P1)** Identidade visual vanilla pela persona: arquétipo (arqueiro, soldado, pesado) e patente por equipamento, escala, cor e insígnia no item de cabeça; nome visível "Guarda de <vila>". Sem profissão nem distintivo de nível vanilla. *Feito em parte:* arquétipos por persona (soldado, arqueiro `archer`, pesado `heavy_guard`, em rotação), patente pelo equipamento e escala, insígnia que tinge o capacete de couro (`insignia`), nome "<persona> de <vila>"; sem distintivo vanilla. Falta uma patente que suba com o tempo de serviço. *Revisto pela Fase 11:* as tropas sobem de nível pela experiência (árvores de tropas).
- [x] **R3.27 (P1)** Equipamento real do stock: espada, arco, escudo e armadura vêm do `Stockpile` (ofícios, R1.32). Arma e escudo nas mãos e armadura nos slots, todos visíveis e com proteção real. Drops suprimidos. Desgaste opcional que consome stock. *Feito em parte:* ao contratar, cada peça do kit que o stock tenha sai dele; a que falta vem paga pela contratação; drops a 0; armadura nos slots com proteção vanilla. Sem desgaste.
- [x] **R3.28 (P1)** Combate com atributos vanilla: o ator tem `attack_damage` e usa o golpe normal de mob (dano e encantamentos do item, knockback, animação de golpe do modelo). Sem partículas a camuflar.
- [x] **R3.29 (P2)** À distância: seta vanilla lançada com o arco do ator (força e encantamentos do item), pickup desativado, munição do stock ou configurável, com a pose de arco do modelo. *Feito em parte:* `ActorBowGoal` e `performRangedAttack`: seta vanilla com o arco do ator, apanha desativada, estado de uso do arco (pose). A munição é infinita, ainda não sai do stock.
- [x] **R3.30 (P2)** Escudo real na mão secundária, com redução de dano frontal vanilla. *Feito:* escudo na mão secundária levantado (bloqueio vanilla, só frontal) com o alvo entre 2,5 e 8 blocos e baixado para golpear.
- [x] **R3.31 (P1)** Goals de guarda (feito: as ordens da Utility AI — intercetar, escoltar, reunir, guardar o ponto, patrulhar — aplicam-se a atores e golems; sob ordem o ator não passeia sozinho; GameTest `a_hired_actor_guard_answers_a_villagers_warning`): atividades próprias (patrulha, escolta, formação, alarme) comandadas pelas ordens da Utility AI, num conjunto de goals leve (sem `Brain`, sem pânico, sono, reprodução, emprego nem trocas). Testes de cenário.
- [x] **R3.32 (P2)** Trabalhadores com a ferramenta visível na mão (machado, enxada, picareta), extensão barata da Fase 1. *Feito:* lenhadores, agricultores e mineiros levam machado, enxada e picareta de pedra na mão enquanto trabalham e guardam-nos ao parar (nunca caem).
- [ ] **R3.33 (P2)** Golem como super infantaria: poucos, caros, ligados ao nível da vila, com atributos por nível e limite por população. A Utility AI diferencia a linha comum (atores) da elite (golems).

Hipóteses do modo só servidor (revistas na transição para cliente):
- [x] **H3.1** ~~Partículas como animação de ataque~~. Deixou de ser necessária: o modelo do ator tem animação de golpe real.
- [x] **H3.2** ~~Escudo flutuante em `ItemDisplay`~~. Deixou de ser necessária: o escudo renderiza na mão secundária do ator.
- [x] **H3.3** Ator "coringa": passa a ser o tipo de entidade `citymustgrow:actor`, com persona por data pack. Reutilizável para guardas, construtores, colonos, escoltas e emissários.
- [x] **H3.4** Goals próprios leves no ator em vez do `Brain` do villager (sem mixins). Custo medido no spike R3.24.

---

## Fase 4: Comércio com o jogador

### Segurança do mercado
- [x] **R4.1 (P1)** Itens com componentes: política explícita (aceitar só itens "limpos", itens danificados pagos proporcionalmente, recusar containers com conteúdo, tabela para encantados e nomeados). Testes de propriedade. *Feito (política):* só stacks sem componentes (`PlayerPurse.isPlain`) são vendidos ou pagos; danificados, nomeados, encantados e containers com conteúdo ficam com o jogador, sem pagamento proporcional nem tabela (decisão: recusar é a política mais simples e à prova de exploits). GameTest `only_plain_items_are_traded`.
- [x] **R4.2 (P1)** Concorrência: dois jogadores no mesmo mercado, validação atómica no momento do clique. Fechar a UI se a vila desaparece, o jogador morre ou se afasta. Limite de cliques por segundo. *Feito:* as ordens são validadas no momento do clique contra o stock e a tesouraria (a UI fecha se a vila some, o jogador morre ou se afasta, já existia); novo `OrderLimiter` (10 ordens por segundo e jogador, `RATE_LIMITED`); testes de propriedade com dois comerciantes e de conservação de bens e esmeraldas.
- [x] **R4.3 (P1)** Fracionários: o resto em micro-esmeraldas fica guardado por jogador e vila, sem perder valor nem dar lucro por arredondamento. *Feito (sem resto guardado):* os valores saem de uma função cumulativa em micro-esmeraldas, vendas arredondam para baixo e compras para cima, logo partir ordens nunca rende mais nem se dá lucro a revender (testes). Guardar o resto por jogador deixou de ser necessário: o arredondamento favorece sempre a vila.
- [x] **R4.4 (P1)** Auditoria: registo de transações em ficheiro com rotação (jogador, vila, item, quantidade, preço) e `debug trades` com filtros, só para operadores. (feito: `debug audit [jogador] [item]`, ficheiro `citymustgrow/trades.log` com rotação por tamanho; sem ecrã nem filtro por vila no comando)
- [x] **R4.5 (P2)** Inventário cheio: recusar a compra sem largar itens no chão, com mensagem clara. (feito: compra e venda recusadas com `INVENTORY_FULL`; uma venda parcial pode ainda largar o excedente de esmeraldas)

### Economia
- [x] **R4.6 (P1)** Arbitragem entre vilas: teste com agente que compra numa e vende noutra, e decisão sobre o lucro aceitável (tetos diários ou spread). *Feito (só teste e decisão, sem código novo no jogo):* o agente compra uma unidade de cada vez na vila barata e vende na cara enquanto lucra. Resultados: voltar a vender na mesma vila perde sempre (spread); vilas ao mesmo nível não dão nada; com um glut ao lado de uma falta há lucro, mas pára sozinho (o preço sobe na origem e desce no destino, a vila barata guarda a reserva, o destino só paga o que a tesouraria tem), o lucro total nunca passa a tesouraria compradora e uma segunda corrida não acha nada. **Decisão:** mover bens de onde sobram para onde faltam é o comportamento desejado e é limitado pelas regras do mercado; não há teto diário nem spread novo. Reabrir se a R4.7 (fontes e sumidouros da tesouraria) mostrar inflação.
- [x] **R4.7 (P2)** Fontes e sumidouros da tesouraria simulados a longo prazo (receitas próprias, manutenção da vila), sem inflação nem falência permanente. *Feito:* o sistema do dia `Treasury` trata da tesouraria da vila.
  - Recebe 0,1 esmeralda de quotas por aldeão (nunca zero enquanto houver gente).
  - Paga 0,05 de manutenção por lote, nunca mais do que tem.
  - Gasta 10% do que passar de um teto (64 + 16 por aldeão).
  - As frações juntam-se ao longo dos dias sem sorteio, por isso a simulação não muda de números.

  `TreasuryTest` simula 2000 dias de comércio aleatório: a tesouraria fica entre 0 e o teto mais uma margem e nunca está vazia ao fim do dia. Com 50 esmeraldas de compras por dia, estabiliza cerca de 500 acima do teto. 1000 dias de simulação completa deixam a vila solvente. Não houve inflação que justificasse reabrir a R4.6.
- [x] **R4.8 (P2)** Procura visível: necessidades (obra, guardas) aparecem como prémio de preço, com explicação na lore do item (base, stock, meta). *Feito:* cada bem do `MarketOffer` traz o preço base, a meta de hoje e a meta habitual (protocolo v7). Passar o rato sobre o bem mostra:
  - o preço base e o de hoje;
  - o stock e a meta;
  - quanto as obras e a comida juntam à meta;
  - o efeito no preço (habitual, precisa, escasso, abunda).

  As necessidades de guardas não entram: o recrutamento paga-se da tesouraria e não do stock.

### Reputação
- [x] **R4.9 (P2)** Decaimento lento até ao neutro, limites, penalizações (roubo, ataques a villagers e golems) e perdão. Uma só fonte de verdade documentada face ao Gossip vanilla. *Feito:* decaimento, perdão, limites e documentação (`Standing`, `docs/architecture.md`). O roubo penaliza, e ferir um aldeão ou golem da vila também: −10 por golpe, −100 por morte (`LevelGrievances`, a partir do que o vanilla guarda de quem feriu e de quem matou, histórico `HARMED`). Os golems feitos por jogadores não contam. Cada criatura conta para a vila mais próxima de cujo alcance faz parte (correção do lote 7: antes contava para a primeira da lista).
- [x] **R4.10 (P2)** Roubo no armazém (pendente): detetar retiradas sem pagamento, com opção de pagar ao retirar. *Feito:* a deteção já existia: o que sai do baú com o jogador lá dentro conta. Agora, quem leva esmeraldas paga o que tirou ao preço de compra, até onde as esmeraldas chegam (`MarketService.taken`, histórico `BOUGHT`, com reputação ganha), e só o resto é roubo. A opção de pagar é levar esmeraldas. O jogador é avisado do que pagou ou do que roubou.

### Interface
- [x] **R4.11 (P2)** Ecrã de mercado próprio (cliente) com categorias, páginas, pesquisa e ordenação, nos sprites vanilla e com chaves de tradução. Substitui o ecrã 9×6 de baú; o `MarketMenu` atual mantém-se como fonte de verdade do lado do servidor (nunca perde itens). *Feito:* o `MarketScreen` (que já tinha substituído o baú 9×6) ganhou:
  - separadores: tudo, pedidos, comida, blocos, equipamento, outros;
  - pesquisa pelo nome traduzido ou pelo id;
  - ordenação: vila, nome, preço, stock;
  - páginas;
  - widgets e sprites de botão vanilla, e chaves de tradução nas duas línguas.

  O filtro é puro e testado (`MarketBrowser`). A fonte de verdade no servidor é o `MarketCounter`.
- [x] **R4.12 (P3)** Mercador dedicado com profissão e bloco vanilla. Convivência com os trades vanilla: manter ambos, sem interferência nos preços do mercado. *Decisão:* o mercador dedicado é o ator `citymustgrow:merchant`, na banca do edifício de mercado. Não se regista uma profissão vanilla nova, como nos outros ofícios nossos. *Revisto (`feat/mercador-villager`):* o mercador passou a ser villager, com a profissão `citymustgrow:merchant` e a Mesa de Negócios como posto de trabalho. Os postos de trabalho vanilla servem de banca, com os bens da profissão em destaque. As trocas vanilla ficam no uso normal; o mercado não lê nem altera as ofertas vanilla, e vice-versa.

### Escala
- [x] **R4.13 (P2)** Teste de carga: N jogadores simulados a negociar na mesma vila e em vilas diferentes, sem deadlocks e com stock nunca negativo. *Feito:*
  - `MarketLoadTest`: 40 comerciantes em 5 vilas e 50 000 ordens (vender, comprar, tirar do baú com e sem esmeraldas, dias a passar). Nada se cria nem se perde, e nenhum stock ou tesouraria fica negativo.
  - GameTest com 5 jogadores no mesmo mercado e ordens intercaladas.
  - O mercado não tem locks (corre na thread do servidor), por isso não pode haver deadlock.

---

## Fase 5: Rede de vilas

### Grafo e estado
- [ ] **R5.1 (P2)** Vizinhança com índice espacial (grelha) em vez de O(n²), limite de vizinhos por vila, histerese. Teste de desempenho com 500 vilas.
- [ ] **R5.2 (P1)** Estado da rede: compactação (caravanas entregues, estradas concluídas), versão do esquema com migração, teto de tamanho.

### Acordos e relações
- [ ] **R5.3 (P1)** Acordos estáveis: sem ciclos (A→B→A), equivalência de valor pelos preços base da Fase 4, prioridade a vilas em crise sobre a afinidade, vila pequena nunca esgotada.
- [ ] **R5.4 (P2)** Afinidade com decaimento sem comércio e relações descendentes (raids, roubo) como contrapeso.
- [ ] **R5.5 (P2)** Risco das caravanas: probabilidade de perda dependente da segurança da rota (RNG determinístico), escolta por guardas, perdas registadas.

### Estradas
- [ ] **R5.6 (P2)** Rede em árvore (MST) com reaproveitamento de troços existentes, em vez de malha completa.
- [ ] **R5.7 (P1)** Estradas respeitam terreno de jogadores e claims (evento) e estruturas. Reparação de danos e pausa durante raids.
- [ ] **R5.8 (P2)** Lanternas ou postes espaçados e placas de cruzamento (nome e distância). Pode usar blocos próprios com aspeto vanilla (poste de luz) além dos sinais vanilla. *Em curso:* o mecanismo existe em `core` (`RoadDresser`, ver [decisão](decisions/road-dressing.md)): candeeiros a ritmo, alternando o lado, nos graus calçada e avenida. *Falta:* placas nos cruzamentos e ligar ao mundo.
- [ ] **R5.9 (P2)** Pavimento por bioma por data pack. Pontes sobre água (pendente) com custo em madeira. *Em curso:* o `RoadDresser` veste a estrada em três graus (trilho, calçada, avenida) com os blocos da paleta, rampas a meio bloco e folga por cima, e devolve os troços de água como pedidos de ponte (índices e cotas das margens). *Falta:* paletas por data pack, o gerador de pontes e o adaptador no mundo.

### Caravana física
- [ ] **R5.10 (P1)** Ciclo de vida explícito (abstrata → física → abstrata) com estado único para nunca duplicar bens. Despawn seguro em chunks descarregados. Morte leva a perda parcial e efeito na afinidade.
- [ ] **R5.11 (P3)** Comércio com a caravana física (liga à Fase 4) e escolta pelo jogador com reputação.

### Legibilidade
- [ ] **R5.12 (P2)** Mapa vanilla preenchido com banners nomeados das vilas e estradas (funciona em cliente vanilla).
- [ ] **R5.13 (P2)** Parâmetros da rede por data pack (pendente), validados como na R1.3.
- [x] Espaço para crescer (quarto playtest: uma capital de nível 6 sem lotes, sem castelo nem
      catedral). *Feito* (`fix/espaco-para-crescer`): uma árvore selvagem é chão que o construtor
      abate (custo pequeno, chão limpo primeiro); um edifício grande (lado ≥ 12) aceita chão mais
      irregular (aterro até 3, corte até 6) e acesso por um terço do contorno; a sede sobre a praça
      cresce onde está, sobre os caminhos à volta, virada se for preciso, ou juntando um vizinho;
      o que nenhum edifício consegue melhorar (catedral, castelo) faz-se num lote próprio, e a sede
      antiga vem abaixo antes de qualquer obra nova; `debug village room <largura> <fundo>` diz
      quantos sítios servem e porque é que os outros não
- [x] Encomendas a mercadores (playtest de 2026-12-19: uma vila num mundo superplano parada para
      sempre com 486 esmeraldas, porque todas as contas pediam pedra e carvão). *Feito*
      (`feat/encomendas-por-esmeraldas`, complementa o #181): a vila observa o que o próximo
      edifício lhe falta; passados 3 dias, o que não juntaria em 10 dias ao ritmo visto compra-o
      com esmeraldas a um mercador, ao preço da curva do mercado com margem (que sobe com a
      quantidade da semana), com reserva de 32 esmeraldas e limites de 512 unidades e 128
      esmeraldas por semana; a caravana do mercador (ator e lama) chega 2 dias depois pela borda da
      terra carregada ou por uma estrada. `debug grow why` mostra a encomenda, `debug orders
      [place|arrive]` força-a, a crónica do livro regista-a; config `orders` com `enabled`
      ([decisão](decisions/village-progression.md), §15)

---

## Missões e cartão das pessoas
Decisão em [`decisions/missoes.md`](decisions/missoes.md): missões que nascem de problemas reais da
simulação (origem × forma × reviravolta × escolha), dadas pelas pessoas e pelo quadro da vila, com
sítios no mundo que são devolvidos quando acabam. Fatias: cartão novo com trocas; núcleo + Rivais e
Boato; sítios + Covil; Escolta e Obra parada; Amor, Desaparecido e Mapa; Vila a morrer, Cerco e cadeias.

## Ficha do jogador
Decisão em [`decisions/ficha-do-jogador.md`](decisions/ficha-do-jogador.md): uma placa de identidade
(fio + ferro) abre a ficha do jogador, à KCD/Warband/Bannerlord. Sete perícias sobem com o uso
(combate, pontaria, equitação, liderança, comércio, engenharia, lábia), o nível principal sobe com
elas e cada escalão dá um ponto para perks em pares exclusivos, com efeitos reais nos atributos
vanilla, na montada, nas flechas, nos guardas, nos preços, nas obras e nas relações.
- [x] Fatia 1: núcleo, XP de ações reais, 35 perks ligados, item, ecrã (Personagem, Perks,
      Missões, Estatísticas), interruptor `progression`.
- [ ] Fatia 2: perícias, perks e números por data pack; mais perícias.
- [ ] Fatia 3: teto de preço que sobe, séquito de soldados, títulos, figura 3D.

## Tabernas e mercenários
Decisão em [`decisions/tavernas-e-mercenarios.md`](decisions/tavernas-e-mercenarios.md): a taberna,
edifício novo das vilas de nível 3 com gerador próprio (balcão, barris, mesas, quartos), e nela o
recrutamento à Mount & Blade: bandos de mercenários das árvores das culturas, que mudam à semana, e
companheiros únicos com história, perícias e opiniões, que seguem o jogador como séquito e lutam,
pagos todos os dias.
- [x] Fatia 1: taberna e taberneiro, bandos semanais, oito companheiros (data pack), preço e soldo
      com a ficha, séquito que segue e luta, dia de pagamento, ecrã com figuras 3D, mapa.
- [ ] Fatia 2: deixar mercenários na guarnição de uma vila, dispensar, painel do séquito.
- [ ] Fatia 3: moral e opiniões dos companheiros, conversas, saídas por descontentamento.
- [ ] Fatia 4: viajantes com rumores, menestréis, corretores de resgates, missões de companheiros.

## Livros de perícia
Decisão em [`decisions/livros.md`](decisions/livros.md): livros à Mount & Blade que levam dias de jogo
a ler enquanto o jogador os leva consigo, ensinam uma perícia, podem desbloquear o perk do par que a
escolha fechou e acabam numa citação parafraseada.
- [x] Fatia 1: livro como item com componentes (id e marcador), 14 livros em data pack, leitura no
      servidor, rolagem determinística do perk, ecrã da citação, separador Leitura na ficha, stock do
      livreiro (loot table), comando de depuração, interruptor `reading`, portas para roubo.
- [ ] Fatia 2: o livreiro viajante vende-os (feat/taverna-viva); livros nas bibliotecas das vilas e
      nos baús das estruturas; os bandidos levam o livro em leitura (feat/bandidos).
## Armas e mãos
Decisão em [`decisions/armas-e-maos.md`](decisions/armas-e-maos.md): armas medievais (adaga, espadas
curta, de armas e longa, maça, martelo de guerra, alabarda, pique, quatro escudos, arco longo,
dardo) com os componentes de item do 1.21.11 (alcance, estocada, bloqueio), uma arma de uma mão na
segunda mão que golpeia a seguir à principal, armas de duas mãos embaraçadas com algo na outra mão,
e sete proficiências com armas que sobem com o uso e dão efeitos enquanto se empunha a arma, numa
aba nova do cartão de identidade.
- [x] Fatia 1: tabela de armas e 14 itens nos dois loaders, etiquetas por proficiência, receitas,
      pixel art, golpe da segunda mão, embaraço, proficiências com XP e efeitos, aba «Armas»,
      interruptor `arms`.
- [ ] Fatia 2: tropas com as armas novas, aço e armas de aço, escudos com as cores das culturas,
      perks de armas.
- [ ] Fatia 3: golpes dirigidos, aparar, lança de cavaleiro (`kinetic_weapon`).
## Bandidos e a desvantagem
Decisão em [`decisions/bandidos-e-desvantagem.md`](decisions/bandidos-e-desvantagem.md): encontros com
bandidos na estrada decididos pelo grupo e pelos valores do jogador, sobre uma conta de poder agnóstica
(a **desvantagem**, `core.power`), e o esconderijo de bandidos no mapa, que atrai encontros e ataca as
vilas à volta.
- [x] Fatia 1: desvantagem, tentação e postura; encontros com pausa, orçamento e poupados; bandos por
      paisagem que exigem, atacam ou fogem; esconderijo gerado com chefe; ataques às vilas; mapa; config.
- [ ] Fatia 2: pagar a exigência, render-se, prisioneiros.
- [ ] Fatia 3: missões de limpar esconderijos, bandos que se movem no mapa.
## Crónicas vivas e lore
Decisão: [`decisions/lore-e-cronicas.md`](decisions/lore-e-cronicas.md). A crónica conta cada dia em
prosa, a partir do que a vila viu.
- [x] Fatia 1: livro-razão do dia (céu, monstros, quem caiu e como), resumo diário em prosa EN e
      PT-PT com voz por condição (próspera, estável, em dificuldades, abandonada), dias calmos
      dobrados, últimas páginas de uma vila abandonada.
- [ ] Fatia 2: ruínas que contam o seu fim (livro nas ruínas de uma vila dissolvida).
- [ ] Fatia 3: mitos de fundação, gente notável, rixas entre vilas, eras e estações.
## Direito de Reinar e governação
Decisão: [`decisions/direito-de-reinar.md`](decisions/direito-de-reinar.md). Uma carta muito cara funda a
vila do jogador (salão, 10 colonos), de que é rei para sempre; governar mal traz queixas, fome, motins e
revolta. A porta `Governors` diz quem governa uma vila (rei agora, prefeito eleito depois).
- [x] Fatia 1: carta e receita, fundação, porta `Governors`, contentamento por tabelas, fome, motim,
      deserção, revolta, imposto e bolsa, guarnição e decretos (banquete, racionamento, lei marcial),
      ecrã Governar, crónica, config `governance`.
- [ ] Fatia 2: rebeldes no mundo e reconquista; comprar a carta numa capital; prioridades e justiça.
- [ ] Fatia 3: eleições e prefeitos (`WAVE2-ELEICOES`).

## Mão do Cartógrafo (governar a vila)

Decisão: [`decisions/mao-do-cartografo.md`](decisions/mao-do-cartografo.md). Quem governa a vila (o
prefeito eleito ou o rei do Direito de Reinar) traça-lhe o plano; a vila obedece quando decide e
quando procura sítio.
- [x] Fatia 1: o item e o ecrã (mapa do plano, zonas, pino com sítio ou lote proposto, melhorar e
      demolir, ordem das necessidades, estradas, porquê), ordens guardadas por vila e decididas no
      servidor, crescimento a obedecer, contornos no chão. Acesso provisório: operador em criativo.
- [ ] Ligar à porta de governação (`Governors.governs`).
- [ ] Estradas com nivelamento e pontes; zonas redimensionáveis.

## Mestre da caravana
Decisão: [`decisions/mestre-da-caravana.md`](decisions/mestre-da-caravana.md). Um item (papel + espada de
ferro) para gerir o grupo do jogador.
- [x] Fatia 1: ordens seguir / esperar / recolher (meio soldo, sem corpo) / chamar / dispensar; prisioneiros
      por rendição (libertar, recrutar, resgatar a um taberneiro ou capitão); menu real do equipamento dos
      companheiros; níveis e pontos dos companheiros; promoção dos mercenários pela árvore.
- [ ] Fatia 2: efeitos das outras perícias aprendidas; prisioneiros que fogem; guarnição de uma vila do
      jogador (`feat/direito-de-reinar`); formações (`feat/formacoes`).

## Notas de visão (fora do roadmap atual)
- **Mineração avançada** (objetivo distante): o mod não será apenas medieval (inspiração em Civilization). Quando existir, as vilas passam a produzir parte dos materiais raros que hoje só entram por importação (lotes de caravana) e encomenda.

## Primeiro lote sugerido (P1 de maior risco)
Dados e arranque: R0.1, R0.2, R0.4, R0.8, R0.11, R0.13.
Anti-grief e exploit: R1.7, R1.10, R1.12, R2.2, R4.1, R4.2, R4.3.
Comportamento estável: R1.1, R1.3, R2.5, R3.1, R3.10.

## Comércios
Decisão em [`decisions/comercios.md`](decisions/comercios.md): o negociante de cavalos no Estábulo
(cartas de cavalo com grau e números, mais e melhores cavalos para quem tem Equitação, recompra a
metade), dez bens de luxo feitos por paisagem e vendidos caros longe da origem (XP de Comércio a
dobrar nas rotas), e as bancas do armeiro e do couraceiro com as armas e os escudos do mod.
- [x] Fatia 1: `core.commerce`, oficina `stables` (3 graus), ofício `horse_dealer`, carta de cavalo,
      10 bens com pixel art, sistema diário dos bens, bancas por `offers/stall/*.json`, interruptor
      `commerce`.
- [ ] Fatia 2: caravanas com bens de luxo, ânimo dos bens de fora, cavalos à vista no paddock,
      vendas do dia guardadas em SavedData.
