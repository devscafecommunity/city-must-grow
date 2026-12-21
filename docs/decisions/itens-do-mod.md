# Itens do mod: ver antes de abrir o jogo

> Pedido: "quero que crie um sistema que nos deixe renderizar duas coisas: como o item fica no
> inventário, e como fica equipado no modelo da personagem; além de como fica em 3D." Esta decisão
> trata do **pipeline de itens** (`tools/itemsmith`) e de um item de demonstração que o percorre de
> ponta a ponta: a Veste de Peregrino.

Estado: implementado (pipeline + um conjunto demo, registado em ambos os loaders). Branch
`feat/sistema-de-itens`, em cima da pilha `feat/arvores-de-tropas`.

## 1. As três vistas

Um item tem três aparências diferentes a desenhar, e nenhuma delas é um modelo 3D à mão:

1. **Ícone no inventário**: um PNG 16x16 achatado, exatamente como já fazíamos para o mapa do reino
   (`client-common/tools/item_icons.py`).
2. **Equipado no modelo**: a textura que o modelo do jogador usa quando a peça está equipada — esta
   é nova desde o 1.21.2 (ver §3).
3. **Pré-visualização a 3D sem abrir o jogo**: o jogo já faz, sozinho, uma coisa parecida com 3D a
   partir do ícone achatado (ver a nota crítica a seguir); o que faltava era uma forma de **ver** esse
   resultado sem lançar o cliente, como o `skinsmith` já faz para skins e o `minetest/tools` para
   casas.

**Nota crítica, para não se perder**: o modelo `minecraft:item/generated` (o parent que o ícone usa)
já extrude sozinho cada coluna de pixels opacos do ícone achatado numa fatia fina — é o aspeto
"papercraft" clássico de um item na mão ou no chão. **Não é preciso desenhar um modelo 3D à parte.**
O que esta funcionalidade constrói é um visualizador dessa extrusão, para a equipa poder julgar o
resultado sem abrir o jogo (`itemsmith render3d`), não um gerador de modelos novos.

## 1.1 A quarta vista: no personagem

Depois de entregue, o pedido voltou com mais força: "quero a imagem 3d renderizada no personagem" —
não bastava ver o ícone extrudido sozinho nem a folha de armadura em bruto; é preciso ver o item
**sobre um corpo**. `itemsmith/character.py` acrescenta isso: um boneco liso (cabeça, tronco, dois
braços, duas pernas, espelhados — as mesmas medidas de `layout.PARTS`, só com o lado em falta
espelhado em x) que:

- **veste um conjunto** (um nome de `itemsmith.sets.SETS`, como `pilgrim`): da cabeça aos pés, com a
  textura de armadura mapeada para a parte certa do corpo pelos retângulos já em `layout.faces`; onde
  o conjunto não cobre (um pixel transparente na folha), mostra pele nua, não um buraco;
- **segura um item que não é um conjunto** (qualquer outro nome de `itemsmith.icon.ICONS`, como o
  `shield` do catálogo, §4.1): o resto do corpo fica nu, e o ícone é extrudido e deslocado para junto
  da mão direita, com os mesmos cubos finos do `render3d`, só que postos no mesmo espaço 3D do boneco
  e ordenados com ele (a frente/trás correta ao rodar, não um recorte colado por cima).

Comando: `python -m itemsmith character NOME SAIDA.png [--yaw ...] [--scale 7]`. Revisto com
`vision_analyze`: a Veste de Peregrino lê-se como roupa posta, proporções corretas; o escudo aparece
junto à mão, a um tamanho plausível, sem flutuar longe do corpo.

## 2. `tools/itemsmith`

Ferramenta à parte (Python + Pillow), irmã do `tools/skinsmith`, sem depender dele (os dois têm em
vista repositórios próprios mais tarde, por isso duplicam a pouca lógica partilhada em vez de se
apontarem um ao outro — por exemplo, cada um tem a sua própria extrusão/rotação a 3D).

