# Arco e flecheiro: uma nova categoria de armas, por madeira

Estado: fase 1 feita. Branch `feat/flecheiro-arcos-por-madeira-v2`, sobre
`chore/armas-antigas-fora-da-pagina-das-armas`.

> Pedido do dono (2026-12-26): «vamos para outras profissões que vai ser o flecheiro que vai
> introduzir uma nova categoria de armas». O "archer" (`citymustgrow:archer`) já existe fartamente no
> mod como **soldado** da guarnição; o flecheiro é outra coisa, o **artesão** que fabrica arcos, como
> o ferreiro fabrica espadas (decisão `forja-e-armas.md`).

## 1. O que isto casa

| Sistema que já existe | Como entra |
|---|---|
| `LongbowItem` (decisão armas-e-maos): um arco de números fixos (DRAW_TICKS 30, POWER 3.6) | os números deixam de ser fixos: vêm da madeira da haste (`core.bow.Fletchery`) |
| `Proficiency.BOW`/`Grip.RANGED` (decisão armas-e-maos): o jogador melhora usando arcos | sem alteração: os novos arcos são `RANGED` como o antigo |
| Ferreiro de armas (decisão forja-e-armas, fase 3): ofício aldeão a seguir o processo à vista | o flecheiro é o próximo a ganhar o mesmo tratamento (fase 3 desta decisão) |
| Abas do criativo (`CreativeTabs.weapons`) | a amostra do flecheiro entra ao lado da do ferreiro |

## 2. A fase 1: só a madeira

Ao contrário das armas corpo a corpo (peças datapack desde o primeiro dia), a fase 1 do arco segue o
caminho que as armas de ferro percorreram primeiro: números **fixos em Java**
(`core.bow.Bowyer.DEFAULT`), não um data pack. A corda, a qualidade e a bancada do flecheiro ficam
para a fase 2, a mesma ordem que o ferreiro seguiu (decisão forja-e-armas, secções 12 e 13).

| Classe | O que é |
|---|---|
| `core.bow.BowWood` | id, potência (velocidade da flecha a todo o puxar), ticks até puxar por inteiro, durabilidade |
| `core.bow.BowStats` | o que um arco faz, já calculado |
| `core.bow.Fletchery` | hoje devolve os números da madeira tal e qual (a corda entra na fase 2) |
| `core.bow.Bowyer` | a mesa do flecheiro: três madeiras |

| Madeira | Potência | Puxar (ticks) | Durabilidade | O que é |
|---|---|---|---|---|
| Freixo (`ash`) | 3,0 (a do arco vanilla) | 18 (mais rápido que o vanilla) | 300 | arco de caça, rápido e fraco |
| Ulmeiro (`elm`) | 3,3 | 24 | 340 | o meio-termo |
| Teixo (`yew`) | 3,6 (a do `LongbowItem` já existente) | 30 (a do `LongbowItem`) | 384 (a do arco vanilla) | arco de guerra: o `LongbowItem` velho era, sem se saber, um arco de teixo |

Os números do teixo são **de propósito os mesmos do `LongbowItem`**: o arco de guerra de hoje
continua a jogar como o longbow de ontem; `LongbowItem` fica como está (ainda usado por
`WeaponItems.get("longbow")`, escondido da aba desde a limpeza de 2026-12-26), e `OwnBowItem` é a
versão da mesma curva com potência e puxar de **instância**, não estáticos.

## 3. O item

`common.arms.OwnBowItem extends BowItem`: a mesma curva de puxar e o mesmo `releaseUsing` do
`LongbowItem`, com `power`/`drawTicks` de construtor em vez de constantes. `common.arms.BowItems`
regista um item por madeira (`citymustgrow:bow_of_<madeira>`), no padrão de `WeaponItems`: `all()`,
`bind`, `get(id)`, `items()`.

## 4. Arte (fase 1: sem arte nova)

Os três arcos usam a textura já existente do `LongbowItem` (`citymustgrow:item/longbow*`), sem
distinção visual entre madeiras por agora: a regra "nunca gerar arte nova" fica cumprida reaproveitando
o que já havia; a distinção por madeira (tingida, como as armas corpo a corpo são tingidas pelo
material) fica para quando o `itemsmith` tiver um modo para arcos.

## 5. Testes

