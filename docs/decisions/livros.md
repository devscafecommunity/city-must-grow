# Livros de perícia: ler devagar, aprender e desbloquear o outro perk do par

> Pedido (2026-12-20): «Por falar em comerciante de livros, uma mecânica muito interessante de Mount
> and Blade são os livros, no qual você pode aumentar os valores de proficiências; além disso pode ser
> a única forma de conseguir perks bloqueadas por já ter sido pegado o par, por exemplo em trade no
> nível 2 você tem Haggler e Eye for Business, se pegar uma a outra é bloqueada mas com um livro você
> tem chance de desbloquear a outra. Para balancear, os livros demoram bastante a ser lidos e seria
> interessante ter um quote parafraseando livros famosos ou falas de pessoas importantes, ex.:
> Leadership > The Book of Mircilium the Great: você começa a ler e no outro dia termina, e quando
> termina tem um pequeno quote; além do que o user deve manter o livro seguro para não ser roubado
> durante a leitura e demora tempo in game para terminar de ser lido.»

Assenta na ficha do jogador ([`ficha-do-jogador.md`](ficha-do-jogador.md)): sete perícias que sobem
com o uso, perks em pares exclusivos por escalão.

## 1. Decisões

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| O que é um livro | um item por livro; um item com o livro num componente | **um item** (`citymustgrow:skill_book`) com o id do livro no componente `citymustgrow:book` | um data pack junta livros sem código; um livro antigo continua a ser o mesmo livro depois de um `/reload` |
| Onde vivem os números | código; data pack | **data pack** (`data/<ns>/citymustgrow/book/<id>.json`) | pedido de dados desde o início; regras (≥ 1 dia, chance ≤ 100) validadas ao carregar |
| Como se lê | ecrã de leitura; tempo de jogo | **tempo de jogo** enquanto o livro anda com o leitor (no inventário, no servidor, uma vez por segundo) | «demora tempo in game»; não prende o jogador num ecrã |
| Quanto tempo | horas reais; dias de jogo | **dias de jogo**: comum 1, invulgar 1,5, raro 2 (mínimo 1, regra do core) | «começa a ler e no outro dia termina» |
| Como acaba | sozinho; ao usar | lido o fim, o livro **espera ser fechado** (barra dourada, aviso no chat); **usá-lo** fecha-o e abre a citação | uma citação que salta a meio de uma luta estraga a luta e a citação |
| Onde fica o progresso | só no jogador; só no livro | **no livro** (componente `citymustgrow:bookmark`: leitor, leitura, páginas lidas, total); o registo do jogador guarda a última vista | «manter o livro seguro»: quem o perde perde-o com o marcador; quem o recupera continua |
| Livro roubado, largado ou guardado | o ladrão continua; recomeça | a leitura **espera**; o marcador é **de quem lê**: o dono que o recupera continua; **qualquer outro que o abra recomeça do início** (e o marcador passa a ser dele) | perceber um livro é de quem o lê; um livro roubado custa o tempo de leitura ao dono, que é o castigo certo |
| Guardar num baú | lê-se na mesma; pára | **pára** (só se lê o que se leva consigo) | a tensão pedida: levar consigo arrisca o roubo, guardar atrasa a leitura |
| Perk do par | escolher com ponto; dado sem ponto | **dado** sem gastar ponto, guardado **ao lado** da ficha (não dentro): conta em todos os efeitos e na XP de aprendiz | o ponto do escalão já foi gasto no outro; a regra «um por par» da ficha não muda para quem não leu |
| Que perk | qualquer; o fechado pelo par | só um perk **da perícia do livro** que esteja **excluído pelo par** (o outro já escolhido) e que nenhum livro tenha dado; se houver vários (escalões diferentes), um ao acaso | exatamente o caso pedido (Regateiro/Faro para Negócio) |
| A sorte | `Math.random`; `SimRandom` | **`SimRandom`** semeado pela semente do mundo, o UUID do jogador, o id do livro e quantos livros já leu | determinístico: um recarregar nunca volta a rolar |
| Reler | ensina de novo; nada | **nada**: um livro lido só mostra a citação outra vez | sem quinta de XP com o mesmo livro |
| Citações | texto real; paráfrase | **paráfrases** de obras e ditos célebres, com autores fictícios («Mircílio, o Grande», «Mestre Sunzo», «Adamo, o Ferreiro»...) em EN e PT-PT | o exemplo do utilizador; nunca texto com direitos copiado |
| Ícone | um modelo por livro; tinta | **um modelo** com a capa tingida pela cor da perícia (`custom_model_data` → `tints`), os raros brilham | um data pack não precisa de texturas para um livro novo |
| Interruptor | não; sim | sistema **`reading`** em `systems` (e a `progression` ligada) | regra do projeto; não castiga ninguém, por isso não precisa de proteção a vilas novas |

