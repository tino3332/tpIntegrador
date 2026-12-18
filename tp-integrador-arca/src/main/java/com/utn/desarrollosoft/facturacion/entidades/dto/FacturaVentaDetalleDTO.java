package com.utn.desarrollosoft.facturacion.entidades.dto;

import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

@Getter
@Setter
public class FacturaVentaDetalleDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private Long listaPrecioArticuloId;
    private String productoDescripcion;
    private Integer cantidad;
    private Double precioUnitario;
    private Double subtotal;

    public FacturaVentaDetalleDTO() {
    }

    public FacturaVentaDetalleDTO(Long id, String productoDescripcion, Integer cantidad, Double precioUnitario) {
        this.id = id;
        this.productoDescripcion = productoDescripcion;
        this.cantidad = cantidad;
        this.precioUnitario = precioUnitario;
        this.subtotal = calcularSubtotal();
    }

    public void setCantidad(Integer cantidad) {
        this.cantidad = cantidad;
        this.subtotal = calcularSubtotal();
    }

    public void setPrecioUnitario(Double precioUnitario) {
        this.precioUnitario = precioUnitario;
        this.subtotal = calcularSubtotal();
    }

    private Double calcularSubtotal() {
        if (cantidad == null || precioUnitario == null) {
            return 0.0;
        }
        return cantidad * precioUnitario;
    }
}