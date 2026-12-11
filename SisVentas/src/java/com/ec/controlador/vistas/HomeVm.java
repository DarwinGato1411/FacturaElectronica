package com.ec.controlador.vistas;

import com.ec.servicio.ServicioEstadisticaDashboard;
import com.ec.servicio.ServicioRecaudoDiario;
import com.ec.untilitario.ArchivoUtils;
import com.ec.untilitario.ModeloRecaudoDiario;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.zkoss.bind.annotation.Command;
import org.zkoss.bind.annotation.Init;
import org.zkoss.bind.annotation.NotifyChange;

public class HomeVm {

    private final ServicioEstadisticaDashboard servicioEstadistica = new ServicioEstadisticaDashboard();
    private final ServicioRecaudoDiario servicioRecaudo = new ServicioRecaudoDiario();
    private final DecimalFormat formato;
    private final SimpleDateFormat mesFormato = new SimpleDateFormat("MMMM yyyy", new Locale("es", "EC"));

    private Date fechainicio;
    private Date fechafin;
    private String mesTexto = "";
    private int cantidadFacturas;
    private BigDecimal totalFacturas = BigDecimal.ZERO;
    private int cantidadProformas;
    private BigDecimal totalProformas = BigDecimal.ZERO;
    private BigDecimal transferencia = BigDecimal.ZERO;
    private BigDecimal efectivo = BigDecimal.ZERO;
    private BigDecimal recaudoTotal = BigDecimal.ZERO;
    private int pctTransferencia;
    private int pctEfectivo;
    private List<ModeloRecaudoDiario> listaDias = new ArrayList<ModeloRecaudoDiario>();
    private List<ModeloRecaudoDiario> listaMeses = new ArrayList<ModeloRecaudoDiario>();