- `core.bow.FletcheryTest`: o teixo puxa mais devagar, atira mais forte e dura mais que o freixo; uma
  madeira sem potência, puxar ou durabilidade é recusada.
- `ArmsGameTests.aYewWarBowSendsAnArrowFasterThanAnAshBowOnceEachIsFullyDrawn`: a 20 ticks o freixo
  (que já puxou tudo aos 18) atira mais depressa que o teixo (só a dois terços aos 20 de 30); puxados
  cada um ao seu próprio máximo, o teixo atira mais depressa. Mutante (dar ao teixo os números do
  freixo) falha como esperado.
- `the_plain_iron_melee_bow_and_javelin_are_gone_from_the_weapons_tab_but_its_shields_are_not`
  (limpeza de armas, 2026-12-26) ganhou `WeaponItems.hidden()`: a invariante
  `every_item_of_the_mod_is_on_its_own_pages_and_on_none_of_vanillas` exige que todo item registado
  apareça nalguma aba; os dez itens do conjunto liso escondidos da aba das armas precisam de uma
  exceção nomeada, não de desaparecerem da verificação.

## 6. Por fazer

- **Fase 2**: corda (`core.bow.BowString`, material e durabilidade), qualidade (reaproveitar
  `core.weapon.Quality`?), bancada do flecheiro (`fletching_table` vanilla, já existe como bloco),
  data pack (`bow_wood/*.json`, `bow_string/*.json`) no mesmo padrão de `common.weapon.Armouries`.
- **Fase 3**: o ofício do flecheiro aldeão, a seguir o processo à vista (madeira → corda → montagem),
  como o ferreiro de armas (decisão forja-e-armas, secção 14); o `citymustgrow:archer` (soldado)
  passa a receber arcos do flecheiro, como os soldados corpo a corpo já recebem armas do ferreiro.
- **Fase 4**: distinção visual por madeira (tingida ou desenhada de novo pelo `itemsmith`); arcos
  curtos/recurvos como famílias adicionais, não só o arco longo.
- Nada foi visto dentro do jogo (regra: só testes sem janela): ver com `runClientGameTest` quando o
  utilizador o pedir.
- O NeoForge correu a suíte inteira (315 testes, incluindo os dos arcos) sem falhas; o Fabric correu
  só os lotes visados (unitários, `*weapon*`, `*bow*`, `every_item_of_the_mod*`), não a suíte inteira.

## 7. O ofício já existia: o flecheiro vende arcos (2026-12-27)

> Pedido do dono: «ok va para as profissoes».

Antes de pensar em corda ou em processo à vista, verifiquei o que já havia: `Workshop.FLETCHER`
("a fletching table more at each grade") **já existe** desde antes desta fatia, com três graus de
`fletching_table`, e `chain/fletcher_arrows.json` já faz os seus aldeões (o `minecraft:fletcher`
vanilla, não um ofício novo — o mesmo desvio que o ferreiro de armas fez) renderem flechas à
cadeia abstrata (`LevelCrafting.observe`, sem ninguém a ver). Faltava só ligar os três arcos da
fase 1 a essa cadeia que já existia.

Três cadeias novas, uma por madeira, ao padrão de `forge_weapons.json`/`fletcher_arrows.json`:

| Ficheiro | Nível mínimo do aldeão | Entra | Sai |
|---|---|---|---|
| `chain/fletcher_bow_of_ash.json` | 1 | 1 tronco de carvalho + 2 fio | 1 `citymustgrow:bow_of_ash` |
| `chain/fletcher_bow_of_elm.json` | 3 | 1 tronco de bétula + 2 fio | 1 `citymustgrow:bow_of_elm` |
| `chain/fletcher_bow_of_yew.json` | 5 | 1 tronco de carvalho escuro + 2 fio | 1 `citymustgrow:bow_of_yew` |

O nível mínimo (`min_level`, 1 a 5: o nível de comércio do melhor flecheiro real perto da vila,
`LevelCrafting.levelOf`) acompanha a dureza da madeira: o freixo qualquer flecheiro faz, o teixo só
um mestre. Não há Java novo nenhum: a cadeia abstrata já é genérica (`core.craft.Chain`/`Crafts`,
a mesma que faz pão, flechas, carvão); bastou os ficheiros.

