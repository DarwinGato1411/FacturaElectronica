package com.ec.controlador.vistas;

import com.ec.entidad.Tipoambiente;
import com.ec.entidad.sri.SriComprobanteRecibido;
import com.ec.entidad.sri.SriDescargaLote;
import com.ec.entidad.sri.SriTipoDocumento;
import com.ec.seguridad.EnumSesion;
import com.ec.seguridad.UserCredential;
import com.ec.servicio.ServicioSriDescarga;
import com.ec.servicio.ServicioSriEstructura;
import com.ec.servicio.ServicioTipoAmbiente;
import com.ec.untilitario.ArchivoUtils;
import com.ec.untilitario.RidePdfDesdeXml;
import com.ec.untilitario.SriTxtRecibidosParser;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import org.zkoss.bind.annotation.BindingParam;
import org.zkoss.bind.annotation.Command;
import org.zkoss.bind.annotation.Init;
import org.zkoss.bind.annotation.NotifyChange;
import org.zkoss.bind.annotation.QueryParam;
import org.zkoss.util.media.AMedia;
import org.zkoss.zk.ui.Executions;
import org.zkoss.zk.ui.Sessions;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Fileupload;
import org.zkoss.zul.Iframe;
import org.zkoss.zul.Textbox;
import org.zkoss.zul.Window;

public class DescargaSriVm {

    private final ServicioSriEstructura servicioEstructura = new ServicioSriEstructura();
    private final ServicioSriDescarga servicio = new ServicioSriDescarga();
    private final ServicioTipoAmbiente servicioTipoAmbiente = new ServicioTipoAmbiente();
    private final SriTxtRecibidosParser parser = new SriTxtRecibidosParser();

    private String codigoTipo = "01";
    private SriTipoDocumento tipoDocumento;
    private Date inicio;
    private Date fin;
    private String mensajeEstado = "";
    private List<SriComprobanteRecibido> lista = new ArrayList<SriComprobanteRecibido>();
    private Tipoambiente ambiente;

    @Init
    public void init(@QueryParam("tipo") String tipo) {
        servicioEstructura.asegurarTablas();
        if (tipo != null && tipo.trim().length() == 2) {
            codigoTipo = tipo.trim();
        }
        tipoDocumento = servicio.findTipo(codigoTipo);
        if (tipoDocumento == null) {
            codigoTipo = "01";
            tipoDocumento = servicio.findTipo(codigoTipo);
        }
        ambiente = servicioTipoAmbiente.FindALlTipoambiente();
        Calendar cal = Calendar.getInstance();
        fin = ArchivoUtils.recuperarFecha(cal.getTime(), "fin");
        cal.set(Calendar.DAY_OF_MONTH, 1);
        inicio = ArchivoUtils.recuperarFecha(cal.getTime(), "inicio");
        buscar();
    }

    @Command
    @NotifyChange({"lista", "mensajeEstado"})
    public void buscar() {
        lista = servicio.findPorTipoYFecha(codigoTipo, inicio, fin, ambiente);
        mensajeEstado = lista.size() + " comprobantes de " + nombreTipo() + " en el período.";
    }

    @Command
    @NotifyChange({"lista", "mensajeEstado"})
    public void cargarTxt() {
        org.zkoss.util.media.Media media = Fileupload.get("TXT de comprobantes recibidos del SRI", "Subir TXT");
        if (media == null) {
            return;
        }
        String nombre = media.getName() == null ? "" : media.getName().toLowerCase();
        if (!nombre.contains(".txt") && !"txt".equalsIgnoreCase(media.getFormat())) {
            Clients.showNotification("Seleccione un archivo .txt",
                    Clients.NOTIFICATION_TYPE_ERROR, null, "middle_center", 4000, true);
            return;
        }
        String contenido;
        try {
            contenido = media.getStringData();
        } catch (Exception e) {
            contenido = new String(media.getByteData(), Charset.forName("ISO-8859-1"));
        }
        persistirTxt(contenido, "TXT", "Archivo " + media.getName() + " importado.");
    }

