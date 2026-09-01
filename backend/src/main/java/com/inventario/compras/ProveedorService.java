package com.inventario.compras;

import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.common.NoEncontrado;
import com.inventario.compras.dto.DocumentoResponse;
import com.inventario.compras.dto.GuardarProveedorRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** US-14: the supplier list, so documents do not retype their details. */
@Service
public class ProveedorService {

    private final ProveedorRepository proveedorRepository;
    private final DocumentoRepository documentoRepository;
    private final DocumentoService documentoService;

    public ProveedorService(ProveedorRepository proveedorRepository,
                            DocumentoRepository documentoRepository,
                            DocumentoService documentoService) {
        this.proveedorRepository = proveedorRepository;
        this.documentoRepository = documentoRepository;
        this.documentoService = documentoService;
    }

    @Transactional(readOnly = true)
    public List<Proveedor> listar() {
        return proveedorRepository.findAllByOrderByRazonSocialAsc();
    }

    @Transactional(readOnly = true)
    public Proveedor buscar(UUID id) {
        return proveedorRepository.findById(id)
                .orElseThrow(() -> new NoEncontrado("No existe ese proveedor."));
    }

    @Transactional(readOnly = true)
    public boolean tieneDocumentos(UUID proveedorId) {
        return documentoRepository.existsByProveedorId(proveedorId);
    }

    @Transactional
    public Proveedor crear(GuardarProveedorRequest peticion) {
        String ruc = peticion.ruc().trim();
        // The unique index is still the guarantee: two concurrent requests both
        // pass this check. This is here to say which supplier already has it.
        proveedorRepository.findByRuc(ruc).ifPresent(existente -> {
            throw new ConflictoDeCatalogo(
                    "El RUC " + ruc + " ya es de '" + existente.getRazonSocial() + "'.");
        });

        Proveedor proveedor = new Proveedor();
        proveedor.setRazonSocial(peticion.razonSocial().trim());
        proveedor.setRuc(ruc);
        proveedor.setActivo(true);
        return proveedorRepository.save(proveedor);
    }

    @Transactional
    public Proveedor actualizar(UUID id, GuardarProveedorRequest peticion) {
        Proveedor proveedor = buscar(id);
        String ruc = peticion.ruc().trim();

        proveedorRepository.findByRuc(ruc).ifPresent(otro -> {
            if (!otro.getId().equals(id)) {
                throw new ConflictoDeCatalogo(
                        "El RUC " + ruc + " ya es de '" + otro.getRazonSocial() + "'.");
            }
        });

        proveedor.setRazonSocial(peticion.razonSocial().trim());
        proveedor.setRuc(ruc);
        proveedor.setActivo(peticion.activo());
        return proveedor;
    }

    /** US-14: with documents registered the only way out is deactivating. */
    @Transactional
    public void eliminar(UUID id) {
        Proveedor proveedor = buscar(id);
        if (documentoRepository.existsByProveedorId(id)) {
            throw new ConflictoDeCatalogo(
                    "Este proveedor ya tiene documentos registrados. Desactívalo en lugar de eliminarlo.");
        }
        proveedorRepository.delete(proveedor);
    }

    /** US-14: the document history of one supplier. */
    @Transactional(readOnly = true)
    public List<DocumentoResponse> documentosDe(UUID proveedorId) {
        buscar(proveedorId);
        return documentoService.conTotales(
                documentoRepository.findByProveedorIdOrderByFechaEmisionDesc(proveedorId));
    }
}
