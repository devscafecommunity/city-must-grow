# Ferramentas de desenvolvimento

O mod não depende de outros mods, por isso traz as suas próprias ferramentas para quem o constrói
e testa. Todas são comandos de operador, do lado do servidor (funcionam com um cliente sem o mod)
e nenhuma fica guardada com o mundo.

`/cmg` é o nome curto de `/citymustgrow`: `/cmg edit set stone` é o mesmo que
`/citymustgrow edit set stone`.

## Editor de mundo (`/citymustgrow edit ...`)

Um editor ao estilo do WorldEdit, feito no mod (`common.edit`, com a aritmética da caixa em
`core.edit`). Serve para montar cenários de teste e para desenhar edifícios que as vilas depois
constroem.

### Selecionar

| Comando | O que faz |
|---|---|
| `edit wand` | Dá a varinha (um machado de madeira marcado). Clique esquerdo num bloco: primeiro canto. Clique direito: segundo canto |
| `edit pos1 [x y z]`, `edit pos2 [x y z]` | Marca um canto onde se está, ou na posição dada |
| `edit expand <n> [direção]` | Cresce a seleção `n` blocos nessa direção |
| `edit expand vert` | Estica a seleção do fundo ao topo do mundo |
| `edit contract <n> [direção]` | Encolhe: `contract 2 down` baixa o topo 2 blocos |
| `edit shift <n> [direção]` | Desloca a seleção (não os blocos) |
| `edit size`, `edit show` | Diz o tamanho; `show` desenha as arestas com partículas |
| `edit desel` | Esquece a seleção |

A direção é `up`, `down`, `north`, `south`, `east`, `west`, `me` (para onde se olha; a olhar bem
para cima ou para baixo é `up` ou `down`) ou `back`. Sem direção, vale `me`.

### Escrever

| Comando | O que faz |
|---|---|
| `edit set <bloco>` | Enche a seleção |
| `edit replace <quais> <bloco>` | Troca só os blocos que `<quais>` aceita (um bloco, um estado ou uma etiqueta: `#minecraft:logs`) |
| `edit walls <bloco>` | Só os quatro lados |
| `edit faces <bloco>` | Os seis lados (uma caixa oca) |
| `edit move <n> [direção]` | Leva os blocos e a seleção, e deixa ar para trás |
| `edit stack <n> [direção]` | Repete a seleção `n` vezes, encostada |
| `edit count <quais>` | Conta, sem escrever |

Os blocos são escritos tal como são dados: nada cai, nada larga itens, um baú não se despeja no
chão. Depois de `set`, `replace`, `walls` e `faces`, o que foi escrito liga-se ao que está ao lado
(cercas, muros, vidraças, escadas).

### Copiar e colar

| Comando | O que faz |
|---|---|
| `edit copy`, `edit cut` | Copia a seleção (o `cut` deixa ar). Fica lembrado de onde se estava |
| `edit paste` | Cola na mesma posição relativa a quem cola. `edit paste noair` não cola o ar |
| `edit rotate <90\|180\|270>` | Roda o que está copiado, no sentido dos ponteiros, à volta de quem copiou |
| `edit flip [direção]` | Espelha o que está copiado (este-oeste ou norte-sul) |

O conteúdo dos blocos (baús, tabuletas) vai com eles. As entidades não são copiadas.

### Desfazer

`edit undo [n]` e `edit redo [n]`. Cada jogador tem a sua história, com as últimas 30 alterações;
a consola e os blocos de comandos partilham uma. A história acaba quando o servidor para.

### Guardar e carregar

- `edit save <id>` grava a seleção como um template de estrutura do jogo, em
  `<mundo>/generated/<namespace>/structures/<caminho>.nbt`. O jogo lê-o logo dali:
  `/citymustgrow debug build <id>` manda a vila mais próxima construí-lo, e o ficheiro pode ser
  copiado para um data pack (`data/<namespace>/structure/`).
- `edit load <id>` põe qualquer template na área de transferência: os guardados, os de um data
  pack e os do jogo (`minecraft:village/plains/houses/plains_small_house_1`). O canto mais baixo
  fica onde está quem cola.

### Limites

- Uma operação toca no máximo 500 000 blocos, e só em chunks carregados.
- As entidades (quadros, suportes de armadura, animais) não são copiadas nem guardadas.
- A história não fica guardada com o mundo.

## Afinar o gerador de estruturas

Uma casa gerada que passa as verificações (`VoxelValidator`) é sólida, mas pode não ser boa. Estas
ferramentas servem para ver muitas casas de uma vez, medi-las e prender o que já se conseguiu.

### O ciclo

1. **Ver.** `debug structure gallery` ergue uma casa por seed, lado a lado.
2. **Medir.** `debug structure survey` (ou `./gradlew :core:test`, que deixa o relatório em
   `core/build/reports/structure/survey.txt`) diz como cada medida se espalha e dá as receitas dos
   extremos, para ir ver as piores.
