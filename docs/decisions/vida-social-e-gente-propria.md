# Vida social à KCD e M&B, e gente própria em vez dos villagers vanilla

> Pedido (2026-12-18): "Nossas referências principais para a parte social são Kingdom Come
> Deliverance e Mount and Blade; adiciona mais mecânicas sociais, pode até ter casamento, porém não
> quero que seja um Comes Alive 2.0, tem de ter mais nuances. A mecânica dos presentes é boa: dá um
> motivo para o jogador interagir. Podemos acabar com os villagers vanilla, usar skins de jogador;
> se forem agentes, programamos as nossas lógicas por completo."
>
> Respostas do utilizador às perguntas:
>
> - Skins: gerar as nossas por código, inspiradas na coleção *Medieval History Skins* do Planet
>   Minecraft, e deixar uma pasta de resource pack onde quem joga põe as skins que quiser, para uso
>   pessoal.
> - Villagers: "todos os villagers vanilla viram os nossos, até as características de villager
>   devem sair (nariz, rosto grande); eles podem parecer-se com Steve/Alex. Tudo será substituído
>   pelo nosso sistema: quando um villager nasce, a entidade é substituída, para não partir outros
>   mods".

## 1. O que isto revê

A decisão `villagers-oficios-e-governacao.md` dizia: "ofícios sem ferramentas ficam villagers
vanilla, estendidos com módulos no `Brain`". Esse ponto deixa de valer. **Toda a gente da vila passa
a ser o nosso agente**, com corpo de jogador. Continuam a valer:

- o censo como fonte da população;
- a conversão para militar e de volta;
- o jogador influencia, não microgere.

## 2. Mecânicas sociais (KCD + M&B, com nuance)

O princípio é que nada é automático nem garantido. Cada mecânica depende de três coisas: quem a
pessoa é (o feitio), o que o jogador tem feito (a conduta) e o momento (o estado da vila, a rotina,
quem está a ver).

| Mecânica | Referência | Como funciona aqui |
|---|---|---|
| **Conduta** | traços do M&B | Quatro eixos por jogador, de −100 a 100, que as aldeias acabam por conhecer: **generosidade** (presentes, favores), **honestidade** (favores cumpridos ou abandonados), **misericórdia** (bater ou matar gente da vila), **valentia** (matar monstros dentro da vila). Cada feitio dá peso a um eixo: o alegre à generosidade, o rabugento à valentia, o tímido à misericórdia, o sensato à honestidade e o tagarela à fama, que é a soma de todos. A primeira impressão de um desconhecido vem daí. |
| **Testemunhas** | crimes no KCD | Bater ou matar só é conhecido por quem viu: as pessoas da vila a 16 blocos com linha de vista, e a vítima se sobreviver. Os outros sabem no dia seguinte, pelo boca-a-boca, a metade do efeito. Sem testemunhas e com a vítima morta, ninguém sabe quem foi. A família fica de luto, mas não culpa o jogador. |
| **Persuadir, intimidar, impressionar** | verificações de fala do KCD | Quando a pessoa recusa um tema (a um desconhecido, a quem desconfia, a quem está a trabalhar), o cartão oferece duas tentativas: **persuadir**, que pesa a relação e a honestidade, e **intimidar**, que pesa a armadura vestida e a valentia; impressionar conta com roupa rica (ouro). O sucesso tem uma probabilidade, sorteada de forma determinista por pessoa e dia, e há uma tentativa por dia. Se correr mal, a relação desce. Intimidar com sucesso também desce, mas a pessoa conta o que sabe. |
| **Corte e casamento** | corte do M&B | Ver a secção 3. |
| **Ciúmes e infidelidade** | — | Cortejar uma segunda pessoa, ou alguém já casado, é visto: a outra pessoa e o cônjuge sentem-no e a vila comenta. |

## 3. Casamento, com nuance (não é um Comes Alive)