`ShippedContentTest.every_shipped_chain_is_made_at_a_workshop_of_a_known_family_by_a_vanilla_or_own_trade`
passou de 18 para 21 cadeias; a lista do que se faz ganhou `bow_of_ash`, `bow_of_elm`, `bow_of_yew`.
Suite unitária inteira (3343 testes) sem falhas; compilação Fabric e NeoForge dos gametest limpa.

Por fazer, por ordem (fase 3 do flecheiro, parecida com a do ferreiro de armas):
- ~~Os arqueiros da guarnição (`citymustgrow:archer`) ainda não pedem arcos ao stock da vila como os
  soldados corpo a corpo pedem armas ao ferreiro (`LevelDefense.wanted`/`SmithWork`).~~ Feito (secção 8).
- O processo à vista (madeira → corda → flecheiro na bancada) fica para quando a corda (fase 2)
  existir: por agora o flecheiro "aparece" a fazer arcos sem o jogador ver nada, como o ferreiro
  fazia antes do processo visível chegar.

## 8. Os arqueiros vestem a madeira certa (2026-12-27)

> Pedido do dono: «sim continue implementando».

Todas as tropas da linha arqueira (caçador → arqueiro → arqueiro de arco longo → mestre caçador,
em todas as oito culturas) usavam `minecraft:bow` fixo no `equipment.mainhand` do seu ficheiro de
tropa — nunca um dos três arcos por madeira da fase 1. Trocar o id do item directamente por
`citymustgrow:bow_of_ash` quebrava o carregamento: `equipment.mainhand` é validado contra o registo
de itens do jogo no momento do parse (`BuiltInRegistries.ITEM.byNameCodec()`), e os testes
unitários do `common` só arrancam o registo vanilla (`Bootstrap.bootStrap()`), nunca o `entrypoint`
do carregador que regista os nossos próprios itens — exactamente o motivo por que as armas corpo a
corpo já usavam `{"weapon": {...}}` (`Arming`) em vez de um id directo.

Resolvido ao mesmo padrão: um novo `core.bow.BowArming(wood)` guarda só a madeira (sem tocar no
registo), parseado de `{"bow": {"wood": "ash"}}` onde um id de item estaria; `Persona` ganhou um
terceiro mapa, `bows()`, ao lado de `equipment()` e `arms()`. Só ao vestir o corpo
(`Actor.kit()`), já com o carregador todo registado, é que a madeira vira um item real
(`BowItems.find(wood)`), com o arco vanilla como recurso se a madeira não estiver registada (save
antigo, data pack sem o mod).

| Linha | Nível mais baixo | Madeira |
|---|---|---|
| caçador (tier 3) | ash |
| arqueiro (tier 4) | elm |
| arco longo / mestre caçador / `frostbow` (tier 5-6) | yew |

Três pontos que só reconheciam `item == Items.BOW` por igualdade exacta (não por tipo) deixavam de
ver os nossos arcos como "arma à distância": `Actor.ranged`, `TroopClasses.shoots`,
`FighterOf.ranged`. Corrigidos para `item instanceof BowItem` (ou tipo do item, equivalente), já
que `OwnBowItem extends BowItem` — reconhece tanto o arco vanilla como qualquer um dos nossos. O
kit de um arqueiro novo também passou a ser retirado do stock da vila
(`LevelDefense.kitFromStock`), que só olhava para `equipment()`; ganhou o mesmo tratamento para
`bows()`, resolvendo a madeira para o item real antes de descontar do stock.

Testes: `PersonaFilesTest`/`ShippedTroopsTest` (unitários) e `DefenseGameTests`/`TroopGameTests`
(GameTest) ajustados para `bows()` e para o item `bow_of_ash` em vez de `bow` no stock. Suite
unitária inteira (`core`, `common`, `client-common`, `protocol`, `ui-kit`) e os 314 GameTests do
Fabric, tudo verde. Por fazer: o custo de recrutamento (`cost`) de cada tropa arqueira continua a
pedir um `citymustgrow:bow_of_*` fixo por tier, nunca validado contra o registo (é só um
`ResourceId`); nenhuma mudança necessária aí.

## 9. A corda e a qualidade: cada arco nasce o seu (2026-12-27)

> Pedido do dono: cada arco deve nascer com a sua própria qualidade/corda, como as armas do
> ferreiro — não um valor fixo por madeira.

