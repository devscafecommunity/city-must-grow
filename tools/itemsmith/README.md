# itemsmith

Ferramenta à parte, sem o jogo, para os itens do mod: três vistas de cada peça, sem abrir o
Minecraft. Não depende do mod nem do skinsmith (ver `tools/skinsmith`): precisa só de Python 3.11+
e de Pillow. Pode passar para um repositório próprio sem mudanças.

## As três vistas

1. **Ícone no inventário**: um PNG 16x16 achatado, pintado pixel a pixel (`icon.py`), exatamente o
   estilo já usado em `client-common/tools/item_icons.py` para o mapa do reino.
2. **Equipado no modelo**: a textura 64x32 que o novo sistema de equipamento do 1.21.2+ usa
   (`armor.py`) — uma cor base por parte do corpo (cabeça, tronco, braço, perna, os braços e pernas
   partilhados entre os dois lados, espelhados), com um relevo simples (mais claro em cima, mais
   escuro nos lados e atrás) e uma faixa de acabamento.
3. **Pré-visualização a 3D**: dado qualquer PNG achatado (um ícone ou um recorte da textura de
   armadura), extrude cada pixel opaco numa fatia fina, exatamente como o modelo `item/generated`
   do próprio jogo já faz sozinho ao segurar ou largar um item — isto não gera um modelo 3D novo
   para o jogo, é só uma forma de ver esse resultado sem abrir o jogo (`render3d.py`).
4. **No boneco** (`character.py`): um boneco liso (cabeça, tronco, dois braços, duas pernas,
   espelhados) a vestir um conjunto inteiro, da cabeça aos pés, com a sua textura de armadura — ou,
   para um item que não é um conjunto (por exemplo um escudo), a segurá-lo junto à mão direita,
   extrudido como no ponto 3, com o resto do corpo nu. É a vista que falta às duas de cima: como o
   item fica no personagem, não só o seu próprio ícone ou folha.

## Comandos

Correr a partir de `tools/itemsmith`, num ambiente com Pillow (por exemplo `../../minetest/.venv`):

    python -m itemsmith icon NOME OUT_DIR [--preview folha.png]
        desenha um ícone do catálogo (itemsmith.icon.ICONS) em OUT_DIR/NOME.png
    python -m itemsmith armor CONJUNTO OUT_DIR [--preview folha.png]
        desenha a textura 64x32 de um conjunto (itemsmith.sets.SETS) em OUT_DIR/CONJUNTO.png
    python -m itemsmith set CONJUNTO OUT_DIR [--preview folha.png]
        os dois comandos acima para cada peça de um conjunto, de uma vez (o que a Veste de Peregrino usa)
    python -m itemsmith render ENTRADA.png SAIDA.png [--yaw 30 150 -60] [--scale 10]
        mostra qualquer ícone/recorte achatado em 3D
    python -m itemsmith character NOME SAIDA.png [--yaw 30 150 -60] [--scale 7]
        o boneco a vestir um conjunto (NOME em itemsmith.sets.SETS) ou a segurar um item
        (qualquer outro nome de itemsmith.icon.ICONS) — o item no personagem

Para a Veste de Peregrino do mod:

    python -m itemsmith set pilgrim /tmp/pilgrim-out --preview /tmp/pilgrim-out/preview.png
    python -m itemsmith character pilgrim /tmp/pilgrim-no-boneco.png

Para um escudo (ou outro item que se segura) no boneco, nu à volta:

    python -m itemsmith character shield /tmp/escudo-no-boneco.png

O `--preview` de `set` é a folha de revisão: cada peça (ícone + 3D) lado a lado, e a textura de
armadura completa por baixo — a mesma ideia do `--preview` do skinsmith e dos renders de casas do
`minetest/tools`: olhar para ela (`vision_analyze` ou a olho nu) antes de dar os PNGs como prontos.
As PNGs finais do mod vivem em `client-common/.../textures/item/*.png` (ícones) e
`client-common/.../textures/entity/equipment/{humanoid,humanoid_leggings}/*.png` (armadura); copiar
os PNGs gerados para lá à mão (ou por um pequeno script, como o `item_icons.py` já faz).

## Estrutura

| Ficheiro | O que tem |
|---|---|
| `layout.py` | onde fica cada parte do modelo de armadura na folha 64x32 (cabeça, tronco, braço, perna) |
| `sheet.py` | pintar uma parte face a face, e a cobertura de uma parte (cópia pequena do `sheet.py` do skinsmith) |
| `icon.py` | o catálogo de ícones 16x16 (hoje, as quatro peças da Veste de Peregrino) |
| `armor.py` | a textura 64x32 de um conjunto: cor base, relevo e faixa de acabamento |
| `sets.py` | o catálogo de conjuntos (cores, peças) |
| `render3d.py` | vista 3D por extrusão de pixel, com rotação e ordem do pintor (cópia própria, não a do skinsmith) |
| `character.py` | o boneco (cabeça, tronco, 2 braços, 2 pernas) a vestir um conjunto ou a segurar um item |
| `cli.py` | os comandos de cima |

## A textura de armadura 64x32 e o sistema de equipamento (1.21.2+)

Desde o 1.21.2 a armadura equipada já não lê `layer_1`/`layer_2` da textura do item: o material é
um registo próprio (`ArmorMaterial`) que aponta para um **"equipment asset"**, um ficheiro de dados
`assets/<ns>/equipment/<nome>.json` que lista, por camada (`humanoid`, `humanoid_leggings`), que
textura usar — e essas texturas vivem em
`assets/<ns>/textures/entity/equipment/{humanoid,humanoid_leggings}/<nome>.png`, confirmadas a
64x32. Ver `docs/decisions/itens-do-mod.md` para os detalhes e para a convenção antiga que isto
substituiu.

## Testes

    python -m pytest tests

O `render3d` não usa a iluminação do jogo. Serve para ver se a silhueta se lê; a prova final é no
cliente.
