# Conteúdo por data pack

Toda a economia e as regras das vilas vêm de data packs. O próprio mod traz o conteúdo por
omissão como data pack embutido; qualquer data pack pode **acrescentar**, **substituir**
(mesmo id) ou **desativar** (substituir por outro valor) cada entrada. Recarrega com `/reload`.

Os ids vêm do caminho do ficheiro: `data/<namespace>/citymustgrow/<tipo>/<nome>.json` dá o id
`<namespace>:<nome>`.

## Empregos — `citymustgrow/job/`

```json
// data/minecraft/citymustgrow/job/farmer.json  ->  minecraft:farmer
{ "weight": 0.5, "yields": { "minecraft:bread": 1.0, "minecraft:carrot": 2.0 } }
```

- `weight` (≥ 0): fatia da população que este emprego recebe (relativa aos outros).
- `yields`: recursos produzidos por trabalhador por dia (frações são arredondadas de forma
  estocástica e determinística).

## Comida — `citymustgrow/food/`

```json
// data/minecraft/citymustgrow/food/bread.json  ->  minecraft:bread
{ "nutrition": 4 }
```

Cada villager precisa de 2 pontos por dia. Come primeiro o alimento menos nutritivo.

## Regras — `citymustgrow/rule/`

```json
// data/citymustgrow/citymustgrow/rule/famine.json  ->  citymustgrow:famine
{
  "format": 1,
  "when": "food_days < 2",
  "priority": 10,
  "cooldown": 1,
  "do": [
    { "type": "citymustgrow:adjust_job_weight", "job": "minecraft:farmer", "factor": 3, "days": 2 }
  ]
}
```

- `when`: condição na linguagem de regras (ver `architecture.md`).
- `priority` (defeito 0): maior aplica-se por último e ganha.
- `cooldown` (dias, defeito 0).
- `format` (defeito 1): ficheiros de um formato mais novo do que o suportado são recusados.

Ações disponíveis:

| `type` | Campos | Efeito |
|---|---|---|
| `citymustgrow:adjust_job_weight` | `job`, `factor`, `days` | Multiplica o peso do emprego durante `days` dias |

## Erros

- JSON ou condição inválidos: o ficheiro é ignorado e o erro aparece no log com a coluna
  (`expected a number, a metric or '(' but input ended at column 13 in 'population >'`).
- Regra que lê uma métrica que não existe: ignorada, com
  `rule <id> reads unknown metrics: <nomes>` no log.
- O resto do conteúdo carrega na mesma.
- `/citymustgrow debug content` mostra o que está ativo.

> O formato ainda é **interno** (pode mudar entre versões 0.x). Quando for público, terá
> versionamento e compatibilidade garantidos.

## Custos de material (`citymustgrow/material_cost/*.json`)

```json
{"costs": {"minecraft:oak_planks": {"#minecraft:logs": 0.25},
           "minecraft:cobblestone_stairs": {"minecraft:cobblestone": 1.5}}}
```

O custo de uma planta é a soma dos custos dos seus blocos sólidos, arredondada para cima por
material. `#tag` aceita qualquer item da tag. Itens sem entrada são grátis. Ficheiros com id
maior sobrepõem-se ao custo de um item definido antes. O mod traz `citymustgrow:vanilla`
(madeiras, pedra, tochas).

## Edifícios — `citymustgrow/building/`

```json
// data/citymustgrow/citymustgrow/building/house.json  ->  citymustgrow:house
{
  "level": 2,
  "shelter": true,
  "upgrades_to": "citymustgrow:improved_house",
  "generated": {"type": "house", "floors": 1, "beds": 1, "min_size": 5, "max_size": 9},
  "templates": {
    "desert": ["minecraft:village/desert/houses/desert_small_house_1"],
    "plains": ["minecraft:village/plains/houses/plains_small_house_1"]
  },
  "default": ["minecraft:village/plains/houses/plains_small_house_1"]
}
```

- O edifício diz **o que é e como se constrói**. Quando a vila o quer está nas necessidades a que
  ele responde (ver "Necessidades"): um edifício a que nenhuma necessidade responde nunca é
  construído. `when`, `priority` e `urgency` já não existem aqui.
