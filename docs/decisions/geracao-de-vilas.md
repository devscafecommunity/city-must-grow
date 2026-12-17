# Geração das vilas pelo mod

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **proposta revista**, por aceitar pelo operador. Nada implementado.
Proposta original, sem edição: [`geracao-de-vilas-proposal.md`](geracao-de-vilas-proposal.md).

## 1. Objetivo

No fim, as vilas do mundo deixam de ser as vanilla e passam a ser geradas pelo mod. O gerador de
vilas é o eixo: a vila que aparece no mundo e a vila que cresce em jogo saem do mesmo código, com o
mesmo estilo, e há um só gerador para manter e testar.

## 2. O que já existe e se aproveita

- **Receitas puras** (`core.structure`): tipo, medidas, paleta e seed dão sempre os mesmos blocos
  (`StructureRecipe`, `Structures.GENERATORS`, goldens). É o que o worldgen precisa.
- **Construtor físico** (`LevelGrowth`, Fase 2) e **integração dos geradores** (casas, câmara a
  castelo, igreja, quartel, muralha, estradas, pontes).
- **Adoção** (`SettlementDetector`): um ponto de encontro com casas vira vila, com identidade e nome
  derivados de seed, dimensão e posição, independentes da ordem de exploração. Já adota as aldeias
  vanilla.
- **Amostragem sem carregar chunks** (R2.25): altura e bioma pelo gerador de ruído, usada pelos
  colonos para escolher sítio. É a base do `SiteProbe` do worldgen.
- **Simulação** online ≡ catch-up offline (Fase 0), mas **abstrata**: o catch-up muda números
  (stock, população, nível), não coloca blocos.

## 3. Revisão da proposta

| Ponto da proposta | Decisão | Porquê |
|---|---|---|
| Uma receita, três executores (worldgen, construtor físico, reparação) | **Sim** | Já é a forma das receitas; falta o executor de worldgen |
| `StructureType` próprio, plano puro no `findGenerationPoint`, peças com receita + seed | **Sim** | O worldgen corre em várias threads e não pode tocar no mundo vivo nem em `SavedData` |
| Teste de independência da ordem dos chunks | **Sim, obrigatório** | Sem ele há paredes cortadas nas fronteiras |
| Neutralizar as vilas vanilla por data pack, nossa estrutura em `#minecraft:village` | **Sim**, atrás de `vanilla_villages` | `/locate`, mapas de cartógrafo e outros mods continuam a funcionar |
| "Catch-up com construção instantânea" no primeiro carregamento | **Corrigido** (secção 5) | O catch-up atual não constrói; e uma cidade inteira de uma vez é um pico de lag |
| Idade da vila pelo catch-up | **Corrigido**: idade por seed e posição | Se depender de quando o jogador chega, o mesmo mundo dá vilas diferentes a jogadores diferentes |
| Villagers com ofícios e camas desde a geração | **Sim**, com o censo (secção 6) | Os habitantes com nome só entram no censo na adoção |
| Worldgen real ou fundação preguiçosa | **Worldgen real** | `/locate`, mapas, vilas visíveis ao explorar |
| Mundos existentes | **Adotar** as vanilla já geradas | Já está feito pela deteção por pontos de encontro |

## 4. Worldgen

- `StructureType` registado nos dois loaders; o `Structure` decide o ponto de início e devolve
  peças. O plano simbólico (sítio, ruas, lotes, programa de edifícios) é uma função pura de seed do
  mundo e posição, calculada no início da estrutura com alturas e biomas do `SiteProbe` (R2.25).
- Cada peça guarda receita + seed + rotação, não blocos. Cada chunk voxeliza só a parte da peça que
  lhe cabe (corte pela caixa do chunk).
- **Alcance**: as peças têm de caber no alcance em que o vanilla procura inícios de estrutura à
  volta de um chunk (por confirmar no spike; parece ser 8 chunks, ~128 blocos). A vila gerada é
  pequena; o que for maior cresce em jogo.
- **Terreno**: ajustar o terreno às peças (como o `terrain_adaptation` das jigsaw) ou nivelar os
  lotes pela própria receita (alicerces até ao chão, como as pontes). Confirmar no spike se o vanilla
  o faz para peças que não são jigsaw; senão, os lotes nivelam-se a si mesmos.
- **Espaçamento**: `StructurePlacement` próprio, maior que o vanilla. As vilas geradas são a
  geração A (as raízes de cada linhagem); o resto nasce por colonização (Fase 5), e o mundo fica com
  regiões de civilizações que crescem até se encontrar.
- **Paletas por bioma**: planície, deserto, savana, taiga e neve, com os estilos de vila que já
  existem (`village_styles.json`) e aspeto vanilla.

## 5. Idade das vilas

A proposta envelhecia cada vila no primeiro carregamento, correndo o catch-up com construção
instantânea. Duas correções:

- **A idade é determinística**: sai da seed e da posição (por exemplo, mais velha longe do spawn,
  com um teto), e não do tempo que o jogador levou a chegar. Assim o plano da vila gerada é função
  pura, e dois jogadores veem a mesma vila.
- **A vila gerada já é a vila com essa idade**: o plano do worldgen inclui os edifícios do nível
  correspondente (aldeia, vila, cidade), pelo mesmo programa que a vila usa para crescer. Não há
  construção instantânea depois do carregamento; a adoção só regista a vila com o estado coerente
  (nível, stock inicial, edifícios construídos, população).
- Danos e chunks descarregados: o executor de reparação continua a ser o construtor físico em jogo.
  Se um dia houver construção sem construtor, tem de ser repartida por ticks, nunca de uma vez.

## 6. Paridade com o início de jogo

- Baús de loot por data pack (camas, comida, ferro) para igualar o ritmo inicial vanilla.
- Villagers (e atores dos ofícios com ferramentas) com ofício e cama, criados na geração com um id
  estável; ganham nome e entram no **censo** na adoção (ver
  [villagers-oficios-e-governacao.md §12](villagers-oficios-e-governacao.md)).
- Sino e golem. **Raids, gatos e golems** parecem depender dos pontos de interesse (camas, sino),
  que existem assim que os blocos existem; confirmar no spike.
- Opção de pôr uma vila-raiz perto do spawn.

## 7. Ordem de trabalho

1. **Spike de worldgen**: `StructureType` em Fabric e NeoForge, uma peça com receita + seed,
   teste de independência da ordem dos chunks (mesmo hash de blocos em ordens aleatórias), alcance
   das peças, terreno, raids e gatos com a nossa estrutura.
2. **Fatia vertical**: uma casa completa no worldgen e no construtor físico, a partir da mesma
   receita.
3. **Planta da vila no worldgen**: o planeador de lotes e ruas corre dentro do `findGenerationPoint`,
   só com o `SiteProbe`.
4. **Substituição**: `vanilla_villages` (`manter` | `substituir`), estrutura nas tags vanilla,
   paridade de loot e villagers, paletas por bioma.
5. **Idade e adoção**: idade por seed e posição, vila gerada já com o nível dela, adoção com estado
   coerente e censo.

## 8. Decisões

1. **Worldgen real ou fundação preguiçosa.** Por omissão: worldgen real.
2. **Mundos existentes.** Por omissão: `vanilla_villages = manter` nos mundos já criados (adotam-se
   as vanilla, como hoje) e `substituir` nos novos.
3. **Idade.** Por omissão: por seed e posição, com teto no nível de vila (cidades e capitais só
   crescendo em jogo).
