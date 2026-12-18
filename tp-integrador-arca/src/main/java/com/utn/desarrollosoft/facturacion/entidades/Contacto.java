package com.utn.desarrollosoft.facturacion.entidades;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "contactos")
@Getter
@Setter
public class Contacto extends EntityId {

    private String email;
    private String telefono;
    private String celular;
}