    @Command
    @NotifyChange({"lista", "mensajeEstado"})
    public void cargarXml() {
        org.zkoss.util.media.Media[] medias = Fileupload.get(20);
        if (medias == null || medias.length == 0) {
            return;
        }
        if (ambiente == null) {
            ambiente = servicioTipoAmbiente.FindALlTipoambiente();
        }
        if (ambiente == null) {
            Clients.showNotification("No hay ambiente SRI activo.",
                    Clients.NOTIFICATION_TYPE_ERROR, null, "middle_center", 4000, true);
            return;
        }
        String base = ambiente.getAmDirBaseArchivos() != null
                ? ambiente.getAmDirBaseArchivos() : System.getProperty("java.io.tmpdir");
        String folder = base + File.separator + "COMPRASDESCARGADAS"
                + File.separator + codigoTipo;
        new File(folder).mkdirs();
        int ok = 0;
        int fail = 0;
        String ultimoError = "";
        for (int i = 0; i < medias.length; i++) {
            org.zkoss.util.media.Media media = medias[i];
            if (media == null) {
                continue;
            }
            String nombre = media.getName() == null ? "" : media.getName().toLowerCase();
            if (!nombre.endsWith(".xml") && !"xml".equalsIgnoreCase(media.getFormat())) {
                fail++;
                ultimoError = "Solo se aceptan archivos .xml (" + media.getName() + ")";
                continue;
            }
            try {
                String xml = leerMedia(media);
                String clave = extraerTag(xml, "claveAcceso");
                if (clave.length() < 20) {
                    clave = extraerTag(xml, "numeroAutorizacion");
                }
                if (clave.length() < 20) {
                    fail++;
                    ultimoError = "XML sin clave de acceso: " + media.getName();
                    continue;
                }
                String path = folder + File.separator + clave + ".xml";
                FileOutputStream out = new FileOutputStream(path);
                out.write(xml.getBytes("UTF-8"));
                out.close();
                SriComprobanteRecibido item = servicio.findByClave(clave, ambiente);
                if (item == null) {
                    item = new SriComprobanteRecibido();
                    item.setStdCodigo(codigoTipo);
                    item.setCodTipoambiente(ambiente);
                    item.setScrTipoComprobante(extraerTag(xml, "codDoc"));
                    item.setScrSerie(extraerTag(xml, "estab") + "-" + extraerTag(xml, "ptoEmi")
                            + "-" + extraerTag(xml, "secuencial"));
                    item.setScrRucEmisor(extraerTag(xml, "ruc"));
                    item.setScrRazonSocial(extraerTag(xml, "razonSocial"));
                    item.setScrFechaEmision(parser.parseFecha(extraerTag(xml, "fechaEmision")));
                    item.setScrIdentificacionReceptor(primerValor(xml,
                            new String[]{"identificacionComprador", "identificacionSujetoRetenido",
                                "identificacionDestinatario"}));
                    item.setScrClaveAcceso(clave);
                    item.setScrAutorizacion(extraerTag(xml, "numeroAutorizacion"));
                    item.setScrTotal(primerValor(xml, new String[]{"importeTotal", "valorTotal"}));
                    item.setScrEstadoClasificacion("PENDIENTE");
                    item.setScrFechaRegistro(new Date());
                }
                item.setScrXmlDescargado(Boolean.TRUE);
                item.setScrRutaXml(path);
                if (item.getScrId() == null) {
                    servicio.crearComprobante(item);
                } else {
                    servicio.modificarComprobante(item);
                }
                ok++;
            } catch (Exception e) {
                fail++;
                ultimoError = e.getClass().getSimpleName()
                        + (e.getMessage() == null ? "" : ": " + e.getMessage());
            }
        }
        buscar();
        mensajeEstado = "XML cargados: " + ok + ". Omitidos: " + fail + "."
                + (ultimoError.isEmpty() ? "" : " Último error: " + ultimoError);
        Clients.showNotification(mensajeEstado,
                Clients.NOTIFICATION_TYPE_INFO, null, "middle_center", 5000, true);
    }

    private static String leerMedia(org.zkoss.util.media.Media media) {
        try {
            return media.getStringData();
        } catch (Exception e) {
            return new String(media.getByteData(), Charset.forName("UTF-8"));
        }
    }

    private static String extraerTag(String xml, String tag) {
        if (xml == null || tag == null) {
            return "";
        }
        String abierto = "<" + tag;
        int i = xml.indexOf(abierto);
        if (i < 0) {
            i = xml.toLowerCase().indexOf("<" + tag.toLowerCase());
        }
        if (i < 0) {
            return "";
        }
        int gt = xml.indexOf('>', i);
        if (gt < 0) {
            return "";
        }
        int fin = xml.indexOf("</", gt);
        if (fin < 0) {
            return "";
        }
        return xml.substring(gt + 1, fin).replaceAll("<[^>]+>", "").trim();
    }

