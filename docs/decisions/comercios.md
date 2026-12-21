# Comércios: cavalos, bens de luxo e as bancas dos ferreiros

> Pedido (2026-12-20): «Outros comercios> Comercio de cavalos fariam sentido para a trait de Riding,
> Comercio de bens, itens que sao uteis mas nao tem um uso pratico, e outros comercios.»

Assenta no mercado das vilas (`core.trade`: `PriceCurve`, `PriceList`, `Market`; `price/*.json`), nos
ofícios próprios ([`oficios-proprios.md`](oficios-proprios.md): profissões nossas, `offers/*.json`,
`TradeMenu`), na ficha ([`ficha-do-jogador.md`](ficha-do-jogador.md): Equitação, Comércio, perks de
preço), nas armas ([`armas-e-maos.md`](armas-e-maos.md)) e na banca do taberneiro
([`tavernas-e-mercenarios.md`](tavernas-e-mercenarios.md) §12).

## 1. Resumo

Três comércios novos, todos no ecrã de trocas do kit e todos com o mesmo interruptor (`commerce` em
`systems`):

| Comércio | Quem vende | O quê | Liga a |
|---|---|---|---|
| **Cavalos** | o **negociante de cavalos** (`citymustgrow:horse_dealer`), um ofício nosso, no **Estábulo** (oficina nova, 3 graus, vilas de nível 4+) | cavalos do dia em **cartas de cavalo** (grau e números lidos antes de comprar), selas, armaduras de cavalo, cartas em branco; compra cavalos de volta a metade | Equitação (mais cavalos, melhores graus, melhores exemplares, desconto), perks de preço, XP de Comércio |
| **Bens de luxo** | o mercado de cada vila | 10 bens sem uso (seda, especiarias, anil, vinho, sal, peles finas, joias, incenso, porcelana, âmbar), cada um feito em duas paisagens | a curva de preços que já existe: barato onde se faz, caro onde não; vender longe ensina Comércio a dobrar |
| **Armas e escudos** | o **armeiro** (weaponsmith) e o **couraceiro** (armorer) da forja | as armas do mod (`core.arms`) e os escudos, mais à medida do nível do artesão | `offers/stall/<ofício>.json`, aberto a qualquer ofício por data pack |

![A banca do negociante de cavalos](img/comercios-banca.png)
![Os números de um cavalo na carta](img/comercios-cavalos.png)
![Bens de luxo no mercado de uma vila da selva](img/comercios-mercado.png)

## 2. Cavalos

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| Onde se vende | no mercado; uma banca à parte; um ofício | **ofício próprio** (`OwnProfession.HORSE_DEALER`, posto `saddle_rack`) numa **oficina nova**, o Estábulo (`Workshop.STABLES`: paddock com vedação, feno, bebedouro; um cavalete de selas por grau) | «se cabe no programa de crescimento»: cabe como as outras oficinas (`need/trades.json`, 24/32/40 habitantes, nível 4/5/6) e um negociante é gente, com cartão, falas e traje |
| Como se compra um cavalo pelo ecrã de trocas | entidade no resultado; item | **item: a carta de cavalo** (`citymustgrow:horse_deed`), com grau, velocidade, salto, vida e pelagem nos dados e no texto | o ecrã vanilla só troca itens; o jogador lê os números na dica antes de pagar |
| O que faz a carta | — | **usada**, traz o cavalo à frente do jogador: domado, selado, dele, com os números da carta; a carta gasta-se | «comprar um cavalo dá-o domado e selado» |
| Graus | um só; vários | **Pileca, Rocim, Corcel, Ginete de Guerra** (`HorseGrade`): limites próprios de velocidade (0,14–0,33), salto (0,45–0,95) e vida (15–30), preço base 8/16/32/56 | do cavalo de carroça ao do cavaleiro; dentro dos limites do vanilla |
| Os cavalos do dia | aleatório; determinístico | **determinístico** por negociante e dia (`SimRandom` da UUID do negociante e do dia): os mesmos para todos o dia inteiro; cada um vende-se **uma vez por dia** | não se rola outra vez a fechar e abrir |
| Equitação | só desconto; muda o que se vê | **muda o que se vê e o preço**: 3 cavalos + 1 por cada 5 níveis (máx. 7); Corcel a partir do nível 3, Ginete a partir do 6; o melhor de 1 + nível/7 olhares a cada número (melhores exemplares do grau); 1% de desconto por nível (máx. 15%) | «faz sentido para a trait de Riding»: um cavaleiro sabe ver um cavalo |
| Perks de Comércio | ignorar; contar | **contam** em pontos base (`Effect.PRICE`), limitados a 10% | a ficha já os dá ao mercado |
| Vender um cavalo | ao negociante diretamente; carta | **carta em branco** (uma folha de papel no negociante) usada no **próprio** cavalo domado **a 16 blocos de um negociante**: o cavalo passa a papel, sela e armadura voltam ao dono; o negociante compra a carta a **metade** do valor | uma carta não é um estábulo no bolso; metade nunca paga a compra (sem arbitragem: o melhor desconto deixa o preço em 81,5% do valor, a recompra em 60%) |
| Cavalos das tropas | — | **nunca** (o `Steeds` já os recusa a quem não é o soldado) | — |
| XP | nenhuma; Comércio | **Comércio**: cada esmeralda que muda de mãos na banca, como no mercado (`TRADED_EMERALD`) | — |
| Quando o jogador usa o negociante | cartão; banca | **banca** num uso simples, **cartão** a agachar | como o mercador da Mesa de Negócios |

