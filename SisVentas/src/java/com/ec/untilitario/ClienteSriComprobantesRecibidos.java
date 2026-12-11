package com.ec.untilitario;

import com.ec.entidad.sri.SriTipoDocumento;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Cliente HTTP del portal SRI en línea para comprobantes recibidos.
 * El SRI no publica un contrato estable; se prueban los accesos conocidos
 * (token y REST). Si hay captcha o cambio de portal, la pantalla permite TXT.
 */
public class ClienteSriComprobantesRecibidos {

    private static final Logger LOG = Logger.getLogger(ClienteSriComprobantesRecibidos.class.getName());
    private static final MediaType JSON = MediaType.parse("application/json; charset=UTF-8");
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private final MemoriaCookies cookies = new MemoriaCookies();
    private final OkHttpClient http;
    private String bearer;

    public ClienteSriComprobantesRecibidos() {
        http = new OkHttpClient.Builder()
                .cookieJar(cookies)
                .connectTimeout(25, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build();
    }

    public ResultadoDescargaSri descargar(String usuario, String clave, SriTipoDocumento tipo,
            Date inicio, Date fin) {
        ResultadoDescargaSri r = new ResultadoDescargaSri();
        r.setOk(false);
        r.setMensaje("La descarga automática del portal SRI está desactivada. Cargue el TXT y los XML desde Comprobantes SRI.");
        LOG.info("descargar() omitido: solo se aceptan archivos TXT/XML locales.");
        return r;
    }

    @SuppressWarnings("unused")
    private ResultadoDescargaSri descargarPortalDesactivado(String usuario, String clave, SriTipoDocumento tipo,
            Date inicio, Date fin) {
        ResultadoDescargaSri r = new ResultadoDescargaSri();
        if (usuario == null || usuario.trim().isEmpty() || clave == null || clave.isEmpty()) {
            r.setOk(false);
            r.setMensaje("Configure usuario y clave de SRI en línea en Configuración SRI.");
            return r;
        }
        try {
            autenticar(usuario.trim(), clave, r);
            if (bearer == null && cookies.vacio()) {
                r.setOk(false);
                if (r.getMensaje() == null) {
                    r.setMensaje("No se pudo iniciar sesión en SRI en línea. Revise usuario/clave o si el portal pide captcha.");
                }
                return r;
            }
            List<SriTxtRecibidosParser.Linea> acumulado = new ArrayList<SriTxtRecibidosParser.Linea>();
            SriTxtRecibidosParser parser = new SriTxtRecibidosParser();
            List<int[]> periodos = mesesEntre(inicio, fin);
            for (int[] ym : periodos) {
                int anio = ym[0];
                int mes = ym[1];
                String bloque = consultarPeriodo(tipo, anio, mes, r);
                if (bloque == null || bloque.trim().isEmpty()) {
                    continue;
                }
                if (pareceJson(bloque)) {
                    acumulado.addAll(desdeJson(bloque, tipo));
                } else {
                    acumulado.addAll(parser.parsear(bloque));
                }
            }
            filtrarRango(acumulado, inicio, fin);
            if (acumulado.isEmpty()) {
                r.setOk(false);
                r.setOrigen("PORTAL");
                r.setMensaje(r.getMensaje() != null
                        ? r.getMensaje()
                        : "La sesión se abrió pero el portal no devolvió comprobantes para el período. "
                        + "Puede cargar el TXT descargado a mano desde SRI en línea.");
                return r;
            }
            r.setOk(true);
            r.setOrigen("PORTAL");
            r.setContenidoTxt(parser.aTxt(acumulado));
            r.setMensaje("Se obtuvieron " + acumulado.size() + " comprobantes desde SRI en línea.");
            return r;
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Descarga SRI", e);
            r.setOk(false);
            r.setMensaje("Error al consultar SRI en línea: " + e.getMessage());
            return r;
        }
    }

    private void autenticar(String usuario, String clave, ResultadoDescargaSri r) throws IOException {
        if (loginToken("sri-en-linea", usuario, clave)
                || loginToken("sri-en-linea-publico", usuario, clave)
                || loginJson(usuario, clave)
                || loginForm(usuario, clave)) {
            r.addDetalle("Sesión SRI en línea iniciada.");
            return;
        }
        r.addDetalle("Falló autenticación automática (token/formulario).");
    }

    private boolean loginToken(String clientId, String usuario, String clave) throws IOException {
        RequestBody body = new FormBody.Builder()
                .add("grant_type", "password")
                .add("client_id", clientId)
                .add("username", usuario)
                .add("password", clave)
                .build();
        Request req = new Request.Builder()
                .url("https://srienlinea.sri.gob.ec/auth/realms/general/protocol/openid-connect/token")
                .header("User-Agent", UA)
                .header("Accept", "application/json")
                .post(body)
                .build();
        Response resp = http.newCall(req).execute();
        String txt = cuerpo(resp);
        if (!resp.isSuccessful() || txt == null) {
            return false;
        }
        try {
            JSONObject json = new JSONObject(txt);
            if (json.has("access_token")) {
                bearer = json.getString("access_token");
                return true;
            }
        } catch (Exception e) {
            return false;
        }
        return false;
    }

    private boolean loginJson(String usuario, String clave) throws IOException {
        JSONObject payload = new JSONObject();
        try {
            payload.put("usuario", usuario);
            payload.put("password", clave);
        } catch (Exception e) {
            return false;
        }
        RequestBody body = RequestBody.create(JSON, payload.toString());
        String[] urls = {
            "https://srienlinea.sri.gob.ec/sri-en-linea/rest/ReceptorGeneral/validar",
            "https://srienlinea.sri.gob.ec/sri-en-linea/SriAutenticacionWeb/iniciarSesionCaptcha"
        };
        for (String url : urls) {
            Request req = new Request.Builder()
                    .url(url)
                    .header("User-Agent", UA)
                    .header("Accept", "application/json")
                    .post(body)
                    .build();
            Response resp = http.newCall(req).execute();
            String txt = cuerpo(resp);
            if (resp.isSuccessful() && txt != null && !txt.toLowerCase().contains("captcha")
                    && !txt.toLowerCase().contains("incorrect")) {
                try {
                    JSONObject json = new JSONObject(txt);
                    if (json.has("access_token")) {
                        bearer = json.getString("access_token");
                    }
                } catch (Exception ignored) {
                }
                return true;
            }
        }
        return false;
    }

    private boolean loginForm(String usuario, String clave) throws IOException {
        String encoded = "usuario=" + enc(usuario) + "&password=" + enc(clave);
        RequestBody body = RequestBody.create(
                MediaType.parse("application/x-www-form-urlencoded; charset=UTF-8"), encoded);
        Request req = new Request.Builder()
                .url("https://srienlinea.sri.gob.ec/sri-en-linea/SriAutenticacionWeb/iniciarSesion")
                .header("User-Agent", UA)
                .post(body)
                .build();
        Response resp = http.newCall(req).execute();
        cuerpo(resp);
        return resp.isSuccessful() && !cookies.vacio();
    }

    private String consultarPeriodo(SriTipoDocumento tipo, int anio, int mes, ResultadoDescargaSri r)
            throws IOException {
        String mesTxt = mes < 10 ? "0" + mes : String.valueOf(mes);
        Integer codPortal = tipo.getStdCodigoPortal();
        String[] urls = {
            "https://srienlinea.sri.gob.ec/comprobantes-electronicos-internet/rest/ReporteComprobantesRecibidos/obtenerCompRecibidos"
            + "?anio=" + anio + "&mes=" + mes + "&dia=0&tipoComprobanteCodigo=" + codPortal,
            "https://srienlinea.sri.gob.ec/comprobantes-electronicos-internet/rest/ComprobanteRecibido/obtenerComprobantes"
            + "?anio=" + anio + "&mes=" + mes + "&dia=0&tipoComprobante=" + tipo.getStdCodigo(),
            "https://srienlinea.sri.gob.ec/comprobantes-electronicos-internet/rest/ReporteComprobantesRecibidos/generarTxt"
            + "?anio=" + anio + "&mes=" + mes + "&tipoComprobanteCodigo=" + codPortal
        };
        for (String url : urls) {
            Request.Builder b = new Request.Builder()
                    .url(url)
                    .header("User-Agent", UA)
                    .header("Accept", "application/json, text/plain, */*");
            if (bearer != null) {
                b.header("Authorization", "Bearer " + bearer);
            }
            Response resp = http.newCall(b.build()).execute();
            String txt = cuerpo(resp);
            if (resp.isSuccessful() && txt != null && txt.trim().length() > 20
                    && !txt.toLowerCase().contains("login")
                    && !txt.toLowerCase().contains("captcha")) {
                r.addDetalle("Período " + mesTxt + "/" + anio + " ok (" + resp.code() + ").");
                return txt;
            }
        }
        r.addDetalle("Sin datos en " + mesTxt + "/" + anio + ".");
        return null;
    }

    private List<SriTxtRecibidosParser.Linea> desdeJson(String raw, SriTipoDocumento tipo) {
        List<SriTxtRecibidosParser.Linea> lista = new ArrayList<SriTxtRecibidosParser.Linea>();
        JSONArray arr = extraerArreglo(raw);
        SriTxtRecibidosParser parser = new SriTxtRecibidosParser();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            SriTxtRecibidosParser.Linea l = new SriTxtRecibidosParser.Linea();
            l.tipoComprobante = primerTexto(o, "comprobante", "tipoComprobante", "tipoComprobanteDescripcion");
            if (l.tipoComprobante == null || l.tipoComprobante.isEmpty()) {
                l.tipoComprobante = tipo.getStdNombrePortal();
            }
            l.serie = primerTexto(o, "serieComprobante", "serie", "numeroComprobante");
            l.rucEmisor = primerTexto(o, "rucEmisor", "identificacionEmisor");
            l.razonSocial = primerTexto(o, "razonSocialEmisor", "razonSocial");
            l.fechaEmision = parser.parseFecha(primerTexto(o, "fechaEmision", "fecha"));
            l.fechaAutorizacion = parser.parseFecha(primerTexto(o, "fechaAutorizacion"));
            l.tipoEmision = primerTexto(o, "tipoEmision");
            l.identificacionReceptor = primerTexto(o, "identificacionReceptor", "ruc");
            l.claveAcceso = primerTexto(o, "claveAcceso", "claveDeAcceso");
            l.autorizacion = primerTexto(o, "numeroAutorizacion", "autorizacion", "numeroAutorizacionComprobante");
            l.total = primerTexto(o, "importeTotal", "total", "valor");
            if (l.claveAcceso != null && l.claveAcceso.length() >= 20) {
                lista.add(l);
            }
        }
        return lista;
    }

