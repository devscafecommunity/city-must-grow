# Lore e crónicas: os dias da vila contados em prosa

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **primeira fatia feita** (2026-12-20, `feat/cronicas-vivas`). As fatias seguintes estão na
secção 8.
Continua: [`historia-das-vilas.md`](historia-das-vilas.md) §7 (lore sem LLM) e
[`village-progression.md`](village-progression.md).

## 1. O pedido

O utilizador, palavra por palavra (pt-BR):

> Deve ser pensado e aprimorado a progressao e os sistemas para gerar lore pois e chato ficar em um
> mundo que nao tem historias interessantes, Nas cronicas ao invez de ter 1 died pode ter textos mais
> elaborados ao invez de ter um log simples dizendo 1 died pode ter um sumario do dia gerado de forma
> dinamica pois isso criar uma imersao maior […]
> Day 23, That was a sunny day but the night was terrible, we were atacked by hordes of monster i dont
> know how we gonnna survive, on that fight our brave warriors (Nomes) fell in the hands of terrible
> zombies, and our beloved villagers (Nomes) died on the confusion.
> Day 24, Due to the decrease of our peiople we cannot mantain the status of a city and declined to a
> mere town, harsh times ahead.
> […] para vilas abandonadas ou em declinio isso e um prato cheio […] eu acho que e bom deixar isso
> como resumos diarios e nao eventos

Três ideias: (1) a crónica passa de **eventos** soltos ("3 died") a **resumos diários** em prosa;
(2) o texto sai dos **factos do mundo** (tempo, ataques, quem morreu e como, subidas e quedas), por
fórmula; (3) as vilas em **declínio** e **abandonadas** têm voz própria.

## 2. O que havia

- `village.Chronicle`: até 30 entradas `(dia, chave, número)`, escritas por cada sistema
  (`died`, `born`, `level_down`, `left_hungry`, casamentos, colónias...). O livro mostrava uma linha
  por entrada: "Dia 23: Morreram 3".
- Os números não diziam **quem**, **como** nem **porquê**: a morte vinha do `LevelCensus` (o corpo
  desapareceu), os monstros só eram contados (`Incidents`), o tempo não ficava em lado nenhum.

## 3. A forma: livro-razão do dia + compositor

```
durante o dia                      ao ler o livro
──────────────                     ──────────────
DayWitness ──► DayLedger (por dia) ─┐
sistemas  ──► Chronicle (entradas) ─┴─► DayComposer ──► Page(frases = chave + factos) ──► cliente: prosa na língua do jogador
```

### 3.1 O livro-razão do dia (`core.chronicle.DayLedger`)

Por vila e por dia, imutável (cada facto faz um livro-razão novo), os últimos 40 dias
(`DayLedgers.DAYS_KEPT`), guardados num SavedData próprio (`citymustgrow_days.dat`, sem tocar no
snapshot da vila):

| Facto | Quem escreve | Quando |
|---|---|---|
| Céu (o pior do dia: limpo < chuva < trovoada) e como a vila está (condição, população) | `DayWitness.look` | a cada minuto, para as vilas carregadas |
| Monstros avistados por tipo, se de noite, quantos os guardas abateram | `DayWitness.sighted` (uma linha no `LevelDefense`) | quando entram na vista da vigia |
| Quem caiu: nome, se soldado, causa (id do monstro, queda, água, fogo, fome, má fortuna) | `DayWitness.died` (gancho de morte dos dois loaders) | na morte |

O resto já existia: as entradas da `Chronicle` desse dia (nascimentos, subidas, quedas, fome,
colonos, casamentos...). Um mundo antigo, sem livro-razão, conta-se só pelas entradas.

### 3.2 O compositor (`core.chronicle.DayComposer`)

Puro e determinístico (ArchUnit: só vê o `kernel` e a `village`). Um dia escreve-se por **secções**,
numa lista (sem cadeias de `if`):

1. **Abertura**: o céu e o **humor** do dia (`Mood`: bom, calmo, mau, ou *noite terrível* — um ataque
   noturno com 3 ou mais monstros ou com mortos). Um dia sem livro-razão abre sem céu.
