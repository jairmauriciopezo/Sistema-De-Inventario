# Sistema de Control de Inventario Multicanal

## Qué es este proyecto

Sistema propio de control de inventario para un negocio que vende en tres canales: página web con WooCommerce, Falabella Seller Center y Ripley (plataforma Mirakl). El sistema es la **única fuente de verdad del stock**; los canales solo reciben lo que el sistema les publica.

Volumen: ~200 SKUs activos, ~100 ventas al mes, una sola ubicación física, 2 usuarios.

El detalle funcional completo está en `docs/historias_de_usuario.md`. Ese archivo es la especificación: si algo no está ahí, no está en el alcance.

## Stack

- **Backend:** Java 21, Spring Boot, Maven. Carpeta `backend/`
- **Base de datos:** PostgreSQL 16, migraciones con Flyway
- **Frontend:** Angular. Carpeta `frontend/`
- **Móvil:** el mismo Angular empaquetado con Ionic/Capacitor
- **Despliegue:** VPS con Docker Compose (app, base de datos, Caddy como reverse proxy)
- **Imágenes:** almacenamiento de objetos compatible con S3 (Cloudflare R2)

## Reglas de negocio inviolables

Estas reglas mandan sobre cualquier sugerencia de diseño. Si una implementación las contradice, está mal aunque funcione.

1. **El stock nunca se almacena como un número editable.** No existe una columna `stock` que se actualice. El stock de un SKU es la suma de sus movimientos. Solo se insertan filas en `movimiento`, nunca se hace UPDATE ni DELETE sobre ellas.

2. **Un movimiento confirmado no se edita ni se borra.** Corregir significa insertar un movimiento inverso enlazado al original.

3. **Todo movimiento lleva clave de idempotencia** cuando proviene de una fuente externa (órdenes de los canales). Procesar dos veces la misma orden no puede descontar dos veces. La unicidad se garantiza con un índice en base de datos, no en código.

4. **La cantidad publicada en un canal se calcula, no se guarda a mano:**
   `publicado = min(tope_del_canal, stock_real - reserva)`
   El tope es un techo, nunca un piso. Nunca se publica más que el stock real sin confirmación explícita del usuario.

5. **El push a los canales se dispara por cambio del valor calculado, no por la venta.** Si el valor calculado no cambió, no se envía nada. Si cambió, se envía a todos los canales afectados, no solo al que originó el movimiento.

6. **El stock viaja en un solo sentido:** del sistema hacia las plataformas. Nunca se lee stock desde una plataforma para modificar el sistema.

7. **El precio sí es bidireccional.** Se puede leer desde las plataformas y actualizar el registro interno. La lectura de precios jamás toca stock ni cantidad publicada.

8. **Las órdenes descuentan al alcanzar un estado configurado como "descontar"**, no al crearse. El mapeo estado externo → acción vive en una tabla de configuración, nunca hardcodeado.

9. **Las devoluciones no reingresan solas.** Quedan pendientes hasta que un usuario las aprueba y elige el destino: stock vendible o merma.

10. **La llave interna es el SKU maestro.** El UPC se usa para escanear y para conciliar catálogos, está indexado pero **no es único**: puede repetirse entre variantes.

11. **Cada canal guarda su propio `sku_externo`.** Los códigos de las plataformas no se corrigen ni se unifican; el sistema traduce.

## Convenciones

- Idioma del dominio en español (`movimiento`, `producto`, `publicacion`), código y comentarios técnicos en inglés.
- Nombres de tabla en singular y snake_case.
- Claves primarias UUID.
- Todo importe con `NUMERIC(12,2)`. Nunca `float` ni `double` para dinero.
- Fechas y horas en `TIMESTAMPTZ`. Zona horaria del negocio: America/Lima.
- Cada endpoint valida en el backend. La validación del frontend es comodidad, no seguridad.
- Migraciones Flyway numeradas y **nunca editadas** una vez aplicadas.

## Estructura

```
backend/     Spring Boot
frontend/    Angular
docs/        historias_de_usuario.md, informe_sistema_inventario.md
scripts/     setup_sesion.sh y utilidades
```

## Comandos

```bash
# Backend
cd backend && ./mvnw spring-boot:run
cd backend && ./mvnw test

# Frontend
cd frontend && npm start
cd frontend && npm test

# Entorno completo
docker compose up -d
```

Los tests vacían las tablas entre casos, así que corren contra su propia base.
Se crea una sola vez:

```bash
createdb -O inventario inventario_test
```

`LimpiezaDeDatos` se niega a arrancar si la base no termina en `_test`, corra
la suite desde Maven o desde el IDE. Si ves ese error, la base no existe o el
perfil `test` no se activó.

## Cómo quiero que trabajes

- **Una historia de usuario a la vez.** Antes de escribir código, di qué US vas a implementar y cuáles de sus criterios de aceptación cubre tu plan.
- **Prueba los criterios de aceptación.** Cada criterio verificable debe tener su test. Los que involucran idempotencia, cálculo de publicación y anulación de movimientos son obligatorios.
- **Si un requisito es ambiguo, pregunta antes de asumir.** No inventes reglas de negocio que no estén en las historias.
- **No agregues alcance.** Si algo parece faltar, dilo en el resumen, no lo implementes.
- **Commits pequeños** con mensaje que referencie la historia: `US-06: stock calculado por movimientos`.

## Fuera de alcance

No implementar, ni siquiera de forma preparatoria:

- Emisión de comprobantes electrónicos o integración con SUNAT
- Contabilidad, cuentas por pagar, órdenes de compra
- Múltiples almacenes o transferencias entre ubicaciones
- Lotes, fechas de vencimiento, números de serie
- Sincronización de stock desde las plataformas hacia el sistema
