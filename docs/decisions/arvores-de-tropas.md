# Árvores de tropas

> Pedido (2026-12-18): "como não estamos mais presos aos villagers vanilla podemos ter uma explosão de
> possibilidades. Mais tipos de tropas, aldeões e profissões; o Mount and Blade por exemplo tem 1072
> tropas, podemos aumentar mais a diversidade do nosso sistema". Esta decisão trata das **tropas**; as
> profissões civis novas são outro trabalho, em paralelo.

Estado: **feito em parte** no ramo `feat/arvores-de-tropas` (ver §9). Revê o R3.26 (arquétipos em
rotação) e dá a "patente que sobe com o tempo de serviço" que lá faltava.

## 1. O que havia

- `GuardRecruitment.DEFAULT_ARCHETYPES`: guarda, arqueiro, guarda, pesado, em rotação pelo número de
  guardas; três personas fixas (`guard`, `archer`, `heavy_guard`), mais o vigia e o clérigo.
- Um soldado é um aldeão que toma o ofício (`Offices.enlist`): o mesmo corpo muda de persona; o ofício
  no censo é o id da persona.
- Os arqueiros das torres eram quem tinha a persona `archer`; o arco era o único tiro (`ActorBowGoal`).
- Skins por ofício (`ActorView.OUTFITS`, 8 pessoas cada), geradas pelo `tools/skinsmith`.

## 2. Culturas

Uma cultura por paisagem de vila (`Landscape`): todas as 12 paisagens têm dona. A vila é da cultura que
reclama a sua paisagem, senão a do `kin()` da paisagem, senão a das planícies.

| Cultura | Paisagens | Cores (principal / segunda) | Sabor | Tropas |
|---|---|---|---|---|
| Senhores do Desfiladeiro (`badlands`) | badlands | `#B5562A` / `#3A2A22` | machados e bestas pesadas; o Mestre Balesteiro da Mesa (besta de nível 6) | 18 |
| Gente das Dunas (`desert`) | desert | `#C8A050` / `#8E2A1E` | armadura leve, lanças e bestas; a Guarda do Sol (lança de nível 6) | 18 |
| Tribos da Selva (`jungle`) | jungle | `#2E7A4A` / `#D0A030` | escaramuçadores rápidos; a Sombra da Copa (escaramuça de nível 6) | 16 |
| Coroa das Planícies (`plains`) | plains, forest, cherry, coast | `#3C5A8C` / `#D8B040` | equilibrada; infantaria pesada e besteiros; o cavaleiro (a pé, por agora) no topo | 17 |
| Clãs da Savana (`savanna`) | savanna | `#A8803A` / `#4E6B2A` | lanças com escudo, armadura leve; o Lanceiro Muro-de-Espinhos (lança de nível 6) | 15 |
| Gente das Neves (`snowy`) | snowy | `#DCE4EC` / `#3E6A9A` | arqueiros rijos (mais vida); o Mestre do Arco Gélido; capuzes e mantos de pele | 15 |
| Gente do Pântano (`swamp`) | swamp | `#4A5A3A` / `#6A3E6E` | escaramuçadores com machados; o Espreitador do Lodo (escaramuça de nível 5) | 15 |
| Jarlados da Taiga (`taiga`) | taiga, mountain | `#2F4A32` / `#7A5230` | machados e infantaria pesada (mais vida); o Huscarle; capuzes e mantos de pele | 15 |
| **Total** | | | | **129** |

`data/citymustgrow/citymustgrow/culture/<cultura>.json`: `name`, `landscapes`, `recruit`, `founding`
(a guarnição fundadora, por ordem), `signature`, `mix` (pesos por linha), `aliases`, `primary`,
`secondary`.

## 3. A árvore

Como no Mount & Blade: **recruta** (nível 1, qualquer aldeão alistado) → **miliciano** (2) → ramos no
nível 3:

- **infantaria**: infante → homem de armas → sargento → elite da cultura (6);
- **haste** (lanças): lanceiro → piqueiro → lanceiro veterano (→ elite de haste nas culturas de lança);
- **arco**: caçador → arqueiro → arqueiro de arco longo (→ mestre nas culturas de arqueiros);
- **besta**, só onde a cultura a tem (planícies, dunas, desfiladeiro): besteiro → balesteiro → besteiro
  pesado (→ mestre no desfiladeiro);
