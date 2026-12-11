/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package com.ec.controlador;

import com.ec.entidad.Tipoambiente;
import com.ec.servicio.ServicioTipoAmbiente;
import com.ec.untilitario.ArchivoUtils;
import com.ec.vista.servicios.ServicioSriCatastro;
import com.ec.vistas.SriCatastro;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import org.zkoss.bind.annotation.AfterCompose;
import org.zkoss.bind.annotation.Command;
import org.zkoss.bind.annotation.ContextParam;
import org.zkoss.bind.annotation.ContextType;
import org.zkoss.bind.annotation.NotifyChange;
import org.zkoss.image.Image;
import org.zkoss.io.Files;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.select.SelectorComposer;
import org.zkoss.zk.ui.select.Selectors;
import org.zkoss.zk.ui.select.annotation.Wire;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Checkbox;
import org.zkoss.zul.Fileupload;
import org.zkoss.zul.Messagebox;

/**
 *
 * @author Darwin
 */
public class Configuracion extends SelectorComposer<Component> {

    @Wire
    Checkbox chkRM;
    @Wire
    Checkbox chkAR;
    @Wire
    Checkbox chkCE;
    @Wire
    Checkbox chkEX;

    ServicioTipoAmbiente servicioTipoAmbiente = new ServicioTipoAmbiente();
    private Tipoambiente tipoambiente = new Tipoambiente();
    private String llevaContabilidad = "NO";
    private String codigoAmbiente = "1";
    private String amCodifo = "1";
    private String carpetaRaizSRI = "DOCUMENTOSRI";
    private String carpetaFirma = "FIRMA";
    private List<String> listaDicos = new ArrayList<String>();

    ServicioSriCatastro servicioSriCatastro = new ServicioSriCatastro();

    @AfterCompose
    public void afterCompose(@ContextParam(ContextType.VIEW) Component view) {
        Selectors.wireComponents(view, this, false);

    }

    public Configuracion() {
        new com.ec.servicio.ServicioSriEstructura().asegurarTablas();
        tipoambiente = servicioTipoAmbiente.FindALlTipoambiente();
        if (tipoambiente != null) {
            amCodifo = tipoambiente.getAmCodigo();
            String contab = tipoambiente.getLlevarContabilidad();
            if (contab != null && contab.equalsIgnoreCase("SI")) {
                llevaContabilidad = "SI";
            } else {
                llevaContabilidad = "NO";
            }
        }

        /*LISTA LAS UNIDADES DEL DISCO PRESENTES EN EL SISTEMA OPERATIVO*/
        listaDiscos();
    }

    @Command
    @NotifyChange({"tipoambiente"})
    public void buscarCatastro() {
        if (tipoambiente.getAmRuc() != null) {

            if (tipoambiente.getAmRuc().length() == 13) {
                tipoambiente.setAmMicroEmp(Boolean.FALSE);
                tipoambiente.setAmAgeRet(Boolean.FALSE);
                tipoambiente.setAmContrEsp(Boolean.FALSE);
                tipoambiente.setAmExp(Boolean.FALSE);
                chkRM.setChecked(Boolean.FALSE);
                chkAR.setChecked(Boolean.FALSE);
                chkCE.setChecked(Boolean.FALSE);
                chkEX.setChecked(Boolean.FALSE);
                for (SriCatastro catastro : servicioSriCatastro.findCatastro(tipoambiente.getAmRuc())) {
                    if (catastro.getSigla().equals("MC")) {
                        tipoambiente.setAmMicroEmp(Boolean.TRUE);
                        chkRM.setChecked(Boolean.TRUE);
                    } else if (catastro.getSigla().equals("AR")) {
                        tipoambiente.setAmAgeRet(Boolean.TRUE);
                        chkAR.setChecked(Boolean.TRUE);
                    } else if (catastro.getSigla().equals("CE")) {
                        tipoambiente.setAmContrEsp(Boolean.TRUE);
                        chkCE.setChecked(Boolean.TRUE);
                    } else if (catastro.getSigla().equals("EX")) {
                        tipoambiente.setAmExp(Boolean.TRUE);
                        chkEX.setChecked(Boolean.FALSE);
                    }
                }

            }
        }

    }

    @Command
    @NotifyChange({"tipoambiente"})
    public void ambienteCodigo() {
        /*COLOCA EL ANTERIOR EN FALSO*/
        tipoambiente.setAmEstado(Boolean.FALSE);
        servicioTipoAmbiente.modificar(tipoambiente);
        tipoambiente = servicioTipoAmbiente.findByAmCodigo(amCodifo);
        /*COLOCA EL NUEVO AMBIENTE EN ACTIVO*/
        tipoambiente.setAmEstado(Boolean.TRUE);
        servicioTipoAmbiente.modificar(tipoambiente);

    }
    //subir pdf
    private String filePath;

