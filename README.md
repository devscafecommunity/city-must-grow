# City Must Grow

Mod de Minecraft (Java Edition **1.21.11**, NeoForge + Fabric) que transforma as vilas
vanilla em organismos vivos e autónomos: economia própria, guardas com tática real,
expansão urbana procedural, vilas com nome e ligadas entre si.

> O jogador é vizinho, comerciante ou aliado — nunca o prefeito.

## Pilares

1. **A vila vive sem o jogador.** Simulação contínua, também em chunks descarregados.
2. **Emergência legível.** O jogador percebe o que a vila faz (estradas, muralhas, caravanas).
3. **Performance primeiro.** Longe do jogador tudo é dados; entidades só quando é preciso.

## Decisões fixas

| Tema | Decisão |
|---|---|
| Base | 100% vanilla com alterações: sem blocos, itens ou entidades novas |
| Lado | **Servidor-apenas** — jogadores vanilla entram sem instalar nada |
| Loaders | NeoForge e Fabric em paralelo, mesmo código (`common`) |
| Versão | Minecraft 1.21.11, Java 21 |
| Multiplayer | Foco principal, servidor autoritativo |
| Dependências | Só o loader (NeoForge, ou Fabric Loader + Fabric API); nenhum outro mod. Extensível via API pública e data packs (Open/Closed) |
| DSL de regras | Interna no início; pública mais tarde, com formato versionado |

## Documentação

- [Visão e design](docs/vision.md)
- [Arquitetura](docs/architecture.md)
- [Estratégia de testes](docs/testing.md)
- [Data packs (empregos, comida, regras)](docs/datapacks.md)
- [Roadmap](docs/roadmap.md)

## Build

Requer JDK 21.

```sh
./gradlew build          # compila tudo e corre os testes
./gradlew :core:test     # só a simulação (rápido, sem Minecraft)
```
