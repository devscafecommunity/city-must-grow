# Aprendizes: caminhos de ofício escritos à mão

> Pedido (2026-12-22): «Excelente, mas tive uma ideia sobre a forma de o obter [o livro-guia]: podem
> existir algumas MISSÕES que seguem um CAMINHO DEFINIDO e te permitem tornar-te APRENDIZ; não podes
> ser aprendiz de duas coisas ao mesmo tempo, tens de esperar até obteres a profissão antes de te
> tornares aprendiz de outra coisa. Como estas missões são ESPECÍFICAS e NÃO PROCEDURAIS, podemos
> fazer uma missão mais elaborada, trabalhada.»

Referências do pedido: Kingdom Come: Deliverance e Mount & Blade. O primeiro caminho é o do
**ferreiro**; por ele se recebe o livro «O Homem à Forja» (decisão [livros-guia](livros-guia.md)).
O caminho completo, com todas as falas nas duas línguas e os limiares reais, lê-se sem abrir o jogo
em [aprendizes-caminho-do-ferreiro.md](aprendizes-caminho-do-ferreiro.md) (gerado e mantido por
teste).

## 1. Estado

| Fatia | Estado |
|---|---|
| Regras puras (`core.apprentice`), formato de dados, caminho do ferreiro (10 capítulos), falas pt_pt/en_us, documento de revisão | **feito** |
| Porta de eventos da forja, objetivos detetados pelo jogo real, dados guardados por jogador, interruptor `apprenticeships` | **feito** |
| **Em jogo, pela ficha do mestre** (agachar + usar o ferreiro; separador das missões): pedir, ouvir, dizer que está feito, entregar a arma, deixar no arsenal, a escolha da encomenda, dizer que não há estrada, comprar outra vez o livro, abandonar (pergunta duas vezes) | **feito** (servidor testado; ecrã nunca visto no cliente) |
| Diário: capítulo em curso com objetivos e contagem, prazo, e o caminho inteiro (feitos / atual / por fazer) | **feito** (idem) |
| Efeitos no mundo: relação com o mestre e Conduta pelas recompensas, pela escolha e por abandonar; esmeraldas; prazo visto de 10 em 10 segundos; conversa com o ferreiro de outra vila; mestre «desaparecido» pelo censo | **feito** |
| Guarnições pelo grau na bancada (o teto de qualidade), obra-prima julgada, profissão | **feito** |
| Livro pelo caminho: entregue ao ser aceite; sem receita de mesa; sem venda a qualquer um; reposição por 1 esmeralda só a quem é ou foi aprendiz; capítulo «O Aprendiz de Ferreiro» no livro | **feito** |
| «Um soldado leva a tua lança»: dito ao autor (se estiver no mundo) quando a guarnição arma um soldado com uma arma dele | **feito** (GameTest pela promoção real de um soldado) |
| Passar sozinho à tarefa alternativa da viagem | **parcial**: automático só quando o mundo não tem mais nenhuma vila; havendo outras vilas, o jogador diz ao mestre que não há ferreiro («Dizer que não há ferreiro a quem ir») |
| O que a profissão dá: grau na ficha do jogador (estatísticas); preço de colega nas bancas dos ferreiros; saudação do mestre ao seu oficial e de qualquer ferreiro a um mestre; o arsenal compra armas a oficial/mestre com as esmeraldas da vila | **feito** (ecrãs nunca vistos no cliente) |
| As esmeraldas das recompensas dos capítulos saem do tesouro da vila do mestre | **feito**: paga o que a arca tiver (com a arca vazia o capítulo fecha na mesma, sem esmeraldas); o ouro do viajante não é da vila e é pago por inteiro |
| Obra-prima alcançada por jogo real a partir do capítulo 9 num GameTest | **por fazer** (os capítulos 1 a 7 são feitos com cliques reais; do 8 ao 10 o teste põe o jogador no capítulo) |

### Como se faz em jogo

1. **Agachado**, usa o ferreiro de armas (o uso simples abre a banca dele). No separador das missões
   aparece «O Caminho do Ferreiro»: *Ouvir* dá a fala dele, *Aceitar* é pedir.
2. Aceite, a mesma ficha passa a mostrar o capítulo. A linha de escolhas (`<` `>` e *Decidir*) traz o
   que se pode fazer: dizer que está feito (só com tudo feito), entregar a arma na mão, deixá-la para
   o arsenal, ouvir a tarefa outra vez, comprar o livro de novo, deixar o mestre.
3. O trabalho faz-se nas estações. Cada objetivo cumprido aparece por cima da barra de itens; com
   todos cumpridos, o chat manda voltar ao mestre.