    private JSONArray extraerArreglo(String raw) {
        String t = raw.trim();
        try {
            if (t.startsWith("[")) {
                return new JSONArray(t);
            }
            JSONObject o = new JSONObject(t);
            String[] keys = {"comprobantes", "data", "lista", "resultado", "content", "items"};
            for (String k : keys) {
                if (o.has(k) && o.get(k) instanceof JSONArray) {
                    return o.getJSONArray(k);
                }
            }
        } catch (Exception e) {
            LOG.log(Level.FINE, raw, e);
        }
        return new JSONArray();
    }

    private String primerTexto(JSONObject o, String... keys) {
        for (String k : keys) {
            if (o.has(k) && !o.isNull(k)) {
                try {
                    return String.valueOf(o.get(k)).trim();
                } catch (JSONException ex) {
                    Logger.getLogger(ClienteSriComprobantesRecibidos.class.getName()).log(Level.SEVERE, null, ex);
                }
            }
        }
        return "";
    }

    private void filtrarRango(List<SriTxtRecibidosParser.Linea> lista, Date inicio, Date fin) {
        Calendar a = Calendar.getInstance();
        a.setTime(inicio);
        a.set(Calendar.HOUR_OF_DAY, 0);
        a.set(Calendar.MINUTE, 0);
        a.set(Calendar.SECOND, 0);
        a.set(Calendar.MILLISECOND, 0);
        Calendar b = Calendar.getInstance();
        b.setTime(fin);
        b.set(Calendar.HOUR_OF_DAY, 23);
        b.set(Calendar.MINUTE, 59);
        b.set(Calendar.SECOND, 59);
        Date di = a.getTime();
        Date df = b.getTime();
        Iterator<SriTxtRecibidosParser.Linea> it = lista.iterator();
        while (it.hasNext()) {
            SriTxtRecibidosParser.Linea l = it.next();
            if (l.fechaEmision != null && (l.fechaEmision.before(di) || l.fechaEmision.after(df))) {
                it.remove();
            }
        }
    }

