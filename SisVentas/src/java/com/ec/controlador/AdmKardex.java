/*
 * 
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */
package com.ec.controlador;

import com.ec.entidad.DetalleKardex;
import com.ec.entidad.Kardex;
import com.ec.entidad.Producto;
import com.ec.entidad.Tipokardex;
import com.ec.seguridad.EnumSesion;
import com.ec.seguridad.UserCredential;
import com.ec.servicio.ServicioDetalleKardex;
import com.ec.servicio.ServicioKardex;
import com.ec.servicio.ServicioProducto;
import com.ec.servicio.ServicioTipoKardex;
import com.ec.untilitario.TotalKardex;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import javax.activation.MimetypesFileTypeMap;
import org.apache.poi.hssf.usermodel.HSSFCell;
import org.apache.poi.hssf.usermodel.HSSFCellStyle;
import org.apache.poi.hssf.usermodel.HSSFFont;
import org.apache.poi.hssf.usermodel.HSSFRichTextString;
import org.apache.poi.hssf.usermodel.HSSFRow;
import org.apache.poi.hssf.usermodel.HSSFSheet;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.zkoss.bind.annotation.AfterCompose;
import org.zkoss.bind.annotation.BindingParam;
import org.zkoss.bind.annotation.Command;
import org.zkoss.bind.annotation.ContextParam;
import org.zkoss.bind.annotation.ContextType;
import org.zkoss.bind.annotation.ExecutionArgParam;
import org.zkoss.bind.annotation.NotifyChange;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Executions;
import org.zkoss.zk.ui.Session;
import org.zkoss.zk.ui.Sessions;
import org.zkoss.zk.ui.select.Selectors;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Filedownload;

/**
 *
 * @author gato
 */
public class AdmKardex {

    /*DETALLE DEL KARDEX Y DETALLE KARDEX*/
    private Kardex kardex = new Kardex();
    private DetalleKardex detalleKardex = new DetalleKardex();
    private List<DetalleKardex> listaDetalleKardex = new ArrayList<DetalleKardex>();
    private List<Producto> listaProductos = new ArrayList<Producto>();
    UserCredential credential = new UserCredential();
    ServicioKardex servicioKardex = new ServicioKardex();
    ServicioDetalleKardex servicioDetalleKardex = new ServicioDetalleKardex();
    ServicioTipoKardex servicioTipoKardex = new ServicioTipoKardex();
    ServicioProducto servicioProducto = new ServicioProducto();
    private String buscarProducto = "";
    private String buscarProductoCodigo = "";
    private Date fechaIngreso = new Date();

    private Producto prodSelected = null;

    @AfterCompose
    public void afterCompose(@ExecutionArgParam("valor") String valor, @ContextParam(ContextType.VIEW) Component view) {
        Selectors.wireComponents(view, this, false);
        getProductos();
    }

    private void getProductos() {
        listaProductos = servicioProducto.findLikeProdNombre(buscarProducto);
    }

    public AdmKardex() {

        Session sess = Sessions.getCurrent();
        UserCredential cre = (UserCredential) sess.getAttribute(EnumSesion.userCredential.getNombre());
        credential = cre;

    }

    @Command
    @NotifyChange({"kardex", "listaDetalleKardex"})
    public void seleccionarProductoLista(@BindingParam("valor") Producto valor) {

        kardex = servicioKardex.FindALlKardexs(valor);
        listaDetalleKardex.clear();
        if (kardex != null) {
            listaDetalleKardex = servicioDetalleKardex.findByIdKardex(kardex);
        }
        prodSelected = valor;

    }

    @Command
    @NotifyChange({"kardex", "listaDetalleKardex"})
    public void verificarKardex() {
        servicioKardex.verificarKardexGeneral();
        kardex = servicioKardex.FindALlKardexs(prodSelected);
        listaDetalleKardex.clear();
        if (kardex != null) {
            listaDetalleKardex = servicioDetalleKardex.findByIdKardex(kardex);
        }

    }

    @Command
    @NotifyChange({"kardex", "listaDetalleKardex"})
    public void eliminar(@BindingParam("valor") DetalleKardex valor) {

        try {
            servicioDetalleKardex.eliminar(valor);
            if (prodSelected != null && prodSelected.getIdProducto() != null) {
                servicioKardex.verificarKardexGeneralPorProducto(prodSelected.getIdProducto());
            } else {
                servicioKardex.verificarKardexGeneral();
            }
            kardex = servicioKardex.FindALlKardexs(prodSelected);
            listaDetalleKardex.clear();
            if (kardex != null) {
                listaDetalleKardex = servicioDetalleKardex.findByIdKardex(kardex);
            }
            Clients.showNotification("Eliminado correctamente ",
                    Clients.NOTIFICATION_TYPE_INFO, null, "end_center", 3000, true);
        } catch (Exception e) {
            Clients.showNotification("Error al eliminar " + e.getMessage(),
                    Clients.NOTIFICATION_TYPE_ERROR, null, "end_center", 3000, true);
        }

    }

