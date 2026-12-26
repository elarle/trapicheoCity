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
- `street_lamp`: farola de 6 de alto (muro de ladrillo, rejas y farol).

Ver `CityBlocksStyle` para el plano de la meseta (4 manzanas, 2 hileras por manzana, callejón entre hileras, avenidas).

## Ver el resultado sin jugar

```bash
./gradlew runCity -Dtour=true   # recorre una meseta y guarda capturas en run-city/screenshots/ (de día y de noche)
```
