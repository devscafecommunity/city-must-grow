# Villagers, ofícios, painéis e governação

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **proposta revista**, aceite pelo operador em 2026-12-11 na parte geral (secções 3 a 8), com a regra
dos ofícios com ferramentas (secção 3).
A secção 9 lista o que falta confirmar, com o que se adota por omissão. Os passos da secção 11
estão feitos; a troca fora dos villagers, o Quadro da Vila e o cartão do villager também (secção 6,
`feat/troca-nas-mesas`). Os outros painéis da secção 5 ainda não.
Proposta original, sem edição: [`villagers-oficios-e-governacao-proposal.md`](villagers-oficios-e-governacao-proposal.md).

## 1. Contexto

A proposta parte de uma queixa: descrever cada passo dos villagers é frágil e quebra tudo. Daí
quatro ideias: comportamentos simples que crescem por ofício, blocos novos que criam ofícios
(estratega, negócios, construtor), painéis presos a sítios da vila em vez de abertos em qualquer
lado, e um papel para o jogador na vila (cidadania, casa, liderança, eleição).

O que já existe e esta decisão tem de respeitar:

- **Atores** (`citymustgrow:actor`, [server-client-transition.md §12](server-client-transition.md)):
  os guardas são uma entidade própria que não é `Villager` nem `Enemy`, com modelo, armadura,
  animações e custo de tick medido (R3.24). Sem os hooks de hostilidade, pânico, postos e procriação
  que um villager traz (R3.25). Hoje são contratados do nada, a ferro ou esmeraldas
  (`GuardRecruitment`), e não contam como população.
- **Livro da vila**: abre-se usando um atril vazio no terreno da vila (`onVillageBookRequest`), e
  há uma tecla no cliente (`client-common/.../VillageKeys`).
- **Mercado e tesouraria** da Fase 4 (`MarketOffer`, R4.4 a R4.8, `Treasury`).
- **Utility AI** dos guardas (R3.6 a R3.9) e as cadeias de ofício por data pack (R1.32).
- **Quartel gerado** com beliches para os guardas que descansam (integração dos geradores, passo 3a).

## 2. Revisão da proposta (resumo)

| Ideia | Decisão | Porquê |
|---|---|---|
| Substituir o villager por uma entidade nossa | **Só nos ofícios com ferramentas** (ator); os outros estendem o villager | O vanilla já tem ofício, posto de trabalho e nível; substituir parte conversão de zombie, cura, `/summon`, ovos, advancements, mundos existentes e outros mods |
| Guardas como villagers com ofício (sugerido na conversa) | **Não**: o villager alista-se e passa a ator, contando como população (secções 3 e 4) | Voltar a ser `Villager` traz de volta os hooks que o ator resolveu (R3.24, R3.25) |
| Comportamento por herança | **Composição** de módulos por ofício, com árbitro | Cada módulo testável sozinho; o villager base fica com o essencial |
| Trocar o `Brain` dos villagers por módulos | **Não**: acrescentar ao `Brain` | É a parte mais frágil do vanilla (postos, horário, fofoca, pânico, compatibilidade) |
| Desligar módulos que falham (try/catch) | Só como rede de segurança | Com registo e visível no debug; a qualidade vem dos testes |
| Painel em qualquer lado | **Não**: painéis presos a sítios | Presença física da vila, comércio onde há quem venda, menos exploits em multiplayer |
| Troca só nas mesas, por omissão | **Sim, por omissão** (corrigido em 2026-12-16): interruptor `trading.vanilla`, desligado | O operador pediu o rework completo: os villagers deixam de negociar por si |
| Governação completa de uma vez | **Por fatias**, pela ordem das dependências (secção 7) | As fações da eleição dependem de um sistema social que ainda não existe |

## 3. Ofícios: quem é villager e quem é ator

Regra (decisão do operador): **todo o ofício que precisa de usar ferramentas é exercido pelo nosso
ator** (`citymustgrow:actor`, com a persona do ofício). Os outros continuam villagers vanilla.

| Entidade | Ofícios |
|---|---|
| Ator | Guarda (e os seus arquétipos), construtor, lenhador, agricultor, mineiro, ferreiro, e qualquer ofício novo que trabalhe com ferramentas |
| Villager vanilla | Bibliotecário, cartógrafo, clérigo, mercador, os ofícios vanilla de troca, desempregados e crianças |

