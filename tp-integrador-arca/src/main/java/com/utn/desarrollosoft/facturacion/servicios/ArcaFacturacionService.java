package com.utn.desarrollosoft.facturacion.servicios;

import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Security;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ArcaFacturacionService {

    public record ResultadoEmisionArca(
            String cae,
            String fechaVencimientoCae,
            String resultado,
            String observaciones
    ) {}

    private final ResourceLoader resourceLoader;
    private static final Path TA_CACHE_FILE = Path.of("wsaa-cache.properties");
    private String cachedToken;
    private String cachedSign;
    private Instant tokenExpiration;

    @Value("${arca.cuit:20291126198}")
    private long cuit;

    @Value("${arca.wsaa.url:https://wsaahomo.afip.gov.ar/ws/services/LoginCms}")
    private String wsaaUrl;

    @Value("${arca.wsfe.url:https://wswhomo.afip.gov.ar/wsfev1/service.asmx}")
    private String wsfeUrl;

    @Value("${arca.cert.path:classpath:arca/certificado_test.crt}")
    private String certPath;

    @Value("${arca.key.path:classpath:arca/privada_test.key}")
    private String keyPath;

    @Value("${arca.fallback-cae-si-sin-red:false}")
    private boolean fallbackCaeSiSinRed;

    public ArcaFacturacionService(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    public ResultadoEmisionArca autorizarFactura(
            int puntoVenta,
            int cbteTipo,
            int docTipo,
            long docNro,
            Date fechaEmision,
            double importeTotal,
            Integer condicionIvaReceptorId
    ) {
        try {
            String[] tokenSign = obtenerTokenYSignWsaa();
            String token = tokenSign[0];
            String sign = tokenSign[1];

            long ultimoCbte = consultarUltimoAutorizado(token, sign, puntoVenta, cbteTipo);
            long nuevoCbte = ultimoCbte + 1;
            int condIvaId = condicionIvaReceptorId != null && condicionIvaReceptorId > 0
                    ? condicionIvaReceptorId
                    : 5;

            return solicitarCaeWsfe(
                    token, sign, puntoVenta, cbteTipo, nuevoCbte, docTipo, docNro,
                    fechaEmision, importeTotal, condIvaId);
        } catch (Exception ex) {
            if (fallbackCaeSiSinRed) {
                String fechaVto = new SimpleDateFormat("yyyyMMdd").format(
                        new Date(System.currentTimeMillis() + 10L * 24 * 60 * 60 * 1000)
                );
                return new ResultadoEmisionArca(
                        "74123456789012",
                        fechaVto,
                        "A",
                        "Modo contingencia/homologacion sin conexion externa: " + ex.getMessage()
                );
            }
            throw new IllegalStateException("Error al comunicar con ARCA/AFIP: " + ex.getMessage(), ex);
        }
    }

    public synchronized String[] obtenerTokenYSignWsaa() throws Exception {
        if (cachedToken == null) {
            cargarCacheDesdeDisco();
        }
        if (tieneTokenSignVigente()) {
            return new String[]{cachedToken, cachedSign};
        }

        if (Security.getProvider("BC") == null) {
            Security.addProvider(new BouncyCastleProvider());
        }

        PrivateKey privateKey = cargarClavePrivada(keyPath);
        X509Certificate cert = cargarCertificado(certPath);

        ZonedDateTime now = ZonedDateTime.now();
        String genTime = now.minusMinutes(5).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        String expTime = now.plusMinutes(10).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);

        String traXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<loginTicketRequest version=\"1.0\">"
                + "<header>"
                + "<uniqueId>" + (System.currentTimeMillis() / 1000) + "</uniqueId>"
                + "<generationTime>" + genTime + "</generationTime>"
                + "<expirationTime>" + expTime + "</expirationTime>"
                + "</header>"
                + "<service>wsfe</service>"
                + "</loginTicketRequest>";

        CMSSignedDataGenerator gen = new CMSSignedDataGenerator();
        ContentSigner sha256Signer = new JcaContentSignerBuilder("SHA256withRSA")
                .setProvider("BC")
                .build(privateKey);

        gen.addSignerInfoGenerator(
                new JcaSignerInfoGeneratorBuilder(
                        new JcaDigestCalculatorProviderBuilder().setProvider("BC").build()
                ).build(sha256Signer, cert)
        );
        gen.addCertificates(new JcaCertStore(Collections.singletonList(cert)));

        CMSSignedData signedData = gen.generate(
                new CMSProcessableByteArray(traXml.getBytes(StandardCharsets.UTF_8)),
                true
        );

        String cmsBase64 = Base64.getEncoder().encodeToString(signedData.getEncoded());

        String soapEnvelope = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                + "xmlns:nso=\"http://wsaa.afip.gov.ar/ws/services/LoginCms\">"
                + "<soapenv:Header/>"
                + "<soapenv:Body>"
                + "<nso:loginCms><nso:in0>" + cmsBase64 + "</nso:in0></nso:loginCms>"
                + "</soapenv:Body>"
                + "</soapenv:Envelope>";

        String xmlResponse;
        try {
            xmlResponse = enviarSoap(wsaaUrl, soapEnvelope, "");
        } catch (Exception ex) {
            if (esAlreadyAuthenticated(ex.getMessage()) && tieneTokenSignVigente()) {
                return new String[]{cachedToken, cachedSign};
            }
            throw ex;
        }
        String xmlLimpio = xmlResponse.replace("&lt;", "<").replace("&gt;", ">");
        if (esAlreadyAuthenticated(xmlLimpio)) {
            if (tieneTokenSignVigente()) {
                return new String[]{cachedToken, cachedSign};
            }
            throw new IllegalStateException(
                    "WSAA indica coe.alreadyAuthenticated, pero no hay un token/sign vigente en caché");
        }

        String token = extraerTag(xmlLimpio, "token");
        String sign = extraerTag(xmlLimpio, "sign");
        if (token == null || sign == null) {
            throw new IllegalStateException("No se pudo extraer token/sign de WSAA: " + xmlLimpio);
        }
        cachedToken = token;
        cachedSign = sign;
        tokenExpiration = Instant.now().plusSeconds(6L * 60 * 60);
        guardarCacheEnDisco();
        return new String[]{cachedToken, cachedSign};
    }

    private void cargarCacheDesdeDisco() {
        if (!Files.exists(TA_CACHE_FILE)) return;
        try {
            Properties props = new Properties();
            try (InputStream in = Files.newInputStream(TA_CACHE_FILE)) {
                props.load(in);
            }
            String t = props.getProperty("token");
            String s = props.getProperty("sign");
            String exp = props.getProperty("expiration");
            if (t != null && s != null && exp != null) {
                Instant expInstant = Instant.parse(exp);
                if (Instant.now().isBefore(expInstant)) {
                    this.cachedToken = t;
                    this.cachedSign = s;
                    this.tokenExpiration = expInstant;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void guardarCacheEnDisco() {
        if (cachedToken == null || cachedSign == null || tokenExpiration == null) return;
        try {
            Properties props = new Properties();
            props.setProperty("token", cachedToken);
            props.setProperty("sign", cachedSign);
            props.setProperty("expiration", tokenExpiration.toString());
            try (OutputStream out = Files.newOutputStream(TA_CACHE_FILE)) {
                props.store(out, "WSAA TA Cache");
            }
        } catch (Exception ignored) {
        }
    }

    private boolean tieneTokenSignVigente() {
        return cachedToken != null
                && cachedSign != null
                && tokenExpiration != null
                && Instant.now().isBefore(tokenExpiration);
    }

    private boolean esAlreadyAuthenticated(String contenido) {
        return contenido != null && contenido.toLowerCase(Locale.ROOT).contains("coe.alreadyauthenticated");
    }

    private long consultarUltimoAutorizado(String token, String sign, int ptoVta, int cbteTipo) throws Exception {
        String soapXml = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<soap:Envelope xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" "
                + "xmlns:xsd=\"http://www.w3.org/2001/XMLSchema\" "
                + "xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                + "<soap:Body>"
                + "<FECompUltimoAutorizado xmlns=\"http://ar.gov.afip.dif.FEV1/\">"
                + "<Auth>"
                + "<Token>" + escaparXml(token) + "</Token>"
                + "<Sign>" + escaparXml(sign) + "</Sign>"
                + "<Cuit>" + cuit + "</Cuit>"
                + "</Auth>"
                + "<PtoVta>" + ptoVta + "</PtoVta>"
                + "<CbteTipo>" + cbteTipo + "</CbteTipo>"
                + "</FECompUltimoAutorizado>"
                + "</soap:Body>"
                + "</soap:Envelope>";

        String resp = enviarSoap(wsfeUrl, soapXml, "http://ar.gov.afip.dif.FEV1/FECompUltimoAutorizado");
        String cbteNroStr = extraerTag(resp, "CbteNro");
        return cbteNroStr != null ? Long.parseLong(cbteNroStr.trim()) : 0L;
    }

    private ResultadoEmisionArca solicitarCaeWsfe(
            String token,
            String sign,
            int ptoVta,
            int cbteTipo,
            long cbteNro,
            int docTipo,
            long docNro,
            Date fechaEmision,
            double importeTotal,
            int condicionIvaReceptorId
    ) throws Exception {
        String fechaCbte = new SimpleDateFormat("yyyyMMdd").format(fechaEmision != null ? fechaEmision : new Date());

        boolean discriminaIva = (cbteTipo == 1 || cbteTipo == 6) && importeTotal > 0;
        double impNetoVal;
        double impIvaVal;
        double impTotalVal;
        String bloqueIvaXml = "";

        if (discriminaIva) {
            impNetoVal = Math.round((importeTotal / 1.21) * 100.0) / 100.0;
            impIvaVal = Math.round((importeTotal - impNetoVal) * 100.0) / 100.0;
            impTotalVal = Math.round((impNetoVal + impIvaVal) * 100.0) / 100.0;

            String baseImpFmt = String.format(Locale.US, "%.2f", impNetoVal);
            String ivaImpFmt = String.format(Locale.US, "%.2f", impIvaVal);

            bloqueIvaXml = "<Iva>"
                    + "<AlicIva>"
                    + "<Id>5</Id>"
                    + "<BaseImp>" + baseImpFmt + "</BaseImp>"
                    + "<Importe>" + ivaImpFmt + "</Importe>"
                    + "</AlicIva>"
                    + "</Iva>";
        } else {
            impTotalVal = Math.round(importeTotal * 100.0) / 100.0;
            impNetoVal = impTotalVal;
            impIvaVal = 0.0;
        }

        String totalFmt = String.format(Locale.US, "%.2f", impTotalVal);
        String netoFmt = String.format(Locale.US, "%.2f", impNetoVal);
        String ivaFmt = String.format(Locale.US, "%.2f", impIvaVal);

        String soapXml = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<soap:Envelope xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" "
                + "xmlns:xsd=\"http://www.w3.org/2001/XMLSchema\" "
                + "xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                + "<soap:Body>"
                + "<FECAESolicitar xmlns=\"http://ar.gov.afip.dif.FEV1/\">"
                + "<Auth>"
                + "<Token>" + escaparXml(token) + "</Token>"
                + "<Sign>" + escaparXml(sign) + "</Sign>"
                + "<Cuit>" + cuit + "</Cuit>"
                + "</Auth>"
                + "<FeCAEReq>"
                + "<FeCabReq>"
                + "<CantReg>1</CantReg>"
                + "<PtoVta>" + ptoVta + "</PtoVta>"
                + "<CbteTipo>" + cbteTipo + "</CbteTipo>"
                + "</FeCabReq>"
                + "<FeDetReq>"
                + "<FECAEDetRequest>"
                + "<Concepto>1</Concepto>"
                + "<DocTipo>" + docTipo + "</DocTipo>"
                + "<DocNro>" + docNro + "</DocNro>"
                + "<CbteDesde>" + cbteNro + "</CbteDesde>"
                + "<CbteHasta>" + cbteNro + "</CbteHasta>"
                + "<CbteFch>" + fechaCbte + "</CbteFch>"
                + "<ImpTotal>" + totalFmt + "</ImpTotal>"
                + "<ImpTotConc>0.00</ImpTotConc>"
                + "<ImpNeto>" + netoFmt + "</ImpNeto>"
                + "<ImpOpEx>0.00</ImpOpEx>"
                + "<ImpTrib>0.00</ImpTrib>"
                + "<ImpIVA>" + ivaFmt + "</ImpIVA>"
                + bloqueIvaXml
                + "<MonId>PES</MonId>"
                + "<MonCotiz>1.000</MonCotiz>"
                + "<CondicionIVAReceptorId>" + condicionIvaReceptorId + "</CondicionIVAReceptorId>"
                + "</FECAEDetRequest>"
                + "</FeDetReq>"
                + "</FeCAEReq>"
                + "</FECAESolicitar>"
                + "</soap:Body>"
                + "</soap:Envelope>";

        String resp = enviarSoap(wsfeUrl, soapXml, "http://ar.gov.afip.dif.FEV1/FECAESolicitar");
        String resultado = extraerTag(resp, "Resultado");
        String cae = extraerTag(resp, "CAE");
        String vto = extraerTag(resp, "CAEFchVto");
        String obs = extraerTag(resp, "Msg");

        if (!"A".equalsIgnoreCase(resultado) || cae == null || cae.isBlank()) {
            throw new IllegalStateException("Comprobante no aprobado por ARCA/AFIP. Resultado=" + resultado + " Obs=" + obs);
        }

        return new ResultadoEmisionArca(cae.trim(), vto != null ? vto.trim() : "", resultado.trim(), obs);
    }

    private PrivateKey cargarClavePrivada(String path) throws Exception {
        Resource resource = resourceLoader.getResource(path);
        String pem = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String base64 = pem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("-----BEGIN RSA PRIVATE KEY-----", "")
                .replace("-----END RSA PRIVATE KEY-----", "")
                .replaceAll("\\s+", "");
        byte[] keyBytes = Base64.getDecoder().decode(base64);
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(keyBytes);
        return KeyFactory.getInstance("RSA").generatePrivate(spec);
    }

    private X509Certificate cargarCertificado(String path) throws Exception {
        Resource resource = resourceLoader.getResource(path);
        try (InputStream is = resource.getInputStream()) {
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            return (X509Certificate) cf.generateCertificate(is);
        }
    }

    private String enviarSoap(String urlStr, String soapXml, String soapAction) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "text/xml; charset=utf-8");
        conn.setRequestProperty("SOAPAction", soapAction != null ? "\"" + soapAction + "\"" : "\"\"");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setDoOutput(true);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(soapXml.getBytes(StandardCharsets.UTF_8));
        }

        int status = conn.getResponseCode();
        InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            if (status >= 400) {
                throw new IllegalStateException("HTTP " + status + " desde ARCA: " + sb);
            }
            return sb.toString();
        }
    }

    private String extraerTag(String xml, String tag) {
        if (xml == null) return null;
        Pattern p = Pattern.compile("<(?:[a-zA-Z0-9_]+:)?" + tag + ">(.*?)</(?:[a-zA-Z0-9_]+:)?" + tag + ">", Pattern.DOTALL);
        Matcher m = p.matcher(xml);
        return m.find() ? m.group(1) : null;
    }

    private String escaparXml(String s) {
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}