package com.inventario.envio;

import com.inventario.common.EntidadAuditada;
import com.inventario.publicacion.Publicacion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

/**
 * US-21: one message this system owes a platform about one publicacion.
 *
 * <p>It carries the value to send, the value the channel was last told, and how
 * the attempt went. It is NOT stock: rule 4 keeps the published quantity
 * calculated, and this row only records what was said out loud.
 */
@Entity
@Table(name = "envio")
@Getter
@Setter
@NoArgsConstructor
public class Envio extends EntidadAuditada {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "publicacion_id", nullable = false)
    private Publicacion publicacion;

    /** Null the first time: the channel had never been told anything. */
    @Column(name = "cantidad_anterior")
    private Integer cantidadAnterior;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoEnvio estado = EstadoEnvio.PENDIENTE;

    @Column(name = "enviado_en")
    private OffsetDateTime enviadoEn;

    /** US-22: how many attempts this message has already cost. */
    @Column(name = "intentos", nullable = false)
    private int intentos = 0;

    /**
     * US-22: when the worker may take it again. A message just enqueued is due
     * now; a failed one waits, and the wait grows with each attempt.
     */
    @Column(name = "proximo_intento_en", nullable = false)
    private OffsetDateTime proximoIntentoEn = OffsetDateTime.now();

    @Column(name = "ultimo_error", columnDefinition = "text")
    private String ultimoError;
}