Cortejar demora dias e pode falhar em cada passo. Não há filhos com o jogador, nem casamento num
clique.

1. **Começar a cortejar.** Exige:
   - ser amigo da pessoa (relação ≥ 41);
   - ser adulta, não soldado, sem cônjuge;
   - o jogador não estar já a cortejar ninguém nem casado.
   
   Quem tem um feitio que reprova a conduta do jogador recusa e fica fechado durante 30 dias.
2. **Corte.** Uma cena por dia (a ação "Cortejar"). Cada cena soma progresso conforme a
   compatibilidade entre o feitio e a conduta, por exemplo: o sensato quer honestidade, o rabugento
   valentia. O progresso também sobe com presentes adorados e desce com gestos mal recebidos, com
   dias de luto, ou se o jogador bater em alguém. Cenas falhadas existem e são ditas.
3. **Bênção da família.** Os pais e irmãos vivos têm de estar pelo menos neutros com o jogador. Se
   um não estiver, a pessoa diz quem se opõe, e o jogador tem de conquistar essa pessoa primeiro.
4. **Pedido.** Exige progresso a 100, a relação de confidente (> 75) e um dote de 8 esmeraldas, que
   vai para o stock da vila. O dote pesa-se como no M&B: pedir sem ele é recusado.
5. **Casados.** O casamento fica registado: a pessoa fica marcada como cônjuge do jogador e não casa
   com mais ninguém da vila. Efeitos:
   - a família do cônjuge sobe 10 na relação com o jogador;
   - o cônjuge cumprimenta à sua maneira, dá lembranças com mais frequência e fala do jogador nas
     conversas ouvidas.
   
   Se o cônjuge morrer, o jogador fica viúvo, e a família lembra-se.

Este é o casamento **nobre**. Há outros tipos, para o jogador e para os aldeões entre si: ver §8.

## 4. Gente própria

1. **Corpo.** Modelo de jogador (Steve ou Alex, braços largos ou finos), sem nariz nem cabeça de
   villager. A skin é escolhida de forma determinista pela pessoa do censo e veste-se conforme o
   ofício e o estatuto.
2. **Skins geradas.** `tools/skins.py` compõe camadas: pele, olhos, cabelo e barba, roupa base por
   ofício (túnica, avental, cota, hábito), capuz ou chapéu, e acessórios por estatuto. São
   inspiradas na coleção indicada, mas nenhuma é copiada. Há uma pasta de resource pack,
   `assets/citymustgrow/textures/entity/people/custom/`, cujas skins substituem as geradas por ordem:
   o jogador mete lá as que descarregou, para uso pessoal.
3. **Substituição.** Quando um villager vanilla entra no mundo (gerado, nascido ou convocado), a
   entidade é trocada pelo nosso agente, que fica com:
   - o UUID do censo;
   - o nome;
   - o ofício: a profissão passa a ofício nosso, e as trocas vanilla deixam de existir; o mercado e
     os pedidos substituem-nas;
   - a casa.
   
   A troca faz-se no evento de entrada no mundo, não por mixin no villager, para não partir outros
   mods. Os outros mods que procurarem `Villager` deixam de os ver: é o preço da escolha.
4. **Comportamento.** O nosso `Brain`: dormir na cama, trabalhar no posto, juntar-se no sino,
   esconder-se em ataques, procriar pelo censo, conversar. Os golems de ferro passam a ser chamados
   pela defesa.

## 5. Fases e PRs

1. **Conduta, testemunhas, persuasão e intimidação, corte e casamento.** Tudo no `core`, servidor,
   cartão e falas. *Esta leva.*
2. **Corpo e skins.** Modelo de jogador nos agentes, gerador de skins e pasta de resource pack.
   *Esta leva, se der tempo; senão é a seguinte.*
3. **Substituição dos villagers.** Começa pelo agente "aldeão" com rotina (cama, trabalho, sino) e
   pela troca na entrada no mundo. Os GameTests que criam villagers têm de passar a criar agentes.
