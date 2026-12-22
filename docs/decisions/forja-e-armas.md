# Forja e armas: armas por peças, fabricadas passo a passo

Estado: decisão tomada, implementação por fases (§10). Branch `feat/forja-e-armas`, sobre
`feat/sistema-de-itens`.

> Pedido: "As nossas armas estão uma tristeza." Variedade quase interminável de armas medievais
> **realistas** (Mount & Blade: Warband e Bannerlord como modelos), fabricadas por um **processo**
> que o jogador e os aldeões seguem (não uma crafting table), com interações dentro e fora do ecrã,
> e abas próprias no criativo. Os escudos: X formatos base, variados pelos estandartes de fação.

## 1. O que isto casa

| Sistema que já existe | Como entra |
|---|---|
| Árvores de tropas (129 tropas, 8 culturas, `troop/<cultura>/*.json`) | hoje usam `minecraft:iron_sword` e afins; passam a pedir uma **arma nossa** por família, material e qualidade (§7) |
| Ofícios próprios (`OwnProfession`, postos de trabalho nossos) | novo ofício **ferreiro de armas**, com as estações da forja como postos (§5) |
| Economia da vila (cadeias de produção, stock) | o ferreiro consome ferro e carvão do stock e produz armas; a guarnição paga o kit das promoções com elas (§7) |
| Culturas (cores heráldicas) | variantes culturais das peças e o estandarte nos escudos (§6) |
| `tools/itemsmith` (ícone, equipado, 3D, no boneco) | desenha as peças em camadas e mostra qualquer combinação sem abrir o jogo (§8) |
| Kit de UI | a bancada do armeiro (montagem) |

## 2. A arma é uma receita, não um item

Um só item por classe de porte, e a arma em si é **dados no stack**:

- Itens: `citymustgrow:weapon` (corpo a corpo), mais tarde `ranged_weapon` e `shield`.
- Componente de dados `citymustgrow:weapon` no stack: `{family, head, guard, grip, pommel,
  material, quality, maker, variation}`. Os atributos (dano, velocidade, alcance, peso,
  durabilidade) **calculam-se** das peças (core, puro, testável) e são escritos no stack como
  `ItemAttributeModifiers`, nome e descrição. Nada de milhares de itens registados.
- Tudo em data pack:
  - `weapon_part/<slot>/<id>.json`: slot (`head`, `guard`, `grip`, `pommel`), família(s) que
    aceita, etiquetas (`heavy_head`, `two_hand_shaft`, …), massa (g), comprimento (cm), tipo de
    dano e multiplicadores, e a camada de textura;
  - `weapon_family/<id>.json`: que slots tem, porte (1 mão, 2 mãos, híbrida, haste), perícia;
  - `weapon_material/<id>.json`: ferro pobre, ferro forjado, aço, aço temperado, bronze… (dureza,
    massa, durabilidade, cor da tinta);
  - `weapon_quality/<id>.json`: enferrujada, rachada, comum, equilibrada, temperada, obra-prima.

### Famílias (primeira leva)

Espada de uma mão, espada bastarda (híbrida), espada de duas mãos, facalhão/messer, machado de uma
mão, machado de duas mãos, maça, martelo de guerra, lança, pique, alabarda/podão, adaga. Mais tarde:
arcos, bestas e arremesso (as pontas de flecha são peças: bodkin, larga, romba).

### Realismo (regras, não gosto)

- **Compatibilidade por etiquetas**: uma cabeça pesada exige haste de duas mãos; uma lâmina de
  espada não entra numa haste de lança. Combinação inválida não se monta.
- **Massa e equilíbrio**: massa total = soma das peças × material. O ponto de equilíbrio calcula-se
  das massas e posições; longe da guarda, a arma fica mais lenta. O pomo existe para isto.
  Limites históricos por família (espada de uma mão 0,9–1,3 kg; longa 1,2–1,7 kg; montante até
  3,2 kg): fora deles a combinação é recusada.
- **Variação de feitura**: `variation` (semente) mexe ±5–10% no comprimento e na massa. Duas
  espadas do mesmo desenho nunca são iguais.
