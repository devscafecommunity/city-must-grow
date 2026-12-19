# Tabernas e mercenários

> Pedido (2026-12-19): «adicionar tabernas como um edifício novo, e com isso vamos implementar o
> outro sistema interessante: recrutar mercenários ou NPCs únicos, como no Mount & Blade».
>
> No Warband e no Bannerlord as tabernas das cidades têm mercenários para contratar (paga-se uma
> quantia, juntam-se ao grupo ou à guarnição, recebem soldo) e companheiros únicos (heróis com nome e
> história, um preço ou uma condição para se juntarem, perícias, gostos e desgostos dos outros
> companheiros e do comportamento do jogador; podem ir-se embora), e ainda viajantes, corretores de
> resgates e menestréis.

Estado: **fatia 1 feita** no ramo `feat/tavernas-e-mercenarios` (por cima de `feat/mapa-arrumado`,
PR #184; entra depois dele). Ver §11.

## 1. Decisões

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| A taberna e a estalagem | a forma seguinte da estalagem (`inn_4`); um edifício novo ao lado | **edifício novo**, `citymustgrow:tavern`, ao lado da estalagem | o pedido diz «um edifício novo»; a estalagem é uma *oficina* (padeiro, estalajadeiro, bardo, com graus e cadeias de produção) e a taberna é um *sítio de gente de fora*: outra coisa, com outro gerador e outro interior. As duas convivem: uma vila de 20+ pessoas pode ter as duas |
| Como se desenha | modelo (template) à mão; gerador próprio | **gerador próprio** (`TavernGenerator`) sobre o `HouseGenerator` | como todos os edifícios do mod desde 12/2026: preço pelo material da planta (o stock paga), paletas por paisagem e nível, sem NBT |
| Interior | só a casa; balcão, mesas, barris, quartos | **balcão, barris, o lugar do taberneiro, mesas com cadeiras, quartos em cima** | é o que faz uma taberna ler-se como taberna |
| Quando a vila a quer | um nível; uma necessidade | **nível 3 (vila → *town*)** e a necessidade `hospitality` (14+ pessoas, comida para 3 dias, nenhuma taberna) | segue o padrão do mercado (nível 3, `commerce`); uma aldeia pequena não tem forasteiros a quem dar de beber |
| Quem está na taberna | o taberneiro só; mercenários; companheiros; viajantes, menestréis | **taberneiro, bandos de mercenários e companheiros** nesta fatia | o resto (viajantes que dão rumores, menestréis, corretores de resgates) é fatia 2+ |
| Mercenários | uma árvore própria «sem cultura»; as árvores das culturas | **as árvores das culturas** (`troop/<cultura>/*`): um bando é N soldados de uma tropa | reusa as 129 tropas, skins e figuras; uma árvore só de mercenários (§10 de `arvores-de-tropas.md`) fica para quando houver razão para ela |
| De que culturas | só a da vila; qualquer | **o primeiro bando da cultura da vila, o segundo de fora, o terceiro de qualquer** | sabor local e variedade |
| Rotação | ao dia; à semana | **à semana** (7 dias do mundo), semeada pelo mundo, pela vila e pela semana | como no M&B: volta-se à taberna mais tarde e há caras novas; determinístico, igual para todos os jogadores |
| Companheiros | gerados; uma lista escrita | **lista escrita em data pack** (`companion/<id>.json`, 8 nesta fatia) com as falas nos ficheiros de língua | heróis com história pedem texto escrito; um data pack pode juntar os seus |
| Onde estão os companheiros | um por taberna fixo; a passear | **um sítio por semana**, sorteado entre as tabernas do mundo, no máximo dois por taberna; quem não cabe anda na estrada | únicos no mundo e a mudar de sítio; quem joga procura-os pelo mapa |
| Séquito do jogador | não há; séquito que segue o jogador; só guarnição | **séquito que segue o jogador** (mercenários e companheiros) | o mod ainda não tinha grupo do jogador (a ficha prometia «Liderança que leva soldados consigo»). Deixar na guarnição de uma vila que o jogador comanda fica para a fatia 2 (§10) |
| Corpos do séquito | guardados com o mundo; dados como verdade | **os dados são a verdade, os corpos são efémeros** (`Actor#makeEphemeral`): voltam a nascer ao pé do jogador quando faltam | um séquito não se perde num chunk descarregado nem se duplica ao reentrar; o padrão das caravanas |
| Combate | IA nova; a dos soldados | **a dos soldados da vila**: persona da tropa (`combatant`), lutam com monstros, nunca com jogadores | nada de novo para afinar; o mesmo arco, besta, escudo |
| Preço e soldo | fixos; pela ficha | **por nível da tropa**, e a ficha dobra-os: Comércio desconta a contratação, Liderança o soldo e leva mais gente | as perícias da ficha (#183) mudam o jogo a sério, como prometido |
| Pagamento | stock da vila; bolsa do jogador | **esmeraldas do inventário do jogador** | o séquito é do jogador, não da vila |
| Quem não é pago | fica zangado; vai-se embora | **vai-se embora** no dia de pagamento | lealdade de mercenário; simples e claro |
| Multijogador | estado no cliente; servidor | **servidor**, por UUID (`TavernSavedData`); um companheiro é de um só jogador | anti-batota e unicidade |
| Interruptor | não; sim | sistema `taverns` em `systems` (desligado: nenhum taberneiro, nada à venda, ninguém é pago) | regra do projeto para mecânicas novas |

## 2. O pedido, por partes

1. **A taberna** (§3): edifício novo, gerado, com preço no stock, aberto no nível 3, pedido pela
   necessidade `hospitality`.
2. **Quem lá está** (§4, §5): o taberneiro, três bandos de mercenários por semana e os
   companheiros que lá se sentam essa semana.
3. **Contratar** (§6, §7): preço, soldo, o séquito que segue o jogador e luta, pago todos os dias.
4. **O ecrã** (§8) e **o mapa** (§9).

## 3. A taberna

- `data/citymustgrow/citymustgrow/building/tavern.json`: nível 3, abrigo, gerada (`type: tavern`,
  2 pisos, 3 camas, 9–13 × 11–15).
- `data/citymustgrow/citymustgrow/need/hospitality.json`: pressão 7, quando há 14+ pessoas e comida
  para 3 dias; responde com a taberna enquanto não há nenhuma.
- **Gerador** `core.structure.TavernGenerator` (`tavern`, versão 1): desenha uma casa de dois pisos
  do `HouseGenerator` (as paredes, o telhado, a porta, a escada e as camas em cima — os quartos dos
  viajantes) e mobila o rés-do-chão, peça a peça, cada uma só se a casa continuar sã (o
  `VoxelValidator`: camas, escada e o lugar do taberneiro alcançáveis da porta):
  - **o balcão** contra a parede mais longe da porta: barris encostados à parede (dois, três se
    couber), o **lugar do taberneiro** à frente deles (`Anchor.Kind.WORK_SPOT`, virado para a sala)
    e o balcão (lajes por cima) à frente dele, aberto de um lado para ele entrar;
  - **mesas**: uma laje no chão, uma cadeira (degrau) de cada lado, de costas para a mesa, com o
    chão à volta livre (nenhuma mesa encostada a outra), longe da porta; até quatro;
  - uma casa onde o balcão não cabe é trocada pela seguinte tirada da semente.
- O preço é o da planta (o `bill` dos blocos, como em todos os geradores): ~340 de material numa
  taberna de pedra; a vila só a começa quando o stock chega, como qualquer obra.
- **Taberneiro**: persona `citymustgrow:tavern_keeper`. Um trabalho periódico
  (`Taverns#keep`, de 5 em 5 s) põe um no lugar dele em cada taberna que está de pé e a ser vista,
  com o nome «Taberneiro de <vila>», e fá-lo voltar para trás do balcão se se afastar. Não é do censo
  (não é ofício do povo nem combatente).

## 4. Mercenários

- Cada taberna tem **três bandos por semana** (`core.tavern.TavernRoster`): o primeiro da cultura da
  vila (a da sua paisagem, decisão `arvores-de-tropas` §2), o segundo de uma cultura de fora, o
  terceiro de qualquer das duas.
- Um bando é **N soldados de uma tropa** sorteada entre os níveis 2 e o que a vila permite
  (`nível da vila`, no máximo 5: as elites do nível 6 não se alugam). Quanto melhores, menos: nível 2
  4–6 homens, 3 3–5, 4 2–4, 5 1–2.
- Sorteados pela semente do mundo, a vila e a semana: a mesma taberna mostra o mesmo a toda a gente
  a semana inteira. Um bando contratado **desaparece da taberna para todos** até à semana seguinte.

## 5. Companheiros

`data/citymustgrow/citymustgrow/companion/<id>.json` (`common.tavern.CompanionFiles`):

```json
{"name": "Osk", "culture": "citymustgrow:taiga", "woman": false,
 "troop": "citymustgrow:troop/taiga/man_at_arms", "story": 3,
 "skills": {"combat": 10, "riding": 3}, "traits": ["gruff", "brave"],
 "price": 60, "wage": 4, "min_level": 3, "likes": ["zarifa"], "dislikes": ["mirela"]}
```

As palavras estão nos ficheiros de língua: `citymustgrow.companion.<id>.origin`,
`.story.<1..n>` e `citymustgrow.companion.trait.<traço>`.

Os oito desta fatia, um por cultura:

| Id | Nome | De onde | Tropa | Perícias | Preço / soldo / nível | Gosta | Não suporta |
|---|---|---|---|---|---|---|---|
| tomas | Tomás de Valcorvo | sargento da Coroa das Planícies | homem de armas | combate 8, liderança 5 | 40 / 3 / 2 | ilka | zarifa |
| zarifa | Zarifa | guarda de caravanas das Dunas | lanceira | comércio 7, combate 4, lábia 3 | 30 / 2 / 1 | osk | tomas |
| osk | Osk | huscarle exilado da Taiga | homem de armas | combate 10, equitação 3 | 60 / 4 / 3 | zarifa | mirela |
| ilka | Ilka | caçadora das Neves | arqueira | pontaria 9, equitação 2 | 35 / 3 / 2 | tomas | — |
| mirela | Mirela | ervanária do Pântano | batedora | lábia 6, pontaria 3 | 20 / 2 / 1 | kofi | osk |
| kofi | Kofi | batedor da Savana | batedor | equitação 8, pontaria 4 | 25 / 2 / 1 | mirela | ramiro |
| ramiro | Ramiro | engenheiro de cerco do Desfiladeiro | besteiro | engenharia 6, pontaria 5 | 45 / 3 / 2 | — | kofi |
| itzel | Itzel | escaramuçadora da Selva | batedora | pontaria 6, combate 5 | 30 / 2 / 1 | ilka | — |

- **Onde estão** (`core.tavern.Whereabouts`): cada companheiro livre senta-se numa taberna do mundo
  por semana (sorteada pela semente do mundo, a semana e o seu id); no máximo dois por taberna; quem
  não cabe tenta as tabernas seguintes e, se todas estão cheias, anda na estrada. Quem segue um
  jogador não está em taberna nenhuma.
- **Condições para se juntar** (`core.tavern.Hiring`, por esta ordem; a primeira que falha é a
  resposta): já te segue; segue outro jogador; o teu nível principal é baixo (`min_level`); o séquito
  está cheio; não anda com alguém que já te segue (`dislikes`, sentido nos dois sentidos); não tens as
  esmeraldas.
- **Um por mundo**: quem tem um companheiro lê-se dos séquitos (`TavernSavedData#owner`), nunca há
  dois donos. Um companheiro que cai em combate deixa o séquito e volta às tabernas.

## 6. Preço e soldo

Por nível da tropa (`core.tavern.Terms`):

| Nível | 1 | 2 | 3 | 4 | 5 | 6 |
|---|---|---|---|---|---|---|
| Contratar (por homem) | 3 | 6 | 12 | 20 | 32 | 50 |
| Soldo por dia (por homem) | 1 | 1 | 2 | 2 | 3 | 4 |

A ficha do jogador (#183) muda-os:

- **Comércio** desconta a contratação: 1 ponto por nível de Comércio e 1 por cada 10 pontos-base dos
  perks de preço (Regateiro 150, Mercador 100, Mestre Mercador 50). Nunca mais de **30 %**.
- **Liderança** desconta o soldo (1 % por nível, até 20) e leva mais gente: o séquito leva
  **4 + nível de Liderança ÷ 2 + 2 por cada guarda** que os perks de Liderança dão (Capitão +1,
  Comandante +1, Senhor da Guerra +2).
- Arredonda-se para cima e nunca fica de graça.
- Um companheiro tem o seu preço e soldo (a tabela do §5), sem desconto nesta fatia.

**Dia de pagamento** (`core.tavern.Payroll`): a cada dia do mundo cada um do séquito ganha o seu
soldo. A bolsa paga por ordem de chegada, por cada dia em dívida (no máximo 2: uma noite fora do jogo
não arruína ninguém); quem não é pago vai-se embora («X deixou-te: não lhe pagaste»).

## 7. O séquito

- Não havia grupo do jogador; agora há: **mercenários e companheiros seguem o jogador**
  (`Retinue`, por UUID).
- Cada um tem um corpo (`common.tavern.RetinueBodies`): um ator da persona da sua tropa, com a
  etiqueta `citymustgrow.retinue`, nome «Infante das Planícies (mercenário)» ou o nome do
  companheiro (com a sua cara: o corpo de um companheiro tem sempre o mesmo UUID). Os corpos:
  - andam atrás do jogador a mais de 5 blocos, são postos ao lado dele a mais de 32 (ou noutra
    dimensão);
  - lutam como os soldados (alvo: monstros; nunca jogadores) e largam uma luta a mais de 20 blocos do
    jogador para o seguir;
  - **não se guardam com o mundo**: quando faltam (reentrada, viagem, servidor reiniciado) nascem de
    novo ao pé do jogador; quando o jogador sai, os corpos saem com ele;
  - um morto é contado: o séquito perde-o («X caiu em combate»).
- Não contam como população de nenhuma vila: não têm vila (o censo só adota atores da própria vila).

## 8. O ecrã da taberna

Usar o taberneiro abre o **ecrã da taberna** (`client.tavern.TavernScreen`, do kit, cabe em 854×480
com escala 2):

- **Título** «Taberna de <vila>», com a bolsa e o séquito (`2/6`, vermelho se cheio).
- **Separador Mercenários**: a lista dos bandos (cara, arma, «4 × Infante das Planícies», nível e
  soldo de cada um, preço, **Contratar**) e, ao lado, o palco com um deles inteiro em 3D (Stages e
  Figures, #182). O que não se pode ter agora diz porquê no tooltip do botão (já contratado, séquito
  cheio, faltam esmeraldas).
- **Separador Companheiros**: os nomes de quem lá está, o **cartão** (de onde vem, a história em
  três linhas, as perícias, o feitio, de quem gosta e quem não suporta, o que pede) com **Convidar**,
  e o palco com o companheiro em 3D.
- **Rodapé**: os descontos, o soldo diário do séquito e quantos dias faltam para mudarem as caras.
- Protocolo **32**: `TavernView` (servidor → cliente) e `TavernAct` (cliente → servidor: contratar
  o bando N, convidar o companheiro X). O servidor confere tudo de novo (o jogador está ao balcão, o
  bando ainda lá está, o companheiro está livre e sentado ali, as esmeraldas) e responde com a taberna
  como ficou, e com uma linha na barra de ação.

![Mercenários](img/taberna-mercenarios.png)
![Bando contratado](img/taberna-bando-contratado.png)
![Companheiro](img/taberna-companheiro.png)

## 9. No mapa

Pelo ponto de extensão do mapa (`MapParties`, decisão `mapa-do-reino` §7):

- `party/tavern` (caneca): cada taberna onde há companheiros esta semana, com os nomes deles na placa
  e a vila por baixo.
- `party/retinue` (escudo azul): o séquito de cada jogador, onde estão os seus corpos, com o nome do
  jogador e quantos são.

## 10. Roadmap

- [x] **Fatia 1** (esta): a taberna (gerador, dados, necessidade, taberneiro); bandos semanais das
  árvores das culturas; oito companheiros em data pack; preço e soldo com a ficha; séquito que segue
  e luta; dia de pagamento; ecrã com figuras 3D; tabernas e séquitos no mapa; interruptor `taverns`.
- [ ] **Fatia 2**: deixar mercenários na **guarnição** de uma vila que o jogador comanda (passam a
  ser soldados dela, sem soldo do jogador, contam como população); **dispensar** um membro; um
  painel do séquito na ficha (quem segue, soldo, vida); companheiros com experiência e promoções
  pela árvore da sua tropa.
- [ ] **Fatia 3**: a **moral** e as opiniões dos companheiros sobre o que o jogador faz (ferir gente
  da vila, cumprir missões, saquear) e uns sobre os outros (`likes`/`dislikes` a contar no dia a dia),
  e companheiros que se vão embora descontentes; conversas com eles (linhas como as das pessoas).
- [ ] **Fatia 4**: **viajantes** que vendem rumores (uma origem de missões), **menestréis**,
  **corretores de resgates**; bebidas e comida na taberna (a cerveja da estalagem); missões de
  companheiros (a condição para se juntar ser uma missão em vez de um preço).
- [ ] **Depois**: o séquito a cavalo, quando os atores montarem; mercenários sem cultura
  (`troop/mercenary/*`); bandidos no mapa a quem o séquito dá caça.

## 11. Estado (fatia 1)

- `core.structure.TavernGenerator` e `core.tavern` (`Terms`, `MercenaryBand`, `TavernRoster`,
  `Week`, `Companion`, `Whereabouts`, `Retinue`, `Payroll`, `Hiring`), com uma regra própria no
  `ArchitectureTest`.
- `common.tavern`: `CompanionFiles`, `Companions` (reload listener), `TavernSavedData`
  (`citymustgrow_taverns`, com o overworld), `TavernPlaces`, `Purse`, `RetinueBodies`, `Taverns`
  (a fachada: taberneiro, vista, contratar, seguir, pagar, mapa).
- Protocolo 32: `TavernView`, `TavernAct`, registados nos dois loaders.
- Cliente: `TavernScreen`, `TavernWords`; `MarkerKinds.TAVERN`/`RETINUE`, `MarkerIcon.TANKARD`.
- Testes: `TavernGeneratorTest`, `TavernRulesTest` (core), `TavernPayloadsTest` (protocol),
  `ShippedTavernsTest` (common: companheiros, línguas, necessidade, saves), GameTests
  `TavernGameTests` (uma vila que quer taberna ergue-a e o taberneiro abre-a; um bando contratado
  segue; quem não é pago vai-se; um companheiro junta-se uma vez por mundo) e o client GameTest
  `TavernClientTests` (taberna, contratar com o rato, cartão de companheiro, convidar, séquito no
  mundo).
