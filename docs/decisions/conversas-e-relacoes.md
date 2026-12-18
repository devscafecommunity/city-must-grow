# Conversas e relações com os villagers

Estado: aceite (2026-12-16). Primeira fatia em `feat/conversas-com-villagers`.

## Contexto

O cartão do villager (decisão `villagers-oficios-e-governacao.md` §5) diz quem a pessoa é, mas
não há nada a fazer com ela além dos Pedidos. O pedido do jogador: as boas ideias do MCA
(Minecraft Comes Alive) sem villagers dependentes do jogador, à maneira de Kingdom Come:
Deliverance e Mount & Blade / Bannerlord. Conversa e pedidos, presentes e relação, vida ambiente.

O que fica de fora do MCA, de propósito: casar com o jogador, villagers que seguem o jogador,
necessidades que só o jogador satisfaz. A vila continua a funcionar sem o jogador. A relação abre
portas (conversas, favores, cumprimentos), nunca é condição para a vila viver.

## Decisão

### Relação por pessoa

Cada habitante do censo tem, para cada jogador, uma relação de −100 a 100 (`core.social.Relation`),
guardada por dimensão em `citymustgrow_social.dat`. Começa em 0. Mostra-se no cartão como uma
faixa: hostil (< −50), desconfiado (−50..−11), neutro (−10..10), amigável (11..40), amigo
(41..75), confidente (> 75).

O que a move:

| Ato | Efeito |
| --- | --- |
| Primeira conversa do dia | +1, só até 15 (conversa sozinha não faz amigos) |
| Presente | segundo o gosto da pessoa, com rendimento decrescente no mesmo dia |
| Favor cumprido | +12 |
| Ferir a pessoa | −15 (a família −7) |
| Matar alguém da família | −40 aos familiares |
| Matar alguém da vila | −10 a todos os outros |

Como em Bannerlord, o que se faz a alguém chega à família. Não há decaimento: como em KCD, a vila
lembra-se.

### Conversa por temas

O cartão ganha uma conversa: o jogador escolhe um tema e a pessoa responde com uma linha
(`core.social.Conversation`). As linhas são chaves de tradução com argumentos, escolhidas de forma
determinística pela pessoa, pelo dia e pelo tema (a mesma pergunta no mesmo dia dá a mesma
resposta).

- **Novidades**: o mais recente da crónica da vila (nasceu alguém, subiu de nível, racionamento).
- **Rumores**: de outras vilas (o nível, se é capital) e das ameaças dos últimos dias. Só a partir
  de amigável: um estranho não ouve rumores.
- **Ofício**: o que a pessoa faz, pela profissão ou pelo ofício que serve.
- **Família**: cônjuge, filhos, pais. A partir de neutro.
- **A vila**: a opinião da pessoa sobre como a vila está (prosperidade, comida).
- **Favor**: ver abaixo.

Um hostil não conversa; um desconfiado responde seco aos temas pessoais.

### Presentes

O jogador dá o que tem na mão (um item de cada vez). Cada pessoa tem gostos fixos, tirados da sua
identidade e da profissão (`core.social.Tastes`): um tipo de presente que adora (+10), um de que
gosta (+5) e um de que não gosta (−4). Os restantes presentes reconhecidos valem +2. O que não é
presente (terra, pedra) é recusado e fica com o jogador. No mesmo dia, o n-ésimo presente vale
1/n. Os tipos de presente: comida, doces, flores, pedras preciosas, livros e as ferramentas do
ofício.

### Favores (os pedidos da pessoa)

A partir de neutro, uma pessoa pode pedir um favor: trazer uma quantidade de um material que falta
à vila para a próxima obra, ou comida quando a vila raciona. Aceitar é implícito: o que o jogador
dá à pessoa desse material conta para o favor. Cumprido, o material vai para o stock da vila e a
relação sobe 12. A vila não espera pelo favor: compra, recolhe e constrói como sempre.

### Vida ambiente

- **Cumprimentos**: ao passar perto de alguém da vila, a pessoa cumprimenta (na barra de ação),
  conforme a hora do dia e a faixa; um amigo diz o nome do jogador, um hostil resmunga. No máximo
  uma vez por pessoa a cada meio dia de jogo.
- **Conversas ouvidas**: dois villagers juntos (no sino ou à vontade) conversam entre si sobre as
  novidades e o que o jogador fez. Quem passa perto ouve uma linha, como em KCD.

### Diálogos mais ricos

As linhas deixaram de ser uma por situação. Cada coisa pode ser dita de 2 a 6 maneiras (chave
`<base>.<n>`). A escolha continua determinística: pela pessoa, pelo dia e pelo tema; nas conversas
ouvidas, também pelo momento. Todas as linhas existem em pt_pt e en_us, e o `DialogueWordsTest`
garante três coisas:

- toda a linha dita tem palavras nas duas línguas;
- toda a linha traduzida é dita por alguém;
- as duas línguas usam os mesmos argumentos.

**Feitio** (`core.social.Temper`), tirado da identidade e igual para a vida toda:

| Feitio | Como é |
|---|---|
| alegre | caloroso, ri-se com facilidade |
| rabugento | resmunga por tudo, mas quer bem |
| tímido | poucas palavras, desvia o olhar |
| tagarela | sabe da vida de todos e conta |
| sensato | fala devagar, por provérbios |

O feitio dá o cumprimento de quem não é amigo, a resposta "nada de novo" e uma parte da conversa
ouvida.

