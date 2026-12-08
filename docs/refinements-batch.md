# Lote de fecho dos refinamentos (Fases 0–4)

Todos os refinamentos `[ ]` das Fases 0–4 de [roadmap.md](roadmap.md), por ordem de trabalho, antes da
Fase 5. Um lote = um PR contra `main`. A fonte de verdade de cada item continua a ser o roadmap
(marca-se lá); aqui só se ordena e se agrupa. Prioridade primeiro, depois dependências.

Itens já feitos em parte (R4.9, R2.35 e outros) voltam aqui só pelo que falta.

| Lote | Tema | Itens | Prioridade |
|------|------|-------|------------|
| 1 | Defesa estável | R3.2, R3.4, R3.7, R3.16 | P1 |
| 2 | Clérigo | R3.17, R3.18, R3.19, R3.21, R3.22 (R3.20 é decisão, só documentar) | P1 |
| 3 | Guardas visíveis e equipados | R3.26, R3.27, R3.29, R3.30, R3.32 | P1/P2 |
| 4 | Reparação e raids | R3.12, R3.5, R3.6, R3.11, R3.13 | P1/P2 |
| 5 | Cartógrafo e culturas | R1.11, R2.22, R1.8, R1.9 | P1/P2 |
| 6 | Mercado e tesouraria | R4.7, R4.8, R4.9 (resto), R4.10, R4.13, R4.11, R4.12 | P2/P3 |
| 7 | Contratos | R1.23, R1.24, R1.25, R1.39 | P2/P3 |
| 8 | Construção | R2.3, R2.4, R2.7, R2.8, R2.12, R2.15, R2.13, R2.14 | P2/P3 |
| 9 | Colónias | R2.27, R2.34, R2.36 | P2 |
| 10 | Defesa P2/P3 | R3.3, R3.8, R3.9, R3.14, R3.15, R3.33 | P2/P3 |
| 11 | Economia e operação da vila | R1.2, R1.4, R1.6, R1.13, R1.16 | P2 |
| 12 | Fundações e operação | R0.5, R0.6, R0.7, R0.10, R0.12, R0.14, R0.15, R0.16, R0.17 | P2/P3 |

## Lote P — playtest com fastgrowth (2026-12-06), antes do lote 4

O que o playtest mostrou e a causa no código. Cada ponto vira um item `RP.n`.

