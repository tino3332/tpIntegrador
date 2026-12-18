package com.utn.desarrollosoft.facturacion.controladores;

import com.utn.desarrollosoft.facturacion.entidades.Cliente;
import com.utn.desarrollosoft.facturacion.servicios.ClienteService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@CrossOrigin(origins = "*", allowedHeaders = "*")
@RestController
@RequestMapping("/api/clientes")
@RequiredArgsConstructor
public class ClienteController {

    private final ClienteService clienteService;

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> listar(
            @RequestParam(required = false) String denominacion) {
        List<Cliente> clientes = (denominacion != null && !denominacion.isBlank())
                ? clienteService.buscarPorDenominacion(denominacion)
                : clienteService.listarTodos();

        List<Map<String, Object>> resultado = clientes.stream()
                .map(this::toMap)
                .collect(Collectors.toList());
        return ResponseEntity.ok(resultado);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> obtenerPorId(@PathVariable Long id) {
        return clienteService.buscarPorId(id)
                .map(cliente -> ResponseEntity.ok(toMap(cliente)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> crear(@RequestBody Map<String, String> body) {
        Cliente creado = clienteService.crearDesdePayload(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(toMap(creado));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> actualizar(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        return clienteService.actualizarDesdePayload(id, body)
                .map(cliente -> ResponseEntity.ok(toMap(cliente)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        return clienteService.eliminar(id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    private Map<String, Object> toMap(Cliente cliente) {
        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("id", cliente.getId());
        resultado.put("denominacion", cliente.getDenominacion());
        resultado.put("cuitCuil", cliente.getCuitCuil());
        return resultado;
    }
}