    @Command
    @NotifyChange({"fileContent", "tipoambiente"})
    public void subirFirma() throws InterruptedException, IOException {

        org.zkoss.util.media.Media media = Fileupload.get();
        if (media instanceof org.zkoss.util.media.AMedia) {
            String nombre = media.getName();
            if (media != null && nombre.contains("p12")) {

                if (media.getByteData().length > 10 * 1024 * 1024) {
                    Messagebox.show("El arhivo seleccionado sobrepasa el tamaño de 10Mb.\n Por favor seleccione un archivo más pequeño.", "Atención", Messagebox.OK, Messagebox.ERROR);

                    return;
                }
                filePath = tipoambiente.getAmDirBaseArchivos() + File.separator + tipoambiente.getAmFolderFirma() + File.separator;

                File baseDir = new File(filePath);
                if (!baseDir.exists()) {
                    baseDir.mkdirs();
                }
                Files.copy(new File(filePath + media.getName()),
                        media.getStreamData());
                tipoambiente.setAmDirFirma(nombre);

            }

        }
    }

    public void LeerExcel() {

    }
    //Imagen ruta 
    private String filePathImg;

    @Command
    @NotifyChange({"fileContent", "tipoambiente"})
    public void subirPathImagen() throws InterruptedException, IOException {

        org.zkoss.util.media.Media media = Fileupload.get();
        if (media instanceof org.zkoss.image.Image) {
            String nombre = media.getName();
            if (media instanceof Image) {

                if (media.getByteData().length > 10 * 1024 * 1024) {
                    Messagebox.show("El arhivo seleccionado sobrepasa el tamaño de 10Mb.\n Por favor seleccione un archivo más pequeño.", "Atención", Messagebox.OK, Messagebox.ERROR);

                    return;
                }
                filePathImg = tipoambiente.getAmDirBaseArchivos() + File.separator + tipoambiente.getAmFolderFirma() + File.separator;

                File baseDir = new File(filePathImg);
                if (!baseDir.exists()) {
                    baseDir.mkdirs();
                }
                Files.copy(new File(filePathImg + media.getName()),
                        media.getStreamData());
                tipoambiente.setAm_DirImgPuntoVenta(filePathImg + File.separator + nombre);
            }

        }
    }

    @Command
    @NotifyChange({"tipoambiente", "llevaContabilidad"})
    public void guardar() {
        tipoambiente.setLlevarContabilidad(llevaContabilidad);
        tipoambiente.setAmDirBaseArchivos(tipoambiente.getAmUnidadDisco() + File.separator + carpetaRaizSRI);
        tipoambiente.setAmDirReportes("REPORTES");
        tipoambiente.setAmGenerados("GENERADOS");
        tipoambiente.setAmDirXml("XML");
        tipoambiente.setAmFirmados("FIRMADOS");
        tipoambiente.setAmTrasmitidos("TRASMITIDOS");
        tipoambiente.setAmDevueltos("DEVUELTOS");
        tipoambiente.setAmAutorizados("AUTORIZADOS");
        tipoambiente.setAmNoAutorizados("NOAUTORIZADOS");
        tipoambiente.setAmTipoEmision("1");
        tipoambiente.setAmEnviocliente("ENVIARCLIENTE");
        tipoambiente.setAmEnvioActivado(Boolean.TRUE.equals(tipoambiente.getAmEnvioActivado()));
        servicioTipoAmbiente.modificar(tipoambiente);
        Clients.showNotification("Información registrada exitosamente",
                Clients.NOTIFICATION_TYPE_INFO, null, "end_center", 3000, true);

    }

    public Tipoambiente getTipoambiente() {
        return tipoambiente;
    }

    public void setTipoambiente(Tipoambiente tipoambiente) {
        this.tipoambiente = tipoambiente;
    }

    public String getLlevaContabilidad() {
        return llevaContabilidad;
    }

    public void setLlevaContabilidad(String llevaContabilidad) {
        this.llevaContabilidad = llevaContabilidad;
    }

    public String getCodigoAmbiente() {
        return codigoAmbiente;
    }

    public void setCodigoAmbiente(String codigoAmbiente) {
        this.codigoAmbiente = codigoAmbiente;
    }

    public String getCarpetaRaizSRI() {
        return carpetaRaizSRI;
    }

    public void setCarpetaRaizSRI(String carpetaRaizSRI) {
        this.carpetaRaizSRI = carpetaRaizSRI;
    }

    public List<String> getListaDicos() {
        return listaDicos;
    }

    public void setListaDicos(List<String> listaDicos) {
        this.listaDicos = listaDicos;
    }

    public String getAmCodifo() {
        return amCodifo;
    }

