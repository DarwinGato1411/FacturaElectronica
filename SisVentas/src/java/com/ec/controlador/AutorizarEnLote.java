/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */
package com.ec.controlador;

import com.ec.entidad.Factura;
import com.ec.entidad.Tipoambiente;
import com.ec.servicio.ServicioFactura;
import com.ec.servicio.ServicioTipoAmbiente;
import com.ec.untilitario.ArchivoUtils;
import com.ec.untilitario.AutorizarDocumentos;
import com.ec.untilitario.ParametroLote;
import com.ec.untilitario.XAdESBESSignature;
import ec.gob.sri.comprobantes.ws.RespuestaSolicitud;
import ec.gob.sri.comprobantes.ws.aut.Autorizacion;
import ec.gob.sri.comprobantes.ws.aut.RespuestaComprobante;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.naming.NamingException;
import net.sf.jasperreports.engine.JRException;
import org.zkoss.bind.annotation.AfterCompose;
import org.zkoss.bind.annotation.Command;
import org.zkoss.bind.annotation.ContextParam;
import org.zkoss.bind.annotation.ContextType;
import org.zkoss.bind.annotation.ExecutionArgParam;
import org.zkoss.bind.annotation.NotifyChange;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.select.Selectors;
import org.zkoss.zk.ui.select.annotation.Wire;

import org.zkoss.zul.Window;

/**
 *
 * @author gato
 */
public class AutorizarEnLote {

    ServicioFactura servicioFactura = new ServicioFactura();
    ServicioTipoAmbiente servicioTipoAmbiente = new ServicioTipoAmbiente();
    private static final int MAX_LOTE = 8;
    private Date inicio;
    private Date fin;
    private List<Integer> idsEnPantalla = new ArrayList<Integer>();
    private int indiceLote;
    private boolean loteEnCurso;
    private String estadoLote = "Pulse AUTORIZAR EN LOTE";
    private static String PATH_BASE = "";
    private Tipoambiente amb = new Tipoambiente();

    @Wire
    Window wAutoLote;

    @AfterCompose
    public void afterCompose(@ExecutionArgParam("valor") ParametroLote valor, @ContextParam(ContextType.VIEW) Component view) {
        Selectors.wireComponents(view, this, false);
        inicio = valor.getInicio();
        fin = valor.getFin();
        if (valor.getIdsFacturas() != null) {
            idsEnPantalla = valor.getIdsFacturas();
        }

        amb = servicioTipoAmbiente.FindALlTipoambiente();
        //OBTIENE LAS RUTAS DE ACCESO A LOS DIRECTORIOS DE LA TABLA TIPOAMBIENTE
        PATH_BASE = amb.getAmDirBaseArchivos() + File.separator
                + amb.getAmDirXml();

    }

    public AutorizarEnLote() throws JRException, IOException, NamingException, SQLException, ClassNotFoundException, InstantiationException, IllegalAccessException {
//        List<Factura> listaFacturasPendiente = servicioFactura.findBetweenPendientesEnviarSRI(inicio, fin);
//        for (Factura factura : listaFacturasPendiente) {
//            autorizarFacturasSRI(factura);
//        }
//
//        wAutoLote.detach();
    }

    @Command
    @NotifyChange("estadoLote")
    public void autorizarEnLote() {
        if (loteEnCurso) {
            return;
        }
        if (idsEnPantalla == null || idsEnPantalla.isEmpty()) {
            List<Factura> pendientes = servicioFactura.findBetweenPendientesEnviarSRI(inicio, fin);
            idsEnPantalla = new ArrayList<Integer>();
            if (pendientes != null) {
                for (Factura factura : pendientes) {
                    if (factura != null && factura.getIdFactura() != null) {
                        idsEnPantalla.add(factura.getIdFactura());
                    }
                }
            }
        }
        if (idsEnPantalla.isEmpty()) {
            estadoLote = "No hay facturas en pantalla para autorizar.";
            return;
        }
        loteEnCurso = true;
        indiceLote = 0;
        estadoLote = "Procesando 1 de " + idsEnPantalla.size();
        Events.echoEvent("onProcesarSiguiente", wAutoLote, null);
    }

