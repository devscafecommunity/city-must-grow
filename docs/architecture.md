# Arquitetura

Regra central: **o núcleo do mod não conhece o Minecraft.** Tudo o que toca em
`net.minecraft`, mixins ou loaders vive nas bordas (portas e adaptadores / hexagonal),
com SOLID aplicado por cima.

## Módulos Gradle

```
api/        SPI pública de extensão. Java puro.
core/       Domínio + aplicação + Sim Kernel. Java puro, zero Minecraft no classpath.
common/     Adaptadores vanilla: SavedData, Brain, mixins, comandos, composition root.
fabric/     Só bootstrap, eventos e config do Fabric.
neoforge/   Só bootstrap, eventos e config do NeoForge.
```

Dependências permitidas (nunca no sentido inverso):

```
fabric / neoforge ──▶ common ──▶ core ──▶ api
```

`core` não tem Minecraft no classpath: violar a regra **não compila**. As regras mais finas
(camadas internas, ausência de relógio/aleatoriedade escondidos) são verificadas com
ArchUnit nos testes.

Os jars finais de cada loader incluem as classes de `api`, `core` e `common` — continua a
ser um único jar por loader. As únicas dependências em runtime são os próprios loaders
(NeoForge; Fabric Loader + Fabric API).

## Pacotes do core

```
core.kernel   SimRandom (SplitMix64 persistível), TickScheduler, CommandQueue, TickTimer (porta)
core.village  Domínio: Village (aggregate), Stockpile, WorkLedger, VillageSnapshot
core.sim      VillageSimulator + SimulationSystem (um por responsabilidade):
              RuleSystem → WorkforceAllocation → JobProduction → Feeding → PopulationGrowth
core.port     Portas: VillageRepository, GameClock (fakes + contract tests em testFixtures)
core.economy  Economy, JobDefinition, Diet, WorkforcePlanner (dados + matemática pura)
core.rules    Linguagem de regras (RuleParser), Rule/RuleBook, VillageMetrics, ações
core.naming   VillageNamer (vocabulários por paisagem, determinístico)
core.work     Trabalho físico como máquinas de estados puras: WoodcutterTask sobre as portas
              Forest e WorkerBody (testadas com um mundo falso em memória)
core.app      Casos de uso: SimulationService, VillageFounder, SettlementDetector, VillageDeliveries
```

Camadas: `kernel ← village ← economy ← rules ← (sim, port, naming, work) ← app` (verificado por ArchUnit). Aleatoriedade só via
`SimRandom` e tempo só via portas: `java.util.Random`, `Math.random`, `System.nanoTime`,
`currentTimeMillis` e `java.time` são proibidos no core.

## Adaptadores (common)

```
common.persistence  VillagesSavedData (SavedData + VillageRepository), VillageCodecs
common.server       ServerRuntime + DimensionRuntime (um por dimensão), SimulationSettings
common.world        SettlementScanner (POIs vanilla), LandscapeClassifier (tags de bioma)
common.work         PhysicalWork (escolhe trabalhadores), LevelForest (Forest), VillagerBody (WorkerBody)
common.command      /citymustgrow debug
CityMustGrow        composition root; os loaders só encaminham eventos
```

- Tempo da simulação = `gameTime` do overworld (monótono). `/time` e dormir não fazem
  avançar as vilas, o que evita exploits; `/tick sprint` sim.
- Cada adaptador de porta herda o contract test da porta (ex.: `VillagesSavedDataTest`).
- Deteção: a cada 100 ticks por dimensão, sinos (POI `meeting`) num raio de 64 blocos de cada
  jogador; um sino com ≥ 3 camas num raio de 48 e sem outra vila a menos de 96 blocos vira
  vila. Id e nome derivam de seed do mundo + dimensão + posição: o mesmo mundo gera sempre as
  mesmas vilas, seja qual for a ordem de exploração.

## Linguagem de regras (interna)

```
when: food_days < 2 and population > 3
      stock.minecraft:oak_log > population * 64
      not (free_homes > 0 or workers.minecraft:farmer >= 5)
```

