# Direito de Reinar: o reino do jogador e quem governa uma vila

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **feito** (`feat/direito-de-reinar`, 2026-12-20, protocolo 38).

## 1. O pedido

Palavras do utilizador:

> «Right to rule> Permite o user criar o seu proprio reino onde ele cria aparece uma vila nova (A nova
> mecanica e que o user e o rei permanente daquela vila podendo gerir por completo) aparecem 10 colonos
> o user pode gerir o garrison da vila e deve governar bem para nao acontecer revoltas fomes ou outras
> mazelas, o iten deve ser bem caro»

E, sobre a Mão do Cartógrafo (outra fatia): «disponivel apenas se o player for o prefeito (por causa do
sistema de votacao) ou rei (Right to rule)». Esta fatia é dona da pergunta «quem governa esta vila?».

## 2. O que havia

- Vilas geradas nascem com o salão de nível 1, o sino, as camas e **10** pessoas
  (`FoundingHall.FOUNDERS`, `FoundingHallPiece`), e o stock de fundação do data pack
  (`founding/default.json`: madeira, pedra, pão, trigo, 40 esmeraldas). O salão é adotado pela vila
  (`GeneratedHall`).
- A guarnição sai da população (`LevelDefense`, `Offices`), com limite por nível e mesa
  (`GuardRecruitment.cap`) e um painel (`GarrisonPanel`).
- A fome já tem regra (`Feeding`: quem não come pode partir; `Life.hungerDays`), a tesouraria também
  (`Treasury`: 0,1 esmeralda por pessoa e por dia).
- A governação pelo jogador estava só desenhada ([villagers-oficios-e-governacao.md §7](villagers-oficios-e-governacao.md)):
  líder, cidadania, eleições — nada feito.

## 3. A carta: `citymustgrow:right_to_rule`

**Receita (muito cara, de propósito):**

```
E G E      E = bloco de esmeralda (×4 = 36 esmeraldas)
D W D      D = bloco de diamante  (×2 = 18 diamantes)
E B E      G = bloco de ouro (9 lingotes), W = livro e pena, B = sino
```

Nada de comprar numa capital nesta fatia (ver §9). Um único item, raro (`EPIC`), resistente ao fogo,
não empilha.

**Uso** (clicar com ele na mão, `RightToRuleItem.use` → `Governance.found` → `RoyalFounding`):

1. O sítio é 12 blocos à frente do jogador (para não o emparedar), no chão que o mapa de alturas dá.
2. Regra pura (`core.governance.Charter`): governação ligada; o jogador ainda não é rei de
   `realms_per_player` (1) vilas; nenhum centro de vila a menos de `founding_distance` (160 blocos,
   mais do que a terra máxima de uma vila, `Land.MAX_REACH` = 128). Fora isso: terra firme (nada de
   água) e uma dimensão onde o mod corre.
3. O salão de nível 1 da paisagem (o mesmo que uma vila gerada recebe, `FoundingHall.recipe`), com a
   porta virada para o jogador, posto no mundo pela própria peça de worldgen (`FoundingHallPiece`),
   depois de limpar erva e árvores do seu volume: sino, 4 camas e **10 colonos** (atores do povo) ao pé
   delas.
4. A vila é fundada no sino com 10 pessoas no censo, 4 camas, o stock de fundação, uma linha de
   crónica (`realm_founded`), e o salão é dela desde o início (`LevelGrowth.bornWith`, o mesmo caminho
   de uma vila gerada).
5. O jogador fica **rei para sempre** (`Reign.crowned`), guardado em `citymustgrow_realms.dat`
   (`RealmsSavedData`, com o overworld; não toca no snapshot da vila). A carta gasta-se.

Recusas dizem o porquê (`citymustgrow.governance.charter.*`) e a carta fica.

## 4. Quem governa uma vila: a porta `Governors`

`core.governance.Governors` é **a** pergunta, para qualquer funcionalidade:

```java
Ruler ruler(VillageId village);                 // KING / MAYOR / NONE, o jogador e desde quando
default boolean governs(UUID player, VillageId village);
```