    @Command
    @NotifyChange("estadoLote")
    public void procesarSiguiente() {
        if (idsEnPantalla == null || indiceLote >= idsEnPantalla.size() || indiceLote >= MAX_LOTE) {
            loteEnCurso = false;
            int total = idsEnPantalla == null ? 0 : idsEnPantalla.size();
            estadoLote = "Lote terminado. Procesadas " + Math.min(indiceLote, MAX_LOTE)
                    + " de " + total + " (máximo " + MAX_LOTE + " por lote, sin correo).";
            if (wAutoLote != null) {
                wAutoLote.detach();
            }
            return;
        }
        Integer id = idsEnPantalla.get(indiceLote);
        indiceLote++;
        try {
            Factura factura = servicioFactura.findFirIdFact(id);
            if (factura != null) {
                autorizarFacturasSRI(factura);
            }
        } catch (Throwable ex) {
            Logger.getLogger(AutorizarEnLote.class.getName()).log(Level.SEVERE, "lote factura " + id, ex);
        }
        estadoLote = "Procesando " + indiceLote + " de " + idsEnPantalla.size();
        Events.echoEvent("onProcesarSiguiente", wAutoLote, null);
    }

    public String getEstadoLote() {
        return estadoLote;
    }

    private void autorizarFacturasSRI(Factura valor) throws JRException, IOException, NamingException, SQLException, ClassNotFoundException, InstantiationException, IllegalAccessException {
        if (AutorizarDocumentos.yaAutorizada(valor)) {
            return;
        }
        String folderGenerados = PATH_BASE + File.separator + amb.getAmGenerados()
                + File.separator + new Date().getYear()
                + File.separator + new Date().getMonth();
        String folderEnviarCliente = PATH_BASE + File.separator + amb.getAmEnviocliente()
                + File.separator + new Date().getYear()
                + File.separator + new Date().getMonth();
        String folderFirmado = PATH_BASE + File.separator + amb.getAmFirmados()
                + File.separator + new Date().getYear()
                + File.separator + new Date().getMonth();

        String foldervoAutorizado = PATH_BASE + File.separator + amb.getAmAutorizados()
                + File.separator + new Date().getYear()
                + File.separator + new Date().getMonth();

        String folderNoAutorizados = PATH_BASE + File.separator + amb.getAmNoAutorizados()
                + File.separator + new Date().getYear()
                + File.separator + new Date().getMonth();

        /*EN EL CASO DE NO EXISTIR LOS DIRECTORIOS LOS CREA*/
        File folderGen = new File(folderGenerados);
        if (!folderGen.exists()) {
            folderGen.mkdirs();
        }
        File folderFirm = new File(folderFirmado);
        if (!folderFirm.exists()) {
            folderFirm.mkdirs();
        }

        File folderAu = new File(foldervoAutorizado);
        if (!folderAu.exists()) {
            folderAu.mkdirs();
        }

        File folderCliente = new File(folderEnviarCliente);
        if (!folderCliente.exists()) {
            folderCliente.mkdirs();
        }
        File folderNoAut = new File(folderNoAutorizados);
        if (!folderNoAut.exists()) {
            folderNoAut.mkdirs();
        }
        /*Ubicacion del archivo firmado para obtener la informacion*/

 /*PARA CREAR EL ARCHIVO XML FIRMADO*/
        String nombreArchivoXML = File.separator + "FACT-"
                + valor.getCodestablecimiento()
                + valor.getPuntoemision()
                + valor.getFacNumeroText() + ".xml";


        /*RUTAS FINALES DE,LOS ARCHIVOS XML FIRMADOS Y AUTORIZADOS*/
        String pathArchivoFirmado = folderFirmado + nombreArchivoXML;
        String pathArchivoAutorizado = foldervoAutorizado + nombreArchivoXML;
        String pathArchivoNoAutorizado = folderNoAutorizados + nombreArchivoXML;
        String archivoEnvioCliente = "";

        File f = null;
        File fEnvio = null;
        byte[] datos = null;
        //tipoambiente tiene los parameteos para los directorios y la firma digital
        AutorizarDocumentos aut = new AutorizarDocumentos();
        /*Generamos el archivo XML de la factura*/
        String archivo = aut.generaXMLFactura(valor, amb, folderGenerados, nombreArchivoXML, Boolean.FALSE, new Date());

        /*amb.getAmClaveAccesoSri() es el la clave proporcionada por el SRI
        archivo es la ruta del archivo xml generado
        nomre del archivo a firmar*/
        XAdESBESSignature.firmar(archivo, nombreArchivoXML,
                amb.getAmClaveAccesoSri(), amb, folderFirmado);

        f = new File(pathArchivoFirmado);

        datos = ArchivoUtils.ConvertirBytes(pathArchivoFirmado);
        //obtener la clave de acceso desde el archivo xml
        String claveAccesoComprobante = ArchivoUtils.obtenerValorXML(f, "/*/infoTributaria/claveAcceso");
        /*GUARDAMOS LA CLAVE DE ACCESO ANTES DE ENVIAR A AUTORIZAR*/
        valor.setFacClaveAcceso(claveAccesoComprobante);
        AutorizarDocumentos autorizarDocumentos = new AutorizarDocumentos();
        RespuestaSolicitud resSolicitud = autorizarDocumentos.validarConReintento(datos);
        if (resSolicitud != null && resSolicitud.getComprobantes() != null) {
            // Autorizacion autorizacion = null;

            if (resSolicitud.getEstado().equals("RECIBIDA")) {
                try {

                    RespuestaComprobante resComprobante = autorizarDocumentos.autorizarConReintento(claveAccesoComprobante);
                    if (!AutorizarDocumentos.tieneAutorizaciones(resComprobante)) {
                        valor.setMensajesri("ERROR EN EL METODO DE AUTORIZAR NO DEVUELVE NADA ENVIO");
                        servicioFactura.modificar(valor);
                        return;
                    }
                    for (Autorizacion autorizacion : resComprobante.getAutorizaciones().getAutorizacion()) {
                        FileOutputStream nuevo = null;

                        /*CREA EL ARCHIVO XML AUTORIZADO*/
                        System.out.println("pathArchivoNoAutorizado " + pathArchivoNoAutorizado);
                        nuevo = new FileOutputStream(pathArchivoNoAutorizado);
                        if (autorizacion.getComprobante() != null) {
                            nuevo.write(autorizacion.getComprobante().getBytes());
                        }
                        if (!autorizacion.getEstado().equals("AUTORIZADO")) {

                            String texto = "Sin Identificar el error";
                            String smsInfo = "Sin identificar el error";

                            texto = AutorizarDocumentos.mensajeAutorizacion(autorizacion);
                            smsInfo = AutorizarDocumentos.infoAdicionalAutorizacion(autorizacion);
                            if (texto != null) {
                                nuevo.write(texto.getBytes());
                            }
                            if (smsInfo != null && !smsInfo.isEmpty()) {
                                nuevo.write(smsInfo.getBytes());
                            }

                            valor.setMensajesri(texto);
                            valor.setEstadosri(autorizacion.getEstado());
                            valor.setFacMsmInfoSri(smsInfo);
                            nuevo.flush();
                            servicioFactura.modificar(valor);
                        } else {

                            valor.setFacClaveAutorizacion(claveAccesoComprobante);
                            valor.setEstadosri(autorizacion.getEstado());
                            valor.setFacFechaAutorizacion(autorizacion.getFechaAutorizacion().toGregorianCalendar().getTime());

                            /*se agrega la la autorizacion, fecha de autorizacion y se firma nuevamente*/
                            archivoEnvioCliente = aut.generaXMLFactura(valor, amb, foldervoAutorizado, nombreArchivoXML, Boolean.TRUE, autorizacion.getFechaAutorizacion().toGregorianCalendar().getTime());
//                            XAdESBESSignature.firmar(archivoEnvioCliente,
//                                    nombreArchivoXML,
//                                    amb.getAmClaveAccesoSri(),
//                                    amb, foldervoAutorizado);

                            fEnvio = new File(archivoEnvioCliente);

                            valor.setFacpath(archivoEnvioCliente.replace(".xml", ".pdf"));
                            servicioFactura.modificar(valor);
                        }

                    }
                } catch (Exception ex) {
                    Logger.getLogger(AutorizarEnLote.class.getName()).log(Level.SEVERE, "autorizarFacturasSRI", ex);
                }
            } else {
                String smsInfo = AutorizarDocumentos.mensajesRecepcion(resSolicitud);
                ArchivoUtils.FileCopy(pathArchivoFirmado, pathArchivoNoAutorizado);
                valor.setEstadosri(resSolicitud.getEstado());
                valor.setMensajesri(smsInfo);
                valor.setFacMsmInfoSri(smsInfo);
                servicioFactura.modificar(valor);
            }
        } else {

            valor.setMensajesri(resSolicitud != null ? resSolicitud.getEstado() : "VALIDACION NULL");
            servicioFactura.modificar(valor);
        }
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

    public Tipoambiente getAmb() {
        return amb;
    }

    public void setAmb(Tipoambiente amb) {
        this.amb = amb;
    }

}