4. O diário (o mesmo das missões) mostra o capítulo com a contagem e, a seguir, o caminho inteiro.

Não há ecrã nem pacote novo: um capítulo viaja como `QuestView` (ids abaixo de zero,
`ApprenticeCards.CHAPTER`/`PATH`/`OTHER_MASTER`/`BOOK`) e volta como `QuestAct`; o protocolo ficou na
versão 43. No cliente mudou só o `QuestScreen` (dias negativos = «Sem pressa»; o botão de abandonar
do diário não serve para aprendizagens).

## 2. Decisões

| # | Questão | Decisão | Porquê |
|---|---|---|---|
| 1 | Reutilizar `core.quest`? | Um tipo **escrito à mão** ao lado, `core.apprentice`. O `Quest` guarda só a oferta e refaz o plano a partir da fonte e do sorteio; um capítulo escrito não tem fonte nem sorteio, tem progresso por objetivo, reparos do mestre e grau. | Forçar um no outro obrigava a dar papéis e «twists» falsos a cada capítulo. O diário e a ficha devem mostrar os dois lado a lado (por fazer). |
| 2 | Onde vive o caminho | Dados: `data/<ns>/citymustgrow/apprenticeship/<ofício>.json`, lidos no mesmo recarregamento das armas (`Crafts`). | Como o resto do conteúdo; um pacote de dados pode acrescentar ofícios. |
| 3 | Falas | Chaves por convenção, `citymustgrow.apprentice.<ofício>.<capítulo>.<brief\|done\|goal.<id>\|remark.<id>\|...>`; o JSON não as lista. | Menos sítios para errar; o teste percorre a convenção e exige as duas línguas e que não sobre nenhuma. |
| 4 | Objetivos | `Goal`: N eventos de um tipo cujas palavras são exatamente `is` e cujos números ficam entre `min` e `max`. O mundo levanta `CraftEvent`s; as regras não sabem o que é uma forja. | O próximo ofício só acrescenta a sua fonte de eventos. |
| 5 | Limiares com nome | `"quality": "balanced"`, `"metal": "steel"` são lugares numa escada (`Scales`); o evento leva o mesmo lugar como número. | O JSON lê-se; a comparação é numérica. |
| 5b | Ecrãs | Os das missões, sem nada novo: a ficha do mestre e o diário recebem `QuestView`s feitas por `ApprenticeCards`. A fala do mestre aparece na ficha (e fica no chat). | O separador das missões já tinha oferta, passos, escolhas e «decidir»; um ecrã próprio seria o mesmo outra vez. |
| 5c | «Reputação» | É a **relação com o mestre** (`Acquaintances`), não há reputação por vila: `min_standing`, as recompensas `standing` e o custo de abandonar mexem nela. A Conduta mexe pelos valores do caminho (`conduct`), eixo a eixo. | É o que existe; uma reputação por vila seria um sistema novo. |
| 5d | Quem é o mestre | O habitante do censo (`InhabitantId` + `VillageId`), não o corpo. | Um mestre longe ou por carregar não está «desaparecido». |
| 5e | Onde se vende ao arsenal e quem paga | Na ficha de qualquer ferreiro de armas, não só na do mestre (um mestre já não tem mestre). Paga o tesouro da vila desse ferreiro; sem esmeraldas não compra. | A arma vai para o arsenal dessa vila, onde a guarnição se arma. |
| 5f | Grau na ficha | Uma estatística `craft.<id>` com o lugar do grau, que o cliente escreve por palavras. | Sem campo novo no pacote, sem subir a versão do protocolo. |
| 6 | Fim de capítulo | Com todos os objetivos feitos, o capítulo **fecha junto do mestre** (`report`). | É onde o mestre fala; e a escolha, quando há, faz-se aí. |
| 7 | Um de cada vez | No máximo uma aprendizagem; outro ofício só com a **profissão** do atual. Um segundo mestre recusa e diz porquê (`refuse.bound`). | Regra do pedido. |
| 8 | Abandonar | Permitido, sempre: guarda-se o grau atingido, perdem-se os capítulos desse grau, e durante `abandon_days` (3) **nenhum** mestre de nenhum ofício aceita o jogador; custa `abandon_standing` (10) de reputação na vila do mestre. | Ninguém fica preso; e largar não é uma forma grátis de trocar de ofício. |
| 9 | Mestre morto, vila perdida, mestre mudou de ofício | Qualquer outro mestre do mesmo ofício, em qualquer vila, fica com o aprendiz **no mesmo capítulo e com o que já fez** (`new_master`). Com o mestre vivo, outro recusa (`refuse.anothers`). | Nunca bloquear. «Desaparecido»: a vila já não existe, o censo dá-o por morto ou partido, ou o corpo (se estiver à vista) já não tem o ofício. Longe não conta. |
| 10 | Multijogador | Um `Ledger` por UUID de jogador (`ApprenticeSavedData`, com o overworld); vários jogadores podem ter o mesmo mestre. | |
| 11 | Profissão | Fica para sempre; podem juntar-se várias, uma a seguir à outra. | |
| 12 | Mundos antigos | Sem ficheiro, ninguém tem ofício; uma entrada ilegível é saltada, as outras ficam. Um caminho que já nenhum pacote traz não prende ninguém. | |
| 13 | Interruptor | `systems.apprenticeships` (por omissão ligado). Desligado: ninguém é aceite, nada conta, o grau vale «nenhum»; **a forja continua a ser de todos**. | Regra do projeto. |
| 14 | Prazo | Um capítulo com `days` recomeça quando o prazo passa sem estar feito (`late`): o que se fez para ele deixa de contar. | Um prazo sem consequência não é prazo; recomeçar nunca bloqueia. |
| 15 | Capítulo que precisa do que o mundo não tem | `needs` + `otherwise`: outros objetivos, ditos pelo mestre (`<capítulo>.otherwise`). | A viagem do oficial num mundo de uma só vila. |
| 16 | Teto de qualidade | As guarnições que não se forjam (punho, haste) saem na bancada **conforme o grau** de ferreiro de quem monta: sem ofício e aprendiz `common`, oficial `balanced`, mestre `tempered`; nunca pior do que foram feitas. | Era o que impedia passar de `balanced`. Quem não é ferreiro fica exatamente como estava. |