## 2. Os livros (data pack)

```json
{"skill": "leadership", "xp": 500, "perk_chance": 25, "days": 1.5, "rarity": "uncommon", "price": 12}
```

As palavras são linhas de língua (`citymustgrow.skillbook.<id>.title|author|quote`); um data pack sem
resource pack pode escrever `"title"`, `"author"` e `"quote"` em texto simples.

| Raridade | Dias | XP | Chance do perk | Preço (esmeraldas) |
|---|---|---|---|---|
| Comum | 1 | 300 | 15% | 8 |
| Invulgar | 1,5 | 500 | 25% | 16 |
| Raro | 2 | 900 | 40% | 32 |

Catorze livros, dois por perícia:

| Perícia | Livro (autor fictício) | Inspirado em |
|---|---|---|
| Liderança | O Livro de Mircílio, o Grande · Conselhos a um Jovem Príncipe (Nicolau das Torres Brumosas) | Marco Aurélio, *Meditações*; Maquiavel, *O Príncipe* |
| Combate | A Arte da Guerra Longa (Mestre Sunzo) · O Rolo das Cinco Pedras (Mushashin, o Errante) | Sun Tzu; Miyamoto Musashi |
| Pontaria | A Corda Silenciosa (Herrigão) · O Amigo do Arco (Ascânio, o Mestre-Escola) | Herrigel, *Zen na Arte do Tiro com Arco*; Ascham, *Toxophilus* |
| Equitação | Do Cavaleiro (Xenofonte de Atas) · O Almanaque do Cavaleiro (Duarte da Costa Ocidental) | Xenofonte, *Da Equitação*; D. Duarte, *Livro da ensinança de bem cavalgar* |
| Comércio | A Riqueza dos Reinos (Adamo, o Ferreiro) · O Almanaque do Pobre Ricardo (Benedito, o Impressor) | Adam Smith; Benjamin Franklin |
| Engenharia | Os Dez Livros da Construção (Vitrúvio, o Velho) · A Alavanca de Arquimedão | Vitrúvio; Arquimedes |
| Lábia | Do Orador (Cícero do Fórum) · As Três Pedras da Persuasão (Aristo, o Mestre) | Cícero; Aristóteles, *Retórica* |

## 3. Ler

Usar um livro, por ordem (a primeira regra que vale, `ReadingLog.Use`):

1. **Em branco**: o livro já não existe nos data packs.
2. **Desligado**: o sistema `reading` (ou `progression`) está desligado.
3. **Conhecido**: já foi lido; mostra a citação outra vez, não ensina nada.
4. **Fechar**: o marcador é do jogador e todas as páginas estão lidas: ensina, rola o perk, citação.
5. **Progresso**: é o livro em curso: quanto falta (barra de ação).
6. **Retomar**: um livro do jogador posto de lado por outro: continua onde estava o marcador.
7. **Começar**: livro novo ou com o marcador de outra pessoa: começa do início, marcador novo.

Enquanto o leitor leva o livro em curso no inventário, o servidor soma 20 ticks por segundo ao
marcador (o `inventoryTick` do próprio item); só o livro em curso avança (ler outro pára este, que
guarda o marcador). Lido o fim, a barra fica dourada e o chat avisa: «usa-o para fechar o livro».

## 4. Manter o livro seguro

