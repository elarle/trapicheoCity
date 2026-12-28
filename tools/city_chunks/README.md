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

## Aldeanos y convivencia con Trapicheo / Strike Arsenal
`villagers.json` da, por plantilla, las celdas de aparicion y su profesion. La profesion es una lista `"a|b|c"` de ids: sale la
primera que exista en el juego (`BuildingVillagers.resolveProfession`); sin ninguna, aldeano verde.

* **Pisos**: el primer piso de cada portal (una celda por plantilla `_bajo_`, fija: quinto valor 1.0) es un Proveedor de Trapicheo
  con `|minecraft:nitwit` de reserva. Cual es sale de una rueda separada por comas (`trapicheo:supplier`, `_mushroom`, `_nebula`,
  `_prisma`, `_tech`, `_flavor`) por el turno del edificio (`BuildingPlacement.turn`): 12 portales, 2 de cada tipo en **cada** ciudad
  (hace falta: salvo el de Kush, fuera de las ciudades ya no hay). El resto, aldeanos verdes: son los candidatos a Dealer de Trapicheo (rasgo discreto, ver su `DealerLook`; la ciudad no hace nada).
* **Armeria** (`*_bajo_middle_armeria`, 4 plantillas, una por familia): `trapicheo:gunsmith|minecraft:weaponsmith`. Con Trapicheo
  es su tendero de armas (tratos de datos de Trapicheo: bate y navaja siempre (la porra no: solo la venden los policias corruptos); con `strikearsenal`, las 52 armas de Strike
  Arsenal, todo pagado con billetes de Trapicheo y muy caro); sin el, el armero normal. El estilo `city_blocks` (`shop_weapons*`) igual.
  Su celda lleva un quinto valor, la probabilidad propia (1.0): la tienda nunca se queda sin tendero (el resto usa la `chance` de la plantilla).
* **Tiendas de ultramarinos** (`*_bajo_middle_tienda_colmado`: colmado + herbolario; `*_bajo_middle_tienda_curiosidades`: curiosidades + chuches; 8 plantillas):
  `trapicheo:shopkeeper|minecraft:nitwit`, tendero de Trapicheo que vende ingredientes de mezcla (unos cuantos al azar, que cambian cada dos dias; sin
  Trapicheo, aldeano verde). Como la armeria, solo salen si el plan del slot las pide (`MesaPlan`: slots (1,3) y (0,1)), asi que hay 3 tenderos por ciudad. Su
  celda tiene probabilidad 1.0. Recorrido con ventana (tratos, rasgos, contratar a un tendero y una noche): `./gradlew runCity -Dtour=tiendas -Pdevmods=...`. Suelo a cuadros, toldo a rayas y mercancia a juego (`stock_colmado`, `stock_herbolario`, `stock_curiosidades`).
* Todos los vecinos llevan la etiqueta de entidad `trapicheocity:resident` (texto plano). Trapicheo (`CityResidents`) les da hogar y
  experiencia para que sus Proveedores/tendero no se vayan ni pierdan la profesion. Ninguno de los dos mods usa clases del otro:
  `fabric.mod.json` solo los *sugiere* (`suggests`).
* Pruebas (`CityResidentsGameTests`, se ejecutan con y sin los otros mods):
  `./gradlew runGameTest` (solo la ciudad) y `./gradlew runGameTest -Pdevmods=/ruta/trapicheo.jar,/ruta/strikearsenal.jar`
  (tambien `runCity`). Con ventana, `./gradlew -Dtour=armeria runCity -Pdevmods=...` hace el censo, visita la armeria, compra, fotografia los rasgos
  de Dealer y comprueba tras un dia de juego y una descarga de chunks que nadie pierde el oficio (`ShopTour`, registro `[armeria]`). Strike Arsenal es All Rights Reserved: **no** se incluye, ni se sube, ni se guarda en el repositorio.
