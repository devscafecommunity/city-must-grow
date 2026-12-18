# A fórmula das vilas geradas: o crescimento é o gerador

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **proposta** (2026-12-18), com um spike medido (secção 4). Liga a
[geração das vilas](geracao-de-vilas.md) (§5, idade) à [história das vilas](historia-das-vilas.md)
(§5, `Fate`).

## 1. O pedido

Uma vila deixada a correr ficou uma cidade grande, com casas, quintas, torre, muralha e caminhos.
O que se quer é encontrar o "X" da fórmula: gerar no mundo, como o Minecraft gera as suas,
**vilas pequenas, grandes ou abandonadas**, mas que funcionem como as que crescem em jogo
(lotes, obras, camas, ofícios, caminhos e muralha conhecidos pela vila).

## 2. A resposta: X é o número de passos do crescimento

A vila viva já é um programa determinístico: a cada decisão escolhe o que construir
(`VillageGrowth`: necessidades, nível, custo) e onde (`LotPlanner`), desenha-o (`VillageDesigns`,
receitas puras) e liga-o à vila (`Footpaths`). Dados a seed, a posição e o terreno, a sequência
de edifícios é sempre a mesma. Portanto:

```
vila(seed, posição, n) = os primeiros n passos de Crescimento(seed, posição, terreno)
```

- **X = n**, o número de passos (cada passo é um edifício novo, uma melhoria ou um troço de
  muralha). Também se pode pedir por nível: n é o primeiro passo em que a vila chega ao nível L.
- **É monótona**: `vila(n) ⊂ vila(n + 1)`. Pequena e grande são a mesma função em pontos
  diferentes. Uma aldeia é o início de uma cidade, e a cidade gerada é a que essa aldeia teria
  feito.
- **Corre sem tempo**: o crescimento é jogado "em seco", com o crescimento rápido de debug
  (`FastGrowth`: os materiais nunca faltam). A ordem das obras é a que a vila escolheria; só o
  ritmo deixa de contar.
- **O destino escolhe n**: a cadeia da história (`historia-das-vilas.md` §5) dá o `Fate`, e o
  `Fate` dá o pico de passos e o que aconteceu depois.

| O que o jogador encontra | Como sai da fórmula |
|---|---|
| Aldeia, vila, cidade, capital | `vila(n)` com n até ao nível do `Fate` |
| Vila em declínio | `vila(pico)`, com parte dos lotes gastos (`Decay`, desgaste 1–2) e menos gente do que camas |
| Abandonada ou em ruínas | `vila(pico)` com todos os lotes gastos (desgaste 2–3), sem villagers e sem vila registada até alguém a refundar |

## 3. O circuito fechado

Ninguém guarda a vila gerada: ela **recalcula-se**. A geração do mundo e a adoção chamam a mesma
função pura e obtêm o mesmo resultado.

1. **Geração** (`VillageStructure`): calcula `Crescimento` até n sobre o terreno do gerador de
   ruído (`SiteProbe`: alturas e biomas sem carregar chunks; sem árvores, que só nascem depois).
   Cada edifício passa a ser uma peça com receita, seed e rotação; cada chunk põe a parte que lhe
   cabe, como já faz a câmara fundadora. Os caminhos, os troços de muralha e as pontes também são
   peças.
2. **Adoção** (como `GeneratedHall` faz hoje com a câmara): a vila encontrada recalcula o mesmo
   `Crescimento` e regista cada lote, obra, rotação e frente; o nível, a população (uma pessoa por
   cama, com ofícios pelas oficinas), o stock inicial e a crónica.
3. **Daí em diante é a simulação viva**: a vila continua a crescer (ou a decair) a partir do passo
   n, com as regras de sempre. Não há construção instantânea depois do carregamento.

O que estragar a sincronia (um jogador construir antes da adoção, uma árvore crescer num lote)
é tratado como hoje: o construtor repara o que falta, e um lote que já não serve é abandonado.

## 4. Spike (medido)

