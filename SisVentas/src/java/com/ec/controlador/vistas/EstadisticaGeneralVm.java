package com.ec.controlador.vistas;

import com.ec.servicio.ServicioEstadisticaDashboard;
import com.ec.untilitario.ArchivoUtils;
import com.ec.untilitario.ModeloEstadisticaPeriodo;
import com.ec.untilitario.ModeloEstadisticaProducto;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.zkoss.bind.annotation.Command;
import org.zkoss.bind.annotation.Init;
import org.zkoss.bind.annotation.NotifyChange;

public class EstadisticaGeneralVm {

    private final ServicioEstadisticaDashboard servicio = new ServicioEstadisticaDashboard();
    private final DecimalFormat formato;

    private Date fechainicio;
    private Date fechafin;
    private BigDecimal totalVentas = BigDecimal.ZERO;
    private BigDecimal cantidadVentas = BigDecimal.ZERO;
    private BigDecimal ventasAutorizadas = BigDecimal.ZERO;
    private BigDecimal montoAutorizado = BigDecimal.ZERO;
    private BigDecimal cantidadNoAutorizadas = BigDecimal.ZERO;
    private BigDecimal montoNoAutorizado = BigDecimal.ZERO;
    private BigDecimal cantidadNotasVenta = BigDecimal.ZERO;
    private BigDecimal montoNotasVenta = BigDecimal.ZERO;
    private BigDecimal saldoPorCobrar = BigDecimal.ZERO;
    private BigDecimal totalCompras = BigDecimal.ZERO;
    private BigDecimal cantidadCompras = BigDecimal.ZERO;
    private BigDecimal utilidadBruta = BigDecimal.ZERO;
    private List<ModeloEstadisticaPeriodo> listaPeriodos = new ArrayList<ModeloEstadisticaPeriodo>();
    private List<ModeloEstadisticaProducto> listaProductos = new ArrayList<ModeloEstadisticaProducto>();

    public EstadisticaGeneralVm() {
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(new Locale("es", "EC"));
        formato = new DecimalFormat("#,##0.00", simbolos);
    }

    @Init
    public void init() {
        Calendar cal = Calendar.getInstance();
        fechafin = ArchivoUtils.recuperarFecha(cal.getTime(), "fin");
        cal.add(Calendar.MONTH, -5);
        cal.set(Calendar.DAY_OF_MONTH, 1);
        fechainicio = ArchivoUtils.recuperarFecha(cal.getTime(), "inicio");
        consultar();
    }

    @Command
    @NotifyChange({"totalVentasTexto", "cantidadVentasTexto", "ventasAutorizadasTexto", "saldoPorCobrarTexto",
        "totalComprasTexto", "cantidadComprasTexto", "utilidadBrutaTexto", "margenTexto",
        "metaVentas", "metaCompras", "metaUtilidad",
        "listaPeriodos", "listaProductos", "fechainicio", "fechafin"})
    public void buscar() {
        consultar();
    }

    private void consultar() {
        if (fechainicio == null || fechafin == null) {
            return;
        }
        Date ini = ArchivoUtils.recuperarFecha(fechainicio, "inicio");
        Date fin = ArchivoUtils.recuperarFecha(fechafin, "fin");
        BigDecimal[] ventas = servicio.totalesVenta(ini, fin);
        totalVentas = ventas[0];
        cantidadVentas = ventas[1];
        ventasAutorizadas = ventas[2];
        montoAutorizado = ventas[3];
        cantidadNoAutorizadas = ventas[4];
        montoNoAutorizado = ventas[5];
        cantidadNotasVenta = ventas[6];
        montoNotasVenta = ventas[7];
        saldoPorCobrar = ventas[8];
        BigDecimal[] compras = servicio.totalesCompra(ini, fin);
        totalCompras = compras[0];
        cantidadCompras = compras[1];
        utilidadBruta = totalVentas.subtract(totalCompras);
        listaPeriodos = servicio.ventasComprasPorMes(ini, fin);
        listaProductos = servicio.topProductosVenta(ini, fin);
    }

    private String dinero(BigDecimal valor) {
        return "$ " + formato.format(valor != null ? valor : BigDecimal.ZERO);
    }

    public String getTotalVentasTexto() {
        return dinero(totalVentas);
    }

    public String getCantidadVentasTexto() {
        return String.valueOf(cantidadVentas.intValue());
    }

    public String getVentasAutorizadasTexto() {
        return String.valueOf(ventasAutorizadas.intValue());
    }

    public String getSaldoPorCobrarTexto() {
        return dinero(saldoPorCobrar);
    }

    public String getTotalComprasTexto() {
        return dinero(totalCompras);
    }

    public String getCantidadComprasTexto() {
        return String.valueOf(cantidadCompras.intValue());
    }

    public String getUtilidadBrutaTexto() {
        return dinero(utilidadBruta);
    }

    public String getMargenTexto() {
        if (totalVentas == null || totalVentas.compareTo(BigDecimal.ZERO) <= 0) {
            return "0 %";
        }
        return formato.format(utilidadBruta.multiply(BigDecimal.valueOf(100)).divide(totalVentas, 2, RoundingMode.HALF_UP)) + " %";
    }

    public String getMetaVentas() {
        return "Autorizadas: " + getVentasAutorizadasTexto() + " (" + dinero(montoAutorizado)
                + ")  |  No autorizadas: " + String.valueOf(cantidadNoAutorizadas.intValue())
                + " (" + dinero(montoNoAutorizado)
                + ")  |  Notas de venta: " + String.valueOf(cantidadNotasVenta.intValue())
                + " (" + dinero(montoNotasVenta) + ")";
    }

    public String getMetaCompras() {
        return "Ingresos de mercadería: " + getCantidadComprasTexto();
    }

    public String getMetaUtilidad() {
        return "Margen del periodo: " + getMargenTexto();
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

    public List<ModeloEstadisticaPeriodo> getListaPeriodos() {
        return listaPeriodos;
    }

    public List<ModeloEstadisticaProducto> getListaProductos() {
        return listaProductos;
    }
}