- **escaramuça** (batedores, leves e rápidos: `movement_speed`): batedor → explorador (→ 5/6 no pântano
  e na selva).

Cada tropa: `data/citymustgrow/citymustgrow/troop/<cultura>/<nome>.json` com todos os campos de uma
persona (`name`, `equipment`, `max_health`, `attack_damage`, `scale`, `insignia`, `clothes_color`,
`movement_speed`) mais `tier`, `line`, `role` (`melee`/`ranged`), `upgrades_to`, `xp` (o que precisa para
subir) e `cost` (o que a vila paga para fazer um soldado nesta tropa: o equipamento).

Desde a fase 3 da decisão `forja-e-armas` (§14), um slot de `equipment` aceita um id de item ou uma
**arma nossa**: `"mainhand": {"weapon": {"family": "spear", "material": "poor_iron", "quality": "rusty"}}`.
As 93 tropas de corpo a corpo empunham armas nossas pelo nível (ferro pobre enferrujado nos recrutas,
aço temperado no topo); arcos, bestas e escudos continuam vanilla. As peças de cada arma são do
soldado (pela sua semente). `ShippedTroopsTest` verifica que o arsenal consegue fazer cada uma.

**Uma tropa é uma persona**: o id é `citymustgrow:troop/<cultura>/<nome>`, o mesmo que fica como ofício no
censo; `PersonaFiles.loadAll` carrega personas, tropas e culturas juntos, e `Personas.tree()` dá a
árvore (`core.defense.troop.TroopTree`). `Offices`, `LevelDefense`, o censo e o painel continuam a
funcionar com ids de persona.

**Saves antigos**: as personas `guard`, `archer` e `heavy_guard` continuam a carregar (os corpos que já
as têm não mudam) e são *aliases* de tropas das planícies (infante, arqueiro, homem de armas): ganham
experiência e sobem pela árvore das planícies.

**Senhores do Desfiladeiro** — fundadora: Infante do Desfiladeiro, Besteiro do Desfiladeiro, Infante do Desfiladeiro; marca: Mestre Balesteiro da Mesa
- recruta: Recruta do Desfiladeiro (1)
- milícia: Miliciano do Desfiladeiro (2)
- infantaria: Infante do Desfiladeiro (3) → Homem de Armas do Desfiladeiro (4) → Sargento do Desfiladeiro (5) → Senhor da Mesa (6)
- haste: Lanceiro do Desfiladeiro (3) → Piqueiro do Desfiladeiro (4) → Lanceiro Veterano do Desfiladeiro (5)
- arco: Caçador do Desfiladeiro (3) → Arqueiro do Desfiladeiro (4) → Arqueiro de Arco Longo do Desfiladeiro (5)
- besta: Besteiro do Desfiladeiro (3) → Balesteiro do Desfiladeiro (4) → Besteiro Pesado do Desfiladeiro (5) → Mestre Balesteiro da Mesa (6)
- escaramuça: Batedor do Desfiladeiro (3) → Explorador do Desfiladeiro (4)

**Gente das Dunas** — fundadora: Lanceiro das Dunas, Besteiro das Dunas, Lanceiro das Dunas; marca: Guarda do Sol
- recruta: Recruta das Dunas (1)
- milícia: Miliciano das Dunas (2)
- infantaria: Infante das Dunas (3) → Homem de Armas das Dunas (4) → Sargento das Dunas (5) → Mestre de Lâminas das Dunas (6)
- haste: Lanceiro das Dunas (3) → Piqueiro das Dunas (4) → Lanceiro Veterano das Dunas (5) → Guarda do Sol (6)
- arco: Caçador das Dunas (3) → Arqueiro das Dunas (4) → Arqueiro de Arco Longo das Dunas (5)
- besta: Besteiro das Dunas (3) → Balesteiro das Dunas (4) → Besteiro Pesado das Dunas (5)
- escaramuça: Batedor das Dunas (3) → Explorador das Dunas (4)