    public void setAmCodifo(String amCodifo) {
        this.amCodifo = amCodifo;
    }

    private void listaDiscos() {
        File[] files = File.listRoots();
        if (files != null) {
            for (File f : files) {
                listaDicos.add(f.getPath());
                System.out.println("getAbsolutePath " + f.getAbsolutePath());
                System.out.println("getPath " + f.getPath());
            }
        }

    }

    @Command
    @NotifyChange({"tipoambiente"})
    public void validarFirma() throws Exception {
//        String datosFirma = new DatosFirmaResponse();

        try {
            // Ruta al archivo P12 o PFX

            final String secretKey = "AFSOTEC2023";

            String rutaFirma = filePath = tipoambiente.getAmDirBaseArchivos() + File.separator + tipoambiente.getAmFolderFirma() + File.separator + tipoambiente.getAmDirFirma();
            String contrasena = tipoambiente.getAmClaveAccesoSri(); // Contraseña del archivo

            // Cargar el almacén de claves (KeyStore)
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            FileInputStream fis = new FileInputStream(rutaFirma);
            keyStore.load(fis, contrasena.toCharArray());

            // Obtener el alias del certificado
            String alias = keyStore.aliases().nextElement();

            // Obtener el certificado X509
            X509Certificate certificado = (X509Certificate) keyStore.getCertificate(alias);

            // Mostrar información del certificado
            System.out.println("Titular: " + certificado.getSubjectDN());
            System.out.println("Emisor: " + certificado.getIssuerDN());
            System.out.println("Válido desde: " + certificado.getNotBefore());
            System.out.println("Válido hasta: " + certificado.getNotAfter());

            // Cerrar el flujo de entrada
            fis.close();
            Clients.showNotification("SU CLAVE INGRESADA ES CORRECTA ",
                    Clients.NOTIFICATION_TYPE_INFO,
                    null, "end_center", 2000, true);

        } catch (IOException | KeyStoreException | NoSuchAlgorithmException | CertificateException e) {
            System.out.println("ERROR EN LA CLAVE DE LA FIRMA " + e.getMessage());
            Clients.showNotification("SU CLAVE INGRESADA ES INCORRECTA, INGRESE NUEVAMENTE SU CLAVE",
                    Clients.NOTIFICATION_TYPE_ERROR, null, "end_center", 3000, true);

        }

    }

    @Command
    @NotifyChange({"tipoambiente"})
    public void verInformacion() throws Exception {
//        String datosFirma = new DatosFirmaResponse();

        try {
            // Ruta al archivo P12 o PFX

            final String secretKey = "AFSOTEC2023";

            if (tipoambiente.getAmClaveAccesoSri() != null) {
                String rutaFirma = filePath = tipoambiente.getAmDirBaseArchivos() + File.separator + tipoambiente.getAmFolderFirma() + File.separator + tipoambiente.getAmDirFirma();
                String contrasena = tipoambiente.getAmClaveAccesoSri(); // Contraseña del archivo

                // Cargar el almacén de claves (KeyStore)
                KeyStore keyStore = KeyStore.getInstance("PKCS12");
                FileInputStream fis = new FileInputStream(rutaFirma);
                keyStore.load(fis, contrasena.toCharArray());

                // Obtener el alias del certificado
                String alias = keyStore.aliases().nextElement();

                // Obtener el certificado X509
                X509Certificate certificado = (X509Certificate) keyStore.getCertificate(alias);

                // Mostrar información del certificado
                System.out.println("Titular: " + certificado.getSubjectDN());
                System.out.println("Emisor: " + certificado.getIssuerDN());
                System.out.println("Válido desde: " + certificado.getNotBefore());
                System.out.println("Válido hasta: " + certificado.getNotAfter());

                // Cerrar el flujo de entrada
                fis.close();
                Clients.showNotification(
                        "Titular: <b>" + certificado.getSubjectDN() + "</b><br>"
                        + "Fecha inicio: " + ArchivoUtils.formatearFecha(certificado.getNotBefore()) + "<br>"
                        + "Fecha caduca: " + ArchivoUtils.formatearFecha(certificado.getNotAfter()),
                        Clients.NOTIFICATION_TYPE_INFO,
                        null,
                        "end_center",
                        15000,
                        true // <- habilita HTML
                );
            }

        } catch (IOException | KeyStoreException | NoSuchAlgorithmException | CertificateException e) {
            System.out.println("ERROR EN LA CLAVE DE LA FIRMA " + e.getMessage());
            Clients.showNotification("SU CLAVE INGRESADA ES INCORRECTA, INGRESE NUEVAMENTE SU CLAVE",
                    Clients.NOTIFICATION_TYPE_ERROR, null, "end_center", 3000, true);

        }

    }
}
