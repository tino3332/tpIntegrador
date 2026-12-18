package com.utn.desarrollosoft.facturacion.servicios;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArcaFacturacionServiceTest {
    private static final Path TA_CACHE_FILE = Path.of("wsaa-cache.properties");

    private byte[] previousCacheFile;
    private boolean cacheFileExisted;

    @BeforeEach
    void guardarCacheExistente() throws IOException {
        cacheFileExisted = Files.exists(TA_CACHE_FILE);
        previousCacheFile = cacheFileExisted ? Files.readAllBytes(TA_CACHE_FILE) : null;
        Files.deleteIfExists(TA_CACHE_FILE);
    }

    @AfterEach
    void restaurarCacheExistente() throws IOException {
        if (cacheFileExisted) {
            Files.write(TA_CACHE_FILE, previousCacheFile);
        } else {
            Files.deleteIfExists(TA_CACHE_FILE);
        }
    }

    @Test
    void incluyeTipoYNumeroDocumentoEnSolicitudWsfe() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        List<String> solicitudesWsfe = new CopyOnWriteArrayList<>();
        AtomicReference<String> soapAction = new AtomicReference<>();
        String respuestaWsaa = "<loginCmsResponse><loginCmsReturn>"
                + "&lt;loginTicketResponse&gt;&lt;credentials&gt;"
                + "&lt;token&gt;token-de-prueba&lt;/token&gt;"
                + "&lt;sign&gt;sign-de-prueba&lt;/sign&gt;"
                + "&lt;/credentials&gt;&lt;/loginTicketResponse&gt;"
                + "</loginCmsReturn></loginCmsResponse>";
        server.createContext("/LoginCms", exchange -> {
            byte[] contenido = respuestaWsaa.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, contenido.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(contenido);
            }
        });
        server.createContext("/wsfe", exchange -> {
            String solicitud = new String(exchange.getRequestBody().readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8);
            solicitudesWsfe.add(solicitud);
            soapAction.set(exchange.getRequestHeaders().getFirst("SOAPAction"));
            String respuesta = solicitud.contains("FECompUltimoAutorizado")
                    ? "<Response><CbteNro>42</CbteNro></Response>"
                    : "<Response><Resultado>A</Resultado><CAE>74123456789012</CAE>"
                    + "<CAEFchVto>20300115</CAEFchVto><Msg>Aprobado</Msg></Response>";
            byte[] contenido = respuesta.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, contenido.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(contenido);
            }
        });
        server.start();

        try {
            ArcaFacturacionService service = new ArcaFacturacionService(new DefaultResourceLoader());
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            ReflectionTestUtils.setField(service, "wsaaUrl", baseUrl + "/LoginCms");
            ReflectionTestUtils.setField(service, "wsfeUrl", baseUrl + "/wsfe");
            ReflectionTestUtils.setField(service, "certPath", "classpath:arca/certificado_test.crt");
            ReflectionTestUtils.setField(service, "keyPath", "classpath:arca/privada_test.key");
            ReflectionTestUtils.setField(service, "fallbackCaeSiSinRed", false);

            ArcaFacturacionService.ResultadoEmisionArca resultado = service.autorizarFactura(
                    7, 1, 80, 20301112237L, new java.util.Date(), 1234.5, 1);

            assertEquals("74123456789012", resultado.cae());
            assertEquals(2, solicitudesWsfe.size());
            String solicitudCae = solicitudesWsfe.get(1);
            assertTrue(solicitudCae.contains("<DocTipo>80</DocTipo>"));
            assertTrue(solicitudCae.contains("<DocNro>20301112237</DocNro>"));
            assertTrue(solicitudCae.contains("<CbteDesde>43</CbteDesde>"));
            assertTrue(solicitudCae.contains("<ImpTotal>1234.50</ImpTotal>"));
            String netoEnviado = solicitudCae.split("<ImpNeto>")[1].split("</ImpNeto>")[0];
            assertEquals("1020.25", netoEnviado);
            assertTrue(solicitudCae.contains("<ImpIVA>214.25</ImpIVA>"));
            assertTrue(solicitudCae.contains("<Iva><AlicIva><Id>5</Id><BaseImp>1020.25</BaseImp>"
                    + "<Importe>214.25</Importe></AlicIva></Iva>"));
            assertTrue(solicitudCae.contains("<CondicionIVAReceptorId>1</CondicionIVAReceptorId>"));

            service.autorizarFactura(7, 6, 96, 12345678L, new java.util.Date(), 1234.5, 5);
            String solicitudFacturaB = solicitudesWsfe.get(3);
            assertTrue(solicitudFacturaB.contains("<ImpNeto>1020.25</ImpNeto>"));
            assertTrue(solicitudFacturaB.contains("<ImpIVA>214.25</ImpIVA>"));
            assertTrue(solicitudFacturaB.contains("<Id>5</Id>"));

            service.autorizarFactura(7, 11, 99, 0L, new java.util.Date(), 1234.567, 5);
            String solicitudFacturaC = solicitudesWsfe.get(5);
            assertTrue(solicitudFacturaC.contains("<ImpTotal>1234.57</ImpTotal>"));
            assertTrue(solicitudFacturaC.contains("<ImpNeto>1234.57</ImpNeto>"));
            assertTrue(solicitudFacturaC.contains("<ImpIVA>0.00</ImpIVA>"));
            assertFalse(solicitudFacturaC.contains("<Iva>"));
            assertEquals("\"http://ar.gov.afip.dif.FEV1/FECAESolicitar\"", soapAction.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reutilizaTokenYSignDuranteSeisHoras() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger llamadasWsaa = new AtomicInteger();
        String respuesta = "<loginCmsResponse><loginCmsReturn>"
                + "&lt;loginTicketResponse&gt;&lt;credentials&gt;"
                + "&lt;token&gt;token-de-prueba&lt;/token&gt;"
                + "&lt;sign&gt;sign-de-prueba&lt;/sign&gt;"
                + "&lt;/credentials&gt;&lt;/loginTicketResponse&gt;"
                + "</loginCmsReturn></loginCmsResponse>";
        server.createContext("/LoginCms", exchange -> {
            llamadasWsaa.incrementAndGet();
            byte[] contenido = respuesta.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, contenido.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(contenido);
            }
        });
        server.start();

        try {
            ArcaFacturacionService service = new ArcaFacturacionService(new DefaultResourceLoader());
            ReflectionTestUtils.setField(service, "wsaaUrl",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/LoginCms");
            ReflectionTestUtils.setField(service, "certPath", "classpath:arca/certificado_test.crt");
            ReflectionTestUtils.setField(service, "keyPath", "classpath:arca/privada_test.key");
            Instant antesDeSolicitar = Instant.now();

            String[] primerPar = service.obtenerTokenYSignWsaa();
            String[] segundoPar = service.obtenerTokenYSignWsaa();
            ArcaFacturacionService nuevaInstancia = new ArcaFacturacionService(new DefaultResourceLoader());
            ReflectionTestUtils.setField(nuevaInstancia, "wsaaUrl",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/LoginCms");
            ReflectionTestUtils.setField(nuevaInstancia, "certPath", "classpath:arca/certificado_test.crt");
            ReflectionTestUtils.setField(nuevaInstancia, "keyPath", "classpath:arca/privada_test.key");
            String[] parDesdeDisco = nuevaInstancia.obtenerTokenYSignWsaa();

            assertArrayEquals(new String[]{"token-de-prueba", "sign-de-prueba"}, primerPar);
            assertArrayEquals(primerPar, segundoPar);
            assertArrayEquals(primerPar, parDesdeDisco);
            assertTrue(Files.exists(TA_CACHE_FILE));
            assertEquals(1, llamadasWsaa.get());

            Instant expiracion = (Instant) ReflectionTestUtils.getField(service, "tokenExpiration");
            assertFalse(expiracion.isBefore(antesDeSolicitar.plusSeconds(6 * 60 * 60)));
            assertTrue(expiracion.isBefore(Instant.now().plusSeconds(6 * 60 * 60 + 1)));
        } finally {
            server.stop(0);
        }
    }
}