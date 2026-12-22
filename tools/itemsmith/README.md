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

    python -m itemsmith weapon FAMÍLIA --head X [--guard Y] --grip Z [--pommel W] [--material M] [--character] SAIDA.png
        compõe uma arma das suas peças (decisão forja-e-armas): o ícone em SAIDA.png, as vistas 3D em
        SAIDA_3d.png e, com --character, o boneco a segurá-la em SAIDA_character.png
    python -m itemsmith weapons [PASTA_DOS_ASSETS] [--sheet folha.png]
        escreve a camada de cada peça (textura + modelo) e o `items/weapon.json` que as compõe, a partir
        do data pack do mod; por omissão, nos assets do client-common. `--sheet` escreve duas folhas de
        revisão: os ícones, e (`folha-held.png`) os sprites como se seguram, com o sítio onde a mão
        fecha num quadrado vermelho: o que está dentro dele é o que o jogador segura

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

    python -m itemsmith model NOME SAIDA.png [--off NOME] [--alone]
        um modelo do próprio jogo (citymustgrow:item/kite_shield, minecraft:item/iron_sword) na mão
        direita do boneco, --off outro na esquerda; --alone, o modelo sozinho
    python -m itemsmith shields [PASTA_DOS_ASSETS] [--sheet folha.png]
        escreve a textura, os dois modelos e o `items/*.json` de cada escudo, recortados do escudo vanilla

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
| `vanilla.py` | texturas e modelos do vanilla, lidos do jar do cliente (nada do vanilla é copiado para o repositório) |
| `model3d.py` | um modelo do jogo (caixas ou ícone achatado, com os pais e o `display`) sozinho e na mão do boneco |
| `shields.py` | os escudos: o contorno de cada um, a textura feita dos píxeis do vanilla, as caixas |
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

## Armas por peças (`weapons.py`)

Uma arma do mod é um só item que o jogo compõe das camadas das peças (`minecraft:composite` de
`minecraft:select` sobre as *strings* de `custom_model_data`), tingindo o metal pela cor do material.

Uma peça aqui é uma **forma**: as células do seu miolo numa **moldura** (`POINTS`: onde ficam o pé, a
guarda ou o topo da haste, e a ponta). A tinta é uma só, a do vanilla (`paint`): a silhueta é o miolo
e as células à volta; o contorno é o de dois tons do vanilla, o claro para cima e para a esquerda, o
escuro para baixo e para a direita; por dentro, os cinzentos da espada de ferro, os castanhos do
pau, e para os outros punhos as paletas do couro, da trela, do carvão e das tábuas. As cores leem-se
das texturas do vanilla, nenhuma se escreve à mão.

O grão é o do jogo: todo o ícone tem 16x16. O que é mais comprido que uma espada é maior **na mão**
(`HELD`), num *sprite* maior com o mesmo grão, como a lança vanilla: 24x24 para as espadas longas,
32x32 para hastes e lanças (viradas como a lança vanilla, cabeça em cima à esquerda, sob o modelo
`minecraft:item/spear_in_hand`).

As cabeças de haste (`HEADS`) escrevem-se como polígonos nos eixos da própria arma: `u` ao longo da
haste, do topo para a ponta, e `v` atravessado, positivo para o lado do gume (em cima à esquerda no
ícone, como o machado vanilla). Um perfil histórico escreve-se assim como se mede: o gume, a barba, o
olhal e o contrapeso de um machado; a lâmina, o espigão e o bico de uma alabarda.

Juntar uma peça: o JSON no data pack, uma entrada em `PARTS` (ou `HEADS`), os nomes nos dois ficheiros
de língua, `python -m itemsmith weapons --sheet folha.png`, **olhar para a folha**, e os testes
(`tests/test_weapons.py` aqui e `ShippedWeaponsTest` no `common`).

## Modelos do jogo na mão (`model3d.py`)

O `render3d` e o `character` extrudem um PNG solto; não sabem nada do modelo que o jogo vai ler. O
`model3d` lê o JSON que o mod envia: as caixas (`elements`) com as suas faces e UVs, os pais até ao
vanilla, as texturas, e o `display` de cada mão. Põe-no na mão do boneco pela cadeia do próprio jogo
(`ItemInHandLayer`: o ombro, um quarto de volta para baixo e meia volta, o passo até à palma, e o
`display` do modelo). O que se vê aqui é o que o cliente desenha em repouso: um escudo deitado ao
longo do braço, uma espada apontada para a frente. Serve para qualquer modelo, nosso ou vanilla, e
para comparar os dois lado a lado antes de abrir o jogo.

## Escudos (`shields.py`)

Um escudo é a chapa do escudo vanilla cortada a outro contorno (`SHAPES`: para cada linha, a meia
largura). As tábuas são os píxeis do vanilla, o aro são as cores do aro vanilla ao longo do novo
contorno, a pega é a do vanilla. O modelo são caixas no espaço em que o vanilla desenha o seu escudo,
sob os pais `minecraft:item/shield` e `item/shield_blocking`, por isso assenta na mão onde o do
vanilla assenta. Juntar um escudo: uma entrada em `SHAPES`, `python -m itemsmith shields --sheet
folha.png`, olhar para a folha, e os testes (`tests/test_shields.py` aqui, `WeaponDataTest` no `common`).

Os testes precisam do jar do cliente vanilla que o Loom descarrega (`./gradlew :fabric:compileJava`
uma vez) e de `pytest`: `python -m venv .venv && .venv/bin/pip install pillow pytest`.
