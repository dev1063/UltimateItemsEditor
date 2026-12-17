# UltimateItemsEditor

Editor de ítems para Minecraft Java. Permite personalizar y guardar ítems, crear consumibles y habilidades, y aplicar **100 encantamientos personalizados**. El editor se abre con `/ie edit`. Basado en Item Editor 2 de Dumphey.

**3.1.1** incorpora el taller de libros, la armería y los respaldos `.uie` v2. Los menús públicos son `/ie enchant`, `/ie enchant help` y `/ie armor`. Nunca concedas `ie.*` para dar acceso a un menú de jugador.

- [Reservar encantamientos para premios](#reservar-encantamientos-para-premios)
- [Armería](#armería)
- [Modelos y texturas 3D](#modelos-y-texturas-3d)
- [Primeros cinco minutos](#primeros-cinco-minutos)
- [Instalación y actualización](#instalación-y-actualización)
- [Módulos y menús](#módulos-y-menús)
- [Encantamientos personalizados](#encantamientos-personalizados)
- [Adquisición, libros y rarezas](#adquisición-libros-y-rarezas)
- [Rendimiento](#rendimiento)
- [Consumibles, habilidades y reglas](#consumibles-habilidades-y-reglas)
- [Copias de seguridad y traslado](#copias-de-seguridad-y-traslado)
- [Recarga del plugin](#recarga-del-plugin)
- [Comandos y permisos](#comandos-y-permisos)
- [Archivos y estilos](#archivos-y-estilos)
- [Solución de problemas](#solución-de-problemas)
- [Compilación y extensiones](#compilación-y-extensiones)

## Modelos y texturas 3D

### Importación directa en 3.0.4

1. Activa `modules.textures` y ejecuta `/ie reload`.
2. Guarda `martillo.bbmodel`, `martillo.obj` o un modelo Java exportado como `martillo.json` en `plugins/UltimateItemsEditor/textures/models/`.
3. Guarda `martillo.png` en `plugins/UltimateItemsEditor/textures/textures/`. Usa exactamente el mismo nombre base y un solo atlas PNG.
4. Ejecuta `/ie textures reload` o espera la reconstrucción automática. Selecciona el modelo en **/ie edit → Texturas y modelos**.

Opcionalmente, coloca `martillo.settings.json` al lado del modelo con `{"materials":["NETHERITE_PICKAXE"]}`. Sin este archivo, el modelo se ofrece para los materiales simples compatibles del editor. Para un PNG animado, coloca `martillo.png.mcmeta` junto al PNG. Las carpetas anteriores con `model.json` siguen disponibles.

Los proyectos Blockbench se convierten como modelos estáticos de cubos Java, con un eje de rotación por cubo. Para mallas usa OBJ. Como el modelo de ítem Java usa cubos, el importador aproxima la superficie OBJ con vóxeles y muestrea el atlas. Las formas curvas y los detalles finos pueden verse distintos. El importador admite un atlas externo y omite MTL, animaciones de huesos y texturas incrustadas.

El catálogo de ayuda se abre desde `/ie enchant help` y es de solo lectura para jugadores. Los libros nuevos muestran rareza en color, descripción gris, éxito verde y fallo rojo. En un objeto con Autorecogida y Autofundición, primero se convierte el drop y después se mete en el inventario. Los sobrantes quedan en el suelo. Autofundición respeta Toque de Seda y la actualización quita el antiguo 45 % solo si coincide con la condición de fábrica.

El límite es de 128 modelos. Los archivos `.settings.json` quedan fuera del recuento. Usa nombres en minúsculas de 1 a 48 caracteres, con letras de la a a la z, números, guion o guion bajo. Evita repetir el mismo identificador en formatos distintos. El selector indica qué modelo está guardado en el objeto y si el cliente ha cargado el paquete.

Para un icono 2D sencillo, guarda `gema.png` en la carpeta de imágenes y este archivo como `models/gema.json`. El plugin sustituye la referencia por la del PNG del mismo nombre.

```json
{"parent":"minecraft:item/generated","textures":{"layer0":"item/gema"}}
```

### Importar modelos en carpetas

Activa `modules.textures: true` y usa `/ie reload`. El núcleo usa el formato Java de definiciones de ítems introducido en 1.21.4. Está pensado para clientes Java 1.21.4 a 1.21.11. Verifica tu versión concreta con un cliente antes de distribuir el paquete.

1. Abre en Blockbench un proyecto **Java Block/Item**. Exporta el modelo de ítem como `model.json`. Guarda su único atlas PNG como `texture.png`. El exportador del plugin reasigna la referencia del atlas a su propio espacio de nombres.
2. Guarda estos archivos en `plugins/UltimateItemsEditor/textures/models/martillo/`. Añade un `model-settings.json` como el siguiente.
3. Ejecuta `/ie textures reload` o espera a que se detecte el cambio. Consulta el resultado con `/ie textures status`.
4. Sostén un pico de netherita y abre **/ie edit → Texturas y modelos**. Selecciona **martillo**, finaliza la edición y usa `/ie save martillo_3x3`. El modelo queda guardado junto al objeto y se incluye en su copia `.uie`. Copia también la carpeta del modelo al migrar a otro servidor.
5. Con el paquete disponible, cada jugador puede solicitarlo con `/uiepack` y retirarlo con `/uiepack off`. También puedes habilitar `textures.offer-on-join` para enviar una oferta opcional al entrar.

```json
{"materials":["NETHERITE_PICKAXE"]}
```

El catálogo admite herramientas, espadas y una lista acotada de objetos simples como el palo y la esmeralda. Para quitar la selección de un objeto, abre el menú y pulsa **Volver al aspecto base**. El módulo reserva la primera posición de texto de `CustomModelData`, conserva los campos y valores restantes y respeta los modelos ya gestionados por otros plugins. El material original, lore, encantamientos y etiquetas de habilidades se mantienen.

Para una textura estática, exporta el PNG desde Blockbench en **8×8, 16×16, 32×32, 64×64 o 128×128**. El plugin conserva el PNG tal como lo exportes. El modelo 3D mantiene sus coordenadas UV independientemente de la resolución del PNG.

Para una textura animada, monta fotogramas cuadrados del mismo tamaño en una tira vertical y añade `texture.png.mcmeta` junto a `texture.png`.

| Resolución | PNG estático | PNG con dos fotogramas |
| --- | --- | --- |
| x8 | 8×8 | 8×16 |
| x16 | 16×16 | 16×32 |
| x32 | 32×32 | 32×64 |
| x64 | 64×64 | 64×128 |
| x128 | 128×128 | 128×256 |

Ejemplo de `texture.png.mcmeta` para dos fotogramas:

```json
{"animation":{"frametime":4,"frames":[0,1]}}
```

El formato de carpeta de versiones anteriores sigue admitiendo un atlas PNG, un modelo Java exportado y animación de textura por fotogramas. Para la importación directa usa las instrucciones de arriba.

### Publicación y recuperación

El ZIP se reconstruye fuera del hilo principal cuando cambian los archivos. Los nombres incorporan el SHA-1 del contenido. Una carpeta con errores se excluye y se detalla en `/ie textures status`. Cuando una selección deja de estar en un paquete válido, su definición usa el modelo vanilla. El cliente que rechaza el paquete también conserva la vista vanilla. Apagar el módulo y ejecutar `/ie reload` retira la distribución. Si la configuración de entrega y el ZIP siguen iguales, una recarga conserva las sesiones del paquete. Usa `/ie textures reload` para regenerar un ZIP borrado o dañado. El ítem conserva su selección guardada para cuando vuelvas a activarla.

Para distribuir automáticamente, habilita `textures.http.enabled`. El servidor HTTP integrado escucha en loopback por defecto y sirve únicamente los ZIP del módulo. Configura `textures.pack-url-base` con la URL pública que llegue a ese servicio, como `https://pack.ejemplo.com/uie/` si tu proxy elimina el prefijo `/uie/` al reenviar al puerto local 8787. Sin un servicio HTTP accesible por el jugador, el módulo puede generar y comprobar los ZIP en disco. Si sirves los archivos mediante otro alojamiento, publica cada ZIP con su nombre exacto antes de enviarlo al cliente.

El paquete sustituye las definiciones vanilla de los materiales que usa y añade una rama para las selecciones del plugin. Si otro paquete modifica esas mismas definiciones, prevalece el que tenga prioridad en el cliente. Combina las definiciones antes de usar ambos paquetes para el mismo material.

## Primeros cinco minutos

| Quiero… | Pasos |
| --- | --- |
| Personalizar un objeto | Sostén el objeto, usa `/ie edit`, entra en **Aspecto** o **Propiedades** y pulsa **Finalizar**. |
| Guardar una copia reutilizable | Usa `/ie save espada_evento`, selecciona una categoría y espera la confirmación. Recupérala con `/ie get espada_evento`. |
| Probar un encantamiento custom con una espada | Usa `/ie enchant book blood_pact 2` y aplica la ficha según su lore. Para probar el efecto directamente, sostén la espada y ejecuta `/ie tag enchant blood_pact 2`. |
| Entregar un premio desde una caja | Crea y prueba el premio con `/ie consumable quick`. Configura la caja para ejecutar `/ie consumable give` con el nombre del jugador. |
| Revisar una instalación | Usa `/ie status` para ver carga y errores, `/ie version` para ver la compilación y `/ie modules` para comprobar los núcleos. |

Ejecuta `/ie language spanish` para seleccionar los mensajes en español. Los textos ya escritos en objetos permanecen hasta que los edites o regeneres su apariencia.

## Instalación y actualización

1. Usa **Java 21** y un servidor compatible con la **API de Spigot 1.21.4**, que es la versión contra la que se compila el proyecto.
2. Coloca `UltimateItemsEditor-3.1.1.jar` en `plugins/` e inicia el servidor. El plugin crea `plugins/UltimateItemsEditor/`.
3. Da el permiso `ie.*` a los administradores que usarán el editor. En el juego, sostén un ítem y ejecuta `/ie edit`.

El mismo JAR comprueba las capacidades de Bukkit al arrancar. En APIs antiguas omite el catálogo de
encantamientos custom, los componentes, los conjuntos, los atributos avanzados y las plantillas. Esta ruta
base está pensada para las ramas 1.18 y 1.19. La compilación contra 1.21.4 no certifica todas las revisiones
de Minecraft ni la rama 26.x.

**PlaceholderAPI** es opcional. Si está instalado, el editor puede resolver sus placeholders en nombres y lore.

Al actualizar, reemplaza el JAR y conserva la carpeta de datos. Las opciones nuevas tienen valores predeterminados aunque tu `config.yml` sea anterior. La migración del catálogo añade los campos de rareza nuevos y conserva los valores configurados en el servidor. Puedes consultar las claves nuevas en el [config.yml incluido](src/main/resources/config.yml).

Si vienes de **Item Editor 2**, retira su JAR para evitar el conflicto por `/ie`. En el primer arranque, el plugin intenta migrar `plugins/ItemEditor/` a `plugins/UltimateItemsEditor/`. Si la carpeta de destino ya contiene archivos, la migración se omite.

## Módulos y menús

| Opción en `config.yml` | Predeterminado | Función |
| --- | --- | --- |
| `modules.vanilla` | `true` | Pestañas de aspecto, propiedades e ítems especiales. Incluye nombres, lore, encantamientos vanilla, atributos, durabilidad, pociones, libros, cabezas, cuero y plantillas. |
| `modules.custom-commands` | `true` | Pestaña **Comportamiento**, ítems con habilidades y reglas generales o vinculadas a ítems. |
| `modules.consumables` | `true` | Pestaña **Consumibles**, asistente para premios y activación independiente. |
| `modules.custom-enchantments` | `true` | Catálogo, aplicación, adquisición y reglas de encantamientos personalizados. |
| `modules.saved-items` | `true` | Carga y comandos de objetos guardados. Apagarlo conserva los archivos. |
| `modules.templates` | `true` | Plantillas, estilos y comandos de plantillas. Requiere vanilla y API moderna. |
| `modules.armor-sets` | `false` | Armería, fabricación, cristales, ascenso y poderes. Requiere componentes. |
| `modules.components` | `true` | Componentes y acceso a sets de armadura. Requiere vanilla y API moderna. |
| `modules.editors.<opción>` | `true` | Un interruptor por botón vanilla, por ejemplo `modules.editors.potions`. |
| `modules.rule-files` | `true` | Carga de reglas independientes en rules/. |
| `modules.placeholderapi` | `true` | Sustituciones con PlaceholderAPI. |

Consulta `/ie modules` para ver el estado actual. Usa TAB para elegir una de las claves disponibles y guarda con `/ie modules editors.lore off` o `/ie modules consumables on`. Un asterisco indica ajustes pendientes. Ejecuta /ie reload para aplicarlos o reinicia el servidor. Las pestañas desactivadas se ocultan.

Al actualizar a 2.3.1, se guarda una copia config-pre-2.3.1-*.bak antes de migrar las claves antiguas. Si cualquiera de los dos controles anteriores de consumibles estaba desactivado se conserva ese estado. Usa booleanos sin comillas.

- `modules.triggers` controla reglas, habilidades y encantamientos personalizados. Los consumibles funcionan por separado.
- `modules.custom-items` requiere `modules.custom-commands`. Puedes mantener reglas generales sin cargar habilidades.
- `modules.armor-sets` requiere `modules.components`. `modules.mythicmobs` requiere MythicMobs y reglas activas.
- `/ie language spanish` selecciona los mensajes en español.

- **Editar lo que sostienes:** `/ie edit`. El editor recuerda la pestaña y página. Usa **Finalizar** para devolver el ítem editado a la mano.
- **Administrar ítems guardados:** `/ie manage` y `/ie list` abren el gestor por categorías.
- **Configurar comportamiento:** en **Comportamiento**, elige **Ítems personalizados** o **Consumibles**. Puedes crear una definición a partir de una copia del ítem editado o elegir una existente. Las definiciones se guardan al aplicar cada cambio.
- **Configurar sonidos de la interfaz:** `gui.click-sounds` controla el sonido de clic.

### Guardar y organizar ítems

1. Sostén el ítem en la mano principal y ejecuta `/ie save <nombre>`.
2. Elige una categoría en el menú. Si ya existe una entrada con ese nombre, confirma el reemplazo.
3. Desde `/ie manage`, entra en una categoría para previsualizar, obtener, entregar, editar, mover o borrar un ítem. **Todos los ítems** muestra la colección completa y conserva el botón para aplicar una plantilla al conjunto.

El guardado conserva una copia del ítem del momento en que ejecutaste el comando y confirma el resultado cuando termina la escritura en disco. Los ítems de versiones anteriores aparecen en **Sin categoría**. Desde la ficha de un ítem, usa **Mover de categoría** para reasignarlo. `/ie get <nombre>`, `/ie give` y `/ie list plain` siguen funcionando por nombre.

Cambia las categorías en `plugins/UltimateItemsEditor/config.yml` y usa `/ie reload`. Vienen preparadas **Armas**, **Armaduras**, **Herramientas**, **Consumibles**, **Materiales** y **Otros**. Si tu archivo ya existía, añade la sección `saved-item-categories` para personalizarla. Incluye en la sección cada categoría que quieras mostrar.

```yaml
saved-item-categories:
  premios_evento:
    name: "Premios de evento"
    icon: NETHER_STAR
    description: "Recompensas de torneos y misiones"
    order: 10
    enabled: true
```

El ID `premios_evento` identifica la categoría en disco. Conserva el ID si quieres cambiar el nombre visible, el icono, la descripción o el orden. Los ítems de una categoría retirada o desactivada aparecen en **Sin categoría** y regresan a su grupo al reactivar el mismo ID.

#### Recuperación de ítems guardados

El plugin escribe cada cambio en un archivo temporal, fuerza su escritura a disco y lo mueve de forma atómica. Antes de reemplazar un ítem existente, conserva su versión anterior como `.bak`. Al arrancar, comprueba la integridad de los archivos nuevos y recupera el respaldo si falta el archivo principal o está dañado. Los borrados confirmados también se registran en disco para que la recuperación respete la eliminación.

El plugin lee los archivos antiguos y los convierte al nuevo formato al volver a guardarlos. Si necesitas volver a una versión anterior del plugin, utiliza una copia de `items/` tomada antes de actualizar. El almacenamiento requiere un sistema de archivos que admita movimientos atómicos.

### Componentes y conjuntos vanilla

En APIs con soporte moderno, **Ítems especiales → Componentes nativos** permite editar nutrición, saturación,
velocidad de herramientas, durabilidad, rareza vanilla, `CustomModelData` y brillo. Los modelos necesitan un
paquete de recursos.

## Armería

1. Activa `modules.vanilla`, `modules.components` y `modules.armor-sets`. Con los dos primeros ya activos, basta con `/ie modules armor-sets on` y `/ie reload`.
2. Abre `/ie armor`. Selecciona un conjunto y revisa las cuatro piezas, la estrella de bonos, los cristales y el fragmento. Las marcas verdes indican los requisitos alcanzados con tu equipo actual.
3. Pulsa una pieza, fragmento o cristal con precio para abrir la confirmación. Necesitas los materiales sin personalizar, los niveles indicados y espacio para el resultado. `ie.armory` y `ie.armory.craft` se conceden por defecto. Retira el segundo permiso si solo quieres permitir consultas.
4. Abre tu inventario personal, toma el cristal con el cursor y haz clic derecho en una pieza. El rango de partida debe coincidir. Cada mejora sustituye los atributos del rango anterior. Elige `base → forjado → bastion → abisal` para defensa o `base → forjado → brisa → vendaval` para movilidad.
5. Cada pieza admite un fragmento de su propio conjunto. Las cuatro piezas ascendidas desbloquean el bono avanzado y el segundo poder. El ascenso es independiente del rango.

| ID | Especialidad | Poder completo | Poder de ascenso |
| --- | --- | --- | --- |
| `guardian` | Defensa | Regeneración al recibir daño | Resistencia |
| `cantera` | Minería | Prisa al minar | Visión nocturna |
| `tempestad` | Combate | Velocidad al golpear | Fuerza |
| `arrecife` | Exploración acuática | Visión nocturna al minar | Respiración acuática al recibir daño |

Ejemplos para administración y consolas de recompensas con un jugador conectado

```text
/ie armor give Steve set guardian
/ie armor give Steve set cantera helmet
/ie armor give Steve crystal forjado 4
/ie armor give Steve shard guardian 4
```

El conjunto completo requiere cuatro huecos libres. Las partes individuales son `helmet`, `chestplate`, `leggings` y `boots`. También puedes vincular una pieza desde **Componentes nativos → Conjunto de armadura**.

Personaliza [armory.yml](src/main/resources/armory.yml) y ejecuta `/ie per-reload armor-sets`. Usa `enabled: false` en un conjunto para retirarlo o dentro de `recipe` y `shard-recipe` para retirar solo esa receta. La receta de un conjunto cobra por pieza. Cada receta admite un ingrediente, de 1 a 256 unidades y de 0 a 1.000 niveles. En `pieces.chestplate` se admite `ELYTRA`. Cada bono admite `pieces` de 1 a 4 y `exact: true` para exigir justo esa cantidad. Los poderes usan `hit`, `hurt` o `mine`, porcentaje de 1 a 100 y tiempos en segundos. La recarga rechaza rutas circulares y mantiene la biblioteca activa si la nueva falla.

Paper puede notificar cambios de armadura para el tick siguiente. La revisión de seguridad reparte los jugadores a lo largo de 20 ticks. Se retiran los atributos al desequipar, morir o apagar el módulo. Los efectos de poción concedidos duran hasta su vencimiento. Esta armería tiene sus propios identificadores y archivo. `armor-sets.yml` y las piezas de la armería anterior no se convierten automáticamente.

## Encantamientos personalizados

### Reservar encantamientos para premios

Edita las claves existentes de `config.yml` sin duplicar la sección. Este ejemplo reserva dos encantamientos y permite comprar libros y forjarlos, con el reciclaje desactivado.

```yaml
custom-enchant-acquisition:
  blacklist: [viper, revive]
workshop:
  shop-enabled: true
  forge-enabled: true
  recycling-enabled: false
```

Usa `/ie per-reload custom-enchantments` y revisa `/ie enchant help`. Las entradas exclusivas siguen visibles e identificadas. La lista se aplica a todos los niveles. Quedan fuera de la mesa, los bibliotecarios (incluidas las ofertas antiguas del plugin), los libros sellados, la forja y el pergamino de extracción. Una rareza vacía desaparece de la tienda. Si ya tenías un libro sellado de esa rareza, lo conservas.

- `blacklist: []` permite todo. `blacklist: ['*']` reserva todo. Un formato de lista inválido suspende la adquisición pública. Revisa los avisos sobre IDs desconocidos en consola.
- Para un premio, usa `/ie enchant give Steve book viper 2` desde consola o con `ie.*`. El jugador puede aplicar y transferir el libro. Los efectos y objetos existentes siguen activos. La lista controla las fuentes del plugin y no impide intercambios, regalos externos ni la edición administrativa.
- Para retirar por completo un efecto, usa `enabled: false` en su entrada de `custom-enchantments.yml`. Para retirarlo solo de las ventas, se puede quitar la oferta de su rareza poniendo su `price` a 0. Esto afecta a toda esa rareza.

### Taller y progresión

Con `ie.workshop` (por defecto), abre `/ie enchant`. La tienda cobra niveles de experiencia. Los libros sellados y el polvo misterioso se abren con clic derecho al aire. Las tasas se sortean dentro de los rangos de la rareza al revelar el libro. Configura los precios y rangos en [workshop](src/main/resources/config.yml). Las cinco rarezas de fábrica cuestan 3, 6, 10, 16 y 24 niveles.

- **Forja.** Lleva un libro del mismo ID y nivel en cada mano. Confirma para crear uno del nivel siguiente con el mejor éxito y el menor riesgo de ambos. El precio es el nivel resultante multiplicado por `forge-per-level`.
- **Reciclaje.** La confirmación destruye el objeto o libro de la mano principal. Recibes polvo misterioso y puntos de XP según la suma de niveles del catálogo, hasta 64 niveles contabilizados por objeto. `recycling-xp` fija los puntos por nivel.
- **Capacidad.** `custom-enchant-display.max-per-item` vale 4 en instalaciones nuevas. `workshop.extra-slots` permite 4 ranuras adicionales. Si conservas un límite de 0, tendrás capacidad ilimitada y el cristal carecerá de uso.
- **Activación.** En el catálogo v7, `activation: [25, 28, 31]` representa el porcentaje de activación en cada uno de tres niveles después de cumplir las condiciones. Si se omite, la activación es del 100 % tras las condiciones. Para un mismo evento de equipo se evalúa una vez el nivel más alto de cada encantamiento. La muerte procesa las piezas por separado y los eventos sobre un objeto concreto usan ese objeto. Un activador alternativo comparte la espera del principal.

### Libros, fichas, polvo y protectores

Prueba `/ie enchant book blood_pact 2` o `/ie enchant give Steve sealed_rare`. Usa `sealed_common`, `sealed_uncommon`, `sealed_rare`, `sealed_epic` y `sealed_legendary` para los libros sellados. Aplica los consumibles con el cursor en el inventario personal sobre una única pieza o ficha.

| Suministro de `/ie enchant` | Uso |
| --- | --- |
| `powder` | Aumenta el éxito del libro hasta el 100 %. |
| `safety` | Reduce el porcentaje de destrucción si falla. |
| `reroll` | Vuelve a sortear ambas cifras dentro de la rareza. Puede empeorar el libro. |
| `protector` | Se aplica al equipo y gasta una carga cuando evita su destrucción. |
| `slot` | Añade una ranura al equipo. |
| `extract` | Retira un encantamiento público aleatorio y entrega un libro de ese nivel con nuevas tasas. Requiere espacio libre. |
| `mystery` | Da polvo de éxito, estabilidad o ceniza. |

**Riesgo en instalaciones nuevas.** `custom-enchant-acquisition.inventory.destruction-mode: item` permite perder el equipo. Si prefieres que solo se gaste la ficha, conserva o elige `enchantment`. Revisa esta clave antes de abrir el taller.

- Configura el material, la probabilidad y los métodos de cada encantamiento dentro de su entrada en custom-enchantments.yml. Ejemplo de sección para añadir dentro de blood_pact:

```yaml
token:
  material: EMERALD
  color: "&c"
  success-percent: 65
  destruction-percent: 15
  methods: [right, hands, anvil]
```

En config.yml, el bloque `custom-enchant-acquisition` controla los métodos globales. `right` y `left` son clics en inventario. `hands` usa clic derecho al aire agachado con la ficha en mano principal y el equipo en la secundaria. `anvil` usa el yunque. Ejecuta `/ie rules reload` después de editar. Las fichas emitidas conservan sus tasas y su material. La identidad se lee de los datos del objeto y permite seguir usando libros antiguos del plugin.

En 2.5.0 el catálogo v5 añade 41 encantamientos. Al cargar un catálogo v4 se guarda una copia catalog-pre-v5-*.bak y solo se añaden identificadores nuevos que falten. Se mantienen los cambios locales y las bajas anteriores. Cada entrada nueva admite `enabled: false` y `description`. Usa `/ie rules reload` y `/ie rules errors` tras editar el YAML. FISH_CATCH se activa al recoger una captura y FISH_HOOK al enganchar una entidad.

En 2.3.0 el catálogo muestra el nombre gris y el nivel en números romanos al principio del lore. El nivel único se omite. Los efectos siguen dependiendo de los datos persistentes del objeto y del motor de reglas. El brillo respeta una preferencia explícita previa.

- Usa `/ie tag enchant blood_pact 2` con una espada y `/ie tag enchant blood_pact 0` para quitarlo. TAB sugiere IDs y niveles.
- Añade `conflicts: [ember_edge]` dentro de `blood_pact` en custom-enchantments.yml para impedir que se apliquen juntos en cualquier orden.
- En config.yml, `custom-enchant-display.max-per-item` limita encantamientos del catálogo (0 sin límite). En esa sección puedes cambiar `roman`, `glint` y `enabled`.
- Tras `/ie rules reload`, usa `/ie tag refresh` con el objeto antiguo en la mano. Los cambios de aspecto no recorren inventarios. Los límites y conflictos se validan en nuevas aplicaciones. Para quitar la presentación antes de apagar el módulo, desactiva la visualización y actualiza los objetos.

Sostén un objeto y abre `/ie enchant help`. En **Para tu objeto** puedes consultar niveles actuales, mejoras, tiempos de espera y conflictos del catálogo para ese material. La consulta es pública y de solo lectura. Las categorías permiten comparar los tipos de equipo sin tenerlos a mano.

1. Activa `modules.custom-enchantments: true` y ejecuta `/ie reload`. Deja `modules.triggers: true` para ejecutarlos.
2. Abre **`/ie edit` → Encantamientos custom → Catálogo de encantamientos**. El menú muestra las opciones compatibles con el material y los encantamientos ya aplicados.
3. Elige el nivel o quita uno existente. También puedes ejecutar `/ie tag enchant <id> <nivel>` con el ítem en la mano. El nivel `0` elimina la etiqueta. `/ie tag info` muestra las etiquetas instaladas.

El [catálogo configurable](src/main/resources/custom-enchantments.yml) define los nombres, materiales, ranuras, activadores, probabilidades, cooldowns y niveles. Cada entrada acepta hasta 16 niveles consecutivos desde el nivel 1. Usa `enabled: false` para desactivar una entrada, `/ie rules reload` para recargar y `/ie rules errors` para revisar entradas inválidas.

<details>
<summary>Ver los 100 encantamientos y sus identificadores</summary>

| Encantamiento | ID | Rareza base | Niveles | Efecto |
| --- | --- | --- | ---: | --- |
| **Pacto de sangre** | `blood_pact` | Raro | 3 | Cura al golpear cuerpo a cuerpo con una espada. |
| **Filo de brasas** | `ember_edge` | Poco común | 3 | Incendia al objetivo con golpes de espada. |
| **Guardia férrea** | `iron_ward` | Raro | 3 | El peto reduce el daño recibido en combate. |
| **Paso veloz** | `swiftstep` | Raro | 2 | Las botas dan velocidad al esprintar. |
| **Enfoque minero** | `miner_focus` | Poco común | 3 | El pico da prisa al romper bloques. |
| **Fortuna de la experiencia** | `fortune_xp` | Raro | 3 | Multiplica la XP obtenida al minar o matar. |
| **Pacto del nigromante** | `necromancer` | Épico | 1 | Puede invocar un esqueleto o zombi contra una criatura atacante. |
| **Quebramontañas** | `tunneler` | Épico | 4 | Excava planos de 3×3 a 6×6 y recoge menas y bloques compatibles con la herramienta. |
| **Pulso de la veta** | `veinminer` | Épico | 4 | Extrae menas conectadas del mismo mineral con un pico. |
| **Lluvia de filos** | `multishot` | Legendario | 4 | Añade flechas no recuperables al usar arco, ballesta o tridente. |
| **Centinelas de acero** | `steel_guardians` | Legendario | 1 | Puede invocar un gólem contra una criatura atacante. |
| **Flecha del vacío** | `end_arrow` | Épico | 1 | Teletransporta a un lugar seguro cerca del impacto de la flecha. |
| **Salto del cometa** | `hare` | Poco común | 3 | Las botas dan Salto I–III. |
| **Senda de la caldera** | `magma_step` | Épico | 2 | Solidifica temporalmente lava expuesta y magma bajo las botas. |
| **Quebracristales** | `glass_shatter` | Común | 1 | Rompe al instante cristal y paneles con un pico. |
| **Titán del bosque** | `tree_feller` | Épico | 4 | Tala troncos conectados del mismo tipo con un hacha. |
| **Imán del saqueador** | `auto_collect` | Raro | 1 | Envía los drops al inventario y deja el sobrante en el suelo. |
| **Flecha Cataclismo** | `blast_arrow` | Épico | 1 | Explota al impactar y daña a entidades cercanas. |
| **Anzuelo de Hidra** | `toxic_hook` | Poco común | 3 | Envenena al jugador enganchado con la caña. |
| **Anzuelo del Averno** | `ember_hook` | Poco común | 3 | Incendia al jugador enganchado con la caña. |
| **Aguijón Esmeralda** | `poison_arrow` | Poco común | 1 | Envenena al objetivo al impactar. |
| **Colmillo de Víbora** | `viper` | Poco común | 3 | Puede envenenar con golpes de espada. |
| **Filo del Invierno Eterno** | `frostblade` | Raro | 3 | Puede congelar y ralentizar con golpes de espada. |
| **Corte del Eclipse** | `blindblade` | Poco común | 3 | Puede cegar con golpes de espada. |
| **Proyectil del Ocaso** | `blind_arrow` | Poco común | 1 | Da a la flecha una posibilidad de cegar al impactar. |
| **Veredicto del Trueno** | `thunderblade` | Raro | 3 | Puede mostrar un rayo y añadir daño al golpe de espada. |
| **Cisma del Caos** | `disorder` | Épico | 1 | Puede desordenar la barra rápida del rival. |
| **Ladrón de Corazas** | `disarmer` | Legendario | 1 | Puede mover una pieza de armadura del rival a su inventario si tiene espacio. |
| **Forja del Sol** | `autocook` | Raro | 1 | Funde drops con receta de horno y respeta Toque de Seda. |
| **Acero de la Marchitez** | `venom_blade` | Épico | 3 | Puede aplicar Wither con golpes de espada. |
| **Arco de la Marchitez** | `venom_bow` | Épico | 1 | Da a la flecha una posibilidad de aplicar Wither. |
| **Forja Demoníaca** | `demon_reforged` | Épico | 3 | Puede reparar la espada al matar a otro jugador. |
| **Último Latido** | `ultimate_life` | Raro | 3 | Puede reparar el equipo al recibir daño de durabilidad que lo rompería. |
| **Tributo al Vacío** | `binding` | Común | 1 | Puede hacer desaparecer el ítem equipado al morir. |
| **Segador de Coronas** | `beheading` | Raro | 1 | Puede soltar la cabeza de un enemigo compatible al matarlo. |
| **Furia del Titán** | `berserker` | Raro | 3 | Puede otorgar fuerza al golpear a un jugador con un hacha. |
| **Égida del Viento** | `aegis` | Común | 3 | Puede otorgar velocidad al sufrir daño por caída. |
| **Gravedad del Abismo** | `mob_pull` | Común | 3 | Atrae hacia ti a la criatura golpeada. |
| **Nova de Cacería** | `mob_nova` | Raro | 3 | Daña a criaturas cercanas en un radio que sube con el nivel. |
| **Escudo de Adamantio** | `sword_ward` | Épico | 4 | Reduce el daño de espadas enemigas un 2 % por nivel. |
| **Paso Fantasma** | `arrow_dodge` | Épico | 1 | Puede evitar el daño de una flecha enemiga. |
| **Pacto de la Mella** | `weapon_sacrifice` | Poco común | 3 | Repara la espada dañada a cambio de reducir el daño del golpe. |
| **Marca Carmesí** | `bleed` | Raro | 3 | Puede causar sangrado mediante tres pulsos de daño. |
| **Siembra de la Aurora** | `carrot_planter` | Común | 1 | Planta zanahorias en 3×3 con un azadón y clic derecho al agacharse. |
| **Piel del Coloso** | `damage_guard` | Poco común | 3 | Puede reducir el daño recibido. |
| **Ruina del Duelo** | `player_nova` | Épico | 3 | Daña a jugadores cercanos en un radio que sube con el nivel. |
| **Vértigo del Vacío** | `nausea` | Poco común | 3 | Puede aplicar náuseas a un jugador golpeado. |
| **Cólera del Vendaval** | `air_launch` | Raro | 3 | Puede lanzar a un atacante al aire. |
| **Perdición del End** | `ender_slayer` | Común | 3 | Aumenta el daño de espada a endermen y al dragón del End. |
| **Purga de la Luz** | `cleanse` | Raro | 1 | Puede eliminar efectos de poción negativos. |
| **Legión de la Mecha** | `creeper_guard` | Legendario | 1 | Puede invocar un creeper guardián cuando un ataque te deja cerca de morir. |
| **Bendición de la Lluvia** | `extinguish` | Común | 1 | Puede apagar al jugador si está en llamas. |
| **Estela de Supernova** | `rocket_boost` | Raro | 3 | Puede aumentar el impulso de cohetes al planear con élitros. |
| **Venganza de Salamandra** | `retaliation_fire` | Poco común | 3 | La armadura puede incendiar al atacante. |
| **Cazador de Medianoche** | `night_hunter` | Poco común | 3 | Aumenta el daño de espada a criaturas durante la noche. |
| **Espejo del Némesis** | `reflect` | Legendario | 3 | Puede cancelar el golpe y devolver daño aumentado al atacante. |
| **Renacer del Fénix** | `revive` | Legendario | 3 | La armadura puede evitar un golpe letal y recuperar salud. |
| **Alas del Vendaval** | `glide_boost` | Épico | 3 | Impulsa los élitros con clic derecho mientras planeas. |
| **Sentencia Final** | `critical_finish` | Legendario | 1 | Puede infligir un golpe de remate a un objetivo con menos de 5 puntos de vida. |
| **Pulmón de coral** | `tide_lung` | Poco común | 1 | Respira bajo el agua al sumergirte. |
| **Pupila de cuarzo** | `cave_sight` | Poco común | 1 | Visión nocturna por debajo de Y 48. |
| **Estela de delfín** | `reef_runner` | Épico | 1 | Nada más rápido bajo el agua. |
| **Paso de lluvia** | `rain_stride` | Común | 1 | Gana velocidad al correr con lluvia. |
| **Velo lunar** | `midnight_veil` | Legendario | 1 | Invisibilidad al agacharte de noche. |
| **Alforjas** | `trail_rations` | Raro | 3 | Recupera comida si tienes 8 puntos o menos. |
| **Sol de primavera** | `sun_mender` | Épico | 3 | Recupera vida de día con hambre llena. |
| **Veta profunda** | `deep_focus` | Poco común | 1 | Prisa minera al excavar bajo Y 0. |
| **Cumbre** | `high_wind` | Raro | 1 | Caída lenta al agacharte sobre Y 110. |
| **Coraza sísmica** | `blast_shell` | Raro | 3 | Reduce daño de explosiones. |
| **Piel polar** | `snow_hide` | Raro | 3 | Reduce daño por congelación. |
| **Suela volcánica** | `lava_tread` | Raro | 3 | Reduce daño por lava. |
| **Pluma de nube** | `soft_landing` | Raro | 3 | Reduce daño de caída. |
| **Última burbuja** | `last_breath` | Raro | 3 | Reduce daño por ahogamiento. |
| **Quilla aérea** | `wing_brace` | Raro | 3 | Reduce daño al chocar en vuelo. |
| **Pararrayos** | `storm_ground` | Raro | 3 | Reduce daño por rayos. |
| **Cortina de humo** | `smoke_escape` | Épico | 3 | Al recibir daño con poca vida te vuelves invisible. |
| **Escamas ígneas** | `ember_skin` | Épico | 3 | Resistencia al fuego al sufrir quemaduras. |
| **Evasión** | `arrow_rush` | Raro | 3 | Acelera al recibir un proyectil. |
| **Último bastión** | `last_stand` | Legendario | 3 | Resistencia al recibir un golpe con poca vida. |
| **Espina marchita** | `thorn_curse` | Raro | 3 | 20 % de debilitar al atacante cuerpo a cuerpo. |
| **Sangría vital** | `drain_edge` | Legendario | 3 | Recupera un porcentaje del daño infligido. |
| **Colmillo voraz** | `hunger_fang` | Raro | 3 | 15 % de causar hambre a otro jugador. |
| **Putrefacción** | `soul_rot` | Épico | 3 | 12 % de aplicar Wither en combate. |
| **Marca de caza** | `expose` | Poco común | 3 | Ilumina brevemente al objetivo golpeado. |
| **Golpe de plomo** | `heavy_blow` | Raro | 3 | 20 % de causar fatiga minera. |
| **Cazador infernal** | `nether_hunt` | Poco común | 3 | Más daño a blazes, piglins y cubos de magma. |
| **Astilla ósea** | `bone_split` | Poco común | 3 | Más daño a esqueletos y variantes. |
| **Azote abisal** | `ocean_hunt` | Poco común | 3 | Más daño cuerpo a cuerpo a guardianes y ahogados. |
| **Fin del asedio** | `raid_breaker` | Poco común | 3 | Más daño contra invasores de aldeas. |
| **Sabio de almas** | `soul_scholar` | Épico | 3 | Aumenta la experiencia de criaturas abatidas. |
| **Festín de batalla** | `battle_meal` | Poco común | 3 | Recupera comida tras una baja. |
| **Persecución** | `pursuit` | Raro | 3 | Gana velocidad tras una baja de jugador. |
| **Segundo aliento** | `second_wind` | Épico | 3 | Regeneración al abatir una criatura. |
| **Sabiduría del río** | `angler_wisdom` | Poco común | 3 | Multiplica la experiencia al pescar. |
| **Pesca fresca** | `fresh_catch` | Común | 3 | Recupera comida con cada captura. |
| **Anzuelo glacial** | `ice_hook` | Raro | 3 | Ralentiza a la criatura enganchada. |
| **Segador veloz** | `harvest_step` | Común | 3 | Velocidad al cosechar cultivos maduros. |
| **Pan del campo** | `harvest_meal` | Poco común | 3 | 15 % de recuperar comida al cosechar. |
| **Tormenta de arena** | `sand_storm` | Común | 3 | Prisa al excavar arena o grava. |
| **Geoda protectora** | `crystal_guard` | Épico | 3 | Absorción al extraer diamante o esmeralda. |

</details>

Los encantamientos usan etiquetas persistentes del plugin. El catálogo toma como referencia la organización por niveles, equipo y eventos de [ExcellentEnchants](https://github.com/nulli0n/ExcellentEnchants-spigot).

## Adquisición, libros y rarezas

Mesa y bibliotecarios se activan por separado. Coloca estos ajustes en `plugins/UltimateItemsEditor/config.yml` y ejecuta `/ie rules reload`. Si el módulo de encantamientos estaba desactivado, actívalo y usa `/ie reload` primero.

```yaml
custom-enchant-acquisition:
  table:
    enabled: false
    chance-percent: 20
    rarity-weights: {common: 60, uncommon: 30, rare: 12, epic: 4, legendary: 1}
  villagers:
    enabled: false
    chance-percent: 20
    rarity-weights: {common: 45, uncommon: 27, rare: 15, epic: 7, legendary: 2}
  inventory:
    enabled: true
    success-percent: 70
    destruction-percent: 30
    destruction-mode: enchantment
  anvil:
    enabled: true
    base-level-cost: 3
```

### Mesa y bibliotecarios

- **Mesa:** un encantamiento vanilla exitoso puede añadir un encantamiento custom compatible. El ítem conserva sus encantamientos vanilla y la mesa cobra el lapislázuli y la experiencia habituales. Las tres ofertas limitan el nivel custom a I, II o III respectivamente.
- **Bibliotecarios:** al generar una nueva oferta de libro encantado, el plugin puede sustituirla por un libro custom y conserva los ingredientes, las existencias y la mecánica de precios de la oferta original. El nivel del aldeano limita el del libro. Desactivar la opción bloquea la compra de libros custom ya ofertados mientras la integración esté cargada. Los libros comprados siguen disponibles para aplicar.

### Aplicar un libro

**Inventario:** abre tu inventario personal, toma el libro con el cursor y haz **clic derecho** sobre un único ítem compatible. Un libro incompatible o de nivel igual o inferior se conserva.

| Resultado | Qué ocurre |
| --- | --- |
| Éxito | Se aplica el encantamiento y se consume el libro. |
| Destrucción en modo `enchantment` | Se destruye el libro y conservas el ítem con sus encantamientos anteriores. |
| Destrucción en modo `item` | Se gasta la ficha. Si hay protector, conserva el objeto y gasta una carga. Sin cargas, se destruye el objeto. |
| Fallo sin destrucción | Se gasta la ficha y conservas el objeto. Se produce cuando fallan ambas tiradas. |

Primero se sortea el éxito. Solo tras un fallo se usa el porcentaje de destrucción. Con un 70 % de éxito y un 30 % de destrucción condicional en modo `item`, hay un 9 % de riesgo para el equipo sin proteger y un 21 % de fallo normal. El yunque consume los niveles del intento válido.

**Dos manos:** lleva la ficha en la mano principal y el equipo en la secundaria. Agáchate y haz clic derecho al aire.

**Yunque:** coloca el equipo a la izquierda y la ficha a la derecha. Haz un clic normal en la vista previa con el cursor vacío. La vista previa muestra el resultado si sale éxito. El intento consume una ficha y cobra el coste base más el nivel de la ficha menos uno y la penalización por trabajos previos. El yunque aplica las mismas probabilidades que los otros métodos.

### Crear un encantamiento propio

Añade este ejemplo **dentro de `enchantments`** en `custom-enchantments.yml`. Usa espacios para la sangría y un ID distinto para cada entrada.

```yaml
  chispa_de_prueba:
    name: "Chispa de prueba"
    description: "Prende fuego al objetivo con una espada de hierro."
    rarity: uncommon
    trigger: ATTACK
    slots: hand
    materials: [IRON_SWORD]
    cooldown: 4s
    conditions:
      - melee: true
      - target-player: false
    token:
      material: EMERALD
      color: "&6"
      success-percent: 75
      destruction-percent: 10
      methods: [right, hands, anvil]
    levels:
      '1': [{ignite: 2s}]
      '2': [{ignite: 4s}]
```

1. Ejecuta `/ie rules reload` y consulta `/ie rules errors`.
2. Sostén una espada de hierro, usa `/ie tag enchant chispa_de_prueba 1` y golpea a una criatura.
3. Usa `/ie enchant book chispa_de_prueba 2` para probar la entrega y los métodos de aplicación.

`materials` describe el equipo compatible. `token.material` describe la ficha que lleva el jugador. Guarda los niveles consecutivos desde `'1'` hasta un máximo de 16. `conflicts` acepta una lista de IDs y bloquea la aplicación en ambos sentidos. `custom-enchant-display.max-per-item` limita los encantamientos del catálogo por objeto.

Los porcentajes se guardan en la ficha al generarla. Cambiar el YAML afecta las fichas nuevas. Los métodos permitidos se comprueban con la configuración activa y deben estar habilitados globalmente y en `token.methods`, si declaras esa lista. Si cambias los métodos, los textos de fichas anteriores pueden mostrar las instrucciones originales.

### Rareza por encantamiento y nivel

En `custom-enchantments.yml`, cada entrada define `rarity` y puede especificar valores distintos con `level-rarities`:

```yaml
# Dentro de una entrada de enchantments con esos niveles definidos
rarity: rare
level-rarities:
  '2': epic
  '3': legendary
```

Las rarezas válidas son `common`, `uncommon`, `rare`, `epic` y `legendary`. Los niveles sin valor propio heredan la rareza del encantamiento. Después de superar la probabilidad de adquisición, cada fuente sortea primero el encantamiento según su rareza y luego el nivel según su propio peso. Los pesos son relativos a las opciones elegibles y **0** excluye esa rareza de la fuente. La rareza se muestra en el editor y en los libros de nueva generación.

## Rendimiento

- Las reglas se indexan por evento e ID. El motor filtra por ranura y material antes de leer los metadatos y reutiliza etiquetas ya interpretadas.
- Los efectos opcionales costosos, como explosiones, daño de área, invocaciones, proyectiles extra y cambios de terreno, comparten una cola y un presupuesto por tick. Los efectos pendientes pueden caducar bajo saturación. `/ie rules stats` muestra cuántos se descartaron.
- Las reglas periódicas distribuyen los jugadores entre varios ticks del intervalo. La excavación tiene su propio presupuesto de **24 candidatos o 2 ms por tick** de forma predeterminada. Se comprueba el tiempo entre candidatos, por lo que un evento costoso puede superar el presupuesto. Omite chunks descargados y usa los eventos normales de rotura. Agáchate para minar un solo bloque.
- La extracción de vetas tiene un límite de 48 bloques adicionales y la tala de 96. Las explosiones de flechas y creepers guardianes afectan a entidades. El daño de área está limitado a ocho objetivos cercanos y evita encadenar más efectos de combate del catálogo.
- El gestor conserva los ítems guardados en memoria y escribe las operaciones de guardado y borrado en segundo plano.

| Opción en `enchantment-performance` | Predeterminado | Qué ajusta |
| --- | --- | --- |
| `mining-per-tick` | `24` | Candidatos de excavación por tick entre todos los jugadores, de 1 a 96. |
| `mining-micros` | `2000` | Tiempo objetivo de excavación por tick en microsegundos, de 250 a 10000. |
| `drops-per-tick` | `256` | Entidades en un lote de recogida y fundición, de 16 a 2048. El exceso sigue en el mundo. |
| `work-per-tick` | `64` | Presupuesto ponderado de trabajo por tick. Acepta 32–256. |
| `max-queued-effects` | `256` | Capacidad de la cola. Acepta 16–1024. |
| `periodic-spread-ticks` | `8` | Ticks en los que se reparten las comprobaciones. Acepta 1–20, hasta el intervalo base. |

Autorecogida y Autofundición usan una sola tarea para el lote de eventos. Se conservan las cantidades, las restricciones de propietario y los objetos personalizados. Al llegar al límite, el plugin deja los drops de ese evento sin tocar. En `/ie status`, los descartes suman operaciones omitidas por límites, caducidad de efectos o errores de entrega. El contador se reinicia al cargar el catálogo. Comprueba también `/ie textures status` para ver los archivos rechazados. El tiempo del paquete corresponde a la compilación en segundo plano.

Recarga con `/ie rules reload`. Los límites controlan el trabajo programado por el plugin. El impacto en MSPT depende del equipo, la población y los demás plugins.

## Consumibles, habilidades y reglas

### Consumibles

En **Consumibles → Crear premio rápido**, elige el ID y el comando de recompensa. Añade un mensaje y activa o quita
sonido y partículas. El premio se guarda en una sola operación cuando su configuración es válida. Abre **Comando
para tiendas y cajas** para ver el comando de entrega. Por consola también puedes crearlo desde un material:

```text
/ie consumable quick llave_vip PAPER say %player% canjeó su premio
/ie consumable give llave_vip Steve 1
```

El comando `give` admite un jugador y una cantidad. Las tiendas, cajas o misiones que ejecutan comandos de consola
pueden usarlo con el placeholder de jugador que defina ese plugin. En el premio, `%player%` se sustituye por el jugador
que lo canjea. Los integradores Java pueden consultar `ConsumableRewards` en Bukkit ServicesManager y pedir un ítem
etiquetado mediante `createItem(id)`. La API no requiere MythicMobs. Para limitar la activación a posiciones de la
barra rápida, añade `hotbar-slot: [1, 2]` a las condiciones YAML. Las posiciones van de 1 a 9.

Desde el gestor de consumibles puedes elegir el clic de activación, la cantidad gastada y el cooldown, y añadir o eliminar condiciones y acciones. Puedes editar texto y comandos desde el chat. La entrada de comandos en la GUI se escribe sin la barra inicial.

```text
/ie consumable create recompensa
/ie consumable addcmd recompensa say %player% ha usado una recompensa
/ie consumable addaction recompensa title &6Recompensa
/ie consumable addaction recompensa particle happy_villager
/ie consumable set recompensa cooldown 2s
/ie consumable give recompensa Steve 5
```

El consumible ejecuta sus comandos y luego sus acciones, en orden. Si una ejecución síncrona falla antes del primer comando despachado, devuelve el ítem. Si ya despachó un comando, el ítem permanece consumido para evitar repetir una recompensa. `/ie consumable info <id>` muestra los índices de las acciones y los comandos.

### Ítems y habilidades

En **Comportamiento → Ítems personalizados**, crea una definición y añade habilidades con activadores y cooldowns propios. Puedes añadir o quitar condiciones, comandos y efectos. Si quitas la última acción de una habilidad, queda desactivada hasta que añadas otra y vuelvas a habilitarla. El icono de cofre entrega una copia configurada.

```text
/ie customitem create espada_ardiente
/ie customitem skill add espada_ardiente fuego ATTACK ignite 4s
/ie customitem skill condition espada_ardiente fuego target-player false
/ie customitem skill action espada_ardiente fuego actionbar &6Llama activada
/ie customitem skill set espada_ardiente fuego cooldown 3s
/ie customitem give espada_ardiente Steve 1
```

### Personalizar una definición sin rehacerla

`/ie customitem style <id> <campo> <valor>` cambia el modelo de las próximas entregas. Conserva las habilidades, el material y las etiquetas. Las copias ya entregadas mantienen su aspecto. Las plantillas del editor siguen usando `/ie template apply` y `/ie template reset`.

| Campo | Valor |
| --- | --- |
| `name` | Texto con colores o `reset` para quitar el nombre |
| `lore-add` y `lore-remove` | Texto de una línea nueva o posición de una línea existente, empezando en 1 |
| `unbreakable` y `hide-attributes` | `true` o `false` |
| `glint` | `true`, `false` o `reset` para volver al comportamiento automático en API moderna |
| `leather-color` | Color RGB de seis dígitos como `#00D8CE` para armadura de cuero |

Ejemplo con un objeto en la mano principal

```text
/ie customitem create aleta
/ie customitem style aleta name &bAleta de arrecife
/ie customitem style aleta lore-add &7Clic derecho bajo el agua para impulsarte
/ie customitem style aleta glint true
/ie customitem skill add aleta bucear INTERACT dash 1.2
/ie customitem skill condition aleta bucear click right
/ie customitem skill condition aleta bucear in-water true
/ie customitem skill action aleta bucear air 100
/ie customitem skill set aleta bucear cooldown 6s
/ie customitem give aleta Steve 1
```

| Acción | Parámetro y efecto |
| --- | --- |
| `dash` | Impulso de 0.1 a 2.5 en la dirección de la mirada con límite vertical. No funciona en vehículo o planeando. |
| `air` y `thaw` | De 1 a 1200 ticks de aire recuperado o de congelación retirada. |
| `cleanse` | Elimina un efecto específico del portador, por ejemplo `poison`. |
| `extinguish` | Apaga el fuego de `self` o `target`. |
| `experience` | Entrega entre 1 y 10.000 puntos de experiencia. Usa condiciones y tiempo de espera para controlar la economía. |

Las condiciones nuevas son `weather` (`clear`, `rain` o `thunder`), `in-water` y `on-fire` (booleanos) y `target-health-below` (porcentaje de la vida máxima del objetivo). Se pueden usar por comando y en YAML.

### Habilidades contra MythicMobs

Con MythicMobs 5 instalado, reinicia el servidor para habilitar la integración opcional. Puedes apagarla con
`modules.mythicmobs: false` y `/ie rules reload`. Sin integración activa, `mythic-mob` devuelve falso
y la habilidad que lo exige queda inactiva. Las demás habilidades siguen funcionando.

En **Comportamiento → Ítems personalizados**, crea una habilidad con activador `ATTACK`. Añade la condición
**Objetivo MythicMobs** e introduce el ID interno definido en MythicMobs, por ejemplo `FrostGuardian`. Añade
**Robar vida al atacar** o **Congelar al atacar**. También puedes editar el archivo de la habilidad:

```yaml
skills:
  cazar_guardian:
    trigger: ATTACK
    slots: hand
    cooldown: 3s
    conditions:
      - mythic-mob: [FrostGuardian, IceBoss]
      - melee: true
    actions:
      - lifesteal: {percent: 25, max-heal: 4}
      - freeze-target: 2s
```

`melee: true` limita el ejemplo a golpes cuerpo a cuerpo. Los IDs se comparan sin distinguir mayúsculas y pueden
ir individualmente o en una lista. El robo de vida cura un porcentaje del daño final, con un máximo configurable
en puntos de salud. La congelación aplica hielo y lentitud intensa. Ambos efectos comprueban que el golpe no se
canceló y causó daño. Las consultas a MythicMobs se realizan solo cuando una regla necesita esa condición.

### Reglas y acciones

Los archivos de `rules/` vinculan reglas a `item: <id>` o `enchant: <id>`. Una regla sin vínculo aplica de forma general. Usa `slots` para seleccionar el equipo que puede activarla y `materials` para filtrar el material antes de leer sus etiquetas.

```yaml
rules:
  fuego_al_golpear:
    trigger: ATTACK
    item: espada_ardiente
    slots: hand
    cooldown: 3s
    conditions:
      - target-player: false
      - chance: 40
    actions:
      - ignite: 4s
      - actionbar: "&6Arde %target%"
      - sound: {sound: entity.blaze.shoot, volume: 1, pitch: 1}
      - particle: {particle: flame, count: 10}
```

- **Eventos:** `INTERACT`, `BLOCK_BREAK`, `BLOCK_DAMAGE`, `BLOCK_PLACE`, `FISH_HOOK`, `FISH_CATCH`, `ITEM_WEAR`, `CONSUME`, `DROP`, `SHOOT_BOW`, `THROW_TRIDENT`, `ATTACK`, `DEFEND`, `INJURY`, `FLIGHT_USE`, `KILL`, `DEATH`, `JOIN`, `QUIT` y `PERIODIC`.
- **Condiciones:** mundo, clic, ranura, estado del jugador, permiso, probabilidad, comparación de valores, datos del ítem y tipo de objetivo. Combina condiciones con `all`, `any` y `not`. Consulta los [ejemplos de reglas](src/main/resources/rules/examples.yml).
- **Acciones:** `message` para chat, `title` para título y subtítulo, `actionbar` para la barra rápida, `sound`, `particle`, `command`, `potion`, `damage`, `heal`, `feed`, `ignite`, `set-damage`, `cancel`, `set-cooldown`, `delay` e `if`. `target: self` actúa sobre el jugador y `target: target` sobre el objetivo del evento, si existe.
- **Duraciones y textos:** `5s`, `20t`, `2m` o `500ms`. Un número sin unidad representa segundos. Los textos y comandos admiten placeholders como `%player%`, `%target%`, `%level%` y `%cooldown%`.
- **Diagnóstico:** `/ie rules errors` muestra reglas inválidas. Las reglas con errores repetidos se desactivan según `triggers.max-rule-errors`. Por defecto, las reglas omiten los eventos que otros plugins cancelaron.

## Copias de seguridad y traslado

Con `ie.*` y `modules.saved-items: true` usa `/ie backup`, espera el mensaje de finalización y guarda el archivo `backups/<ID>.uie` fuera del servidor. Trata la copia como privada. Puede incluir ajustes y comandos. Úsala solo si conoces su procedencia y confías en ella.

| Operación | Resultado |
| --- | --- |
| `/ie backup` o `/ie backup create` | Crea una copia v2 con los objetos y archivos compatibles, incluso si solo hay definiciones. |
| `/ie backup items` | Exporta solo los objetos guardados y sus categorías. |
| `/ie backup list` | Muestra los identificadores de las copias disponibles. |
| `/ie backup verify <ID>` | Valida el contenedor, controles de integridad, tamaños y nombres. Muestra versión y cantidades. La interpretación de objetos Bukkit se hace al restaurar. |
| `/ie backup extract <ID>` | Extrae solo los archivos de apoyo en `backups/<ID>-files/` sin cargarlos ni reemplazar ficheros existentes. |
| `/ie restore <ID>` | Valida todos los objetos antes de importar por lotes. Conserva los que ya existen. Admite copias v1 y v2. |
| `/ie restore <ID> full` | También añade archivos de apoyo ausentes si la escritura de los objetos termina sin errores. Conserva los archivos existentes completos, incluso si solo les faltan algunas claves. |

**Traslado.** Copia el `.uie` en `plugins/UltimateItemsEditor/backups/` del destino. Verifica y extrae primero. Compara los ajustes ya generados en el servidor nuevo con los de la copia, sobre todo `config.yml`, `armory.yml`, `custom-enchantments.yml` y las plantillas. Usa `full` para incorporar archivos ausentes. Integra los cambios deseados en los archivos que decidiste conservar y ejecuta `/ie reload`. Comprueba `/ie list`, `/ie status` y `/ie customitem errors`. Si una escritura falla, revisa la consola y repite la operación. Los registros ya importados se omiten.

**Alcance.** Se incluyen las definiciones YAML de `customitems`, `consumables`, `rules`, `palettes`, `enchantsstyle` y `messages`, la configuración, los catálogos, las paletas raíz y las fuentes de modelos y texturas compatibles. Para omitir recursos gráficos usa `backups.include-textures: false`. No guarda inventarios de jugadores, mundos, paquetes compilados ni otras copias. Evita editar los archivos mientras se genera el respaldo.

**Compatibilidad.** En Paper con serialización nativa, los nuevos objetos, habilidades y consumibles guardan los datos nativos del ítem, incluida su versión. Para restaurarlos usa Paper compatible de la misma versión o superior. Spigot mantiene el formato Bukkit cuando no ofrece la API nativa. El plugin conserva el lector de objetos antiguos. No se convierte toda la colección al arrancar. Antes de actualizar, conserva una copia previa del directorio del plugin para poder volver a la versión anterior.

Los límites por copia son 100.000 objetos con 128 MiB de registros, más 4.096 archivos auxiliares con un máximo de 12 MiB por archivo y 64 MiB en total. El trabajo de disco y la compresión se hacen en segundo plano. Los objetos Bukkit se validan en el hilo del servidor por lotes. La integridad detecta corrupción accidental y no autentica al creador de la copia.

## Recarga del plugin

Usa `/ie reload` para releer la configuración, aplicar los interruptores de módulos, reconstruir los núcleos y limpiar las cachés. El comando indica qué núcleos se recargaron, cuáles están apagados, y los errores o avisos que detectó. Las copias y escrituras en curso conservan su estado. Si el almacenamiento está ocupado, la recarga completa se rechaza hasta que acabe la operación.

Usa `/ie per-reload <núcleo> [núcleo...]` para refrescar una parte concreta. También puedes separar IDs por comas. TAB muestra los nombres válidos. La recarga selectiva relee la configuración, pero los interruptores de módulos se aplican con `/ie reload`.

| Ejemplo | Resultado |
| --- | --- |
| `/ie per-reload consumables custom-items` | Recarga premios y habilidades. Conserva el catálogo y las reglas de archivos. |
| `/ie per-reload custom-enchantments rule-files` | Recarga el catálogo y las reglas de archivos. |
| `/ie per-reload saved-items memory` | Relee los objetos y limpia las cachés y pantallas. Los cooldowns permanecen activos. |
| `/ie per-reload textures` | Regenera el ZIP en segundo plano e informa de los modelos válidos y rechazados. |
| `/ie per-reload templates language` | Relee las plantillas, los estilos y los mensajes, que comparten el mismo servicio. |

Cuando el catálogo ya está activo y va a seguir activo, `/ie reload`, `/ie rules reload` y `/ie per-reload custom-enchantments` comprueban el YAML y sus reglas antes de desmontar el catálogo. Corrige el primer error indicado y repite la recarga. En la primera instalación, revisa `/ie status` por si el archivo contiene entradas rechazadas.

La recarga completa cierra las pantallas antiguas y cancela las solicitudes de entrada por chat. Usa `/ie reopen` para continuar un borrador cuando su módulo siga activo. Si otro plugin registra botones en la instancia del menú, debe volver a registrarlos tras una recarga completa.

`/ie version` muestra el software, la compilación real que devuelve el servidor, la versión API y Java.

## Comandos y permisos

El permiso administrativo es **`ie.*`**. `/ie`, `/uie` y `/itemeditor` son alias de `/ultimateitemseditor`.

| Comando | Función |
| --- | --- |
| `/ie textures reload`, `/ie textures status` | Regenerar el ZIP o consultar los modelos cargados y rechazados. |
| `/uiepack [off]` | Solicitar o retirar el paquete opcional. |
| `/ie status` | Consultar las colas de trabajo, errores, reglas suspendidas, paquete y objetos guardados. |
| `/ie enchant`, `/ie armor` | Taller y armería para jugadores. |
| `/ie enchant help` | Abrir la guía pública de equipo y encantamientos. |
| `/ie help`, `/ie version` | Consultar la ayuda y las versiones del plugin y del servidor. |
| `/ie modules [ID] [on\|off]` | Revisar módulos efectivos y guardar cambios que se aplican con `/ie reload`. |
| `/ie backup [create\|items\|list\|verify\|extract]`, `/ie restore <ID> [full]` | Exportar, listar copias o registrar objetos de un archivo .uie. |
| `/ie enchant book <id> <nivel>`, `/ie enchant powder`, `/ie enchant protector` | Recibir una ficha, polvo o protector en el inventario propio. |
| `/ie edit`, `/ie reopen` | Abrir el editor o reabrir el último ítem. |
| `/ie save <nombre>`, `/ie get <nombre>`, `/ie delete <nombre>` | Abrir el selector de guardado, obtener o borrar una entrada. |
| `/ie give <jugador> <ítem> <cantidad>` | Entregar un ítem guardado. |
| `/ie manage`, `/ie list [plain]` | Abrir el gestor o listar los ítems guardados. |
| `/ie template [apply\|reset\|list\|inspect\|reload]` | Configurar plantillas para el ítem o consultar las disponibles. |
| `/ie language [idioma]` | Consultar o cambiar el idioma. |
| `/ie rules <list\|info\|reload\|errors\|stats>` | Gestionar reglas, recargar la configuración y consultar el rendimiento. |
| `/ie tag item <id>`, `/ie tag item clear` | Asignar o quitar el ID de comportamiento del ítem sostenido. |
| `/ie tag enchant <id> <nivel>` | Aplicar el nivel directamente. El nivel 0 elimina el encantamiento. |
| `/ie tag info`, `/ie tag refresh` | Consultar las etiquetas o regenerar las líneas de encantamientos del objeto. |
| `/ie consumable <subcomando>` | Crear, editar, entregar o administrar consumibles. |
| `/ie customitem <subcomando>` | Crear, editar, entregar o administrar ítems con habilidades. También `/ie citem`. |

## Archivos y estilos

Las rutas de esta tabla son relativas a `plugins/UltimateItemsEditor/`.

| Ruta | Contenido |
| --- | --- |
| `config.yml` | Módulos, idioma, categorías de ítems, plantillas, adquisición y rendimiento. |
| `custom-enchantments.yml` | Catálogo, rarezas, niveles y efectos. |
| `armory.yml` | Conjuntos, atributos, poderes, rangos y costes de fabricación. |
| `rules/*.yml` | Reglas adicionales para eventos. |
| `consumables/<id>.yml`, `customitems/<id>.yml` | Definiciones de consumibles e ítems con habilidades. |
| `backups/*.uie` | Copias exportadas por `/ie backup`. |
| `items/` | Ítems guardados desde el editor y los comandos. |
| `palettes.yml`, `palettes/*.yml` | Plantillas, prefijos, encabezados, pies de lore e iconos. |
| `enchantsstyle/vanilla.yml`, `enchantsstyle/custom.yml`, `enchantsstyle/attributes.yml` | Formatos y orden de encantamientos y atributos. |
| `messages/<idioma>.yml` | Mensajes y textos de plantillas. |

Las plantillas pueden conservar el lore original según `keep-item-lore`. Volver a aplicar una plantilla reemplaza sus líneas generadas. `/ie template reset` recupera el estilo original almacenado. Los formatos incluyen `&c`, `&#RRGGBB`, `<bold>`, gradientes y arcoíris. Para añadir un idioma, copia un archivo de `messages/`, tradúcelo y selecciónalo con `/ie language <idioma>`.

## Solución de problemas

| Síntoma | Qué revisar |
| --- | --- |
| El comando abre otro plugin | Prueba `/ultimateitemseditor` y comprueba si hay otro JAR que registra `/ie`. |
| Falta una pestaña | Comprueba sus dependencias con `/ie modules` y aplica los interruptores con `/ie reload`. |
| La ficha no se puede aplicar | Comprueba el material del equipo, que sea un objeto suelto, el nivel actual, los conflictos y el límite. |
| El polvo o el protector no se aplica | Usa el inventario personal y el clic habilitado. Separa la ficha de la pila y comprueba que su éxito esté por debajo de 100 %. Para el protector, revisa que el equipo admita encantamientos del catálogo y que no lleve cargas activas. |
| El protector nunca pierde cargas | Solo se gasta ante una tirada que destruiría el equipo. Comprueba el modo `item` y la tasa de destrucción efectiva. |
| Una regla no se ejecuta | Consulta `/ie rules errors`. Revisa ranura, material, ID, evento, condiciones y cooldown. Si el evento fue cancelado por otro plugin, revisa sus permisos y regiones. |
| Cambié los nombres o colores del catálogo y el equipo sigue igual | Recarga con `/ie rules reload` y actualiza el equipo sostenido con `/ie tag refresh`. |
| Restauré la copia y faltan poderes | Verifica los YAML extraídos y usa `/ie restore <ID> full` para los archivos que falten. Si faltan categorías, revisa `saved-item-categories` y sus IDs. |
| La configuración parece ignorar los cambios | Revisa la indentación, los booleanos sin comillas, la ruta del archivo y el estado del módulo. |

| Cambios | Cómo aplicarlos |
| --- | --- |
| Interruptores de módulos, categorías y conjuntos de armadura | /ie reload. |
| Catálogo de encantamientos, reglas y adquisición | `/ie rules reload`. |
| Plantillas, estilos y traducciones en disco | `/ie template reload` con las plantillas activas, o reinicia. |
| Definiciones de premios y habilidades | `/ie consumable reload` o `/ie customitem reload`. Ambos gestores tienen un subcomando `errors`. |

## Compilación y extensiones

Abre `pom.xml` en IntelliJ IDEA como proyecto Maven y selecciona **JDK 21**. Con Maven 3.9, ejecuta:

```sh
mvn clean package
```

El JAR se genera en `target/UltimateItemsEditor-3.1.1.jar`.

- **Editor:** `ItemEditor.INSTANCE.getEditorMenu()` permite registrar categorías con `registerCategory` y botones con `registerOption`. Para traducir una pestaña, usa `gui-cat-<id>` y `gui-cat-<id>-desc` en los mensajes. Los submenús pueden reutilizar `PageBar`.
- **Reglas:** con un módulo de reglas activo, `ItemEditor.INSTANCE.getTriggerEngine()` expone `registerCondition` y `registerAction`. Registra las extensiones antes de recargar las definiciones para que puedan compilarlas.

### Mapa del código

El paquete raíz es `at.dumphey.itemeditor`.

| Dónde empezar | Qué encontrarás |
| --- | --- |
| [UltimateItemsEditor.java](src/main/java/at/dumphey/itemeditor/UltimateItemsEditor.java) | Inicio y apagado, registro de servicios, listeners y carga de datos. |
| [PluginModules.java](src/main/java/at/dumphey/itemeditor/PluginModules.java) y [ModuleConfig.java](src/main/java/at/dumphey/itemeditor/ModuleConfig.java) | Interruptores, dependencias, validación y migración del YAML. |
| [commands/](src/main/java/at/dumphey/itemeditor/commands) | Comandos, permisos, mensajes y autocompletado. |
| [itemeditor/modules/](src/main/java/at/dumphey/itemeditor/itemeditor/modules) y [ui/](src/main/java/at/dumphey/itemeditor/ui) | Pestañas, pantallas y componentes de la interfaz. |
| [itemeditor/storage/](src/main/java/at/dumphey/itemeditor/itemeditor/storage) | Guardado, restauración y archivo .uie. |
| [styler/](src/main/java/at/dumphey/itemeditor/styler) | Idiomas, plantillas, colores y regeneración del lore. |
| [engine/](src/main/java/at/dumphey/itemeditor/engine) | Eventos, definición de reglas, cooldowns, etiquetas, catálogo y adquisición. |
| [api/](src/main/java/at/dumphey/itemeditor/api) | Servicio Bukkit para obtener premios desde otro plugin. |
| [checks/](checks) | Comprobaciones ejecutables del repositorio. |

Una regla pasa de YAML a `RuleLoader`, que resuelve condiciones y acciones mediante sus fábricas. `TriggerSources` transforma el evento de Bukkit en un `TriggerContext`. `TriggerEngine` selecciona las reglas según evento, equipo y etiquetas y comprueba filtros y cooldowns antes de ejecutar. Si añades un evento revisa su registro y qué campos puede rellenar. Un objetivo, bloque o ítem puede faltar según el evento.

Si cambias el lore de encantamientos, empieza por `EnchantCatalog` y revisa cómo interactúa con `VanillaEnchantAcquisition` y el sistema de plantillas. El plugin conserva el ID y el nivel en datos persistentes de Bukkit. Actualizar solo el texto visible no cambia el efecto.

### Integrar recompensas desde otro plugin

Declara `softdepend: [UltimateItemsEditor]` en tu `plugin.yml` si la integración es opcional. Compila tu plugin contra el JAR de UltimateItemsEditor con alcance `provided` y usa el servicio en el hilo del servidor una vez habilitado.

```java
import at.dumphey.itemeditor.api.ConsumableRewards;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

public ItemStack crearPremio(String id) {
    ConsumableRewards rewards = Bukkit.getServicesManager().load(ConsumableRewards.class);
    return rewards == null ? null : rewards.createItem(id);
}
```

Llama a este método desde la ruta de integración cuando UltimateItemsEditor esté habilitado. El servicio puede faltar si el módulo no está activo. `createItem(id)` también devuelve `null` cuando el premio no existe, está desactivado o le falta configuración. Ante ese resultado, la tienda o caja puede mostrar un error y evitar cobrar al jugador.

Para extender el motor de reglas desde Java, espera a que el plugin esté habilitado y comprueba si `ItemEditor.INSTANCE.getTriggerEngine()` devuelve `null`. Registra una fábrica con `registerAction` o `registerCondition` y recarga las reglas para compilar las definiciones que referencian la extensión. Usa `ParseContext.error(...)` para indicar la ruta del YAML al rechazar un valor.

### Comprobar cambios antes de publicar

El POM genera bytecode compatible con Java 17 y compila contra Spigot API 1.21.4. Usa JDK 21 para compilar contra esa API y probar esa versión de Minecraft. Spigot API y PlaceholderAPI se resuelven como dependencias provistas por el servidor o por el plugin instalado.

Las comprobaciones de `checks/` son clases con `main` que se ejecutan por separado. Desde la raíz del repositorio, añade `target/classes` y las dependencias de Maven al classpath al compilarlas y ejecutarlas. El empaquetado Maven por sí solo no ejecuta esas clases.

| Comprobación | Qué cubre |
| --- | --- |
| `ModuleCheck` | Activación, dependencias y migración de configuración. |
| `CatalogCheck` | Estructura de catálogo, altas y conservación de cambios al migrar. |
| `EnchantTokenCheck` | Límites de las tiradas y validación de ajustes de fichas. |
| `TexturePackCheck` | Modelos 3D, fotogramas, ZIP reproducible y aspecto vanilla ante modelos inválidos. |
| `FlatModelsCheck` | BBModel, OBJ, JSON, índices por material y límite de 128 modelos con archivos de ajustes. |
| `CatalogRuntimeCheck` | MockBukkit, carga de las reglas, 249 niveles, lore, recargas inválidas, lotes de drops, Toque de Seda, inventario parcial y saturación de la cola. |
| `SelectionCheck` | Añadir y retirar el modelo de los metadatos de un pico encantado sin alterar los demás campos. |
| `ArchiveCheck` | Formatos v1 y v2, integridad, categorías, rutas y conservación de archivos existentes. |
| `WorkshopCheck` y `ProgressionCheck` | Forja, extracción, reciclaje, rarezas, exclusividad, nivel más alto y conservación de habilidades. |
| `ArmorCheck` y `NativeStackCheck` | Fabricación, rangos, ascenso, retirada de bonos y persistencia del ítem. |

El flujo de GitHub Actions `.github/workflows/texturas-3.yml` contiene los comandos reproducibles. Usa un classpath separado para las pruebas de `checks/runtime`, con las dependencias de `checks/runtime/pom.xml`. Las pruebas de metadatos trabajan sobre ItemMeta porque el simulador omite el componente del modelo al clonar. La prueba de saturación presenta 10 000 operaciones a una cola, sin simular tráfico de jugadores.

#### Prueba de aceptación en Paper

1. Crea una copia con `/ie backup create`. Copia también la configuración y las carpetas de modelos e imágenes a un servidor de pruebas.
2. Aplica `tunneler`, `auto_collect` y `autocook` a un pico, selecciona un modelo y guarda con `/ie save prueba_pack`. Reinicia y recupera con `/ie get prueba_pack`. Compara nombre, lore, nivel de cada encantamiento y selección.
3. Entra con dos clientes. Acepta el paquete en uno y usa `/uiepack off` en el otro. Comprueba el aspecto en mano, inventario y suelo. Cambia el PNG, recarga y vuelve a comprobar ambos clientes.
4. Mina piedra y menas cerca de una región protegida. Repite con el inventario lleno. Comprueba los drops y que los bloques protegidos siguen intactos.
5. Con varios jugadores minando simultáneamente, anota los MSPT antes y durante la prueba y contrasta los descartes de `/ie status`. Ajusta un límite cada vez.

Para cambios en eventos o inventarios, usa además un servidor de pruebas. Para validar la aplicación de fichas prueba una con éxito 100 %, otra con fallo normal y otra con destrucción 100 %. Repite la última con un protector de una carga. Verifica los objetos consumidos, el nivel de experiencia y el resultado al hacer clic normal en el yunque. En almacenamiento, exporta y restaura sobre una instalación que contenga un nombre duplicado y comprueba que el objeto anterior se conserva.