- **Todos são população.** Um ator de ofício é um habitante da vila: nome, vila, casa e relações.
  O **censo** conta villagers e atores da vila; a população deixa de ser "villagers vivos".
- **Tomar e largar um ofício com ferramentas** é uma conversão: o villager passa a ator com a
  persona do ofício e volta a villager se o largar (ofício extinto, vila a encolher, dispensa),
  guardando nome, casa, relações e o ofício anterior.
- **Porquê**: o ator já tem o que estes ofícios pedem (ferramenta e armadura visíveis, animações de
  golpe, construção e arco, goals próprios mais leves do que o `Brain`) e nenhum dos hooks do
  villager (R3.24, R3.25). O villager fica para o que o vanilla já faz bem: trocas, postos de
  trabalho e a vida da vila.
- **Ofícios novos**: **mercador** (Mesa de Negócios) é villager; **construtor** (Mesa do Construtor)
  e **guarda** (Mesa do Estratega) são atores.
- **Módulos de ofício** (composição): cada ofício é dados mais uma lista de módulos
  (`RoleModule`: aplicável? que ordem propõe, com que prioridade?). Exemplos: ferreiro repara golems
  e forja (cadeias da R1.32); clérigo cura; cartógrafo planeia e explora; construtor constrói;
  guarda patrulha e defende. O nível do ofício desbloqueia módulos. A Utility AI escolhe entre as
  ordens propostas: nos atores, sobre os seus goals; nos villagers, como comportamentos acrescentados
  ao `Brain`, sem o substituir.
- **Falhas**: um módulo que lança exceção repetidamente é desligado para aquele habitante, com
  registo e contagem no debug. Não substitui testes por módulo em `core`.
- **Muda o que está feito**: a R3.25 e a R3.32 dizem que "os trabalhadores continuam villagers"
  (lenhadores, agricultores e mineiros são hoje villagers com a ferramenta na mão). Com esta regra
  passam a atores: é o maior trabalho de migração desta fase, com conversão dos mundos existentes.

## 4. Militares vindos da população

Hoje os guardas são contratados do nada e não contam como população. Passam a vir da vila, pela
mesma conversão dos outros ofícios com ferramentas:

- **Alistamento**: a Mesa do Estratega é onde a vila alista. O alistado sai dos villagers da vila
  (de preferência um desempregado, depois o de ofício menos necessário) e passa a ator guarda. O
  número de alistados é limitado pelo nível da vila e por uma fração da população adulta, por um
  controlador da vila e não pelas vagas do bloco.
- **Continua a ser da vila**: conta no censo, não procria, dorme nos beliches do quartel se houver.
- **Pode voltar**: dispensado (paz longa, vila a encolher, ou decreto), volta a villager com o
  mesmo nome e, se possível, o ofício que tinha.
- **Custo**: o equipamento sai do stock (R3.27), como hoje. A guarnição de fundação gratuita
  passa a ser alistada entre os primeiros villagers.
- **Impacto**: `GuardRecruitment` deixa de criar guardas do nada; a reposição de baixas tira da
  população.

## 5. Painéis presos a sítios

| Âncora no mundo | Painel | Conteúdo |
|---|---|---|
| **Quadro da Vila** (bloco novo, na praça ao lado do atril, e no salão) | Resumo (hoje o livro da vila) e mercado sem mercador | População, comida em dias, tesouraria, prosperidade, alertas, crónica recente |
| Mesa de Negócios / mercador | Mercado | O painel atual de compra e venda, contratos, procura da vila |
| Mesa do Estratega | Guarnição | Guardas e golems, equipamento, postos, prontidão, ameaças conhecidas |
| Mesa do Cartógrafo | Obras e rede | Planos de obra, expansão, colónias, vilas vizinhas, caravanas |
| Mesa do Construtor | Obras e casas | Fila de obras, encomendas de casas (secção 7) |
| O villager (interagir) | Cartão | Hoje: nome, vila, profissão e nível (ou ofício e o ofício de antes), atividade, cama, cônjuge, pais, filhos, e o botão dos Pedidos. Depois: conversa, presentear, perguntar pela vila (secção 7, fatia 4) |

