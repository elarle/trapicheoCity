# tools/city_chunks

Generador de las plantillas NBT de los edificios por chunk (bajo / medio / azotea) y del patio, y sus comprobaciones.
Todo es determinista: regenerar no ensucia git.

```
python3 -I tools/city_chunks/gen_chunks.py          # escribe structure/city/pisos/*.nbt y villagers, cushions y overhangs.json
python3 -I tools/city_chunks/check_walk.py          # simulador de paseo: acera -> azotea y celdas de aldeano
python3 -I tools/city_chunks/check_light.py         # luz de bloque (modelo): sin celdas de aparicion a 0, andables >= 8
python3 -I tools/city_chunks/check_floating.py      # nada flotando: mesetas enteras sobre su terreno y piezas de la calle
python3 -I tools/city_chunks/check_windows.py [-v]  # ventanas de los cuatro lados: 3 celdas libres delante (--selftest)
./gradlew runGameTest [-Dlightdump=true]            # motor real (sin ventana ni EULA); luego check_light_engine.py
```
`mesa.py` monta mesetas de 4 x 4 piezas giradas; entre las 84 salen todas las combinaciones de familia, bajo y medio en cada hueco.
Los AVISO del generador (celdas que no llegan a 10) son la coronacion del peto de la azotea de esquina; check_light exige 8.

## Farolas (sin farolillos, sin redstone)
Referencia: las dos ultimas fotos del usuario. Un solo poste: tronco de abeto, muro de ladrillo de piedra, tres vallas y la
cabeza, un `shroomlight` tras cuatro trampillas de mangle abiertas, con sombrerete de ladrillos de piedra (centro macizo y una
escalera a cada lado). Nada usa `lantern`, `redstone_lamp` ni `daylight_detector`.

* `street_lamp(...)`: 7 de alto. En la barandilla va entre las columnas de ventanas (x = 5 y 10); en la esquina, una por tramo.
* `rail_lamp(...)`: el poste va un bloque dentro de la barandilla, asi que la cabeza entera (3 x 3) cabe en la plantilla: nada cae
  en el chunk vecino (`overhangs.json` queda vacio; antes la mitad exterior se perdia si el vecino era terreno o no era ciudad).
  En las piezas de lado (`side_lamps`) la columna es la mas cercana a 5 y 10 sin cristal delante (cabeza de 3 de ancho); sin
  columna libre no hay farola: entera o nada. `check_floating.py` busca farolas partidas (cabeza sin poste, poste sin cabeza,
  trampillas sueltas) y tiene que dar 0.
* Los cuatro cuartos de patio forman un dibujo de 32 x 32 y **no se giran** (`BuildingResolver`): con `facing: inwards` los de
  arriba salian girados 180 grados y las farolas, estanques y bancos que cruzan de un cuarto a otro quedaban partidos.
* `city/streetlamp.nbt` (ancla = poste): aceras de las calles, en el bordillo (`StreetChunk` y `CityEditorConfig`).
* Remate de luz: bloques `light` invisibles y sin colision en acera, patio, azotea (`OPEN_LIGHT`) y calzada (`RoadLightGenerator`).
* `CityConfigMigrations`: las configuraciones guardadas (`config/trapicheocity-city.json`) cambian solas las farolas antiguas.

## Ventanas
Hacia fuera, 3 celdas libres a la altura del cristal, mirando el mundo montado (vecinos, patio y farolas incluidos). El fondo de
las piezas de esquina da al muro del edificio vecino: sin ventanas ahi, ni en medianeras. Por dentro, ningun cubo pegado al
cristal: a la altura de la ventana el mueble se corta y queda una maceta.

## Decoracion de la 26.3
* **Cojines** (`cushion`): en la 26.3 son entidades (`minecraft:cushion`, 16 colores), no bloques: no caben en la paleta NBT.
  Se guardan en `data/trapicheocity/city/chunks/cushions.json` y `BuildingCushions` los pone al colocar cada pieza (como los
  aldeanos de `villagers.json`). No tienen colision: los aldeanos los atraviesan. Miden 1 x 1, asi que
  solo van en superficies planas (en una escalera se meterian en el respaldo): sofas de losa de lana, almohada en las camas, en un asiento bajo la ventana, pufs junto a la mesa, taburetes del bar, cajas de la tienda de chuches y bancos
  del patio. `./gradlew runGameTest` (`cushionsHaveSupportAndSurvive`) comprueba que tienen apoyo y sobreviven al chequeo del motor.
* Sofas con losas de lana de colores (`<color>_wool_slab`), estantes de pared con objetos (`<madera>_shelf`) sobre los muebles de la
  pared exterior, y en el patio `bush`, `wildflowers`, `golden_dandelion` y `firefly_bush`.
