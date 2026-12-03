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

## CI

Cada PR: `./gradlew build` (unitários, contrato, simulação, ArchUnit e compilação dos dois
loaders). GameTests dos dois loaders numa etapa seguinte.
