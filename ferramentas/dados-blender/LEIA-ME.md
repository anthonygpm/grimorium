# Dados no Blender (em andamento)

Modela os dados 3D do Grimorium no Blender headless (`pip install bpy pillow numpy`, Python 3.13), renderiza uma prévia e exporta `.glb`.

```
python dado.py <d4|d6|d8|d10|d12|d20> <ornamentado|pavor> [cor_hex] [valor_da_previa]
```

As saídas ficam em `saida/`: o `.glb`, a máscara (cor), o mapa de normais e a prévia. O `.glb` guarda, em extras (`grimorium`), a normal e o "alto" de cada face no eixo Y-up, para o three.js virar o dado no valor sorteado.

## Estado (12/12/2026)
- **Aprovado pelo Anthony (rodada 1):** d20 Ornamentado e d6 de pavor.
- **Decidido:**
  - os desenhos do Ornamentado ficam como estão;
  - pavor mais escuro e envelhecido (prata gasta);
  - estilos novos: Ornamentado verde e Preto com gravação branca;
  - Clássico e Galáxia também passam para o Blender.
- **Falta:**
  - todos os dados (d4, d8, d10, d12, d100) em todos os estilos;
  - deixar o pavor envelhecido;
  - reduzir o `.glb` (meta: ~150 KB; o mapa de normais em JPEG);
  - carregar os `.glb` no `motor3d.ts` (GLTFLoader) no lugar dos sólidos simples, mantendo o 2D de reserva.