- No mundo: `Governance.governors(level)` (implementação: `Realms`, lida do `RealmsSavedData`).
- **Rei**: o jogador da carta, para sempre (só uma revolta o tira).
- **Prefeito**: eleições ainda não existem. `Realms.electedMayor` devolve `Ruler.NONE` e
  `Realms.mayor(...)` devolve `false`, ambos marcados `// WAVE2-ELEICOES` — quando houver eleições,
  ligam-se ali e tudo o que pergunta à porta passa a aceitar o prefeito.
- **Para `feat/mao-do-cartografo`**: a verificação é só
  `Governance.governors(level).governs(player.getUUID(), village.id())`.

## 5. Governar bem: o contentamento e as mazelas

Um dia de uma vila real (`core.governance.Reigning.day`, puro e determinístico; o dia é o da própria
vila, `Village.day()`, com recuperação de até 30 dias se esteve descarregada):

1. **Paga dos soldados** (`wage_permille`, 0,2 esmeralda por soldado e por dia, frações levadas de dia
   para dia): primeiro do stock da vila, depois da bolsa do rei.
2. **Imposto** para a bolsa do rei, tirado das esmeraldas da vila:

   | Imposto | Esmeralda por pessoa/dia | Contentamento/dia |
   |---|---|---|
   | Nenhum | 0 | +1 |
   | Baixo | 0,05 | −1 |
   | Médio | 0,1 (tudo o que a vila ganha) | −2 |
   | Alto | 0,2 | −5 |

3. **Contentamento** (0–100, começa em 60) muda pela soma dos fatores, cada um de uma tabela
   (`Factor`):

   | Fator | Regra |
   |---|---|
   | Comida (primeira linha que se cumpre) | com fome hoje −6; menos de 1 dia de comida −4; menos de 3 −2; menos de 7 +1; senão +2. Com racionamento, nunca abaixo de −2 |
   | Segurança (soma das linhas) | mortos recentes −3; edifícios danificados −1; paz (nem uns nem outros) +1; nenhum soldado −2 |
   | Impostos | tabela acima |
   | Paga | soldados sem paga hoje −3 |
   | Decreto | o do decreto em vigor |

4. **Estado** pelo contentamento: contente ≥ 60, calma ≥ 40, a murmurar ≥ 25, em motim ≥ 10, revolta < 10.
5. **Mazelas**, por esta ordem, cada uma com a sua regra:
   - **Queixas**: ao cair para «a murmurar», uma linha na crónica.
   - **Fome**: ao fim de `famine_after_days` (3) dias seguidos com fome, morre 1 por dia (nenhum sob
     racionamento) e, abaixo de 25, parte mais 1. O corpo do morto cai no mundo.
   - **Motim**: em motim (ou pior), sem lei marcial, com 35 % por dia e nunca dois dias seguidos
     (`riot_cooldown_days` 2): a turba leva 20 % das esmeraldas e do bem mais abundante.
   - **Deserção**: `desert_after_days` (3) dias seguidos sem paga e um soldado deserta (é dispensado).
   - **Revolta**: `revolt_days` (3) dias seguidos abaixo de 10. Com lei marcial e pelo menos 2 soldados
     é esmagada (cai 1, o contentamento volta a 20); senão **a vila expulsa o rei**: o reino acaba e a
     vila governa-se de novo.

**Equilíbrio (regras do projeto):** os primeiros `grace_days` (5) dias do reino são poupados — o
contentamento não desce abaixo de 40 e nenhuma mazela acontece. Nenhuma mazela dispara sempre: o
motim tem probabilidade e intervalo, a fome precisa de dias seguidos, a revolta de dias seguidos no
fundo. Só as vilas reais são afetadas: as outras vilas não mudam. Uma vila bem alimentada, em paz,
com soldados pagos e imposto médio fica estável (+2 +1 −2 = +1); imposto alto sem mais nada desce
2 a 3 por dia.

## 6. Configuração

Secção `governance` em `serverconfig/citymustgrow.json` (lida a cada uso, um reload aplica-se sem
reiniciar) e o sistema `governance` em `systems`:

```json
"governance": { "enabled": true, "grace_days": 5, "founding_distance": 160, "realms_per_player": 1,
  "start_contentment": 60, "famine_after_days": 3, "riot_permille": 350, "riot_cooldown_days": 2,
  "riot_loss_percent": 20, "revolt_days": 3, "desert_after_days": 3, "wage_permille": 200 }
```

