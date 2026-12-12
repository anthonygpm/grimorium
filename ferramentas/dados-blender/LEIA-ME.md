# Dados no Blender

Modela os dados 3D do Grimorium no Blender headless (`pip install bpy pillow numpy`, Python 3.13), exporta um `.glb` por dado e, se pedido, renderiza uma prévia.

```
python dado.py <d4|d6|d8|d10|d12|d20> <familia> [valor_da_previa] [--dezenas] [--sem-previa]
./lote.sh   # gera todos (6 famílias x 7 modelos) em saida/
```

Depois de gerar, copie `saida/<dado>-<familia>.glb` para `frontend/public/dados/<familia>/<dado>.glb` (o d10 de dezenas vira `d10-dezenas.glb`).

## Famílias
| Família | Estilos do site | Como é |
| --- | --- | --- |
| `ornamentado` | ornamentado-amarelo, -vermelho, -azul, -verde | Máscara em cinza; o site tinge a face com a cor do estilo |
| `pavor` | dado de pavor | Prata gasta e escura, vãos de gaiola e respingos de sangue |
| `entalhe` | entalhe | Preto com gravação branca (filetes, raios, losangos) |
| `classico` | classico | Preto liso, cantos arredondados, números vermelhos |
| `nanquim` | nanquim (padrão) | Lápis-lazúli com pintas douradas e números em ouro |
| `galaxia` | galaxia | Roxo com nebulosa e brilho, números dourados |

Os ornamentos são desenhos próprios do Grimorium, no estilo das fotos de referência.

## Como o site usa
- O `.glb` guarda, em extras (`grimorium`), a normal e o "alto" de cada face no eixo Y-up, e no d4 a direção de cada vértice. O `modelos3d.ts` usa isso para virar o valor sorteado de frente para a câmera.
- O d10 mostra 0 no lugar do 10.
- O d100 usa o d10 de dezenas (00 a 90) mais o d10.
- Se o modelo não carregar, o site desenha o sólido simples e, sem WebGL, o 2D.