| Item | Queixa | Causa | Correção proposta |
|------|--------|-------|-------------------|
| RP.1 | Os arqueiros ficam sempre dentro da câmara | O ponto de reunião, a casa, o descanso e a trela dos guardas são o meio do lote da câmara (`DefenseScan.rally` → `TownHall.middle`); o sino também se muda para dentro (`moveBellInto`) | **Decidido:** os construtores erguem torres e postos de arqueiro, e cada arqueiro fica no seu posto. A reunião passa para a praça, à porta da câmara. A câmara serve só de abrigo à noite e no alarme |
| RP.2 | Uma obra num buraco de onde ninguém sai | O `LotPlanner` só mede a planura dentro do lote; não compara com o chão à volta nem confirma acesso; os caminhos só se traçam no fim e uma falha é ignorada | Recusar lotes cuja base fique mais de 1 bloco abaixo ou acima da borda à volta, ou cuja frente não tenha caminho (`Footpaths.plan`) até à rede da vila. Rampa ou degraus na frente quando a diferença é de 1–2 blocos |
| RP.3 | A muralha construída não se pode mudar para a vila crescer | A expansão é automática (redesenho de minuto a minuto, `takeDownLeftovers`), sem intervenção do jogador | Expansão planeada: a vila decide mover um troço quando já tem lotes ou casas encostados à muralha. O jogador pode marcar uma expansão (comando ou item) e a vila desmonta e volta a erguer esse troço com reembolso |
| RP.4 | O limite não cobre a vila toda | O contorno usa POIs a 48 blocos do sino (que está dentro da câmara) e os lotes do mod; as casas geradas pelo mundo não são lotes | Ler as peças da estrutura da aldeia gerada (`structure pieces`) e juntá-las ao contorno, com um raio à volta do centro geométrico da vila e não do sino |
| RP.5 | Os construtores constroem ao acaso e em sítios maus | A decisão é a mais urgente da lista; o lugar é o primeiro anel plano a partir do centro, igual para todos os tipos. Ninguém decide de facto | **Decidido:** só decidem o bibliotecário e o cartógrafo; os construtores apenas executam. O **bibliotecário** (o "presidente da câmara") decide se a obra é precisa e se há recursos; se faltarem, põe no mercado os itens mais pedidos. O **cartógrafo** (o "engenheiro") decide se o lugar é bom: livre, não bloqueado, não num buraco, com acesso, e se é preciso alargar a muralha para a obra caber |
| RP.6 | Muralhas só de madeira, em sítios errados e cheias de buracos | O estilo é escolhido pelo tier e nunca se melhora; colunas sobre caminhos, árvores ou telhados ficam por fazer e são buracos permanentes; só há portões nos 2 eixos que passam pelo sino; não há verificação de continuidade nos degraus | Melhorar o troço por fases (paliçada → pedra → tijolo) quando a vila sobe de tier e tem material. Portões onde os caminhos cruzam o anel. Colunas bloqueadas por árvores são limpas, e as que ficam sobre telhados são desviadas. Verificar que o anel fica fechado, também na diagonal e nos degraus |
| RP.7 | A câmara precisa dos ofícios que decidem | Os ofícios que decidem precisam de posto de trabalho | A câmara vem com atril, mesa de cartografia e suporte de poções (vanilla), para a vila ter bibliotecário, cartógrafo e clérigo |
| RP.8 | A muralha é feita "à burra" e atravessa casas (a linha vermelha passa por cima de uma casa; devia contorná-la pela verde) | Quem constrói a muralha é o cartógrafo vanilla (ou um desempregado), com a IA vanilla. O anel é desenhado sobre uma grelha e as colunas sobre telhados ou caminhos ficam por fazer | **Decidido:** a muralha passa a ser obra do **construtor** (o nosso ator, com IA toda nossa), como uma obra qualquer. O cartógrafo só a planeia. O traçado contorna os edifícios a uma distância fixa (nunca passa por cima nem encosta) e fecha-se em linha contínua |
| RP.9 | Villagers vanilla a trabalhar de noite | O fastgrowth e as obras mandavam cartógrafos, bibliotecários e desempregados trabalhar a qualquer hora | **Decidido:** só os nossos atores (construtor, guardas, clérigo) trabalham de noite. Nenhum villager vanilla trabalha fora das horas de trabalho, nem no fastgrowth. Os cartógrafos e bibliotecários vanilla deixam de construir: decidem |