- **Sem fantasia**: perfis tirados das tipologias históricas (Oakeshott para espadas; cabeças de
  haste reais: alabarda, podão, glaive, partisan, pique). Referência de formas, épocas e medidas:
  a lista de armas medievais da Wikipédia (<https://en.wikipedia.org/wiki/List_of_medieval_weapons>);
  as fotografias servem só de referência ao desenhar, não entram no repositório.

## 3. Tipos de dano

Três, como no Mount & Blade, sobre a armadura vanilla (sem sistema de combate novo):

| Tipo | Contra armadura | Extra |
|---|---|---|
| Corte | dano cheio em alvo sem armadura; a armadura conta por inteiro | machados: dano a dobrar no escudo e desativam-no |
| Perfuração | ignora parte da armadura (por defeito 35%) | lanças: mais alcance |
| Concussão | ignora mais armadura (50%), menos dano base | mais recuo; um aldeão/soldado nosso cai **inconsciente** em vez de morrer (fica para a fase 4) |

Implementação: um `DamageType` por tipo (data pack) e um ponto único que aplica o golpe da arma.

## 4. O fabrico (jogador)

Uma cadeia de estações, cada uma um bloco nosso com entidade de bloco. Passos fora do ecrã sempre
que possível; ecrã só na montagem.

| # | Estação | O que se faz | Interação |
|---|---|---|---|
| 1 | **Forno de fundição** (bloomery) | minério/sucata + carvão → lupa de ferro; o fole sobe o calor | no mundo: carregar, acender, dar ao fole (clique) |
| 2 | **Forja** (fornalha de carvão) | aquecer lingote ou lupa → **metal ao rubro** | no mundo: pousar com clique, ver a cor mudar, tirar com a **tenaz** |
| 3 | **Bigorna do armeiro** | martelar o metal ao rubro até à forma de uma **peça** (lâmina, cabeça de machado…) | no mundo: escolher o molde (clique na bigorna vazia roda os moldes), bater com o **martelo**; cada golpe avança, golpe com o metal frio estraga |
| 4 | **Tina de têmpera** | mergulhar a peça quente | no mundo: a altura certa (cor do metal) dá melhor qualidade; cedo ou tarde de mais, pior |
| 5 | **Mó** | afiar lâminas | no mundo: segurar clique; afiar de mais gasta |
| 6 | **Bancada do armeiro** | montar cabeça + guarda + punho/haste + pomo | **ecrã** (kit de UI): escolhe peças, vê atributos e avisos de equilíbrio antes de montar |

- **Metal ao rubro** é um estado no stack (componente `heat`, com o tick em que arrefece): fora da
  forja arrefece; queima a mão sem tenaz.
- **Qualidade** sai do processo: golpes certos, têmpera na altura certa e afiação dão `equilibrada`
  a `obra-prima`; erros dão `rachada`. Não é sorteio puro: perícia do jogador conta.
- Guardas, punhos e pomos menores fazem-se na bigorna (metal) ou por receita simples (madeira,
  couro), para a cadeia não ser cansativa em tudo.
- As armas vanilla continuam a existir; as nossas são melhores e mais variadas.

## 5. O fabrico (aldeões)

- Ofício novo `weaponsmith` (ferreiro de armas) em `OwnProfession`, com a **bigorna do armeiro**
  como posto de trabalho; a oficina (família nova no `WorkshopGenerator`: **forja**) tem as seis
  estações.
- O ferreiro **segue os mesmos passos, à vista**: vai à forja, espera o metal, leva-o à bigorna,
  martela (animação e som), tempera, afia, monta. Um passo de cada vez, com tempos próprios
  (`RoutineGoal`/trabalho do ofício); o resultado entra no stock da vila.
- O que ele faz decide-se pela procura: o que a guarnição precisa para as promoções (família e
  material pelo nível da tropa), depois o que se vende.
- Offline (simulação) é uma cadeia de produção comum (ferro + carvão → arma), sem passos.
- O jogador pode usar as estações da oficina da vila se a vila o deixar (boa fama), e o ferreiro
  vende peças e armas (as ofertas do ofício).

## 6. Escudos

- Formatos base (6): redondo, lágrima (kite), triangular (heater), pavês, vime, broquel. Cada um
  com cobertura, durabilidade, peso e se serve a cavalo.
- Camadas: base (tábuas, vime, couro, metal) + **estandarte da fação/cultura** (cores e símbolo, as
  cores heráldicas da cultura da vila) + reforço (borda e umbo: couro cru, ferro, latão = nível).
- As tábuas à vista, como no escudo vanilla; proporções vanilla (decisão `itens-do-mod.md` §4.1).

## 7. Quem usa o quê

- `troop/*.json`: o campo `equipment.mainhand` passa a aceitar
  `{"weapon": {"family": "arming_sword", "material": "iron", "quality": "common"}}` além de um id de
  item. As peças escolhem-se pela cultura e por uma semente do soldado: milícia com ferro pobre e
  qualidade gasta, elite com aço e peças ornadas.
- Promoção de uma tropa: o kit pede a arma ao stock da vila; sem ela, paga em ferro como hoje (para
  as vilas sem ferreiro não ficarem presas).
- Saves antigos e data packs sem armas nossas: continuam com o item vanilla.

## 8. Arte e pré-visualização

- Ícone: **camadas por peça** (uma textura 16x16 por peça, desenhadas pelo `itemsmith`), compostas
  pelo modelo de item do 1.21.4+: `minecraft:composite` de `minecraft:select` sobre as *strings* de
  `custom_model_data` (uma por slot), tingidas pelo material (`tints` de `custom_model_data`).
  Confirmado no jarro do 1.21.11 que `select` e `tints` existem (`items/leather_helmet.json`).
  O ícone é sempre 16x16; o que é mais comprido que uma espada é maior **na mão**, como a lança
  vanilla (§15).
- As silhuetas das cabeças seguem os objetos reais da lista de armas medievais da Wikipédia
  (<https://en.wikipedia.org/wiki/List_of_medieval_weapons>): antes de desenhar uma família, abrir a
  fotografia e depois comparar a folha com ela.
- `itemsmith`: `weapon FAMÍLIA --head … --guard … --grip … --pommel … --material …` compõe e mostra
  qualquer combinação (ícone, 3D e no boneco); `weapons --sheet` mostra uma folha de combinações
  para revisão.

## 9. Abas do criativo

Abas próprias (nos dois loaders), em vez de espalhar pelos separadores vanilla:

| Aba | Conteúdo |
|---|---|
| City Must Grow: Vila | mapa do reino, mesas e postos da vila, contratos |
| City Must Grow: Forja | estações da forja, ferramentas (martelo, tenaz), metais, peças |
| City Must Grow: Armas | uma amostra de cada família × material (montadas), escudos |
| City Must Grow: Vestes | Veste de Peregrino e futuros conjuntos |

## 10. Fases

| Fase | O quê | PR |
|---|---|---|
| 1 | Abas do criativo; modelo da arma no core (peças, materiais, qualidade, regras, atributos); item `weapon` com o componente; data pack da primeira leva; ícones por camadas (itemsmith + modelo composto); tipos de dano | primeira |
| 2 | Estações da forja e o processo do jogador (§4): metal ao rubro, martelar, temperar, afiar, bancada com ecrã | segunda |
| 3 | Ferreiro de armas aldeão a seguir o processo, oficina da forja, economia, tropas com as nossas armas (§5, §7) | terceira |
| 4 | Escudos por formato + estandarte; armas à distância por peças; inconsciência por concussão | quarta |

## 11. Decisões em aberto (com o default escolhido)

| Questão | Default |
|---|---|
| As armas vanilla desaparecem? | Não. Ficam; as tropas é que passam às nossas (fase 3). |
| Época | Séculos XI–XV misturados por cultura (planície mais tardia, neve e taiga mais antigas). |
| O ferreiro aldeão fabrica à vista ou só pela economia? | À vista quando há jogador perto (entidade carregada); pela cadeia de produção quando não. |
| Quanta perícia do jogador pesa na qualidade? | Muito: o processo decide dois terços, o material um terço. |
| Combate novo (direções de golpe, estamina)? | Não nesta decisão: só tipos de dano sobre o combate vanilla. |

## 12. Feito na fase 1

- **Core** (`core.weapon`): `Part`, `Family`, `Material`, `Quality`, `WeaponRecipe`, `WeaponStats`,
  `Armoury` (regras do §2 e `refusals`, que diz **porquê** uma combinação é recusada) e `HitRules`
  (todos os números dos tipos de dano num só registo).
- **Data pack**: 12 famílias, 89 peças (48 cabeças, 11 guardas, 20 punhos/hastes, 10 pomos),
  6 materiais (inclui aço caldeado), 6 qualidades. O id de uma peça é o nome do ficheiro.
  **23 640 receitas válidas** (famílias x peças que cabem x materiais x qualidades), contadas pelas
  próprias regras em `ShippedWeaponsTest`. As famílias de haste e de cabo têm poucas combinações
  (pique 8, machado de duas mãos 6, por material): só cabeça x haste.
- **Item** `citymustgrow:weapon` com o componente `citymustgrow:weapon` (persistente e sincronizado).
  `WeaponItem.stack` escreve atributos (dano, velocidade, alcance por `entity_interaction_range`,
  recuo na concussão), durabilidade, nome, descrição, `custom_model_data` e o tipo de dano.
- **Tipos de dano**: `damage_type/{cut,pierce,blunt}.json` e um só ponto, `WeaponItem.getAttackDamageBonus`.
- **Abas**: Vila, Forja, Armas, Vestes e Mercadorias, nos dois loaders, a partir de uma só lista
  (`common.item.CreativeTabs`, um fornecedor de conteúdo por aba). **Tudo o que o mod regista está
  numa aba nossa e em nenhuma vanilla**: as ferramentas (mapa, placa de identidade, Mão do
  cartógrafo, carta do Direito de Reinar, mestre da caravana) em Vila; os arcos, dardos, escudos e
  armas de ferro da primeira vaga em Armas, a seguir à amostra da forja; os bens de luxo, a
  escritura de cavalo e um exemplar de cada livro em Mercadorias. O GameTest
  `every_item_of_the_mod_is_on_its_own_pages_and_on_none_of_vanillas` reconstrói todas as abas do
  jogo e falha se um item nosso ficar de fora das nossas ou aparecer numa de outro espaço de nomes.
- **Ícones**: `itemsmith weapon` e `itemsmith weapons` (camadas, modelos e `items/weapon.json`).
- **Testes**: `ArmouryTest` e `HitRulesTest` (core), `ShippedWeaponsTest` (common: data pack, contagens,
  cada peça com textura, modelo, caso no modelo composto e nomes nas duas línguas), dois GameTests
  (`a_weapon_is_a_recipe_on_a_stack_with_all_it_comes_to`, `a_thrust_goes_through_armour_that_turns_a_cut`)
  e `tests/test_weapons.py` no itemsmith.

Factos corrigidos e desvios:

- Esquema real do modelo de item (visto nas classes do 1.21.11): `{"type": "minecraft:composite",
  "models": [...]}`; cada um `{"type": "minecraft:select", "property": "minecraft:custom_model_data",
  "index": n, "cases": [{"when": "...", "model": {...}}], "fallback": {"type": "minecraft:empty"}}`;
  tinta `{"type": "minecraft:custom_model_data", "index": 0, "default": -1}`.
- **Molduras**: uma peça desenha-se por *moldura* e a *string* de cada slot é `moldura/peça`.
  Todas têm ícone a 16x16; na mão, `longsword` tem 24x24 e `pole` e `spear` 32x32 (§15). As
  cabeças de haste escrevem-se como polígonos nos eixos da própria arma (ao longo da haste e para o
  lado do gume).
- **Armadura ignorada = dano a mais**, calculado da armadura do alvo em `Item.getAttackDamageBonus`
  (sem mixin, igual nos dois loaders, para jogadores e mobs). O GameTest confirma que o resultado é
  o da armadura reduzida (35% e 50%). É uma aproximação: outro efeito que escale o golpe entre os
  dois passos altera o resultado.
- O nome vai em `item_name` (não `custom_name`, que apareceria em itálico como item renomeado).
- O tipo de dano escreve-se no stack como chave; depois de gravado ou enviado volta como *holder* do
  registo (o mesmo tipo, mas o componente deixa de ser igual byte a byte: dois stacks da mesma
  receita, um novo e um carregado, não empilham; as armas não empilham de qualquer modo).
- Os limites de massa verificam-se na arma nominal; a variação de feitura (±7,5%) aplica-se depois e
  só à cabeça (comprimento e massa).
- O dano a dobrar do machado no escudo é desgaste extra aplicado ao escudo levantado; desativá-lo é
  do componente vanilla `weapon` do stack.
- Peças acrescentadas a partir da referência: acha de armas (pollaxe) e fauchard na família da
  alabarda, francisca no machado de uma mão, ponta de lança de cavaleiro na lança e no pique.

Por fazer (fase 1):

- **Nada foi visto dentro do jogo** (regra: só testes sem janela): o modelo composto, as tintas e as
  abas do criativo estão verificados contra as classes do jogo e por testes de ficheiros, não num
  cliente a correr. É a primeira coisa a ver com `runClientGameTest` quando o utilizador o pedir.
- O machado a desativar um escudo levantado não tem GameTest (só se verifica que o stack leva o
  componente); o desgaste a dobrar do escudo não está testado.
- Ícones que ainda se leem mal: o martelo de Lucerna (uma cruz), a francisca (pouco distinta do
  machado barbado), e o machado dinamarquês e o de galloglass, quase iguais entre si. No boneco, uma
  alabarda aparece do tamanho de uma espada (o boneco segura o ícone, não a arma à escala).
- O **mangual** (flail) da referência pede uma família nova (cabeça presa por corrente): não feito.
- Armas de duas mãos e de haste: só atributo e descrição, sem bloquear a outra mão.
- A aba Forja só tinha o forno de carvão; a fase 2 encheu-a (§13).
- Num cliente ligado a um servidor dedicado, a aba Armas lê os ficheiros do próprio mod
  (`Armouries.shipped`), não os data packs do servidor; a leitura está testada a partir de pastas
  (`ShippedWeaponsTest`), não de dentro do jar.

## 13. Feito na fase 2

O processo do jogador (§4), de minério a arma, com as seis estações. Cada passo é um método do lado
do servidor em `common.forge.Stations` que recebe o nível e a posição e **não precisa de jogador**
(`load`, `light`, `pump`, `collect`, `stoke`, `place`, `take`, `template`, `strike`, `fill`,
`quench`, `grind`, `assemble`); os cliques do jogador (`Stations.use`) chamam esses mesmos métodos,
e o ferreiro aldeão da fase 3 chama-os também. Cada passo responde com um `Step` (feito ou não, a
chave da frase, o que entrega), e a frase aparece na barra de ação.

- **Core** (`core.weapon`): `Heat` (o stack guarda só o tick em que fica frio; a temperatura é função
  desse tick: perde 1 grau por tick fora do fogo, ganha 5 na forja acesa, teto 1200; faixas `cold`
  < 300, `warm`, `red` ≥ 650, `white` ≥ 1000) e `Forging` (o que cada peça pede em golpes e metal,
  o registo do trabalho `Work`, a qualidade, a qualidade da arma montada, e que famílias se
  conseguem obter inteiras).
- **Dados**: `citymustgrow/forging/rules.json` (gramas por unidade de metal e por golpe, mínimo e
  máximo de golpes, peças ditas à mão em `parts`, que itens são que metal em `metals`, o ponto certo
  da mó). Lido pelo mesmo *reload* das armas.
- **Itens**: `weapon_part`, `workpiece`, `iron_bloom` (os três são `MetalItem` e levam o componente
  `citymustgrow:piece`: peça, material, qualidade, metal, golpes a quente e a frio, têmpera, afiação;
  quentes levam `citymustgrow:heat`), `smiths_hammer` e `smiths_tongs` (384 usos). O ícone de uma
  peça é a camada que a arma já usa (`items/weapon_part.json`, um `select` sobre `custom_model_data`);
  o metal em obra e a lupa tingem-se pelo material e, quentes, pela cor do calor.
- **Blocos**: um só bloco (`StationBlock`) e uma só entidade de bloco (`StationBlockEntity`, tipo
  `citymustgrow:forge_station`) para as seis estações (`Station`), com `lit` e `holding` no estado.
  Modelos só com texturas vanilla, gerados por `tools/itemsmith/itemsmith/forge.py` (também os ícones,
  receitas, *loot* e etiquetas).
- **Bancada**: menu `ArmourersBenchMenu` (em `protocol`, sem pacote nosso: os números e as recusas vão
  nos dados sincronizados do menu) e ecrã `ArmourersBenchScreen` no kit de UI.
- **Aba Forja**: forno de carvão, as seis estações, martelo, tenaz, uma lupa e um metal em obra de cada
  material, e todas as peças.

### Interações, estação a estação (mão principal)

| Estação | Clique direito com… | Faz |
|---|---|---|
| Forno de fundição | minério de ferro (bruto ou em bloco de minério) | carrega (até 4) |
| | carvão vegetal ou mineral | carrega combustível (um por minério) |
| | pederneira | acende; trabalha 60 s sozinho |
| | mão vazia, aceso | **fole**: 2 s de tiragem por clique (até 6 s acumulados), trabalho a triplicar, chamas |
| | mão vazia ou tenaz, com lupas prontas | tira as lupas, ainda ao rubro (1,5 por minério) |
| Forja | carvão | combustível (80 s cada, até 4) |
| | pederneira | acende |
| | lupa, lingote de ferro ou cobre, metal em obra, peça de metal | pousa (vê-se a barra sobre as brasas) |
| | mão vazia ou tenaz | tira; sem tenaz no inventário, metal ao rubro queima a mão |
| Bigorna do armeiro | metal em obra, lupa ou lingote | pousa; um segundo, do mesmo metal e ambos ao rubro, **caldeia-se** (soma o metal) |
| | tenaz, ou mão vazia agachado | roda o **molde** entre as peças para que o metal chega |
| | martelo | **golpe**: a quente avança, a frio deixa uma falha (seis estilhaçam a peça); o último deixa a peça em bruto |
| | mão vazia | tira |
| Tina de têmpera | balde de água | enche |
| | peça forjada quente | tempera: ao rubro, certa; ao branco, quebradiça; já a arrefecer, mole; fria, nada (volta à forja) |
| Mó de afiar | peça com gume, fria | uma passagem por clique (segurar o botão repete): 6 a 10 dão gume, mais gastam |
| Bancada do armeiro | qualquer coisa | abre o ecrã: quatro ranhuras (cabeça, guarda, punho/haste, pomo), a arma à direita, os números ou os motivos da recusa ao meio, `>` roda a família quando a cabeça serve a várias |

- **Qualidade**: `Forging.quality` sobre o registo do trabalho: dois terços o processo (golpes a quente
  sobre o total, a têmpera, o gume), um terço o material (pela dureza). Quatro falhas, ou têmpera ao
  branco numa peça com falhas, dão `rachada`; sem a têmpera certa não passa de `equilibrada`.
  A arma montada: média das peças na escada de qualidades, a cabeça a contar três vezes; cabeça
  rachada, arma rachada. O material da arma é o da cabeça.
- **Metal do forno**: sem fole dá ferro pobre; com fole em 20% da queima, ferro forjado; em 60%, aço.
- **Peças de madeira e couro** (os 20 punhos e hastes): receitas simples sem forma, em `recipe/part/`.
- **Calor no inventário**: o item atualiza a sua faixa (frase na descrição: "Ao rubro", "A arrefecer",
  "Frio") e, sem tenaz no inventário, queima meio coração a cada 2 s enquanto estiver ao rubro.

### Desvios do §4

- **O metal quente não se vê por um renderer de entidade de bloco**: vê-se pelo estado `holding` (uma
  barra no modelo, brilhante se a forja arde) e por partículas. Um renderer em 1.21.11 (estados de
  renderização) não se podia verificar sem abrir o jogo.
- **Um bloco e uma entidade de bloco para as seis estações**, em vez de seis classes: menos código de
  registo nos dois loaders; a tina, a mó e a bancada não têm entidade de bloco.
- **A mó** não usa a duração de uso de um item: segurar o clique direito num bloco repete o uso de 4
  em 4 ticks, e cada uso é uma passagem. Afiar de mais custa qualidade (as peças não têm durabilidade).
- **A tenaz** não é a mão que tira: basta trazê-la no inventário (gasta-se a cada peça quente tirada).
- **O molde** roda-se com a tenaz na mão ou agachado de mão vazia (agachado com um item na mão o jogo
  não chama o bloco); o martelo bate com clique **direito** (o esquerdo partiria o bloco).
- **O que se forja diz-se por regra** (massa da peça) com exceções em `rules.json`, não peça a peça.
- A mó chama-se `grinding_wheel` (o `grindstone` vanilla fica como está).
- As peças quentes dentro de um baú não atualizam a frase do calor até voltarem a um inventário de jogador.

### Por fazer (fase 2)

- **Nada foi visto dentro do jogo**: os modelos dos blocos, o ecrã da bancada e os ícones das peças só
  foram compilados e verificados por testes de ficheiros; os quatro ícones novos (martelo, tenaz, lupa,
  barra) foram vistos na folha do itemsmith. Ver com `runClientGameTest` quando o utilizador pedir.
- O NeoForge só foi compilado; os GameTests correram no Fabric.
- Sem renderer para a peça sobre a forja e a bigorna (ver desvios); sem animação do fole.
- Aço caldeado, aço temperado e bronze só existem no criativo (o cobre dá "bronze" na forja, sem liga).
- Sucata (armas e ferramentas velhas) no forno de fundição: não feito.
- As peças não têm receita de livro nem guia além das frases da barra de ação e das descrições.
- Os cliques do jogador têm GameTest (`a_players_clicks_take_metal_from_the_forge_to_a_sharpened_part`:
  forja, bigorna, tina e mó com itens na mão de um jogador falso); os cliques no forno de fundição só
  estão testados pelos métodos do servidor.

## 14. Feito na fase 3

### Tropas com as nossas armas (§7)

- `equipment.<slot>` de uma persona ou tropa aceita um id de item (como sempre) **ou**
  `{"weapon": {"family": ..., "material": ..., "quality": ...}}` (`quality` omitida = `common`).
  No código: `core.weapon.Arming` (família, material, qualidade) e `Persona.arms` ao lado de
  `Persona.equipment`; `PersonaFiles` lê as duas formas no mesmo campo e volta a escrevê-las iguais.
- **As peças são de cada soldado**: `Arming.recipe(armoury, seed)` escolhe uma das combinações válidas
  pela semente do corpo (UUID e id da tropa), sempre a mesma para o mesmo soldado; a mesma semente dá
  a variação de feitura. Aceita uma lista de peças preferidas (o gosto de uma cultura), ainda sem
  dados que a preencham: hoje é só a semente.
- Sem a arma no data pack (família ou material retirados), o soldado fica com uma espada de ferro
  vanilla; data packs e saves com ids de item continuam a funcionar sem alteração.
- **Migração** das 93 tropas de corpo a corpo (das 129; as 36 de arco e besta ficam como estavam, e os
  escudos também), pelo script `tools/troops/arm.py` (idempotente):

| Nível | Material | Qualidade | Tinha espada | Tinha machado | Tinha lança |
|---|---|---|---|---|---|
| 1 (recruta) | ferro pobre | enferrujada | facalhão | (não há) | lança |
| 2 (milícia) | ferro pobre | comum | facalhão | (não há) | lança |
| 3 | ferro forjado | comum | facalhão | machado de uma mão | lança |
| 4 | ferro forjado | equilibrada | espada de uma mão | machado de uma mão | pique (com escudo: lança) |
| 5 | aço | equilibrada | espada de uma mão | machado de uma mão | alabarda (com escudo: lança) |
| 6 | aço | temperada | espada de uma mão | machado de uma mão | alabarda (com escudo: lança) |

  A linha não decide nada por si: decide o que a tropa já empunhava e se a outra mão tem escudo.
- **Os soldados combatem com elas**: o `MeleeAttackGoal` do `Actor` chama `Mob.doHurtTarget`, que passa
  por `WeaponItem.getAttackDamageBonus`. Provado em jogo (`a_soldier_armed_with_a_weapon_of_ours_fights_with_it`):
  um recruta do deserto tem o item `citymustgrow:weapon` com a receita certa, o golpe num alvo de
  armadura 20 tira o que a perfuração manda (e não o que a armadura vanilla deixaria), e mata um husk.

### Promoções e o arsenal (§7)

- `Upgrades.upgrade(..., armed)`: se o arsenal da vila tem uma arma que serve a tropa nova (mesma
  família e material; a qualidade é a que o ferreiro conseguiu, escolhe-se a melhor), o kit paga-se
  **sem o ferro da arma** (`Upgrades.WEAPON_IRON` = 2 lingotes), a arma sai do arsenal uma vez e o
  soldado fica com **essa receita** na mão. Sem arma que sirva, paga o `cost` inteiro como sempre e
  fica com a arma da sua semente: uma vila sem ferreiro não fica presa.
- `LevelDefense.wanted(vila)` é o que a guarnição pede ao ferreiro, e é dado ao `SmithWork` por
  dimensão: primeiro a arma da próxima promoção de cada soldado (o ramo escolhido pelo jogador, senão o
  primeiro com arma nossa), o mais perto de subir primeiro; depois uma de cada tropa atual, de reserva.

### O ferreiro de armas segue o processo, à vista (§5)

- **Ofício: o `weaponsmith` vanilla, não um ofício novo** (desvio do §5). A família de oficinas
  `forge` já existia (`Workshop.FORGE`: ferramenteiro, armeiro no grau 2, armeiro de armaduras no 3), o
  posto do armeiro é a mó vanilla e a cadeia `forge_swords` já era dele. Um ofício novo duplicava o
  posto, a oficina e a resposta em `need/trades.json`.
- **A oficina tem as estações** (`Designs.Forge`): a fornalha vanilla, a bigorna vanilla e o caldeirão
  do pátio passaram a ser a nossa forja, a bigorna do armeiro e a tina de têmpera (em todos os graus);
  do grau 2 em diante (o do armeiro) há uma mó de afiar e uma bancada do armeiro encostadas à casa, do
  outro lado do sítio onde o ferreiro fica de pé. As estações **não são postos de trabalho** (sem POI):
  a oficina continua com um posto por ofício (mesa de ferraria, mó vanilla, alto-forno). O caldeirão
  que lá estava era, sem querer, um posto de curtidor: saiu. Roles novos no fim do enum
  (`SMITHS_FORGE`, `SMITHS_ANVIL`, `QUENCH_TUB`, `GRINDING_WHEEL`, `ARMOURERS_BENCH`), custos em
  `material_cost/own_workstations.json`. Nenhum *golden* mudou (não há *goldens* da forja) e a lista de
  edifícios e as respostas das necessidades ficaram iguais. **Sem forno de fundição no pátio.**
- `common.smith.SmithWork` (um passo por tick, chamado por `SmithGoal` do `Actor` nas horas de
  trabalho do `DayPlan`, prioridade acima da rotina) faz **um trabalho de cada vez**, cada passo pelo
  mesmo método de `Stations` que o clique do jogador usa:

| # | Etapa | O que faz | Tempo |
|---|---|---|---|
| 0 | encomenda | escolhe a arma (`SmithOrders.next`), paga ferro e carvão do stock da vila de uma vez (tudo ou nada), fica com o metal na mão | imediato |
| 1 | `HEAT` | vai à forja; se está apagada, `stoke` + `light`; `place`; fica de tenaz na mão até o metal chegar ao calor do seu nível (730 graus o aprendiz, 950 o mestre); `take` | até cerca de 190 ticks (5 graus por tick) |
| 2 | `FORGE` | leva o metal ao rubro **na mão** até à bigorna; `place`, `template` (a cabeça da encomenda); de martelo na mão, `strike` com balanço do braço e som | um golpe a cada 40 ticks (nível 1), 33, 25, 18, 10 (nível 5) |
| 3 | `QUENCH` | `take` da bigorna, vai à tina (`fill` se está seca), `quench` | um gesto |
| 4 | `GRIND` | na mó, `grind` | uma passagem a cada 8 ticks; 8 passagens do nível 3 para cima, 2 ou 4 abaixo |
| 5 | `ASSEMBLE` | na bancada, `Stations.assemble` (a mesma fábrica do menu, sem ecrã) com a cabeça forjada e os acessórios da encomenda; a arma entra no arsenal da vila | um gesto |

- **O nível está no registo do trabalho, não num sorteio** (`core.weapon.SmithOrders`), e a qualidade
  sai do mesmo `Forging.quality` que a de um jogador:
  - o aprendiz tira o metal cedo de mais e bate devagar: ao segundo golpe já não está ao rubro. Dá até
    2 golpes a frio (nível 1; 1 no nível 2; nenhum do 3 em diante) antes de o levar de volta ao fogo;
  - do nível 3 em diante, uma peça que já não está ao rubro volta à forja antes da tina; abaixo disso é
    temperada como está (têmpera mole);
  - o aprendiz pára a mó antes do gume;
  - os acessórios que não forja (guarda, punho ou haste, pomo) saem com a qualidade do nível: comum
    (1 e 2), equilibrada (3 e 4), temperada (5).
- **Porque a lança do mestre saía `common`** (pergunta da primeira entrega): uma cabeça perfeita em
  ferro forjado só chega a `balanced` (o material vale um terço e o ferro forjado dá 0,32 nesse terço),
  e a média com uma haste `common`, arredondada para baixo, dava `common`. Não era a interrupção. Com
  os acessórios pelo nível, o mestre faz uma lança `balanced` e o aprendiz `common`, e em aço o mestre
  chega a `tempered`: testado no core (`SmithOrdersTest`) e em jogo (dois GameTests, nível 5 e nível 1).
- **Interrupção**: o trabalho fica gravado a cada etapa (`ArmourySavedData.Job`: ferreiro, vila, a
  receita encomendada, a etapa, e a peça enquanto está na mão). A peça está numa estação **ou** na mão,
  nunca nas duas. De noite, com ordens da defesa ou com o corpo descarregado, o trabalho espera.
- **Nunca fica preso**: sem as cinco estações (forja, bigorna, tina, mó, bancada) a 8 blocos do posto
  não começa trabalho nenhum e fica na rotina normal. Uma etapa que passe de 1200 ticks de trabalho, ou
  um erro, **termina o trabalho por baixo**: a arma já paga é entregue com qualidade comum. Uma peça
  estilhaçada na bigorna perde-se, como a de um jogador.
- **Procura** (`SmithOrders.next`): a primeira necessidade da guarnição que nenhuma arma do arsenal
  serve (cada arma serve uma), depois até 2 armas para venda (lança e facalhão de ferro forjado).
- **Custo** (`SmithOrders.cost`): o metal da cabeça em lingotes de ferro, mais um se a família tem
  guarda ou pomo; carvão pelo material (ferro pobre 1, ferro forjado 2, aço 3).

### O arsenal da vila

O stock da vila conta bens por id e não distingue uma arma de outra. As armas feitas ficam em
`ArmourySavedData` (`citymustgrow_armoury.dat`, por dimensão): uma lista de receitas por vila, mais os
trabalhos em curso. Codec tolerante: saves antigos começam com o arsenal vazio e entradas que já não
se leem são saltadas.

### Sem ninguém a ver (cadeia abstrata)

- Cadeia nova `chain/forge_weapons.json` (armeiro, oficina `forge`): 2 lingotes de ferro + 1 carvão
  vegetal → 1 `citymustgrow:weapon` **como contagem no stock**. A simulação do core não mudou e os
  *goldens* também não.
- Quando a vila é observada (`LevelCrafting.observe`), `SmithWork.takeIn` passa essas contagens para o
  arsenal como as armas que o ferreiro teria recebido de encomenda (a guarnição primeiro, depois as
  duas para venda), de qualidade comum. O que ninguém pede fica como contagem no stock.

### Vendas

`SmithWares`: além das ofertas vanilla do ofício, o armeiro oferece em cada nível uma arma nossa (um
stack verdadeiro, com receita e as suas próprias peças) e uma peça:

| Nível | Arma | Esmeraldas | Peça |
|---|---|---|---|
| 1 | facalhão de ferro pobre, comum | 4 | ponta de lança em folha |
| 2 | lança de ferro forjado, comum | 7 | cabeça de machado barbado |
| 3 | espada de uma mão de ferro forjado, equilibrada | 12 | guarda em cruz |
| 4 | alabarda de aço, equilibrada | 20 | pomo em roda |
| 5 | espada de uma mão de aço, temperada | 32 | lâmina tipo XII |

Como todas as ofertas, só chegam ao jogador com `trading.vanilla` ligado.

### Desvios

- Ofício vanilla em vez de `OwnProfession` (acima).
- O ferreiro forja **só a cabeça**; guarda, punho e pomo saem da bancada (o ferro deles é pago no
  custo) com a qualidade do seu nível.
- O material da encomenda não vem de um forno de fundição: o ferreiro trabalha os lingotes do stock no
  metal pedido e paga a diferença em carvão.
- A tenaz e o martelo aparecem na mão do ferreiro, não se gastam do stock.
- A cadeia `forge_swords` (espadas de ferro vanilla) **ficou**, ao lado da nova: outras partes do mod
  ainda contam com `iron_sword` no stock (pedidos, a persona `guard` antiga). O armeiro gasta ferro nas
  duas.
- As vendas são uma tabela no código (`SmithWares.LEVELS`), não um ficheiro de dados: as ofertas por
  dados (`OwnTrades`) substituem as vanilla do ofício em vez de se juntarem a elas.
- As armas da cadeia abstrata são sempre `common`, seja qual for o nível do ferreiro.

### Por fazer (fase 3)

- Com o ferreiro à vista **e** a cadeia abstrata a correr no mesmo dia, a vila recebe armas das duas
  (ambas pagas em ferro e carvão: não há duplicação, há mais produção). Falta a cadeia ceder quando o
  ferreiro trabalhou nas estações.
- A cadeia abstrata não conhece a procura: continua a gastar ferro mesmo com o arsenal cheio, e o
  excedente acumula como contagem `citymustgrow:weapon` no stock (como já acontecia com `iron_sword`).
- O arsenal não aparece no painel da guarnição (sem alteração de protocolo).
- O jogador ainda não usa as estações da oficina "se a vila o deixar": hoje usa-as sem regra de fama.
- Preferências de peças por cultura: o gancho existe (`Arming.recipe(..., preferred)`), sem dados.
- Forno de fundição no pátio do grau mais alto: não feito.
- O NeoForge só foi compilado. Nada foi visto dentro do jogo (regra: só testes sem janela): a oficina
  com as estações foi construída e verificada em GameTest, não olhada.

## 15. A arte refeita ao jeito do vanilla (2026-12-21)

Feedback do jogador, com capturas lado a lado: «o Mine tem este outline que o deixa mais bonito, e o
vanilla é muito mais estilizado e bonito que o nosso, mesmo o nosso tendo mais píxeis»; «as nossas
armas estão limitadas ao tamanho da hotbar, mesmo o vanilla tendo armas maiores». As camadas eram
pintadas com cinzentos escolhidos à mão, sem contorno, e as armas de haste tinham textura 32x32 num
modelo do tamanho de uma espada: grão mais fino que o do jogo e nenhum tamanho a mais na mão.

| Questão | Decisão | Porquê |
|---|---|---|
| O que é uma peça | uma **forma**: as células do seu miolo numa moldura | a tinta deixa de ser de cada peça; é uma só, a do vanilla |
| Contorno | a silhueta é o miolo **e as células à volta**; aberta para cima ou para a esquerda leva o contorno claro, para baixo ou para a direita o escuro | é como a espada vanilla é feita: uma lâmina de três dentro de um contorno de dois tons |
| Cores | lidas das texturas do vanilla: os cinzentos da espada de ferro, os castanhos do pau, e para os outros punhos as paletas do couro, da trela, do carvão e das tábuas de bétula e carvalho escuro | nada colorido à mão; um teste garante que nenhuma camada tem uma cor que não exista nessas texturas |
| Prova | a lâmina atravessada tem **as cinco cores da espada de ferro vanilla pela mesma ordem**, e a haste as três do pau | é um teste (`test_a_blade_is_vanillas_blade_across`), não uma impressão |
| Grão | todo o ícone tem 16x16 | o do jogo; mais píxeis não deram mais beleza |
| Tamanho na mão | o que é mais comprido que uma espada tem um *sprite* maior **com o mesmo grão**: espadas de mão e meia e montantes 24x24 (o punho da espada vanilla esticado 1,5x), hastes e lanças 32x32 sob o modelo `minecraft:item/spear_in_hand` do próprio vanilla | é o que o vanilla faz com a lança (`items/iron_spear.json`): ícone onde se mostra um ícone, o *sprite* grande em cada mão |
| Cores dos materiais | mais claras: o aço passa a ser o ferro vanilla (o gume fica branco) | a tinta multiplica; com o aço a `#D3D8DE` nenhuma arma chegava ao brilho de uma espada de ferro |
| Cabeças no ícone | desenhadas mais pequenas antes do contorno (`HEAD_SCALE` no `weapons.py`, por moldura e tela) | o contorno tem a mesma espessura no ícone e no *sprite* grande; sem isto uma alabarda a 16x16 é um borrão |
| Pega das hastes | o modelo da lança vanilla fecha a mão na célula (17, 18) do *sprite* de 32: a haste passa **nua** por aí e continua para trás, como a da lança de ferro | as alabardas acabavam a haste no meio do *sprite*, onde está a mão: o jogador segurava-as pela lâmina |
| Proporção das hastes | a cabeça é a ponta curta: cerca de um quarto do comprimento, como a da lança de ferro vanilla (8 células em 32); o resto é haste | havia lâminas mais compridas do que o cabo (bardiche, glaive, fauchard) |
| Machados de duas mãos no ícone | a cabeça que assenta atravessada no topo da haste é desenhada maior no ícone (`ACROSS_SCALE`) | um machado lê-se pela largura da lâmina; à escala das alabardas ficava um nó |

As formas das cabeças continuam a ser as nossas (os perfis históricos do §8); o vanilla não tem
alabardas nem martelos de guerra de onde as cortar. O que passou a ser do vanilla é tudo o resto: o
contorno, as cores, o grão, o tamanho na mão e o modelo que as segura.

![Os ícones, uma família por linha](img/armas-icones.png)
![Os sprites como se seguram, ao mesmo grão; o quadrado vermelho é onde a mão fecha](img/armas-na-mao.png)
![No jogo: espada de ferro vanilla, as nossas de uma mão, machado de ferro vanilla](img/armas-nos-suportes-uma-mao.png)
![No jogo: lança de ferro vanilla, as nossas longas, tridente vanilla](img/armas-nos-suportes-longas.png)
![Primeira pessoa: espada vanilla, espada de armas, montante; lança vanilla, lança, alabarda](img/armas-primeira-pessoa.png)
![As abas Forja e Armas no criativo](img/armas-no-criativo.png)

Por fazer:

- As armas de ferro da primeira vaga (`arming_sword`, `pike`…) continuam com a arte antiga, até
  passarem para este sistema.
- Os ícones das peças soltas na aba Forja usam a camada no sítio em que fica na arma (um pomo é um
  ponto ao canto); deviam estar centrados.
- A alabarda na primeira pessoa ocupa bastante do canto: o modelo da lança vanilla foi pensado para
  uma ponta fina.

## 16. Lanças em riste (2026-12-22)

Feedback do jogador: «as lanças vanilla podem ser colocadas para a frente, as nossas não».

| Questão | Decisão | Porquê |
|---|---|---|
| Quais | as armas de **haste que estocam**: `WeaponStats.levelled()` = pega `pole` e dano `pierce` (lanças, piques e as alabardas de ponta) | uma alabarda que corta brande-se e a estocada de uma espada é um golpe de braço; nenhuma é levada por uma corrida |
| Como | a arma leva os componentes da **lança de ferro vanilla**, copiados dela: `kinetic_weapon` (a carga que fere pela velocidade) e `use_effects` (não abranda quem a leva em riste) | nenhum número inventado; o botão de usar põe-na para a frente e a animação é a do vanilla |
| Golpe | estoca em vez de brandir (`swing_animation` STAB), com a duração que as armas da primeira vaga já usavam (`WeaponItem.stab`, agora um só sítio) | |
| Alcance | a arma diz o seu alcance (`attack_range`: o do braço mais o dela, o mesmo de antes para o jogador) | quem carrega com ela é perguntado pelo alcance, e só o jogador tem o atributo do braço: **um monstro que apanhasse uma lança nossa e a pusesse em riste parava o servidor** (`Can't find attribute minecraft:entity_interaction_range`). O teste da carga usa um mob de propósito |

O dano da carga é o do vanilla (a base de quem ataca mais a velocidade relativa); a perfuração de
armadura das nossas regras de golpe não entra, porque o vanilla não pergunta ao item nesse caminho.

![Em riste: a lança de ferro vanilla e a nossa, em terceira e primeira pessoa](img/lancas-em-riste.png)

## O teto de qualidade e o grau de ferreiro

Uma arma feita por um jogador não passava de `balanced`: os punhos e hastes da mesa de trabalho são
sempre `common` e a montagem arredonda para baixo. Desde a decisão [aprendizes](aprendizes.md) as
guarnições que não se forjam saem na bancada conforme o grau de ferreiro de quem monta
(`SmithsCraft.fittings`: sem ofício e aprendiz `common`, oficial `balanced`, mestre `tempered`;
`Stations.assemble(..., rank)`). Quem não é ferreiro fica como estava; a espada de aço sem falhas de
um mestre chega a `tempered`. O livro «O Homem à Forja» ainda descreve o teto antigo (por atualizar).
