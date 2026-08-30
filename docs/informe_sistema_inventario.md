# Sistema de Control de Inventario Multicanal

**Informe de propuesta**

Preparado para: _______________
Fecha: agosto de 2026

---

## 1. En una frase

Un sistema propio que lleva el control real de la mercadería en un solo lugar, y que mantiene actualizado el stock publicado en la página web, en Falabella y en Ripley sin que nadie tenga que entrar a las tres plataformas a corregir números a mano.

---

## 2. El problema que resuelve

Hoy la misma mercadería está anotada en varios sitios a la vez: en la página web, en el panel de vendedor de Falabella, en el de Ripley y en los registros internos. Cada uno lleva su propia cuenta, y ninguno sabe lo que hacen los demás.

Esto genera tres problemas concretos:

**Se vende lo que ya no existe.** Si se venden las últimas unidades en Falabella, la página web y Ripley siguen mostrándolas disponibles. Cuando entra esa venta, hay que cancelarla. Ambas plataformas penalizan al vendedor por cancelar, y esa penalización afecta la visibilidad de todos los productos.

**Se deja de vender lo que sí existe.** El caso contrario es igual de caro pero invisible: mercadería que llegó hace semanas y sigue publicada en cero porque nadie actualizó ese canal.

**No se sabe cuánto se gana realmente.** Cada canal cobra una comisión distinta y los precios no son iguales en todos. Sin un lugar donde se cruce el costo de compra con el precio de venta y la comisión de cada plataforma, la ganancia real por producto es una estimación.

---

## 3. Qué va a poder hacer el sistema

### Controlar la mercadería

Registrar todos los productos con su nombre, marca, foto, código de barras, precio de compra y precio de venta. Los productos con variantes, como un lente que viene en tres colores, se manejan como un solo producto con sus tres versiones, cada una con su propio conteo.

En cualquier momento se puede consultar cuántas unidades hay de cada cosa, y cómo se llegó a ese número.

### Registrar la mercadería que llega

Cuando llega mercadería del proveedor, se registra la guía o factura y las cantidades entran al inventario. El sistema guarda el precio que se pagó en cada compra, así que cuando el mismo producto se compra dos veces a precios distintos, el costo se calcula solo.

En una etapa posterior, esa guía se va a poder registrar tomándole una foto: el sistema lee el documento y propone las líneas ya cargadas, para que solo se revisen y confirmen.

### Mantener las tres plataformas sincronizadas

El sistema revisa cada pocos minutos si hubo ventas en la página web, en Falabella o en Ripley. Cuando encuentra una, descuenta la mercadería y actualiza el stock publicado en las tres plataformas, no solo en la que vendió.

Se puede decidir cuánto publicar en cada canal. Si hay 15 unidades de un producto, se puede publicar 10 en cada plataforma para no mostrar stock bajo. El sistema respeta ese tope mientras haya mercadería suficiente, y baja el número publicado automáticamente cuando el stock real cae por debajo. Nunca ofrece más de lo que existe sin avisar.

Los precios funcionan distinto que el stock: se pueden cambiar tanto desde el sistema como directamente en cualquiera de las tres plataformas, y el cambio queda reflejado en ambos lados. Esto permite aprovechar las campañas y promociones que las plataformas gestionan por su cuenta, sin que el sistema las pise ni quede desactualizado.

### Registrar las salidas que no son ventas online

No toda la mercadería sale por internet. El sistema permite descontar por venta presencial, por merma o producto dañado, por uso interno, y por préstamo a un tercero.

Los préstamos quedan abiertos con el nombre de la persona o tienda a la que se prestó, y se cierran de tres formas: devolviendo el mismo producto, devolviendo otro producto a cambio, o pagando en efectivo. En cualquier momento se puede ver qué se prestó, a quién, y cuánto tiempo lleva pendiente.

### Manejar las devoluciones

Cuando un cliente devuelve un producto comprado en Falabella o Ripley, el sistema no lo reingresa solo. Queda como pendiente de aprobación, y al revisarlo se decide si vuelve a estar disponible para la venta o si se registra como pérdida porque llegó dañado.

### Consultar y operar desde el celular

Una aplicación para el teléfono con las mismas funciones principales: consultar stock, buscar un producto escaneando su código de barras con la cámara, registrar una venta presencial, y cambiar el precio o la cantidad publicada en cualquiera de las tres plataformas desde una sola pantalla.

---

## 4. Cómo se ve el día a día

**Llega mercadería.** Se registra la guía del proveedor, se confirman las cantidades, y el stock sube. Las plataformas se actualizan solas en los minutos siguientes.