- Sem mercador, o mercado vive no Quadro (troca no centro, como em Mount & Blade).
- O gerador de estruturas põe o Quadro na praça.
- Feito (`feat/livro-no-quadro`): o atril já não abre o livro (é do vanilla e do bibliotecário) e a
  tecla V mostra só um resumo no chat (nome, nível, pessoas, camas, prosperidade, tesouraria, obra),
  a lembrar que o livro se lê no Quadro da Vila.
- **Censo**: lista filtrável por ofício, nível, atividade, casa, necessidades e ferimentos; empregos
  contra ocupados, camas livres, dias de comida. Só informação; pode destacar um villager no mundo
  (brilho no cliente), sem o controlar.
- Feito (`feat/paineis-guarnicao-censo`, protocolo 18):
  - **Censo**: botão Censo no livro aberto no Quadro (`CensusRequest`, só para o Quadro que o
    jogador usou, ainda de pé e perto). Lista os vivos por nome, com ofício e nível, o que fazem,
    se têm cama e a vida; quem está longe aparece como o censo o conhece. Filtros por ofício,
    feridos, sem cama e nome; no topo, camas (e livres), dias de comida, postos de trabalho na
    terra da vila contra villagers com profissão. Clicar em alguém perto aponta-o no mundo
    (faíscas por cima da cabeça, só no cliente, durante 10 s).
  - **Guarnição**: a Mesa do Estratega abre o painel em vez da linha no chat. Quem serve (e os
    emprestados por vizinhas) de quantos a vila pode ter, prontidão (lugares cheios pesados pela
    vida), alarme, ameaças vistas agora por tipo, golems, o que aconteceu nos últimos dias, e por
    guarda a arma, armadura, vida e a última ordem (posto, ronda, combate, reunião, escolta,
    folga). Também aponta no mundo.
- **Catálogo de obras plano**: cada tipo mostra estado (construído, planeado, bloqueado), o motivo
  (falta cartógrafo de nível 2, faltam 40 de pedra), custo e benefício, e uma fila de obras visível.
  Sem árvore de dependências.
- **Explicação dos números** à Civ6 (de onde vem cada valor), ligada aos comandos `why`.
- **Arquitetura**: o servidor monta as vistas em `core` (`CensusView`, `GarrisonView`…, testáveis),
  envia-as por mensagens versionadas e atualiza-as a baixa frequência com o painel aberto. Cada
  jogador vê a sua vista, pela reputação.

## 6. Troca

Feito em `feat/troca-nas-mesas` (2026-12-16), a pedido do operador: a revisão anterior deixava a
troca vanilla ligada por omissão, o que contrariava a proposta.

- Os villagers **não negociam por si**. Usar um villager (ou um ator de ofício da vila) abre o seu
  cartão (`VillagerCard`); dele o jogador pede os Pedidos (`VillagerAsk`), se o villager os faz.
  Agachar + livro no villager continua a abrir os Pedidos. Nome, trela e ovo ficam com o vanilla.
- O mercado da vila abre-se na **Mesa de Negócios** ou no **mercador** (uso simples, quando a vila
  construiu o mercado) ou, sem mercado, no **Quadro da Vila**: usar o Quadro abre o livro da vila com o botão Mercado
  (`BoardMarketRequest`); o servidor só abre o mercado no Quadro que o jogador usou, ainda de pé e a
  menos de 8 blocos. Saíram as entradas antigas: agachar no villager e agachar no posto de trabalho.
- O Quadro (`citymustgrow:village_board`) põe-se na praça ao lado do atril (antes do salão) e no
  salão; também se fabrica (placa + livro).
- Interruptor `trading.vanilla` no `serverconfig/citymustgrow.json`, **desligado** por omissão.
  Ligado, o uso simples volta a ser a troca vanilla e o cartão abre-se a agachar. O modo `so_mesas`
  da proposta revista não existe: é o modo por omissão.