**Estado de espírito da vila** (`core.social.Mood`):

- valores: calma, próspera, com medo (ameaças), com fome (racionamento), de luto (mortes);
- prioridade: luto, depois fome, depois medo;
- efeito: um cumprimento em cada três fala disso enquanto a vila está em apuros; as respostas sobre
  a vila também falam de luto e de medo.

**Conversa com o jogador.**

- **Ofício:** cada uma das 13 profissões vanilla e cada um dos 11 ofícios do mod (guarda, arqueiro,
  construtor, lenhador...) tem linhas próprias. Um mestre (nível 5) ou um novato (nível 1) às vezes
  fala como tal.
- **Confidências:** um confidente conta às vezes um segredo ou uma confidência sobre a vila.
- **Presentes e favores:** são agradecidos de várias maneiras.

**Conversas ouvidas: duas pessoas, duas falas.** Quem passa ouve um diz e, 3 s depois, o outro
responde, na barra de ação. O assunto é sorteado entre o que há para dizer, e o que pesa mais sai
mais vezes:

- a novidade da crónica;
- o que pensam do jogador (amigo ou hostil);
- o parentesco entre os dois: casal, pai ou mãe e filho, irmãos;
- o estado de espírito da vila;
- a obra que a vila quer;
- o ofício de quem fala;
- a hora do dia;
- o feitio de quem fala.

### Interações únicas

As quatro mecânicas abaixo vivem no `core` e são deterministas. Ficam guardadas com as relações:
`SocialSavedData` passa ao formato 2, com campos opcionais, por isso os mundos antigos continuam a
carregar.

**Gestos no cartão** (`core.social.Gesture`): elogiar, contar uma piada, provocar e consolar. Só
conta um gesto por dia; os seguintes são recebidos com "já chega por hoje". Os gestos sozinhos só
sobem a relação até 40.

| Gesto | Como é recebido |
|---|---|
| Elogio | tímido +4; alegre e tagarela +3; sensato +2; rabugento +1 |
| Piada | alegre +4; tagarela +3; tímido e sensato +1; rabugento −3. Em dias de luto, fome ou medo: −3 ("não é altura") |
| Provocação | só entre amigos; a quem mal conhece o jogador, −4. Entre amigos: alegre +3, rabugento e tagarela +2, sensato +1, tímido −3 |
| Consolo | só quando a vila está em apuros: +5 (rabugento +3, sensato +4), e fica na memória. Fora disso, não muda nada |

Um desconfiado não se deixa levar por gestos, e um hostil recusa-os.

**Reciprocidade** (`Keepsakes`): um amigo, no máximo uma vez a cada 7 dias e em cerca de uma
conversa em três, dá ao jogador uma lembrança feita pelas suas mãos:

- profissões vanilla: o lavrador dá pão, o bibliotecário um livro, o pedreiro tijolos;
- ofícios do mod: o construtor dá tábuas, o mineiro carvão;
- uma criança dá um dente-de-leão; quem não tem ofício, uma papoila.

**Boca-a-boca:** quando um villager fala bem ou mal do jogador numa conversa ouvida, quem ouve sobe
ou desce 1 ponto. Acontece no máximo uma vez por dia e só enquanto a relação de quem ouve está entre
−15 e 15: o boca-a-boca apresenta o jogador, mas não faz amigos.

**Relações entre villagers** (`Bond`): cada par tem uma relação fixa, tirada da identidade dos
dois. Cerca de 18 % dos pares são amigos e 10 % rivais; a família conta à parte.

- As conversas ouvidas mostram-nas: amigos que se guardam o lugar no banco, rivais que discutem por
  causa das galinhas.
- Também falam de terceiros, um amigo ou um rival de quem fala.
- O novo tema **Pessoas** faz a pessoa falar de outra da vila: primeiro da família, depois de um
  amigo ou de um rival, às vezes de qualquer um.

**Rotina e memória** (`Conversation.encounter`):

- **A dormir:** quem está a dormir e é acordado resmunga, à sua maneira.
- **A trabalhar:** em cerca de uma conversa em três, despacha quem mal conhece, exceto se a pergunta
  for sobre o ofício.
- **Memória:** cada pessoa lembra-se da última coisa marcante que o jogador lhe fez:
  - um presente adorado ou detestado;
  - um favor cumprido;
  - um golpe nela;
  - um golpe ou uma morte na sua família;
  - um consolo.
- **Quando fala disso:** na primeira conversa a partir do dia seguinte, até 10 dias depois, e uma
  única vez. Por exemplo: "Ainda guardo o que me deste: pão".

## Consequências

- O cartão do villager cresce: faixa de relação, temas e presente. O protocolo ganha
  `VillagerAsk.What` com os temas e `VillagerSays` (servidor → cliente) com a resposta.
- Tudo o que decide vive no `core` (sem aleatoriedade: hashes da identidade e do dia); o `common`
  só junta os factos (crónica, ameaças, outras vilas, profissão) e entrega.

## Fora desta fatia

- Efeitos da relação nos preços dos Pedidos e do mercado (hoje a reputação da vila, `Standing`,
  é a única fonte para o mercado).
- Opiniões sobre o líder e decretos (Fase 8, decretos), fações e eleições.
- Gostos e linhas por data pack.
- pt_br: o jogo cai para en_us num cliente em português do Brasil; as linhas estão só em pt_pt e
  en_us.
- O tempo do mundo (chuva, trovoada) nas conversas: o `core` não o sabe hoje.
- Vozes e animações próprias.
