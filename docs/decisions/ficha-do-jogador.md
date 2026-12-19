# Ficha do jogador: perícias que sobem com o uso, nível e perks

> Pedido (2026-12-19): «adicionar um item que é basicamente uma placa, como o mapa, com uma UI que
> serve de perfil do utilizador, onde ele pode pôr pontos de perícia e seguir as missões; tem de ser
> uma boa mistura de Kingdom Come: Deliverance, Mount & Blade: Warband e Bannerlord». Referências: o
> ecrã do jogador do KCD (figura numa moldura gótica, lista de atributos com barras de progresso,
> «pontos de perk disponíveis»), o ecrã de personagem do Warband (atributos, perícias com «+»,
> proficiências, pontos) e o inventário do Bannerlord.
>
> Esclarecimento do utilizador (mesmo dia): o item é uma **placa de identidade de ferro**, como uma
> chapa de identificação antiga, com letras gravadas em relevo em duas linhas e rebordo em relevo,
> pendurada num fio. Receita: **fio no centro da grelha e um lingote de ferro logo abaixo**.
>
> Respostas do utilizador (formulário, 2026-12-19):
> - progressão **à KCD**: cada perícia sobe com o **uso** (combater, negociar, construir...), o nível
>   principal sobe com as perícias, e os pontos vão para **perks**;
> - as perícias **mudam o jogo a sério**, ligadas aos sistemas do mod (tropas, mercado, obras,
>   relações) e ao combate vanilla. Exemplos aceites: Liderança dá mais tropas, Comércio dá melhores
>   preços na vila, Engenharia faz as obras andar mais depressa, Equitação dá mais velocidade a cavalo.

## 1. Decisões

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| Como sobem as perícias | pontos à Warband (subir de nível e distribuir); uso à KCD | **uso** (KCD) | pedido do utilizador; o jogador fica bom naquilo que faz, sem menus de distribuição |
| O que dá o nível principal | atributos próprios; só um número | **soma das perícias**, e abre o último escalão de perks | à KCD: mede o progresso geral; ter um papel real (abrir os perks de mestre) evita ser só decoração |
| Pontos de perk | uma bolsa geral; pontos por perícia | **por perícia** (como no KCD): cada escalão alcançado numa perícia dá um ponto para os perks dela | o que se treina é o que se especializa |
| Forma da árvore | lista livre; árvore com ramos; pares exclusivos | **escalões com pares exclusivos** (à Bannerlord) e um perk de mestre no fim | escolhas com custo: ou um ou outro, nunca os dois; poucos perks, cada um a sério |
| Onde ficam os números | código; data pack | **tabela no core** (`PerkTree`) nesta fatia; data pack depois | primeiro fixar e testar as regras; abrir a dados quando estiverem estáveis |
| Efeitos | multiplicadores soltos em cada sistema; uma tabela de efeitos | **tabela de efeitos** (`Effect`) e uma só consulta, `Sheet.modifier(Effect)` | cada sistema pergunta «quanto vale este efeito para este jogador» e não conhece perks |
| Combate vanilla | mixins; eventos de dano; atributos | **modificadores de atributo** (dano, velocidade de ataque, vida, velocidade, montada) e o dano base das flechas | APIs vanilla, iguais nos dois loaders, desfazem-se sozinhos (transitórios) |
| Multijogador | ficha no cliente; ficha no servidor | **servidor** (por UUID); o cliente só mostra e pede | anti-batota: o servidor valida cada perk |
| O item | livro; tábua; placa | **placa de identidade de ferro** (`citymustgrow:identity_tag`) | pedido do utilizador; barato (fio + ferro), cabe no início do jogo |
| Figura 3D | fazer aqui; deixar lugar | **lugar marcado** no separador Personagem, com a cara 2D do jogador | outra frente (`feat/pessoas-em-3d`) faz o widget da figura |

## 2. As perícias

Sete perícias, nível 0 a 20. Cada uma sobe com uma ação real, lida onde ela acontece no servidor.