    @Command
    @NotifyChange({"listaProductos", "buscarProducto"})
    public void buscarLikeNombreProd() {

        findProductoLikeNombre();
    }

    @Command
    @NotifyChange({"listaProductos", "buscarProductoCodigo"})
    public void buscarProductoLikeCodigo() {

        findProductoLikeCodigo();
    }

    @Command
    @NotifyChange({"detalleKardex", "fechaIngreso", "listaDetalleKardex"})
    public void detalleKardexManual() {

        Tipokardex tipokardex = servicioTipoKardex.findByTipkSigla("ING");
        if (kardex.getIdKardex() != null) {
            if (detalleKardex.getDetkCantidad() == null) {
                Clients.showNotification("Verifique la cantidad ingresada",
                        Clients.NOTIFICATION_TYPE_ERROR, null, "end_center", 3000, true);
                return;
            }

            BigDecimal detCantidad = detalleKardex.getDetkCantidad();
            kardex = servicioKardex.FindALlKardexs(kardex.getIdProducto());
            detalleKardex.setIdKardex(kardex);
            detalleKardex.setDetkFechakardex(fechaIngreso);
            detalleKardex.setDetkFechacreacion(new Date());
            detalleKardex.setIdTipokardex(tipokardex);
            detalleKardex.setDetkKardexmanual(Boolean.TRUE);
            detalleKardex.setDetkDetalles("Aumenta al kardex desde facturacion con kardex MANUAL");
            servicioDetalleKardex.crear(detalleKardex);
            /*ACTUALIZA EL TOTAL DEL KARDEX*/
            TotalKardex totales = servicioKardex.totalesForKardex(kardex);
            BigDecimal total = totales.getTotalKardex();
            kardex.setKarTotal(total);
            servicioKardex.modificar(kardex);
            listaDetalleKardex = servicioDetalleKardex.findByIdKardex(kardex);
            detalleKardex = new DetalleKardex();
            Clients.showNotification("Registrado correctamente",
                    Clients.NOTIFICATION_TYPE_INFO, null, "end_center", 3000, true);
        } else {
            Clients.showNotification("Debe seleccionar un producto",
                    Clients.NOTIFICATION_TYPE_ERROR, null, "end_center", 3000, true);
        }
    }

    @Command
    public void exportarExcelMovimientos() {
        if (listaDetalleKardex == null || listaDetalleKardex.isEmpty()) {
            Clients.showNotification("No hay movimientos para exportar",
                    Clients.NOTIFICATION_TYPE_WARNING, null, "middle_center", 3000, true);
            return;
        }
        try {
            File dosfile = new File(exportarMovimientos());
            if (dosfile.exists()) {
                FileInputStream inputStream = new FileInputStream(dosfile);
                Filedownload.save(inputStream, new MimetypesFileTypeMap().getContentType(dosfile), dosfile.getName());
            }
        } catch (FileNotFoundException e) {
            Clients.showNotification("No se pudo descargar el Excel",
                    Clients.NOTIFICATION_TYPE_ERROR, null, "middle_center", 3000, true);
        } catch (Exception e) {
            Clients.showNotification("Error al exportar " + e.getMessage(),
                    Clients.NOTIFICATION_TYPE_ERROR, null, "middle_center", 3000, true);
        }
    }