Desligado: nenhuma carta é honrada e nenhuma vila real vive os seus dias (o estado guardado fica).

## 7. Governar: o ecrã do rei

**Agachar + usar a placa de identidade** dentro da terra de uma vila de que se é rei (até 128 blocos
do centro) abre **Governar** (`GovernScreen`, kit de UI; `GovernPanel` S2C, `GovernAct` C2S):

- à esquerda: contentamento e estado (barra), rei e dia do reinado, «primeiros dias: poupados»,
  quanto muda por dia e porquê (os cinco fatores), pessoas/comida/esmeraldas, a **bolsa** com
  **Cobrar** (as esmeraldas vão para o inventário) e o que o reinado trouxe (linhas `realm_*` da
  crónica);
- à direita: **Imposto** (Nada/Baixo/Médio/Alto), **Guarnição** (soldados de quantos pode ter;
  **Alistar** agora — dentro do limite da vila, pago do stock ao preço de sempre —, **Dispensar** agora,
  **Guardas…** abre o painel de guarnição já existente) e **Decretos**:
  - **Banquete** (1 dia, +12/dia): come um dia de comida; precisa de dois em stock.
  - **Racionar** (5 dias, −2/dia): a fome pesa no máximo −2 e não mata.
  - **Lei marcial** (3 dias, −4/dia): sem motins; com 2 soldados esmaga uma revolta. Precisa de um soldado.
  Um decreto de cada vez.

Ao alistar ou dispensar, o rei fixa o tamanho da guarnição: a vila deixa de alistar por si acima do
que ele deixou (`LevelDefense.keptBy`, `Reign.garrison`). A dispensa por falta de gente continua.

Mensagens ao rei (se estiver ligado) quando há queixas, fome, motim, deserção ou revolta. A crónica em
prosa conta a fundação, as queixas, a fome, o motim e as revoltas (`Beats`, 2 redações cada, nas duas
línguas).

Ecrãs (cliente real, 854×480, escala 2): `img/direito-de-reinar-fundacao.png`,
`img/direito-de-reinar-salao.png`, `img/direito-de-reinar-governar.png`,
`img/direito-de-reinar-governar-pt.png`.

## 8. Depuração

`/citymustgrow debug realm show|found|contentment <n>|day`: o reino onde se está; fundar à frente como a
carta (sem gastar nada); pôr o contentamento à mão; viver já mais um dia.

## 9. Decisões

| Pergunta | Decisão | Porquê |
|---|---|---|
| Comprar a carta numa capital? | **Não nesta fatia**: só receita | Uma receita de blocos de esmeralda e diamante já é cara; o comércio de luxo é de `feat/comercios` |
| Onde guardar o reino? | `RealmsSavedData` próprio | Não tocar no snapshot da vila (limite de campos) nem nos codecs partilhados |
| Mazelas dentro do `VillageSimulator`? | **Não**: um passo próprio depois do dia da vila | Só as vilas reais mudam; nada se altera para as outras nem para a propriedade «um salto = muitos passos» |
| A revolta luta com rebeldes no mundo? | **Não nesta fatia**: a vila sai do reino (ou é esmagada sob lei marcial) | Rebeldes como fora-da-lei (`Foes`) ficam para depois; a regra já decide quem vence |
| Abrir Governar onde? | Placa de identidade, agachado, na terra da vila | Sem tocar no livro da vila (payload partilhado); a placa já é «a ficha do jogador» |
| A carta empilha / reutiliza-se? | Gasta-se ao fundar | Um reino por carta; o rei governa pela placa |
| Prefeito | Marcado `// WAVE2-ELEICOES` | Eleições são roadmap (§7 fatia 5 do documento de governação) |

## 10. Limites conhecidos e próximas fatias

- A morte por fome de alguém cujo corpo não está carregado fica só no censo; se esse corpo aparecer
  mais tarde com o nome, o censo pode reconhecê-lo como «de volta» (regra do zombie curado).
- Rebeldes no mundo, uma luta pela vila; reconquistar uma vila perdida.
- Comprar a carta numa capital por centenas de esmeraldas; um título de nobreza para quem governa.
- Prioridades da vila (obras, trabalhos) dadas pelo rei; justiça (julgar crimes) como fator.
- Eleições e prefeitos (`WAVE2-ELEICOES`).
