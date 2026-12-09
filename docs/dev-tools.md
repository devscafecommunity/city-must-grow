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