| Perícia | O que a faz subir (XP) | O que os perks dela mudam |
|---|---|---|
| **Combate** | dano corpo a corpo a monstros (1 por ponto de vida), +10 por cada morte | dano e velocidade de ataque, vida máxima |
| **Pontaria** | dano de flechas a monstros (1 por ponto de vida), +10 por morte | dano das flechas, velocidade a pé |
| **Equitação** | distância a cavalo (ou outra montada viva): 1 por 4 blocos | velocidade e salto da montada |
| **Liderança** | escolher o ramo de um soldado na mesa do estratega (+20); soldados que matam monstros perto do jogador (+8 cada, raio 32) | mais guardas na vila que o jogador comanda |
| **Comércio** | esmeraldas negociadas no mercado de uma vila (2 por esmeralda) | melhores preços no mercado |
| **Engenharia** | supervisionar obras: cada passo de um construtor a até 16 blocos do jogador (+1) | as obras supervisionadas andam mais depressa |
| **Lábia** | relação ganha com as pessoas (conversa, gestos, presentes): 4 por ponto; missão cumprida (+60) | mais relação por cada conversa, gesto e presente |

Só contam monstros (`Enemy`): bater em aldeões, animais ou jogadores não ensina nada (e o mod
já castiga quem fere a gente da vila).

## 3. Números

- **Curva de XP:** o nível `L` pede `50 × L × (L + 3)` XP acumulados: 200 (1), 500 (2), 900 (3),
  2000 (5), 6500 (10), 23000 (20). O máximo é 20.
- **Nível principal:** `1 + (soma dos níveis das perícias) / 4` (máximo 36).
- **Escalões de perks:** nível 2 da perícia (par), nível 5 (par), nível 10 com nível principal 6
  (perk de mestre). Cada escalão alcançado dá um ponto daquela perícia; um par só deixa escolher um.
- **Perks de aprendiz** (`+25% XP` da própria perícia) são a alternativa «investir em crescer» de
  vários pares.

## 4. Os perks

| Perícia | Nível 2 (um dos dois) | Nível 5 (um dos dois) | Nível 10 + nível principal 6 |
|---|---|---|---|
| Combate | Braço Forte: +10% dano corpo a corpo · Mão Ligeira: +10% velocidade de ataque | Pele Dura: +4 vida · Golpe Certeiro: +15% dano | Veterano: +10% dano, +2 vida |
| Pontaria | Olho de Falcão: +10% dano das flechas · Caçador: +25% XP de Pontaria | Tiro Fundo: +15% dano das flechas · Passo Leve: +5% velocidade a pé | Mestre Arqueiro: +20% dano das flechas |
| Equitação | Galope: +10% velocidade da montada · Saltador: +15% salto da montada | Cavaleiro: +10% velocidade · Escudeiro: +10% salto, +5% velocidade | Centauro: +15% velocidade da montada |
| Liderança | Capitão: +1 guarda · Instrutor: +25% XP de Liderança | Comandante: +1 guarda · Voz de Comando: +10% relação ganha | Senhor da Guerra: +2 guardas |
| Comércio | Regateiro: +1,5% no preço · Faro para Negócio: +25% XP de Comércio | Mercador: +1% · Freguês: +10% relação ganha | Mestre Mercador: +0,5% |
| Engenharia | Capataz: obras +25% · Aprendiz: +25% XP de Engenharia | Mestre de Obras: obras +25% · Mão de Pedreiro: obras +10%, +5% dano | Arquiteto: obras +50% |
| Lábia | Língua de Prata: +20% relação ganha · Bom Ouvinte: +25% XP de Lábia | Persuasivo: +20% relação · Conversador: +0,5% no preço | Orador: +30% relação ganha |

Como cada efeito entra no jogo:

- **Dano, velocidade de ataque, vida, velocidade a pé:** modificadores transitórios nos atributos do
  jogador (`attack_damage`, `attack_speed` em fração da base; `max_health` em pontos), revistos uma
  vez por segundo: tirar o perk ou desligar o sistema tira-os.