- **Mesa de Negócios** (`citymustgrow:trading_desk`, `feat/mercador-villager`): bloco nosso (balcão
  com balança, esmeraldas e livro de contas), registado como posto de trabalho (POI
  `citymustgrow:trading_desk`) da profissão villager **`citymustgrow:merchant`**, com textura
  própria. A vila que construiu o mercado põe uma mesa no meio do lote (só com `mob_griefing` e um
  jogador perto) e um villager seu ocupa-a como qualquer posto vanilla. A profissão não tem trocas
  vanilla. Usar a mesa ou o mercador abre o mercado da vila; o mercador ator e a sua persona saíram
  (os que existirem desaparecem quando a vila revê o mercado). Fabrica-se com barril, esmeralda e
  lingote de ouro, para pôr o mercado noutro sítio do lote.

## 7. O jogador na vila, por fatias

O princípio: o jogador influencia, não manda. Um papel conquistado define a direção; a vila decide
a execução.

| Fatia | Conteúdo | Depende de |
|---|---|---|
| 1 | **Decretos com líder NPC**: políticas como modificadores de pesos da Utility AI e do motor de regras, em data pack, com custo de influência e cooldown. Líder NPC com estilo (militarista, mercantil, expansionista, cuidador, construtor) vindo do ofício e do percurso | Utility AI, regras |
| 2 | **Mesa do Construtor, cidadania e casas**: comprar cidadania (taxa e reputação; até 3, custo crescente), comprar ou encomendar casa (até ~30% das casas vendáveis), imposto de propriedade que, por pagar, devolve a casa à vila; proteção suave (reputação e guardas) | Ofício de construtor, tesouraria (R4.7) |
| 3 | **Jogador líder**: ranking de estatuto com histerese (margem de 20% e período de espera); inatividade deixa o cargo vago e a vila em regência; uma vila governada por jogador | Fatias 1 e 2 |
| 4 | **Social mínimo**: rotina por ofício e fase do dia, poucas necessidades, grafo de relações pequeno, diálogos por modelos em data pack, crónica da vila | Painel social |
| 5 | **Eleição** com fações (agricultores, guardas, mercadores, artesãos, desempregados), programa dos candidatos, voto dos jogadores cidadãos; campanha e voto de desconfiança | Fatia 4 |

- Escada de estatuto: visitante, amigo, cidadão, notável, líder.
- Salvaguardas em todas as fatias: sem poderes destrutivos (tetos de imposto, embargos com duração
  máxima), registo de auditoria de decretos e compras (como a R4.4), override de administrador.
- Mandato em dias de jogo; a janela mínima em tempo real (48 h) só como opção para servidores.
- Peso do voto de um jogador: teto de ~10% do eleitorado por jogador.

## 8. Riscos

- **Economia**: taxas e impostos são novas entradas e saídas de esmeraldas; simular como na R4.7
  antes de as ligar.
- **Arte**: quatro blocos novos (Quadro, Estratega, Negócios, Construtor), roupas de ofício, ecrãs.
- **Estado novo**: alistados, cidadanias, propriedade e governação em `SavedData` versionado, com
  migração desde o início.
- **Desempenho**: decretos e eleições são eventos raros por vila, nunca cálculo por tick.
- **Compatibilidade**: o interruptor de troca e a conversão villager ↔ ator têm de sobreviver a
  outros mods que mexem em villagers; testar com pelo menos um.

## 9. Por confirmar (com o que se adota por omissão)

1. **Troca.** Decidido (2026-12-16): `trading.vanilla` desligado; ver secção 6.
2. **Migração dos trabalhadores atuais.** Por omissão: ao carregar um mundo, cada lenhador,
   agricultor e mineiro villager converte-se em ator do seu ofício na primeira vez que a vila tica.
   Alternativa: só os novos ofícios nascem atores e os antigos ficam villagers até largarem o ofício.

3. **Nascimento com o chunk descarregado.** Por omissão: o habitante entra no censo e o bebé
   aparece quando a vila volta a carregar (secção 11).

Fechados com o operador em 2026-12-11: o alistado é ator e conta como população; todo o ofício
com ferramentas é ator (secção 3).

## 10. Spike antes da implementação

- Registar um bloco, um ofício e um ponto de interesse novos; ver os villagers reclamarem-no, com
  vários por bloco quando o ponto o permitir.
- Converter um villager em ator de ofício e de volta, guardando nome, vila, casa e ofício; ver o
  censo contar os dois.
- Cancelar a interação de troca e abrir um painel próprio, atrás do interruptor.
- Um módulo de ofício a correr dentro do `Brain` vanilla, e medir o tick com 100 villagers.