    private static String primerValor(String xml, String[] tags) {
        for (int i = 0; i < tags.length; i++) {
            String v = extraerTag(xml, tags[i]);
            if (!v.isEmpty()) {
                return v;
            }
        }
        return "";
    }

    @Command
    public void verXml(@BindingParam("valor") SriComprobanteRecibido item) {
        try {
            File f = archivoXml(item);
            if (f == null) {
                Clients.showNotification("Cargue el XML de este comprobante.",
                        Clients.NOTIFICATION_TYPE_WARNING, null, "middle_center", 4000, true);
                return;
            }
            String xml = RidePdfDesdeXml.prettyXml(RidePdfDesdeXml.leerXml(f));
            Window w = new Window("XML " + nvl(item.getScrClaveAcceso()), "normal", true);
            w.setWidth("92%");
            w.setHeight("90%");
            w.setClosable(true);
            w.setSizable(true);
            w.setMaximizable(true);
            Textbox tb = new Textbox(xml);
            tb.setMultiline(true);
            tb.setReadonly(true);
            tb.setWidth("100%");
            tb.setHeight("100%");
            tb.setStyle("font-family:Consolas,monospace;font-size:12px;height:100%;");
            w.appendChild(tb);
            w.setPage(Executions.getCurrent().getDesktop().getFirstPage());
            w.doModal();
        } catch (Exception e) {
            Clients.showNotification("No se pudo leer el XML: " + e.getMessage(),
                    Clients.NOTIFICATION_TYPE_ERROR, null, "middle_center", 5000, true);
        }
    }