**Tribos da Selva** — fundadora: Batedor da Selva, Caçador da Selva, Infante da Selva; marca: Sombra da Copa
- recruta: Recruta da Selva (1)
- milícia: Miliciano da Selva (2)
- infantaria: Infante da Selva (3) → Homem de Armas da Selva (4) → Sargento da Selva (5) → Guerreiro Jaguar (6)
- haste: Lanceiro da Selva (3) → Piqueiro da Selva (4) → Lanceiro Veterano da Selva (5)
- arco: Caçador da Selva (3) → Arqueiro da Selva (4) → Arqueiro de Arco Longo da Selva (5)
- escaramuça: Batedor da Selva (3) → Explorador da Selva (4) → Corredor das Lianas (5) → Sombra da Copa (6)

**Coroa das Planícies** — fundadora: Infante das Planícies, Caçador das Planícies, Infante das Planícies; marca: Cavaleiro
- recruta: Recruta das Planícies (1)
- milícia: Miliciano das Planícies (2)
- infantaria: Infante das Planícies (3) → Homem de Armas das Planícies (4) → Sargento das Planícies (5) → Cavaleiro (6)
- haste: Lanceiro das Planícies (3) → Piqueiro das Planícies (4) → Lanceiro Veterano das Planícies (5)
- arco: Caçador das Planícies (3) → Arqueiro das Planícies (4) → Arqueiro de Arco Longo das Planícies (5)
- besta: Besteiro das Planícies (3) → Balesteiro das Planícies (4) → Besteiro Pesado das Planícies (5)
- escaramuça: Batedor das Planícies (3) → Explorador das Planícies (4)

**Clãs da Savana** — fundadora: Lanceiro da Savana, Caçador da Savana, Lanceiro da Savana; marca: Lanceiro Muro-de-Espinhos
- recruta: Recruta da Savana (1)
- milícia: Miliciano da Savana (2)
- infantaria: Infante da Savana (3) → Homem de Armas da Savana (4) → Sargento da Savana (5) → Guarda do Leão (6)
- haste: Lanceiro da Savana (3) → Piqueiro da Savana (4) → Lanceiro Veterano da Savana (5) → Lanceiro Muro-de-Espinhos (6)
- arco: Caçador da Savana (3) → Arqueiro da Savana (4) → Arqueiro de Arco Longo da Savana (5)
- escaramuça: Batedor da Savana (3) → Explorador da Savana (4)

**Gente das Neves** — fundadora: Caçador das Neves, Infante das Neves, Caçador das Neves; marca: Mestre do Arco Gélido
- recruta: Recruta das Neves (1)
- milícia: Miliciano das Neves (2)
- infantaria: Infante das Neves (3) → Homem de Armas das Neves (4) → Sargento das Neves (5) → Guardião da Geada (6)
- haste: Lanceiro das Neves (3) → Piqueiro das Neves (4) → Lanceiro Veterano das Neves (5)
- arco: Caçador das Neves (3) → Arqueiro das Neves (4) → Arqueiro de Arco Longo das Neves (5) → Mestre do Arco Gélido (6)
- escaramuça: Batedor das Neves (3) → Explorador das Neves (4)

**Gente do Pântano** — fundadora: Infante do Pântano, Caçador do Pântano, Batedor do Pântano; marca: Espreitador do Lodo
- recruta: Recruta do Pântano (1)
- milícia: Miliciano do Pântano (2)
- infantaria: Infante do Pântano (3) → Homem de Armas do Pântano (4) → Sargento do Pântano (5) → Campeão do Lodo (6)
- haste: Lanceiro do Pântano (3) → Piqueiro do Pântano (4) → Lanceiro Veterano do Pântano (5)
- arco: Caçador do Pântano (3) → Arqueiro do Pântano (4) → Arqueiro de Arco Longo do Pântano (5)
- escaramuça: Batedor do Pântano (3) → Explorador do Pântano (4) → Espreitador do Lodo (5)