3. **Mudar o gerador** (e a sua `VERSION`, se o que uma receita dá mudar).
4. **Prender.** Apertar o limite da regra em `Refinements`, ou acrescentar uma regra. O
   `SurveyTest` falha se alguma casa de qualquer tamanho quebrar uma regra, e diz quais.

### Medidas (`Measures`)

Números tirados das células de uma estrutura:

| Medida | O que é |
|---|---|
| `footprint`, `height`, `blocks` | Células do chão, altura, blocos postos |
| `floor`, `free_floor_share` | Chão interior (todos os pisos) e a parte dele livre para andar |
| `windows`, `window_share` | Janelas, e a parte das paredes que é janela |
| `beds`, `lights` | Camas e luzes |
| `floor_per_bed`, `blocks_per_bed` | Chão e blocos por cama |
| `roof_share` | Parte dos blocos que é telhado |
| `door_offset` | Distância da porta ao meio da parede: 0 no meio, 1 no canto |

Uma medida nova é uma linha em `Measures.of`.

### Regras de refinamento (`Refinement`, `Refinements`)

Uma regra é uma medida entre dois limites, com uma frase que diz porquê. As das casas
(`Refinements.HOUSE`):

| Regra | Medida | Limites |
|---|---|---|
| `windows` | `window_share` | 0,06 a 0,25 |
| `room_to_walk` | `free_floor_share` | pelo menos 0,6 |
| `room_per_sleeper` | `floor_per_bed` | pelo menos 5 |
| `door_by_the_middle` | `door_offset` | no máximo 0,5 |
| `a_light` | `lights` | pelo menos 1 |
| `roof_in_measure` | `roof_share` | 0,1 a 0,4 |

Os limites estão onde o gerador está hoje, ou logo por dentro: são um trinco, não um objetivo.
Aperta-se um quando o gerador o ultrapassa.

### Levantamento (`Survey`)

`Survey.of(receitas, regras)` desenha todas as receitas e conta: quantas deram casa e porque é que
as outras não deram (por fase), quantas são diferentes entre si, como cada medida se espalha
(mínimo, percentil 10, mediana, percentil 90, máximo, com as receitas dos dois extremos) e que
regras foram quebradas, com até 5 receitas de exemplo.

O `SurveyTest` corre-o para todos os tamanhos de casa em três formas (1 piso e 1 cama; 1 piso e 3
camas; 2 pisos e 4 camas), 6 seeds cada, e exige: nenhuma regra quebrada, todas as receitas dão
casa, e pelo menos 90% das casas são diferentes.

### Comandos

| Comando | O que faz |
|---|---|
| `debug structure gallery [n] [largura profundidade] [pisos camas] [paleta]` | Ergue `n` casas (8 por omissão, até 64) em filas de 8, cada uma com uma tabuleta com a forma, a paleta e a seed. Com tamanho, são as mesmas receitas que o `survey` desenha |
| `debug structure survey [seeds] [largura profundidade] [pisos camas] [paleta]` | Faz o levantamento: sem tamanho, de todos os tamanhos (1 piso, 1 cama). O resumo vai para o chat, o relatório inteiro para o log. No máximo 6000 casas |
| `debug structure inspect [id]` | Medidas e regras quebradas de uma receita; os cortes em texto vão para o log. Sem id, a casa da última galeria mais próxima |
| `debug structure raise <id>` | Ergue de uma vez qualquer projeto (uma receita, um template) ao lado de quem pede |
| `debug structure place ...`, `debug structure house ...` | Já existiam: uma casa de uma seed, erguida de uma vez ou construída pela vila |

Sem paleta, vale a da vila mais próxima (ou `oak`).

### Limites

- Só as casas têm gerador, medidas e regras. A muralha, as ruas e os lotes não têm levantamento.
- As medidas olham para as células, não para o aspeto: uma casa pode cumprir todas e ser feia.
- A galeria não limpa o terreno: ergue as casas como um construtor as poria.

## Comandos de debug da vila (`/citymustgrow debug ...`)

Servem para pôr uma vila no estado que um teste precisa, sem esperar que ela lá chegue. Todos agem
sobre a **vila mais próxima** de quem dá o comando (até 128 blocos), salvo indicação em contrário.

### Moldar a vila (`debug village ...`)