- Métricas: `population`, `homes`, `free_homes`, `food`, `food_days`, `day`,
  `stock.<recurso>`, `workers.<emprego>`.
- Aritmética `+ - * /` (divisão por zero = 0), comparações `< <= > >= == !=`,
  `and` / `or` / `not`, parênteses.
- As regras são validadas quando o livro é construído (métrica desconhecida = erro com o id da
  regra). Prioridade mais alta aplica-se por último e ganha; `cooldown` em dias.
- Ações: `AdjustJobWeight(emprego, fator, dias)`. Novas ações = novas implementações de
  `RuleAction`.

## Trabalho físico

Quando o centro de uma vila está a ser ticked (perto de um jogador), `PhysicalWork` escolhe
villagers adultos desempregados num raio de 48 blocos, os mais próximos do centro primeiro,
tantos quantos o `Workforce` da vila pede para lenhador. Cada um corre um `WoodcutterTask`
(um passo a cada 10 ticks): procura árvore, anda, corta de cima para baixo, replanta, volta e
entrega.

- Só árvores naturais: tronco assente em terra (tag `dirt`) com folhas não persistentes. Logs de
  casas, cercas e construções de jogadores nunca são cortados.
- Respeita a game rule `mob_griefing`; o andar usa o Brain vanilla (`walk_target`).
- Contabilidade sem duplicação: a entrega entra no `Stockpile` e no `WorkLedger`; ao fim do dia,
  `JobProduction` desconta o que já foi entregue e só produz o que falta. Quem entrega mais do
  que o esperado não gera produção abstrata nesse dia.
- Tarefas são transitórias: se a vila descarrega ou o trabalhador deixa de ser preciso, o que ele
  leva é entregue na hora. O `WorkLedger` é persistido (formato 5 do SavedData).

## Camadas de execução

| Camada | Responsabilidade | Corre quando |
|---|---|---|
| Dados | Vila, população, armazém, lotes, ameaças, relações | Sempre (SavedData) |
| Simulação abstrata | Produção, consumo, crescimento, preços, caravanas | Tick lento, também offline |
| Agentes | Villagers a trabalhar, guardas, fuga e alerta | Só em chunks carregados |
| Construção | Planeador urbano e colocação de blocos | Orçamento de blocos por tick |

A verdade vive nos dados; as entidades são avatares. Ao voltar, a vila recupera o tempo
perdido por cálculo (catch-up) — o mesmo código da simulação online, sem adaptadores.

## SOLID na prática

- **S** — um sistema, uma responsabilidade (`ProductionSystem`, `PricePolicy`, `ThreatMap`).
  Nenhum sistema toca no mundo.
- **O** — comportamento novo entra por implementações registadas e data packs.
- **L** — *contract tests*: todas as implementações de um contrato passam a mesma bateria.
- **I** — portas pequenas (`TerrainReader`, `BlockPlacer`, `VillageRepository`), nunca um
  `WorldAccess` gigante.
- **D** — o domínio depende de portas; `common` implementa-as. Ligação num único
  composition root, sem singletons estáticos.

## Threads

- Estado: thread única (a do servidor). Nada de estado partilhado exposto fora dela.
- Cálculo pesado (planeamento urbano, rotas, tática): snapshot imutável → pool de workers →
  resultado volta como **comandos** (`Order`) numa fila aplicada com orçamento por tick.

## Regras para adaptadores

- Mixins e Brain behaviors são finos: lêem o jogo, chamam o core, executam o resultado.
- Mixins mínimos, sem `@Overwrite`, `@Inject` com prioridade baixa.
- A simulação devolve intenções (`Order.Flee`, `Order.BuildLot`); o adaptador executa-as.
- Só se cria uma porta onde há fronteira real (Minecraft, loader, persistência).
- Persistência própria via SavedData, sem Data Attachments de nenhum loader.

## Extensão (Open/Closed)

- Registos públicos em `api`: papéis, tipos de edifício, regras de preço, produtores.
- Edifícios, tabelas económicas e regras de crescimento em JSON de data pack.
- Eventos próprios canceláveis/modificáveis em `api`, alimentados por cada loader.