**Jarlados da Taiga** — fundadora: Infante da Taiga, Caçador da Taiga, Infante da Taiga; marca: Huscarle
- recruta: Recruta da Taiga (1)
- milícia: Miliciano da Taiga (2)
- infantaria: Infante da Taiga (3) → Homem de Armas da Taiga (4) → Sargento da Taiga (5) → Huscarle (6)
- haste: Lanceiro da Taiga (3) → Piqueiro da Taiga (4) → Lanceiro Veterano da Taiga (5)
- arco: Caçador da Taiga (3) → Arqueiro da Taiga (4) → Arqueiro de Arco Longo da Taiga (5) → Mestre Monteiro (6)
- escaramuça: Batedor da Taiga (3) → Explorador da Taiga (4)

## 4. Experiência e promoções

- **Experiência** (`core.defense.troop.Experience`): por morte, `5 + vida máxima da ameaça / 2` (zombie 15,
  ravager 55); por dia de serviço 10; mais 10 por dia se a vila tem mesa do estratega (treino). Dias sem
  ninguém a ver contam no máximo 3 de uma vez.
- Guarda-se por **corpo** (`TroopsSavedData`, `citymustgrow_troops.dat`): o corpo é o mesmo de aldeão a
  soldado e de volta, por isso é da pessoa. *Ajuste ao pedido*: pedia-se por `InhabitantId`; o UUID do
  corpo serve igual e cobre também soldados fora do censo (emprestados, de debug).
- **Promoção** (`Upgrades`): no dia seguinte, fora de perigo, cada soldado com a experiência da sua tropa
  passa à seguinte se a vila pagar do stock o `cost` da nova tropa, **tudo ou nada** (couro, ferro, arcos,
  cordel, esmeraldas por nível). Sobra experiência para a próxima.
- **Ramo**: o que o jogador escolheu para esse soldado no painel; senão o que falta mais à guarnição face
  aos pesos `mix` da cultura (o deserto quer lanças 3 para 1, a neve arqueiros 4 para 1).
- O mesmo corpo toma a persona nova (equipamento, vida, nome "<nome>, <tropa> de <vila>"); o ofício no
  censo segue (`Census.changeOffice`).

## 5. Recrutamento

- Um soldado novo é **recruta da cultura** da vila.
- A **guarnição fundadora** entra no nível 3 (a vila nova não fica indefesa): nas planícies infante,
  caçador, infante (o que os testes de defesa já esperavam: dois soldados e um arqueiro).
- Um data pack sem tropas, ou que dê a sua própria `guard_persona`, volta à rotação antiga (R3.26).

## 6. Skins

`python -m skinsmith troops <assets>/textures/entity/people` desenha uma roupa por tropa **a partir do
data pack** (é a lista): `people/troop/<cultura>/<nome>_<0..3>.png`, 4 pessoas (2 homens, 2 mulheres).
Cores da cultura no tabardo e nas orlas; gibão acolchoado na milícia; cota e tabardo do nível 3; placas
com peitos de ferro; riscas de patente na manga esquerda (uma por nível acima da milícia); toucado pela
cultura nos níveis baixos (lenço no deserto, savana, selva e desfiladeiro; capuz de pele na taiga e na
neve), depois coifa, chapéu de ferro, elmo, elmo fechado com crista; aljava para quem atira, manto para
os batedores. 516 PNG, ~2,4 MB. `ActorView.outfitOf` aceita `troop/<cultura>/<nome>`; o cliente cai na
skin do guarda se um data pack trouxer uma tropa sem skins. Um teste (`ShippedTroopsTest`) exige que as
skins e as tropas batam certo, uma a uma.

![Tropas das planícies](img/tropas-planicies.png)

## 7. Painel da guarnição

Cada soldado mostra a tropa, o nível e `xp/próximo` (ou "pronto a subir", "topo da linha"); com vários
ramos, um botão percorre-os ("A aldeia escolhe" → ramo 1 → … → de volta). Pede `GarrisonBranch`
(cliente → servidor; o servidor confirma que o jogador está junto da mesa da vila e que o ramo é da
tropa) e o painel volta atualizado. `GarrisonPanel.Guard` ganhou `tier`, `xp`, `next`, `branches`,
`chosen`: protocolo **25**.

