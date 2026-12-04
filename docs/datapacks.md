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
  "priority": 10,
  "when": "free_homes < 2",
  "templates": {
    "desert": ["minecraft:village/desert/houses/desert_small_house_1"],
    "plains": ["minecraft:village/plains/houses/plains_small_house_1"]
  },
  "default": ["minecraft:village/plains/houses/plains_small_house_1"]
}
```

- `when`: condição na linguagem de regras. Métricas úteis: `free_homes`, `food_days`,
  `population` e `buildings.<id>` (lotes deste tipo, por exemplo `buildings.citymustgrow:farm`).
- `priority` (defeito 0): a necessidade mais alta é tentada primeiro; se não houver materiais ou
  espaço, tenta-se a seguinte.
- `templates`: listas de structure templates por paisagem (`plains`, `forest`, `taiga`, `snowy`,
  `desert`, `savanna`, `jungle`, `swamp`, `mountain`, `coast`); `default` serve as restantes.
- O mod traz `citymustgrow:house` e `citymustgrow:farm` com casas/quintas vanilla pequenas.
- Tipos que leem métricas desconhecidas são ignorados com aviso no log, como as regras.

Custos: o mod traz também `citymustgrow:village_styles` (arenito, terracota, gelo e neve em
pedregulho; vidro em carvão; compostor em troncos) e `citymustgrow:free`, que lista com `{}` o que é
grátis de propósito (terra, areia, culturas, lã, camas). Um GameTest verifica que todos os blocos
dos templates enviados têm entrada num destes ficheiros.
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