4. **Fim das trocas vanilla.** Os ofícios de trocas (bibliotecário, cartógrafo...) servem o mercado
   e os pedidos.

## 6. Decisões em aberto (com o default escolhido)

| Questão | Default |
|---|---|
| A conduta é de cada aldeia ou do mundo inteiro? | Do mundo. As aldeias sabem-na pela fama, mas só um desconhecido a usa como primeira impressão; quem conhece o jogador usa a relação |
| Dote | 8 esmeraldas para o stock da vila |
| Cônjuge vem viver para a casa do jogador? | Não nesta fase. Fica na vila; a casa do jogador não é coisa da vila |
| Filhos com o jogador | Não (para não ser um Comes Alive) |
| Separação ou divórcio | Não. Um casamento infeliz fica infeliz e dá falatório (§8) |
| Quem foge sai da vila? | Não. Foge e volta casado; a população não muda por isso (a simulação fica determinística) |
| Casamento entre vilas aliadas | Fica para depois: o censo só conhece a sua vila (§8, por fazer) |

## 7. Feito nesta leva

**Fase 1, social.** O `core` ganhou:

| Classe | O que faz |
|---|---|
| `Conduct` | os quatro eixos e os traços |
| `Speech` | persuadir e intimidar; a aparência conta a armadura e o ouro vestido |
| `Courtship` | começar, cenas, pedido, casamento e viuvez |
| `Acquaintances.deed` com testemunhas | e `spread`, que espalha a notícia no dia seguinte |
| `Census.wedOutsider` | quem casa com um jogador deixa de estar solteiro para a vila |

No cartão há uma linha nova: Persuadir, Intimidar, Cortejar e Pedir em casamento. O cônjuge
cumprimenta à sua maneira e dá lembranças de 3 em 3 dias. O casamento fica na crónica da vila.

O que ainda não está feito:

- o cônjuge a falar do jogador nas conversas ouvidas;
- o ciúme de quem é cortejado quando o jogador corteja outra pessoa (só o cônjuge sente);
- o cônjuge morto deixa o jogador viúvo, mas a família ainda não tem falas de luto próprias.

**Fase 2, corpo e skins.**

- O agente usa o modelo do jogador (`ModelLayers.PLAYER`, braços largos para toda a gente, por
  agora) e a armadura do jogador.
- O `tools/skinsmith` (ferramenta à parte, só Python e Pillow; ver o README) gera 96 skins: 12
  trajes, com 8 pessoas em cada, 4 homens e 4 mulheres. A pré-visualização 3D, de frente e de costas,
  está em `img/gente-skins.png`.
- As skins não são planas: a camada de fora leva o que se destaca (madeixas com falhas, franja,
  barba, chapéus, cinto com fivela, punhos, bordas das botas, sobrevestes, capas, placas e
  correias), e a base leva a sombra logo abaixo. É vanilla, sem mods. O mesmo
  `skinsmith lift` dá relevo a uma skin plana de outra pessoa, e o `skinsmith render` mostra
  qualquer skin em 3D sem o jogo.
- **A cara segue o nome** (playtest 2026-12-19: nomes de mulher com caras de homem). O nome próprio
  diz se é homem ou mulher (`PersonNamer.feminine`: a lista das mulheres; um nome de fora, pelo
  «a» final). O censo veste cada corpo do seu sexo (`Actor.sex`, sincronizado e guardado), e
  `ActorView.look(quem, sexo, traje)` escolhe entre os homens do traje (a primeira metade) ou as
  mulheres (a segunda). Um ator que nenhum censo nomeia fica com qualquer uma, como antes.
- **Caras nos ecrãs.** O cartão, o Censo e a Guarnição desenham a cara de cada pessoa ao lado do
  nome (`Face`: traje, quem é e sexo; o widget `Portrait` do kit), a mesma skin que veste no mundo.