2. **Ataque**: poucos (1–2), um bando (3–9) ou uma horda (10+), de dia ou de noite, com os monstros
   contados; e quantos os guardas abateram.
3. **Os que caíram**: guardas primeiro, uma frase por causa, com os nomes ("A, B e C"), um ou vários.
4. **Mortes que ninguém viu**: as que o censo contou além das nomeadas.
5. **Factos da crónica**: 17 chaves têm prosa (subida e queda de nível com os nomes dos níveis, fome,
   tempos difíceis, colonos, nascimentos...); as outras leem-se pela linha antiga.
6. **Fecho** na voz da vila.

O humor é a soma dos pesos dos factos (`Mood.WEIGHTS`). A **voz** (`Tone`) vem da condição da vila
nesse dia: próspera, estável, em dificuldades (em declínio, em crise, decadente) e **abandonada**
(ninguém vive lá). A voz muda a abertura (o céu sobre ruas vazias), o fecho e os dias calmos.

**Variedade sem repetição.** Cada *beat* tem 2 ou 3 redações (`Beats`, uma tabela: id e número de
redações). A redação sai de `SimRandom(seed da vila).fork(dia).fork(beat)`, e nunca é a mesma que o
mesmo beat teve no dia contado antes. A mesma vila lê-se sempre igual; outra vila lê-se diferente.

**Dias calmos dobram-se**: dias seguidos sem ataque, mortos nem entradas, na mesma voz, são uma página
("Dias 25 a 27: Paz, e nada a contar.").

### 3.3 Texto no cliente

O servidor manda frases (`ChroniclePage.Phrase`: chave + factos tipados: número, nomes, monstros,
nível, causa) no `VillageBook` (protocolo 33). O cliente (`ChronicleProse`) escreve-as na língua do
jogador: lista de nomes ("A, B e C" / "A, B and C"), monstros contados com plural próprio
("9 zombies"; um tipo desconhecido lê-se pelo nome do jogo), nível pelo nome em minúscula, causa
("às mãos de esqueletos", "numa queda"). As frases evitam concordâncias de género em PT-PT
("%1$s, que nos guardava, tombou…").

As redações estão em `en_us.json` e `pt_pt.json` (`citymustgrow.day.*`, ~150 linhas por língua). Um
teste de varrimento (`ChronicleWordsTest`) compõe dias em todas as vozes, céus, humores e factos e
confirma que cada redação pedida existe nas duas línguas com o número certo de lugares, e que não há
redações órfãs.

## 4. Decisões

| Pergunta | Decisão | Porquê |
|---|---|---|
| Resumo por dia ou evento a evento? | **Por dia**, como o utilizador pediu | Lê-se como um diário; os eventos repetidos ("1 died" × 5) passam a uma frase com nomes |
| Onde se compõe? | No **servidor**, em frases com chaves; texto no **cliente** | O `core` testa a gramática sem Minecraft; cada jogador lê na sua língua (história §7.1) |
| Guardar o texto? | **Não**: guardam-se factos, compõe-se ao abrir o livro | O texto muda com as traduções; os factos não |
| Markov de palavras? | **Não** nesta fatia | Gramática com lugares para factos (história §7.4) |
| Onde vive o livro-razão? | SavedData próprio, por dimensão | Não toca no snapshot da vila (limite de campos) nem nos codecs partilhados |
| E as entradas antigas? | Continuam, e um livro sem páginas mostra a lista antiga | Mundos antigos leem-se |

## 5. Lore: desenho do que vem depois

A lore lê os mesmos factos que decidem o estado do mundo; nada se inventa que não tenha acontecido.

### 5.1 Mitos de fundação (worldgen)
A história procedural (história §5) dá a cada vila gerada as suas eras. A primeira página da crónica
de uma vila adotada é o seu **mito de fundação**: quem a fundou (nomes Markov da cultura), vindos de
onde (a vila-mãe da linhagem ou "de além das montanhas" pela paisagem), e o acontecimento marcante de
cada era ("a peste do ano 40 levou metade"). Mesma gramática, factos vindos do `Fate`.

