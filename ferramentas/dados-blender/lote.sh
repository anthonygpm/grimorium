#!/bin/sh
cd /home/claude/blender
for e in ornamentado pavor entalhe classico nanquim galaxia; do
  for t in d4 d6 d8 d10 d12 d20; do ./venv/bin/python dado.py $t $e --sem-previa 2>&1 | grep -E "^ok|Traceback|Error"; done
  ./venv/bin/python dado.py d10 $e --dezenas --sem-previa 2>&1 | grep -E "^ok|Traceback|Error"
done
