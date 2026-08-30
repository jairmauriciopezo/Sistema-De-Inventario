# Backlog de Historias de Usuario
## Sistema de Control de Inventario Multicanal

**Versión 1.1 — agosto de 2026**

---

## Roles

| Rol | Descripción |
|---|---|
| **Operador** | Persona que mueve inventario. Registra entradas, salidas, conteos y aprueba devoluciones. Acceso total a movimientos. |
| **Consultor** | Segundo usuario. Consulta stock y reportes, edita precios y cantidades publicadas. No genera movimientos de inventario. |
| **Sistema** | Procesos automáticos: sincronización de stock, lectura de órdenes, reintentos. |

## Épicas

| Código | Épica | Etapa |
|---|---|---|
| E1 | Catálogo y carga inicial | 1 |
| E2 | Movimientos de inventario | 1 |
| E3 | Ingreso de mercadería | 1 |
| E4 | Salidas manuales y préstamos | 1 |
| E5 | Publicación y sincronización | 2 y 3 |
| E6 | Órdenes y devoluciones | 2 y 3 |
| E7 | Aplicación móvil | 4 |
| E8 | Lectura de documentos | 5 |
| E9 | Seguridad y administración | Transversal |

---

# E1 — Catálogo y carga inicial

### US-01 · Carga masiva del catálogo
**Como** operador, **quiero** cargar mis productos desde un archivo Excel, **para** no registrar 200 códigos uno por uno.

**Criterios de aceptación**
- El sistema acepta un archivo `.xlsx` con las columnas definidas en la plantilla oficial.
- Cada fila del archivo genera un SKU; las filas que comparten `producto_codigo` se agrupan bajo un mismo producto.
- Antes de guardar nada, el sistema muestra una vista previa con el total de productos, el total de SKUs y la lista de errores encontrados.
- La carga es todo o nada: si hay al menos un error bloqueante, no se guarda ninguna fila.
- Al finalizar una carga exitosa, todos los SKUs quedan con stock cero.

### US-02 · Validación del archivo de carga
**Como** operador, **quiero** que el sistema revise el archivo antes de importarlo, **para** no ensuciar el catálogo con datos mal armados.

**Criterios de aceptación**
- Se rechaza el archivo si existe un SKU repetido.
- Se rechaza el archivo si un mismo `producto_codigo` tiene nombre o marca distintos entre sus filas.
- Se rechaza el archivo si una `variante_valor` se repite dentro del mismo `producto_codigo`.
- Se rechaza el archivo si una `foto_archivo` referenciada no existe en el ZIP de imágenes.
- Se muestra una **advertencia no bloqueante** cuando dos SKUs distintos comparten el mismo UPC, indicando las filas involucradas.
- Cada error indica el número de fila y la columna afectada.

### US-03 · Carga de imágenes
**Como** operador, **quiero** subir todas las fotos en un solo archivo comprimido, **para** no cargarlas una por una.

**Criterios de aceptación**
- El sistema acepta un ZIP con imágenes JPG o PNG sin subcarpetas.
- Cada imagen se asocia al producto cuyo `producto_codigo` coincide con el nombre del archivo.
- Se rechaza cualquier imagen menor a 1000x1000 píxeles.
- Por cada imagen se genera y almacena una versión de 1000x1000 y otra de 400x400, conservando la original.
- Todas las variantes de un producto comparten la misma imagen.

### US-04 · Consultar un producto
**Como** consultor, **quiero** buscar un producto y ver su información completa, **para** responder consultas sin entrar a las plataformas.

**Criterios de aceptación**
- La búsqueda funciona por nombre, SKU y UPC, filtrando mientras se escribe.
- La ficha muestra foto, nombre, marca, SKU, UPC, stock real disponible, costo promedio actual y precio en cada canal.
- Si el producto tiene variantes, se listan todas con su stock individual.
- Se puede consultar el historial completo de movimientos del SKU.