| Ficheiro | O que faz |
|---|---|
| `layout.py` | onde fica cada parte do modelo de armadura (cabeça, tronco, braço, perna) na folha 64x32 |
| `sheet.py` | pintar uma parte face a face e medir a sua cobertura (cópia pequena do `sheet.py` do skinsmith) |
| `icon.py` | o catálogo de ícones 16x16 (hoje, as quatro peças da Veste de Peregrino) |
| `armor.py` | a textura 64x32 de um conjunto: cor base por parte, relevo simples, faixa de acabamento |
| `sets.py` | o catálogo de conjuntos (cores, peças) |
| `render3d.py` | a extrusão por pixel com rotação e ordem do pintor — a pré-visualização a 3D |
| `cli.py` | os comandos |

Comandos (correr de `tools/itemsmith`, com Pillow num venv):

    python -m itemsmith icon NOME OUT_DIR [--preview folha.png]
    python -m itemsmith armor CONJUNTO OUT_DIR [--preview folha.png]
    python -m itemsmith set CONJUNTO OUT_DIR [--preview folha.png]
    python -m itemsmith render ENTRADA.png SAIDA.png [--yaw 30 150 -60] [--scale 10]

O `--preview` de `set` é a folha de revisão, a mesma ideia do `--preview` do skinsmith e das folhas
de casas do `minetest/tools`: cada peça (ícone + extrusão 3D) lado a lado, e a textura de armadura
completa por baixo. Foi gerada, olhada (`vision_analyze`, à mão de quem lê este documento) e só
depois os PNGs finais foram copiados para `client-common/.../textures/...` — este olhar antes de
dar os PNGs como prontos é o ponto do exercício, não um passo opcional.

## 3. O sistema de equipamento do 1.21.2+ (e o que substituiu)

Confirmado por `javap` contra o jarro mapeado do 1.21.11: `ArmorMaterial` já **não é uma entrada de
registo**, é um `record` simples (`durability`, `defense` por `ArmorType`, `enchantmentValue`,
`equipSound`, `toughness`, `knockbackResistance`, `repairIngredient`, `assetId`). O `assetId` aponta
para um **equipment asset**, um ficheiro de dados puro:

    assets/<ns>/equipment/<nome>.json:
    {"layers": {"humanoid": [{"texture": "<ns>:<nome>"}], "humanoid_leggings": [{"texture": "<ns>:<nome>"}]}}

As texturas resolvem para `assets/<ns>/textures/entity/equipment/{humanoid,humanoid_leggings}/<nome>.png`,
**64x32** (confirmado contra o jarro vanilla). A camada `humanoid` cobre capacete, peitoral e botas; a
`humanoid_leggings` é a única usada para as calças (o jogo troca para ela só nessa peça). A Veste de
Peregrino aponta as duas camadas para a mesma textura — a opção mais simples das duas que o esquema
permite (a outra seria gerar duas texturas distintas); ver `itemsmith/armor.py`.

**Isto substituiu por completo a convenção antiga (pré-1.21.2) de `layer_1`/`layer_2` dentro da
textura do próprio item** (`assets/<ns>/textures/models/armor/<nome>_layer_1.png`, lida pelo nome do
material do `Item`). Um leitor mais antigo do código, ou uma IA com conhecimento anterior ao 1.21.2,
vai propor essa convenção — está errada para o 1.21.11 e não compila contra o jarro atual
(`ArmorMaterial` nem sequer tem campo para um nome de textura; tem um `ResourceKey` para o asset).

O ícone do inventário continua exatamente como já era (`items/<id>.json` + `models/item/<id>.json`
+ textura 16x16 achatada): o `minecraft:item/generated` nunca mudou.

## 4. O conjunto de demonstração: Veste de Peregrino

Quatro peças cosméticas, leves (grau do couro), ligadas ao item já existente do mapa do reino pelo
tema (viajar com o mapa do reino às costas):

| Peça | Id | Slot | `ArmorType` |
|---|---|---|---|
| Capuz de Peregrino | `citymustgrow:pilgrim_hood` | cabeça | `HELMET` |
| Capa de Peregrino | `citymustgrow:pilgrim_cloak` | peito | `CHESTPLATE` |
| Calções de Peregrino | `citymustgrow:pilgrim_leggings` | pernas | `LEGGINGS` |
| Botas de Peregrino | `citymustgrow:pilgrim_boots` | pés | `BOOTS` |

