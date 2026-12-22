# Armas medievais, as duas mãos e a proficiência com armas

> Pedido (2026-12-20): «Novos tipos de armas medievais e mecânicas de mão, equipar espada na segunda
> mão permite usar: armas curtas, longas, escudos, longa distância, etc. Deve ser adicionado no cartão
> de identificação uma aba nova e mecânicas para proficiência com armas, dando status e efeitos para o
> uso de armas.»
>
> Referências: as proficiências do Mount & Blade: Warband (uma mão, duas mãos, haste, arco, besta,
> arremesso, que sobem com o uso e mudam a velocidade e o dano), as armas do Kingdom Come: Deliverance
> (espada curta, espada longa, maça, machado, lança, arco longo) e os escudos do Bannerlord (rodela
> rápida, pavês lento que cobre tudo).

Estado: **fatia 1 feita** no ramo `feat/armas-e-maos` (por cima de `feat/tavernas-e-mercenarios`, PR
#187). Ver §9.

## 1. Decisões

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| Como se fazem as armas | itens com classes Java próprias; itens vanilla com componentes | **componentes vanilla do 1.21.11** (`weapon`, `attack_range`, `swing_animation`, `piercing_weapon`, `blocks_attacks`, `attribute_modifiers`, `tool`), um `Item` simples por arma, só o arco longo tem classe própria | o 1.21.11 já traz alcance por item (`minecraft:attack_range`, que as lanças vanilla usam), estocada (`swing_animation: stab`) e bloqueio por componente (`blocks_attacks`): tudo o que é preciso para adagas, piques e escudos sem mixins, igual nos dois loaders, e com sincronização vanilla para o cliente |
| Onde ficam os números | código espalhado; uma tabela | **uma tabela no core** (`core.arms.Armoury`): classe, proficiência, pega, dano, velocidade, alcance, quanto desarma um escudo, escudo (atraso, ângulo, parte bloqueada) | como a `PerkTree`: primeiro fixar e testar; o adaptador lê a tabela e monta os componentes |
| Que arma é de que proficiência | lista no código; etiquetas (tags) | **etiquetas de item** `citymustgrow:weapons/<proficiência>` e `citymustgrow:weapons/both_hands` (as que pedem as duas mãos) | aberto a dados: um data pack mete as armas de outro mod nas proficiências. As vanilla já lá estão (espadas e machados: uma mão; lanças e tridente: haste; escudo; arco; besta). Um teste confere as etiquetas com a tabela |
| Material | ferro e aço; só ferro | **ferro** nesta fatia (`ToolMaterial.IRON`: durabilidade, reparação e encantamentos do ferro) | o aço pede um lingote e uma forja novos: fatia 2 |
| Segunda mão | só escudo (vanilla); arma na segunda mão | **uma arma de uma mão na segunda mão dá um golpe da segunda mão** | o pedido: «equipar espada na segunda mão». Sem mixins: depois de um golpe da mão principal que acerta, a segunda mão golpeia o mesmo alvo 4 ticks depois (animação da mão esquerda, desgaste da arma), com uma parte do dano dela que sobe com a proficiência de uma mão; no máximo um golpe por cada intervalo de ataque da arma da segunda mão |
| Armas de duas mãos | proibir a segunda mão; castigo | **castigo** (−30% velocidade, −20% dano) e **o escudo não bloqueia** enquanto houver algo na segunda mão | mexer no inventário do jogador (largar a tocha) é intrusivo; o castigo diz o mesmo sem roubar nada. O escudo pára de bloquear no servidor (que é quem decide o dano) |
| Escudos | o escudo vanilla; escudos próprios | **quatro escudos próprios** pelo componente `blocks_attacks` (rodela, heráldico, amendoado, pavês), com o vanilla a contar como escudo | cada um com o seu compromisso: a rodela sobe depressa e deixa passar parte; o pavês cobre tudo mas é lento e pesa |
| Longa distância | só o arco vanilla; arco longo e dardos | **arco longo** (mais força, carrega mais devagar) e **dardo** de arremesso (vanilla: tridente) | a besta vanilla já é a besta; o dardo dá à proficiência de arremesso uma arma barata |
| Proficiências | uma perícia «Combate» só; proficiências por tipo | **sete proficiências** (uma mão, duas mãos, haste, escudo, arco, besta, arremesso), nível 0 a 20, a mesma curva de XP das perícias | à Warband; o jogador fica bom com a arma que usa |
| Como sobem | pontos; uso | **uso**, como as perícias da ficha: dano a monstros com a arma da classe (1 por ponto de vida), +10 por morte; o escudo pelo dano bloqueado | o mesmo princípio da ficha (KCD) |
| O que dão | perks; efeitos diretos | **efeitos diretos por nível**, escritos numa tabela (`Drill`), como modificadores transitórios dos atributos **só enquanto se empunha** uma arma da classe | sem menus; o efeito vê-se na aba nova em palavras. Transitórios: tirar a arma da mão tira o efeito |
| Novato com armas pesadas | igual; castigo ao início | **castigo ao início** (duas mãos e haste: −10% velocidade de ataque no nível 0, positivo a partir do 11) | dá peso ao treino: uma espada longa nas mãos de quem nunca pegou numa é lenta |
| Onde se guarda | dentro da `Sheet`; à parte | **à parte** (`ArmsSavedData`, `citymustgrow_arms`, por UUID) | não mexe no codec da ficha (outras frentes mexem nela); um mundo antigo começa as proficiências a zero |
| Ecrã | ecrã novo; aba na ficha | **aba «Armas» no cartão de identidade**: as sete proficiências com nível, barra e XP, o que está nas mãos agora e os efeitos de cada uma em palavras | o pedido |
| Rede | campo novo na `PlayerSheetView`; mensagem própria | **mensagem própria** `ArmsView` (servidor → cliente), enviada antes da ficha | não muda a mensagem da ficha (outras frentes mexem nela); protocolo 33 |
| Tropas | não; algumas | **fatia 2** | o codec das personas lê o equipamento pelo registo de itens (`BuiltInRegistries.ITEM.byNameCodec()`), validado em testes JUnit sem o mod carregado, e a IA do arqueiro pergunta por `Items.BOW`: pôr piques e arcos longos nas tropas pede mexer nos dois, fora do âmbito desta fatia. O alcance do pique já tem `mob_factor` (0,75) para quando for |
| Interruptor | não; sim | sistema `arms` em `systems` (desligado: ninguém aprende, nenhum efeito, nenhum golpe da segunda mão; as armas continuam a ser armas vanilla) | regra do projeto |

## 2. As armas (ferro)

Dano e velocidade como o jogo os mostra (dano total, ataques por segundo). A espada de armas é a
espada de ferro vanilla, para servir de régua.

| Arma | Id | Proficiência | Pega | Dano | Vel. | Alcance | Notas |
|---|---|---|---|---|---|---|---|
| Adaga | `dagger` | uma mão | uma mão | 4 | 2,0 | 2,5 | estocada; a mais rápida |
| Espada curta | `short_sword` | uma mão | uma mão | 5 | 1,8 | 3 | |
| Espada de armas | `arming_sword` | uma mão | uma mão | 6 | 1,6 | 3 | a régua |
| Maça de flanges | `flanged_mace` | uma mão | uma mão | 7 | 1,1 | 3 | desarma o escudo 1,5 s |
| Espada longa | `longsword` | duas mãos | duas mãos | 8 | 1,3 | 3,5 | |
| Martelo de guerra | `war_hammer` | duas mãos | duas mãos | 10 | 0,9 | 3 | desarma o escudo 5 s (como o machado) |
| Alabarda | `halberd` | haste | duas mãos | 9 | 1,0 | 4 (mín. 1) | desarma o escudo 3 s |
| Pique | `pike` | haste | duas mãos | 7 | 0,9 | 5 (mín. 2) | estocada; de perto não acerta |
| Rodela | `round_shield` | escudo | escudo | — | — | — | sobe em 0,1 s, cobre 70°, para 80% |
| Escudo heráldico | `heater_shield` | escudo | escudo | — | — | — | sobe em 0,25 s, cobre 90°, para tudo (o vanilla) |
| Escudo amendoado | `kite_shield` | escudo | escudo | — | — | — | sobe em 0,3 s, cobre 100°, para tudo, +1 armadura |
| Pavês | `tower_shield` | escudo | escudo | — | — | — | sobe em 0,4 s, cobre 135°, para tudo, +2 armadura, −10% velocidade |
| Arco longo | `longbow` | arco | longa distância | — | — | — | carrega em 1,5 s (o arco em 1 s), a flecha sai 20% mais depressa |
| Dardo | `javelin` | arremesso | longa distância | 6 | — | — | arremessa-se como o tridente; apanha-se de volta; junta 4 |

Receitas (mesa de trabalho): adaga (1 ferro + 1 pau), espada curta e de armas (como a espada, com 1 e 2
ferros), espada longa (2 ferros em coluna, cruzeta de 2 ferros, pau), maça (3 ferros numa cabeça
sobre um pau), martelo (5 ferros em T sobre 2 paus), alabarda e pique (cabeça de ferro sobre 3
paus), escudos (tábuas e ferro em quantidades que crescem do pequeno para o grande), arco longo (3 paus
e 3 fios, mais comprido que o arco), dardos (1 ferro sobre 2 paus dá 4). Os desenhos estão em
`data/citymustgrow/recipe/*.json`.

As texturas são pixel art 16×16 feitas por um script (`tools/weapon-art/weapons.py`, só biblioteca
padrão): lâmina de ferro com fio claro, punho de couro, pomo de latão. Os escudos deixaram de ser um
ícone achatado: ver §10.

## 3. As duas mãos

`core.arms.Hands` decide, a partir do que está em cada mão (`Hold`: proficiência e pega), a **postura**
(`Stance`):

| Mão principal | Segunda mão | Resultado |
|---|---|---|
| uma mão (corpo a corpo) | arma de uma mão | **golpe da segunda mão**; treinam-se uma mão (as duas) |
| uma mão | escudo | o escudo bloqueia como no vanilla; treinam-se uma mão e escudo |
| duas mãos ou haste de duas mãos | vazia | sem castigo |
| duas mãos ou haste de duas mãos | qualquer coisa | **embaraçado**: −30% velocidade, −20% dano, o escudo não bloqueia |
| arco, besta, dardo | qualquer | o vanilla (o arco com escudo continua possível) |
| nada / ferramenta | escudo | o escudo bloqueia; treina-se escudo |

O golpe da segunda mão: `dano = dano da arma da segunda mão × parte`, com a parte a subir de 40% (nível
0 de uma mão) a 70% (nível 20). O alvo tem de estar vivo e a menos de 4 blocos. Conta como golpe
corpo a corpo do jogador (ensina Combate e uma mão; um golpe da segunda mão nunca chama outro).

## 4. Proficiências: o que dão por nível

Cada valor é `no nível 0 + por nível × nível`, em décimas, arredondado para baixo
(`core.arms.Drill`). Só valem **enquanto se empunha** uma arma da classe (escudo na segunda mão; as
outras na principal; uma mão também na segunda).

| Proficiência | Efeito | Nível 0 | Nível 10 | Nível 20 |
|---|---|---|---|---|
| Uma mão | velocidade de ataque | 0% | +5% | +10% |
| | dano corpo a corpo | 0% | +5% | +10% |
| | parte do golpe da segunda mão | 40% | 55% | 70% |
| Duas mãos | velocidade de ataque | −10% | 0% | +10% |
| | dano corpo a corpo | 0% | +7% | +15% |
| Haste | velocidade de ataque | −10% | 0% | +10% |
| | dano corpo a corpo | 0% | +5% | +10% |
| | resistência a recuo | 0% | +10% | +20% |
| Escudo | armadura | 0 | +1 | +3 |
| | resistência a recuo | 0% | +15% | +30% |
| Arco | velocidade da flecha (e o dano) | 0% | +7% | +15% |
| Besta | velocidade do virote | 0% | +5% | +10% |
| Arremesso | velocidade do arremesso | 0% | +10% | +20% |

Como entram no jogo:

- **Atributos** (`attack_speed`, `attack_damage` em fração do total; `armor` em pontos;
  `knockback_resistance` em fração), modificadores transitórios `citymustgrow:arms/<efeito>`, revistos
  a cada segundo e logo que a ficha muda; os castigos de embaraço somam-se aos mesmos.
- **Projéteis:** a flecha, o virote ou o dardo nasce mais depressa pela proficiência da arma de onde saiu
  (`AbstractArrow#getWeaponItem`), marcada para nunca ser aumentada duas vezes (como o perk de
  Pontaria da ficha, que se soma).

XP: dano corpo a corpo a monstros (1 por ponto de vida) na proficiência da arma da mão principal (no
golpe da segunda mão, uma mão); flechas e virotes no arco ou na besta de onde saíram; dardos e
tridentes no arremesso; o escudo, 1 por ponto de dano bloqueado; +10 por cada morte. Só monstros
(`Enemy`), como na ficha.

## 5. Dados e persistência

- `core.arms` (puro, determinístico): `Proficiency`, `Grip`, `Hold`, `Stance`/`Hands`, `ArmsEffect`,
  `Drill` (a tabela do §4), `Weapon`/`Armoury` (a tabela do §2), `Arms` (XP por proficiência;
  `practise`, `level`, `effects`), `OffHand` (o intervalo do golpe da segunda mão).
- `common.arms`: `ArmsSavedData` (com o overworld, por UUID), `Armouries` (a fachada), `WeaponItems`
  (monta os itens da tabela, para os dois loaders), `LongbowItem`, `JavelinItem` + `ThrownJavelin`,
  `ArmsBody` (os efeitos no corpo, o golpe da segunda mão, o escudo bloqueado), `ArmsViews`.
- Etiquetas: `data/citymustgrow/tags/item/weapons/*.json`; as armas também entram nas etiquetas de
  encantamento vanilla (`enchantable/melee_weapon`, `durability`, `bow`).
- O XP do escudo lê a estatística vanilla `damage_blocked_by_shield` (em décimas) uma vez por segundo:
  o mesmo nos dois loaders, sem eventos próprios de bloqueio.
- Configuração: sistema `arms` em `systems`.

## 6. Multijogador

Proficiências por UUID, só no servidor. O cliente recebe `ArmsView` quando abre a placa (e depois de
cada escolha de perk, com a ficha). Os golpes da segunda mão e o bloqueio são decididos no servidor.

## 7. O ecrã

Aba **Armas** no cartão de identidade, depois de Personagem e Perks: à esquerda as sete proficiências
(nome, nível, barra), escolhidas como as perícias dos perks, e por baixo o que está em cada mão e a
postura («as duas mãos golpeiam», «embaraçado», «o escudo bloqueia»); à direita a escolhida, com o
que dá agora e no próximo nível, em palavras.

![Aba Armas: duas espadas, a segunda mão golpeia](img/armas-aba-duas-maos.png)
![Aba Armas: espada longa com escudo, embaraçado](img/armas-aba-embaracado.png)
![Aba Armas: espada e escudo amendoado, o escudo bloqueia](img/armas-aba-espada-e-escudo.png)

As armas no mundo (suportes de armadura de lado; o jogador em terceira pessoa a bloquear com o pavês,
que mostra a armadura +2 na barra; duas espadas na primeira pessoa):

![Pique, alabarda, espada longa, martelo, maça e escudo amendoado](img/armas-longas-de-lado.png)
![Adaga e rodela, espada curta e escudo heráldico, espada e adaga, arco longo, dardo e pavês](img/armas-curtas-e-escudos-de-lado.png)
![Terceira pessoa: espada e pavês levantado](img/armas-terceira-pessoa-paves.png)
![Primeira pessoa: espada de armas e adaga](img/armas-primeira-pessoa-duas-espadas.png)
![Primeira pessoa: escudo heráldico levantado (ainda baixo no ecrã)](img/armas-primeira-pessoa-escudo.png)

## 8. Fatias

1. **Esta:** tabela de armas e 14 itens, etiquetas, receitas, texturas, as duas mãos, golpe da
   segunda mão, as sete proficiências com XP e efeitos, a aba.
2. Tropas com as armas novas (piqueiros com pique, homens de armas com espada e escudo heráldico,
   arqueiros de arco longo): equipamento das personas tolerante a itens do mod nos testes, IA de arco
   que aceite qualquer `BowItem`. Aço (lingote, forja) e armas de aço; escudos com cores de cultura;
   dardo para as tropas escaramuçadoras; perks de armas (pares à Bannerlord) por cima das proficiências.
3. Golpes dirigidos (cima/lado/estocada à Bannerlord), aparar com a arma, armas montadas (lança de
   cavaleiro com o `kinetic_weapon`).

## 9. Estado

**Fatia 1:** feita no ramo `feat/armas-e-maos`: 14 armas, etiquetas, receitas, pixel art, as duas
mãos, sete proficiências, aba «Armas», interruptor `arms`. Verificado com testes unitários (core,
protocolo, common, cliente), 7 GameTests nos dois loaders, o teste de cliente com capturas e mutantes
(12 no core, 6 nos adaptadores). As tropas ficam para a fatia 2 (§1).

## 10. Escudos de verdade (2026-12-21)

Feedback do jogador: «os nossos escudos são literalmente um papel e não se equipa». Eram um ícone
16×16 achatado (`item/generated`) rodado para o lado do braço. A razão dada na altura, que um escudo
de mod não pode ser 3D porque o desenhador especial do vanilla só conhece a textura dele, estava
errada: o desenhador especial não é preciso para nada.

| Questão | Decisão | Porquê |
|---|---|---|
| Como é o modelo | **caixas** (`elements`), uma por cada série de linhas da mesma largura, mais a pega do vanilla | um modelo de caixas não precisa de código de cliente e deixa mudar o formato, que é a regra de arte: «para os escudos pode modificar o formato» |
| Onde fica na mão | pai `minecraft:item/shield` (e `item/shield_blocking` levantado), com as caixas **no espaço do escudo vanilla** | o `ShieldModel` do vanilla é desenhado com `scale(1, -1, -1)`: a chapa fica centrada na origem do modelo, a face de fora em z=2, a pega atrás. Com as caixas nesse espaço, os `display` do vanilla servem tal e qual, em cada mão, no inventário e no chão |
| Textura | os **píxeis do vanilla** (`entity/shield_base_nopattern`): as tábuas repetidas, o aro com as cores do aro vanilla ao longo do novo contorno, os rebites, a pega | nada desenhado de raiz; um teste garante que a textura só tem cores que existem na do vanilla |
| Classe do item | `ShieldItem` do vanilla | a primeira pessoa só levanta como escudo um `ShieldItem`; qualquer outro item que bloqueie leva a rotação antiga de «bloquear com a espada», que tira o escudo do ecrã |
| Primeira pessoa em repouso | o bordo de cima fica onde fica o do vanilla | uma rodela (14 de alto) sumia por baixo do ecrã com a posição pensada para uma chapa de 22 |
| Cores | madeira e ferro, como o vanilla | a cor passa a ser a do brasão, quando o brasão for uma camada do modelo |

Os quatro: rodela (disco de 14 com umbo saliente), amendoado (12×24, topo arredondado, uma só
ponta), heráldico (12×18, topo direito, ponta de ferro de engomar), pavês (14×24, a chapa vanilla
maior, cantos cortados).

Ferramenta: `python -m itemsmith shields [--sheet folha.png]` escreve textura, dois modelos e o
`items/*.json` de cada escudo. `python -m itemsmith model NOME saida.png [--off NOME]` mostra
**qualquer modelo do jogo** (nosso ou vanilla) na mão do boneco, pela mesma cadeia de transformações
do `ItemInHandLayer` e pelo `display` do próprio modelo. A folha abaixo saiu daí antes de abrir o
jogo, e o jogo confirmou-a:

![Os quatro escudos no boneco, com a espada de ferro vanilla](img/escudos-no-boneco.png)
![No jogo: o escudo vanilla e os nossos quatro, em suportes de armadura](img/escudos-nos-suportes.png)
![Terceira pessoa: em repouso e levantados (vanilla, rodela, amendoado, heráldico, pavês)](img/escudos-terceira-pessoa.png)
![Primeira pessoa: vanilla, rodela, amendoado, heráldico, pavês e o pavês levantado](img/escudos-primeira-pessoa.png)

Em repouso o escudo fica deitado ao longo do corpo, com o lado comprido da frente para trás: é assim
que o vanilla segura o dele. Levantado, fica de pé, com a ponta para baixo.

Por fazer: o brasão (`ShieldCrests` escreve o componente `banner_patterns`, mas a chapa de caixas ainda
não o desenha; falta uma camada do modelo com os padrões do vanilla recortados ao contorno).