## 3. Formato dos dados

```json
{
  "profession": "minecraft:weaponsmith",
  "book": "man_at_forge",
  "min_standing": 0, "abandon_days": 3, "abandon_standing": 10,
  "chapters": [
    {
      "id": "blows", "guide": "anvil",
      "goals": [
        {"id": "forge_head", "event": "forge",
         "is": {"station": "smiths_anvil", "step": "forged", "slot": "head"},
         "max": {"cold_blows": 2}}
      ],
      "remarks": [
        {"id": "cold", "event": "forge", "is": {"station": "smiths_anvil", "step": "cold_blow"}}
      ],
      "reward": {"standing": 1}
    }
  ]
}
```

Campos de um capítulo: `goals` (obrigatório), `remarks` (falas do mestre, uma vez cada, nunca
obrigatórias), `needs` + `otherwise`, `choice` (lista de opções com `conduct`, `emeralds`,
`standing`), `reward`, `grants` (`journeyman`, `master`; o último capítulo dá `master`), `days`,
`guide` (capítulo do livro que o ensina). Um objetivo `ordered` só conta depois dos anteriores.

Eventos da forja (`event: "forge"`), levantados em `Stations.use` (os cliques do jogador; os passos
dos aldeões não contam): palavras `station`, `step` (`ForgeSteps.KNOWN`: load, light, pump, collect,
stoke, place, weld, take, template, blow, cold_blow, forged, shattered, fill, quench, grind,
assemble, burnt), `done`, `band` (ao tirar), `part`, `slot`, `material`, `quench`, `edge`, `family`;
números `cold_blows`, `hot_blows`, `grinding`, `tongs`, `quality`, `metal`, `own`. Outros eventos:
`deliver` (`to`: `master`, `armoury`) e `talk` (`who`: `master`, `other_master`).

## 4. O caminho do ferreiro

| # | Capítulo | Ensina | Objetivos (limiares reais) | Dá |
|---|---|---|---|---|
| 1 | Carvão e Lume | a forja | 2 carvões na forja; depois acendê-la | |
| 2 | O Fole e a Lupa | o forno | acender o forno; 8 foles; tirar lupa de ferro forjado ou melhor | |
| 3 | A Cor do Ferro | o calor | tirar da forja uma peça ao rubro, com tenaz | |
| 4 | Os Primeiros Golpes | a bigorna | forjar uma cabeça com ≤ 2 golpes a frio | |
| 5 | A Têmpera | a tina | temperar uma peça ao rubro | |
| 6 | A Mó | o fio | afiar até «afiado» | |
| 7 | Uma Lança para a Milícia | a bancada | montar uma lança (≥ comum); entregá-la, feita por ti, ao arsenal da vila | **oficial**, 4 esmeraldas |
| 8 | A Estrada do Oficial | o aço | falar com um mestre ferreiro de outra vila; tirar uma lupa de aço. Sem outra vila: lupa de aço e uma cabeça de aço sem golpes a frio | |
| 9 | A Encomenda da Guarnição | a palavra dada | 2 lanças tuas, equilibradas ou melhores, ao mestre em 6 dias; escolha: guarnição (honestidade +4, reputação +4) ou viajante (12 esmeraldas, honestidade −6, reputação −4) | 6 esmeraldas |
| 10 | A Obra-Prima | tudo | espada de armar de aço, tua, equilibrada ou melhor; o mestre devolve as que falham, com fala própria, até passar | **mestre (Ferreiro)**, 10 esmeraldas |