- `PeopleSkins` escolhe a skin pelo traje e pela pessoa. Se um resource pack tiver
  `textures/entity/people/custom/*.png`, essas substituem as geradas, para toda a gente.
- Nada disto foi visto no jogo: só foi verificado headless e numa pré-visualização desenhada a partir
  da skin.

**Fase 3, substituição dos villagers.**

- **O aldeão é um agente.** `Actor` com a persona `citymustgrow:townsfolk` (classe `Townsfolk`; a
  persona vem do data pack se existir, senão de uma constante). Guarda o ofício de villager na
  `VillagerLife`: profissão, nível, experiência e trocas. Implementa `Merchant` e
  `VillagerDataHolder`: troca como um villager, sobe de nível pela experiência das trocas e recebe
  as trocas do nível seguinte da tabela vanilla (`VillagerTrades.TRADES`). As trocas só abrem com o
  `vanillaTrading` ligado. O uso abre sempre o cartão, e as trocas abrem a partir dele (botão
  «Trocas», no ecrã de trocas do kit, decisão [`missoes.md`](missoes.md) §1).
- **Lugares (`Lodgings`).** Os mesmos POI que um villager usa, para partilhar camas, postos e sinos
  com villagers de outros mods ou mundos antigos:
  - uma cama (`HOME`);
  - um posto de trabalho, que dá a profissão a quem não a tem;
  - o sino (`MEETING`).
  
  O agente reclama o que lhe falta e larga o que desapareceu. Quem nunca trocou e perde o posto
  esquece a profissão. Larga tudo ao morrer, ao ir embora ou ao assumir um ofício.
- **Rotina (`RoutineGoal` + `core.village.DayPlan`).** O horário é o dos villagers vanilla:
  - acordar (0–2000);
  - trabalho no posto (2000–9000), onde repõe as trocas uma vez por dia;
  - o sino (9000–11000);
  - tempo livre (11000–12000);
  - cama (12000–24000), onde dorme a sério (`startSleeping`).
  
  As ordens da defesa vêm primeiro: abrigar, ficar em casa, fugir (`CivilianCommands`, agora pela
  navegação). Foge de monstros e entra em pânico quando é atingido. As crianças têm meio tamanho e
  crescem quando o censo diz que são adultas.
- **A troca (`VillagerSwap`).** Quando um villager entra no mundo (gerado, nascido, curado ou
  carregado de um mundo antigo), no tick seguinte fica no lugar dele um aldeão que herda:
  - o mesmo UUID, por isso o censo, a memória social e tudo o que conhecia o villager continuam a
    conhecê-lo;
  - o nome, o ofício, a vida e a saúde;
  - a cama, o posto e o sino.
  
  Faz-se nos eventos de entrada de cada loader (Fabric `ENTITY_LOAD`, NeoForge
  `EntityJoinLevelEvent`), sem mixin. A câmara fundadora (worldgen) já cria aldeões diretamente.
- **Monstros (`Prey`).** Zombies e raiders só procuram `AbstractVillager`. Uma vez por segundo, um
  que não tenha alvo e veja um aldeão a 16 blocos ou menos passa a tê-lo como alvo. Não se mexe nos
  goals dos monstros.
- **Ofícios sem troca de corpo.** Alistar-se (guarda, lenhador, construtor...) e voltar à vida de
  aldeão é o mesmo agente a mudar de persona. Já não se cria nem se apaga uma entidade.
- **Sistemas migrados de `Villager` para aldeão:** censo (corpos, nascimentos, estranhos, nomes),
  ofícios, trabalho físico, defesa, cuidados, oficinas vivas, artesãos, cartógrafos, pedidos,
  mercado, queixas, cartão, painel do censo, conversa e detetor de povoações. Os GameTests criam
  aldeões (`GameTestSupport.townsfolk`) em vez de villagers.

O que ainda não está feito:

- **Golems.** Os villagers chamavam golems de ferro; os aldeões não. A §4.4 diz que passa a ser a
  defesa a chamá-los, e isso ainda falta.