Até aqui a madeira sozinha decidia tudo: três itens registados (`bow_of_ash/elm/yew`), cada um com
potência e puxar fixos no próprio item. Para um arco nascer "seu", ao padrão do ferreiro
(`WeaponItem`/`WeaponComponent`), faltava um segundo eixo (a corda, como o material de uma arma) e
um terceiro (a qualidade, reaproveitada de `core.weapon.Quality` — os mesmos `weapon_quality/*.json`
já servidos pela forja, sem inventar uma escada paralela).

Ao contrário de uma arma, um arco não tem peças para variar por semente: `core.bow.BowArming(wood,
string, quality)` diz o arco inteiro, sem seleção aleatória nenhuma — os três campos vêm direto do
ficheiro de tropa ou de persona. A estante do flecheiro (`core.bow.Bowyer`) ganhou uma segunda
lista, `strings`, ao lado das três madeiras:

| Corda | Potência | Durabilidade |
|---|---|---|
| `plant_fiber` | ×1,00 | ×1,00 |
| `sinew` | ×1,05 | ×1,30 |
| `silk` | ×1,10 | ×0,85 |

`core.bow.Fletchery.combine(wood, string, quality)` combina os três: a potência multiplica
madeira × corda × `quality.damage()`; o puxar encurta por `quality.speed()` (mais rápido = menos
ticks, ao contrário do dano por segundo de uma arma); a durabilidade multiplica os três
`durability`. O item registado por madeira (`bow_of_<wood>`) guarda só a base (fase 1, sem corda —
corda `plant_fiber`, qualidade `common` implícitas) para quem o receber sem receita nenhuma (um
`/give`, um save antigo); `OwnBowItem.stats(stack)` lê a receita do novo componente
`citymustgrow:bow` (`common.weapon.BowComponent`, ao lado de `common.weapon.WeaponComponent`) onde
ela existe, e cai na base onde não existe ou onde a madeira/corda/qualidade não é conhecida.

`BowItems.stack(arming)` é o equivalente de `WeaponItem.stack(recipe)`: dado um `BowArming`, dá uma
`ItemStack` do item certo (por madeira) com o componente, a durabilidade máxima combinada e duas
linhas de descrição (corda, qualidade — reaproveitando as traduções de qualidade já existentes das
armas). `Actor.kit()` passou a chamá-lo em vez de um `new ItemStack(item)` nu, com dois níveis de
recurso: o arco simples da madeira se a corda/qualidade não forem conhecidas, o arco vanilla se nem
a madeira o for.

Cada linha arqueira recebeu a sua corda e qualidade, ao mesmo padrão de tier que as armas corpo a
corpo já seguem (`rusty` no recruta, `common` no 2º-3º nível, `balanced` no 4º-5º, `tempered` no
topo):

| Tropa (tier) | Madeira | Corda | Qualidade |
|---|---|---|---|
| caçador (3) | ash | plant_fiber | common |
| arqueiro (4) | elm | sinew | balanced |
| arco longo (5) | yew | sinew | balanced |
| mestre caçador / `frostbow` (6) | yew | silk | tempered |

Testes: `FletcheryTest` ganhou `aSinewStringTakesMorePowerAndUsesThanPlantFibre`,
`aMasterworkQualityShortensTheDrawAndAddsPowerAndUsesOverCommon`, `theThreeStringsOfTheTableAreThere`,
`aStringWithNoPowerIsRefused`, `aStringWithNoDurabilityIsRefused`,
`anArmingWithAnUnknownWoodStringOrQualityIsRefused`; mutante (ignorar `quality.damage()` na
potência) morto e restaurado. Novo GameTest `ArmsGameTests.aBowIsStrungAndWorkedItsOwnWayOnAStackWithAllItComesTo`:
um arco de teixo masterwork em seda carrega a sua receita, dura mais que o arco simples e, ao mesmo
puxar (30 ticks, ambos já em pleno), atira mais depressa; um `BowArming` de madeira desconhecida
nunca vira stack. Suite unitária inteira e os 315 GameTests do Fabric (314 de antes + este novo),
tudo verde.

Por fazer: data pack de `bow_wood`/`bow_string` (fase 2.5, ainda hardcoded em Java); processo à
vista do flecheiro na bancada (fase 3, continua por fazer).
