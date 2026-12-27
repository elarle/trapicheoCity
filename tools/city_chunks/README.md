# tools/city_chunks

Generador de las plantillas NBT de los edificios por chunk (bajo / medio / azotea) y del patio, y sus comprobaciones.
Todo es determinista: regenerar no ensucia git.

```
python3 -I tools/city_chunks/gen_chunks.py          # escribe structure/city/pisos/*.nbt, villagers.json y cushions.json
python3 -I tools/city_chunks/check_walk.py          # simulador de paseo: acera -> azotea y celdas de aldeano
python3 -I tools/city_chunks/check_light.py         # luz de bloque (modelo): sin celdas de aparicion a 0, andables >= 8
python3 -I tools/city_chunks/check_windows.py [-v]  # ventanas: nada que tape la vista delante, sin medianeras
./gradlew runGameTest [-Dlightdump=true]            # motor real (sin ventana ni EULA); luego check_light_engine.py
```

## Farolas (sin farolillos, sin redstone)
Referencia: las dos ultimas fotos del usuario (poste fino de vallas sobre tronco de abeto + muro de ladrillo, cabeza luminosa
con rejilla y sombrerete de ladrillos de piedra). La luz es un `shroomlight` rodeado de trampillas de hierro abiertas (rejilla),
con bloque de ladrillo encima, escaleras en escalon y losa. Nada usa `lantern`, `redstone_lamp` ni `daylight_detector`.

* `street_lamp(...)`: tronco + muro + vallas, brazo de vallas (doble `(-1, 1)` o sencilla `(1,)`) o poste solo (`()`), y la
  cabeza encima. 7 de alto: cabe en la pieza baja (8). En la acera va sobre la barandilla; el sombrerete solo se escalona sobre
  la barandilla para no tapar las ventanas de enfrente.
* `short_lamp(...)`: farola baja que usa el generador de luz para completar acera y patio.
* `make_street_lamps()`: `city/streetlamp_double.nbt` y `city/streetlamp_single.nbt` (ancla = poste), colocadas por
  `StreetChunk` (y reglas por defecto de `CityEditorConfig`) en las aceras de las calles rectas.
* Calzada (`RoadLightGenerator`, cruces y calles): linterna marina enterrada bajo una rejilla de cobre encerado.
* Se eliminaron las farolas sueltas antiguas (`lamp.nbt` y `crossover.nbt`: lampara de redstone + sensor flotando).

## Ventanas
`check_windows.py` recorre todas las familias / variantes / pilas. Reglas: hacia fuera (celdas 1..3) nada que tape la vista;
el fondo de las piezas de esquina da al muro lateral del edificio vecino (sin ventanas ahi; tampoco en tiendas, que tienen
mostrador); el fondo del resto da al patio real (los arboles del patio estan a >= 3 de los muros y las farolas del patio no
ponen nada solido a menos de 4); sin ventanas en medianeras laterales; y por dentro ningun cubo (estanteria, barril) pegado al
cristal: a la altura de la ventana el mueble se corta y queda una maceta.

## Decoracion de la 26.3
* **Cojines** (`cushion`): en la 26.3 son entidades (`minecraft:cushion`, 16 colores), no bloques: no caben en la paleta NBT.
  Se guardan en `data/trapicheocity/city/chunks/cushions.json` y `BuildingCushions` los pone al colocar cada pieza (como los
  aldeanos de `villagers.json`). No tienen colision: los aldeanos los atraviesan. Van en asientos de sofa y sillas, como almohada
  en las camas, en un asiento bajo la ventana, pufs junto a la mesa, taburetes del bar, cajas de la tienda de chuches y bancos
  del patio. `./gradlew runGameTest` (`cushionsHaveSupportAndSurvive`) comprueba que tienen apoyo y sobreviven al chequeo del motor.
* Sofas con escaleras de lana de colores (`<color>_wool_stairs`), estantes de pared (`<madera>_shelf`) sobre los muebles de la
  pared exterior, y en el patio `bush`, `wildflowers`, `golden_dandelion` y `firefly_bush`.