Programa de lotes com as medidas reais dos edifícios, do nível 1 ao 6 (74 lotes: câmara, 50
casas, quintas, oficinas, mercado, poço, torres, capela e igreja, quartel, castelo), planeado pelo
`LotPlanner` deste repositório (com o acesso do PR #157). Os caminhos foram assentados à medida que
a vila crescia, como no jogo.

| Terreno | Lotes | Raio (blocos) | Planeamento |
|---|---|---|---|
| Plano | 74/74 | 76 | 77 ms (1,0 ms por lote) |
| Colinas | 74/74 | 80 | 72 ms |
| Costa | 74/74 | 84 | 72 ms |
| Floresta | 74/74 | 77 | 65 ms |

Por nível, em terreno plano: o nível 2 ocupa 31 blocos de raio, o 3 ocupa 35, o 4 ocupa 48, o 5
ocupa 54 e o 6 ocupa 76.

O que isto diz:

- **Cabe**: uma capital de nível 6 ocupa um raio de cerca de 80 blocos. O jogo procura inícios de
  estrutura até cerca de 8 chunks (128 blocos; a confirmar no passo 3), por isso uma cidade inteira é **uma estrutura**.
  Os impérios (várias cidades, `historia-das-vilas.md` §8) continuam a ser um plano de região.
- **É barato**: 70 ms para uma capital, uma vez por estrutura, numa thread de geração. O `/locate`
  e os mapas só pedem o ponto de início (a câmara, como hoje), nunca o crescimento.
- **Os caminhos fazem parte do programa**: sem assentar os caminhos de cada edifício, a vila parou
  em 37–46 lotes e cerca de 52 blocos de raio, porque nenhuma porta chegava à praça a mais de 48
  passos. A vila gerada tem de incluir os caminhos, como a vila viva.
- O spike também mostrou que o PR #157 deixava o planeador 35 a 450 vezes mais lento. Já está
  corrigido nesse PR.

## 5. O que falta para chegar lá

O planeador, as receitas e os caminhos já estão no `core` e são puros. O que não está é a
**orquestração** do crescimento, que vive no `LevelGrowth` (no `common`, preso ao mundo):

- melhorar no sítio (`improve`) e o tamanho mais pequeno (`smallest`);
- a câmara que cresce e a câmara velha que se demole;
- as ruas, os candeeiros, a muralha e os portões;
- o bibliotecário e o cartógrafo que decidem.

Passos, um PR cada:

1. **`core.growth.GrowthProgram`**: a orquestração passa para o `core`, atrás de portas (terreno,
   desenhos, contagem de ofícios). O `LevelGrowth` passa a chamá-la. *Pronto quando:* todos os
   GameTests de crescimento passam sem mudar, e um teste do `core` cresce uma vila do nível 1 ao 6
   em terreno falso.
2. **Ensaio em seco** (`Growth.replay(seed, posição, terreno, n)`): crescimento rápido, sem
   blocos; devolve os passos (lotes, receitas, rotações, caminhos, muralha). *Pronto quando:* a
   mesma seed dá a mesma lista, e uma propriedade jqwik confirma que `replay(n)` é prefixo de
   `replay(n + 1)`.
3. **A vila gerada é o ensaio**: a `VillageStructure` gera as peças de `replay(n)` para um n fixo
   na config (por exemplo, o nível 3). A adoção regista o mesmo. *Pronto quando:* o teste de
   independência da ordem dos chunks passa, e uma vila gerada adotada tem os lotes e obras que o
   ensaio diz.
4. **n sai do destino**: a cadeia da história (`historia-das-vilas.md` §10, passo 3) escolhe n e o
   desgaste. Inclui as vilas em declínio e abandonadas (`Decay`, passo 4 desse documento).
5. **Villagers e stock** da vila gerada: um por cama, com ofício pelas oficinas; o stock inicial
   pelo nível.

## 6. Decisões em aberto

1. **Teto de n por omissão.** Proposta: as vilas geradas vão até ao nível 4 (com muralha), com
   cidades e capitais raras, como na tabela de `historia-das-vilas.md` §5.4. Uma capital gerada já
   é possível, porque cabe.
2. **Espaçamento.** As vilas maiores pedem mais espaço entre vilas do que o `structure_set` vanilla
   (34 chunks, separação 8). Proposta: manter o vanilla para os níveis 1–3, e o `Fate` não dá
   níveis altos a uma vila com vizinhas perto.
3. **Terreno real e terreno do ruído.** O ensaio vê o terreno sem árvores nem lagos de superfície.
   Proposta: a adaptação `beard` da estrutura nivela à volta das peças, como hoje faz à câmara, e o
   que ficar estragado repara-se em jogo.

## 7. Riscos

- **O passo 1 é o maior.** O `LevelGrowth` tem mil linhas, e mexer nele mexe em tudo o que cresce.
  Os GameTests de crescimento (dezenas) são a rede de segurança.
- **Determinismo**: o ensaio não pode ler nada que dependa da ordem de geração (o `SimRandom` por
  seed e posição; nada de `HashMap`; o ArchUnit já o garante no `core`).
- **Custo na geração**: 70 ms por capital é medido em terreno falso. Ler o `SiteProbe` custa mais.
  Mede-se no passo 3 com `/locate` e com o voo por um mundo novo.
