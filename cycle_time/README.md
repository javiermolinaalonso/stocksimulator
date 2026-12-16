# Tiempos de ciclo

Un informe por tarea del arnés (`<número>-<nombre>.md`), generado con `python3 .claude/harness/task.py report <N>`
y commiteado con la tarea. Cada informe recoge:

- el tiempo de cada fase (RED, GREEN, VERIFY) y de las esperas entre fases;
- dentro de cada fase del agente: arranque en frío, pensamiento, escritura de código, redacción de
  comandos, lectura, ejecución de Maven y web, espera por límite de uso y relevo al orquestador;
- llamadas a herramientas, ejecuciones de Maven y tokens de salida.

Los intervalos se atribuyen sin doble conteo a partir de las marcas de tiempo de la transcripción
del agente (`.claude/harness/cycle_time.py`). «Pensamiento» y «escritura» salen de lo que tardó en
cerrarse cada bloque del modelo; no se pueden separar más.