- `level` (defeito 1): o nível mínimo da vila para o edifício ficar disponível (ver "Níveis da
  vila"). Abaixo desse nível a vila não o constrói, mesmo que uma necessidade o peça. O mod traz a
  câmara no nível 1; casa, quinta e armazém no 2; mercado, poço, torre de vigia, casa melhorada e
  capela no 3; torre de arqueiro e paço no 4; casa de dois andares e igreja no 5; castelo e
  catedral no 6.
- `upgrades_to` (opcional): o tipo em que este edifício se transforma quando é **melhorado no
  próprio lote**. O tipo de destino deixa de ser construído em terreno novo: quando uma necessidade
  o pede, a vila melhora o edifício mais antigo que se transforma nele (só os que ela própria
  construiu), e a resposta só está aberta enquanto houver um de pé. O lote novo contém o antigo, à
  mesma altura, e só cresce para terreno natural, seco e livre, a um caminho de distância dos
  outros lotes e fora da praça; a planta pode ficar deitada para o outro lado se só assim couber.
  Se nenhum lote puder crescer, a resposta dá "sem espaço" e a vila tenta a seguinte. A vila paga
  só a diferença (o material do edifício antigo entra no novo), o construtor tira os blocos do
  antigo à medida que o novo sobe e, no fim, o que sobrar dele fora da planta nova. As camas não
  descem na contagem enquanto a obra dura. O mod traz `house` → `improved_house` (casas médias
  vanilla, 2 camas, nível 3) → `two_storey_house` (nível 5; só há planta vanilla para planícies e
  paisagens que constroem como elas, nas outras só o gerador a dá), `town_hall` → `manor` (o
  paço, nível 4) → `castle` (nível 6), e `chapel` (nível 3) → `church` (nível 5) → `cathedral`
  (nível 6), a mesma igreja do gerador nos graus 1, 2 e 3, no mesmo lote. Um `upgrades_to` para o
  próprio edifício ou para um que não existe é ignorado, com aviso.
- **A câmara cresce no lugar.** `town_hall`, `manor` (e `castle`) são todos a câmara: o mod
  reconhece-os pelo id (`VillageLevel.SEATS`), e `built.citymustgrow:town_hall` e
  `buildings.citymustgrow:town_hall` contam qualquer um deles. Durante a obra do paço a vila
  continua a ter câmara (e o armazenamento que ela dá). Quando a câmara acaba (e uma vez por
  arranque do servidor) a vila abre os portões do rés-do-chão dela: os aldeões abrem portas, mas
  não portões, e a torre de menagem do castelo fica atrás dos portões da casa da guarda. O lote da câmara é reservado logo à
  fundação com o lado do último grau a que a cadeia de `upgrades_to` chega (ou só o da câmara, se o
  terreno não dá); a câmara fica no meio e o resto fica de **terreno da câmara** (plots
  `plot/grounds/...` à volta do lote), onde nada mais se constrói. Ao subir de grau, o edifício
  novo fica virado para o mesmo lado e com a porta na mesma linha, por cima desse terreno, mesmo
  com a praça (o sino) lá dentro; um caminho que a vila tenha feito por cima do terreno fica
  debaixo do edifício.
- `generated` (opcional): o edifício é **desenhado pelo gerador de estruturas** para cada vila, e
  os `templates` passam a ser só o recurso para quando o gerador não dá nada. Um edifício gerado
  pode não ter `templates` nenhuns (o paço). `type` é o gerador
  (`house`, `watchtower`, `storehouse`, `hall`, `church`, `garrison`), `floors` (defeito 1) e
  `beds` (defeito 0) o que o edifício tem; no salão, na igreja e na torre os andares são o grau.
  `min_size` e `max_size` são o lado mais pequeno e o maior, com paredes e beirais (5 a 15 nas
  casas); um edifício comprido pede a largura e o fundo à parte, com `min_width`/`max_width` e
  `min_depth`/`max_depth`, que valem mais do que `min_size`/`max_size` (o armazém: 9 a 11 de
  largura, 11 a 13 de fundo). A vila tira
  o tamanho, a porta e o interior de uma semente só dela, por isso duas vilas da mesma paisagem
  não ficam iguais; se o tamanho tirado não couber no terreno, tenta o mais pequeno. A paleta vem
  da paisagem (carvalho, abeto na taiga e na neve, acácia na savana, arenito com telhado plano no
  deserto; o estilo da vila troca depois os blocos, como nos templates) e do nível: madeira até
  ao nível 2, paredes de pedra no 3 e no 4, tijolo a partir do 5. Numa melhoria (`upgrades_to`)
  a casa gerada é **a mesma receita crescida**: fica no mesmo lote, com a mesma porta, e ganha a
  cama, o andar e as paredes do tipo novo; só quando não cabe (um segundo andar precisa de 7 de
  lado para a escada) é que o lote cresce 2 ou 4 para cada lado. Um `type` que nenhum gerador faz
  é ignorado, com aviso. O mod traz gerados `house` (1 cama), `improved_house` (2 camas),
  `two_storey_house` (2 andares, 4 camas), `watchtower`, `storehouse`, `town_hall` (um salão de
  grau 1, 13 a 15 de largura e 11 a 13 de fundo), `manor` (o salão de grau 2, 19 a 21 de largura
  e 15 a 17 de fundo, só gerado), `castle` (grau 3, 25 a 27 de largura e 23 a 24 de fundo, só
  gerado), `garrison` (o quartel, nível 5: 12 a 13 de largura, 13 a 15 de fundo, 4 beliches; o
  template da torre de arqueiro como recurso) e `chapel`, `church` e `cathedral` (a igreja de grau
  1, 2 e 3, todas de 21 por 29: a capela fica ao meio do lote que a catedral vai ocupar, para a
  igreja crescer sem mudar de lote). Num edifício gerado, o que vai lá para dentro (o baú do
  armazém; o sino, as bancadas e o baú da câmara) fica dentro dele, onde a planta diz, e nunca no
  resto do lote. Os guardas que descansam de noite vão para os beliches do quartel gerado, e o
  miradouro da torre do quartel é mais um posto de arqueiro.
- `blocking` (defeito `false`): enquanto a vila poupa para este edifício não começa mais nenhum.
  Só a câmara do mod o usa.
- `templates`: listas de structure templates por paisagem (`plains`, `forest`, `taiga`, `snowy`,
  `desert`, `savanna`, `jungle`, `swamp`, `mountain`, `coast`); `default` serve as restantes.
- `requires_cartographer_level` (0 a 5, defeito 0): o edifício só começa quando a vila tem um
  cartógrafo vivo desse nível por perto (villager vanilla, num raio de 64 blocos do centro, com o
  chunk carregado). Serve para muros elaborados, torres, expansões da praça. O mod não o usa em
  nenhum edifício que traz. O servidor pode desligar a regra (modo legado) com
  `"cartography": {"required": false}` no config.
- `placement` (`center`, `water` ou `edge`; defeito `center`): onde o cartógrafo prefere pôr o
  edifício. `center` usa o primeiro anel livre junto à praça. `water` procura até mais 3 anéis
  (12 blocos) um lugar com água a 4 blocos e, se não houver, fica com o mais perto. `edge` começa
  no anel logo a seguir ao lote mais afastado. A quinta do mod usa `water` e a torre de vigia `edge`.
- Quem decide (RP.5): fora a câmara, nenhuma obra começa sem um **bibliotecário** (decide se é
  precisa e se a vila a pode pagar; o que falta vai para o mercado) e um **cartógrafo** (escolhe e
  verifica o lugar), villagers vanilla de qualquer nível a 64 blocos do centro. A câmara vem com
  atril, mesa de cartografia e suporte de poções para a vila os ganhar. Os dois saem com
  `"cartography": {"required": false}`. Em qualquer caso, um lote só é aceite se se puder entrar e
  sair a pé (RP.2): metade da borda à volta, e 2 blocos do lado virado para a praça, ficam secos e
  a 1 bloco da base. Lote no fundo de um buraco ou em cima de um pilar fica de fora.
- O mod traz `citymustgrow:house` e `citymustgrow:farm` com casas/quintas vanilla pequenas, e
  `citymustgrow:archer_tower` (RP.1, `edge`, uma por cada 16 habitantes a partir de 8), com o
  template próprio `citymustgrow:archer_tower`. É uma torre de pedra de 3×7 com escada virada para
  a vila e uma plataforma com parapeito a 4 blocos do chão. Cada arqueiro contratado
  (persona `citymustgrow:archer`) fica no posto da torre livre mais perto, em dias calmos.

Custos: o mod traz também `citymustgrow:village_styles` (arenito, terracota, gelo e neve em
pedregulho; vidro em carvão; compostor em troncos) e `citymustgrow:free`, que lista com `{}` o que é
grátis de propósito (terra, areia, culturas, lã, camas). Um GameTest verifica que todos os blocos
dos templates enviados têm entrada num destes ficheiros.

## Necessidades (`citymustgrow/need/*.json`)

A vila não decide edifício a edifício: mede **necessidades**, pega na que mais aperta e constrói a
primeira resposta que o seu nível permite. Uma resposta pode também ser uma **obra que não é
edifício** (candeias, muralha, pontes, caminhos, mais guardas): essas a vila faz todas, ao lado do
que estiver a construir.

```json
// data/citymustgrow/citymustgrow/need/security.json  ->  citymustgrow:security
{
  "pressure": 20,
  "urgency": "hostiles_seen + villagers_killed * 10 + buildings_damaged * 5",
  "when": "population >= 8 or villagers_killed > 0 or buildings_damaged > 0",
  "answers": [
    { "work": "citymustgrow:lamps", "when": "dark_spots > 0 and lamps < 4 + level * 4" },
    { "building": "citymustgrow:watchtower", "when": "buildings.citymustgrow:watchtower < 1" },
    { "work": "citymustgrow:wall", "when": "wall_closed < 1" },
    { "work": "citymustgrow:guards", "when": "guards < level * 2 - 2 and guards * 4 < population" },
    { "building": "citymustgrow:archer_tower", "when": "buildings.citymustgrow:archer_tower * 16 < population" },
    { "building": "citymustgrow:garrison", "when": "buildings.citymustgrow:garrison < 1" }
  ]
}
```

- `pressure` (0 a 100, obrigatório): quanto a necessidade aperta quando existe.
- `urgency` (opcional): expressão somada à pressão enquanto der mais que zero. A comida do mod usa
  `25 - food_days * 5`: quanto menos dias de comida, mais aperta. O total nunca passa de 100.
- `when` (opcional): a necessidade só existe enquanto esta condição se cumpre. Sem ela existe
  sempre.
- `answers`: a escada de respostas, por ordem. Cada uma tem o `building` e um `when` opcional, a
  pergunta de diagnóstico ("já tenho uma torre de vigia?"). A vila salta as respostas cujo `when`
  falha, cujo edifício pede um nível ou um cartógrafo que ela não tem, ou que não têm template para
  a sua paisagem. Uma resposta sem lugar no terreno dá a vez à seguinte. Uma resposta sem
  materiais **não** dá: a vila poupa para ela e passa à necessidade seguinte.
- Em vez de `building`, uma resposta pode ter `work`: uma obra que não é edifício (tabela abaixo).
  Uma resposta tem um dos dois, nunca ambos. Enquanto a necessidade aperta, a vila faz **todas** as
  obras abertas da escada (as do seu nível cujo `when` se cumpre), sem gastar a vez do construtor:
  a muralha sobe enquanto a casa se constrói. Quando nenhuma necessidade que aperta pede uma obra,
  ela para: o vigia deixa de marcar postes, o cartógrafo pousa a muralha, a vila não contrata.
- `next_level` (defeito `false`): a necessidade responde primeiro com o que o **nível seguinte**
  pede. Lê os requisitos da forma `built.<id> >= n` e `buildings.<id> >= n` do ficheiro do nível e
  propõe os edifícios de que a vila tem menos lotes que o pedido, o mais barato primeiro; só
  depois vem a sua própria escada. É a prosperidade do mod.
- Ordem entre necessidades: pressão, menos 0,05 por unidade de material da primeira resposta (no
  máximo 10), mais 8 se a vila já está a poupar para uma das respostas. Empate: ordem do id.
- As condições e a `urgency` leem as métricas das regras, mais `level`, `built.<id>`,
  `prosperity`, os contadores de ameaças e os factos do mundo (tabelas abaixo). Uma necessidade que
  lê uma métrica desconhecida é ignorada com aviso no log; uma resposta com um edifício que nenhum
  data pack define, ou com uma obra que o mod não conhece, é retirada, com aviso, e o resto da
  necessidade carrega.

As obras que não são edifícios (o aspeto de cada uma segue o nível da vila):

| `work` | Desde o nível | O que a vila faz enquanto é pedida |
|--------|---------------|------------------------------------|
| `citymustgrow:lamps` | 2 | O vigia marca os pontos escuros que vê com um poste (3 à espera, no máximo) e o construtor acende-os: tocha, lanterna a partir do nível 3, poste alto a partir do 4 |
| `citymustgrow:paths` | 2 | Caminho de terra batida da porta de cada edifício até à praça |
| `citymustgrow:bridges` | 2 | O cartógrafo pousa o tabuleiro onde um caminho atravessa água |
| `citymustgrow:streets` | 3 | O cartógrafo pavimenta a rua principal, da praça a cada portão, bloco a bloco: gravilha (1 de gravilha ou de pedregulho por bloco) e, a partir do nível 5, calçada (1 de pedregulho ou pedra) |
| `citymustgrow:wall` | 3 | O cartógrafo levanta a muralha: paliçada de cercas no nível 3; a partir do 4, blocos inteiros com 4 de altura e escadas para o adarve (pedregulho no 4, tijolo de pedra a partir do 5). Nunca dentro de água |
| `citymustgrow:guards` | 3 | A vila contrata mais um guarda (um por dia, até `max_guards`) além dos 3 da guarnição |

Os postes já marcados são sempre acesos, e a guarnição de 3 guardas é sempre mantida (um guarda
que cai é substituído), peçam as necessidades ou não.

Contadores de ameaças: a vila conta o que lhe acontece dia a dia e as métricas somam os **últimos
3 dias**. Ficam guardados com a vila.

| Métrica | Conta |
|---------|-------|
| `hostiles_seen` | hostis que entraram na vista da vigia |
| `hostiles_killed` | hostis mortos pelos guardas da vila |
| `villagers_killed` | aldeões mortos na vila |
| `buildings_damaged` | edifícios encontrados com blocos em falta depois de um ataque |

Factos do mundo: só existem com a vila carregada; longe do mundo valem 0.

| Métrica | Vale |
|---------|------|
| `guards` | guardas contratados |
| `wall_closed` | 1 quando a muralha do estilo do nível atual não tem colunas por construir. Água não conta: uma vila numa ilha, sem nada para murar, tem-na fechada |
| `dark_spots` | postes à espera de luz, mais os pontos escuros que o vigia viu nas últimas rondas e não marcou (esquece-os ao fim de um dia, ou quando volta a olhar para lá) |
| `lamps` | candeias da vila, acesas ou com o poste à espera |
| `unconnected` | edifícios de pé ainda sem caminho até à praça |
| `bridges_missing` | colunas de tabuleiro de ponte por pousar |
| `streets_missing` | blocos da rua principal por pavimentar como o nível pede (0 antes do nível 3) |

A **rua principal** vai da borda da praça a cada portão (as aberturas da muralha, mesmo antes de
ela existir: onde os caminhos a cruzam ou, se cruzarem menos de duas vezes, nos quatro eixos).
Segue os caminhos que já há, contorna os lotes, sobe um bloco por passo e não atravessa água sem
ponte; tem 3 de largura onde o chão ao lado deixa. Só terra, areia e caminhos a céu aberto são
pavimentados. Os blocos pavimentados ficam guardados (`citymustgrow_streets.dat`): contam como
caminho (nenhum lote é planeado em cima, a muralha deixa-os abertos).

As necessidades do mod:

| Necessidade | Pressão | Existe quando | Respostas |
|-------------|---------|---------------|-----------|
| `town_hall` | 100 | 2 habitantes e nenhuma câmara | câmara |
| `food` | 40, mais `25 - food_days * 5` | menos de 3 dias de comida, ou menos de uma quinta por 4 habitantes | quinta |
| `shelter` | 30, mais 4 por habitante sem cama | camas livres abaixo de um quarto da população | casa; sem espaço para ela, melhorar uma casa (nível 3), depois uma casa melhorada (nível 5) |
| `security` | 20, mais 1 por hostil visto, 10 por aldeão morto e 5 por edifício danificado (3 dias) | 8 habitantes, ou um morto ou um edifício danificado nos últimos 3 dias | candeias, se há pontos escuros; torre de vigia (uma); muralha, enquanto não está fechada; mais guardas (até `2 × nível − 2`, um por 4 habitantes); torre de arqueiro (uma por 16 habitantes); quartel (um, a partir do nível 5) |
| `connection` | 16, mais 2 por edifício sem caminho | há edifícios sem caminho, pontes por pousar ou rua por pavimentar | caminhos; pontes; rua principal |
| `light` | 14, mais 2 por ponto escuro | há pontos escuros | candeias (até `4 + 4 × nível`) |
| `storage` | 12 | 4 habitantes e nenhum armazém, ou 2 bens no limite e ainda menos de um armazém a mais por cada 8 habitantes | armazém |
| `commerce` | 10 | 6 habitantes | mercado (um) |
| `faith` | 9 | 10 habitantes e 3 dias de comida | capela (enquanto não há capela, igreja nem catedral); melhorar a capela em igreja (nível 5, 30 habitantes); melhorar a igreja em catedral (nível 6, 50 habitantes) |
| `prosperity` | 8 | 2 habitantes e 3 dias de comida | o que o nível seguinte pede; depois melhorar a casa mais antiga (nível 3) ou a casa melhorada mais antiga (nível 5); depois o poço (um, a partir de 6 habitantes) |
| `seat` | 6 | nível 4 e 3 dias de comida | fazer da câmara um paço; no nível 6, do paço um castelo |

**Prosperidade** é também uma métrica (`prosperity`, 0 a 100), a soma de cinco parcelas com teto:
comida (25, cheia com 6 dias), camas livres (15, cheia com uma por cada 4 habitantes), tesouro (15,
cheio com 4 esmeraldas por habitante, no mínimo 16), variedade de bens (15, cheia com 8 bens
diferentes com pelo menos 16 unidades) e edifícios (30, cheia com 6 tipos diferentes de pé). Uma
vila sem ninguém tem 0. Os níveis 5 e 6 do mod pedem 60 e 80.

## Níveis da vila (`citymustgrow/level/<n>.json`)

Cada vila tem um nível, guardado com ela, que só sobe. Começa no 1. O ficheiro tem o nome do nível
a que leva e lista o que a vila tem de mostrar para lá chegar:

```json
// data/citymustgrow/citymustgrow/level/3.json  ->  o que é preciso para o nível 3
{
  "requires": [
    "population >= 8",
    "built.citymustgrow:storehouse >= 1",
    "built.citymustgrow:farm >= 2",
    "food_days >= 3"
  ]
}
```

- `requires`: condições na linguagem de regras. A vila sobe quando todas se cumprem; o
  `debug grow why` mostra as que faltam, com o valor atual de cada métrica.
- Além das métricas das regras, os níveis podem ler `level`, `built.<id>` (edifícios desse tipo
  já de pé; `buildings.<id>` conta também o que está em obra) e os factos do mundo que as
  necessidades também leem (`guards`, `wall_closed`, `dark_spots`, `lamps`, `unconnected`,
  `bridges_missing`, `streets_missing`; ver Necessidades). Uma **regra** que leia um facto do mundo é recusada: as
  regras correm também longe do mundo.
- Os níveis têm de ser seguidos a partir do 2. Um nível acima de um que falta nunca seria
  alcançado, por isso é ignorado com aviso no log. O mesmo para um ficheiro cujo nome não é um
  número, ou é menor que 2.
- Dois data packs com o mesmo nível: ganha o de id maior.
- O que o nível muda além dos edifícios: as obras que não são edifícios que abre e o aspeto delas
  (candeias: nenhuma no 1, tocha no 2, lanterna no 3, poste alto a partir do 4; muralha: nenhuma
  antes do 3, paliçada no 3, blocos de pedregulho com 4 de altura no 4, de tijolo de pedra a partir do 5) e quantos lenhadores e mineiros a
  vila tem (até um por nível). Quando a vila as faz é com as necessidades.
- O mod traz os níveis 2 a 6 (Aldeia, Vila, Vila murada, Cidade, Capital). Um data pack pode
  acrescentar níveis acima do 6; sem tradução (`citymustgrow.level.<n>`) aparecem como "level n".

## Preços do mercado (`citymustgrow/price/*.json`)

```json
// data/citymustgrow/citymustgrow/price/vanilla.json
{"prices": {"minecraft:iron_ingot": {"base": 0.25, "target": 256, "per_villager": 16},
            "minecraft:diamond": {"base": 1.0, "target": 16}}}
```

- `base` (> 0, ≤ 1000): esmeraldas por unidade quando a vila tem exatamente o stock que quer.
- `target` (defeito 64) + `per_villager` × população (defeito 0), cada um e o total ≤ 10 000 000:
  o stock que a vila quer. Sem
  stock o preço é o dobro de `base`; com o dobro da meta, dois terços; e continua a descer.
- A vila compra 10% abaixo e vende 10% acima desse preço; a reputação do jogador aproxima até 3%.
  Nunca vende os últimos 25% da meta.
- Itens sem entrada não se trocam. `minecraft:emerald` é a moeda: uma entrada para ela é ignorada
  com um erro no log. Ficheiros com id maior sobrepõem-se ao preço de um item definido antes.
- O mod traz `citymustgrow:vanilla` (22 bens: comida, troncos, pedra, minérios, lã, couro...).
  `/citymustgrow debug prices` mostra os preços atuais da vila mais próxima.


## Cadeias de produção (`citymustgrow/chain/*.json`)

Um ficheiro por cadeia; o nome do ficheiro é o id da cadeia. Os villagers do emprego `job`, com o melhor deles ao nível `min_level`, transformam `inputs` em `outputs`. O bruto fica `maturity_days` dias em stock antes de ser consumido (janela para o jogador o comprar mais barato). Sem trabalhadores empregados, ou sem alguém do nível pedido, a cadeia pára. O que a vila guarda para as suas obras nunca é consumido.

```json
{
  "job": "minecraft:toolsmith",
  "min_level": 2,
  "inputs": {"minecraft:iron_ingot": 3, "minecraft:stick": 2},
  "outputs": {"minecraft:iron_pickaxe": 1},
  "maturity_days": 2,
  "batches_per_worker": 1
}
```

`min_level` (1 a 5, por omissão 1), `maturity_days` (2) e `batches_per_worker` (1) são opcionais. O nível vem dos villagers reais da profissão num raio de 64 blocos do centro; os empregos do mod (`citymustgrow:woodcutter`, `citymustgrow:miner`) não têm villager real e contam sempre nível 1. O mod não traz cadeias por omissão.

## Prémios de caravana (`citymustgrow/windfall/*.json`)

Cada viagem pode ganhar «no caminho» um lote raro, em cada sentido da viagem (dois sorteios independentes: o destino e a vila de origem). Raro mas regular: nenhuma hipótese durante `cooldown_days` depois do último prémio da rota, depois a hipótese sobe até ser certa aos `guarantee_days`. A estrada, a afinidade e a distância da rota aumentam a hipótese. Orçamentos semanais por rede (cresce com a raiz quadrada do número de vilas) e por vila, e um teto de stock por bem. Vale o ficheiro com o id mais alto para os números; as entradas somam-se (um bem repetido fica com o lote do ficheiro mais alto).

O lote da ida pertence à vila de origem, que o oferece ao destino. Se o bem tem preço (`citymustgrow/price/`),
o destino compra o que quer (até ao seu stock-alvo) e o que a tesouraria paga, ao preço do mercado; o
que não compra regressa na caravana para a origem, que pode ainda ganhar o lote da viagem de volta. Um
bem sem preço é oferecido ao destino sem pagamento.

```json
{
  "entries": [{"item": "minecraft:diamond", "weight": 1, "min": 1, "max": 2}],
  "base_chance_permille": 150,
  "cooldown_days": 3,
  "guarantee_days": 30,
  "road_bonus_percent": 25,
  "affinity_bonus_percent": 10,
  "distance_bonus_percent_per_100": 10,
  "network_per_week": 2,
  "village_per_week": 1,
  "stock_cap": 256
}
```

## Pedidos aos villagers (`citymustgrow/request/*.json`)

O jogador abre o ecrã de pedidos de um villager (sneak + usar com um **livro** na mão num villager adulto de uma profissão que faça pedidos; sneak + usar sem o livro continua a abrir o mercado; ou `/citymustgrow debug requests` para o villager mais próximo), entrega materiais reais do inventário e paga uma taxa em esmeraldas; passado `work_ticks` o villager devolve o item encantado, que se recolhe no mesmo ecrã. Os materiais e a taxa são consumidos (sumidouro). O servidor valida tudo: o que o villager faz e a partir de que nível, o grau, o encantamento raro, os materiais, a taxa, a fila e os tetos semanais.

Os encantamentos seguem o `enchant_with_levels` do vanilla (5 a 19 níveis, encantamentos da tag `minecraft:on_traded_equipment`, como as trocas do vanilla). A janela de níveis de cada nível de villager vem de `window_tops` (um valor por nível, 1 a 5) e nunca passa dos 19 do vanilla, mesmo que o data pack peça mais. Há quatro graus de qualidade: cada um sorteia dentro de uma fatia da janela (do grau 1, metade de baixo, ao grau 4, metade de cima), sempre truncado (nunca fora da fatia, sem acumular nos extremos); pagar o grau seguinte sobe a fatia.

A taxa deriva do preço vanilla: a rota vanilla para um item encantado custa `vanilla_base` esmeraldas mais os níveis do encantamento (no máximo 64). O pedido cobra o pior caso do grau (o topo da fatia) vezes `premium_permille`, menos o valor de mercado dos materiais entregues (dos ficheiros `citymustgrow/price/`), mais a sobretaxa de um encantamento raro; nunca menos de `min_fee`. Por isso a taxa mais os materiais nunca ficam abaixo da rota vanilla, e `premium_permille` abaixo de 1000 é recusado.

```json
{
  "professions": {
    "minecraft:toolsmith": [
      {"item": "minecraft:iron_pickaxe", "materials": {"minecraft:iron_ingot": 3, "minecraft:stick": 2}, "min_level": 3, "vanilla_base": 3}
    ]
  },
  "rare": [
    {"enchantment": "minecraft:mending", "min_level": 5, "level": 1, "surcharge": 24}
  ],
  "window_tops": [9, 12, 14, 17, 19],
  "premium_permille": 1100,
  "min_fee": 1,
  "work_ticks": 300,
  "limits": {"queue_per_villager": 4, "queue_per_player": 2, "weekly_per_villager": 8, "weekly_per_player": 6}
}
```

- `professions`: por profissão, o que faz. `materials` (1 a 64 de cada), `min_level` (1 a 5, por omissão 1) e `vanilla_base` (0 a 64, a base da troca vanilla equivalente; por omissão 1).
- `rare`: encantamentos raros que o jogador pode juntar (sempre aplicados quando escolhidos). `min_level` (por omissão 5, o último nível), `level` (por omissão 1, nunca acima do máximo do encantamento) e `surcharge` (por omissão 24 esmeraldas). O Mending vem primeiro e, no ficheiro por omissão, só está ao alcance do nível 5. Um encantamento que não serve para o item é recusado.
- `window_tops`, `premium_permille` (1100), `min_fee` (1), `work_ticks` (300, no máximo uma semana) e `limits` são opcionais. `queue_per_villager` e `queue_per_player` limitam a fila (por villager, e a parte de cada jogador); `weekly_per_villager` e `weekly_per_player` são os tetos de pedidos por semana de jogo (7 dias).

Os ficheiros juntam-se por ordem de id: valem os números do último; uma opção da mesma profissão e item, ou um encantamento raro, de um ficheiro mais alto substitui o anterior. Itens e encantamentos que o servidor não conheça são ignorados.

## Limites da defesa (`citymustgrow/defense/*.json`)

`max_guards` (defeito 8) é o teto de guardas de uma vila, peçam as necessidades o que pedirem: é
quantos a vigia comanda de uma vez. Quantos a vila quer em cada nível é a resposta
`citymustgrow:guards` da necessidade de segurança. `villagers_per_guard` deixou de existir.

O objeto opcional `limits` (R3.2, R3.4, R3.16) mantém a defesa barata e calma; o último ficheiro ganha.

```json
{ "limits": { "leash_radius": 96, "max_hostiles": 32, "max_relay_hops": 6 } }
```

- `leash_radius`: os guardas não perseguem ameaças além deste raio do ponto de reunião e quem já saiu é chamado de volta.
- `max_hostiles`: quantos hostis (os mais próximos do centro) reagem por passo.
- `max_relay_hops`: quantas vezes um aviso é passado a partir de quem viu o hostil.

## Clérigo (`healing` no ficheiro de defesa)

O clérigo (persona `citymustgrow:cleric`, não combatente) cura villagers e guardas da vila com Cura Instantânea e corações (R3.17–R3.19). Mobs, jogadores e zombie villagers nunca são curados (R3.20).

```json
{ "healing": { "range": 4, "cooldown_ticks": 60, "safe_radius": 10, "below_percent": 90,
               "cost": [ { "item": "glistering_melon_slice", "amount": 1 } ] } }
```

- Cura primeiro o mais ferido (guardas antes de villagers em empate) e nunca com uma ameaça a menos de `safe_radius` do ferido.
- Sob alarme não sai do ponto de reunião: só cura quem estiver ao seu alcance aí.
- Cada cura gasta `cost` do stock; sem material não cura e a vila regista a falta no seu diário (1 vez por dia).
- Um clérigo perdido é substituído de graça ao fim de um dia (`hire_cooldown_ticks`); entretanto `debug care` mostra "no cleric: basic mode".

## Arquétipos de guarda e insígnia

Uma persona pode ter `"insignia": "#RRGGBB"`, que tinge o item de cabeça quando é tingível (capacete de couro). A vila alterna os guardas pela ordem soldado (`citymustgrow:guard`), arqueiro (`citymustgrow:archer`), soldado, pesado (`citymustgrow:heavy_guard`). Um `guard_persona` próprio no ficheiro de defesa substitui a rotação por essa persona só.

Ao contratar, cada peça do equipamento da persona que o stock da vila tenha é tirada dele (espada, arco, escudo, armadura); a que faltar vem paga pela contratação. O equipamento nunca cai quando o guarda morre.
