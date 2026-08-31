package com.inventario.catalogo;

import com.inventario.catalogo.dto.ActualizarProductoRequest;
import com.inventario.catalogo.dto.CrearProductoRequest;
import com.inventario.catalogo.dto.CrearSkuRequest;
import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.common.NoEncontrado;
import com.inventario.movimiento.MovimientoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/** US-05: manual catalogue entry and editing. */
@Service
public class ProductoService {

    private final ProductoRepository productoRepository;
    private final SkuRepository skuRepository;
    private final MovimientoRepository movimientoRepository;

    public ProductoService(ProductoRepository productoRepository,
                           SkuRepository skuRepository,
                           MovimientoRepository movimientoRepository) {
        this.productoRepository = productoRepository;
        this.skuRepository = skuRepository;
        this.movimientoRepository = movimientoRepository;
    }

    @Transactional(readOnly = true)
    public List<Producto> listar() {
        return productoRepository.findAllByOrderByNombreAsc();
    }

    @Transactional(readOnly = true)
    public Producto buscar(UUID id) {
        return productoRepository.findWithSkusById(id)
                .orElseThrow(() -> new NoEncontrado("No existe ese producto."));
    }

    @Transactional
    public Producto crear(CrearProductoRequest peticion) {
        String codigo = peticion.codigo().trim();
        if (productoRepository.existsByCodigoIgnoreCase(codigo)) {
            throw new ConflictoDeCatalogo("Ya existe un producto con el codigo '" + codigo + "'.");
        }

        validarConjuntoDeSkus(peticion.skus(), peticion.skus());

        Producto producto = new Producto();
        producto.setCodigo(codigo);
        producto.setNombre(peticion.nombre().trim());
        producto.setMarca(limpiar(peticion.marca()));

        for (CrearSkuRequest fila : peticion.skus()) {
            producto.agregarSku(construirSku(fila));
        }

        return productoRepository.save(producto);
    }

    @Transactional
    public Producto actualizar(UUID id, ActualizarProductoRequest peticion) {
        // The codigo is not editable: it is what US-01 groups the import file by,
        // and changing it would silently break that correspondence.
        Producto producto = buscar(id);
        producto.setNombre(peticion.nombre().trim());
        producto.setMarca(limpiar(peticion.marca()));
        producto.setActivo(peticion.activo());
        return producto;
    }

    /** US-05: add a new variant to an existing producto. */
    @Transactional
    public Sku agregarSku(UUID productoId, CrearSkuRequest peticion) {
        Producto producto = buscar(productoId);

        // The variant rules are checked against the whole producto, but only the
        // new row is looked up in the catalogue: the existing ones are of course
        // already there.
        List<CrearSkuRequest> conjunto = new ArrayList<>(
                producto.getSkus().stream().map(ProductoService::comoPeticion).toList());
        conjunto.add(peticion);
        validarConjuntoDeSkus(conjunto, List.of(peticion));

        Sku sku = construirSku(peticion);
        producto.agregarSku(sku);
        return sku;
    }

    /**
     * US-05: deactivating is the only way out for a producto with history. A
     * deactivated producto stops being published on every channel -- that is
     * derived from this flag rather than written into publicacion, so that
     * reactivating does not have to guess which channels had been switched off
     * by hand.
     */
    @Transactional
    public Producto cambiarActivo(UUID id, boolean activo) {
        Producto producto = buscar(id);
        producto.setActivo(activo);
        return producto;
    }

    @Transactional
    public void eliminar(UUID id) {
        Producto producto = buscar(id);

        List<UUID> skuIds = producto.getSkus().stream().map(Sku::getId).toList();
        if (!skuIds.isEmpty() && movimientoRepository.existsBySkuIdIn(skuIds)) {
            throw new ConflictoDeCatalogo(
                    "Este producto ya tiene movimientos registrados. Desactívalo en lugar de eliminarlo.");
        }

        productoRepository.delete(producto);
    }

    // ---- validation -------------------------------------------------------

    private void validarConjuntoDeSkus(List<CrearSkuRequest> skus, List<CrearSkuRequest> nuevos) {
        long conVariante = skus.stream().filter(CrearSkuRequest::esVariante).count();

        // Either the producto has no variants -- and then exactly one SKU holds
        // the UPC and receives the movements -- or every row is a named variant.
        if (conVariante > 0 && conVariante < skus.size()) {
            throw new ConflictoDeCatalogo(
                    "O el producto no tiene variantes, o todas sus filas son variantes. No se pueden mezclar.");
        }
        if (conVariante == 0 && skus.size() > 1) {
            throw new ConflictoDeCatalogo(
                    "Un producto sin variantes tiene un solo SKU. Ponle nombre y valor a cada variante.");
        }
        for (CrearSkuRequest fila : skus) {
            if (fila.esVariante() && (fila.varianteNombre() == null || fila.varianteNombre().isBlank())) {
                throw new ConflictoDeCatalogo(
                        "A la variante '" + fila.varianteValor() + "' le falta el nombre, por ejemplo 'color'.");
            }
        }

        validarSinRepetidos(skus, nuevos);
    }

    private void validarSinRepetidos(List<CrearSkuRequest> skus, List<CrearSkuRequest> nuevos) {
        // Within the request first: the database would also stop these, but a
        // constraint name is not something to show a person filling a form.
        for (int i = 0; i < skus.size(); i++) {
            for (int j = i + 1; j < skus.size(); j++) {
                if (igualSinCaso(skus.get(i).sku(), skus.get(j).sku())) {
                    throw new ConflictoDeCatalogo("El SKU '" + skus.get(i).sku().trim()
                            + "' está repetido dentro del mismo producto.");
                }
                if (skus.get(i).esVariante()
                        && igualSinCaso(skus.get(i).varianteValor(), skus.get(j).varianteValor())) {
                    throw new ConflictoDeCatalogo("La variante '" + skus.get(i).varianteValor().trim()
                            + "' está repetida dentro del mismo producto.");
                }
            }
        }

        // Then against the rest of the catalogue. The unique index stays the real
        // guarantee: two concurrent requests both pass this check and only the
        // index separates them.
        for (CrearSkuRequest fila : nuevos) {
            String sku = fila.sku().trim();
            if (skuRepository.existsBySkuIgnoreCase(sku)) {
                throw new ConflictoDeCatalogo("Ya existe el SKU '" + sku + "' en otro producto.");
            }
        }
    }

    private Sku construirSku(CrearSkuRequest peticion) {
        Sku sku = new Sku();
        sku.setSku(peticion.sku().trim());
        sku.setUpc(limpiar(peticion.upc()));
        sku.setVarianteNombre(peticion.esVariante() ? limpiar(peticion.varianteNombre()) : null);
        sku.setVarianteValor(peticion.esVariante() ? limpiar(peticion.varianteValor()) : null);
        return sku;
    }

    /** Only for re-validating the existing rows when a variant is added. */
    private static CrearSkuRequest comoPeticion(Sku sku) {
        return new CrearSkuRequest(sku.getSku(), sku.getUpc(),
                sku.getVarianteNombre(), sku.getVarianteValor());
    }

    private static boolean igualSinCaso(String uno, String otro) {
        if (uno == null || otro == null) {
            return false;
        }
        return Objects.equals(uno.trim().toLowerCase(Locale.ROOT), otro.trim().toLowerCase(Locale.ROOT));
    }

    private static String limpiar(String valor) {
        if (valor == null) {
            return null;
        }
        String recortado = valor.trim();
        return recortado.isEmpty() ? null : recortado;
    }
}