### US-05 · Crear y editar productos manualmente
**Como** operador, **quiero** dar de alta un producto nuevo sin usar el archivo Excel, **para** registrar la mercadería que llega después de la carga inicial.

**Criterios de aceptación**
- Se puede crear un producto con o sin variantes desde un formulario.
- El SKU se valida como único al momento de guardar.
- Se puede agregar una variante nueva a un producto existente.
- Un producto que ya tiene movimientos registrados no se puede eliminar, solo desactivar.
- Un producto desactivado deja de publicarse en todos los canales.

---

# E2 — Movimientos de inventario

### US-06 · Stock calculado por movimientos
**Como** operador, **quiero** que el stock se calcule a partir del historial y no de un número editable, **para** poder auditar cualquier diferencia.

**Criterios de aceptación**
- El stock de un SKU es la suma algebraica de sus movimientos.
- No existe ninguna pantalla que permita sobrescribir el stock directamente.
- Todo movimiento registra tipo, cantidad, fecha, usuario, canal de origen y referencia.
- Ningún movimiento confirmado se puede editar ni eliminar.

### US-07 · Anular un movimiento
**Como** operador, **quiero** anular un movimiento equivocado, **para** corregir sin perder el rastro de lo que pasó.

**Criterios de aceptación**
- La anulación genera un movimiento inverso enlazado al original, nunca lo borra.
- El movimiento original queda marcado como anulado y visible en el historial.
- La anulación exige un motivo escrito.
- Un movimiento ya anulado no se puede anular de nuevo.

### US-08 · Ajuste por conteo físico
**Como** operador, **quiero** registrar lo que conté físicamente, **para** corregir diferencias entre el sistema y la realidad.

**Criterios de aceptación**
- El operador ingresa la cantidad contada; el sistema calcula la diferencia contra el stock registrado.
- Se genera un movimiento por la diferencia, positivo o negativo, con motivo obligatorio.
- Si la cantidad contada coincide con el stock registrado, no se genera movimiento.
- Solo el rol operador puede ejecutar ajustes por conteo.
- El conteo se puede hacer por SKU de forma independiente, sin bloquear el resto del inventario.

### US-09 · Inventario inicial
**Como** operador, **quiero** cargar el stock de arranque por partes, **para** contar estante por estante sin detener la operación.

**Criterios de aceptación**
- El movimiento de inventario inicial es un tipo propio, distinguible del ajuste por conteo.
- Cada SKU registra su inventario inicial con su propia fecha.
- Un SKU no puede tener más de un movimiento de inventario inicial.
- El sistema muestra cuántos SKUs ya fueron contados y cuántos siguen pendientes.

### US-10 · Costo promedio ponderado
**Como** consultor, **quiero** conocer el costo real de cada producto, **para** saber cuánto gano en cada venta.

**Criterios de aceptación**
- Cada ingreso recalcula el costo promedio ponderado del SKU.
- Las salidas se valorizan al costo promedio vigente al momento del movimiento.
- La ficha del producto muestra el costo promedio actual.
- El historial permite ver la evolución del costo a lo largo del tiempo.

---

# E3 — Ingreso de mercadería

### US-11 · Registrar un documento de ingreso
**Como** operador, **quiero** registrar la guía o factura del proveedor, **para** que la mercadería entre al inventario con su costo.

**Criterios de aceptación**
- Se registra proveedor, número de documento, fecha y las líneas de detalle.
- Cada línea indica SKU, cantidad y costo unitario.
- El documento se guarda en estado **borrador** y en ese estado no afecta el stock.
- Se puede adjuntar el archivo escaneado del documento.
- No se admiten dos documentos con el mismo número para el mismo proveedor.

### US-12 · Confirmar un documento de ingreso
**Como** operador, **quiero** confirmar el documento revisado, **para** que recién ahí impacte el inventario.

**Criterios de aceptación**
- Al confirmar, se genera un movimiento de entrada por cada línea del documento.
- No se puede confirmar un documento sin líneas o con líneas sin SKU asignado.
- Un documento confirmado no se puede editar, solo anular.
- Anular un documento confirmado genera los movimientos inversos de todas sus líneas.
- Tras la confirmación se dispara la evaluación de publicación de los SKUs afectados.