## 11. Problema a resolver: a população parece nunca crescer

Relato do operador (2026-12-11): em jogo, a população de villagers parece nunca crescer.

O que o código faz hoje (leitura, ainda não reproduzido em jogo):

- A população da vila é um **contador abstrato** (`Village.population`). O `PopulationGrowth`
  (`core/sim`) soma nascimentos por dia: cada casa livre traz um villager com probabilidade 0,5,
  limitado por casais (metade da população) e por comida para 3 dias da vila já crescida; não há
  nascimentos com racionamento nem com menos de 2 villagers.
- **Nenhum villager é criado no mundo** quando o contador sobe: não há código que faça spawn pelos
  nascimentos (só colonos e a fundação mexem em entidades). Para o jogador, a vila não cresce.
- O contador também **não é reconciliado** com os villagers vivos: as mortes (raids, zombies) e a
  procriação vanilla não o alteram, e o `Feeding` só o reduz pela fome. Contador e mundo divergem.
- "Casa livre" depende das camas observadas (`updateHomes`): se as camas só são recontadas em
  certas ocasiões, `homes - population` pode ficar a 0 e travar tudo.

Hipóteses a confirmar com `debug village` num mundo de teste: (1) o contador sobe mas não aparece
ninguém; (2) o contador está parado por falta de camas livres ou de 3 dias de comida; (3) a
procriação vanilla não acontece porque os villagers não têm comida/camas no sentido vanilla.

Direção da correção:

- **Uma só fonte de verdade**: a população é o **censo** (secção 12), a lista de habitantes com
  nome, e não um número solto. Cada nascimento do `PopulationGrowth` cria um habitante no censo e
  um bebé no mundo junto a uma casa livre (ou, com o chunk descarregado, fica "por chegar" e nasce
  quando a vila volta a carregar). Mortes e saídas tiram do censo.
- A procriação vanilla passa pela vila: um bebé vanilla nascido no terreno entra no censo com pais.
- Debug: `why population` explica o dia (camas livres, casais, dias de comida, racionamento).
- GameTest: uma vila com camas e comida a mais ganha villagers vivos em N dias.

**Feito (passo 1, `feat/censo-da-vila`).** `Village.population()` é agora o número de vivos do
`Census` (`core.village`). O `PopulationGrowth` faz nascer filhos de casais do censo
(`Village.bear`); a fome, os colonos que partem e as fusões tiram ou passam pessoas com nome (a
fusão de vilas leva as pessoas tal como são). No mundo, o `LevelCensus` (`common.census`, de 5 em 5
segundos, só nas vilas com um jogador a menos de 128 blocos) faz a reconciliação:

- villagers da terra da vila (48 blocos do centro) que não são de nenhuma vila entram no censo: os
  residentes contados na fundação, os bebés vanilla (pais: os dois adultos da vila mais perto), os
  recém-chegados; um villager com o nome de um morto ou partido da vila (o curado de zombie) volta a
  ser essa pessoa;
- um habitante sem villager há 3 passos ganha um (bebé ou adulto) junto a uma cama da vila, até 2
  por passo, enquanto houver mais camas do que villagers da vila (quem não tem cama fica por chegar);
- um villager entre duas vilas é da vila de centro mais perto;
- um villager desaparecido 3 passos com a sua terra carregada é um morto; o de um partido vai-se;
- cada villager usa o nome do seu habitante (o nome que um jogador lhe pôs fica).

`debug village census` faz a reconciliação e mostra o porquê do crescimento (camas livres, casais,
comida para quantos, racionamento) e a lista de pessoas com pais e cônjuge. A crónica regista
`born` e `died`. Os saves antigos dão nome às pessoas que contavam.

Por fazer: colonos que partem e chegam ganham pessoas novas (a expedição só guarda um número); os
dados de nomes ainda não estão em data pack.

**Feito (passo 2, `feat/alistamento-da-populacao`): os guardas vêm da população (§4).**

- `Inhabitant` ganhou `office` (a persona do ator enquanto serve) e `trade` (o ofício vanilla que
  tinha, para voltar a ele). `Census.enlist` / `discharge` mudam o ofício sem mudar a pessoa (id,
  nome, família, casa); quem serve conta na população, não tem filhos (fica fora dos casais) e é o
  último a partir quando a vila perde gente.