## 8. Revisão

| Proposta | Decisão | Porquê |
|---|---|---|
| Uma cultura por paisagem (planícies, deserto, savana, taiga, neve, + pântano, selva, desfiladeiro) | 8 culturas; floresta, cerejeiras e costa são das planícies, montanha da taiga | As 12 paisagens existem; 8 chegam para sabores distintos sem árvores repetidas |
| ~15–20 tropas por cultura, 100+ no total | 15–18, **129** | Linhas comuns + extras por sabor |
| Linha de apoio (batedor/vigia, médico/clérigo) | Escaramuça (batedor, explorador) na árvore; vigia e clérigo ficam ofícios à parte | O vigia e o clérigo são reconhecidos pelo id da persona (`ClericWard`, `Census.hasCleric`, `LevelDefense.SPOTTER`); um clérigo que sobe e deixa de curar seria um erro. Ver §10 |
| Tropas a cavalo se der | Montadas no mundo (campo `mount`, ver §11) | O Cavaleiro (ferro) e os Exploradores das Planícies e da Savana (couro) aparecem montados no cartão, Censo e Guarnição (decisão ui-kit, «Figuras») e andam, patrulham e combatem a cavalo |
| Árvore de mercenários a esmeraldas | Por fazer | Opcional; precisa de quem os contrate (taberna?) |
| Experiência por `InhabitantId` | Por UUID do corpo | O corpo é o mesmo toda a vida; serve também soldados fora do censo |
| Escolha de ramo no painel | Feito, `GarrisonBranch` | — |
| Arqueiros das torres = persona `archer` | = quem traz arco ou besta | Qualquer atirador de qualquer cultura vai às torres |
| Bestas | Os atores disparam bestas (25 ticks a armar, flecha mais rápida e rasa) | O `ActorBowGoal` só conhecia o arco |
| Lanças | Itens de lança do 1.21.11 (`*_spear`) em combate corpo a corpo comum | O golpe simples serve; o ataque de investida fica por ver |
| Escudo nos besteiros | Sem escudo | `guardWithShield` levantava o escudo em vez de disparar |

## 9. Feito

- `core.defense.troop`: `Troop`, `TroopLine`, `Culture`, `TroopTree` (cultura por paisagem, aliases,
  ramos, validação: alvos existem, sobem um nível, sem ciclos, custos, linhas obrigatórias, tudo
  alcançável do recruta), `Experience`, `Upgrades` (pagar tudo ou nada).
- `PersonaFiles.loadAll`, `Personas.tree()`, `Persona.movementSpeed`.
- `LevelDefense`: recruta/guarnição fundadora da cultura, experiência por mortes e dias, promoções
  diárias (`upgrade(Village)`), escolha de ramo (`choose`), `nextTroop`.
- `TroopsSavedData`; `Garrisons`/`GarrisonPanel`/`GarrisonScreen`/`GarrisonBranch`; protocolo 25.
- `Actor`: bestas, `holdsRangedWeapon`, `movement_speed` da persona.
- Skins: `tools/skinsmith/skinsmith/troops.py` + `townsfolk.draw_person` (toucados, orlas, riscas de
  patente, cota nas pernas), sem mudar as skins da gente.
- Dados gerados uma vez por `tools/troops/scaffold.py` (a tabela das culturas); depois os JSON mandam.
- Testes: `TroopTreeTest` (core), `ShippedTroopsTest` (common: árvores inteiras, contagens, paisagens,
  papéis, nomes nas duas línguas, skins), `PeopleSkinsTest`, `VillagePayloadsTest`, testes do skinsmith,
  GameTests `a_recruit_with_enough_experience_is_upgraded_when_the_village_pays`,
  `a_desert_villages_recruit_wears_the_desert_cultures_troop`, `the_players_branch_choice_is_honoured`;
  `a_found_village_gets_its_garrison` espera agora as tropas das planícies.

## 10. Decisões em aberto (com predefinição)

