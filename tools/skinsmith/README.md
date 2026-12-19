# skinsmith

Ferramenta à parte, sem o jogo, para skins de jogador (64x64, braços clássicos). Não depende do mod:
precisa só de Python 3.11+ e de Pillow. Pode passar para um repositório próprio sem mudanças.

## Relevo sem mods

Cada parte do modelo tem duas camadas. A de fora fica meio pixel afastada da base na cabeça e um
quarto de pixel no corpo e nos membros. O skinsmith usa-a para dar volume:

- pinta na camada de fora o que se destaca: madeixas, franja, barba, chapéus, cintos com fivela,
  punhos, bordas das botas, sobrevestes, capas, placas e correias;
- deixa buracos de propósito, para que a base apareça por baixo (o couro cabeludo entre madeixas);
- escurece a base logo abaixo do que se destaca, como uma sombra, e aclara a aresta de cima. O degrau
  lê-se até com luz chapada.

Isto funciona em servidores vanilla. A profundidade está limitada à espessura da camada de fora.

## Comandos

Correr a partir de `tools/skinsmith`, num ambiente com Pillow (por exemplo `../../minetest/.venv`):

    python -m skinsmith townsfolk OUT_DIR [--preview sheet.png] [--flat]
        gera a nossa gente: 18 trajes x 8 pessoas (4 homens, 4 mulheres)
    python -m skinsmith troops OUT_DIR [--data PASTA] [--preview folha.png] [--only cultura/] [--flat]
        gera as tropas do data pack do mod (uma roupa por tropa, 4 pessoas: 2 homens, 2 mulheres) em
        OUT_DIR/troop/<cultura>/<tropa>_<n>.png; a lista é o data pack (culture/ e troop/)
    python -m skinsmith lift entrada.png saida.png [--seed N]
        dá relevo a uma skin plana feita por outra pessoa: cabelo e faixas estreitas, como cintos,
        punhos, golas e bordas das botas
    python -m skinsmith render skin.png vistas.png [--yaw 30 150 -60] [--flat-too] [--scale 6]
        mostra a skin em 3D; com --flat-too mostra também a versão sem a camada de fora, para comparar

Para as skins do mod:

    python -m skinsmith townsfolk ../../client-common/src/main/resources/assets/citymustgrow/textures/entity/people \
        --preview ../../docs/decisions/img/gente-skins.png
    python -m skinsmith troops ../../client-common/src/main/resources/assets/citymustgrow/textures/entity/people \
        --preview ../../docs/decisions/img/tropas-planicies.png --only plains/

Depois de mudar as tropas no data pack, gerar outra vez: o `ShippedTroopsTest` do mod falha se as skins
e as tropas não baterem certo.

## Estrutura

| Ficheiro | O que tem |
|---|---|
| `layout.py` | onde fica cada face de cada parte na folha 64x64 e no modelo, com as duas camadas |
| `sheet.py` | pintar uma parte face a face |
| `relief.py` | o relevo: `hair`, `beard`, `band`, `buckle`, `strap` e `shadows` |
| `townsfolk.py` | os trajes e as pessoas do mod |
| `troops.py` | as tropas das culturas (docs/decisions/arvores-de-tropas.md), lidas do data pack |
| `lift.py` | relevo automático para skins planas |
| `render3d.py` | vista 3D por software, com rotação e ordem do pintor |

## Testes

    python -m pytest tests

O `render3d` não usa a iluminação do jogo. Serve para ver se o relevo se lê; a prova final é no
cliente.
