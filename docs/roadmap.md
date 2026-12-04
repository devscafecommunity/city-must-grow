# Roadmap

Cada fase tem de ser jogável sozinha. Testes de multiplayer entram em cada fase.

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
- [ ] Armazém e poço como tipos de edifício (falta um template vanilla pequeno adequado)
- [ ] Planeamento incremental (ler o terreno ao longo de vários ticks) se muitas vilas ativas o pedirem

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
- [ ] Postos de vigia que avistam perigos de longe e avisam a vila
- [ ] Ponto de reunião numa casa/abrigo (hoje é o sino/centro) e vários pontos em vilas grandes
- [ ] Creepers: fuga dos civis sem os guardas os atacarem corpo a corpo
- [ ] Afinação da Utility AI por data pack (pesos, raios, custo do guarda)
- [ ] Guardas a dormir/rondas noturnas e reforço em vilas vizinhas (Fase 5)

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
- [ ] Receitas próprias da vila (ex.: mineiros encontram esmeraldas) para a tesouraria não depender
      só do que os jogadores compram
- [ ] Tirar do baú do armazém sem pagar conta como roubo (baixa a reputação); hoje permite revender
      à vila o que se lhe tirou
- [ ] Procura dos edifícios (obra em curso, plantas por construir) e dias de consumo na meta de stock
- [ ] Bloco/posto de mercado construído pela vila e villager mercador dedicado

## Fase 5 — Rede de vilas
Estradas, caravanas, relações entre vilas. Pathfinding próprio se necessário.
