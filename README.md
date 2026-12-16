# Practice (Spigot 1.7.10 / 1.8.x)

Practice PvP con **Unranked**, **Ranked (ELO)**, **2v2**, **Parties**, **TeamFights HCF** y scoreboard editable.

## Compilar
JDK 8 + Maven: `mvn clean package` -> `target/Practice.jar`.
(El pom ya excluye `bungeecord-chat`, que ya no existe en los repositorios.)

## Kits
**Unranked / Ranked / 2v2** (kits "de siempre", ya vienen creados):
NoDebuff, Sumo, Final UHC, Boxing, Classic, Gapple.

**Solo TeamFights de party**: Diamond, Bard, Rogue, Archer (no aparecen en Unranked/Ranked).

- `/kit create <nombre>` crea un kit con tu inventario/armadura (aparece en las colas).
- `/kit give <nombre>` + `/kit update <nombre>` para editar uno existente.
- `/kit queueable <n> <true|false>`: aparece en Unranked/Ranked/2v2.
- `/kit teamfight <n> <true|false>`: se puede asignar como clase en TeamFights.
- `/kit arena <n> <NORMAL|UHC|CITADEL|SUMO>`: tipo de arena que usa el kit.
- `/kit rule <n> <NORMAL|SUMO|BOXING>`: Sumo (sin dano, pierde al caer al agua/vacio) o Boxing (sin dano, gana quien llegue a `boxing.hits` golpes).
- Las habilidades HCF (Bard/Rogue/Archer) solo se activan en kits marcados como `teamfight`.

## Arenas y tipos
    /arena create <nombre>                 (NORMAL)
    /arena create <nombre> set NORMAL
    /arena create <nombre> set UHC         (se puede construir; el mapa se reinicia al terminar)
    /arena create <nombre> set CITADEL     (sin ender pearls; se quitan de los inventarios)
    /arena create <nombre> set SUMO        (plataforma de sumo)
    /arena create <nombre> set TEAMFIGHT   (mapa para TeamFights HCF de party)
    /arena settype <nombre> <tipo>
    /arena setspawn1 <nombre> / setspawn2 <nombre> / tp / delete / list

**TeamFights de party:** el menu de mapas solo muestra arenas `TEAMFIGHT` (y `CITADEL`, que es el mapa HCF sin perlas).
Las arenas NORMAL/UHC/SUMO ya no se pueden usar para TeamFight. Cambia una existente con `/arena settype <nombre> TEAMFIGHT`.

Los kits eligen arena por tipo: Sumo -> SUMO, Final UHC -> UHC, el resto -> NORMAL.
Crea al menos una arena de cada tipo que uses. En arenas UHC solo se pueden romper bloques
colocados durante el match y al terminar se restauran bloques, agua y lava.

## Party (hotbar)
Al crear la party (item "Crear Party" o `/party create`) la hotbar cambia.

**Lider:**
- **2v2**: la party debe tener exactamente 2 jugadores; eliges kit y busca otra party de 2.
- **TeamFight**: minimo 2 jugadores; eliges el mapa y la party se divide en dos mitades iguales
  (20 -> 10v10). Si es impar, un jugador al azar queda de espectador (21 -> 10v10 + 1 espectador).
- **TeamFight Kits**: menu con las cabezas de los miembros. Click izquierdo = siguiente clase,
  click derecho = anterior (Diamond -> Bard -> Rogue -> Archer). Por defecto todos son Diamond.
- **Salir de la party**.

**Miembros:** info de la party y salir.

Si el lider sale y quedan jugadores, el liderazgo pasa a uno al azar; si estaba solo, la party se elimina.
Al salir vuelves a la hotbar normal (Unranked, Ranked, Party).

Comandos: `/party create|invite|accept|leave|kick|disband|info|fight <arena>|duel <jugador> <kit>`.

## Actualizar desde la version anterior
- `config.yml`: se agregan solas las opciones nuevas (los comentarios del archivo se pierden al reescribirse).
- `kits.yml`: se migra solo (Diamond/Bard/Rogue/Archer pasan a TeamFight y se agregan los 6 kits clasicos).
- `scoreboard.yml`: si le faltan secciones nuevas (como `match-boxing`), se usan las del jar.
- `arenas.yml`: tus arenas actuales quedan como NORMAL; cambia el tipo con `/arena settype`.

## Novedades de esta version
- `/quitmobs on` elimina todos los mobs (hostiles y pasivos) y evita que aparezcan; `/quitmobs off` los devuelve.
  Se recuerda al reiniciar (`state.yml`). No toca jugadores, NPCs de Citizens ni armor stands.
- **Editor de kits**: item "Editar Kits" en la hotbar del lobby. Elige un kit (NoDebuff, Gapple...), reordena el
  inventario con `E` y usa `/kiteditor save` (guardar), `/kiteditor reset` (original) o `/kiteditor exit`.
  Solo se puede reordenar: si faltan o sobran items no deja guardar. Tu distribucion se usa en tus matches.
- **TeamFights sin manzanas doradas**: se quitaron de Diamond/Bard/Rogue/Archer y no se pueden comer en TeamFights.
- **Bard**: scoreboard propio (`match-bard`) con energia y cooldown de cada efecto, y aviso por chat (solo para el
  jugador) cuando un efecto vuelve a estar disponible. Cada efecto tiene su cooldown (`cooldown` en config.yml; con
  `shared-cooldown` > 0 vuelve a ser compartido). Placeholders: `%energy%`, `%energy_max%`, `%cd_sugar%`, `%cd_iron_ingot%`...
- Los items de la hotbar ignoran clicks durante 1 s despues de cambiar (`item-click-delay-ms`), para no salir de la party
  sin querer al terminar una pelea. El peto de oro de "TeamFight Kits" ya no se equipa ni se duplica.

## Novedades (staff, editor de kits y arreglos)
- **Editor de kits estilo Minemen**: item "Editar Kits" en el **ultimo slot** de la hotbar del lobby. Abre un menu con
  botones (Guardar, Reiniciar, Cancelar y *Rellenar slots vacios* con la pocion principal del kit); mueve los items
  de tu inventario (abajo) donde quieras. Cerrar el menu = cancelar. No se pueden agregar/quitar items.
- **NoDebuff** trae 3 pociones de Speed extra en la ultima columna del inventario (slots 17, 26 y 35).
- **Peto de oro de TeamFight Kits**: al cerrar cada menu del plugin se resincroniza el inventario (el cliente
  "adelantaba" el equipado y el servidor no podia corregirlo mientras el menu estaba abierto).
- **Staff** (permiso `staff.use`; los OPs siempre pueden):
  - `/staff`: modo staff con hotbar de **Vanish** (ON/OFF) y **Freeze** (click derecho a un jugador). Vuelas en este modo.
  - `/vanish`, `/freeze <jugador>` (toggle), `/schat [mensaje]` (sin mensaje activa/desactiva el modo chat de staff).
  - El jugador congelado no se mueve, no hace ni recibe dano, no usa items ni comandos (menos los de
    `freeze.allowed-commands`) y recibe el mensaje de congelado cada 10 s. Lo que escribe solo lo ven el staff y el.
  - El mensaje de freeze (con el icono de advertencia hecho de bloques) se edita en `config.yml > freeze.message`
    (placeholders `%discord%`, `%time%`, `%player%`). Tambien: discord, tiempo, intervalo y `quit-command`
    (comando de consola si se desconecta congelado, vacio por defecto).