    private String exportarMovimientos() throws FileNotFoundException, IOException {
        String directorioReportes = Executions.getCurrent().getDesktop().getWebApp().getRealPath("/reportes");
        File carpeta = new File(directorioReportes);
        if (!carpeta.exists()) {
            carpeta.mkdirs();
        }
        String pathSalida = directorioReportes + File.separator + "KardexMovimientos.xls";
        File archivoXLS = new File(pathSalida);
        if (archivoXLS.exists()) {
            archivoXLS.delete();
        }
        archivoXLS.createNewFile();
        FileOutputStream archivo = new FileOutputStream(archivoXLS);
        HSSFWorkbook wb = new HSSFWorkbook();
        HSSFSheet s = wb.createSheet("Movimientos");
        HSSFFont fuente = wb.createFont();
        fuente.setBoldweight((short) 700);
        HSSFCellStyle estiloCelda = wb.createCellStyle();
        estiloCelda.setFont(fuente);

        String producto = "";
        if (kardex != null && kardex.getIdProducto() != null && kardex.getIdProducto().getProdNombre() != null) {
            producto = kardex.getIdProducto().getProdNombre();
        }
        HSSFRow r = s.createRow(0);
        HSSFCell titulo = r.createCell(0);
        titulo.setCellValue(new HSSFRichTextString("Movimientos del producto: " + producto));
        titulo.setCellStyle(estiloCelda);

        r = s.createRow(2);
        String[] titulos = {"Fecha kardex", "Cantidad", "Unidad", "Detalle", "Fecha registro", "Tipo", "Kardex Manual", "N Documento"};
        for (int i = 0; i < titulos.length; i++) {
            HSSFCell c = r.createCell(i);
            c.setCellValue(new HSSFRichTextString(titulos[i]));
            c.setCellStyle(estiloCelda);
        }
        int rownum = 3;
        SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy");
        SimpleDateFormat dtf = new SimpleDateFormat("dd/MM/yyyy HH:mm");
        for (DetalleKardex item : listaDetalleKardex) {
            r = s.createRow(rownum++);
            r.createCell(0).setCellValue(new HSSFRichTextString(item.getDetkFechakardex() == null ? "" : df.format(item.getDetkFechakardex())));
            if (item.getDetkCantidad() != null) {
                r.createCell(1).setCellValue(item.getDetkCantidad().doubleValue());
            } else {
                r.createCell(1).setCellValue(0);
            }
            r.createCell(2).setCellValue(new HSSFRichTextString(item.getDetkUnidadFin() == null ? "" : item.getDetkUnidadFin()));
            r.createCell(3).setCellValue(new HSSFRichTextString(item.getDetkDetalles() == null ? "" : item.getDetkDetalles()));
            r.createCell(4).setCellValue(new HSSFRichTextString(item.getDetkFechacreacion() == null ? "" : dtf.format(item.getDetkFechacreacion())));
            String tipo = "";
            if (item.getIdTipokardex() != null && item.getIdTipokardex().getTipkDescripcion() != null) {
                tipo = item.getIdTipokardex().getTipkDescripcion();
            }
            r.createCell(5).setCellValue(new HSSFRichTextString(tipo));
            r.createCell(6).setCellValue(new HSSFRichTextString(Boolean.TRUE.equals(item.getDetkKardexmanual()) ? "MANUAL" : "Transaccion"));
            r.createCell(7).setCellValue(new HSSFRichTextString(numeroDocumento(item)));
        }
        for (int k = 0; k < 8; k++) {
            s.autoSizeColumn(k);
        }
        wb.write(archivo);
        archivo.close();
        return pathSalida;
    }

    private String numeroDocumento(DetalleKardex item) {
        if (item.getIdCompra() != null && item.getIdCompra().getCabNumFactura() != null) {
            return "COM-" + item.getIdCompra().getCabNumFactura();
        }
        if (item.getIdFactura() != null && item.getIdFactura().getFacNumeroText() != null) {
            return "FACT-" + item.getIdFactura().getFacNumeroText();
        }
        return "AJUSTE";
    }

    private void findProductoLikeNombre() {
        listaProductos = servicioProducto.findLikeProdNombre(buscarProducto);
    }

    private void findProductoLikeCodigo() {
        listaProductos = servicioProducto.findLikeProdCodigo(buscarProductoCodigo);
    }

    public Kardex getKardex() {
        return kardex;
    }

    public void setKardex(Kardex kardex) {
        this.kardex = kardex;
    }

    public List<DetalleKardex> getListaDetalleKardex() {
        return listaDetalleKardex;
    }

    public void setListaDetalleKardex(List<DetalleKardex> listaDetalleKardex) {
        this.listaDetalleKardex = listaDetalleKardex;
    }

    public UserCredential getCredential() {
        return credential;
    }

    public void setCredential(UserCredential credential) {
        this.credential = credential;
    }

    public List<Producto> getListaProductos() {
        return listaProductos;
    }

    public void setListaProductos(List<Producto> listaProductos) {
        this.listaProductos = listaProductos;
    }

    public String getBuscarProducto() {
        return buscarProducto;
    }

    public void setBuscarProducto(String buscarProducto) {
        this.buscarProducto = buscarProducto;
    }

    public DetalleKardex getDetalleKardex() {
        return detalleKardex;
    }

    public void setDetalleKardex(DetalleKardex detalleKardex) {
        this.detalleKardex = detalleKardex;
    }

    public Date getFechaIngreso() {
        return fechaIngreso;
    }

    public void setFechaIngreso(Date fechaIngreso) {
        this.fechaIngreso = fechaIngreso;
    }

    public String getBuscarProductoCodigo() {
        return buscarProductoCodigo;
    }

    public void setBuscarProductoCodigo(String buscarProductoCodigo) {
        this.buscarProductoCodigo = buscarProductoCodigo;
    }

}