### 5.2 Gente notável
Um registo de **heróis** por vila: o guarda que abateu mais monstros (a experiência das tropas já
existe), quem caiu a defender a vila numa noite terrível, o fundador, o primeiro a casar com uma
vila vizinha. Entram nas crónicas ("o túmulo de Rui Lobo, que caiu na noite das hordas"), nas
conversas (tema *O passado*) e em placas e estátuas.

### 5.3 Rixas e alianças entre vilas
Já há casamentos que aproximam ou zangam vilas (`wedding_alliance`, `wedding_feud`) e afinidade na
rede. Uma **rixa** passa a ter história: começa num facto (um casamento roubado, uma caravana perdida,
bandidos de uma terra), cresce com outros, acaba numa paz contada. As duas crónicas contam o mesmo
facto, cada uma do seu lado.

### 5.4 Ruínas que contam o seu fim
Uma vila **dissolvida** deixa os edifícios no mundo (história §4). O livro-razão dela fica guardado:
um **livro numa arca** das ruínas (ou o atril da câmara) dá as últimas páginas ("Partiu o último da
nossa gente…"), com a voz abandonada. Um jogador que refunde a vila abre a crónica nova com esse
passado.

### 5.5 Progressão contada
Cada subida e queda já tem prosa com os nomes dos níveis. A seguir: **marcos** (o primeiro edifício
de pedra, a muralha fechada, a primeira caravana, a coroação de um reino) e **eras** da vila
("a era da muralha"), resumidas numa página por estação para as vilas velhas, para o livro não ser só
os últimos 40 dias.

## 6. Feito nesta fatia

- `core.chronicle`: `DayLedger`, `DayLedgers`, `Fallen`, `Sky`, `Tone`, `Mood`, `Beat`, `Beats`
  (a tabela), `Shape`, `Arg`, `Phrase`, `Page`, `DayComposer`.
- `common.chronicle`: `ChronicleSavedData` (`citymustgrow_days.dat`), `DayWitness` (céu, monstros,
  mortos), `ChronicleBook` (compõe as páginas do livro, as últimas 40).
- Protocolo 33: `ChroniclePage` no `VillageBook.days`.
- Cliente: `ChronicleProse` e o separador *Crónica* do livro em prosa, a página mais recente primeiro,
  com quebra de linha à largura (as páginas de uma vila abandonada a tinta desbotada).
- **Últimas páginas** de vilas abandonadas e em declínio: voz própria em todas as secções, e a
  entrada `emptied` diz que estas são as últimas páginas da crónica.
- Línguas EN e PT-PT (~150 redações cada), 24 monstros com singular e plural, 6 causas de morte.

Capturas (client gametest, 854×480, escala 2):

| EN | PT-PT |
|---|---|
| ![](img/cronicas-vivas-noite-en.png) | ![](img/cronicas-vivas-noite-pt.png) |
| ![](img/cronicas-vivas-en.png) | ![](img/cronicas-vivas-pt.png) |

## 7. Limites conhecidos

- O céu é o da dimensão (não distingue um deserto onde não chove).
- Só as vilas **carregadas** têm céu; um dia simulado fora de vista abre sem céu.
- Os bandidos (`feat/bandidos`) entram como qualquer outro monstro pelo id; quando existirem, ganham
  nome próprio nas línguas (`citymustgrow.foe.<id>.one|many`).
- As causas de morte vêm da fonte do dano; uma morte por desaparecimento (o censo deixou de ver o
  corpo) conta-se como "morreu sem ninguém ver".

## 8. Próximas fatias

1. **Ruínas que contam o seu fim** (§5.4): o livro-razão de uma vila dissolvida num livro escrito numa
   arca das ruínas; a refundação abre com ele.
2. **Mitos de fundação** (§5.1), quando a história procedural (história §10 passo 3) existir.
3. **Gente notável** (§5.2): registo de heróis, tema *O passado* nas conversas.
4. **Rixas** (§5.3) com início, meio e fim contados nas duas vilas.
5. **Eras e estações** (§5.5): resumos por estação para vilas com mais de 40 dias.
6. Mais factos no livro-razão: obras começadas e acabadas, caravanas chegadas, festas, encomendas.