### US-13 · Memoria de códigos de proveedor
**Como** operador, **quiero** que el sistema recuerde el código que usa cada proveedor, **para** no buscar el SKU a mano cada vez.

**Criterios de aceptación**
- Al asignar un SKU a una línea, se guarda la relación entre el código del proveedor y ese SKU.
- En documentos posteriores del mismo proveedor, ese código se resuelve automáticamente.
- La sugerencia automática se puede corregir, y la corrección reemplaza la relación anterior.
- Existe una pantalla para consultar y editar las equivalencias guardadas.

### US-14 · Gestión de proveedores
**Como** operador, **quiero** mantener una lista de proveedores, **para** registrar documentos sin volver a escribir sus datos.

**Criterios de aceptación**
- Se registra razón social y RUC.
- El RUC es único en el sistema.
- Se puede consultar el historial de documentos de un proveedor.
- Un proveedor con documentos registrados no se puede eliminar, solo desactivar.

---

# E4 — Salidas manuales y préstamos

### US-15 · Salida manual con motivo
**Como** operador, **quiero** descontar mercadería indicando por qué sale, **para** distinguir una venta de una pérdida.

**Criterios de aceptación**
- Los motivos disponibles son: venta presencial, préstamo a tercero, merma o daño, uso interno.
- El motivo es obligatorio.
- No se permite registrar una salida mayor al stock disponible.
- La salida descuenta el stock real y dispara la evaluación de publicación.
- Los reportes permiten filtrar los movimientos por motivo.

### US-16 · Venta presencial rápida
**Como** operador, **quiero** registrar una venta en mostrador en pocos pasos, **para** no hacer esperar al cliente.

**Criterios de aceptación**
- El producto se localiza buscando por texto o escaneando su código de barras.
- La pantalla muestra foto, nombre y stock disponible antes de confirmar.
- Se registra con un máximo de tres acciones desde la búsqueda.
- Si el UPC escaneado corresponde a más de un SKU, el sistema muestra las opciones y exige elegir una.
- El movimiento generado queda con canal de origen **presencial**.

### US-17 · Registrar un préstamo
**Como** operador, **quiero** dejar constancia de la mercadería prestada y a quién, **para** poder reclamarla después.

**Criterios de aceptación**
- El préstamo exige seleccionar un tercero de la lista registrada.
- Se puede crear un tercero nuevo desde la misma pantalla.
- El préstamo descuenta el stock y queda en estado **pendiente**.
- Se muestra el listado de préstamos pendientes con los días transcurridos desde la salida.

### US-18 · Cerrar un préstamo
**Como** operador, **quiero** cerrar el préstamo según cómo me lo devolvieron, **para** que el inventario y el margen queden correctos.

**Criterios de aceptación**
- El cierre ofrece tres opciones: devolución del mismo producto, entrega de otro producto a cambio, o pago en efectivo.
- **Mismo producto:** se genera un ingreso del SKU prestado y se elige si vuelve como vendible o como merma.
- **Otro producto:** se genera un ingreso del SKU recibido con su costo, enlazado al préstamo original.
- **Pago en efectivo:** no hay ingreso de mercadería; el movimiento se reclasifica como venta con el monto cobrado.
- Se admite el cierre parcial cuando el préstamo fue de varias unidades.
- Un préstamo cerrado deja de aparecer en el listado de pendientes.

### US-19 · Estado de cuenta por tercero
**Como** consultor, **quiero** ver todo lo que tengo pendiente con una persona o tienda, **para** hacer el seguimiento de una sola vez.

**Criterios de aceptación**
- La ficha del tercero lista todos los préstamos con su estado y fecha.
- Se distingue lo devuelto en producto, lo pagado en efectivo y lo pendiente.
- Se muestra el total de unidades pendientes y su valorización al costo.