- `common.census.Offices` faz a conversão no mundo: o villager dá lugar a um ator da persona no
  mesmo sítio (cama, posto de trabalho e ponto de encontro libertados) e o ator, dispensado, dá
  lugar a um villager com o nome e o ofício que tinha. Nome sobre a cabeça do guarda:
  "<nome>, <persona> de <vila>".
- `GuardRecruitment`: no máximo um em cada `SHARE` = 2 habitantes serve (`serving`); a guarnição de
  fundação é `min(3, serving)` e continua gratuita, mas é alistada entre os villagers adultos da vila
  (primeiro os sem ofício, depois os nitwits, depois os outros). Sem ninguém para alistar não há
  guarda (o pagamento é devolvido); a guarnição espera até 2 minutos pelos villagers e depois fica
  com os que tem. A reposição de baixas também alista. Só há golem se não houver persona de guarda.
- Uma vila que encolhe abaixo do que os guardas pedem dispensa um guarda por passo, fora de perigo
  (o último alistado volta a villager).
- `LevelCensus`: o corpo de um habitante pode ser um ator; a morte de um guarda é uma morte no censo.
  Mundos existentes: os guardas atores que servem a vila e ainda não são habitantes entram no censo
  como recém-chegados a servir (sem ofício anterior), quando há um jogador perto.
- `debug village census` mostra quem serve e o que era.
- Ainda de fora: a Mesa do Estratega não existe; lenhadores, agricultores e mineiros continuam
  villagers (§3, migração por fazer). O quartel já existe: é a guarnição gerada (`garrison`), e os
  guardas de folga dormem nos seus beliches (`Situation.bunks`).

**Feito (passo 3, `feat/vigia-e-clerigo-da-populacao`): vigia e clérigo vêm da população.**

- O vigia e o clérigo são alistados como os guardas (`Offices`), depois deles, e só se a vila os
  puder dispensar: a defesa toda (guardas, vigia, clérigo) leva no máximo metade da população e fica
  sempre pelo menos um villager. Uma vila de 6 tem 3 guardas e nem vigia nem clérigo; uma de 10 tem
  os cinco.
- Só os soldados (os arquétipos de guarda) ficam sem filhos enquanto servem; vigia, clérigo e os
  ofícios de trabalho (`Inhabitant.CIVIL_OFFICES`) continuam nos casais.
- Os vigias e clérigos de mundos existentes entram no censo como os guardas.
- Nota: pela §3 o clérigo devia ser um villager vanilla com um módulo de cura. Fica ator (R3.21)
  até haver módulos de ofício; o que muda agora é que sai da população. (O ofício devolvido não
  trazia a experiência nem as trocas; passou a trazer no passo 6.)

**Feito (passo 4, `feat/mesa-do-estratega`): a Mesa do Estratega e o limite por nível.**

- Bloco `citymustgrow:strategist_table` (receita: mesa de cartografia + espada de ferro; parte-se com
  machado e cai inteiro). Uma vila com uma mesa na sua terra (48 blocos do centro, 24 acima e abaixo)
  pode ter guardas além da guarnição de fundação; sem mesa fica só com a guarnição (3, ou menos se
  tiver pouca gente). A mesa é procurada nas secções carregadas cuja paleta a pode ter, uma vez por
  minuto, por isso conta tanto a posta por um jogador como por um comando ou estrutura.
- Limite por nível com mesa (`GuardRecruitment.BY_LEVEL`): aldeia 4, vila 5, cidade 6, vila
  amuralhada 7, depois 8; nunca mais de metade das pessoas (com vigia e clérigo incluídos).
- Usar a mesa diz quantos guardas a vila tem e quantos pode ter.
- Sem mesa a vila não perde os guardas que já tem; só não alista mais. A dispensa continua a ser
  só por falta de gente.
- O quartel já existia: os guardas de folga dormem nos beliches da guarnição gerada.
- Por fazer: não há painel (só a mensagem). A vila põe a sua mesa no salão desde o passo 6.

**Feito (passo 5, `feat/oficios-de-trabalho-atores`): agricultores, lenhadores e mineiros são atores.**