- **Procriação.** Só pelo censo: a simulação faz nascer pessoas, e o censo dá-lhes corpo de criança
  junto a uma cama. Não há procriação no mundo.
- **Fofoca e reputação vanilla.** Preços que baixam com a reputação e a cura de zombies que baixa
  preços deixaram de existir; a reputação é a da vida social.
- **Trocas.** As profissões de trocas continuam com as trocas vanilla até à fase 4.
- **Aparência.** As mulheres continuam com braços largos (Alex) e os sons ainda são os dos
  villagers.
- **Por verificar:** cliente (modelo a dormir, trocas no ecrã), NeoForge e mundo real.

![As 96 skins geradas, de frente](img/gente-skins.png)

## 8. Tipos de casamento, para todos, e a lore que deixam

> Pedido (2026-12-18): "o sistema de casamento atual funciona bem para casamentos nobres mas não
> existem só casamentos nobres". Tipos: "quantos mais melhor (...) plebeu/de aldeia, fuga,
> arranjado, conveniência etc. Além disso isto não se aplica apenas ao player: é um sistema que gera
> lore para o jogo, então é player, villager etc."

### 8.1 Os tipos (`core.village.Wedding.Kind`)

| Tipo | Quando | Custo para o jogador | Consequências | Crónica |
|---|---|---|---|---|
| **Nobre** | Casas de posses, com afeto | Corte a 100 e 8 esmeraldas de dote | Família +10 | Sim |
| **De aldeia** | Gente simples que se gosta | Corte a 60 e 6 pães para a festa no sino | Família +10, vila +3 (a festa) | Não, só falatório |
| **Fuga** | As famílias opõem-se e há amor | Corte a 60, confidente, botão "Fugir" | Família −30, vila −2, honestidade −4; entre aldeões, o par sai da vila uns dias (§8.7) | Sim |
| **Arranjado** | As famílias (ou o ancião) decidem por interesse | Nada: a família oferece a mão a quem tem boa fama (≥ 25) e é amigo dela | Família +15; o cônjuge começa frio | Sim |
| **Conveniência** | Proteção ou pão: viúva e guarda, aldeia com fome | Valentia ≥ 20; pão se a vila racionar | Família +5; pouco afeto | Sim |
| **Segundas núpcias** | Viúvo(a) depois do luto (7 dias) | 3 pães, sem dote | Família +10 | Não |
| **Dispensa** | Primos (partilham um avô), só com clérigo na vila | Não se aplica ao jogador | — | Sim |

Parentes próximos (pais, filhos, irmãos) nunca casam. Não há separação: um casamento pode ser
feliz ou infeliz, e é disso que se fala.

### 8.2 Aldeões entre si (`core.village.Matchmaking`)

Substitui o emparelhamento ao acaso do censo. Corre quando os nascimentos precisam de casais, e só
faz os casais que faltam.

1. **Afeto do par** (−100 a 100): amigos +45, rivais −35, nada +10 (`Bond`), mais o quanto os
   feitios combinam (`Temper`: alegre com tímido +8, dois rabugentos −10...) e um pouco que é só
   deles (−15 a 15).
2. **Casas.** A casa é o apelido. Uma casa é *de posses* se alguém dela, ou um dos pais, tem um
   ofício. Duas casas podem estar de **rixa**, tiradas do nome, como as amizades.
3. **Tipo** (`Matchmaking.kind`), por esta ordem:
   - parentes próximos: não;
   - primos: só com clérigo e afeto ≥ 0 (dispensa);
   - viúvo(a): só depois do luto; afeto ≥ 25 é segundas núpcias, abaixo é conveniência;
   - casas em rixa: afeto ≥ 35 foge, abaixo desistem;
   - um defensor (guarda, vigia, clérigo) com afeto < 15: conveniência (proteção);
   - duas casas de posses: afeto ≥ 25 nobre, abaixo arranjado;
   - uma de posses: afeto ≥ 15 de aldeia, abaixo arranjado;
   - gente simples: afeto ≥ 5 de aldeia, até −25 o ancião arranja, abaixo não.