- O marcador viaja **com o livro**: largado no chão, guardado num baú, morto o jogador, roubado.
- A leitura **só avança com o livro no inventário do leitor**. No separador Leitura o livro aparece
  como «não está contigo: a leitura espera».
- Quem não é o leitor e abre o livro **recomeça do início** (o marcador passa a ser seu).
- Portas para quem rouba (feat/bandidos, `// WAVE1-BANDIDOS:` em `ValuableItems`):
  `Readings.VALUABLES` (`ValuableItems`: quanto vale um stack e se o dono está a meio dele) e
  `Readings.THEFT` (`TheftHook`: avisa o leitor de que o livro foi roubado com o marcador).

## 5. Perks dos livros

O perk desbloqueado fica no registo de leitura do jogador (`ReadingSavedData`), **não** na ficha:
`Sheets.modifier` e `Sheets.practise` contam-no ao lado dos perks da ficha (`Learned.withPerks`), por
isso conta nos efeitos (preço, guardas, atributos, XP de aprendiz) mas não gasta pontos nem muda a
regra «um por par» para escolher. No separador Perks aparece marcado como aprendido num livro.

## 6. Fechar o livro

O ecrã da citação (`QuoteScreen`, do kit): título, autor, a citação, a experiência ganha e o perk
desbloqueado se a sorte o deu. No chat fica a linha «Título: «citação» — autor» (a crónica do jogador).

## 7. O ecrã

Novo separador **Leitura** na ficha: à esquerda o livro em curso (título, autor, perícia, barra,
dias lidos de dias totais e onde está: contigo, longe, lido até ao fim); à direita os livros lidos
(a citação no tooltip) e os perks aprendidos em livros. O servidor envia `ReadingView` antes da ficha
cada vez que esta se abre e depois de cada uso de um livro.

![Livro a ler, com a barra](img/livros-leitura.png)
![Separador Leitura](img/livros-separador.png)
![Livro guardado no baú de ender: a leitura espera](img/livros-longe.png)
![A citação ao fechar o livro](img/livros-citacao.png)
![Depois de fechar: livros lidos e o perk aprendido](img/livros-depois.png)
![Perk aprendido num livro, ao lado do escolhido](img/livros-perk.png)

## 8. Onde arranjar livros (por agora)

- Loot table **`citymustgrow:books/bookseller_stock`** (2 a 4 livros, pesados pela raridade): o stock
  do livreiro viajante (feat/taverna-viva, nota `// WAVE1-TAVERNA:` em `Books`). Também serve
  `/loot give @s loot citymustgrow:books/bookseller_stock`.
- Comandos de depuração: `/citymustgrow debug book list | give <id> | read <ticks> | forget`.
- Menu criativo (Ferramentas): o livro sem id lê-se «em branco».

## 9. Dados e persistência

- `core.reading` (puro, determinístico): `Book`, `Rarity`, `Bookmark`, `ReadingLog` (regras de uso,
  abrir, seguir o marcador, fechar e rolar), `Learned` (a ficha com os perks dos livros ao lado).
- `common.reading`: `BookFiles`/`Books` (data pack e reload), `BookComponents` (os dois componentes),
  `SkillBookItem`, `BookLooks` (nome, lore, cor da capa), `ReadingSavedData` (`citymustgrow_readings`,
  com o overworld, por UUID), `Readings` (a fachada), `ReadingViews`, `BookDebug`, `ValuableItems`,
  `TheftHook`.
- Protocolo v33: `ReadingView` e `BookQuote` (servidor → cliente).

## 10. Fatias

1. **Esta:** tudo acima.
2. O livreiro vende-os; livros nas bibliotecas das vilas e nos baús das estruturas (modificar loot
   tables vanilla); os bandidos levam o livro em leitura; proficiências de armas (feat/armas-e-maos)
   como alvo de livros.
3. Livros que só se leem com Lábia ou nível mínimo; ler à luz (de noite sem luz não se lê); escrever
   um livro próprio.

## 11. Estado

**Fatia 1:** feita no ramo `feat/livros`.
