package com.utn.desarrollosoft.facturacion.entidades;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "domicilios")
@Getter
@Setter
public class Domicilio extends EntityId {

    @Column(nullable = false)
    private String nombreCalle;

    @Column(nullable = false)
    private String numeroCalle;
}