4. **Escolha.** Cada par tem um peso, mais um pouco de sorte (0 a 25):
   - por amor: o afeto + 10;
   - arranjado: 30 (interesse), mais 15 se juntar duas casas de posses (aliança);
   - conveniência: 35 (necessidade).
   
   Os grandes amores vêm primeiro, mas o interesse e a necessidade também puxam: nem todos casam
   por amor. Ninguém casa duas vezes no mesmo dia.
5. **Determinístico.** Só usa o stream do próprio censo (um sorteio por emparelhamento, como
   antes) e baralha no máximo 40 solteiros por vez. A simulação e os goldens não mudaram.

### 8.3 Como corre depois (`Wedding.harmony`, `fate`, `tale`)

Não se guarda estado: calcula-se. O afeto do dia do casamento muda a cada 5 dias:

- arranjado +3, conveniência +2, de aldeia/dispensa +1, segundas +2, nobre e fuga 0;
- mais a deriva do próprio casal (−3 a 3).

Fica **feliz** a partir de 40 e **infeliz** abaixo de 0. Daí sai a história que se conta:

| História | Quando |
|---|---|
| Ganharam carinho | Por interesse, e agora felizes |
| Frio | Por interesse, e infelizes |
| Azedou | Por amor, e infelizes |
| Família ainda zangada | Fuga, até 20 dias, ou fuga infeliz |
| Perdoados | Fuga, passados 20 dias e não infeliz |
| Luto | Um dos dois morreu (fala-se durante 14 dias) |

### 8.4 A lore (o registo de casamentos)

- **Registo no censo** (`Census.weddings()`): quem, nomes do dia, tipo, dia, afeto, se foi com um
  jogador, e quando acabou. Fica guardado com o censo (`VillageCodecs.WEDDING`, campos lenientes;
  saves antigos carregam com o registo vazio). Guarda os casamentos de quem o censo lembra e os
  16 mais recentes dos outros.
- **Crónica da vila:** os tipos de nota (nobre, fuga, arranjado, conveniência, dispensa) entram
  como `wedding_<tipo>`. Os de aldeia e as segundas núpcias ficam só no falatório, para não encher
  a crónica (tem 30 entradas). O casamento com um jogador continua a ser `wedding`, e a fuga com
  um jogador é `wedding_outsider_eloped`.
- **Conversa no cartão** (`Conversation`):
  - Notícias: um casamento dos últimos 7 dias, com nomes e tipo (`talk.wedding.<tipo>`, ou
    `talk.wedding.outsider` se foi com um jogador);
  - Pessoas: a história de um casamento antigo (`talk.tale.<história>`);
  - Família: o próprio casamento, pelo tipo ou pela história (`talk.family.match.<tipo>`,
    `talk.family.tale.<história>`).
- **Conversas ouvidas** (`Ambient`): dois aldeões falam de um casamento recente
  (`gossip.wedding.<tipo>`) ou da história de um antigo (`gossip.tale.<história>`).

### 8.5 O jogador