    public HomeVm() {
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
    @NotifyChange({"mesTexto", "cantidadFacturasTexto", "totalFacturasTexto",
        "cantidadProformasTexto", "totalProformasTexto", "transferenciaTexto",
        "efectivoTexto", "recaudoTotalTexto", "pctTransferenciaTexto", "pctEfectivoTexto",
        "transferenciaResumen", "efectivoResumen",
        "estiloBarraTransferencia", "estiloBarraEfectivo", "resumenTexto",
        "listaDias", "listaMeses", "fechainicio", "fechafin"})
    public void buscar() {
        consultar();
    }

    private void consultar() {
        if (fechainicio == null || fechafin == null) {
            return;
        }
        Date ini = ArchivoUtils.recuperarFecha(fechainicio, "inicio");
        Date fin = ArchivoUtils.recuperarFecha(fechafin, "fin");
        mesTexto = mesFormato.format(ini);
        if (mesTexto.length() > 0) {
            mesTexto = mesTexto.substring(0, 1).toUpperCase() + mesTexto.substring(1);
        }
        BigDecimal[] fact = servicioEstadistica.totalesFacturas(ini, fin);
        cantidadFacturas = fact[0].intValue();
        totalFacturas = fact[1];
        BigDecimal[] prof = servicioEstadistica.totalesProformas(ini, fin);
        cantidadProformas = prof[0].intValue();
        totalProformas = prof[1];
        BigDecimal[] recaudo = servicioEstadistica.totalesRecaudo(ini, fin);
        transferencia = recaudo[0];
        efectivo = recaudo[1];
        recaudoTotal = transferencia.add(efectivo);
        calcularPorcentajes();
        Calendar cal = Calendar.getInstance();
        cal.setTime(fin);
        cal.add(Calendar.MONTH, -5);
        cal.set(Calendar.DAY_OF_MONTH, 1);
        Date iniMeses = ArchivoUtils.recuperarFecha(cal.getTime(), "inicio");
        List<ModeloRecaudoDiario> recaudoDias = servicioRecaudo.recaudadoPorDia(iniMeses, fin);
        listaDias = filtrarDias(recaudoDias, ini, fin);
        aplicarBarras(listaDias);
        listaMeses = agruparPorMes(recaudoDias);
    }

    private List<ModeloRecaudoDiario> filtrarDias(List<ModeloRecaudoDiario> dias, Date ini, Date fin) {
        List<ModeloRecaudoDiario> filtrados = new ArrayList<ModeloRecaudoDiario>();
        if (dias == null) {
            return filtrados;
        }
        for (ModeloRecaudoDiario dia : dias) {
            Date fecha = dia.getFecha();
            if (fecha == null) {
                continue;
            }
            if (!fecha.before(ini) && !fecha.after(fin)) {
                filtrados.add(dia);
            }
        }
        return filtrados;
    }

    private List<ModeloRecaudoDiario> agruparPorMes(List<ModeloRecaudoDiario> dias) {
        Map<String, ModeloRecaudoDiario> mapa = new LinkedHashMap<String, ModeloRecaudoDiario>();
        SimpleDateFormat claveMes = new SimpleDateFormat("yyyy-MM");
        if (dias != null) {
            for (ModeloRecaudoDiario dia : dias) {
                Date fecha = dia.getFecha();
                String clave = fecha != null ? claveMes.format(fecha) : dia.getFechaTexto();
                if (clave == null || clave.length() < 7) {
                    continue;
                }
                clave = clave.substring(0, 7);
                ModeloRecaudoDiario mes = mapa.get(clave);
                if (mes == null) {
                    mes = new ModeloRecaudoDiario();
                    mes.setFechaTexto(clave);
                    mapa.put(clave, mes);
                }
                mes.setTransferencia(mes.getTransferencia().add(dia.getTransferencia()));
                mes.setEfectivo(mes.getEfectivo().add(dia.getEfectivo()));
                mes.setDocumentos(mes.getDocumentos() + dia.getDocumentos());
                mes.recalcularTotal();
            }
        }
        List<ModeloRecaudoDiario> lista = new ArrayList<ModeloRecaudoDiario>(mapa.values());
        aplicarBarras(lista);
        return lista;
    }

    private void aplicarBarras(List<ModeloRecaudoDiario> lista) {
        BigDecimal max = BigDecimal.ZERO;
        for (ModeloRecaudoDiario item : lista) {
            if (item.getTotal().compareTo(max) > 0) {
                max = item.getTotal();
            }
        }
        for (ModeloRecaudoDiario item : lista) {
            item.calcularBarras(max);
        }
    }

    private void calcularPorcentajes() {
        if (recaudoTotal.compareTo(BigDecimal.ZERO) <= 0) {
            pctTransferencia = 0;
            pctEfectivo = 0;
            return;
        }
        pctTransferencia = transferencia.multiply(BigDecimal.valueOf(100)).divide(recaudoTotal, 0, RoundingMode.HALF_UP).intValue();
        pctEfectivo = 100 - pctTransferencia;
        if (efectivo.compareTo(BigDecimal.ZERO) <= 0) {
            pctEfectivo = 0;
            pctTransferencia = 100;
        }
        if (transferencia.compareTo(BigDecimal.ZERO) <= 0) {
            pctTransferencia = 0;
            pctEfectivo = 100;
        }
    }

    private String dinero(BigDecimal valor) {
        return "$ " + formato.format(valor == null ? BigDecimal.ZERO : valor);
    }

    public String getMesTexto() {
        return mesTexto;
    }

    public String getCantidadFacturasTexto() {
        return cantidadFacturas + " facturas";
    }

    public String getTotalFacturasTexto() {
        return dinero(totalFacturas);
    }

    public String getCantidadProformasTexto() {
        return cantidadProformas + " proformas";
    }

    public String getTotalProformasTexto() {
        return dinero(totalProformas);
    }

    public String getTransferenciaTexto() {
        return dinero(transferencia);
    }

    public String getEfectivoTexto() {
        return dinero(efectivo);
    }

    public String getRecaudoTotalTexto() {
        return dinero(recaudoTotal);
    }

    public String getPctTransferenciaTexto() {
        return pctTransferencia + " %";
    }

    public String getPctEfectivoTexto() {
        return pctEfectivo + " %";
    }

    public String getTransferenciaResumen() {
        return getTransferenciaTexto() + "  (" + getPctTransferenciaTexto() + ")";
    }

    public String getEfectivoResumen() {
        return getEfectivoTexto() + "  (" + getPctEfectivoTexto() + ")";
    }

    public String getEstiloBarraTransferencia() {
        return "width:" + pctTransferencia + "%";
    }

    public String getEstiloBarraEfectivo() {
        return "width:" + pctEfectivo + "%";
    }

    public String getResumenTexto() {
        return "En " + mesTexto + " se emitieron " + cantidadFacturas
                + " facturas por " + dinero(totalFacturas)
                + ". Hay " + cantidadProformas + " proformas pendientes por facturar por "
                + dinero(totalProformas)
                + ". El recaudo del mes es " + dinero(transferencia)
                + " por transferencia y " + dinero(efectivo)
                + " en efectivo, con un total de " + dinero(recaudoTotal) + ".";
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

    public List<ModeloRecaudoDiario> getListaMeses() {
        return listaMeses;
    }
}