    private List<int[]> mesesEntre(Date inicio, Date fin) {
        List<int[]> lista = new ArrayList<int[]>();
        Calendar c = Calendar.getInstance();
        c.setTime(inicio);
        c.set(Calendar.DAY_OF_MONTH, 1);
        Calendar end = Calendar.getInstance();
        end.setTime(fin);
        end.set(Calendar.DAY_OF_MONTH, 1);
        while (!c.after(end)) {
            lista.add(new int[]{c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1});
            c.add(Calendar.MONTH, 1);
        }
        return lista;
    }

    private boolean pareceJson(String s) {
        String t = s.trim();
        return t.startsWith("{") || t.startsWith("[");
    }

    private String cuerpo(Response resp) throws IOException {
        try {
            if (resp.body() == null) {
                return null;
            }
            return resp.body().string();
        } finally {
            resp.close();
        }
    }

    private String enc(String v) throws IOException {
        return URLEncoder.encode(v, "UTF-8");
    }

    private static class MemoriaCookies implements CookieJar {

        private final Map<String, List<Cookie>> store = new LinkedHashMap<String, List<Cookie>>();

        public synchronized void saveFromResponse(HttpUrl url, List<Cookie> cookies) {
            store.put(url.host(), new ArrayList<Cookie>(cookies));
        }

        public synchronized List<Cookie> loadForRequest(HttpUrl url) {
            List<Cookie> all = new ArrayList<Cookie>();
            for (List<Cookie> lista : store.values()) {
                all.addAll(lista);
            }
            return all;
        }

        synchronized boolean vacio() {
            return store.isEmpty();
        }
    }
}