- `PhysicalWork`: um habitante da vila a quem cabe o trabalho de agricultor, lenhador ou mineiro
  toma o ofício (`PhysicalWork.WORK_OFFICES`, personas `citymustgrow:farmer`, `woodcutter`, `miner`)
  e trabalha como ator (`ActorBody`), com a ferramenta da persona. As tarefas são as mesmas
  (colher e replantar, abater e replantar, extrair), e as entregas também.
- Os atores de trabalho mantêm o ofício enquanto é preciso. Se deixar de ser, tomam outro com
  ferramentas que falte (o mesmo habitante, `Census.changeOffice`). Depois de um dia sem trabalho
  voltam a villager com o ofício que tinham. À noite não trabalham, como os villagers (RP.9).
- Têm filhos (só os soldados não têm) e não contam para a metade da defesa.
- Migração dos mundos existentes (§9.2): os trabalhadores eram villagers desempregados com uma
  tarefa, sem identidade guardada. Por isso a conversão acontece sozinha, na primeira vez que a vila
  os põe a trabalhar depois de o censo os ter (com um jogador perto).
- Transição: um villager que o censo ainda não tem continua a trabalhar como villager, como
  antes. Os ajudantes do construtor também continuam villagers. Os agricultores vanilla (ofício com
  compostor) continuam vanilla. O construtor da vila vem da população desde o passo 6.

**Feito (passo 6, `feat/polir-oficios`): acabamentos dos ofícios.**

- **O que o villager era volta com ele.** O ator guarda a vida do villager que foi (`VillagerLife`:
  tipo do bioma, ofício, nível, experiência e as trocas tal como estavam), gravada com a entidade. Ao
  largar o ofício, o villager que volta é o que saiu, e não um novato do mesmo ofício. Os atores de
  antes deste passo não têm essa vida guardada: voltam como novatos do ofício que o censo lhes
  conhece, como até aqui.
- **Um villager com quem um jogador já trocou nunca é chamado** a um ofício (experiência acima de
  zero ou nível acima de novato, `VillagerLife.traded`): as trocas dele são trabalho do jogador, e um
  ofício pode custar-lhe a vida. Uma vila em que todos os adultos já trocaram com jogadores não
  alista ninguém.
- **Os atores abrem portas** e fecham-nas atrás de si (`OpenDoorGoal`, como um villager). Antes, um
  ator mandado para dentro de uma casa ou do quartel ficava à porta: os beliches da guarnição e as
  camas das casas estão todos atrás de uma.
- **Os trabalhadores recolhem.** Agricultores, lenhadores e mineiros (atores) vão para junto de uma
  cama da vila (as mais perto do centro primeiro, uma por trabalhador enquanto houver) à noite e enquanto a vila está sob ataque
  (`PhysicalWork.sendHome`), em vez de passearem na praça de ferramenta na mão ou continuarem a
  trabalhar com o alarme a tocar. Uma vila sem camas deixa-os a passear, como antes.
- **O construtor é um habitante** (§3). Quando a vila precisa de construtor e não tem, um villager
  adulto toma o ofício (os sem ofício primeiro), desde que fique pelo menos outro por alistar. Uma
  vila sem ninguém para dispensar manda vir um de fora, como antes, e o censo recebe-o como
  habitante. O construtor não conta para a metade da defesa, tem filhos e fica no ofício (não é
  dispensado entre obras). Os construtores dos mundos existentes entram no censo como os guardas.
- **A vila põe a sua Mesa do Estratega** no salão, com as outras bancadas (`TownHall.furnish`): ter
  salão é o que lhe deixa alistar além da guarnição de fundação. Os salões já de pé recebem-na na
  primeira vez que o servidor arranca, como as outras bancadas em falta.
- **Censo: ninguém morre por estar longe.** Um habitante cujo corpo ainda não foi visto desde que o
  servidor arrancou só conta como desaparecido quando toda a terra da vila está carregada. Antes, a
  vila era reconciliada assim que o centro ticava, e quem estava no lado ainda por carregar era dado
  como morto meio minuto depois de cada arranque (os villagers voltavam pelo nome; os guardas
  ganhavam outra pessoa).
- Por fazer: os ajudantes do construtor continuam villagers; o caravaneiro não está no censo (o
  mercador já é um villager e entra como os outros); os trabalhadores não têm casa própria no censo (vão para uma cama da vila, não a sua).
