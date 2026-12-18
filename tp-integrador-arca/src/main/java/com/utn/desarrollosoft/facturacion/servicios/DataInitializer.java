package com.utn.desarrollosoft.facturacion.servicios;

import com.utn.desarrollosoft.facturacion.entidades.Articulo;
import com.utn.desarrollosoft.facturacion.entidades.Cliente;
import com.utn.desarrollosoft.facturacion.entidades.CondicionIva;
import com.utn.desarrollosoft.facturacion.entidades.Contacto;
import com.utn.desarrollosoft.facturacion.entidades.Domicilio;
import com.utn.desarrollosoft.facturacion.entidades.FacturaVenta;
import com.utn.desarrollosoft.facturacion.entidades.FacturaVentaDetalle;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecio;
import com.utn.desarrollosoft.facturacion.entidades.ListaPrecioArticulo;
import com.utn.desarrollosoft.facturacion.entidades.Marca;
import com.utn.desarrollosoft.facturacion.entidades.PuntoVenta;
import com.utn.desarrollosoft.facturacion.entidades.Rubro;
import com.utn.desarrollosoft.facturacion.entidades.TipoMoneda;
import com.utn.desarrollosoft.facturacion.entidades.Usuario;
import com.utn.desarrollosoft.facturacion.repositorios.ClienteRepository;
import com.utn.desarrollosoft.facturacion.repositorios.CondicionIvaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.FacturaVentaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.ListaPrecioArticuloRepository;
import com.utn.desarrollosoft.facturacion.repositorios.PuntoVentaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.TipoMonedaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.UsuarioRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;
    private final CondicionIvaRepository condicionIvaRepository;
    private final PuntoVentaRepository puntoVentaRepository;
    private final TipoMonedaRepository tipoMonedaRepository;
    private final ListaPrecioArticuloRepository listaPrecioArticuloRepository;
    private final FacturaVentaRepository facturaVentaRepository;
    private final EntityManager entityManager;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        if (usuarioRepository.count() > 0) {
            return;
        }

        Date ahora = new Date();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");

        Usuario admin = new Usuario();
        admin.setUsuario("admin");
        admin.setClave("admin123");
        admin.setNombre("Agustin");
        admin.setApellido("Mocayar");
        admin = usuarioRepository.save(admin);

        CondicionIva respInscripto = new CondicionIva();
        respInscripto.setCodigoAfip(1);
        respInscripto.setDenominacion("IVA Responsable Inscripto");
        completarAuditoria(respInscripto, admin, ahora);
        respInscripto = condicionIvaRepository.save(respInscripto);

        CondicionIva monotributo = new CondicionIva();
        monotributo.setCodigoAfip(6);
        monotributo.setDenominacion("Monotributo");
        completarAuditoria(monotributo, admin, ahora);
        monotributo = condicionIvaRepository.save(monotributo);

        CondicionIva consumidorFinal = new CondicionIva();
        consumidorFinal.setCodigoAfip(5);
        consumidorFinal.setDenominacion("Consumidor Final");
        completarAuditoria(consumidorFinal, admin, ahora);
        consumidorFinal = condicionIvaRepository.save(consumidorFinal);

        TipoMoneda ars = new TipoMoneda();
        ars.setCodigoAfip("ARS");
        ars.setDenominacion("Peso Argentino");
        ars.setSimbolo("$");
        completarAuditoria(ars, admin, ahora);
        ars = tipoMonedaRepository.save(ars);

        PuntoVenta pvCentral = new PuntoVenta();
        pvCentral.setNumero(2);
        pvCentral.setDescripcion("Sucursal Central");
        pvCentral.setTipoEmision("WSFE");
        pvCentral.setDomicilioComercial("Av. San Martin 100");
        completarAuditoria(pvCentral, admin, ahora);
        pvCentral = puntoVentaRepository.save(pvCentral);

        PuntoVenta pvNorte = new PuntoVenta();
        pvNorte.setNumero(3);
        pvNorte.setDescripcion("Sucursal Norte");
        pvNorte.setTipoEmision("WSFE");
        pvNorte.setDomicilioComercial("Av. Las Heras 250");
        completarAuditoria(pvNorte, admin, ahora);
        pvNorte = puntoVentaRepository.save(pvNorte);

        Contacto c1 = new Contacto();
        c1.setEmail("cliente@ejemplo.com");
        c1.setTelefono("2614000000");
        c1.setCelular("2615000000");

        Domicilio d1 = new Domicilio();
        d1.setNombreCalle("San Martin");
        d1.setNumeroCalle("123");

        Cliente clienteConsumidorFinal = new Cliente();
        clienteConsumidorFinal.setCuitCuil("20291126198");
        clienteConsumidorFinal.setDenominacion("Consumidor Final");
        clienteConsumidorFinal.setContacto(c1);
        clienteConsumidorFinal.setDomicilio(d1);
        clienteConsumidorFinal.setCondicionIva(consumidorFinal);
        completarAuditoria(clienteConsumidorFinal, admin, ahora);
        clienteConsumidorFinal = clienteRepository.save(clienteConsumidorFinal);

        Contacto c2 = new Contacto();
        c2.setEmail("maria@ejemplo.com");
        c2.setTelefono("2614111111");
        c2.setCelular("2615111111");

        Domicilio d2 = new Domicilio();
        d2.setNombreCalle("Belgrano");
        d2.setNumeroCalle("456");

        Cliente clienteMonotributo = new Cliente();
        clienteMonotributo.setCuitCuil("27301112223");
        clienteMonotributo.setDenominacion("Maria Gonzalez");
        clienteMonotributo.setContacto(c2);
        clienteMonotributo.setDomicilio(d2);
        clienteMonotributo.setCondicionIva(monotributo);
        completarAuditoria(clienteMonotributo, admin, ahora);
        clienteMonotributo = clienteRepository.save(clienteMonotributo);

        Contacto c3 = new Contacto();
        c3.setEmail("agustin@ejemplo.com");
        c3.setTelefono("2614222222");
        c3.setCelular("2615222222");

        Domicilio d3 = new Domicilio();
        d3.setNombreCalle("Las Heras");
        d3.setNumeroCalle("789");

        Cliente clienteResponsableInscripto = new Cliente();
        clienteResponsableInscripto.setCuitCuil("20451438043");
        clienteResponsableInscripto.setDenominacion("Agustin Mocayar");
        clienteResponsableInscripto.setContacto(c3);
        clienteResponsableInscripto.setDomicilio(d3);
        clienteResponsableInscripto.setCondicionIva(respInscripto);
        completarAuditoria(clienteResponsableInscripto, admin, ahora);
        clienteResponsableInscripto = clienteRepository.save(clienteResponsableInscripto);

        Marca marcaGen = new Marca();
        marcaGen.setCodigo(1);
        marcaGen.setDenominacion("Generica");
        completarAuditoria(marcaGen, admin, ahora);
        entityManager.persist(marcaGen);

        Rubro rubroGen = new Rubro();
        rubroGen.setCodigo(1);
        rubroGen.setDenominacion("General");
        completarAuditoria(rubroGen, admin, ahora);
        entityManager.persist(rubroGen);

        ListaPrecio listaMinorista = new ListaPrecio();
        listaMinorista.setCodigo("MIN");
        listaMinorista.setDenominacion("Minorista");
        completarAuditoria(listaMinorista, admin, ahora);
        entityManager.persist(listaMinorista);

        ListaPrecio listaMayorista = new ListaPrecio();
        listaMayorista.setCodigo("MAY");
        listaMayorista.setDenominacion("Mayorista");
        completarAuditoria(listaMayorista, admin, ahora);
        entityManager.persist(listaMayorista);

        ListaPrecioArticulo primerMinorista = null;
        ListaPrecioArticulo segundoMinorista = null;

        for (int i = 1; i <= 100; i++) {
            Articulo art = new Articulo();
            art.setCodigo(String.format("PROD-%03d", i));
            art.setDenominacion(String.format("Producto %03d", i));
            art.setMarca(marcaGen);
            art.setRubro(rubroGen);
            completarAuditoria(art, admin, ahora);
            entityManager.persist(art);

            double precioMinorista = Math.round((500.0 + (i * 50.0)) * 100.0) / 100.0;
            double precioMayorista = Math.round((precioMinorista * 0.85) * 100.0) / 100.0;

            ListaPrecioArticulo lpaMin = new ListaPrecioArticulo();
            lpaMin.setListaPrecio(listaMinorista);
            lpaMin.setArticulo(art);
            lpaMin.setPrecioVenta(precioMinorista);
            completarAuditoria(lpaMin, admin, ahora);
            lpaMin = listaPrecioArticuloRepository.save(lpaMin);

            ListaPrecioArticulo lpaMay = new ListaPrecioArticulo();
            lpaMay.setListaPrecio(listaMayorista);
            lpaMay.setArticulo(art);
            lpaMay.setPrecioVenta(precioMayorista);
            completarAuditoria(lpaMay, admin, ahora);
            listaPrecioArticuloRepository.save(lpaMay);

            if (i == 1) {
                primerMinorista = lpaMin;
            } else if (i == 2) {
                segundoMinorista = lpaMin;
            }
        }

        FacturaVenta f1 = new FacturaVenta();
        f1.setNumero(1001L);
        f1.setFechaEmision(sdf.parse("2026-12-07"));
        f1.setCliente(clienteResponsableInscripto);
        f1.setCondicionIva(respInscripto);
        f1.setTipoMoneda(ars);
        f1.setPuntoVenta(pvCentral);
        f1.setEstado("BORRADOR");
        completarAuditoria(f1, admin, ahora);

        double p1 = primerMinorista.getPrecioVenta();
        double p2 = segundoMinorista.getPrecioVenta();

        FacturaVentaDetalle det1 = new FacturaVentaDetalle();
        det1.setFactura(f1);
        det1.setListaPrecioArticulo(primerMinorista);
        det1.setDescripcion(primerMinorista.getArticulo().getDenominacion());
        det1.setCantidad(2);
        det1.setPrecioUnitario(p1);
        det1.setImporteNeto(p1 * 2);
        det1.setImporteSubtotal(p1 * 2);

        FacturaVentaDetalle det2 = new FacturaVentaDetalle();
        det2.setFactura(f1);
        det2.setListaPrecioArticulo(segundoMinorista);
        det2.setDescripcion(segundoMinorista.getArticulo().getDenominacion());
        det2.setCantidad(1);
        det2.setPrecioUnitario(p2);
        det2.setImporteNeto(p2);
        det2.setImporteSubtotal(p2);

        f1.setDetalles(List.of(det1, det2));
        f1.setImporteTotal(p1 * 2 + p2);
        f1.setImporteSaldo(p1 * 2 + p2);
        facturaVentaRepository.save(f1);
    }

    private void completarAuditoria(com.utn.desarrollosoft.facturacion.entidades.AuditoriaApp ent,
                                    Usuario usuario, Date fecha) {
        ent.setFechaAlta(fecha);
        ent.setFechaModificacion(fecha);
        ent.setUsuarioCarga(usuario);
        ent.setUsuarioModificacion(usuario);
    }
}