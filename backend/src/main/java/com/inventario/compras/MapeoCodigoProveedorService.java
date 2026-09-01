package com.inventario.compras;

import com.inventario.catalogo.Sku;
import com.inventario.catalogo.SkuRepository;
import com.inventario.common.NoEncontrado;
import com.inventario.compras.dto.GuardarMapeoRequest;
import com.inventario.compras.dto.MapeoResponse;
import com.inventario.usuario.Usuario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * US-13: the memory of the codes each supplier uses.
 *
 * <p>Rule 11 stands: the supplier's codes are never corrected and never merged
 * into the SKU. What is stored is a translation, and the SKU maestro remains
 * the internal key.
 */
@Service
public class MapeoCodigoProveedorService {

    private final MapeoCodigoProveedorRepository mapeoRepository;
    private final ProveedorRepository proveedorRepository;
    private final SkuRepository skuRepository;

    public MapeoCodigoProveedorService(MapeoCodigoProveedorRepository mapeoRepository,
                                       ProveedorRepository proveedorRepository,
                                       SkuRepository skuRepository) {
        this.mapeoRepository = mapeoRepository;
        this.proveedorRepository = proveedorRepository;
        this.skuRepository = skuRepository;
    }

    @Transactional(readOnly = true)
    public List<MapeoResponse> listar(UUID proveedorId) {
        return mapeoRepository.deProveedor(proveedorId).stream().map(MapeoResponse::de).toList();
    }

    /** US-13: "en documentos posteriores del mismo proveedor se resuelve solo". */
    @Transactional(readOnly = true)
    public Optional<Sku> resolver(UUID proveedorId, String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return Optional.empty();
        }
        return mapeoRepository.resolver(proveedorId, codigo.trim()).map(MapeoCodigoProveedor::getSku);
    }

    /**
     * US-13: assigning a SKU to a line teaches the code. A correction REPLACES
     * the previous relation rather than adding a second one, which is what the
     * unique index on (proveedor, codigo) already guarantees.
     *
     * <p>Note there is deliberately no uniqueness on (proveedor, sku): a
     * supplier may name the same frame with more than one code over the years,
     * and all of those codes have to keep resolving.
     */
    @Transactional
    public MapeoCodigoProveedor recordar(Proveedor proveedor, String codigo, Sku sku, Usuario usuario) {
        String limpio = codigo.trim();
        MapeoCodigoProveedor mapeo = mapeoRepository.resolver(proveedor.getId(), limpio)
                .orElseGet(() -> {
                    MapeoCodigoProveedor nuevo = new MapeoCodigoProveedor();
                    nuevo.setProveedor(proveedor);
                    nuevo.setCodigoProveedor(limpio);
                    return nuevo;
                });

        mapeo.setSku(sku);
        mapeo.setUsuario(usuario);
        return mapeoRepository.save(mapeo);
    }

    @Transactional
    public MapeoResponse guardar(UUID proveedorId, GuardarMapeoRequest peticion, Usuario usuario) {
        Proveedor proveedor = proveedorRepository.findById(proveedorId)
                .orElseThrow(() -> new NoEncontrado("No existe ese proveedor."));
        Sku sku = skuRepository.findById(peticion.skuId())
                .orElseThrow(() -> new NoEncontrado("No existe ese SKU."));

        return MapeoResponse.de(recordar(proveedor, peticion.codigoProveedor(), sku, usuario));
    }

    @Transactional
    public void eliminar(UUID proveedorId, UUID mapeoId) {
        MapeoCodigoProveedor mapeo = mapeoRepository.findById(mapeoId)
                .orElseThrow(() -> new NoEncontrado("No existe esa equivalencia."));
        if (!mapeo.getProveedor().getId().equals(proveedorId)) {
            throw new NoEncontrado("Esa equivalencia no es de este proveedor.");
        }
        mapeoRepository.delete(mapeo);
    }
}