## 3. Bens de luxo

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| Os bens | muitos; poucos | **10**, cada paisagem faz 1 ou 2 e quer os outros 8+ (`LuxuryGoods.STANDARD`, tabela no core) | rotas para todos os lados, sem uma tabela que ninguém lembra |
| Preço | curva nova; a do mercado | **a do mercado** (`price/goods.json`: base 0,5 a 3 esmeraldas, alvo 16 + 1 por habitante, raridade 1) | a curva já dá até ao dobro da base com stock 0 e cai com fartura: barato na origem (stock até 96), caro fora (stock ~0) — medido: a seda custa menos de 2/3 numa vila da selva do que nas planícies (GameTest) |
| Produção | cadeias; sistema próprio | **sistema diário próprio** (`LuxuryTrade`, depois dos do padrão): 0,1 por habitante e dia, até 96, sem sorteio (frações levadas dia a dia como as quotas do tesouro) | uma cadeia precisa de oficina e ofício; isto é da terra |
| Consumo | nenhum; ânimo | **gasto modesto**: 2% ao dia do que veio de fora, pelo menos 1 enquanto houver; o que a vila faz não se gasta | um mercado que comprou demais não fica preso a isso, e os preços recuperam; o ânimo fica por fazer (§6) |
| Origem | no nome; na dica | **na dica** (`LORE`): «Feito em: a selva, os cerejais» e «Não serve para nada, mas vale muito longe daqui» | o jogador sabe onde comprar e onde vender sem abrir o wiki |
| Texturas | vanilla; nossas | **pixel art nossa** gerada por Python (`tools/goods-art/goods.py`) | 16x16, uma paleta por bem |
| XP | a do mercado; mais | vender um bem **longe da origem** (numa vila de outra paisagem) ensina Comércio **mais uma vez** (`Practice.TRADE_RUN_EMERALD`, 3 XP por esmeralda, além dos 2 do mercado) | «Trade skill xp from selling goods»: a rota de comércio é a maneira de treinar Comércio |
| Caravanas | levar bens; não | **não nesta fatia**: as caravanas só levam comida e materiais (`TradeNeeds`) | ver §6 |

## 4. Armas e escudos

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| Quem vende | ofício novo; os da forja | **o armeiro e o couraceiro** vanilla, que a forja já tem (2.º e 3.º grau) | encaixa nos ofícios que existem |
| Que ficheiro | `offers/weaponsmith.json`; outra pasta | **`offers/stall/<ofício>.json`** (`WaresStall`) | o `offers/<ofício vanilla>.json` substituiria as trocas vanilla quando `trading.vanilla` está ligado |
| O que mostra | tudo; pelo nível | **todos os níveis até ao do artesão** (`VillagerData.level`): o aprendiz vende adaga, espada curta e dardos; o mestre o martelo de guerra | um artesão melhor tem mais para vender |
| Outros ofícios | código; dados | **dados**: qualquer ofício com `offers/stall/<caminho>.json` abre banca | um data pack junta o curtidor, o alfaiate... |
| Testes unitários | — | os itens do mod não existem num JUnit sem loader: os testes de ofertas ignoram `stall/` e uma GameTest verifica que todas as ofertas das bancas fazem itens conhecidos | — |

## 5. Como está feito

- `core.commerce` (puro): `LuxuryGood`, `LuxuryGoods`, `LuxuryTrade` (sistema diário), `HorseGrade`,
  `HorseStats`, `HorseLot`, `HorseDealing` (os cavalos do dia, preço, recompra, grau de um cavalo
  trazido). Uma regra do `ArchitectureTest` só o deixa ver o kernel, as vilas e os sistemas diários.
- `core.structure`: `Role.SADDLE_RACK` (fim do enum), `Palettes`, `Workshop.STABLES`, `Designs.Stables`.
- `common.commerce`: `LuxuryItems`, `HorseDeedItem`, `HorseDeeds`, `OpenStall` (o `Merchant` das bancas),
  `HorseStall`, `WaresStall`, `HorseDealers`, `Stalls` (o gancho do uso), `Commerce` (interruptor,
  sistema diário, XP das rotas).
- Ligações: `ContentHolder.also` junta o sistema diário ao simulador; `Markets.onOrder` avisa o
  `Commerce` de cada venda; `CityMustGrow.onEntityUse` tenta as cartas e as bancas antes dos
  pedidos e do cartão; os dois loaders registam os bens e a carta.
- Dados: `price/goods.json`, `offers/horse_dealer.json`, `offers/stall/{weaponsmith,armorer}.json`,
  `chain/stables_saddles.json` (o negociante faz selas: 3 couro + 1 ferro → 1 sela),
  `building/stables{,_2,_3}.json`, `need/trades.json`.
- Traje `horse_dealer` no `skinsmith` (casaco de montar, calções, botas altas, luvas, bolsa); as 152
  skins antigas ficaram iguais byte a byte.

## 6. Por fazer

- **Caravanas com bens de luxo**: o `TradeNeeds` passar a levar bens de onde sobram para onde faltam,
  com lucro para o tesouro da vila.
- **Ânimo**: bens de fora no stock contam como prosperidade (o `Mood` da crónica).
- **Cavalos à vista** no paddock do Estábulo (hoje o paddock está vazio).
- **Vendas guardadas**: o que cada negociante vendeu hoje vive em memória; um reinício traz os cavalos
  do dia de volta.
- Mais bancas por dados (curtidor, pastor) e um alfaiate próprio quando houver roupa para vender.

## 7. Estado

**Fatia 1:** feita no ramo `feat/comercios`.