---

# E5 — Publicación y sincronización

### US-20 · Definir tope publicado por canal
**Como** consultor, **quiero** decidir cuánto se publica de cada producto en cada plataforma, **para** no mostrar stock bajo cuando sí tengo mercadería.

**Criterios de aceptación**
- Cada SKU tiene un tope configurable de forma independiente para web, Falabella y Ripley.
- Existe un valor por defecto aplicable a los SKUs sin tope propio.
- La cantidad publicada se calcula como el menor valor entre el tope del canal y el stock real menos la reserva.
- La reserva es configurable por SKU y su valor por defecto es cero.

### US-21 · Sincronización de stock hacia los canales
**Como** sistema, **quiero** enviar el stock actualizado solo cuando cambia, **para** mantener las plataformas correctas sin llamadas innecesarias.

**Criterios de aceptación**
- Tras cualquier movimiento se recalcula la cantidad publicada de los canales del SKU afectado.
- Si el valor calculado es igual al ya publicado, no se envía nada.
- Si difiere, se envía la actualización a **todos** los canales cuyo valor cambió, no solo al que originó el movimiento.
- Si el stock real llega a cero, todos los canales se actualizan a cero de forma prioritaria.
- Cada envío registra fecha, canal, valor anterior, valor nuevo y resultado.

### US-22 · Cola de reintentos
**Como** sistema, **quiero** reintentar los envíos fallidos, **para** que una caída de una plataforma no deje el stock desactualizado.

**Criterios de aceptación**
- Todo envío fallido se encola con reintento automático de espera creciente.
- Tras agotar los reintentos, la falla queda visible en el panel para revisión manual.
- Existe una acción para forzar el reenvío de un SKU o de toda la cola pendiente.
- El panel muestra la cantidad de envíos pendientes y fallidos.

### US-23 · Tabla de equivalencia de códigos externos
**Como** operador, **quiero** que el sistema sepa qué código tiene cada producto en cada plataforma, **para** no tener que corregir las publicaciones existentes.

**Criterios de aceptación**
- Cada SKU puede tener un código externo distinto por canal.
- Se puede importar la equivalencia cruzando los catálogos exportados por UPC.
- El cruce reporta las coincidencias encontradas y los códigos que quedaron sin pareja.
- Las equivalencias se pueden corregir manualmente.
- Un SKU sin código externo en un canal no se sincroniza con ese canal y aparece señalado.

### US-24 · Edición rápida de precio y cantidad publicada
**Como** consultor, **quiero** editar precio y cantidad de los tres canales desde una sola pantalla, **para** no entrar a tres plataformas distintas.

**Criterios de aceptación**
- La pantalla muestra foto, nombre, SKU y stock real, este último no editable.
- Se muestran los tres canales, cada uno con su precio y su cantidad publicada, ambos editables.
- Editar la cantidad de un canal actualiza el tope de ese canal para ese SKU.
- Existe una acción para replicar el mismo valor en los tres canales.
- Si la cantidad ingresada supera el stock real, el sistema advierte y exige confirmación explícita.
- Al guardar se envían solo los canales modificados y se muestra el resultado de cada uno.

### US-25 · Margen real por canal
**Como** consultor, **quiero** ver cuánto gano en cada plataforma, **para** decidir dónde conviene vender.

**Criterios de aceptación**
- Cada canal tiene configurado su porcentaje de comisión.
- La ficha del producto muestra, por canal, el precio, la comisión, el costo promedio y el margen resultante.
- Un margen negativo se resalta visualmente.
- Existe un reporte que ordena los productos por margen en cada canal.

### US-39 · Sincronización bidireccional de precios
**Como** consultor, **quiero** que un precio cambiado en la plataforma se refleje en el sistema, **para** poder editarlo donde me resulte más cómodo sin que los números se desalineen.