- **Pedir em casamento** escolhe o tipo pelo contexto:
  - viúvo: segundas núpcias;
  - com dote e corte a 100, ou família de posses: nobre;
  - família humilde: de aldeia (corte a 60 e festa).
  
  Sem corte, o mesmo botão tenta a conveniência (viúva ou fome, jogador valente) e depois o
  arranjo (família amiga, boa fama). Se nada servir, a resposta é a de antes ("não estamos a
  namorar").
- **Fugir** é um botão novo no cartão (`VillagerAsk.What.ELOPE`, protocolo v23). Só serve contra a
  vontade da família; sem oposição, a pessoa diz para pedir como deve ser.
- `Courtship.Marriage` guarda o tipo (campo leniente; saves antigos ficam "nobre").

### 8.6 Por fazer

Os três primeiros pontos que aqui estavam ficaram feitos (§8.7 e §8.8). Falta:

- **Ver tudo isto num mundo real.** Só foi verificado com testes headless (unitários e GameTests).
- **Quem está fora no painel do censo.** O painel (`CensusPanels`) lista só quem está na vila; quem
  fugiu conta na população mas não aparece na lista até voltar.
- **Fugas entre vilas e corpos longe.** Quem muda de vila deixa o corpo na vila de origem até essa
  vila ser reconciliada (um jogador por perto). Se só a vila de destino estiver à vista, há dois
  corpos durante esse tempo. Não há perda de contas (o censo de origem já o deu como `LEFT`).
- **Casamento entre vilas com o jogador.** O jogador casa sempre na vila do cônjuge; casar alguém
  de uma vila amiga com um jogador de outra não muda nada no censo.
- **O registo da vila de origem não acompanha o casamento.** Quem foi casar fora deixa na sua vila
  uma cópia da boda, falada só enquanto é novidade (7 dias); se o cônjuge morrer lá, a vila de
  origem não sabe.

### 8.7 Casamentos entre vilas e fugas a sério

> Pedido: casar gente de vilas amigas ou do mesmo reino (à Mount & Blade), e quem foge sair
> mesmo da vila e voltar mais tarde.

**Entre vilas (`core.network.Intermarriage`).** Corre no dia da rede (`NetworkDay.run`, depois das
caravanas), por isso é igual online e offline.

1. **Que vilas.** Duas vilas da mesma linhagem (uma colónia, a vila-mãe, o reino que formam;
   `ColonyBook.lineOf`) ou vizinhas amigas: afinidade ≥ `roadAffinity` (3, a mesma que faz
   estradas) e a menos de `neighbourRadius` (512 blocos). Estranhos não casam entre si.
2. **Quando.** Cada par de vilas é pesado uma vez a cada 7 dias, num dia tirado do próprio par, e
   faz no máximo um casamento por semana.
3. **Quem.** Só solteiros adultos sem ofício (a vila não dispensa quem serve). Um par serve se:
   - um dos dois está **sozinho em casa**: entre os solteiros da sua vila não há ninguém com quem
     `Matchmaking.kind` aceite casar (uma vila com mais de 40 solteiros tem sempre alguém); ou
   - os dois são de **casas de posses** e o casamento é nobre ou arranjado: uma **aliança**, mesmo
     que tenham com quem casar em casa.
   
   O tipo é o mesmo de §8.2 (parentes e primos veem-se nos dois censos). Entre os pares que servem,
   ganha o de maior peso (`Matchmaking.weight` mais sorte), como dentro da vila.
4. **Quem muda.** O de casa menor vai para a casa de posses; entre iguais, decide o par (tirado de
   quem são: "a escolha da noiva"). Nunca sai ninguém de uma vila que ficasse com menos de 3 pessoas;
   se for o caso, muda o outro, e se nenhum puder, não há casamento.
5. **A mudança.** A mesma pessoa (o mesmo `InhabitantId`, nome e família): sai do censo de origem
   (`Census.marryAway`, estado `LEFT`) e entra no de destino já casada (`Census.marryIn`), sem corpo.
   No mundo, o `LevelCensus` da origem manda embora o corpo antigo e o do destino dá-lhe um novo
   junto a uma cama, como a qualquer pessoa sem corpo.
6. **A lore.** A boda entra nos **dois** registos; o campo novo `Wedding.abroad` guarda o nome da
   outra vila, como cada uma a conta (campo leniente: saves antigos carregam). As duas crónicas
   ganham `wedding_abroad`, `wedding_alliance` (aliança) ou `wedding_feud` (fuga entre casas em rixa).
   Fala-se dela com o nome da outra vila (`talk.wedding.abroad`, `gossip.wedding.abroad`).
7. **A relação.** Uma aliança aproxima as vilas (+5 de afinidade); dois de casas em rixa que fogem
   de uma vila para a outra afastam-nas (−3).
8. **Determinístico e fora dos goldens.** O único sorteio é do próprio par de vilas e do dia; não
   toca no stream da vila nem no do censo. Nenhum teste de simulação mudou.

**Fugas a sério (`Inhabitant.State.AWAY`).** Quando a casamenteira faz uma fuga entre aldeões
(`Census.elope`), o par sai da vila:

- ficam **fora** 3 a 10 dias (`Wedding.awayDays`, tirado de quem são) e voltam casados no dia
  `Wedding.backOn` (`Census.comeBack`, chamado no começo de cada dia da simulação, em
  `Village.bear`). A crónica ganha `eloped_back` quando voltam.
- **Contam na população** enquanto estão fora (são da vila e voltam): a população, os nascimentos
  e a comida não mudam, e por isso os goldens também não. Mas não estão na vila: não têm corpo,
  não são casal para nascimentos, não são solteiros, não falam.
- **No mundo:** o `LevelCensus` tira-lhes o corpo quando saem (um corpo em terra não carregada vai
  quando for visto) e dá-lhes um novo junto a uma cama quando voltam. Um corpo com o nome de quem
  está fora nunca é tomado por "curado".
- **A vila fala deles** enquanto estão fora, mesmo passados os 7 dias de novidade: "fugiram,
  ninguém sabe para onde" (`talk.wedding.away`, `gossip.wedding.away`). Quando voltam, as famílias
  continuam zangadas como antes (`Tale.ESTRANGED` até 20 dias).
- Quem serve um ofício não foge (casa na mesma, mas fica). Numa fuga **entre vilas**, os dois
  ficam fora na vila onde vão viver.
- **Fuga com o jogador:** o aldeão fica na vila (default). Não sai, para o jogador não perder o
  cônjuge de vista logo a seguir à boda.
- O estado `AWAY` é guardado pelo nome, como os outros; saves antigos não o têm e carregam igual.

### 8.8 O cônjuge do jogador tem falas suas

Quando o jogador pergunta pela família ao seu cônjuge, este fala sobretudo do casamento
(`Conversation.spouse`, 3 vezes em 4; na quarta, as falas de antes, `talk.family.wed`). O que diz
depende do tipo e de como corre hoje (`Wedding.fate`/`tale`, lidos do registo da vila:
`VillagerSocial.wedded` → `Conversation.Wedded`):

| Tipo | Feliz | Assim-assim | Infeliz |
|---|---|---|---|
| Nobre | o dote foi o mais barato | deveres de casa de posses | pagaste um dote e esqueceste-te de mim |
| De aldeia | o pão da boda e a dança | como a horta: dá trabalho, mas dá | só sobrou a louça por lavar |
| Segundas núpcias | voltei a sorrir | fazes-me companhia | casámos cedo demais, o luto não tinha acabado |
| Arranjado | não te escolhi, mas hoje escolhia | começámos estranhos, já não somos | cumprimos, não peças mais |
| Conveniência | casei pelo pão, fiquei pelo resto | cumpriste o acordo | foi o combinado |
| Dispensa | ainda bem que o clérigo não desistiu | com paciência lá vamos | o clérigo devia ter dito que não |
| Fuga | família ainda zangada / família já perdoou | | |

Cada caso tem 3 falas (`talk.spouse.<tipo>.<como>.<n>`; `<como>` é happy/content/soured para os
casamentos por amor, grew_fond/warming/cold para os de interesse, estranged/forgiven para a fuga).
Um viúvo que casou com o jogador lembra às vezes quem perdeu, pelo nome
(`talk.spouse.remarriage.memory`). Um cônjuge infeliz cumprimenta às vezes com frieza
(`greet.spouse.cold`). Tudo em pt_pt e en_us; o `DialogueWordsTest` percorre todos os casos.