1. **Cavalaria.** Predefinição: linha `cavalry` (e arqueiros montados nas planícies e na savana) quando
   os atores souberem montar cavalos da vila. Já nos dados: o campo `mount` de uma persona ou tropa
   (`{"entity": "minecraft:horse", "armor": "minecraft:iron_horse_armor"}`, `Steed`) diz em que vai;
   por agora só os ecrãs o mostram (Cavaleiro, Exploradores das Planícies e da Savana).
2. **Mercenários.** Predefinição: uma árvore sem cultura (`troop/mercenary/*`) contratada a esmeraldas
   numa taberna/mesa, que não conta como população da vila (vêm de fora) — contra a regra "atores são
   população"; por isso fica à espera de decisão do jogador sobre gente de fora.
3. **Vigia e clérigo como tropas.** Predefinição: dar-lhes papel (`role: spotter|cleric`) nos dados e
   reconhecê-los pelo papel em vez do id; depois linhas de apoio com níveis (vigia → batedor-mor; clérigo
   → médico de campanha).
4. **Alvos de treino.** Predefinição: um alvo (bloco `target`) na vila dá +5 xp/dia a quem treina lá,
   além da mesa.
5. **Custos.** Predefinição: os da tabela (couro no nível 2, ferro e couro/arcos/cordel no 3–4,
   esmeraldas no 5–6). Ajustar depois de um playtest: uma vila pobre fica com recrutas.
6. **Experiência ao dispensar.** Predefinição: fica com o corpo (veterano que volta a alistar-se sobe
   depressa); um soldado morto deixa uma entrada que não faz mal.

## 11. Cavaleiros montados no mundo

> Pedido (2026-12-19): "um cavaleiro aparece como figura 3D em cima de um cavalo equipado com as suas
> armas"; e a promessa seguinte: os cavaleiros montam mesmo no mundo, cavalaria ao jeito do Mount & Blade.