**Criterios de aceptación**
- El sistema consulta periódicamente el precio publicado de cada SKU en cada canal activo.
- Si el precio leído difiere del registrado, se actualiza el registro del sistema con el valor de la plataforma.
- El cambio queda en el historial con fecha, canal, valor anterior, valor nuevo y origen **externo**.
- Un precio editado desde el sistema se envía a la plataforma y prevalece hasta la siguiente lectura.
- La lectura de precios no altera bajo ninguna circunstancia el stock ni la cantidad publicada.
- El comportamiento se puede desactivar por canal desde la configuración.

**Nota de alcance:** esta bidireccionalidad aplica **únicamente al precio**. El stock se mantiene en un solo sentido, desde el sistema hacia las plataformas, según la regla definida en el informe.

---

# E6 — Órdenes y devoluciones

### US-26 · Lectura de órdenes de los canales
**Como** sistema, **quiero** consultar periódicamente las órdenes nuevas, **para** descontar el stock sin intervención manual.

**Criterios de aceptación**
- La consulta se ejecuta cada cinco minutos para cada canal activo.
- Cada orden se guarda con su identificador de origen, canal, fecha, líneas y estado.
- Una orden ya registrada no se duplica aunque aparezca en varias consultas.
- Una línea cuyo código externo no exista en el sistema queda pendiente de asignación y se notifica.

### US-27 · Descuento por cambio de estado
**Como** sistema, **quiero** descontar la mercadería cuando la orden queda lista para despachar, **para** no descontar ventas que nunca se concretan.

**Criterios de aceptación**
- Existe una tabla configurable que mapea cada estado externo de cada canal a una acción: descontar, liberar o ignorar.
- El descuento se genera al alcanzar por primera vez un estado marcado como descontar.
- Cada movimiento generado lleva una clave de idempotencia derivada de la orden y su línea.
- Reprocesar la misma orden no genera un segundo descuento.
- Una orden cancelada antes del descuento no genera movimiento alguno.

### US-28 · Reserva visible antes del despacho
**Como** operador, **quiero** ver cuántas unidades ya están comprometidas en órdenes sin despachar, **para** no vender en mostrador algo que ya tiene dueño.

**Criterios de aceptación**
- Las órdenes recibidas y aún no descontadas se contabilizan como comprometidas.
- La ficha del producto y la pantalla de venta rápida muestran esa cantidad y el canal de origen.
- La cantidad comprometida no altera el stock ni la cantidad publicada.
- El aviso desaparece cuando la orden se descuenta o se cancela.

### US-29 · Aprobar una devolución
**Como** operador, **quiero** revisar la mercadería devuelta antes de reingresarla, **para** no dar por vendible algo que volvió dañado.

**Criterios de aceptación**
- Las devoluciones detectadas en los canales quedan en estado pendiente de aprobación.
- Ninguna devolución modifica el stock antes de ser aprobada.
- Al aprobar se elige entre reingreso a stock vendible o registro como merma.
- La aprobación exige un comentario cuando el destino es merma.
- Se puede rechazar la devolución sin generar ningún movimiento.
- Existe un reporte de devoluciones por canal y por destino.

---

# E7 — Aplicación móvil

### US-30 · Consulta de stock desde el celular
**Como** consultor, **quiero** revisar el inventario desde el teléfono, **para** responder sin estar frente a la computadora.

**Criterios de aceptación**
- La aplicación permite buscar por nombre, SKU y UPC.
- El resultado muestra foto, nombre, stock real y cantidad publicada por canal.
- Se usa la imagen de 400x400 para que la carga sea rápida.
- El acceso requiere las mismas credenciales que el panel web.

### US-31 · Escaneo con la cámara
**Como** operador, **quiero** encontrar un producto escaneando su código de barras, **para** no escribir códigos a mano.

**Criterios de aceptación**
- La cámara lee códigos UPC-A y EAN-13.
- Si el código coincide con un solo SKU, se abre su ficha directamente.
- Si coincide con varios, se listan las opciones para elegir.
- Si no coincide con ninguno, se ofrece buscar por texto.

