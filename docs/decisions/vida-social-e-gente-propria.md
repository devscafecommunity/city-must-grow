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
- `PeopleSkins` escolhe a skin pelo traje e pela pessoa. Se um resource pack tiver
  `textures/entity/people/custom/*.png`, essas substituem as geradas, para toda a gente.
- Nada disto foi visto no jogo: só foi verificado headless e numa pré-visualização desenhada a partir
  da skin.

**Fase 3** (substituir os villagers vanilla) fica para a leva seguinte.

![As 96 skins geradas, de frente](img/gente-skins.png)