Os reparos do mestre (queimar a mão, ferro branco, golpe a frio, peça estilhaçada, fio fino
demais, ferro pobre, ...) estão no documento gerado. Os limiares são alcançáveis: o teste
`everyThresholdCanBeReachedAtTheRankItsChapterIsDoneAt` calcula, pelas regras reais, a melhor arma
de cada família no grau em que o capítulo se faz, e o GameTest percorre os capítulos 1 a 7 com
cliques reais nas estações.

## 5. O que o grau dá

| Grau | Guarnições na bancada | Bancas dos ferreiros | Arsenal | Outros |
|---|---|---|---|---|
| aprendiz | comuns | preço inteiro | não compra | o livro, uma vez; reposição por 1 esmeralda |
| oficial | equilibradas (lança de ferro forjado sai equilibrada; era comum) | 90% | compra | o seu mestre cumprimenta-o |
| mestre | temperadas (espada de aço sem falhas sai temperada; era equilibrada) | 75% | compra | qualquer ferreiro o cumprimenta como colega; livre para outro ofício |

O grau aparece na ficha do jogador, no separador das estatísticas, como «Ferreiro: Oficial»
(estatística `craft.<ofício>`, sem mudança de pacote).

**Vender ao arsenal** (ficha de qualquer ferreiro de armas, ação «Vender ao arsenal a arma que tens
na mão»): só armas feitas pelo próprio, de qualidade comum ou melhor, enquanto o arsenal lhes tiver
uso (`SmithOrders.wants`: serve uma necessidade da guarnição que nada no arsenal serve, ou o stock
para venda tem menos de 2) e só se as esmeraldas **da vila** chegarem. O ferreiro recusa com fala
própria: sem procura, sem dinheiro, ou «não é trabalho teu / não presta». Preço
(`SmithsCraft.worth`): 2 por arma de haste, 3 por arma de quatro peças; ×2 em aço ou melhor; ×1
comum, ×2 equilibrada, ×3 temperada, ×4 obra-prima. Uma espada de aço temperada de mestre vale 18.

## 6. Como acrescentar o próximo ofício

1. `apprenticeship/<ofício>.json` e o id em `Crafts.SHIPPED`.
2. As falas nas duas línguas, pela convenção (o teste diz as que faltam e as que sobram).
3. A fonte de eventos do ofício: uma porta como `Stations.Watch` no sítio onde o jogador faz o
   trabalho, e em `Apprentices` a tradução para `CraftEvent` (um tipo de evento novo, as suas
   palavras e números). As regras do `core` não mudam.
4. Se o grau der algo no trabalho, uma classe como `SmithsCraft`.
5. Um GameTest que faça os capítulos com o uso real.

Candidatos seguintes (decisão [oficios-proprios](oficios-proprios.md)): padeiro, caçador, e os
ofícios que já têm cadeia de produção própria.

## 7. Pendente (para depois)

- O que a tabela do ponto 1 marca «por fazer» ou «parcial».
- Nada disto foi visto no cliente (regra dos testes sem janela); NeoForge só compilado.
- As falas do mestre saem duas vezes: na ficha e no chat. Escolher uma só depois de ver em jogo.
- No separador das missões da ficha só cabe o título e a linha de ações; os objetivos com contagem
  leem-se no diário.
- Os rótulos das ações são compridos para a linha de escolhas da ficha: por ver se cortam.
- A reposição do livro custa `SmithWares.GUIDE_PRICE` (1 esmeralda): talvez pouco.
- O desconto de colega vale na **banca** do ferreiro (`WaresStall`); as ofertas vanilla do ferreiro (com `trading.vanilla` ligado) não mudam.
- A venda ao arsenal não tem teste com uma guarnição que peça armas (só o stock para venda, `SALE_STOCK`); a regra `SmithOrders.wants` tem teste unitário.
- Quem é avisado de que um soldado leva a sua arma é o jogador com o nome gravado na arma, e só se estiver no mundo nesse momento; nada fica guardado para depois.
