# Edificios de la ciudad por bloques

`gen_pieces.py` genera, de forma reproducible, las plantillas NBT de `src/main/resources/data/trapicheocity/structure/city/blocks/`
y el catálogo `src/main/resources/data/trapicheocity/city/blocks/pieces.json` que lee `CityBlocksStyle`:

```bash
python3 -I tools/city_blocks/gen_pieces.py
```

- 36 edificios `building_w{8,10,12}_f{3,4,5}_{brick,white,sand,gray}`: fachada con puerta al SUR (como en la villa; el
  planificador los gira para que miren a la calle), portal con marquesina y dos faroles, ventanas de 2 de alto en las
  cuatro caras, escalera de mano hasta el tejado, un farol por piso, tejado plano con pretil y faroles, cama(s) y un
  aldeano en la planta baja. Caja: ancho x 12 de fondo (11 de cuerpo + 1 de portal).
- `street_lamp`: farola de 6 de alto (tronco, muro, vallas, `shroomlight` y losa).

Ver `CityBlocksStyle` para el plano de la meseta (4 manzanas, 2 hileras por manzana, callejón entre hileras, avenidas).

## Ver el resultado sin jugar

```bash
./gradlew runCity -Dtour=true   # recorre una meseta y guarda capturas en run-city/screenshots/ (de día y de noche)
```


## Manzanas cerradas (rediseño)

Cada manzana de 26x26 es un bloque de pisos: anillo de edificios de 9 de fondo (norte, sur, oeste y este) alrededor de un
patio interior de 8x8 sin acceso desde la calle. Cada edificio tiene portal con escalera en U hasta la azotea y una vivienda
por planta; los `*_patio` tienen el pasillo del portal de punta a punta con puerta al patio. Comercios de barrio
(`shop_<tipo>_w{8,10}_f{3..5}_{brick,sand}`: panadería, frutería, chuches, bazar, bar) y una armería (`shop_weapons_*`) por meseta,
cuyo tendero es `trapicheo:gunsmith|minecraft:weaponsmith` (el de Trapicheo si está; si no, el armero normal). Piezas decorativas: `fountain`, `bush`, `bench`, `planter`, `street_lamp`.