- **Montada:** os mesmos modificadores em `movement_speed` e `jump_strength` da montada enquanto o
  jogador a monta; saem quando desmonta.
- **Flechas:** uma flecha disparada pelo jogador nasce com o dano base aumentado (marcada, para
  nunca ser aumentada duas vezes).
- **Guardas (Liderança):** o jogador que usou por último a mesa do estratega de uma vila é o seu
  **comandante**; os perks dele somam guardas ao teto da vila (o do nível e o do máximo), mas nunca
  passam de metade da população (a regra das pessoas fica).
- **Preço (Comércio, Lábia):** pontos de bónus somados à reputação do comerciante com a vila,
  **dentro do teto do mercado** (3%, a regra anti-arbitragem do R4.9 continua): um jogador novo
  chega ao teto logo com os perks; quem já lá está por reputação não ganha mais. Subir o teto fica
  para outra fatia.
- **Obras (Engenharia):** cada passo de um construtor com um jogador a até 16 blocos soma a
  percentagem do melhor supervisor; cada 100% acumulados dão um passo extra. +100% = o dobro.
- **Relação (Lábia, Liderança, Comércio):** depois de uma conversa, gesto ou presente que subiu a
  relação, sobe ainda a percentagem do ganho (arredondada para cima).

## 5. Dados e persistência

- `core.progression` (puro, determinístico): `Skill`, `XpCurve`, `Practice` (ação → perícia e XP),
  `Effect`, `Perk`/`PerkTree` (a tabela do §4), `Sheet` (XP por perícia, perks, contagens;
  `practise`, `take`, `verdict`, `modifier`), `Pace` (o acumulador das obras).
- `common.sheet`: `SheetSavedData` (`citymustgrow_sheets`, com o overworld: por UUID a XP, os perks
  e as contagens; e o comandante de cada vila), `Sheets` (a fachada que os sistemas chamam),
  `SheetBody` (atributos e distância a cavalo, uma vez por segundo), `IdentityTagItem`.
- Configuração: sistema `progression` em `systems` da configuração do servidor. Desligado, ninguém
  ganha XP e todos os efeitos valem 0 (a ficha ainda se abre).

## 6. Multijogador

- Uma ficha por UUID, só no servidor. O cliente recebe-a (`PlayerSheetView`) ao usar a placa e
  depois de cada escolha; pede um perk com `SheetAct`, e o servidor diz que não se o perk não existir,
  já estiver escolhido, o par já tiver outro, faltar nível ou ponto.
- A supervisão das obras conta o melhor supervisor por perto (não soma jogadores); a vila tem um só
  comandante (o último a usar a mesa).

## 7. O ecrã

A placa abre o **cartão de identidade**, do kit, em separadores:

- **Personagem** (KCD): à esquerda o lugar da figura (por agora a cara 2D do jogador; a figura 3D
  entra com `feat/pessoas-em-3d`), o nome, o nível principal com a barra até ao próximo e os pontos
  de perk por gastar; à direita as sete perícias com nível, barra de progresso e XP.
- **Perks** (Bannerlord/Warband): as perícias à esquerda, com os pontos de cada; à direita os
  escalões da escolhida, cada perk um botão (escolhido, disponível, bloqueado, excluído pelo par);
  o escolhido mostra o que faz e o botão de escolher.
- **Missões**: o diário (o mesmo do J).
- **Estatísticas**: monstros mortos, blocos a cavalo, esmeraldas negociadas, passos supervisionados,
  relação ganha, missões cumpridas.

## 8. Fatias

1. **Esta:** núcleo, as sete perícias com XP de ações reais, os 35 perks com efeitos ligados, o
   item, o ecrã com os quatro separadores, a configuração.
2. Data pack para perícias, perks e números; mais perícias (Medicina, Furtividade, Sobrevivência).
3. Teto de preço que sobe com Comércio; Liderança que leva soldados consigo (um séquito, à
   Warband); títulos e fama das missões na ficha; a figura 3D.

## 9. Estado

**Fatia 1:** feita no ramo `feat/ficha-do-jogador`.