### US-32 · Operar desde el celular
**Como** operador, **quiero** registrar salidas y editar publicaciones desde el teléfono, **para** trabajar en el almacén sin volver al escritorio.

**Criterios de aceptación**
- Están disponibles la venta presencial rápida, la salida manual con motivo y la edición de precio y cantidad publicada.
- Las validaciones son idénticas a las del panel web.
- Los permisos por rol se aplican igual que en el panel web.

---

# E8 — Lectura de documentos

### US-33 · Escanear una guía de proveedor
**Como** operador, **quiero** registrar un documento tomándole una foto, **para** no tipear línea por línea.

**Criterios de aceptación**
- Se acepta una imagen o un PDF del documento.
- El sistema extrae proveedor, número, fecha y las líneas de detalle.
- El resultado se carga como documento en estado borrador, sin afectar el stock.
- Se conserva el texto original extraído junto a cada línea, para poder comparar.
- Si la extracción falla, el documento queda creado y editable manualmente.

### US-34 · Revisar y corregir lo extraído
**Como** operador, **quiero** confirmar lo que el sistema leyó antes de que impacte el inventario, **para** que un error de lectura no ensucie el stock.

**Criterios de aceptación**
- Cada línea muestra el texto original junto al SKU propuesto.
- Las líneas sin SKU asignado se marcan y bloquean la confirmación.
- Se puede corregir cantidad, costo y SKU de cualquier línea.
- Se pueden agregar y eliminar líneas manualmente.
- Al confirmar, las correcciones alimentan la memoria de códigos de proveedor.

---

# E9 — Seguridad y administración

### US-35 · Acceso con credenciales y roles
**Como** operador, **quiero** que cada persona entre con su propio usuario, **para** saber quién hizo cada movimiento.

**Criterios de aceptación**
- El acceso exige usuario y contraseña.
- Existen los roles operador y consultor con permisos diferenciados.
- Solo el rol operador puede generar movimientos de inventario y aprobar devoluciones.
- Todo movimiento queda asociado al usuario que lo generó.
- La sesión expira por inactividad.

### US-36 · Historial auditable
**Como** operador, **quiero** rastrear cualquier diferencia de stock, **para** entender qué pasó y cuándo.

**Criterios de aceptación**
- El historial de un SKU muestra todos sus movimientos con fecha, tipo, cantidad, saldo resultante, usuario y referencia.
- Se puede filtrar por rango de fechas, tipo de movimiento y canal.
- El historial se puede exportar a Excel.
- Las anulaciones aparecen enlazadas a su movimiento original.

### US-37 · Copias de seguridad
**Como** operador, **quiero** tener respaldo de la información, **para** no perder el inventario ante una falla.

**Criterios de aceptación**
- Se genera una copia diaria automática de la base de datos.
- Las copias se almacenan fuera del servidor de la aplicación.
- Se conservan las copias de los últimos 30 días.
- El proceso de restauración está documentado y probado al menos una vez.

### US-38 · Panel de estado del sistema
**Como** consultor, **quiero** ver de un vistazo si todo está sincronizado, **para** detectar problemas antes de que generen ventas fallidas.

**Criterios de aceptación**
- Se muestra la fecha de la última sincronización exitosa de cada canal.
- Se muestran los envíos pendientes y fallidos.
- Se listan los SKUs sin código externo asignado en algún canal activo.
- Se listan las líneas de orden pendientes de asignación.
- Se destaca cualquier canal sin sincronizar en más de una hora.

---

## Resumen por etapa

| Etapa | Historias | Entregable |
|---|---|---|
| 1 | US-01 a US-19, US-35 a US-37 | Control interno de inventario funcionando |
| 2 | US-20 a US-24, US-26 a US-29 (solo web), US-39 (solo web) | Página web sincronizada |
| 3 | US-25, US-26 a US-29 (marketplaces), US-38, US-39 (marketplaces) | Tres canales sincronizados |
| 4 | US-30 a US-32 | Aplicación móvil |
| 5 | US-33 y US-34 | Lectura automática de documentos |