**Entra una venta en Falabella.** El sistema la detecta, y cuando la orden pasa a estado listo para despachar, descuenta la unidad y ajusta lo publicado en las otras dos plataformas si hace falta.

**Alguien compra en el local.** Se abre la aplicación, se escanea el producto con la cámara, se confirma la cantidad. Toma menos de diez segundos y el stock queda descontado en todos lados.

**Hay que cambiar un precio.** Se busca el producto, aparecen los tres canales con su precio y su cantidad publicada, se edita lo que corresponda y se guarda una sola vez.

**Fin de mes.** Se revisa cuánto se vendió por canal, cuál dejó mejor ganancia una vez descontada su comisión, cuánto se perdió en mermas, y qué préstamos siguen sin devolver.

---

## 5. Qué no incluye el proyecto

Conviene dejarlo por escrito para que no haya expectativas cruzadas:

- **No emite comprobantes electrónicos.** No genera boletas, facturas ni guías con validez ante SUNAT. Eso se sigue haciendo con el sistema de facturación actual.
- **No lleva contabilidad** ni cuentas por pagar a proveedores.
- **No maneja órdenes de compra.** Registra la mercadería cuando llega, no cuando se pide.
- **No maneja varios almacenes.** Trabaja sobre una sola ubicación física.
- **No controla lotes ni fechas de vencimiento.**

Cualquiera de estos puntos se puede agregar más adelante, pero fuera del alcance actual.

---

## 6. Etapas de entrega

El sistema se construye por partes, y cada etapa deja algo funcionando y utilizable antes de pasar a la siguiente.

**Etapa 1 — Núcleo de inventario.** Carga del catálogo completo, conteo inicial, registro de entradas y salidas, y consulta de stock desde el navegador. Al terminar esta etapa ya se tiene el control interno funcionando, aunque todavía sin conexión a las plataformas.

**Etapa 2 — Conexión con la página web.** Primer canal conectado. Las ventas de la web descuentan solas y el stock se publica automáticamente.

**Etapa 3 — Conexión con Falabella y Ripley.** El sistema queda completo en su función principal: las tres plataformas sincronizadas.

**Etapa 4 — Aplicación móvil.** Consulta, escaneo de códigos, venta presencial y edición rápida de precios desde el teléfono.

**Etapa 5 — Lectura automática de documentos.** Registro de guías de proveedor tomando una foto, con revisión antes de confirmar.

---

## 7. Qué se necesita de parte del negocio

Hay trabajo que no puede hacer el desarrollo y que conviene empezar cuanto antes, porque suele demorar más que la programación misma:

1. **Completar la plantilla de productos** con los aproximadamente 200 códigos activos: nombre, marca, variantes, códigos de barras y precios por canal.
2. **Entregar las fotos de los productos**, una por producto, en 1800x1800 píxeles.
3. **Exportar los catálogos** de la página web, de Falabella y de Ripley, para cruzarlos y armar la tabla de equivalencias entre los códigos de cada plataforma.
4. **Generar los accesos de integración** en Falabella, en Ripley y en la página web.
5. **Realizar el conteo físico inicial** de la mercadería. Se puede hacer por partes, estante por estante, sin detener la operación.

---

## 8. Costos que quedan corriendo

El sistema es propio, así que no hay licencias ni pagos por usuario. Los únicos gastos permanentes son de infraestructura:

- **Servidor:** un servidor virtual pequeño donde vive el sistema, con un costo mensual bajo. Es el único gasto fijo relevante.
- **Almacenamiento de imágenes:** por el volumen de fotos del catálogo, entra dentro de los planes gratuitos disponibles.
- **Dominio:** se usa un subdominio del dominio que ya tiene el negocio, sin costo adicional.

A eso se suman las copias de seguridad diarias de la base de datos, ya incluidas en el diseño.

---

## 9. El punto más importante

El sistema funciona bajo una sola regla, y de ella depende todo lo demás: **el inventario del sistema es la única versión válida.** Las plataformas no llevan su propia cuenta, solo muestran lo que el sistema les indica.

Si alguien corrige un stock directamente en Falabella o en la página web, ese cambio se va a perder en la siguiente sincronización, y peor aún, va a generar desconfianza en los números. Todo cambio de mercadería tiene que pasar por el sistema.

La regla aplica a la mercadería, no a los precios. Un precio se puede cambiar donde resulte más cómodo, en el sistema o en la plataforma, porque no se deriva de nada ni arrastra historial. Una cantidad sí: detrás de cada unidad hay una entrada, una venta, una merma o un préstamo que tiene que quedar registrado.

Esa disciplina es lo que hace que los números sean confiables. Sin ella, ninguna herramienta funciona.