- Um só `ArmorMaterial` (`Wearables.PILGRIM_MATERIAL`, `common/item/Wearables.java`): durabilidade e
  encantabilidade do couro, sem `toughness` nem resistência a recuo, reparado com `#minecraft:wool`
  (não há uma tag "lã de peregrino"; a lã vanilla serve), som de equipar o do couro, e o seu próprio
  `assetId` — nunca um dos ids vanilla (`EquipmentAssets.LEATHER` etc.), que mostraria a textura de
  couro do próprio jogo em vez da nossa. **Cuidado**: `EquipmentAssets.createId(String)` não aceita
  `"citymustgrow:pilgrim"` como parece à primeira vista — confirmado a decompilar o jarro do
  1.21.11, esse método chama sempre `Identifier.withDefaultNamespace`, que força o namespace
  `minecraft` e rejeita o `:` embutido (`IdentifierException`). O id de um mod tem de se construir
  direto contra `EquipmentAssets.ROOT_ID`: `ResourceKey.create(EquipmentAssets.ROOT_ID,
  Identifier.fromNamespaceAndPath("citymustgrow", "pilgrim"))`.
- Registado em ambos os loaders, exatamente como o `KingdomMapItem`: `Registry.register` + evento
  do separador no Fabric, `RegisterEvent`/`BuildCreativeModeTabContentsEvent` no NeoForge. Separador
  `CreativeModeTabs.COMBAT` (o da armadura; o mapa do reino usa o de ferramentas, para referência).
- **Craftada**: só a capa tem receita por agora (`data/citymustgrow/recipe/pilgrim_cloak.json`,
  shaped: lã à volta, fio ao centro, seguindo o estilo do `kingdom_map.json`); as outras três peças
  ainda não têm receita (ver §6).
- Chaves de língua em `pt_pt.json` e `en_us.json` (conjuntos de chaves idênticos, verificado por um
  diff em Python antes de escrever).

## 4.1 O escudo: um exemplo à parte, no catálogo

Um escudo não é vestido: é segurado. Serve de segundo exemplo no catálogo do `icon.py`
(`itemsmith.icon.shield`), feito à parte para mostrar a ferramenta a lidar com um item de que só há
o ícone, sem conjunto nem textura de equipamento — nenhum item do mod ainda o usa, é só um exercício
de `icon` + `render` + `character` (ver §1.1).

## 5. Testes

- Python (`tools/itemsmith/tests`, `pytest`): ícones 16x16 e opacos o bastante, determinísticos, as
  quatro peças distintas entre si; a textura de armadura é 64x32 e toda pintada; as botas mudam de
  cor no pé da perna só quando pedido; o render 3D é maior que o ícone achatado e tem píxeis
  realmente diferentes dele (não é só um redimensionamento).
- GameTest (`ItemGameTests.thePilgrimsGarbEquipsIntoItsSlots`): equipa as quatro peças num jogador
  de teste e confirma que cada uma fica no slot certo (`getItemBySlot`) e que a capa e os calções
  carregam `DataComponents.EQUIPPABLE` com o `EquipmentSlot` certo — a componente que o sistema de
  equipamento novo lê para encontrar o `assetId` e por fim a textura.

## 6. Por verificar e por fazer

- **Não verificado num cliente real**: nunca vimos a textura 64x32 desenhada no modelo a correr (só
  o headless). O `itemsmith render` mostra a extrusão do ícone; não prova a camada de armadura.
- Só a capa tem receita; o capuz, os calções e as botas ainda não têm forma de obter em jogo além de
  comandos de depuração.
- Nenhum outro conjunto de armadura foi acrescentado — era fora do âmbito deste trabalho (uma só
  fatia vertical para provar o pipeline).
- O `itemsmith` ainda não gera texturas compatíveis com tingimento (`dyeable`) nem com *armor trims*
  (padrões vanilla); a Veste de Peregrino não aceita nenhum dos dois.
- Nenhuma geometria 3D própria além da extrusão automática do jogo — não é preciso para itens planos,
  mas um item com forma "errada" na mão (uma espada, por exemplo) precisaria de um modelo 3D à parte,
  que este sistema não cobre.
