# Estratégia de testes

Quase toda a lógica vive em `core` (Java puro) e testa-se sem abrir o Minecraft.
Só a borda precisa do jogo.

| Camada | O que testa | Ferramenta | Velocidade |
|---|---|---|---|
| Unitários | Domínio, regras, preços, planeamento | JUnit 5 + AssertJ | ms |
| Contrato | Todas as implementações de uma porta/SPI cumprem as mesmas regras | Classes de teste abstratas | ms |
| Propriedade | Invariantes com muitos inputs gerados | jqwik | ms |
| Simulação | Vilas a evoluir dias de jogo; offline ≡ online | JUnit, seed fixa | ms–s |
| Arquitetura | Camadas, sem ciclos, sem relógio/RNG escondidos | ArchUnit | s |
| Dados | JSON de regras e blueprints válidos | Validador próprio | s |
| Levantamento | O gerador de estruturas cumpre as regras de refinamento em todos os tamanhos | `SurveyTest` (relatório em `core/build/reports/structure/survey.txt`) | s |
| Integração | Mixins aplicam, Brain executa ordens, SavedData persiste | GameTest vanilla | min |
| Multiplayer | Trades concorrentes, reputação por UUID | GameTest + jogadores simulados | min |

Bibliotecas de teste são `testImplementation` apenas — nunca entram no jar do mod.

## Regras que tornam o core testável

- `Clock` e `RandomSource` entram como portas; nunca `System.currentTimeMillis()` ou
  `new Random()` no domínio (verificado por ArchUnit).
- Estruturas com ordem estável e zero estado estático: mesma seed ⇒ mesmo resultado.
- Fakes em memória para cada porta (`InMemoryVillageRepository`, ...).

## Testes-âncora da Fase 0

1. Determinismo: mesma seed, mesma simulação.
2. Catch-up offline equivale a simular passo a passo.
3. ArchUnit: regras de camadas do core.

## GameTests (dentro do jogo)

```sh
./gradlew gameTest                      # os dois loaders
./gradlew :fabric:runGameTest           # só Fabric
./gradlew :neoforge:runGameTestServer   # só NeoForge
```

- Os corpos dos testes estão em `common/src/gametest` como funções vanilla
  `Consumer<GameTestHelper>`, catalogadas em `CityMustGrowGameTests`.
- As instâncias são dados vanilla: `data/citymustgrow/test_instance/*.json` (estrutura
  `minecraft:empty`).
- Cada loader tem um mod só de teste, `citymustgrow_gametest` (source set `gametest`), que
  apenas regista as funções no registo `test_function`. Nunca entra no jar publicado.
- O servidor de testes termina com código ≠ 0 se algum teste obrigatório falhar.
- Para adicionar um teste: escrever a função, juntá-la ao catálogo e criar o JSON.

## CI

Cada PR: `./gradlew build` (unitários, contrato, simulação, ArchUnit e compilação dos dois
loaders), seguido de `./gradlew gameTest`.
