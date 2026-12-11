package com.ec.controlador.vistas;

import com.ec.servicio.ServicioRecaudoDiario;
import com.ec.untilitario.ArchivoUtils;
import com.ec.untilitario.ModeloRecaudoDiario;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.activation.MimetypesFileTypeMap;
import org.apache.poi.hssf.usermodel.HSSFCell;
import org.apache.poi.hssf.usermodel.HSSFCellStyle;
import org.apache.poi.hssf.usermodel.HSSFFont;
import org.apache.poi.hssf.usermodel.HSSFRichTextString;
import org.apache.poi.hssf.usermodel.HSSFRow;
import org.apache.poi.hssf.usermodel.HSSFSheet;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.zkoss.bind.annotation.Command;
import org.zkoss.bind.annotation.Init;
import org.zkoss.bind.annotation.NotifyChange;
import org.zkoss.zk.ui.Executions;
import org.zkoss.zul.Filedownload;

public class RecaudoDiarioVm {

    private final ServicioRecaudoDiario servicio = new ServicioRecaudoDiario();
    private final DecimalFormat formato;

    private Date fechainicio;
    private Date fechafin;
    private List<ModeloRecaudoDiario> listaDias = new ArrayList<ModeloRecaudoDiario>();
    private BigDecimal totalTransferencia = BigDecimal.ZERO;
    private BigDecimal totalEfectivo = BigDecimal.ZERO;
    private BigDecimal totalRecaudado = BigDecimal.ZERO;
    private int totalDocumentos;

    public RecaudoDiarioVm() {
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(new Locale("es", "EC"));
        formato = new DecimalFormat("#,##0.00", simbolos);
    }

    @Init
    public void init() {
        Calendar cal = Calendar.getInstance();
        fechafin = ArchivoUtils.recuperarFecha(cal.getTime(), "fin");
        cal.set(Calendar.DAY_OF_MONTH, 1);
        fechainicio = ArchivoUtils.recuperarFecha(cal.getTime(), "inicio");
        consultar();
    }

    @Command
    @NotifyChange({"listaDias", "totalTransferenciaTexto", "totalEfectivoTexto",
        "totalRecaudadoTexto", "totalDocumentosTexto", "fechainicio", "fechafin"})
    public void buscar() {
        consultar();
    }

    private void consultar() {
        if (fechainicio == null || fechafin == null) {
            return;
        }
        Date ini = ArchivoUtils.recuperarFecha(fechainicio, "inicio");
        Date fin = ArchivoUtils.recuperarFecha(fechafin, "fin");
        listaDias = servicio.recaudadoPorDia(ini, fin);
        totalTransferencia = BigDecimal.ZERO;
        totalEfectivo = BigDecimal.ZERO;
        totalRecaudado = BigDecimal.ZERO;
        totalDocumentos = 0;
        for (ModeloRecaudoDiario item : listaDias) {
            totalTransferencia = totalTransferencia.add(item.getTransferencia());
            totalEfectivo = totalEfectivo.add(item.getEfectivo());
            totalRecaudado = totalRecaudado.add(item.getTotal());
            totalDocumentos += item.getDocumentos();
        }
    }

    @Command
    public void exportarExcel() {
        try {
            File dosfile = new File(exportar());
            if (dosfile.exists()) {
                FileInputStream inputStream = new FileInputStream(dosfile);
                Filedownload.save(inputStream, new MimetypesFileTypeMap().getContentType(dosfile), dosfile.getName());
            }
        } catch (FileNotFoundException e) {
            System.out.println("ERROR AL DESCARGAR recaudo diario " + e.getMessage());
        } catch (Exception e) {
            System.out.println("ERROR AL EXPORTAR recaudo diario " + e.getMessage());
        }
    }

    private String exportar() throws FileNotFoundException, IOException {
        String directorioReportes = Executions.getCurrent().getDesktop().getWebApp().getRealPath("/reportes");
        File carpeta = new File(directorioReportes);
        if (!carpeta.exists()) {
            carpeta.mkdirs();
        }
        String pathSalida = directorioReportes + File.separator + "RecaudoDiario.xls";
        File archivoXLS = new File(pathSalida);
        if (archivoXLS.exists()) {
            archivoXLS.delete();
        }
        archivoXLS.createNewFile();
        FileOutputStream archivo = new FileOutputStream(archivoXLS);
        HSSFWorkbook wb = new HSSFWorkbook();
        HSSFSheet s = wb.createSheet("Recaudo diario");
        HSSFFont fuente = wb.createFont();
        fuente.setBoldweight((short) 700);
        HSSFCellStyle estiloCelda = wb.createCellStyle();
        estiloCelda.setFont(fuente);

        HSSFRow r = s.createRow(0);
        String[] titulos = {"Fecha", "Transferencia", "Efectivo", "Total", "Documentos"};
        for (int i = 0; i < titulos.length; i++) {
            HSSFCell c = r.createCell(i);
            c.setCellValue(new HSSFRichTextString(titulos[i]));
            c.setCellStyle(estiloCelda);
        }
        int rownum = 1;
        SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy");
        for (ModeloRecaudoDiario item : listaDias) {
            r = s.createRow(rownum++);
            r.createCell(0).setCellValue(new HSSFRichTextString(item.getFecha() == null ? item.getFechaTexto() : df.format(item.getFecha())));
            r.createCell(1).setCellValue(item.getTransferencia().doubleValue());
            r.createCell(2).setCellValue(item.getEfectivo().doubleValue());
            r.createCell(3).setCellValue(item.getTotal().doubleValue());
            r.createCell(4).setCellValue(item.getDocumentos());
        }
        r = s.createRow(rownum);
        HSSFCell tot = r.createCell(0);
        tot.setCellValue(new HSSFRichTextString("TOTAL"));
        tot.setCellStyle(estiloCelda);
        r.createCell(1).setCellValue(totalTransferencia.doubleValue());
        r.createCell(2).setCellValue(totalEfectivo.doubleValue());
        r.createCell(3).setCellValue(totalRecaudado.doubleValue());
        r.createCell(4).setCellValue(totalDocumentos);
        for (int k = 0; k < 5; k++) {
            s.autoSizeColumn(k);
        }
        wb.write(archivo);
        archivo.close();
        return pathSalida;
    }

    private String dinero(BigDecimal valor) {
        BigDecimal v = valor == null ? BigDecimal.ZERO : valor;
        return "$ " + formato.format(v);
    }

    public String getTotalTransferenciaTexto() {
        return dinero(totalTransferencia);
    }

    public String getTotalEfectivoTexto() {
        return dinero(totalEfectivo);
    }

    public String getTotalRecaudadoTexto() {
        return dinero(totalRecaudado);
    }

    public String getTotalDocumentosTexto() {
        return totalDocumentos + " documentos";
    }

    public Date getFechainicio() {
        return fechainicio;
    }

    public void setFechainicio(Date fechainicio) {
        this.fechainicio = fechainicio;
    }

    public Date getFechafin() {
        return fechafin;
    }

    public void setFechafin(Date fechafin) {
        this.fechafin = fechafin;
    }

    public List<ModeloRecaudoDiario> getListaDias() {
        return listaDias;
    }

    public void setListaDias(List<ModeloRecaudoDiario> listaDias) {
        this.listaDias = listaDias;
    }
}