    @Command
    public void verRide(@BindingParam("valor") SriComprobanteRecibido item) {
        try {
            File f = archivoXml(item);
            if (f == null) {
                Clients.showNotification("Cargue el XML de este comprobante.",
                        Clients.NOTIFICATION_TYPE_WARNING, null, "middle_center", 4000, true);
                return;
            }
            byte[] pdf = RidePdfDesdeXml.generar(RidePdfDesdeXml.leerXml(f));
            File pdfFile = new File(f.getParentFile(), nvl(item.getScrClaveAcceso()) + ".pdf");
            FileOutputStream out = new FileOutputStream(pdfFile);
            out.write(pdf);
            out.close();
            AMedia media = new AMedia(pdfFile.getName(), "pdf", "application/pdf", pdf);
            Window w = new Window("RIDE " + nvl(item.getScrSerie()), "normal", true);
            w.setWidth("92%");
            w.setHeight("92%");
            w.setClosable(true);
            w.setSizable(true);
            w.setMaximizable(true);
            Iframe iframe = new Iframe();
            iframe.setWidth("100%");
            iframe.setHeight("100%");
            iframe.setContent(media);
            w.appendChild(iframe);
            w.setPage(Executions.getCurrent().getDesktop().getFirstPage());
            w.doModal();
        } catch (Exception e) {
            Clients.showNotification("No se pudo armar el RIDE: " + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : ": " + e.getMessage()),
                    Clients.NOTIFICATION_TYPE_ERROR, null, "middle_center", 6000, true);
        }
    }

    private File archivoXml(SriComprobanteRecibido item) {
        if (item == null) {
            return null;
        }
        File f = RidePdfDesdeXml.archivoXml(item.getScrRutaXml());
        if (f != null) {
            return f;
        }
        if (item.getScrClaveAcceso() == null) {
            return null;
        }
        if (ambiente == null) {
            ambiente = servicioTipoAmbiente.FindALlTipoambiente();
        }
        if (ambiente == null) {
            return null;
        }
        String base = ambiente.getAmDirBaseArchivos() != null
                ? ambiente.getAmDirBaseArchivos() : System.getProperty("java.io.tmpdir");
        return RidePdfDesdeXml.archivoXml(base + File.separator + "COMPRASDESCARGADAS"
                + File.separator + codigoTipo + File.separator + item.getScrClaveAcceso() + ".xml");
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private void persistirTxt(String contenido, String origen, String mensajeOk) {
        if (ambiente == null) {
            ambiente = servicioTipoAmbiente.FindALlTipoambiente();
        }
        if (ambiente == null) {
            Clients.showNotification("No hay ambiente SRI activo para asociar los documentos.",
                    Clients.NOTIFICATION_TYPE_ERROR, null, "middle_center", 4000, true);
            return;
        }
        List<SriTxtRecibidosParser.Linea> lineas = parser.parsear(contenido);
        if (lineas.isEmpty()) {
            mensajeEstado = "El archivo no tiene filas reconocibles.";
            Clients.showNotification(mensajeEstado,
                    Clients.NOTIFICATION_TYPE_ERROR, null, "middle_center", 4000, true);
            return;
        }
        SriDescargaLote lote = new SriDescargaLote();
        lote.setStdCodigo(codigoTipo);
        lote.setCodTipoambiente(ambiente);
        lote.setSdlFechaInicio(inicio);
        lote.setSdlFechaFin(fin);
        lote.setSdlFechaEjecucion(new Date());
        lote.setSdlOrigen(origen);
        lote.setSdlEstado("OK");
        lote.setSdlMensaje(mensajeOk);
        lote.setSdlUsuario(usuarioSesion());
        lote.setSdlCantidad(lineas.size());
        String ruta = guardarArchivo(contenido);
        lote.setSdlRutaArchivo(ruta);
        int nuevos = 0;
        int duplicados = 0;
        lote = servicio.crearLote(lote);
        for (SriTxtRecibidosParser.Linea linea : lineas) {
            if (servicio.findByClave(linea.claveAcceso, ambiente) != null) {
                duplicados++;
                continue;
            }
            SriComprobanteRecibido item = new SriComprobanteRecibido();
            item.setStdCodigo(codigoTipo);
            item.setCodTipoambiente(ambiente);
            item.setSdlId(lote.getSdlId());
            item.setScrTipoComprobante(linea.tipoComprobante);
            item.setScrSerie(linea.serie);
            item.setScrRucEmisor(linea.rucEmisor);
            item.setScrRazonSocial(linea.razonSocial);
            item.setScrFechaEmision(linea.fechaEmision);
            item.setScrFechaAutorizacion(linea.fechaAutorizacion);
            item.setScrTipoEmision(linea.tipoEmision);
            item.setScrIdentificacionReceptor(linea.identificacionReceptor);
            item.setScrClaveAcceso(linea.claveAcceso);
            item.setScrAutorizacion(linea.autorizacion);
            item.setScrTotal(linea.total);
            item.setScrEstadoClasificacion("PENDIENTE");
            item.setScrXmlDescargado(Boolean.FALSE);
            item.setScrFechaRegistro(new Date());
            servicio.crearComprobante(item);
            nuevos++;
        }
        lote.setSdlNuevos(nuevos);
        lote.setSdlDuplicados(duplicados);
        lote.setSdlMensaje(mensajeOk + " Nuevos: " + nuevos + ". Ya existían: " + duplicados + ".");
        servicio.modificarLote(lote);
        buscar();
        mensajeEstado = lote.getSdlMensaje();
        Clients.showNotification(mensajeEstado,
                Clients.NOTIFICATION_TYPE_INFO, null, "middle_center", 5000, true);
    }

    private String guardarArchivo(String contenido) {
        try {
            if (ambiente == null) {
                ambiente = servicioTipoAmbiente.FindALlTipoambiente();
            }
            String base = ambiente != null && ambiente.getAmDirBaseArchivos() != null
                    ? ambiente.getAmDirBaseArchivos() : System.getProperty("java.io.tmpdir");
            File dir = new File(base + File.separator + "SRIRECIBIDOS" + File.separator + codigoTipo);
            dir.mkdirs();
            File f = new File(dir, "recibidos_" + codigoTipo + "_" + System.currentTimeMillis() + ".txt");
            FileOutputStream out = new FileOutputStream(f);
            out.write(contenido.getBytes("UTF-8"));
            out.close();
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    private String usuarioSesion() {
        try {
            UserCredential cre = (UserCredential) Sessions.getCurrent()
                    .getAttribute(EnumSesion.userCredential.getNombre());
            if (cre != null && cre.getUsuarioSistema() != null) {
                return cre.getUsuarioSistema().getUsuLogin();
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    public String getTitulo() {
        return "Comprobantes SRI · " + nombreTipo();
    }

    public String nombreTipo() {
        return tipoDocumento != null ? tipoDocumento.getStdNombre() : codigoTipo;
    }

    public Date getInicio() {
        return inicio;
    }

    public void setInicio(Date inicio) {
        this.inicio = inicio;
    }

    public Date getFin() {
        return fin;
    }

    public void setFin(Date fin) {
        this.fin = fin;
    }

    public String getMensajeEstado() {
        return mensajeEstado;
    }

    public List<SriComprobanteRecibido> getLista() {
        return lista;
    }

    public String getCodigoTipo() {
        return codigoTipo;
    }
}
