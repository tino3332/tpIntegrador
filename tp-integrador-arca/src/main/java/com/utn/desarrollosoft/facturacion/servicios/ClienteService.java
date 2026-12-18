package com.utn.desarrollosoft.facturacion.servicios;

import com.utn.desarrollosoft.facturacion.entidades.Cliente;
import com.utn.desarrollosoft.facturacion.entidades.CondicionIva;
import com.utn.desarrollosoft.facturacion.entidades.Contacto;
import com.utn.desarrollosoft.facturacion.entidades.Domicilio;
import com.utn.desarrollosoft.facturacion.entidades.Usuario;
import com.utn.desarrollosoft.facturacion.repositorios.ClienteRepository;
import com.utn.desarrollosoft.facturacion.repositorios.CondicionIvaRepository;
import com.utn.desarrollosoft.facturacion.repositorios.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ClienteService {

    private final ClienteRepository clienteRepository;
    private final CondicionIvaRepository condicionIvaRepository;
    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public List<Cliente> listarTodos() {
        return clienteRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<Cliente> buscarPorId(Long id) {
        return clienteRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public List<Cliente> buscarPorDenominacion(String denominacion) {
        if (denominacion == null || denominacion.isBlank()) {
            return clienteRepository.findAll();
        }
        return clienteRepository.findByDenominacionContainingIgnoreCase(denominacion.trim());
    }

    @Transactional
    public Cliente crearDesdePayload(Map<String, String> body) {
        Date ahora = new Date();
        Usuario admin = usuarioRepository.findByUsuario("admin")
                .orElseThrow(() -> new IllegalStateException("No existe usuario admin inicializado"));

        Contacto contacto = new Contacto();
        contacto.setEmail(body.getOrDefault("email", "sin-email@ejemplo.com"));
        contacto.setTelefono(body.getOrDefault("telefono", ""));
        contacto.setCelular(body.getOrDefault("celular", ""));

        Domicilio domicilio = new Domicilio();
        domicilio.setNombreCalle(body.getOrDefault("calle", "Sin Calle"));
        domicilio.setNumeroCalle(body.getOrDefault("numero", "0"));

        Cliente cliente = new Cliente();
        cliente.setDenominacion(body.get("denominacion"));
        cliente.setCuitCuil(body.getOrDefault("cuitCuil", "20000000000"));
        String condicionIvaNombre = body.get("condicionIva") != null && !body.get("condicionIva").isBlank()
                ? body.get("condicionIva").trim()
                : "Consumidor Final";
        CondicionIva condicionIva = condicionIvaRepository.findByDenominacionIgnoreCase(condicionIvaNombre)
                .orElseThrow(() -> new IllegalArgumentException("No existe la condición de IVA: " + condicionIvaNombre));
        cliente.setCondicionIva(condicionIva);
        cliente.setContacto(contacto);
        cliente.setDomicilio(domicilio);
        cliente.setFechaAlta(ahora);
        cliente.setFechaModificacion(ahora);
        cliente.setUsuarioCarga(admin);
        cliente.setUsuarioModificacion(admin);

        return clienteRepository.save(cliente);
    }

    @Transactional
    public Optional<Cliente> actualizarDesdePayload(Long id, Map<String, String> body) {
        return clienteRepository.findById(id).map(existente -> {
            Date ahora = new Date();
            Usuario admin = usuarioRepository.findByUsuario("admin")
                    .orElseThrow(() -> new IllegalStateException("No existe usuario admin inicializado"));

            if (body.containsKey("denominacion") && body.get("denominacion") != null) {
                existente.setDenominacion(body.get("denominacion"));
            }
            if (body.containsKey("cuitCuil") && body.get("cuitCuil") != null) {
                existente.setCuitCuil(body.get("cuitCuil"));
            }

            Contacto contacto = existente.getContacto();
            if (contacto != null) {
                if (body.containsKey("email")) contacto.setEmail(body.get("email"));
                if (body.containsKey("telefono")) contacto.setTelefono(body.get("telefono"));
                if (body.containsKey("celular")) contacto.setCelular(body.get("celular"));
            }

            Domicilio domicilio = existente.getDomicilio();
            if (domicilio != null) {
                if (body.containsKey("calle")) domicilio.setNombreCalle(body.get("calle"));
                if (body.containsKey("numero")) domicilio.setNumeroCalle(body.get("numero"));
            }

            existente.setFechaModificacion(ahora);
            existente.setUsuarioModificacion(admin);
            return clienteRepository.save(existente);
        });
    }

    @Transactional
    public boolean eliminar(Long id) {
        return clienteRepository.findById(id).map(cliente -> {
            clienteRepository.delete(cliente);
            return true;
        }).orElse(false);
    }
}