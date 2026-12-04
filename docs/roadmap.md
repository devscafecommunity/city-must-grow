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
- [ ] 3–4 templates vanilla por bioma (casa, farm, armazém, poço) e decisão do que construir
- [ ] Planeador assíncrono (fora da thread do servidor) quando o custo o justificar

## Fase 3 — Defesa
Alerta por vizinhança, guardas, esquadrões, protocolo de raid. Utility AI.

## Fase 4 — Comércio com o jogador
Mercado, preços dinâmicos, troca em grandes quantidades, reputação.

## Fase 5 — Rede de vilas
Estradas, caravanas, relações entre vilas. Pathfinding próprio se necessário.