| Comando | O que faz |
|---|---|
| `debug village` | Resumo: nível e pico, condição (com os dias em falta do nível e os dias difíceis), pessoas e camas, prosperidade, reino, edifícios e a obra em curso |
| `debug village level <n>` | Põe a vila nesse nível, para cima ou para baixo. Nível 6 coroa-a, se a linhagem não tiver capital |
| `debug village population <n>` | Acerta as pessoas que a vila conta |
| `debug village construct <edifício> [free]` | Começa já um edifício desse tipo, com o desenho que a vila escolheria. Com `free`, recebe antes o que ele custa |
| `debug village finish` | Acaba de uma vez a obra em curso (construção, melhoria, reparação ou demolição) |
| `debug village abandon` | Desiste da obra em curso: o lote fica livre e o que não foi posto é devolvido |
| `debug village demolish [force]` | Deita abaixo o edifício onde se está. Com `force`, mesmo sem cama para quem lá dorme |
| `debug village crown` | Sobe-a a capital e coroa-a, se a linhagem ainda não tiver capital |
| `debug village wall` | Ergue de uma vez a muralha toda e as escadas, sem gastar stock, no estilo do nível da vila |
| `debug village wall <nível>` | O mesmo, no estilo de uma vila desse nível: 3 paliçada, 4 pedregulho, 5 ou mais tijolo de pedra. A muralha fica com esse estilo seja qual for o nível da vila, até outro `wall`, um `wall remove` ou o servidor parar |
| `debug village wall remove` | Deita a muralha abaixo de uma vez, sem devolver material; volta ao estilo do nível da vila e o construtor refá-la se a vila precisar |
| `debug village stock clear` | Esvazia o stock (`debug give <item> <n>` enche-o) |
| `debug village remove` | Esquece a vila e tudo o que a rede sabe dela. Os blocos ficam |

O que cada um ignora e o que respeita:

- `level` não mexe em mais nada: o que a vila já construiu fica, e ela volta a subir sozinha se
  tiver o que o nível seguinte pede (`debug grow why` diz o que falta).
- `population` muda só a conta: os aldeões que andam no mundo ficam como estavam.
- `construct` ignora o nível, as necessidades, o bibliotecário, o cartógrafo e o limite de obras
  do servidor. Continua a precisar de lugar no terreno, dos materiais (sem `free`) e de não ter
  outra obra. Um tipo que nasce de outro (`improved_house`) melhora um edifício que a vila tenha
  construído; sem nenhum, responde `no_room`.
- `finish` põe os blocos que faltam como um construtor os poria e fecha a obra como ele a fecha
  (vistoria, estandarte na câmara, lote libertado numa demolição).
- `demolish` só deita abaixo o que a vila construiu ela própria: é a única coisa de que sabe o
  material. Depois, `finish` acaba a demolição.

### Colónias, rotas e reino

| Comando | O que faz |
|---|---|
| `debug colonize here <nome>` | Funda já uma colónia da vila mais próxima (até 2048 blocos) onde se está, sem procura nem expedição. Fica na linhagem e no reino dela |
| `debug colonize force` | Já existia: a vila começa agora a procurar sítio para uma colónia |
| `debug network befriend` | Põe a vila na afinidade máxima com todas as vizinhas: passam a planear estradas, a emprestar guardas e a partilhar reputação |
| `debug network road` | Já existia: planeia e pavimenta as estradas da vila |
| `debug network trade`, `debug network arrive` | Já existiam: manda as caravanas agora, e fá-las chegar |

Uma rota comercial de ponta a ponta: `debug found A`, afastar-se uns 200 blocos, `debug colonize
here B`, `debug network befriend`, `debug network road`, `debug give minecraft:bread 200` e
`debug network trade`.

### Os outros

| Comando | Para quê |
|---|---|
| `wall plan` | O que a muralha vai ser: estilo, colunas a murar e por fazer, troços, água deixada aberta, escadas, postos para arqueiros no adarve (fora do `debug`: `/citymustgrow wall plan`) |
| `debug`, `debug villages`, `debug content` | O que está a correr, as vilas, o que o data pack carregou |
| `debug found <nome>`, `debug scan` | Fundar uma vila onde se está; procurar vilas do jogo à volta |
| `debug give <item> <n>`, `debug build <template>` | Encher o stock; mandar construir um projeto concreto |
| `debug plan <l> <p>`, `debug lots` | Reservar um lote; listar os lotes |
| `debug needs`, `debug grow`, `debug grow why` | O que a vila quer, uma decisão agora, o que falta para o nível seguinte |
| `debug structure ...` | O gerador de estruturas (acima) |
| `debug ultratick <n>`, `debug fastgrowth on\|off` | Acelerar o tempo; dar às vilas os materiais de que precisam, sem esperar por eles |
| `debug threats`, `debug alarm`, `debug care`, `debug ai` | Defesa |
| `debug prices`, `debug trades`, `debug market`, `debug contracts`, `debug requests`, `debug actor` | Mercado, contratos, encomendas, atores |

### Limites

- `construct` escolhe o desenho pela vila; para um projeto exato usa-se `debug build <id>`.
- `demolish` não deita abaixo edifícios de vilas do jogo nem o que um jogador construiu.
- `colonize here` não constrói nada: a colónia começa sem edifícios, com 2 pessoas, e cresce
  como qualquer vila. Duas vilas mais perto do que a distância de fusão configurada acabam juntas.
- `remove` não apaga blocos nem aldeões, e um `debug scan` pode voltar a encontrar a vila.