Estado: **feito** no ramo `feat/cavaleiros-montados` (depois do PR #182).

**O cavalo.** Quem tem `mount` na persona ou tropa (Cavaleiro, Exploradores) recebe o seu cavalo na
primeira vez que pensa no mundo (alistado, promovido, criado por debug ou carregado de um save antigo):
um cavalo vanilla do tipo de `mount.entity`, domado, selado, com a armadura de `mount.armor`, persistente,
com a etiqueta `citymustgrow.troop_steed`; o dono vanilla do cavalo é o soldado e o soldado guarda o UUID
do cavalo (ligação gravada nos dois sentidos). Cavalo de guerra com números fixos (vida 30, velocidade
0,3), não os do acaso vanilla. Sela e armadura nunca caem (probabilidade de queda 0): matar o cavalo de
um soldado não dá armadura de ferro. Um corpo sem IA (`NoAI`, as figuras dos testes) não recebe cavalo.

**Quem guia.** O vanilla já faz o essencial: um mob que vai como primeiro passageiro de outro mob é o
passageiro que manda (`Mob#getControllingPassenger`), e `Mob#getNavigation`/`getMoveControl` do cavaleiro
devolvem as do cavalo; o cavalo larga os seus próprios objetivos de movimento (`updateControlFlags`).
Assim as ordens da defesa (`GuardCommands`: ronda, posto, reunião, perseguir), o passeio e o ataque
corpo a corpo andam com o caminho do cavalo (do tamanho do cavalo) sem tocar em nada disso. O alcance do
golpe já conta a caixa do cavalo (`Mob#getAttackBoundingBox`). Acrescenta-se só uma **carga**: um golpe
dado com o cavalo a trote soma +2 de dano, a galope +4 (`Charge`, pela velocidade do cavalo nesse tick).

**Apear e montar** (`core.defense.cavalry.Saddle`, uma tabela de regras, a primeira que serve decide),
avaliado a cada 10 ticks por soldado montável:

| Situação | Decisão |
|---|---|
| A persona já não tem montada e há cavalo | o cavalo volta às cavalariças (sai do mundo) |
| Nunca teve cavalo | recebe-o (vem com a tropa, sem custo) |
| O cavalo morreu ou desapareceu | a pé; a aldeia substitui-o mais tarde (abaixo) |
| A cavalo, a dormir/abrigado | apeia |
| A cavalo, o cavalo não chega aonde o dever o chama (ordens ou alvo) mas a pé chega-se, ou a cabeça do cavaleiro bate num teto à frente | apeia ali e o cavalo fica preso nesse sítio |
| A cavalo, só a passear e o cavalo não chega lá | larga o passeio, fica montado |
| A pé, com o caminho para o destino só a pé (porta, buraco de 1, escadas da torre, casa) | fica a pé |
| A pé, cavalo ao lado, e já passou o tempo de assentar | monta |
| A pé, cavalo vivo por perto e que lhe chega | vai ter com o cavalo (e o cavalo vem ter com ele) |
| Cavalo num pedaço do mundo por carregar | espera, nunca faz outro |

"Chegar" é o caminho vanilla dar `canReach()`: o do cavalo (1,4 de largo) não passa portas nem
buracos de 1, o do soldado a pé sim. Um caminho do cavalo que fica curto só conta como "só a pé" quando
o cavalo já chegou ao fim dele e ficou entre 3 e 8 blocos do destino (uma parede ou porta pelo meio);
mais longe, o cavalo só não planeou tão longe (vê um número limitado de passos) e segue, a planear de
novo pelo caminho; mais perto, chegou (como as ordens da defesa contam, 2,5).

**Um soldado alto passa portas.** Achado pelo teste da porta: o corpo de um ator é o do aldeão (1,95)
vezes a escala da persona, e qualquer escala acima de 1,025 dava mais de 2 blocos — o pathfinding
conta então 3 blocos de altura livre e **nenhum soldado** (1,03 a 1,15) passava uma porta, nem a pé; e
um cavaleiro de 0,67 de largo ficava encostado à folha aberta da porta (3/16 do bloco). O corpo para agora
em 1,99 de altura e 0,6 de largo, o de um jogador (`Actor.DOORWAY`, `Actor.SHOULDERS`); o desenho continua
do tamanho da persona. Há 3 s de assentamento entre apear e voltar a montar (e vice-versa),
para não andar a subir e descer à porta. O cavalo deixado fica preso num raio de 4 blocos de onde ficou
(`setHomeTo`) e não foge.

**Substituição.** Cavalo morto: um dia de jogo depois, a aldeia do soldado paga **3 esmeraldas e 16 de
trigo** do stock (tudo ou nada, como as promoções) e o cavalo novo, arreado como a tropa manda, chega das
cavalariças para junto do cavaleiro. Sem stock tenta outra vez no dia seguinte; um soldado sem aldeia
(debug) fica a pé. Esmeraldas e trigo porque são o que todas as aldeias têm desde a fundação (40 e 80).

**Jogadores.** Ninguém monta, prende com trela, abre o inventário, alimenta ou dá nome a um cavalo de
um soldado: a interação é recusada (mensagem "Este cavalo é de …"), nos dois loaders, pelo mesmo gancho
de interação que abre o cartão.

**Morte e saída do ofício.** Soldado morto, dispensado ou de tropa sem montada: o cavalo vai-se (fumo,
como um despawn). Se o cavalo estiver num pedaço por carregar, fica numa lista própria
(`SteedsSavedData`, `citymustgrow_steeds.dat`) e sai do mundo quando esse pedaço carregar.

**Saves.** A cavalo, o vanilla grava o cavaleiro dentro do cavalo (`Passengers`): carregam juntos. A pé,
cada um no seu pedaço; o soldado só dá o cavalo por perdido quando o pedaço onde o viu pela última vez
tem as entidades carregadas e o cavalo não está lá — nunca há dois cavalos depois de recarregar.

![O cavaleiro no mundo, no seu cavalo em ferro](img/cavaleiro-montado-no-mundo.png)
![O cartão do mesmo cavaleiro: o mesmo cavalo](img/cavaleiro-montado-no-cartao.png)

Por fazer: estábulos construídos (o cavalo preso a uma vedação do estábulo da aldeia), arqueiros a
cavalo a disparar em movimento, a linha `cavalry` na árvore (§10.1).
