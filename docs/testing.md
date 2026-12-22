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

### O mundo é partilhado, e a ordem muda

Todos os testes correm no mesmo mundo. Os lotes (um por ambiente, `test_environment/*.json`) correm
uns a seguir aos outros numa **ordem que muda em cada corrida**, nos dois loaders (comparar as linhas
`Running test environment ... batch` de dois registos), cada caixa a poucos blocos da anterior, e o
que um teste construiu fica lá. Por isso um teste que dependa do que o rodeia passa ou falha
conforme o que os lotes anteriores lhe deixaram ao lado: o mesmo código, um teste diferente a falhar
em cada corrida. Três coisas chegam de fora da caixa:

- **Pontos de interesse.** Uma vila toma para si todas as camas, sinos e bancadas a 48 blocos do
  centro (`VillageOutline.RADIUS`): o contorno, as rondas e a muralha vão até eles. Uma arena de 48
  só cobre 24. Provado: um sino a dez blocos da arena faz falhar
  `a_piece_of_the_wall_taken_down_leaves_the_ground_whole_and_nothing_lying_about` sempre, com as
  torres fora da arena que se viam nas falhas ocasionais.
- **Vilas no livro.** As tarefas do agendador percorrem todas as vilas (`FoundingTruce.step`,
  `StorehouseKeeper.keepAll`), as dos outros testes também.
- **Gente.** Os guardas de uma vila que acabou são acolhidos pela vila seguinte.

Regras:

- Um teste cujo resultado depende disto tem **um lote só seu**: um ambiente que mais nenhum teste
  usa (`*_solo.json`). Sozinho no lote, começa em **chão limpo** (`Alone`): antes de correr, saem
  todas as vilas do livro e, à volta da caixa até onde uma vila dele chega, os pontos de interesse e
  quem lá estiver. Não é preciso mais nada: `Alone` vê pelos dados que o teste é o único do seu
  ambiente. Um teste que partilha o lote fica como está, porque o que o rodeia está a uso.
- Um teste não deixa nada vivo: remove os mobs que criou **antes** das asserções (uma asserção que
  falha salta a limpeza) e usa um mob que não seja monstro quando só precisa de «um mob».
- A mensagem de uma espera diz o que encontrou (quantidades, posições, quem mais está no livro). Um
  tempo esgotado numa corrida que não se repete não diz nada de outra forma.
- Quando um teste falha «de vez em quando»: repetir o loader e ver se é **o mesmo** teste que falha
  antes de culpar o commit, e não dar uma causa sem uma experiência que a mostre.

## CI

Cada PR: `./gradlew build` (unitários, contrato, simulação, ArchUnit e compilação dos dois
loaders), seguido de `./gradlew gameTest`.