Estado:
- **Parte 1 (#61):** RP.2, RP.7 e RP.9 feitos. RP.5 feito em parte: quem decide e onde (bibliotecário e cartógrafo, `placement`).
- **Parte 2:** RP.4, RP.8 e RP.6 feitos.
  - O contorno junta as peças da aldeia gerada e marca a borda inteira de cada lote e peça. A muralha guarda a margem de todos os edifícios. Com a muralha redesenhada a partir dos lotes, uma obra planeada fora dela alarga-a sozinha (fecha o RP.5).
  - Quem ergue a muralha e as pontes é o construtor (o nosso ator), a qualquer hora. Os cartógrafos vanilla deixam de construir.
  - Os portões ficam onde os caminhos cruzam o anel. Os 4 eixos só ficam abertos quando há menos de 2 caminhos a cruzar.
  - A paliçada é reconstruída em pedra e depois em tijolo quando a vila sobe de tier (o material antigo volta ao stock).
  - Uma coluna abaixo da vizinha numa encosta sobe até 2 blocos para nenhum mob saltar por cima.
- **Parte 3:** RP.3 e RP.1 feitos.
  - O jogador marca com `/citymustgrow wall expand` onde a muralha deve chegar. A muralha é redesenhada à volta da marca e o troço antigo é desmontado com reembolso. `wall clear` desfaz.
  - Com 8 habitantes, os construtores erguem torres de arqueiro na borda (uma por cada 16 habitantes). Cada arqueiro fica de dia no posto livre mais perto.
  - A reunião passa para a praça, à porta da câmara. A câmara fica como abrigo, à noite e no alarme.
  - Por fazer: no alarme os arqueiros saem do posto como os outros guardas; a marca é por comando e ainda não há item para isso.

Ordem: RP.2 → RP.7 → RP.5 + RP.9 (com o RP.2 lá dentro, como critério do cartógrafo) → RP.4 → RP.8 + RP.6 → RP.3 → RP.1. Tudo antes do lote 4, em vários PRs.

## Terceiro playtest (2026-12-08): a vila parou e não fez muros

Vila "Ribeira Alegre", junto a um rio, com fastgrowth, deixada a correr vários minutos.

| Item | Queixa | Causa (medida no save e no log) | Correção |
|------|--------|-------|----------|
| RT.1 | Os muros não são feitos | O construtor era trazido para o centro sempre que se afastava mais de 64 blocos (`LevelBuilders`). O vigia tinha marcado 3 postes de luz a 72–80 blocos. O construtor nunca lá chegava, os postes ficavam por acender para sempre e, como as candeias vêm antes da muralha, nenhuma coluna foi erguida (anel de 660 colunas, material em stock) | A trela passa a cobrir o terreno todo e a muralha (`BuilderLeash`, 192 blocos) e um construtor a meio de uma tarefa nunca é tirado dela. Um poste sem lugar por cima é esquecido em vez de prender o construtor |
| RT.2 | Os limites da vila continuam a ser um círculo à volta do centro | O `LotPlanner` só procurava lotes a 48 blocos do sino, e o cliente desenhava esse círculo. Com rio e lago à volta, o Armazém e o Mercado não cabiam. A vila dizia "falta material" (verdade só na primeira tentativa) e depois calava-se, a procurar o círculo inteiro de 3 em 3 segundos (16 ms, o dobro do orçamento) | O terreno segue a forma da vila (`Land`: 48 blocos do centro mais 32 à volta do que a vila tem, até 128). As casas contam no terreno todo. O cliente desenha a borda verdadeira. A vila diz que não tem lugar e só volta a procurar quando os lotes mudam ou passado um minuto |

Por fazer: as notícias da vila ainda só chegam a quem está a 48 blocos do centro; os trabalhadores vanilla continuam a ser procurados a 48 blocos; a muralha deixa de ser desenhada acima de 1600 colunas.

## Regras de trabalho

- Cada lote termina com build completo (`./gradlew build`, ambos os loaders) e PR com o que ficou por fazer.
- Item que precisa de desenho novo e não cabe no lote fica marcado "em parte" no roadmap, com o motivo.
- Dependências: R2.22 usa a R1.11 (cana → papel); R3.13 liga à reputação (R4.9); R1.24 liga ao R4.7.

## Estado

- [x] Lote P (playtest: RP.1–RP.9)  - [x] Lote 1 (R3.16 em parte: visão escalonada por fazer)  - [x] Lote 2 (R3.18/R3.19/R3.21 em parte)  - [x] Lote 3 (R3.26/R3.27/R3.29 em parte)  - [x] Lote 4 (R3.11 em parte)  - [x] Lote 5 (R2.22 simplificado: todas as vilas)  - [x] Lote 6 (R4.12 por decisão: o mercador é o nosso ator)
- [x] Lote 7 (R1.23 em parte: sem encantamentos, catálogo vanilla)  - [x] Lote 8 (R2.7 sem andaimes, R2.14 só degradação, R2.15 sem planeamento repartido)  - [ ] Lote 9  - [ ] Lote 10  - [ ] Lote 11  - [ ] Lote 12
